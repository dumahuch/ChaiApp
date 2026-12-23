package app.chaiapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Всё приложение целиком: нажимаем то же, что нажал бы человек. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w412dp-h915dp-420dpi")
class FlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun waitGone(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        rule.onNodeWithText(text).performClick()
    }

    private fun field(label: String) = rule.onNodeWithContentDescription(label)

    @Before
    fun emptyShelf() = waitFor("Полка пустая")

    private fun startForm(name: String) {
        tap("Добавить чай")
        waitFor("Новый чай")
        field("Название").performTextInput(name)
        tap("Выбрать")
        waitFor("Тип чая")
        rule.onNodeWithText("Шу пуэр").performScrollTo().performClick()
        waitGone("Тип чая")
    }

    @Test
    fun addTuneArchiveAndBringBack() {
        tap("Добавить чай")
        waitFor("Новый чай")
        rule.onNodeWithText("Добавить в коллекцию").assertIsNotEnabled()
        rule.onNodeWithText("Не хватает: названия, типа, времени проливов").assertIsDisplayed()
        Espresso.pressBack()
        waitFor("Полка пустая")

        startForm("Лао Ча Тоу")
        field("Упаковка, г").performScrollTo().performTextInput("100")
        rule.onNodeWithText("Добавить в коллекцию").assertIsEnabled().performClick()
        waitFor("Чай добавлен в коллекцию")
        waitFor("Осталось 100 г из 100")

        // Свои граммы: появилась строка с рецептом, отмена возвращает
        rule.onNodeWithContentDescription("Чай: больше").performClick()
        waitFor("По рецепту 6 г")
        waitFor("6,5 г")
        rule.onNodeWithText("Вернуть").performScrollTo().performClick()
        waitGone("Настроено под тебя")
        tap("Отменить")
        waitFor("6,5 г")

        // Вписать объём
        rule.onNodeWithContentDescription("Объём: 100 мл. Вписать число").performScrollTo().performClick()
        waitFor("Сколько воды?")
        field("Объём, мл").performTextInput("150")
        tap("Готово")
        waitFor("150 мл")
        waitFor("По рецепту 9 г")

        // Листаем до конца, как пальцем: строка не должна остаться под кнопкой «Заварить»
        repeat(4) { rule.onRoot().performTouchInput { swipeUp() } }
        rule.onNodeWithText("Убрать в архив").assertIsDisplayed().performClick()
        waitFor("«Лао Ча Тоу» в архиве")
        waitFor("Все чаи в архиве")
        tap("Отменить")
        waitFor("Лао Ча Тоу")
    }

    @Test
    fun draftWaitsOnTheShelf() {
        startForm("Недописанный")
        Espresso.pressBack()
        waitFor("Оставить черновик?")
        tap("Оставить")
        waitFor("Продолжить")
        tap("Недописанный")
        waitFor("Новый чай")
        rule.onNode(hasText("Недописанный") and hasSetTextAction()).assertIsDisplayed()
        // Приложение закрыли и открыли: форма на месте
        rule.activityRule.scenario.recreate()
        waitFor("Новый чай")
        rule.onNode(hasText("Недописанный") and hasSetTextAction()).assertIsDisplayed()
        tap("Отменить")
        tap("Выбросить")
        waitFor("Полка пустая")
    }

    @Test
    fun mistakeIsShownAtItsField() {
        startForm("Ошибка")
        val gongfu = field("Гунфу-метод, проливы в секундах")
        gongfu.performScrollTo().performTextReplacement("10-15, 20")
        rule.onNodeWithText("Добавить в коллекцию").performClick()
        waitFor("Только целые числа через запятую")
        rule.onNodeWithText("Добавить в коллекцию").assertIsNotEnabled()
        gongfu.performTextReplacement("10, 20")
        waitGone("Только целые числа через запятую")
        rule.onNodeWithText("Добавить в коллекцию").assertIsEnabled()
    }
}
