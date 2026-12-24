package app.chaiapp

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import app.chaiapp.feature.tour.TourChapter
import app.chaiapp.feature.tour.tourSteps
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Объяснение приложения: каждая подсказка должна найти то, на что показывает. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w412dp-h915dp-420dpi")
class TourFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        rule.onNodeWithText(text).performClick()
    }

    private fun title(id: Int) = rule.activity.getString(id)

    /** Идём по всем подсказкам [only] или по всем подряд. */
    private fun walk(only: TourChapter?, pets: Boolean = true) {
        val steps = tourSteps(pets).filter { only == null || it.chapter == only }
        steps.forEachIndexed { index, step ->
            val name = title(step.title)
            waitFor(name)
            runCatching { rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("tour-ready")).fetchSemanticsNodes().isNotEmpty() } }
                .onFailure { throw AssertionError("Подсказка «$name» (${step.targets}) не нашла свою часть экрана") }
            tap(if (index == steps.lastIndex) "Готово" else "Дальше")
        }
    }

    @Test
    fun firstLaunchGoesThroughEveryStep() {
        tap("Покажи")
        walk(null)
        waitFor("Это всё. Повтор лежит в настройках")
        waitFor("Полка пустая")
    }

    @Test
    fun backGoesToTheQuestionAndCrossEndsIt() {
        tap("Покажи")
        waitFor(title(R.string.tour_shelf1))
        tap("Дальше")
        waitFor(title(R.string.tour_shelf2))
        Espresso.pressBack()
        waitFor(title(R.string.tour_shelf1))
        Espresso.pressBack()
        tap("Покажи")
        tap("Пропустить главу")
        waitFor(title(R.string.tour_new1))
        rule.onNodeWithContentDescription("Закрыть объяснение").performClick()
        waitFor("Полка пустая")
        waitFor("Досмотреть можно в настройках")
        // Приложение пересоздали: вопрос не повторяется
        rule.activityRule.scenario.recreate()
        waitFor("Полка пустая")
        assertEquals(0, rule.onAllNodesWithText("Покажи").fetchSemanticsNodes().size)
    }

    @Test
    fun oneChapterFromSettingsReturnsThere() {
        tap("Не надо, разберусь")
        tap("Дневник")
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Настройки").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Настройки").performClick()
        for (chapter in listOf(TourChapter.Card, TourChapter.Timer, TourChapter.Diary)) {
            waitFor("Объяснить приложение")
            rule.onNodeWithText("Объяснить приложение").performScrollTo().performClick()
            waitFor("Всё по порядку")
            rule.onNode(hasText(title(chapter.title)) and hasClickAction()).performScrollTo().performClick()
            walk(chapter)
            waitFor("Объяснить приложение")
        }
    }

    @Test
    fun withoutPetsStepsStillFindTheirPlace() {
        tap("Не надо, разберусь")
        tap("Дневник")
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Настройки").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Настройки").performClick()
        waitFor("Колокольчик")
        rule.onNodeWithText("Питомцы").performScrollTo().performClick()
        waitFor("Объяснить приложение")
        rule.onNodeWithText("Объяснить приложение").performScrollTo().performClick()
        waitFor("Всё по порядку")
        rule.onNodeWithText("Всё по порядку").performScrollTo().performClick()
        walk(null, pets = false)
        waitFor("Это всё")
    }
}
