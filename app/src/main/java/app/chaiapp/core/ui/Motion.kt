package app.chaiapp.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import app.chaiapp.core.theme.ChaiMotion

/** Два экрана друг через друга не просвечивают: старый гаснет за первую треть, новый проявляется после. */
object ChaiFade {
    const val OUT_MS = ChaiMotion.MOVE * 35 / 100
    val out = fadeOut(tween(OUT_MS, easing = LinearEasing))
    val come = fadeIn(tween(ChaiMotion.MOVE - OUT_MS, OUT_MS))

    /** Смена разделов «Чаи» и «Дневник»: только прозрачность, панель внизу стоит. */
    fun tabs() = come togetherWith out
}
