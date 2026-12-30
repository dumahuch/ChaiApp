package app.chaiapp

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Дизайн-код: свои цвета, размеры и скругления на экранах запрещены, всё из core/theme. */
class DesignRulesTest {
    private val forbidden = listOf(
        Regex("""\bColor\s*\(""") to "свой цвет",
        Regex("""\bColor\.(?!Transparent\b)[A-Z]\w*""") to "свой цвет",
        Regex("""\b\d+(\.\d+)?\.sp\b""") to "свой размер букв",
        Regex("""\bRoundedCornerShape\s*\(""") to "своё скругление",
        Regex("""\b(?!0\.dp)\d+(\.\d+)?\.dp\b""") to "размер без имени",
    )

    @Test
    fun screensUseOnlyTheTheme() {
        val sources = File("src/main/java/app/chaiapp")
        val files = listOf("feature", "core/ui").flatMap { File(sources, it).walk().filter { f -> f.extension == "kt" } }
        assertTrue("файлы экранов не найдены", files.size >= 3)
        val found = files.flatMap { file ->
            file.readLines().flatMapIndexed { number, line ->
                forbidden.filter { it.first.containsMatchIn(line) }.map { "${file.name}:${number + 1} ${it.second}" }
            }
        }
        assertEquals(emptyList<String>(), found)
    }
}
