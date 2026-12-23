package app.chaiapp

import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.Vessel
import app.chaiapp.feature.brew.BrewClock
import app.chaiapp.feature.brew.BrewSession
import app.chaiapp.feature.brew.Phase
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.stand.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Поведение чаепития шаг за шагом, без экрана, базы и настоящего времени. */
@RunWith(RobolectricTestRunner::class)
class BrewSessionTest {
    private class Hands(var elapsed: Long = 1_000_000, var wall: Long = 1_798_000_000_000) : BrewClock() {
        override fun elapsed() = elapsed
        override fun wall() = wall
        fun pass(seconds: Number) {
            elapsed += (seconds.toDouble() * 1000).toLong()
            wall += (seconds.toDouble() * 1000).toLong()
        }
    }

    private val clock = Hands()

    /** Шу: промывка 5, отдых 30, проливы 10, 10, 15, 20, 25, 35, 45, 60, 80. */
    private val shu = Samples.teas(clock.wall)[0]
    private fun session() = BrewSession.of(shu, clock)!!
    private fun BrewSession.ring(): BrewSession {
        clock.pass(leftAt(clock.elapsed) / 1000.0)
        return complete(clock)
    }

    private fun BrewSession.toFirstInfusion() = start(clock).ring().advance(clock).ring().advance(clock)

    @Test
    fun stepsFollowTheCard() {
        val steps = session().steps
        assertEquals(listOf(StepKind.Rinse, StepKind.Rest), steps.take(2).map { it.kind })
        assertEquals(listOf(5, 30, 10, 10, 15, 20, 25, 35, 45, 60, 80), steps.map { it.seconds })
        assertEquals("Земля", steps[2].note)
        assertEquals(9, session().planned)
        val tuned = shu.copy(tweaks = listOf(Tweak(1, Vessel.Gaiwan, Tweak.brew(2), 22.0)))
        assertEquals(22, BrewSession.of(tuned, clock)!!.steps[4].seconds)
        assertNull("нет проливов, нет и таймера", BrewSession.of(Samples.many(clock.wall).first { it.tea.gongfu.isEmpty() }, clock))
    }

    @Test
    fun opensQuietAndCountsAfterStart() {
        val opened = session()
        assertFalse(opened.started)
        val running = opened.start(clock)
        assertTrue(running.started)
        clock.pass(2)
        assertEquals(3_000, running.leftAt(clock.elapsed))
        assertEquals(0.4f, running.partAt(clock.elapsed), 0.001f)
        assertEquals("второе касание «Старт» отсчёт не сбивает", running, running.start(clock))
    }

    @Test
    fun pauseHoldsTheTime() {
        var s = session().toFirstInfusion()
        clock.pass(4)
        s = s.pause(clock)
        clock.pass(600)
        assertEquals(6_000, s.leftAt(clock.elapsed))
        s = s.start(clock)
        clock.pass(6)
        assertEquals(mapOf(0 to 10), s.complete(clock).log)
    }

    @Test
    fun wholeSessionIsLogged() {
        var s = session().toFirstInfusion()
        while (s.next != null) s = s.ring().advance(clock)
        s = s.ring()
        assertEquals(listOf(10, 10, 15, 20, 25, 35, 45, 60, 80), s.result(clock, true))
        assertNull(s.next)
    }

    @Test
    fun adjustedTimeIsKeptAndLogged() {
        var s = session().toFirstInfusion()
        clock.pass(3)
        s = s.adjust(5, clock)
        assertEquals(12_000, s.leftAt(clock.elapsed))
        s = s.ring()
        assertTrue(s.adjusted)
        assertEquals(15, s.log[0])
        assertEquals(15, s.step.seconds)
        assertFalse("следующий пролив идёт по рецепту", s.advance(clock).adjusted)
        assertEquals("после звонка время не меняют", s, s.adjust(5, clock))
    }

    @Test
    fun adjustingHasLimits() {
        var s = session().toFirstInfusion()
        repeat(9) { s = s.adjust(-5, clock) }
        assertEquals(1_000, s.leftAt(clock.elapsed))
        repeat(2_000) { s = s.adjust(5, clock) }
        assertEquals(BrewSession.MAX_STEP_MS, s.total)
    }

    @Test
    fun skipLogsOnlyWhatWasPoured() {
        var s = session()
        s = s.skip(clock).skip(clock)
        assertEquals(StepKind.Brew, s.step.kind)
        assertTrue("промывка и отдых не проливы", s.log.isEmpty())
        s = s.skip(clock)
        assertTrue("пролив не начинали", s.log.isEmpty())
        s = s.start(clock)
        clock.pass(7)
        s = s.skip(clock)
        assertEquals(mapOf(1 to 7), s.log)
        assertEquals(Phase.Waiting, s.phase)
        assertEquals("у пропущенного ноль", listOf(0, 7), s.result(clock, true))
    }

    @Test
    fun finishInTheMiddleCountsThePouredOne() {
        var s = session().toFirstInfusion().ring().advance(clock)
        clock.pass(4)
        s = s.pause(clock)
        assertEquals(listOf(10, 4), s.result(clock, partial = true))
        assertEquals(listOf(10), s.result(clock, partial = false))
        assertEquals("«Ещё завариваю»: пролив продолжается", 6_000, s.leftAt(clock.elapsed))
        assertTrue(session().result(clock, true).isEmpty())
    }

    @Test
    fun anotherInfusionGrowsLikeTheRecipe() {
        var s = session().toFirstInfusion()
        assertEquals("посреди рецепта лишний пролив не появится", s, s.another(clock))
        while (s.next != null) s = s.ring().advance(clock)
        s = s.ring().another(clock)
        assertEquals(100, s.step.seconds)
        assertTrue(s.running && s.step.extra)
        assertEquals(9, s.planned)
        assertEquals(10, s.infusions)
        repeat(60) { s = s.ring().another(clock) }
        assertEquals(BrewSession.MAX_EXTRA_SECONDS, s.step.seconds)
    }

    @Test
    fun lateBellKeepsTheRealTime() {
        val s = session().start(clock)
        val rang = clock.wall + 5_000
        clock.pass(3_600)
        assertEquals(rang, s.complete(clock).touchedAt)
    }

    @Test
    fun survivesRestartAndReboot() {
        var s = session().toFirstInfusion().ring().advance(clock).adjust(5, clock)
        clock.pass(5)
        val saved = s.toJson(clock)
        // Телефон перезагрузили: счётчик с загрузки пошёл с нуля, прошло ещё четыре секунды
        clock.elapsed = 9_000
        clock.wall += 4_000
        val back = BrewSession.fromJson(saved, clock)!!
        assertEquals(6_000, back.leftAt(clock.elapsed))
        assertEquals(s.copy(endAt = 0), back.copy(endAt = 0))
        s = s.pause(clock)
        assertEquals(s.copy(endAt = 0), BrewSession.fromJson(s.toJson(clock), clock)!!.copy(endAt = 0))
        clock.wall -= 86_400_000
        assertEquals("часы перевели назад: ждём не дольше шага", 15_000, BrewSession.fromJson(saved, clock)!!.leftAt(clock.elapsed))
        assertNull(BrewSession.fromJson("{испорчено", clock))
    }
}
