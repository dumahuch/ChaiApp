package app.chaiapp.feature.brew

import android.content.Context
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** О чём таймер сообщает внизу экрана. */
sealed interface BrewNote {
    /** Поправленное время запомнено для этого чая и этой посуды. */
    class Remembered(val step: BrewStep, val undo: () -> Unit) : BrewNote
    class AutoSaved(val teaName: String) : BrewNote
    data object NoSound : BrewNote
}

sealed interface BrewOpening {
    data object Ready : BrewOpening
    class Busy(val teaName: String, val running: Boolean) : BrewOpening
    data object NoInfusions : BrewOpening
}

/**
 * Идущее чаепитие, одно на всё приложение. Живёт дольше экранов, каждое изменение пишется в базу:
 * если Android выгрузит приложение между проливами, чаепитие продолжится с того же места.
 * Все действия вызываются из главного потока.
 */
class Brewing(
    private val app: Context,
    private val repository: TeaRepository,
    background: CoroutineScope,
    val clock: BrewClock = BrewClock(),
) {
    private val main = MainScope()
    private val loaded = CompletableDeferred<Unit>()
    private val mutable = MutableStateFlow<BrewSession?>(null)
    private val mutableReady = MutableStateFlow(false)
    private val noteChannel = Channel<BrewNote>(Channel.UNLIMITED)
    private var countdown: Job? = null
    private var recording = false

    val session: StateFlow<BrewSession?> = mutable.asStateFlow()

    /** Сохранённое чаепитие прочитано: теперь пустая [session] значит, что его нет. */
    val ready: StateFlow<Boolean> = mutableReady.asStateFlow()
    val notes = noteChannel.receiveAsFlow()

    /** Приложение на экране: уведомление «Пора сливать» поверх самого таймера не нужно. */
    var visible = false
        private set

    /** Открыт экран оценки: чаепитие вот-вот запишет человек, само оно не уходит. */
    var rating = false

    init {
        main.launch {
            val kept = runCatching { repository.brewSession() }.getOrNull()?.let { BrewSession.fromJson(it, clock) }
            mutable.value = kept
            // Пишется последнее состояние: быстрые нажатия не ждут базу. Место кончилось: таймер всё равно идёт
            background.launch {
                mutable.dropWhile { it === kept }.collect { session ->
                    runCatching { repository.saveBrewSession(session?.toJson(clock)) }.onFailure { if (it is CancellationException) throw it }
                }
            }
            mutableReady.value = true
            loaded.complete(Unit)
        }
    }

    fun onVisible() {
        visible = true
        BrewTimerService.hideDone(app)
        main.launch {
            loaded.await()
            settle()
            val session = mutable.value ?: return@launch
            when {
                session.running -> if (countdown?.isActive != true) follow(session)
                !rating && clock.wall() - session.touchedAt >= BrewSession.IDLE_MS -> closeForgotten(session)
            }
        }
    }

    fun onHidden() {
        visible = false
    }

    /** Открыть таймер этого чая: продолжить начатое или приготовить новое. */
    suspend fun open(teaId: Long): BrewOpening {
        loaded.await()
        val now = mutable.value
        if (now != null && now.started) {
            if (now.teaId == teaId) return BrewOpening.Ready
            if (now.running || now.brewed > 0) return BrewOpening.Busy(now.teaName, now.running)
        }
        val fresh = repository.tea(teaId)?.let { BrewSession.of(it, clock) } ?: return BrewOpening.NoInfusions
        set(fresh)
        return BrewOpening.Ready
    }

    /** «Заварить так же»: новое чаепитие по записи дневника. */
    suspend fun again(brewId: Long): BrewOpening {
        loaded.await()
        val now = mutable.value
        if (now != null && (now.running || now.brewed > 0)) return BrewOpening.Busy(now.teaName, now.running)
        val brew = repository.brew(brewId)
        val fresh = brew?.let { repository.tea(it.teaId) }?.let { BrewSession.again(it, brew, clock) } ?: return BrewOpening.NoInfusions
        set(fresh)
        return BrewOpening.Ready
    }

    fun start() = act { it.start(clock) }
    fun pause() = act { it.pause(clock) }
    fun adjust(seconds: Int) = act { it.adjust(seconds, clock) }
    fun advance() = act { it.advance(clock) }
    fun another() = act { it.another(clock) }

    /** Отдаёт номер и секунды начатого пролива, если пропуск его записал. */
    fun skip(): Pair<Int, Int>? {
        settle()
        val before = mutable.value ?: return null
        if (before.done) return null
        val after = before.skip(clock)
        set(after.copy(finished = false))
        return (after.log - before.log.keys).entries.firstOrNull()?.toPair()
    }

    /** «Закончить». False: не было ни одного пролива, записывать нечего. */
    fun finish(): Boolean {
        settle()
        val session = mutable.value?.pause(clock) ?: return false
        if (session.result(clock, partial = true).isEmpty()) {
            drop()
            return false
        }
        set(session.copy(finished = true))
        return true
    }

    /** Запомнить набранное на экране оценки. */
    fun jot(rating: Int, note: String) {
        mutable.value = mutable.value?.copy(rating = rating, note = note)
    }

    fun drop() = set(null)

    /** Экран закрыли, ничего не начав. [seen]: что на нём было; пока он таял, могли открыть уже другой чай. */
    fun leave(seen: BrewSession?) {
        if (seen != null && !seen.started && mutable.value === seen) drop()
    }

    /** Записать чаепитие. Null: записывать нечего или запись уже идёт. Экран может закрыться раньше. */
    suspend fun record(rating: Int, note: String): TeaFull? = main.async {
        val session = mutable.value
        if (session == null || recording) null else write(session, clock.wall(), rating, note, partial = true, auto = false)
    }.await()

    private suspend fun closeForgotten(session: BrewSession) {
        if (recording) return
        if (session.result(clock, session.finished).isEmpty()) return drop()
        write(session, session.touchedAt, session.rating, session.note, partial = session.finished, auto = true)
        noteChannel.trySend(BrewNote.AutoSaved(session.teaName))
    }

    private suspend fun write(session: BrewSession, at: Long, rating: Int, note: String, partial: Boolean, auto: Boolean): TeaFull? {
        recording = true
        try {
            val tea = repository.recordBrew(
                Brew(
                    teaId = session.teaId, at = at, vessel = session.vessel, volume = session.volume, grams = session.grams ?: 0.0,
                    seconds = session.result(clock, partial), rating = rating, note = note.trim(), auto = auto, ownVessel = session.ownVessel,
                ),
            )
            drop()
            return tea
        } finally {
            recording = false
        }
    }

    /** Время вышло? Зовут и служба, и сам отсчёт: кто успел первым, тот и отметил. */
    fun settle() {
        val before = mutable.value ?: return
        if (!before.running || clock.elapsed() < before.endAt) return
        val after = before.complete(clock)
        mutable.value = after
        if (before.adjusted && !before.step.extra && !before.once) remember(after)
    }

    private fun remember(session: BrewSession) {
        val step = session.step
        main.launch {
            val old = repository.tweakSeconds(session.teaId, session.vessel, step.tweak, step.seconds) ?: return@launch
            noteChannel.trySend(
                BrewNote.Remembered(step) { main.launch { repository.restoreTweak(session.teaId, session.vessel, step.tweak, old.value) } },
            )
        }
    }

    private fun act(change: (BrewSession) -> BrewSession) {
        settle()
        val before = mutable.value ?: return
        val after = change(before)
        if (after != before) set(after.copy(finished = false))
    }

    private fun set(session: BrewSession?) {
        mutable.value = session
        countdown?.cancel()
        // Законченный шаг не трогаем: служба ещё доигрывает звонок
        if (session?.running == true) follow(session) else if (session?.done != true) BrewTimerService.stop(app)
    }

    private fun follow(session: BrewSession) {
        val step = stepTitle(app.resources, session)
        val texts = RingTexts(
            running = step,
            done = app.getString(if (session.step.kind == StepKind.Rest) R.string.timer_done_rest else R.string.timer_done_title),
            tea = session.teaName,
            doneText = if (session.step.kind == StepKind.Rest) session.teaName else app.getString(R.string.timer_done_text, session.teaName, step),
        )
        if (!BrewTimerService.start(app, session.endAt, texts)) noteChannel.trySend(BrewNote.NoSound)
        countdown?.cancel()
        countdown = main.launch {
            while (true) {
                val left = session.endAt - clock.elapsed()
                if (left <= 0) break
                delay(left.coerceAtMost(TICK_MS))
            }
            settle()
        }
    }

    private companion object {
        const val TICK_MS = 500L
    }
}
