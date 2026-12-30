package app.chaiapp.feature.brew

import android.os.SystemClock
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.isGongfu
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.volume
import kotlin.math.max
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Двое часов: по [elapsed] идёт отсчёт (их не переводят), по [wall] пишется дневник. */
open class BrewClock {
    open fun elapsed(): Long = SystemClock.elapsedRealtime()
    open fun wall(): Long = System.currentTimeMillis()
}

enum class StepKind { Rinse, Rest, Brew }

/** Шаг чаепития. [index]: который по счёту среди своих, с нуля. [extra]: добавлен сверх рецепта. */
data class BrewStep(val kind: StepKind, val seconds: Int, val index: Int = 0, val note: String = "", val extra: Boolean = false) {
    /** Под каким именем хранится поправка к этому шагу. */
    val tweak: String
        get() = when (kind) {
            StepKind.Rinse -> Tweak.RINSE
            StepKind.Rest -> Tweak.REST
            StepKind.Brew -> Tweak.brew(index)
        }
}

enum class Phase { Waiting, Running, Done }

/** Шаги чаепития по карточке чая: промывки, отдых листа, проливы. */
fun brewSteps(full: TeaFull): List<BrewStep> = buildList {
    val tea = full.tea
    repeat(tea.rinses) { add(BrewStep(StepKind.Rinse, max(1, full.seconds(Tweak.RINSE)), it)) }
    val rest = full.seconds(Tweak.REST)
    if (tea.rinses > 0 && rest > 0) add(BrewStep(StepKind.Rest, rest))
    tea.infusions.indices.forEach { index ->
        val note = if (tea.isGongfu) tea.gongfuNotes.getOrNull(index).orEmpty() else ""
        add(BrewStep(StepKind.Brew, max(1, full.seconds(Tweak.brew(index))), index, note))
    }
}

/**
 * Одно чаепитие от первой промывки до оценки. Само ничего не запускает и не пишет:
 * каждое действие отдаёт новое состояние, поэтому всё поведение таймера проверяют обычные тесты.
 */
data class BrewSession(
    val teaId: Long,
    val teaName: String,
    val vessel: Vessel,
    val volume: Int,
    /** Своя посуда; null: обычная. */
    val ownVessel: Long? = null,
    /** Null: вес в рецепте не указан. */
    val grams: Double?,
    val steps: List<BrewStep>,
    val at: Int = 0,
    val phase: Phase = Phase.Waiting,
    /** Сколько длится шаг вместе с поправками, мс. */
    val total: Long = steps[at].seconds * 1000L,
    /** Сколько осталось, мс. Пока идёт отсчёт, верен [endAt]. */
    val left: Long = total,
    /** Когда закончится шаг, по часам [BrewClock.elapsed]. */
    val endAt: Long = 0,
    /** Настоящие секунды проливов. Пропущенного пролива здесь нет. */
    val log: Map<Int, Int> = emptyMap(),
    /** Время шага меняли кнопками «− 5 с» и «+ 5 с». */
    val adjusted: Boolean = false,
    /** Последнее действие, по часам [BrewClock.wall]. */
    val touchedAt: Long = 0,
    /** Повтор записи дневника: поправки времени этому чаю не запоминаются. */
    val once: Boolean = false,
    /** Нажали «Закончить», осталось оценить: начатый пролив тоже считается. */
    val finished: Boolean = false,
    /** Набранное на экране оценки. Хранится здесь, чтобы не пропало, если Android закроет приложение. */
    val rating: Int = 0,
    val note: String = "",
) {
    val step: BrewStep get() = steps[at]
    val next: BrewStep? get() = steps.getOrNull(at + 1)
    val running: Boolean get() = phase == Phase.Running
    val done: Boolean get() = phase == Phase.Done
    val begun: Boolean get() = left < total
    val brewed: Int get() = log.size

    /** Чай уже заваривают: такое чаепитие нельзя молча заменить другим. */
    val started: Boolean get() = running || done || begun || at > 0 || brewed > 0

    /** Проливов по рецепту и всего, вместе с добавленными. */
    val planned: Int get() = steps.count { it.kind == StepKind.Brew && !it.extra }
    val infusions: Int get() = steps.count { it.kind == StepKind.Brew }

    fun leftAt(elapsed: Long): Long = if (running) (endAt - elapsed).coerceAtLeast(0) else left

    fun partAt(elapsed: Long): Float = if (done || total <= 0) 1f else (1f - leftAt(elapsed).toFloat() / total).coerceIn(0f, 1f)

    fun start(clock: BrewClock) = if (phase != Phase.Waiting) this else copy(phase = Phase.Running, endAt = clock.elapsed() + left, touchedAt = clock.wall())

    fun pause(clock: BrewClock) = if (!running) this else copy(phase = Phase.Waiting, left = max(1, leftAt(clock.elapsed())), touchedAt = clock.wall())

    fun adjust(seconds: Int, clock: BrewClock): BrewSession {
        if (done) return this
        val now = clock.elapsed()
        val was = leftAt(now)
        val gone = total - was
        val new = (was + seconds * 1000L).coerceIn(1_000L, max(1_000L, MAX_STEP_MS - gone))
        return copy(total = gone + new, left = new, endAt = if (running) now + new else endAt, adjusted = true, touchedAt = clock.wall())
    }

    /** Время вышло. Если телефон спал и узнал об этом позже, в дневник идёт время звонка. */
    fun complete(clock: BrewClock): BrewSession {
        if (!running) return this
        val late = (clock.elapsed() - endAt).coerceAtLeast(0)
        val seconds = max(MIN_SECONDS, wholeSeconds(total))
        return copy(
            phase = Phase.Done,
            left = 0,
            log = if (step.kind == StepKind.Brew) log + (step.index to seconds) else log,
            // Промывки одинаковы: поправка к первой верна и для второй
            steps = if (!adjusted) steps else steps.mapIndexed { i, it ->
                if (i == at || i > at && it.kind == StepKind.Rinse && step.kind == StepKind.Rinse) it.copy(seconds = seconds) else it
            },
            touchedAt = clock.wall() - late,
        )
    }

    /** Следующий шаг сразу пошёл: воду уже налили. */
    fun advance(clock: BrewClock) = if (!done || next == null) this else moveOn(clock).start(clock)

    /** Пропустить шаг. Начатый пролив записывается с тем временем, сколько он шёл. */
    fun skip(clock: BrewClock) = if (done || next == null) this else copy(log = logNow(clock)).moveOn(clock)

    /** Ещё пролив после последнего: длиннее прошлого на столько же, на сколько рос рецепт. */
    fun another(clock: BrewClock): BrewSession {
        if (!done || next != null || step.kind != StepKind.Brew) return this
        val before = steps.getOrNull(at - 1)?.takeIf { it.kind == StepKind.Brew }
        val growth = max(5, step.seconds - (before?.seconds ?: step.seconds))
        val extra = BrewStep(StepKind.Brew, minOf(MAX_EXTRA_SECONDS, step.seconds + growth), step.index + 1, extra = true)
        return copy(steps = steps + extra).advance(clock)
    }

    private fun moveOn(clock: BrewClock) = copy(
        at = at + 1,
        phase = Phase.Waiting,
        total = steps[at + 1].seconds * 1000L,
        left = steps[at + 1].seconds * 1000L,
        adjusted = false,
        touchedAt = clock.wall(),
    )

    private fun logNow(clock: BrewClock): Map<Int, Int> {
        val now = leftAt(clock.elapsed())
        return if (step.kind != StepKind.Brew || done || now >= total) log else log + (step.index to max(1, wholeSeconds(total - now)))
    }

    /** Секунды по порядку проливов для дневника, у пропущенного 0. [partial]: считать и начатый пролив. */
    fun result(clock: BrewClock, partial: Boolean): List<Int> {
        val all = if (partial) logNow(clock) else log
        return if (all.isEmpty()) emptyList() else (0..all.keys.max()).map { all[it] ?: 0 }
    }

    /** Часы с загрузки телефона после перезагрузки начинаются с нуля, поэтому на диск идёт обычное время. */
    fun toJson(clock: BrewClock): String = JSONObject().apply {
        put("teaId", teaId)
        put("teaName", teaName)
        put("vessel", vessel.name)
        put("volume", volume)
        ownVessel?.let { put("ownVessel", it) }
        grams?.let { put("grams", it) }
        put("at", at)
        put("phase", phase.name)
        put("total", total)
        put("left", left)
        if (running) put("endWall", clock.wall() + endAt - clock.elapsed())
        put("log", JSONObject().apply { log.forEach { (index, seconds) -> put(index.toString(), seconds) } })
        put("adjusted", adjusted)
        put("touchedAt", touchedAt)
        put("once", once)
        put("finished", finished)
        put("rating", rating)
        put("note", note)
        put(
            "steps",
            JSONArray().apply {
                steps.forEach {
                    put(JSONObject().put("kind", it.kind.name).put("seconds", it.seconds).put("index", it.index).put("note", it.note).put("extra", it.extra))
                }
            },
        )
    }.toString()

    companion object {
        /** Короче трёх секунд пролив не запоминаем: это случайное нажатие. */
        const val MIN_SECONDS = 3
        const val MAX_EXTRA_SECONDS = 900
        const val MAX_STEP_MS = BrewTimerService.MAX_SECONDS * 1000L

        /** Шесть часов без проливов: чаепитие забыли закончить. */
        const val IDLE_MS = 6 * 60 * 60 * 1000L

        private fun wholeSeconds(millis: Long) = (millis / 1000.0).roundToInt()

        /** Null: у чая нет времени проливов. */
        fun of(full: TeaFull, clock: BrewClock): BrewSession? {
            val steps = brewSteps(full)
            if (steps.none { it.kind == StepKind.Brew }) return null
            return BrewSession(full.tea.id, full.tea.name, full.tea.vessel, full.tea.volume, full.tea.ownVessel, full.grams, steps, touchedAt = clock.wall())
        }

        /**
         * «Заварить так же»: посуда, вода, граммы и секунды проливов из записи дневника, промывка из карточки.
         * Настройки самого чая не меняются. Null: в записи нет ни одного пролива.
         */
        fun again(full: TeaFull, brew: Brew, clock: BrewClock): BrewSession? {
            val first = brew.seconds.firstOrNull { it > 0 } ?: return null
            val then = full.copy(tea = full.tea.copy(vessel = brew.vessel))
            val notes = if (then.tea.isGongfu) then.tea.gongfuNotes else emptyList()
            var seconds = first
            val brews = brew.seconds.mapIndexed { index, was ->
                // Пропущенный тогда пролив идёт столько же, сколько предыдущий
                if (was > 0) seconds = was
                BrewStep(StepKind.Brew, seconds, index, notes.getOrNull(index).orEmpty())
            }
            val before = brewSteps(then).filter { it.kind != StepKind.Brew }
            return BrewSession(
                full.tea.id, full.tea.name, brew.vessel, brew.volume, brew.ownVessel, brew.grams.takeIf { it > 0 }, before + brews,
                touchedAt = clock.wall(), once = true,
            )
        }

        /** Null: запись испорчена. Лучше начать заново, чем упасть при каждом запуске. */
        fun fromJson(text: String, clock: BrewClock): BrewSession? = runCatching {
            val json = JSONObject(text)
            val list = json.getJSONArray("steps")
            val total = json.getLong("total")
            val log = json.getJSONObject("log")
            BrewSession(
                teaId = json.getLong("teaId"),
                teaName = json.getString("teaName"),
                vessel = Vessel.valueOf(json.getString("vessel")),
                volume = json.getInt("volume"),
                ownVessel = if (json.has("ownVessel")) json.getLong("ownVessel") else null,
                grams = if (json.has("grams")) json.getDouble("grams") else null,
                steps = (0 until list.length()).map { list.getJSONObject(it) }.map {
                    BrewStep(StepKind.valueOf(it.getString("kind")), it.getInt("seconds"), it.getInt("index"), it.getString("note"), it.getBoolean("extra"))
                },
                at = json.getInt("at"),
                phase = Phase.valueOf(json.getString("phase")),
                total = total,
                left = json.getLong("left"),
                // Часы телефона могли перевести: дольше целого шага ждать не заставляем
                endAt = clock.elapsed() + if (json.has("endWall")) (json.getLong("endWall") - clock.wall()).coerceAtMost(total) else 0,
                log = log.keys().asSequence().associate { it.toInt() to log.getInt(it) },
                adjusted = json.getBoolean("adjusted"),
                touchedAt = json.getLong("touchedAt"),
                once = json.optBoolean("once"),
                finished = json.optBoolean("finished"),
                rating = json.optInt("rating"),
                note = json.optString("note"),
            ).also { it.step }
        }.getOrNull()
    }
}
