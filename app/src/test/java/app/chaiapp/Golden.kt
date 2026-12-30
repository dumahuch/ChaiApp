package app.chaiapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue

/**
 * Образцы: как главные экраны выглядят, когда всё верно. Лежат уменьшенными в app/src/test/screens.
 * Есть образец с именем снимка: снимок с ним сверяется. Вид меняли нарочно: `-Precord` пишет образцы заново,
 * и новые надо посмотреть глазами.
 */
object Golden {
    private val folder = File("src/test/screens")
    private val record = System.getProperty("shots.record") == "true"

    /** Во сколько раз образец меньше снимка: мелкая разница в сглаживании букв пропадает. */
    private const val SHRINK = 4

    /** Точка другая, если какой-то цвет ушёл дальше. */
    private const val COLOR = 28

    /** Сколько точек из тысячи может быть другими. */
    private const val PER_MILLE = 5.0

    fun check(name: String, shot: File) {
        val golden = File(folder, "$name.png")
        if (!golden.exists()) return
        val now = shrink(BitmapFactory.decodeFile(shot.path))
        if (record) {
            golden.outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return
        }
        val changed = changed(BitmapFactory.decodeFile(golden.path), now)
        val text = "$name: вид отличается от образца, точек из тысячи: ${"%.1f".format(changed)}. Если так задумано: -Precord"
        // Образцы сняты в облаке. На Windows буквы могут переноситься иначе: там только предупреждение
        if (File.separatorChar == '\\') {
            if (changed > PER_MILLE) println(text)
        } else {
            assertTrue(text, changed <= PER_MILLE)
        }
    }

    private fun shrink(full: Bitmap) = Bitmap.createScaledBitmap(full, full.width / SHRINK, full.height / SHRINK, true)

    /** Сколько точек из тысячи другие. Размер другой: все. */
    private fun changed(old: Bitmap, new: Bitmap): Double {
        if (old.width != new.width || old.height != new.height) return 1000.0
        val a = old.points()
        val b = new.points()
        return a.indices.count { far(a[it], b[it]) } * 1000.0 / a.size
    }

    private fun Bitmap.points() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun far(a: Int, b: Int) =
        abs(Color.red(a) - Color.red(b)) > COLOR || abs(Color.green(a) - Color.green(b)) > COLOR || abs(Color.blue(a) - Color.blue(b)) > COLOR
}
