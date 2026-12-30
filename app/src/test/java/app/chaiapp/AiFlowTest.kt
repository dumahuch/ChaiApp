package app.chaiapp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.tea.TeaType
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiKeeper
import app.chaiapp.feature.ask.AskViewModel
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
            forgetCameraFolder()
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
            forgetCameraFolder()
        }
    }).around(rule)

    /** FileProvider помнит папку приложения из прошлой проверки, а у каждой проверки она своя: камера не открывалась. */
    private fun forgetCameraFolder() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }

    private val app get() = rule.activity.application as ChaiApplication
    private val secret = "test-0123456789-abcdef"

    private fun waitFor(text: String, part: Boolean = false) = try {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = part).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) {
        val seen = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        throw AssertionError("Не дождались: «$text». На экране: ${seen.joinToString("; ") { it.config[SemanticsProperties.Text].joinToString(" / ") }}", e)
    }
    private fun waitForPart(text: String) = waitFor(text, part = true)

    /** Модель вне экрана: её фоновую работу в главном потоке надо прокручивать самим. */
    private fun until(done: () -> Boolean) = rule.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        done()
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
        waitForPart("Сервису ИИ уйдёт только то, что выше, без места съёмки.")
        tap("Заполнить карточку")
    }

    @Test
    fun connectAskCheckAndSave() {
        tap("Добавить чай")
        tap("Сфотографировать")
        waitFor("Сначала подключим ИИ")
        tap("Подключить")
        waitFor("Шаг 1 из 3")
        waitFor("Чей ИИ выберешь?")
        tap("Дальше")
        waitFor("Шаг 2 из 3")
        Espresso.pressBack()
        waitFor("Шаг 1 из 3")
        tap("Дальше")
        waitFor("Шаг 2 из 3")
        rule.onNodeWithText("Проверить ключ").assertIsNotEnabled()

        // Ключ не подошёл: он остаётся в поле, причина под ним
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("key", secret))
        ai.keyError = AiError.BadKey
        tap("Вставить")
        waitFor("Последние знаки: cdef")
        tap("Проверить ключ")
        waitFor("Не подошёл. Скопируй ещё раз целиком, без пробелов")
        assertTrue(clipboard.hasPrimaryClip())
        ai.keyError = null
        tap("Проверить ключ")
        waitFor("Шаг 3 из 3")
        assertFalse("ключ убран из буфера обмена", clipboard.hasPrimaryClip())
        rule.onNodeWithText("Готово").assertIsNotEnabled()
        field("Сколько сейчас на счёте, $").performScrollTo().performTextInput("4")
        Espresso.closeSoftKeyboard()
        tap("Готово")

        waitFor("ИИ подключён")
        waitFor("Картинка в коллекции")
        field("Название, если на упаковке его нет").performScrollTo().performTextInput("Дянь Хун")
        waitForPart("4,00 $")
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
        waitFor("ИИ не ответил")
        tap("Заполнить вручную")
        waitFor("Не хватает: типа, времени проливов")
        rule.onNode(hasText("Дянь Хун") and hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun lostPhotoFreesItsPlaceAndCostsNothing() {
        connected()
        val lost = FormState(ask = AskData(waiting = true, pack = "net-takogo.jpg")).with(Field.Name, "Без снимка")
        runBlocking { app.repository.saveDraft(null, lost.toJson()) }
        tap("Без снимка")
        tap("Заполнить карточку")
        waitFor("Запрос не ушёл")
        tap("Повторить")
        waitFor("Снять упаковку")
        assertEquals(0, ai.cards.get())
        assertEquals(4_000_000L, runBlocking { app.repository.prefsNow().ai.balance })
    }

    /** Нажатиями такой черновик не сделать (перед запросом он переписывается), поэтому проверяется сама модель. */
    @Test
    fun unreadableDraftStartsAnewAndStays() {
        connected()
        val broken = runBlocking { app.repository.saveDraft(null, "битый") }
        val typed = FormState(ask = AskData(waiting = true, pack = "net-takogo.jpg")).with(Field.Name, "Дянь Хун")
        lateinit var model: AskViewModel
        rule.runOnUiThread { model = AskViewModel(app.repository, app.ai, app.background, SavedStateHandle(mapOf("made" to broken, "form" to typed.toJson()))) }
        until { model.form != null }
        rule.runOnUiThread { model.startOver() }
        assertNull(model.draftId)
        assertNull("снимок снимают заново", model.form?.ask?.pack)
        assertEquals("название не пропало", "Дянь Хун", model.form?.get(Field.Name))
        rule.runOnUiThread { model.fill() }
        until { model.draftId != null }
        assertNotEquals("новый черновик", broken, model.draftId)
        assertEquals("прежний не тронут", "битый", runBlocking { app.repository.draft(broken)?.form })
    }

    @Test
    fun brokenDraftOnTheShelfOffersAPhotoAndStays() {
        connected()
        val broken = runBlocking { app.repository.saveDraft(null, "битый") }
        tap("Черновик не открывается")
        waitFor("Черновик не открылся")
        // Дальше камера. На Windows FileProvider не выдаёт адрес снимка: androidx.core сравнивает пути только с «/».
        // На телефоне и в облаке пути с «/», там эта часть проверяется
        assumeFalse("камера в проверках не работает на Windows", File.separatorChar == '\\')
        tap("Сфото\u00ADграфи\u00ADровать заново")
        waitFor("Снять упаковку")
        until { shadowOf(rule.activity).peekNextStartedActivityForResult()?.intent?.action == MediaStore.ACTION_IMAGE_CAPTURE }
        assertEquals("прежний не тронут", "битый", runBlocking { app.repository.draft(broken)?.form })
        assertEquals(0, ai.cards.get())
    }

    @Test
    fun cancelKeepsWhatWasTyped() {
        connected()
        askByName("Дянь Хун")
        waitFor("Вспоминаю, как его заваривают")
        Espresso.pressBack()
        waitFor("Отменено. Сервис мог успеть списать деньги, поэтому запрос посчитан")
        waitFor("Дянь Хун")
        Espresso.pressBack()
        waitFor("Осталось в черновиках")
        waitFor("Черновик, ещё не в коллекции")
        // Черновик открывает снова экран с фото, а не пустую форму
        tap("Дянь Хун")
        waitFor("Картинка в коллекции")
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
        rule.onNodeWithText("Изменить карточку").reach(rule).performClick()
        waitFor("Дозаполнить с ИИ")
        rule.onNodeWithText("Дозаполнить с ИИ").reach(rule).performClick()
        waitFor("Вспоминаю, как его заваривают")
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        waitFor("Заполнено 4 поля. Проверь и сохрани")
        rule.onNodeWithContentDescription("2 пролив: 8 с. Вписать число").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Сохранить").performClick()
        waitFor("Сохранено")
        waitFor("Мёд")
    }

    private fun share(link: String) = rule.runOnUiThread {
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, Intent().putExtra(MainActivity.SHARED_LINK, link))
    }

    @Test
    fun sharedPageOpensANewTeaWithItsLink() {
        connected()
        share("https://shop.example/tea?id=7&size=100")
        waitFor("https://shop.example/tea?id=7&size=100")
        waitFor("Готовая")
        rule.onNodeWithText("Заполнить карточку").assertIsEnabled()

        // Без снимка упаковки её предложить не из чего, а сам чай можно
        rule.onNodeWithText("С упаковкой").assertDoesNotExist()
        rule.onNodeWithText("Только чай").performScrollTo().performClick()
        waitFor("ИИ нарисует, как обычно выглядит этот тип. Отдельный платный запрос")
        tap("Заполнить карточку")
        waitFor("Читаю страницу магазина")
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        waitFor("Проверь, всё ли верно")
        rule.waitUntil(10_000) { ai.pictures.get() == 1 }
        assertNull(ai.lastPicture!!.pack)
        // Сайт новый: приложение предлагает его адрес, но само не вписывает
        rule.onNodeWithText("Покупка").reach(rule).performClick()
        waitFor("shop.example")
        rule.onNodeWithText("shop.example").reach(rule).performClick()
        rule.onNode(hasText("shop.example") and hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun sharedPageWithoutAiGoesToTheUsualForm() {
        share("https://shop.example/tea")
        waitFor("Сначала подключим ИИ")
        tap("Заполнить вручную")
        waitFor("Не хватает: названия, типа, времени проливов")
        share("")
        waitFor("В том, чем поделились, нет ссылки на сайт")
    }

    @Test
    fun linkIsPastedInOneTap() {
        connected()
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("text", "просто слова"))
        tap("Добавить чай")
        tap("Сфотографировать")
        waitFor("Вставить ссылку")
        rule.onNodeWithText("Вставить ссылку").performScrollTo().performClick()
        waitFor("В скопированном нет ссылки")
        clipboard.setPrimaryClip(ClipData.newPlainText("text", "Шу пуэр http://shop.example/shu, скидка"))
        rule.onNodeWithText("Вставить ссылку").performScrollTo().performClick()
        waitFor("https://shop.example/shu")
    }
}
