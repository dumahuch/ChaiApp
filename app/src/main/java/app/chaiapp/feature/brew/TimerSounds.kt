package app.chaiapp.feature.brew

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import app.chaiapp.R
import app.chaiapp.core.data.TimerSound

/** Звонок конца шага и его проба в настройках: звучат одинаково. */
object TimerSounds {
    fun raw(sound: TimerSound): Int = when (sound) {
        TimerSound.Chime -> R.raw.timer_chime
        TimerSound.Bowl -> R.raw.timer_bowl
        TimerSound.Drop -> R.raw.timer_drop
    }

    /**
     * [silent]: звонить и в беззвучном режиме. Тогда звук идёт по громкости будильника,
     * иначе по громкости уведомлений и молчит вместе с ними.
     */
    fun attributes(silent: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (silent) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Null: телефон не смог открыть звук. Отыграв, плеер зовёт [onDone], освобождает его вызывающий. */
    fun play(context: Context, sound: TimerSound, silent: Boolean, onDone: () -> Unit): MediaPlayer? =
        MediaPlayer.create(context, raw(sound), attributes(silent), 0)?.apply {
            setOnCompletionListener { onDone() }
            start()
        }
}

/** Проба звука в настройках: играет один раз, следующая проба обрывает эту. */
class PreviewPlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    fun play(sound: TimerSound, silent: Boolean) {
        stop()
        player = TimerSounds.play(context, sound, silent) { stop() }
    }

    fun stop() {
        player?.release()
        player = null
    }
}
