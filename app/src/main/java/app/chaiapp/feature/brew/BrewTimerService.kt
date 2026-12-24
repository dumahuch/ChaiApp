package app.chaiapp.feature.brew

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import app.chaiapp.ChaiApplication
import app.chaiapp.MainActivity
import app.chaiapp.R
import app.chaiapp.core.data.Prefs
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Служба отсчёта. Запускается только с видимого экрана: тогда Android 17 разрешает ей звук
 * в фоне без права на точный будильник. Звук и то, слышен ли он в беззвучном режиме, берутся
 * из настроек. Процессор не засыпает, пока идёт отсчёт (WakeLock с пределом).
 */
class BrewTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdown: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var player: MediaPlayer? = null
    private var lastStartId = 0
    private var texts: RingTexts? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action != ACTION_START) {
            getSystemService(NotificationManager::class.java).cancel(ID_DONE)
            finish()
            BrewTimer.set(TimerState.Idle)
            return START_NOT_STICKY
        }
        // Прежняя служба могла закрыться уже после нового запуска и сбросить отметку
        active = true
        createChannels()
        // Время вышло, пока служба запускалась: Android всё равно ждёт от неё уведомления, а звонок идёт сразу
        val endAt = intent.getLongExtra(EXTRA_END_AT, 0)
        val duration = (endAt - SystemClock.elapsedRealtime()).coerceIn(0, MAX_SECONDS * 1000L)
        texts = RingTexts.from(intent)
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

    private suspend fun ring(endAt: Long) {
        val late = SystemClock.elapsedRealtime() - endAt
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        BrewTimer.set(TimerState.Done(late, screenOn))
        val brewing = (application as ChaiApplication).brewing
        brewing.settle()
        // Таймер и так перед глазами: уведомление поверх него только мешает
        if (!brewing.visible) getSystemService(NotificationManager::class.java).notify(ID_DONE, done())

        // Настройки читаются в самом конце: поменял звук во время отсчёта, прозвучит новый
        val prefs = runCatching { (application as ChaiApplication).repository.prefsNow() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(Prefs())
        player = TimerSounds.play(this, prefs.sound, prefs.silent) { finish() }
        if (player == null) finish()
    }

    private fun finish() {
        releaseResources()
        countdown?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // С номером: если следующий пролив уже запускают, служба останется жить, иначе Android уронит приложение
        stopSelf(lastStartId)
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
        active = false
        super.onDestroy()
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, getString(R.string.timer_channel), NotificationManager.IMPORTANCE_LOW),
        )
        // Без своего звука: его играет сама служба
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, getString(R.string.timer_done_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) },
        )
    }

    private fun running(duration: Long): Notification =
        Notification.Builder(this, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(texts?.running ?: getString(R.string.timer_running_title))
            .setContentText(texts?.tea)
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
            .setContentTitle(texts?.done ?: getString(R.string.timer_done_title))
            .setContentText(texts?.doneText)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.OPEN_TIMER, texts != null),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val ACTION_START = "app.chaiapp.timer.START"
        private const val ACTION_STOP = "app.chaiapp.timer.STOP"
        private const val EXTRA_END_AT = "endAt"
        private const val CHANNEL_RUNNING = "brew_running"
        private const val CHANNEL_DONE = "brew_done"
        private const val ID_RUNNING = 1
        private const val ID_DONE = 2
        private const val TICK_MS = 500L
        private const val WAKE_MARGIN_MS = 15_000L
        const val MAX_SECONDS = 60 * 60

        /** Служба запущена или запускается. */
        private var active = false

        /**
         * [endAt]: когда звонить, по часам SystemClock.elapsedRealtime.
         * false: Android не дал запустить службу (например, приложение уже не на экране).
         */
        fun start(context: Context, endAt: Long, texts: RingTexts? = null): Boolean = try {
            val intent = Intent(context, BrewTimerService::class.java).setAction(ACTION_START).putExtra(EXTRA_END_AT, endAt)
            texts?.into(intent)
            context.startForegroundService(intent)
            active = true
            true
        } catch (_: IllegalStateException) {
            false
        }

        /** Приложение открыли: «Пора сливать» в шторке больше не нужно. */
        fun hideDone(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID_DONE)

        /**
         * Остановка идёт той же дорогой, что и запуск, и поэтому всегда приходит после него.
         * Если убить службу до её первого уведомления, Android уронит приложение.
         */
        fun stop(context: Context) {
            BrewTimer.set(TimerState.Idle)
            if (!active) return
            val intent = Intent(context, BrewTimerService::class.java)
            try {
                context.startService(intent.setAction(ACTION_STOP))
            } catch (_: IllegalStateException) {
                context.stopService(intent)
            }
        }
    }
}

/** Слова для уведомлений: пока чай настаивается и когда пора сливать. */
class RingTexts(val running: String, val done: String, val tea: String, val doneText: String) {
    fun into(intent: Intent) {
        intent.putExtra(RUNNING, running).putExtra(DONE, done).putExtra(TEA, tea).putExtra(DONE_TEXT, doneText)
    }

    companion object {
        private const val RUNNING = "running"
        private const val DONE = "done"
        private const val TEA = "tea"
        private const val DONE_TEXT = "doneText"

        fun from(intent: Intent): RingTexts? {
            return RingTexts(
                intent.getStringExtra(RUNNING) ?: return null,
                intent.getStringExtra(DONE) ?: return null,
                intent.getStringExtra(TEA) ?: return null,
                intent.getStringExtra(DONE_TEXT) ?: return null,
            )
        }
    }
}
