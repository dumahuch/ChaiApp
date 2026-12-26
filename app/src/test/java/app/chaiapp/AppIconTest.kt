package app.chaiapp

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.feature.settings.AppIcon
import app.chaiapp.feature.settings.AppIconSwitch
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

private val context: Context get() = ApplicationProvider.getApplicationContext()

/** Что телефон поставит на рабочий стол: имена включённых входов. */
private fun launchers(): List<String> = context.packageManager
    .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
    .map { it.activityInfo.name.removePrefix("app.chaiapp.") }

@RunWith(RobolectricTestRunner::class)
class AppIconTest {
    private val switch = AppIconSwitch(context)

    @Test
    fun exactlyOneIconAfterEveryChoice() {
        assertEquals(AppIcon.Cat, switch.current())
        assertEquals(listOf("IconCat"), launchers())
        // По кругу и обратно к коту
        (AppIcon.entries + AppIcon.entries.reversed()).forEach { icon ->
            switch.set(icon)
            assertEquals(icon, switch.current())
            assertEquals(listOf(icon.alias), launchers())
        }
    }

    /** Перенос на новый телефон берёт только перечисленное: дневник и фото, ключ ИИ не берёт. */
    @Test
    fun transferTakesDiaryAndPhotosOnly() {
        val rules = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/xml/data_extraction_rules.xml"))
        fun paths(section: String, tag: String): List<String> {
            val nodes = (rules.getElementsByTagName(section).item(0) as Element).getElementsByTagName(tag)
            return (0 until nodes.length).map { (nodes.item(it) as Element).run { "${getAttribute("domain")}:${getAttribute("path")}" } }
        }
        assertEquals(listOf("database:.", "file:photos/"), paths("device-transfer", "include"))
        assertEquals(emptyList<String>(), paths("cloud-backup", "include"))
        assertEquals(listOf("root", "file", "database", "sharedpref", "external").map { "$it:." }, paths("cloud-backup", "exclude"))
    }
}

/** Выбор значка нажатиями, как у человека. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w412dp-h915dp-420dpi")
class AppIconFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        rule.onNodeWithText(text).performClick()
    }

    @Test
    fun pickInSettings() {
        tap("Не надо, разберусь")
        tap("Дневник")
        waitFor("Дневник")
        rule.onNodeWithContentDescription("Настройки").performClick()
        waitFor("Значок приложения")
        rule.onNodeWithText("Значок приложения").performScrollTo().performClick()
        waitFor("Поставить")
        rule.onNodeWithText("Лэлэ").performScrollTo().performClick()
        // Пока не нажато «Поставить», значок прежний
        assertEquals(listOf("IconCat"), launchers())
        rule.onNodeWithText("Поставить").performScrollTo().performClick()
        rule.waitUntil(10_000) { launchers() == listOf("IconMonkey") }
        waitFor("Лэлэ")
    }
}
