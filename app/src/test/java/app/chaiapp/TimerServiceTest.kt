package app.chaiapp

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.feature.brew.BrewTimer
import app.chaiapp.feature.brew.BrewTimerService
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
        BrewTimerService.start(context, seconds)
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
        service.onDestroy()
        pass(20)
        assertEquals(TimerState.Idle, BrewTimer.state.value)
    }
}
