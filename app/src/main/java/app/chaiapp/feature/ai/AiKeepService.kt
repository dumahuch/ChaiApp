package app.chaiapp.feature.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import app.chaiapp.MainActivity
import app.chaiapp.R

/**
 * Короткая служба на время запроса к ИИ. Без неё Android через несколько секунд после ухода
 * из приложения заморозил бы его, и оплаченный ответ пропал бы. Предел Android для неё около трёх минут.
 */
class AiKeepService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.ai_channel), NotificationManager.IMPORTANCE_LOW))
        runCatching { ServiceCompat.startForeground(this, ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE) }
        if (!wanted) stopSelf()
        return START_NOT_STICKY
    }

    /** Три минуты вышли: служба обязана уйти сама, запрос при этом не обрывается. */
    override fun onTimeout(startId: Int) = stopSelf()

    private fun notification(): Notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.ai_notification))
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .setOngoing(true)
        .build()

    companion object {
        private const val CHANNEL = "ai_wait"
        private const val ID = 3

        @Volatile
        private var wanted = false

        /** Служба приложения: считает запросы, живёт от первого до последнего. */
        fun keeper(context: Context): AiKeeper = object : AiKeeper {
            private val main = Handler(Looper.getMainLooper())
            private var count = 0

            override fun begin() {
                main.post {
                    count++
                    if (wanted) return@post
                    wanted = true
                    // Не дали запустить (приложение уже не на экране): запрос пойдёт и так, просто без подстраховки
                    try {
                        context.startForegroundService(Intent(context, AiKeepService::class.java))
                    } catch (_: IllegalStateException) {
                        wanted = false
                    }
                }
            }

            override fun end() {
                main.post {
                    count--
                    if (count > 0 || !wanted) return@post
                    wanted = false
                    // Остановить до первого уведомления нельзя, Android уронит приложение: служба уйдёт сама
                    main.postDelayed({ if (!wanted) context.stopService(Intent(context, AiKeepService::class.java)) }, STOP_WAIT_MS)
                }
            }
        }

        private const val STOP_WAIT_MS = 1_000L
    }
}
