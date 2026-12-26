package app.chaiapp

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.data.AiPay
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.core.tea.TeaType
import app.chaiapp.feature.ai.AiKeeper
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ИИ нажатиями, от подключения до чая на полке. Сервис поддельный. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w412dp-h915dp-420dpi")
class AiFlowTest {
    private val ai = FakeAi()
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        private val real = ChaiApplication.makeAi

        override fun before() {
            ChaiApplication.makeAi = { app ->
                val keeper = object : AiKeeper {
                    override fun begin() = Unit
                    override fun end() = Unit
                }
                AiDesk(app.repository, FakeAi.vault(File(app.cacheDir, "vault-${System.nanoTime()}")), ai, app.background, keeper, app::answerWords, app::answerLanguage)
            }
        }

        override fun after() {
            ChaiApplication.makeAi = real
        }
    }).around(rule)

    private val app get() = rule.activity.application as ChaiApplication
    private val secret = "test-0123456789-abcdef"

    private fun waitFor(text: String) = try {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) {
        throw AssertionError("Не дождались: «$text»", e)
    }
    private fun tap(text: String) {
        waitFor(text)
        rule.onNode(hasText(text) and hasClickAction()).performClick()
    }
    private fun field(label: String) = rule.onNode(hasContentDescription(label) and hasSetTextAction())

    @Before
    fun skipTour() = tap("Не надо, разберусь")

    private fun connected(balance: Long = 4_000_000) = runBlocking {
        app.ai.saveKey(secret)
        app.repository.setAiPay(AiPay.Before, balance = balance)
    }

    private fun askByName(name: String) {
        tap("Добавить чай")
        tap("Сфотографировать")
        waitFor("Нужно фото упаковки, название или ссылка")
        rule.onNodeWithText("Заполнить карточку").assertIsNotEnabled()
        field("Название, если на упаковке его нет").performScrollTo().performTextInput(name)
        Espresso.closeSoftKeyboard()
        waitFor("В Gemini уйдёт только то, что выше. Место съёмки из фото убираем")
        tap("Заполнить карточку")
    }

    @Test
    fun connectAskCheckAndSave() {
        tap("Добавить чай")
        tap("Сфотографировать")
        waitFor("Сначала подключим ИИ")
        tap("Подключить")
        waitFor("Шаг 1 из 2")
        rule.onNodeWithText("Проверить ключ").assertIsNotEnabled()

        // Ключ не подошёл: он остаётся в поле, причина под ним
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("key", secret))
        ai.keyError = AiError.BadKey
        tap("Вставить скопированное")
        waitFor("Последние знаки: cdef")
        tap("Проверить ключ")
        waitFor("Не подошёл. Скопируй ещё раз целиком, без пробелов")
        assertTrue(clipboard.hasPrimaryClip())
        ai.keyError = null
        tap("Проверить ключ")
        waitFor("Шаг 2 из 2")
        assertFalse("ключ убран из буфера обмена", clipboard.hasPrimaryClip())
        rule.onNodeWithText("Готово").assertIsNotEnabled()
        field("Сколько сейчас на счёте, $").performScrollTo().performTextInput("4")
        Espresso.closeSoftKeyboard()
        tap("Готово")

        waitFor("ИИ подключён")
        waitFor("Нарисовать картинку")
        waitFor("≈ 4,00 $")
        field("Название, если на упаковке его нет").performScrollTo().performTextInput("Дянь Хун")
        Espresso.closeSoftKeyboard()
        tap("Заполнить карточку")
        waitFor("Вспоминаю, как его заваривают")
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))

        waitFor("Проверь, всё ли верно")
        waitFor("Из знаний ИИ")
        waitFor("Ждут тебя: 3 поля")
        rule.onNodeWithText("Добавить в коллекцию").assertIsEnabled().performClick()
        waitFor("Чай добавлен в коллекцию")
        waitFor("Откуда время и вода")
        rule.onNodeWithText("Откуда время и вода").performScrollTo().assertIsDisplayed()
        assertEquals(3_988_000L, runBlocking { app.repository.prefsNow().ai.balance })
        assertEquals("черновика не осталось", 0, runBlocking { app.repository.drafts.first().size })
    }

    @Test
    fun errorOffersRetryAndManual() {
        connected()
        ai.card = CompletableDeferred(AiResult.Failed(AiError.Network, 0))
        askByName("Дянь Хун")
        waitFor("Нет связи")
        ai.card = CompletableDeferred()
        tap("Повторить")
        waitFor("Вспоминаю, как его заваривают")
        ai.card.complete(AiResult.Failed(AiError.Slow, null))
        waitFor("Gemini не ответил")
        tap("Заполнить вручную")
        waitFor("Не хватает: типа, времени проливов")
        rule.onNode(hasText("Дянь Хун") and hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun cancelKeepsWhatWasTyped() {
        connected()
        askByName("Дянь Хун")
        waitFor("Вспоминаю, как его заваривают")
        Espresso.pressBack()
        waitFor("Отменено. Gemini мог успеть списать деньги, поэтому запрос посчитан")
        waitFor("Дянь Хун")
        Espresso.pressBack()
        waitFor("Осталось в черновиках")
        waitFor("Черновик, ещё не в коллекции")
        // Черновик открывает снова экран с фото, а не пустую форму
        tap("Дянь Хун")
        waitFor("Нарисовать картинку")
    }

    @Test
    fun answerArrivesWhileAppIsRecreated() {
        connected()
        askByName("Дянь Хун")
        waitFor("Вспоминаю, как его заваривают")
        rule.activityRule.scenario.recreate()
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER.copy(low = true), 12_000))
        waitFor("Точно такой чай не нашёлся")
        assertEquals("запрос один", 1, ai.cards.get())
    }

    @Test
    fun emptyPurseStopsAndTopUpHelps() {
        connected(balance = 900_000)
        tap("Добавить чай")
        tap("Сфотографировать")
        waitFor("Денюжка тю-тю")
        tap("Пополнить")
        waitFor("Пополнить счёт Gemini")
        field("Сейчас на счёте, $").performScrollTo().performTextInput("10,5")
        rule.onNode(hasText("Сохранить") and hasClickAction()).performScrollTo().performClick()
        waitFor("≈ 10,50 $")
        rule.onNodeWithText("API-ключ").performScrollTo().performClick()
        waitFor("••••••••cdef")
        tap("Удалить ключ")
        waitFor("Удалить ключ?")
        tap("Удалить")
        waitFor("Заполнит карточку за тебя")
        assertNull(runBlocking { app.ai.key.first { !it.loading }.tail })
    }

    @Test
    fun refillAndRedrawFinishedCard() {
        connected()
        runBlocking {
            app.repository.saveTea(null, null) { old, now ->
                FormState(type = TeaType.Red).with(Field.Name, "Мой чай")
                    .with(Field.Gongfu, "7, 8").toTea(old, now) to emptyList()
            }
        }
        tap("Мой чай")
        waitFor("Изменить карточку")
        rule.onNodeWithText("Изменить карточку").performScrollTo().performClick()
        tap("Дозаполнить с ИИ")
        waitFor("Вспоминаю, как его заваривают")
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        waitFor("Заполнено 4 поля. Проверь и сохрани")
        rule.onNode(hasText("7, 8") and hasSetTextAction()).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Сохранить").performClick()
        waitFor("Сохранено")
        waitFor("Мёд")
    }
}
