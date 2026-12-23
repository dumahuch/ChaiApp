package app.chaiapp.feature.brew

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Состояние таймера. Живёт, пока жив процесс; служба держит процесс, пока идёт отсчёт. */
sealed interface TimerState {
    data object Idle : TimerState

    /** [endAt] в миллисекундах с загрузки телефона (SystemClock.elapsedRealtime). */
    data class Running(val endAt: Long) : TimerState

    data class Done(val lateMillis: Long, val screenWasOn: Boolean) : TimerState
}

object BrewTimer {
    private val mutable = MutableStateFlow<TimerState>(TimerState.Idle)
    val state: StateFlow<TimerState> = mutable.asStateFlow()

    fun set(value: TimerState) {
        mutable.value = value
    }
}

/** Сколько целых секунд показать: 9,2 с это ещё «10». */
fun secondsLeft(endAt: Long, now: Long): Int = ((endAt - now).coerceAtLeast(0) + 999).toInt() / 1000
