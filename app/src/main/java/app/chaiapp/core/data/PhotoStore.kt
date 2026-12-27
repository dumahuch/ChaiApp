package app.chaiapp.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Свои фотографии чая. Снимок пережимается: так он занимает доли мегабайта,
 * а место съёмки и прочие сведения из файла не попадают в приложение.
 */
class PhotoStore(private val context: Context) {
    private val folder = File(context.filesDir, "photos").apply { mkdirs() }
    private val camera = File(context.cacheDir, "camera").apply { mkdirs() }

    fun file(name: String) = File(folder, name)

    /** Null: файл не картинка или его не прочитать. */
    suspend fun import(uri: Uri): String? = save(ImageDecoder.createSource(context.contentResolver, uri))

    private suspend fun save(source: ImageDecoder.Source): String? = withContext(Dispatchers.IO) {
        val name = "${UUID.randomUUID()}.jpg"
        val target = file(name)
        runCatching {
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toDouble() / longest
                    decoder.setTargetSize(
                        max(1, (info.size.width * scale).toInt()),
                        max(1, (info.size.height * scale).toInt()),
                    )
                }
            }
            target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) }
            name
        }.onFailure { target.delete() }.getOrNull()
    }

    /** Картинка от ИИ. Пережимается так же, как снимок: заодно проверено, что это картинка. */
    suspend fun store(bytes: ByteArray): String? = save(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))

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
        const val QUALITY = 86
        const val KEEP_MS = 24 * 60 * 60 * 1000L
    }
}
