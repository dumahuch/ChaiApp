package app.chaiapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput

/**
 * Долистать, как человек. performScrollTo ставит строку к самому низу, а там поверх неё лежат кнопки экрана:
 * нажатие попало бы в них. Поэтому дальше ведём пальцем, пока строка не поднимется над ними.
 */
fun SemanticsNodeInteraction.reach(rule: ComposeTestRule): SemanticsNodeInteraction {
    runCatching { performScrollTo() }
    repeat(3) {
        val screen = rule.onRoot().fetchSemanticsNode().size
        val row = fetchSemanticsNode().boundsInRoot
        if (row.bottom < screen.height * 0.8f) return this
        rule.onRoot().performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, -screen.height * 0.035f)) }
            advanceEventTime(200)
            up()
        }
        rule.waitForIdle()
    }
    return this
}
