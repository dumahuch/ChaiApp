package app.chaiapp

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.chaiapp.core.theme.ChaiTheme
import app.chaiapp.feature.tour.TourScreen
import app.chaiapp.feature.tour.tourSteps
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Снимок каждой подсказки. Файлы: app/build/screenshots/tour-окно-шрифт-номер.png. */
// Android 16: причина у Shots в ScreenshotTest.kt
@Config(sdk = [36])
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TourShots {
    @get:Rule
    val rule = createComposeRule()

    private fun shoot(name: String, vararg scales: Float) {
        var step by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(scales.first())
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                ChaiTheme { key(step, scale) { TourScreen(null, onEnd = {}, from = step) } }
            }
        }
        for (next in scales) {
            for (index in tourSteps(pets = true).indices) {
                scale = next
                step = index
                rule.mainClock.advanceTimeBy(1_500)
                rule.waitForIdle()
                rule.onRoot().captureRoboImage("build/screenshots/tour-$name-$next-${"%02d".format(index + 1)}.png")
            }
        }
    }

    @Test
    @Config(qualifiers = "ru-w412dp-h915dp-420dpi")
    fun phone() = shoot("phone", 1.0f)

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-420dpi")
    fun narrow() = shoot("narrow", 1.0f, 2.0f)

    @Test
    @Config(qualifiers = "ru-w915dp-h412dp-land-420dpi")
    fun wide() = shoot("wide", 1.0f)

    @Test
    @Config(qualifiers = "en-w412dp-h915dp-420dpi")
    fun english() = shoot("english", 1.0f)
}
