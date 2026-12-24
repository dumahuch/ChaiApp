package app.chaiapp

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.feature.brew.BrewTimer
import app.chaiapp.feature.brew.BrewTimerService
import app.chaiapp.feature.brew.RingTexts
import app.chaiapp.feature.brew.TimerState
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Проверяет логику отсчёта. Как ведёт себя настоящий телефон во сне, отсюда не видно. */
@RunWith(RobolectricTestRunner::class)
class TimerServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun reset() = BrewTimer.set(TimerState.Idle)

    private fun startService(seconds: Int): BrewTimerService {
        BrewTimerService.start(context, SystemClock.elapsedRealtime() + seconds * 1000L)
        val intent: Intent = shadowOf(context as android.app.Application).nextStartedService
        val controller = Robolectric.buildService(BrewTimerService::class.java, intent).create()
        controller.startCommand(0, 1)
        return controller.get()
    }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    @Test
    fun runsThenRings() {
        val service = startService(10)
        assertTrue(BrewTimer.state.value is TimerState.Running)
        assertNotNull(shadowOf(service).lastForegroundNotification)

        pass(9)
        assertTrue(BrewTimer.state.value is TimerState.Running)

        pass(2)
        val done = BrewTimer.state.value as TimerState.Done
        assertTrue("опоздание ${done.lateMillis}", done.lateMillis in 0..1000)
        val shown = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue(shown.any { it.channelId == "brew_done" })
    }

    @Test
    fun stopCancels() {
        val service = startService(10)
        BrewTimerService.stop(context)
        // Остановка приходит службе той же дорогой, что и запуск
        service.onStartCommand(shadowOf(context as android.app.Application).nextStartedService, 0, 2)
        assertTrue(shadowOf(service).isStoppedBySelf)
        pass(20)
        assertEquals(TimerState.Idle, BrewTimer.state.value)
    }

    @Test
    fun nextInfusionIsNotKilledByTheOldBell() {
        val service = startService(3)
        pass(4)
        BrewTimerService.start(context, SystemClock.elapsedRealtime() + 20_000)
        service.onStartCommand(shadowOf(context as android.app.Application).nextStartedService, 0, 2)
        pass(10)
        assertTrue("новый отсчёт идёт", BrewTimer.state.value is TimerState.Running)
        pass(11)
        assertTrue(BrewTimer.state.value is TimerState.Done)
    }

    @Test
    fun notificationNamesTheTeaAndTheStep() {
        val texts = RingTexts("Пролив 3 из 9", "Пора сливать", "Мэнхай", "Мэнхай, пролив 3 из 9")
        BrewTimerService.start(context, SystemClock.elapsedRealtime() + 5_000, texts)
        val intent = shadowOf(context as android.app.Application).nextStartedService
        val service = Robolectric.buildService(BrewTimerService::class.java, intent).create().startCommand(0, 1).get()
        assertEquals("Пролив 3 из 9", shadowOf(service).lastForegroundNotification.extras.getString("android.title"))
        pass(6)
        val done = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.first { it.channelId == "brew_done" }
        assertEquals("Мэнхай, пролив 3 из 9", done.extras.getString("android.text"))
    }

    @Test
    fun ringNoteGoesAwayWhenTheAppIsOpened() {
        startService(3)
        pass(4)
        val manager = shadowOf(context.getSystemService(NotificationManager::class.java))
        assertTrue(manager.allNotifications.any { it.channelId == "brew_done" })
        (context as ChaiApplication).brewing.onVisible()
        pass(1)
        assertTrue("«Пора сливать» не висит в шторке", manager.allNotifications.none { it.channelId == "brew_done" })
    }
}
