package app.chaiapp

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.feature.settings.AppLanguage
import app.chaiapp.feature.settings.AppLanguageSwitch
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

class AppLanguageUnitTest {
    @Test
    fun parsesTags() {
        assertEquals(AppLanguage.System, AppLanguage.ofTag(""))
        assertEquals(AppLanguage.System, AppLanguage.ofTag("fr"))
        assertEquals(AppLanguage.Russian, AppLanguage.ofTag("ru"))
        assertEquals(AppLanguage.Russian, AppLanguage.ofTag("ru-RU"))
        assertEquals(AppLanguage.English, AppLanguage.ofTag("en"))
        assertEquals(AppLanguage.English, AppLanguage.ofTag("en-US"))
    }

    @Test
    fun localeConfigHasEnAndRu() {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/xml/locales_config.xml"))
        val nodes = doc.getElementsByTagName("locale")
        val locales = (0 until nodes.length).map {
            (nodes.item(it) as Element).getAttribute("android:name")
        }
        assertEquals(listOf("en", "ru"), locales)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "ru-w412dp-h915dp-420dpi")
class AppLanguageLegacyTest {
    @Test
    fun savesAndReadsOnApi32() {
        val context = ApplicationProvider.getApplicationContext<ChaiApplication>()
        assertEquals(AppLanguage.System, AppLanguageSwitch.current(context))
        AppLanguageSwitch.set(context, AppLanguage.English)
        assertEquals(AppLanguage.English, AppLanguageSwitch.current(context))
        AppLanguageSwitch.set(context, AppLanguage.Russian)
        assertEquals(AppLanguage.Russian, AppLanguageSwitch.current(context))
        AppLanguageSwitch.set(context, AppLanguage.System)
        assertEquals(AppLanguage.System, AppLanguageSwitch.current(context))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w412dp-h915dp-420dpi")
@OptIn(ExperimentalTestApi::class)
class SettingsLanguageAndAboutFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntil(10_000) {
        rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        waitFor(text)
        rule.onNodeWithText(text).performClick()
    }

    @Test
    fun opensLanguageAndAboutSheets() {
        tap("Не надо, разберусь")
        tap("Дневник")
        waitFor("Дневник")
        rule.onNodeWithContentDescription("Настройки").performClick()

        waitFor("Язык")
        rule.onNodeWithText("Язык").performScrollTo().performClick()
        waitFor("English")
        rule.onNodeWithText("Русский").performClick()

        waitFor("О приложении")
        rule.onNodeWithText("О приложении").performScrollTo().performClick()
        waitFor("ChaiApp")
        waitFor("Страница на GitHub")
    }
}
