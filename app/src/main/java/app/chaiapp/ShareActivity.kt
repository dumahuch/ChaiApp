package app.chaiapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import app.chaiapp.core.tea.linkIn

/**
 * Дверь для «Поделиться»: чужому приложению видна только она. Из присланного текста берёт один адрес сайта,
 * передаёт его своему экрану и сразу закрывается, поэтому на экране её не видно.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = if (intent.action == Intent.ACTION_SEND) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() else null
        startActivity(
            Intent(this, MainActivity::class.java)
                // Если приложение уже открыто, придёт в тот же экран, а не откроет второй
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                // Пустая строка: поделились, но адреса в тексте нет
                .putExtra(MainActivity.SHARED_LINK, linkIn(text).orEmpty()),
        )
        finish()
    }
}
