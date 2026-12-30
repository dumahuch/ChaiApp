package app.chaiapp.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Картинка без фона: стоит прямо на листе. Остальные с фоном, им нужна рамка. */
fun isCutout(photo: String) = photo.endsWith(".webp")

/**
 * Свои фотографии чая. Снимок пережимается: так он занимает доли мегабайта,
 * а место съёмки и прочие сведения из файла не попадают в приложение.
 */
class PhotoStore(private val context: Context) {
    private val folder = File(context.filesDir, "photos").apply { mkdirs() }
    private val camera = File(context.cacheDir, "camera").apply { mkdirs() }

    fun file(name: String) = File(folder, name)

    /** Null: файл не картинка или его не прочитать. */
    suspend fun import(uri: Uri): String? = save(ImageDecoder.createSource(context.contentResolver, uri), MAX_SIDE)

    /** Снимок своей посуды или картинка без фона: прозрачность сохраняется, см. [isCutout]. */
    suspend fun importVessel(uri: Uri): String? = saveVessel(ImageDecoder.createSource(context.contentResolver, uri))

    /** Рисунок посуды от ИИ. */
    suspend fun storeVessel(bytes: ByteArray): String? = saveVessel(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))

    private suspend fun saveVessel(source: ImageDecoder.Source): String? = withContext(Dispatchers.IO) {
        val name = UUID.randomUUID().toString()
        runCatching {
            val bitmap = decode(source, VESSEL_SIDE)
            val clear = trimmed(bitmap)
            // Прозрачные уголки в JPEG стали бы чёрными
            val solid = if (clear != null || !bitmap.hasAlpha()) bitmap else {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(Color.WHITE) }.drawBitmap(bitmap, 0f, 0f, null) }
            }
            val target = file(if (clear == null) "$name.jpg" else "$name.webp")
            runCatching {
                target.outputStream().use {
                    check(if (clear == null) solid.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) else clear.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it))
                }
            }.onFailure { target.delete() }.getOrThrow()
            target.name
        }.getOrNull()
    }

    /** Картинка без пустых полей вокруг, квадратная. Null: фон не прозрачный. */
    private fun trimmed(bitmap: Bitmap): Bitmap? {
        if (!bitmap.hasAlpha()) return null
        val w = bitmap.width
        val h = bitmap.height
        val points = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        var empty = 0
        for (i in points.indices) {
            val alpha = points[i] ushr 24
            if (alpha < 128) empty++
            if (alpha > 8) {
                val x = i % w
                val y = i / w
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        // Скруглённые углы снимка экрана ещё не «без фона», а совсем пустая картинка ничего не покажет
        if (right < 0 || empty < points.size * MIN_EMPTY) return null
        val side = max(right - left + 1, bottom - top + 1)
        val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(square).drawBitmap(bitmap, -left + (side - (right - left + 1)) / 2f, -top + (side - (bottom - top + 1)).toFloat(), null)
        return square
    }

    private fun decode(source: ImageDecoder.Source, side: Int): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = max(info.size.width, info.size.height)
        if (longest > side) {
            val scale = side.toDouble() / longest
            decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
        }
    }

    private suspend fun save(source: ImageDecoder.Source, side: Int): String? = withContext(Dispatchers.IO) {
        val name = "${UUID.randomUUID()}.jpg"
        val target = file(name)
        runCatching {
            val bitmap = decode(source, side)
            target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) }
            name
        }.onFailure { target.delete() }.getOrNull()
    }

    /** Картинка от ИИ. Пережимается так же, как снимок: заодно проверено, что это картинка. */
    suspend fun store(bytes: ByteArray): String? = save(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), MAX_SIDE)

    /** Снимок целиком, для запроса к ИИ. Null: файла уже нет или он пуст. */
    suspend fun read(name: String?): ByteArray? = withContext(Dispatchers.IO) {
        name?.let { runCatching { file(it).readBytes() }.getOrNull()?.takeIf { bytes -> bytes.isNotEmpty() } }
    }

    /** Есть ли что читать под этим именем. */
    fun has(name: String) = file(name).length() > 0

    /** Место, куда камера положит снимок. Старый снимок камеры больше не нужен. */
    fun cameraTarget(): Uri {
        camera.listFiles()?.forEach { it.delete() }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", File(camera, "shot.jpg"))
    }

    /** Убрать снимки, на которые никто не ссылается. Свежие не трогаем: форма ещё может быть открыта. */
    suspend fun clean(used: Set<String>, now: Long) = withContext(Dispatchers.IO) {
        folder.listFiles()?.filter { it.name !in used && now - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        Unit
    }

    private companion object {
        const val MAX_SIDE = 1600

        /** Посуду крупнее 168 dp не показывают, но по снимку ещё рисует ИИ. */
        const val VESSEL_SIDE = 1024

        /** Какая часть картинки должна быть пустой, чтобы считать её картинкой без фона. */
        const val MIN_EMPTY = 0.05
        const val QUALITY = 86
        const val KEEP_MS = 24 * 60 * 60 * 1000L
    }
}
