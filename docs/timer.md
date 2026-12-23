# Таймер в фоне

- `feature/brew/TimerState.kt`: состояние (Idle, Running, Done), `secondsLeft`
- `feature/brew/BrewTimerService.kt`: служба: `start(context, seconds)`, `stop(context)`
- Звук: `res/raw/timer_chime.wav`, по громкости будильника

Подводные камни:
- Android 17 глушит звук в фоне: службу запускать только с видимого экрана
- Тип службы `specialUse`; для Google Play его придётся объяснить
- Права на точный будильник нет: от засыпания держит WakeLock с пределом по времени
- Состояние живёт, пока жив процесс; если система его убьёт, отсчёт пропадёт
