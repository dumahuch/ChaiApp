package app.chaiapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.chaiapp.core.theme.ChaiTheme

class MainActivity : ComponentActivity() {
    /** Нажали на уведомление таймера: открыть таймер. */
    private var toTimer by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Тёмной темы пока нет: значки системных панелей всегда тёмные
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (savedInstanceState == null) toTimer = intent.getBooleanExtra(OPEN_TIMER, false)
        setContent { ChaiTheme { ChaiApp(toTimer, onTimerOpened = { toTimer = false }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(OPEN_TIMER, false)) toTimer = true
    }

    override fun onStart() {
        super.onStart()
        (application as ChaiApplication).brewing.onVisible()
    }

    override fun onStop() {
        (application as ChaiApplication).brewing.onHidden()
        super.onStop()
    }

    companion object {
        const val OPEN_TIMER = "timer"
    }
}
