package app.chaiapp

import android.app.NotificationManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
    fun emptyShelf() {
        // Первый запуск: вопрос про объяснение
        tap("Не надо, разберусь")
        waitFor("Полка пустая")
    }

    private fun startForm(name: String) {
        tap("Добавить чай")
        tap("Заполнить вручную")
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
        tap("Заполнить вручную")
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

    /** Время идёт и для часов телефона, и для экрана. */
    private fun pass(seconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        rule.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun brewRateAndFindItInTheDiary() {
        shadowOf(rule.activity.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        startForm("Лао Ча Тоу")
        field("Упаковка, г").performScrollTo().performTextInput("20")
        tap("Добавить в коллекцию")
        waitFor("Осталось 20 г из 20")
        tap("Заварить")

        // Открыли и передумали: ничего не начато
        waitFor("Промывка")
        Espresso.pressBack()
        waitFor("Осталось 20 г из 20")
        tap("Заварить")

        // Уведомления закрыты: петушок спрашивает один раз
        tap("Старт")
        waitFor("Петушку завязали клюв")
        tap("Заварить так")
        waitFor("Пауза")
        pass(6)
        tap("Дать листу отдохнуть")
        waitFor("Лист отдыхает")
        pass(31)
        tap("Вода налита, старт")

        // Своё время первого пролива запоминается, отмена его возвращает
        waitFor("Пролив 1 из 9")
        tap("+ 5 с")
        pass(16)
        waitFor("Запомнено: 1-й пролив 15 с")
        tap("Отменить")
        waitFor("Время осталось прежним")

        // Ушли к полке: круглая кнопка помнит про чай
        Espresso.pressBack()
        waitFor("К таймеру, Готов")
        tap("К таймеру, Готов")
        tap("Вода налита, старт")
        waitFor("Пролив 2 из 9")
        pass(4)
        tap("Пропустить")
        waitFor("2-й пролив записан: 4 с")
        tap("Старт")
        waitFor("Пролив 3 из 9")
        tap("Закончить")

        // Из окна «Назад» ведёт к таймеру
        waitFor("Чаепитие окончено")
        Espresso.pressBack()
        waitGone("Чаепитие окончено")
        waitFor("Пролив 3 из 9")
        tap("Закончить")
        tap("Оценить")

        // «Ещё завариваю» и обратно
        waitFor("Как тебе чай?")
        rule.onNodeWithText("Сохранить в дневник").assertIsNotEnabled()
        Espresso.pressBack()
        waitFor("Пролив 3 из 9")
        tap("Закончить")
        tap("Оценить")
        waitFor("Как тебе чай?")
        field("Заметка").performScrollTo().performTextInput("Какао")
        rule.onNodeWithContentDescription("4 из 5, вкусно").performScrollTo().performClick()
        waitFor("Вкусно")
        rule.onNodeWithText("Сохранить в дневник").assertIsEnabled().performClick()

        // Из двадцати граммов ушло шесть: хватит на две заварки
        waitFor("«Лао Ча Тоу»: осталось на 2 заварки")
        waitFor("Какао")
        rule.onNodeWithContentDescription("4 из 5, вкусно").assertIsDisplayed()
        tap("Новая пачка")
        waitFor("Добавить к остатку")
    }

    @Test
    fun unratedBrewCanBeRatedLater() {
        startForm("Термос")
        tap("Добавить в коллекцию")
        waitFor("Чай добавлен в коллекцию")
        tap("Заварить")
        repeat(2) { tap("Пропустить") }
        tap("Старт")
        pass(11)
        // Приложение пересоздали посреди чаепития
        rule.activityRule.scenario.recreate()
        waitFor("Готово, сливай")
        tap("Закончить")
        waitFor("Чаепитие окончено")
        tap("Оценить позже")
        waitFor("Записано. Оценить можно в дневнике")
        tap("Оценить")
        waitFor("Оценка")
        rule.onNodeWithContentDescription("5 из 5, отлично").performClick()
        waitFor("Отлично")
        // «Назад» правку не теряет
        Espresso.pressBack()
        waitFor("Сохранено")
        waitGone("Оценить")
        rule.onNodeWithContentDescription("5 из 5, отлично").assertIsDisplayed()
    }

    @Test
    fun diaryEntryRepeatsDeletesAndComesBack() {
        startForm("Лао Ча Тоу")
        field("Упаковка, г").performScrollTo().performTextInput("50")
        tap("Добавить в коллекцию")
        waitFor("Осталось 50 г из 50")
        tap("Заварить")
        repeat(2) { tap("Пропустить") }
        tap("Старт")
        pass(11)
        tap("Закончить")
        tap("Оценить")
        waitFor("Как тебе чай?")
        rule.onNodeWithContentDescription("5 из 5, отлично").performScrollTo().performClick()
        tap("Сохранить в дневник")

        // Жаба и неделя, запись открывается целиком
        waitFor("Жаба знакомится")
        waitFor("Вся история")
        tap("Лао Ча Тоу")
        waitFor("Удалить запись")
        rule.onNodeWithText("Заварить так же").performScrollTo().performClick()
        // Повтор начинается с промывки, как и обычное чаепитие
        waitFor("Промывка")
        Espresso.pressBack()
        waitFor("Вся история")

        tap("Лао Ча Тоу")
        waitFor("Удалить запись")
        rule.onNodeWithText("Удалить запись").performScrollTo().performClick()
        waitFor("Запись удалена, 6 г снова в остатке")
        // Записей не было и не стало: снова кот
        waitFor("Дневник пустой")
        tap("Отменить")
        waitFor("Жаба знакомится")

        tap("Вся история")
        waitFor("История")
        waitFor("Нажми на день со следом от чашки")
        rule.onNodeWithContentDescription("Сегодня, записей: 1").performClick()
        tap("Лао Ча Тоу")
        tap("Открыть чай")
        waitFor("Из дневника")
        // Листаем до конца: под кнопкой «Заварить» строка не нажмётся
        repeat(4) { rule.onRoot().performTouchInput { swipeUp() } }
        rule.onNodeWithText("Все чаепития с этим чаем").performClick()
        waitFor("Чаепития")
        waitFor("Сначала вкусные")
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
    fun brokenDraftStaysInSightUntilDeleted() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ChaiApplication
        runBlocking { app.repository.saveDraft(null, "битый") }
        tap("Черновик не открывается")
        // Без ключа ИИ вместо снимка предлагается форма
        waitFor("Черновик не открылся")
        rule.onNodeWithText("Заполнить вручную").assertIsDisplayed()
        tap("Удалить черновик")
        waitFor("Запись повредилась, прочитать её не получится. Удалить черновик?")
        tap("Оставить")
        waitGone("Запись повредилась, прочитать её не получится. Удалить черновик?")
        tap("Удалить черновик")
        waitFor("Оставить")
        tap("Удалить")
        waitFor("Полка пустая")
    }

    @Test
    fun averagesNoteOpensAndLeavesWithOwnNumbers() {
        startForm("Средние")
        val more = "У сортов бывают свои: сверься с производителем или подбери по вкусу."
        rule.onNodeWithText(more).assertDoesNotExist()
        rule.onNodeWithText("Средние для этого типа").performScrollTo().performClick()
        waitFor(more)
        field("Вода от, °C").performScrollTo().performTextReplacement("80")
        waitGone("Средние для этого типа")
        waitGone(more)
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

    private fun tapLabel(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription(text).performClick()
    }

    private fun cat(shown: Boolean) = rule.waitUntil(10_000) {
        rule.onAllNodesWithContentDescription("Кот с чайным листом на полке").fetchSemanticsNodes().isNotEmpty() == shown
    }

    @Test
    fun settingsChangeTheApp() {
        tap("Дневник")
        cat(shown = true)
        tapLabel("Настройки")
        waitFor("Колокольчик")

        // Звук: шторка остаётся открытой, чтобы послушать следующий
        tap("Звук")
        waitFor("Звук таймера")
        tap("Поющая чаша")
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Поющая чаша").fetchSemanticsNodes().size == 2 }
        Espresso.pressBack()
        waitGone("Звук таймера")

        rule.onNodeWithText("Звучать в беззвучном режиме").assertIsOn().performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Звучать в беззвучном режиме").assertIsOff() }.isSuccess }

        rule.onNodeWithText("Валюта").performScrollTo().performClick()
        tap("₽ · Рубль")
        waitFor("₽")

        rule.onNodeWithText("Резервная копия").performScrollTo().performClick()
        waitFor("Ещё не было")
        Espresso.pressBack()

        waitFor("Поющая чаша")
        rule.onNodeWithText("Питомцы").performScrollTo().assertIsOn().performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Питомцы").assertIsOff() }.isSuccess }
        Espresso.pressBack()

        // Без питомцев нет ни кота на экране, ни кота в словах
        cat(shown = false)
        tap("Чаи")
        waitFor("Добавь первый, хватит названия и типа")
    }
}
