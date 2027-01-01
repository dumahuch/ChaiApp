package app.chaiapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.theme.ChaiTheme
import app.chaiapp.feature.settings.AppLanguageSwitch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageSwitch.wrapContext(newBase))
    }

    /** Нажали на уведомление таймера: открыть таймер. */
    private var toTimer by mutableStateOf(false)

    /** Поделились страницей чая: адрес или пустая строка, если адреса не нашлось. */
    private var shared by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Тёмной темы пока нет: значки системных панелей всегда тёмные
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (savedInstanceState == null) read(intent)
        setContent { ChaiTheme { ChaiApp(toTimer, onTimerOpened = { toTimer = false }, shared = shared, onSharedOpened = { shared = null }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        if (intent.getBooleanExtra(OPEN_TIMER, false)) toTimer = true
        // Открыть приложение с такой пометкой может кто угодно, поэтому адрес проверяется и здесь
        intent.getStringExtra(SHARED_LINK)?.let { shared = linkIn(it).orEmpty() }
    }

    override fun onStart() {
        super.onStart()
        (application as ChaiApplication).brewing.onVisible()
        // Приложение могло жить в памяти несколько дней
        (application as ChaiApplication).updates?.checkDaily()
    }

    override fun onStop() {
        (application as ChaiApplication).brewing.onHidden()
        super.onStop()
    }

    companion object {
        const val OPEN_TIMER = "timer"
        const val SHARED_LINK = "link"
    }
}
