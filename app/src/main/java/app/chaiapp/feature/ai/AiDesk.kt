package app.chaiapp.feature.ai

import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.AiService
import app.chaiapp.core.ai.CardRequest
import app.chaiapp.core.ai.PictureRequest
import app.chaiapp.core.ai.TeaAnswer
import app.chaiapp.core.ai.VesselRequest
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.secure.cleanApiKey
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.feature.form.AnswerWords
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Для чего просят ИИ: для черновика нового чая или для готовой карточки. */
sealed interface AiTarget {
    data class Draft(val id: Long) : AiTarget
    data class Card(val teaId: Long) : AiTarget

    /** Своя посуда: ещё не сохранённая, пока под временным номером, и та, что уже на полке. */
    data class NewVessel(val token: Long) : AiTarget
    data class Vessel(val id: Long) : AiTarget
}

/** Можно ли сейчас отправить запрос, и если нет, то почему. */
enum class AiGate { Open, NoKey, Off, BadKey, NoMoney }

sealed interface AskState {
    data object Waiting : AskState

    /** Ответ на новый чай уже лежит в черновике, ответ на готовую карточку здесь. */
    data class Done(val answer: TeaAnswer) : AskState
    data class Failed(val error: AiError) : AskState
}

/** Есть ли ключ. [tail]: последние четыре знака, чтобы узнать его. */
data class KeyState(val loading: Boolean = true, val tail: String? = null) {
    val exists: Boolean get() = tail != null
}

enum class KeyCheck { Works, Wrong, NoConnection, NotSaved }

/** Картинка готова или не вышла. */
class Drawn(val target: AiTarget, val photo: String?, val error: AiError?)

/** Не даёт Android заморозить приложение, пока ждём оплаченный ответ. */
interface AiKeeper {
    fun begin()
    fun end()
}

/**
 * Всё общение с ИИ. Живёт дольше экранов: ответ оплачен, поэтому он доходит до черновика,
 * даже если с экрана ушли. Запрос считается потраченным до отправки, точный счёт приходит с ответом.
 */
class AiDesk(
    private val repository: TeaRepository,
    private val vault: KeyVault,
    val service: AiService,
    private val scope: CoroutineScope,
    private val keeper: AiKeeper,
    private val words: () -> AnswerWords,
    private val language: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val gateLock = Mutex()
    private val jobs = HashMap<AiTarget, Job>()

    private val keyState = MutableStateFlow(KeyState())
    val key = keyState.asStateFlow()

    private val askStates = MutableStateFlow<Map<AiTarget, AskState>>(emptyMap())
    val asks = askStates.asStateFlow()

    private class Drawing(var target: AiTarget) {
        var job: Job? = null
    }

    private val pictures = ArrayList<Drawing>()
    private val drawingTargets = MutableStateFlow<Set<AiTarget>>(emptySet())
    val drawing = drawingTargets.asStateFlow()

    private val drawnEvents = MutableSharedFlow<Drawn>(extraBufferCapacity = 8)
    val drawn = drawnEvents.asSharedFlow()

    /** Карточки и посуда, открытые на правку: картинка для них идёт в форму, а не сразу в базу. */
    private val editing = HashSet<AiTarget>()

    init {
        scope.launch { readKey() }
    }

    private suspend fun readKey(): String? = withContext(Dispatchers.IO) { vault.load(service.id) }.also { saved ->
        keyState.value = KeyState(loading = false, tail = saved?.takeLast(KEY_TAIL))
    }

    /* Ключ */

    /** Проверить ключ у сервиса (это бесплатно) и убрать в сейф. */
    suspend fun saveKey(typed: String): KeyCheck {
        val clean = cleanApiKey(typed) ?: return KeyCheck.Wrong
        when (service.checkKey(clean)) {
            // Со счётом разберутся на следующем шаге: сам ключ настоящий
            null, AiError.Billing, AiError.Limit -> Unit
            AiError.BadKey, AiError.Answer -> return KeyCheck.Wrong
            else -> return KeyCheck.NoConnection
        }
        return withContext(NonCancellable) {
            if (!withContext(Dispatchers.IO) { vault.save(service.id, clean) }) return@withContext KeyCheck.NotSaved
            repository.setAiKeyBad(false)
            keyState.value = KeyState(loading = false, tail = clean.takeLast(KEY_TAIL))
            KeyCheck.Works
        }
    }

    suspend fun deleteKey() = withContext(NonCancellable) {
        withContext(Dispatchers.IO) { vault.delete(service.id) }
        keyState.value = KeyState(loading = false)
        repository.forgetAiPay()
    }

    /* Запрос карточки */

    suspend fun gate(): AiGate {
        val state = key.first { !it.loading }
        val ai = repository.prefsNow().ai
        return when {
            !state.exists || ai.pay == null -> AiGate.NoKey
            !ai.on -> AiGate.Off
            ai.keyBad -> AiGate.BadKey
            ai.stopped(AiPrefs.monthOf(now())) -> AiGate.NoMoney
            else -> AiGate.Open
        }
    }

    /** Заполнить черновик нового чая. Второе нажатие второго запроса не отправит. */
    suspend fun fill(draftId: Long): AiGate = ask(AiTarget.Draft(draftId)) { target, key ->
        val form = repository.draft(draftId)?.let { FormState.fromJson(it.form) }
        // Без черновика или обещанного снимка платный запрос не уходит, а ожидание кончается ошибкой
        if (form == null) return@ask finish(target, AskState.Failed(AiError.LostDraft))
        val shots = shots(form.ask.pack, form.ask.leaf) ?: return@ask finish(target, AskState.Failed(AiError.Lost))
        val request = CardRequest(form[Field.Name].trim(), form.type, form.ask.link, shots.pack, shots.tea, language())
        card(target, key, request) { answer ->
            val filled = form.answered(answer, words())
            if (repository.changeDraft(draftId) { filled.toJson() }) {
                finish(target, AskState.Done(answer))
                val kind = form.ask.shown
                if (kind != PictureKind.Ready) {
                    val picture = PictureRequest(filled[Field.Name], filled.type ?: TeaType.Other, request.pack.takeIf { kind == PictureKind.Pack }, request.tea)
                    draw(target, picture, filled.photo)
                }
            } else {
                finish(target, null)
            }
        }
    }

    /** Дозаполнить готовую карточку: только пустые поля, фото не нужны. */
    suspend fun refill(teaId: Long, form: FormState): AiGate = ask(AiTarget.Card(teaId)) { target, key ->
        val request = CardRequest(form[Field.Name].trim(), form.type, form.sources.firstOrNull().orEmpty(), null, null, language())
        card(target, key, request) { finish(target, AskState.Done(it)) }
    }

    private suspend fun ask(target: AiTarget, work: suspend (AiTarget, String) -> Unit): AiGate = gateLock.withLock {
        if (askStates.value[target] == AskState.Waiting) return AiGate.Open
        val gate = gate()
        if (gate != AiGate.Open) return gate
        askStates.update { it + (target to AskState.Waiting) }
        val job = kept {
            val key = readKey()
            if (key == null) finish(target, AskState.Failed(AiError.BadKey)) else work(target, key)
        }
        synchronized(jobs) { jobs[target] = job }
        AiGate.Open
    }

    private suspend fun card(target: AiTarget, key: String, request: CardRequest, done: suspend (TeaAnswer) -> Unit) {
        when (val result = paid(service.guess(request)) { service.card(key, request) }) {
            is AiResult.Ok -> withContext(NonCancellable) { done(result.value) }
            is AiResult.Failed -> finish(target, AskState.Failed(result.reason))
        }
    }

    /**
     * Сначала списываем с запасом, потом поправляем по точному счёту. Отменили, выгрузили приложение
     * или ответ потерялся: запрос остаётся потраченным, потому что сервис мог его посчитать.
     */
    private suspend fun <T> paid(guess: Long, request: suspend () -> AiResult<T>): AiResult<T> {
        withContext(NonCancellable) { repository.chargeAi(guess) }
        val result = request()
        withContext(NonCancellable) {
            val cost = when (result) {
                is AiResult.Ok -> result.cost
                is AiResult.Failed -> result.cost
            }
            if (cost != null) repository.chargeAi(cost - guess)
            if (result is AiResult.Failed && result.reason == AiError.BadKey) repository.setAiKeyBad(true)
        }
        return result
    }

    private fun finish(target: AiTarget, state: AskState?) {
        // Отменённый запрос не должен ожить поздним ответом
        askStates.update { if (it[target] != AskState.Waiting) it else if (state == null) it - target else it + (target to state) }
        synchronized(jobs) { jobs.remove(target) }
    }

    /** Отменить ожидание. Деньги за запрос остаются потраченными. */
    fun cancel(target: AiTarget) {
        askStates.update { it - target }
        synchronized(jobs) { jobs.remove(target) }?.cancel()
    }

    /** Ответ или ошибку уже показали. Идущий запрос это не трогает. */
    fun clear(target: AiTarget) = askStates.update { if (it[target] == AskState.Waiting) it else it - target }

    /* Картинка */

    /** Нарисовать картинку для готовой карточки. [pack] и [tea]: имена снимков, без обоих чай рисуется по типу. */
    suspend fun redraw(target: AiTarget, pack: String?, tea: String?, name: String, type: TeaType, before: String?): AiGate = gateLock.withLock {
        if (target in drawingTargets.value) return AiGate.Open
        val gate = gate()
        if (gate == AiGate.Open) {
            val shots = shots(pack, tea)
            if (shots == null) drawnEvents.emit(Drawn(target, null, AiError.Lost)) else draw(target, PictureRequest(name, type, shots.pack, shots.tea), before)
        }
        gate
    }

    private class Shots(val pack: ByteArray?, val tea: ByteArray?)

    /** Null: названный снимок не открылся. Неназванный и не нужен. */
    private suspend fun shots(pack: String?, tea: String?): Shots? {
        val packBytes = repository.photos.read(pack)
        val teaBytes = repository.photos.read(tea)
        return if ((pack != null && packBytes == null) || (tea != null && teaBytes == null)) null else Shots(packBytes, teaBytes)
    }

    /** [before]: фото, которое стояло у чая: если его за это время сменили, картинка его не заменит. */
    private suspend fun draw(target: AiTarget, request: PictureRequest, before: String?) =
        paint(target, service.guess(request), before, { service.picture(it, request) }, repository.photos::store)

    /** Нарисовать посуду по её снимку [shot]. [sample]: готовый рисунок такого вида, образец манеры. */
    suspend fun drawVessel(target: AiTarget, kind: VesselKind, shot: String, sample: ByteArray): AiGate = gateLock.withLock {
        if (target in drawingTargets.value) return AiGate.Open
        val gate = gate()
        if (gate == AiGate.Open) {
            val photo = repository.photos.read(shot)
            if (photo == null) {
                drawnEvents.emit(Drawn(target, null, AiError.Lost))
            } else {
                val request = VesselRequest(kind, photo, sample)
                paint(target, service.vesselPrice, shot, { service.vessel(it, request) }, repository.photos::storeVessel)
            }
        }
        gate
    }

    private suspend fun paint(target: AiTarget, guess: Long, before: String?, ask: suspend (String) -> AiResult<ByteArray>, store: suspend (ByteArray) -> String?) {
        val ai = repository.prefsNow().ai
        if (!ai.draw || ai.stopped(AiPrefs.monthOf(now()))) return
        val mine = Drawing(target)
        synchronized(pictures) {
            if (pictures.any { it.target == target }) return
            pictures += mine
            showDrawing()
        }
        mine.job = kept {
            try {
                val key = readKey() ?: return@kept
                when (val result = paid(guess) { ask(key) }) {
                    is AiResult.Ok -> withContext(NonCancellable) {
                        val name = store(result.value)
                        val place = if (name == null) mine.target else place(mine, name, before)
                        drawnEvents.emit(Drawn(place, name, if (name == null) AiError.Answer else null))
                    }
                    is AiResult.Failed -> drawnEvents.emit(Drawn(mine.target, null, result.reason))
                }
            } finally {
                synchronized(pictures) {
                    pictures -= mine
                    showDrawing()
                }
            }
        }
    }

    /** Положить картинку туда, где чай сейчас: в черновик, в открытую форму или в готовую карточку. */
    private suspend fun place(mine: Drawing, photo: String, before: String?): AiTarget {
        repeat(MOVE_TRIES) {
            when (val target = synchronized(pictures) { mine.target }) {
                is AiTarget.Draft -> {
                    val put = repository.changeDraft(target.id) { text ->
                        FormState.fromJson(text)?.takeIf { it.photo == before }?.copy(photo = photo)?.toJson()
                    }
                    if (put || repository.draft(target.id) != null) return target
                    // Черновик только что стал чаем: подождём, пока форма скажет каким
                    delay(MOVE_WAIT_MS)
                }
                is AiTarget.Card -> {
                    if (synchronized(editing) { target !in editing }) repository.setPhoto(target.teaId, photo, before)
                    return target
                }
                is AiTarget.Vessel -> {
                    if (synchronized(editing) { target !in editing }) repository.setVesselArt(target.id, photo, before)
                    return target
                }
                is AiTarget.NewVessel -> {
                    if (synchronized(editing) { target in editing }) return target
                    delay(MOVE_WAIT_MS)
                }
            }
        }
        return mine.target
    }

    /** Поставили своё фото или выбросили черновик: картинка больше не нужна. */
    fun cancelDrawing(target: AiTarget) = synchronized(pictures) { pictures.filter { it.target == target } }.forEach { it.job?.cancel() }

    /** Черновик стал чаем. */
    fun moved(draftId: Long, teaId: Long) {
        moved(AiTarget.Draft(draftId), AiTarget.Card(teaId))
        clear(AiTarget.Draft(draftId))
    }

    fun moved(from: AiTarget, to: AiTarget) = synchronized(pictures) {
        pictures.filter { it.target == from }.forEach { it.target = to }
        showDrawing()
    }

    fun edit(target: AiTarget, open: Boolean) {
        synchronized(editing) { if (open) editing += target else editing -= target }
    }

    private fun showDrawing() {
        drawingTargets.value = pictures.map { it.target }.toSet()
    }

    private fun kept(work: suspend () -> Unit): Job {
        keeper.begin()
        return scope.launch { work() }.also { job -> job.invokeOnCompletion { keeper.end() } }
    }

    private companion object {
        const val KEY_TAIL = 4
        const val MOVE_TRIES = 30
        const val MOVE_WAIT_MS = 100L
    }
}
