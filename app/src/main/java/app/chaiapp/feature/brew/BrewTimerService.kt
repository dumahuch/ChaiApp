package app.chaiapp.feature.brew

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import app.chaiapp.MainActivity
import app.chaiapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Служба отсчёта. Запускается только с видимого экрана: тогда Android 17 разрешает ей звук
 * в фоне без права на точный будильник. Звук идёт по громкости будильника, поэтому слышен
 * и в беззвучном режиме. Процессор не засыпает, пока идёт отсчёт (WakeLock с пределом).
 */
class BrewTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdown: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val seconds = intent?.getIntExtra(EXTRA_SECONDS, 0) ?: 0
        if (intent?.action != ACTION_START || seconds !in 1..MAX_SECONDS) {
            finish()
            BrewTimer.set(TimerState.Idle)
            return START_NOT_STICKY
        }
        createChannels()
        val duration = seconds * 1000L
        val endAt = SystemClock.elapsedRealtime() + duration
        // ServiceCompat сам убирает тип, которого Android 12 и 13 ещё не знают
        ServiceCompat.startForeground(this, ID_RUNNING, running(duration), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        getSystemService(NotificationManager::class.java).cancel(ID_DONE)

        releaseResources()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChaiApp:brew")
            .apply { acquire(duration + WAKE_MARGIN_MS) }
        BrewTimer.set(TimerState.Running(endAt))

        countdown?.cancel()
        countdown = scope.launch {
            // Шагами, чтобы не зависеть от того, стоят ли часы delay во сне
            while (true) {
                val left = endAt - SystemClock.elapsedRealtime()
                if (left <= 0) break
                delay(left.coerceAtMost(TICK_MS))
            }
            ring(endAt)
        }
        return START_NOT_STICKY
    }

    private fun ring(endAt: Long) {
        val late = SystemClock.elapsedRealtime() - endAt
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        BrewTimer.set(TimerState.Done(late, screenOn))
        getSystemService(NotificationManager::class.java).notify(ID_DONE, done())

        val alarm = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        player = MediaPlayer.create(this, R.raw.timer_chime, alarm, 0)?.apply {
            setOnCompletionListener { finish() }
            start()
        }
        if (player == null) finish()
    }

    private fun finish() {
        releaseResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseResources() {
        player?.release()
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        scope.cancel()
        releaseResources()
        super.onDestroy()
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, getString(R.string.timer_channel), NotificationManager.IMPORTANCE_LOW),
        )
        // Без своего звука: звук играет служба по громкости будильника
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, getString(R.string.timer_done_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) },
        )
    }

    private fun running(duration: Long): Notification =
        Notification.Builder(this, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.timer_running_title))
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(System.currentTimeMillis() + duration)
            .setShowWhen(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun done(): Notification =
        Notification.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.timer_done_title))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val ACTION_START = "app.chaiapp.timer.START"
        private const val EXTRA_SECONDS = "seconds"
        private const val CHANNEL_RUNNING = "brew_running"
        private const val CHANNEL_DONE = "brew_done"
        private const val ID_RUNNING = 1
        private const val ID_DONE = 2
        private const val TICK_MS = 500L
        private const val WAKE_MARGIN_MS = 15_000L
        const val MAX_SECONDS = 60 * 60

        /** false: Android не дал запустить службу (например, приложение уже не на экране). */
        fun start(context: Context, seconds: Int): Boolean = try {
            context.startForegroundService(
                Intent(context, BrewTimerService::class.java).setAction(ACTION_START).putExtra(EXTRA_SECONDS, seconds),
            )
            true
        } catch (e: IllegalStateException) {
            false
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BrewTimerService::class.java))
            BrewTimer.set(TimerState.Idle)
        }
    }
}
