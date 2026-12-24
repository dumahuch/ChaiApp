package app.chaiapp

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.Vessel
import app.chaiapp.feature.brew.BrewClock
import app.chaiapp.feature.brew.BrewNote
import app.chaiapp.feature.brew.BrewOpening
import app.chaiapp.feature.brew.Brewing
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.stand.Samples
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Чаепитие вместе с настоящей базой: выгрузка приложения, забытый чай, двойное нажатие. */
@RunWith(RobolectricTestRunner::class)
class BrewingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private var skew = 0L
    private val clock = object : BrewClock() {
        override fun wall() = 1_798_000_000_000 + SystemClock.elapsedRealtime() + skew
    }
    private val repository = TeaRepository(db, PhotoStore(context)) { clock.wall() }
    private val background = CoroutineScope(Dispatchers.Default)
    private val main = CoroutineScope(Dispatchers.Main)

    @After
    fun close() = db.close()

    /** Главный поток теста крутим сами, пока [ready] не станет правдой. */
    private fun until(what: String, ready: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!ready()) {
            assertTrue("не дождались: $what", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun <T> onMain(block: suspend () -> T): T {
        val job: Deferred<T> = main.async { block() }
        until("действие") { job.isCompleted }
        return runBlocking { job.await() }
    }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private fun brewing() = Brewing(context, repository, background, clock).also { b -> until("чтение") { b.ready.value } }

    /** Первый чай стенда: промывка 5, отдых 30, проливы с десяти секунд. */
    private fun fill() = runBlocking {
        repository.replaceAll(Samples.teas(clock.wall()), emptyList())
        repository.teas.first().associate { it.tea.name to it.tea.id }
    }

    private fun Brewing.brewFirst(teaId: Long) {
        assertTrue(onMain { open(teaId) } is BrewOpening.Ready)
        skip()
        skip()
        start()
        pass(11)
        assertTrue(session.value!!.done)
    }

    private fun savedText() = runBlocking { repository.brewSession() }

    @Test
    fun survivesTheProcess() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val first = brewing()
        first.brewFirst(tea)
        until("запись") { savedText()?.contains("Done") == true }
        // Android выгрузил приложение, человек вернулся
        val second = brewing()
        assertEquals(first.session.value!!.copy(endAt = 0), second.session.value!!.copy(endAt = 0))
        second.advance()
        until("запись") { savedText()?.contains("Running") == true }
        // Отсчёт кончился, пока приложения не было
        pass(60)
        val third = brewing()
        third.onVisible()
        until("звонок") { third.session.value!!.done }
        assertEquals(mapOf(0 to 10, 1 to 10), third.session.value!!.log)
    }

    @Test
    fun forgottenBrewSavesItself() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val brewing = brewing()
        brewing.brewFirst(tea)
        val finished = brewing.session.value!!.touchedAt
        skew += 5 * HOUR
        brewing.onVisible()
        pass(1)
        assertNotNull("пять часов ещё ждём", brewing.session.value)
        skew += 2 * HOUR
        brewing.rating = true
        brewing.onVisible()
        pass(1)
        assertNotNull("человек как раз ставит оценку", brewing.session.value)
        brewing.rating = false
        brewing.onVisible()
        until("само записалось") { brewing.session.value == null }
        val entry = runBlocking { repository.diary.first().single().brew }
        assertTrue(entry.auto)
        assertEquals(0, entry.rating)
        assertEquals("время последнего пролива, а не возвращения", finished, entry.at)
        assertEquals("Шу «Мэнхай»", (onMain { brewing.notes.first() } as BrewNote.AutoSaved).teaName)
    }

    @Test
    fun emptyForgottenBrewLeavesNoTrace() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val brewing = brewing()
        onMain { brewing.open(tea) }
        brewing.start()
        pass(6)
        skew += 7 * HOUR
        brewing.onVisible()
        until("ушло") { brewing.session.value == null }
        assertTrue(runBlocking { repository.diary.first() }.isEmpty())
    }

    @Test
    fun doubleTapWritesOneEntry() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val brewing = brewing()
        brewing.brewFirst(tea)
        assertTrue(brewing.finish())
        val answers = mutableListOf<Any?>()
        repeat(2) { main.launch { answers += brewing.record(5, "") } }
        until("оба ответа") { answers.size == 2 }
        assertEquals(1, answers.count { it != null })
        assertEquals(1, runBlocking { repository.diary.first() }.size)
        until("начатое чаепитие стёрто") { savedText() == null }
    }

    @Test
    fun anotherTeaDoesNotReplaceTheStartedOne() {
        val ids = fill()
        val brewing = brewing()
        val shu = ids.getValue("Шу «Мэнхай»")
        val red = ids.getValue("Дянь Хун")
        onMain { brewing.open(shu) }
        assertTrue("не начали, можно сменить", onMain { brewing.open(red) } is BrewOpening.Ready)
        assertEquals(red, brewing.session.value!!.teaId)
        val seen = brewing.session.value
        onMain { brewing.open(shu) }
        brewing.leave(seen)
        assertNotNull("старый экран не закрывает новый чай", brewing.session.value)
        brewing.brewFirst(shu)
        val busy = onMain { brewing.open(red) } as BrewOpening.Busy
        assertEquals("Шу «Мэнхай»", busy.teaName)
        assertFalse(busy.running)
        assertTrue("свой чай открывается дальше", onMain { brewing.open(shu) } is BrewOpening.Ready)
        assertEquals(1, brewing.session.value!!.brewed)
        assertNull(brewing.skip())
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
    }

    @Test
    fun repeatKeepsTheTeaAsItWas() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val entry = runBlocking {
            val brew = Brew(teaId = tea, at = clock.wall(), vessel = Vessel.Yixing, volume = 140, grams = 8.0, seconds = listOf(12, 0, 22))
            repository.recordBrew(brew)
            repository.diary.first().single().brew.id
        }
        val before = runBlocking { repository.tea(tea)!! }
        val brewing = brewing()
        assertTrue(onMain { brewing.again(entry) } is BrewOpening.Ready)
        val session = brewing.session.value!!
        assertEquals(Triple(Vessel.Yixing, 140, 8.0), Triple(session.vessel, session.volume, session.grams))
        assertEquals("пропущенный идёт как предыдущий", listOf(12, 12, 22), session.steps.filter { it.kind == StepKind.Brew }.map { it.seconds })

        // Подвинутое время при повторе чаю не запоминается
        brewing.skip()
        brewing.skip()
        brewing.adjust(5)
        brewing.start()
        pass(18)
        assertTrue(brewing.session.value!!.done)
        until("запись") { savedText()?.contains("Done") == true }
        assertEquals(before, runBlocking { repository.tea(tea)!! })
        assertTrue("перечитанное чаепитие всё ещё повтор", brewing().session.value!!.once)

        // Начатое молча не заменяется
        assertTrue(onMain { brewing.again(entry) } is BrewOpening.Busy)
    }

    @Test
    fun typedRatingSurvivesTheNight() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val first = brewing()
        first.brewFirst(tea)
        val rated = runBlocking { repository.tea(tea)!!.tea.ratingCount }
        assertTrue(first.finish())
        first.jot(4, "мёд и дерево")
        until("запись") { savedText()?.contains("мёд") == true }
        // Экран оценки оставили на ночь, Android закрыл приложение
        skew += 9 * HOUR
        val second = brewing()
        second.onVisible()
        until("само записалось") { second.session.value == null }
        val entry = runBlocking { repository.diary.first().single().brew }
        assertEquals(4 to "мёд и дерево", entry.rating to entry.note)
        assertEquals(rated + 1, runBlocking { repository.tea(tea)!!.tea.ratingCount })
    }

    @Test
    fun finishedHalfwayInfusionIsNotLost() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val first = brewing()
        assertTrue(onMain { first.open(tea) } is BrewOpening.Ready)
        first.skip()
        first.skip()
        first.start()
        pass(6)
        assertTrue(first.finish())
        until("запись") { savedText()?.contains("\"finished\":true") == true }
        skew += 9 * HOUR
        val second = brewing()
        second.onVisible()
        until("само записалось") { second.session.value == null }
        assertEquals(listOf(6), runBlocking { repository.diary.first().single().brew.seconds })
    }

    @Test
    fun brewingOnAfterRatingScreenIsNotFinished() {
        val tea = fill().getValue("Шу «Мэнхай»")
        val brewing = brewing()
        brewing.brewFirst(tea)
        brewing.finish()
        brewing.jot(5, "ещё налью")
        brewing.advance()
        assertFalse(brewing.session.value!!.finished)
        assertEquals("набранное ждёт следующей оценки", "ещё налью", brewing.session.value!!.note)
    }
}
