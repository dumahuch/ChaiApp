package app.chaiapp.feature.form

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.chaiapp.ChaiApplication
import app.chaiapp.FORM
import app.chaiapp.chai
import app.chaiapp.core.data.Draft
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.toJson
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.hostOf
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.tea.volume
import app.chaiapp.core.tea.withVolume
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ai.AskState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Чем закончилась форма: экран сам решает, куда идти. */
sealed interface FormResult {
    data class Added(val id: Long) : FormResult
    data object Saved : FormResult
    data object Closed : FormResult
}

class FormViewModel(private val app: Application, private val repository: TeaRepository, private val desk: AiDesk, private val saved: SavedStateHandle) : ViewModel() {
    private val teaId = saved.get<String>("tea")?.toLongOrNull()
    private val draftId = saved.get<String>("draft")?.toLongOrNull()

    /** Открыли, чтобы вписать время для этой своей посуды. */
    private val forVessel = saved.get<String>("vessel")?.toLongOrNull()

    /** Своя посуда, недавние первыми. */

    /** Null: карточка или черновик ещё читаются. */
    var form by mutableStateOf<FormState?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var photoFailed by mutableStateOf(false)
    var result by mutableStateOf<FormResult?>(null)
        private set

    /** Поле с ошибкой, к которому надо подвинуть экран. */
    var jumpTo by mutableStateOf<Field?>(null)
    private var saving = false

    /** О чём этот экран говорит с ИИ: о готовой карточке или о черновике. Новый чай без черновика ИИ не касался. */
    private val target: AiTarget? = teaId?.let { AiTarget.Card(it) } ?: draftId?.let { AiTarget.Draft(it) }

    /** Дозаполнение карточки: ожидание, ошибка. */
    val ask: StateFlow<AskState?> = desk.asks.map { it[target] }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val drawing: StateFlow<Boolean> = desk.drawing.map { target in it }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Почему запрос не ушёл. */
    var gate by mutableStateOf<AiGate?>(null)
    var drawFailed by mutableStateOf(false)

    /** Сколько полей дозаполнил ИИ; null: об этом уже сказали. */
    var refilled by mutableStateOf<Int?>(null)
    private var photoJob: Job? = null

    val currency: StateFlow<String> = repository.currency.stateIn(viewModelScope, SharingStarted.Eagerly, TeaRepository.DEFAULT_CURRENCY)

    /** Кого предложить в «Продавец»: прежние покупки, а для нового сайта его адрес. */
    var shops by mutableStateOf<List<String>>(emptyList())
        private set

    init {
        teaId?.let { desk.edit(AiTarget.Card(it), open = true) }
        if (draftId != null) desk.clear(AiTarget.Draft(draftId))
        viewModelScope.launch {
            desk.drawn.filter { it.target == target }.collect { drawn ->
                if (drawn.photo == null) drawFailed = true else change { it.copy(photo = drawn.photo, touched = true) }
            }
        }
        viewModelScope.launch {
            ask.filterIsInstance<AskState.Done>().collect { done ->
                if (teaId == null) return@collect
                // Карточка могла ещё читаться: ответ дождётся её
                snapshotFlow { form }.first { it != null }
                val before = form?.ai.orEmpty()
                change { it.refilled(done.answer, words) }
                refilled = (form?.ai.orEmpty() - before).size
                desk.clear(AiTarget.Card(teaId))
            }
        }
        // Android мог закрыть приложение, пока форма была открыта: тогда продолжаем с того же места
        val kept = saved.get<String>(FORM)?.let(FormState::fromJson)
        if (kept != null) {
            form = kept.copy(draftId = draftId)
            viewModelScope.launch { repository.vessels.first().let { all -> form = form?.withDishes(all) } }
        } else {
            viewModelScope.launch {
                val read = when {
                    teaId != null -> repository.tea(teaId)?.takeIf { !it.isGone }?.let { FormState.edit(it, ::number).withDishes(repository.vessels.first()) }
                    draftId != null -> repository.draft(draftId)?.let { FormState.fromJson(it.form) }?.copy(draftId = draftId)?.withDishes(repository.vessels.first())
                    // Новая форма открывается сразу, посуда догонит: пока не выбран тип, её не видно
                    else -> saved.get<String>("link")?.let(::linkIn).let { link ->
                        FormState(sources = listOfNotNull(link), values = if (link == null) emptyMap() else mapOf(Field.Link to link))
                    }
                }
                form = read
                val own = forVessel?.let { repository.vessel(it) }?.takeIf { !it.gone }
                if (read != null && own != null) {
                    change { it.withOwn(own) }
                    jumpTo = if (own.gongfu) Field.Gongfu else Field.Western
                }
                if (read == null) result = FormResult.Closed else prepare()
            }
        }
        viewModelScope.launch {
            val known = repository.shops.first()
            val site = snapshotFlow { form }.first { it != null }?.let { it.sources.firstOrNull() ?: it.ask.link }.orEmpty()
            shops = if (site.isEmpty() || repository.shopAt(hostOf(site)) != null) known else listOf(hostOf(site)) + known
        }
    }

    /** Новый чай начинает с привычного объёма, а продавца с знакомого сайта вписывает приложение. Форма уже открыта и этого не ждёт. */
    private suspend fun prepare() {
        val site = form?.takeIf { !it.isEdit }?.let { it.sources.firstOrNull() ?: it.ask.link } ?: return
        if (teaId == null && draftId == null) repository.vessels.first().let { all -> form = form?.withDishes(all) }
        val usual = repository.usualVolumes()
        val shop = if (site.isEmpty()) null else repository.shopAt(hostOf(site))
        form = form?.let {
            it.copy(volumes = usual + it.volumes, values = if (shop == null || it[Field.Shop].isNotBlank()) it.values else it.values + (Field.Shop to shop))
        }
    }

    fun photo(name: String) = repository.photos.file(name)
    private fun number(value: Double) = numberText(value, app.resources.appLocale())

    private val words: AnswerWords get() = (app as ChaiApplication).answerWords()

    /** Дозаполнить пустые поля готовой карточки. */
    fun refill() {
        val current = form ?: return
        val id = teaId ?: return
        viewModelScope.launch {
            desk.clear(AiTarget.Card(id))
            gate = desk.refill(id, current).takeIf { it != AiGate.Open }
        }
    }

    fun cancelRefill() {
        target?.let(desk::cancel)
    }

    fun dismissError() {
        target?.let(desk::clear)
    }

    /** Нарисовать картинку из нового снимка: сам снимок в карточку не попадает. */
    fun redraw(kind: PictureKind, uri: Uri) {
        importing = true
        viewModelScope.launch {
            val name = repository.photos.import(uri)
            importing = false
            if (name == null) photoFailed = true else draw(pack = name.takeIf { kind == PictureKind.Pack }, tea = name.takeIf { kind == PictureKind.Tea })
        }
    }

    /** Нарисовать без нового снимка: из тех, по которым ИИ заполнил карточку, или по типу чая. */
    fun redraw(kind: PictureKind) {
        val ask = form?.ask ?: return
        viewModelScope.launch { draw(ask.pack.takeIf { kind == PictureKind.Pack }, ask.leaf) }
    }

    private suspend fun draw(pack: String?, tea: String?) {
        val to = target ?: return
        val current = form ?: return
        gate = desk.redraw(to, pack, tea, current[Field.Name].trim(), current.type ?: TeaType.Other, current.photo).takeIf { it != AiGate.Open }
    }

    private fun change(block: (FormState) -> FormState) {
        val next = form?.let(block) ?: return
        form = next
        saved[FORM] = next.toJson()
    }

    fun setValue(field: Field, value: String) = change { it.with(field, value) }

    /** Ссылку вставили кнопкой: знакомый сайт сразу подскажет продавца. */
    fun setLink(link: String) {
        setValue(Field.Link, link)
        leave(Field.Link)
        viewModelScope.launch {
            val shop = repository.shopAt(hostOf(link)) ?: return@launch
            if (form?.get(Field.Shop)?.isBlank() == true) setValue(Field.Shop, shop)
        }
    }

    fun leave(field: Field) = change { it.checked(field) }
    fun setType(type: TeaType) = change { it.withType(type, ::number) }
    fun setVessel(vessel: Vessel) = change { it.withVessel(vessel) }
    fun setOwnVessel(own: OwnVessel) = change { it.withOwn(own) }

    /** Посуду добавили прямо из формы: она сразу и выбрана, если для неё есть время. */
    fun vesselAdded(id: Long, onDone: (picked: Boolean) -> Unit) {
        viewModelScope.launch {
            val own = repository.vessel(id) ?: return@launch
            snapshotFlow { form }.first { it != null }
            val fits = form?.fits(own.gongfu) == true
            if (fits) setOwnVessel(own)
            onDone(fits)
        }
    }

    fun setVolume(ml: Int) = change { it.withVolume(ml) }
    fun stepVolume(direction: Int) = change { it.withVolume(it.volume + direction * it.step) }
    fun setNumber(field: Field, value: Double) = change { it.withNumber(field, value, ::number) }
    fun step(field: Field, direction: Int) = change { it.stepped(field, direction, ::number) }
    fun setInfusion(field: Field, index: Int, seconds: Int) = change { it.withInfusion(field, index, seconds) }
    fun stepInfusion(field: Field, index: Int, direction: Int) = change { it.steppedInfusion(field, index, direction) }
    fun addInfusion(field: Field) = change { it.withMoreInfusions(field) }
    fun cutInfusion(field: Field) = change { it.withFewerInfusions(field) }
    fun setTaste(index: Int, text: String) = change { it.withTaste(index, text) }
    fun stepRinses(direction: Int) = change { it.withRinses(it.rinses + direction) }
    fun removePhoto() {
        target?.let(desk::cancelDrawing)
        change { it.copy(photo = null, touched = true) }
    }

    fun cameraTarget(): Uri = repository.photos.cameraTarget()

    fun importPhoto(uri: Uri) {
        // Своё фото важнее картинки, которая ещё рисуется
        target?.let(desk::cancelDrawing)
        importing = true
        photoJob = viewModelScope.launch {
            val name = repository.photos.import(uri)
            importing = false
            if (name == null) photoFailed = true else change { it.copy(photo = name, touched = true) }
        }
    }

    fun save() {
        val checked = form?.checkedAll() ?: return
        form = checked
        if (!checked.canSave) {
            jumpTo = Field.entries.firstOrNull { it in checked.errors }
            return
        }
        if (saving) return
        saving = true
        viewModelScope.launch {
            val ready = checked.copy(photo = photoWhenLoaded())
            val id = repository.saveTea(teaId, ready.draftId) { old, now -> ready.toTea(old, now) to ready.toPacks(old?.packs.orEmpty(), currency.value) }
            if (draftId != null) desk.moved(draftId, id)
            finish(if (teaId == null) FormResult.Added(id) else FormResult.Saved)
        }
    }

    /** Снимок ещё пережимается: сохранять без него нельзя, он бы молча пропал. */
    private suspend fun photoWhenLoaded(): String? {
        photoJob?.join()
        return form?.photo
    }

    fun keepDraft() = closing { repository.saveDraft(it.draftId, it.copy(photo = photoWhenLoaded()).toJson()) }
    fun discard() = closing { form ->
        target?.let(desk::cancelDrawing)
        form.draftId?.let { repository.deleteDraft(it) }
    }

    private fun closing(block: suspend (FormState) -> Unit) {
        val current = form ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            block(current)
            finish(FormResult.Closed)
        }
    }

    private fun finish(value: FormResult) {
        saved.remove<String>(FORM)
        result = value
    }

    override fun onCleared() {
        teaId?.let { desk.edit(AiTarget.Card(it), open = false) }
    }

    companion object {
        private const val FORM = "form"
        val Factory = viewModelFactory { initializer { FormViewModel(chai, chai.repository, chai.ai, createSavedStateHandle()) } }
    }
}
