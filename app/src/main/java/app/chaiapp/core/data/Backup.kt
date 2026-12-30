package app.chaiapp.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Почему копия не записалась или не прочиталась. */
class BackupFailed(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason { NoSpace, Unwritable, Unreadable }
}

/** Проверенная копия, разложенная во временной папке: можно заменять. */
class Incoming(val snapshot: Snapshot, internal val folder: File)

/**
 * Резервная копия одним файлом: опись `backup.json` и снимки `photos/…`.
 * Замена данных идёт так: копия целиком проверена, нынешнее сохранено рядом, снимки положены,
 * и только потом база меняется одной операцией. Обрыв на любом шаге оставляет прежние данные.
 */
class Backup(
    private val context: Context,
    private val repository: TeaRepository,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private val staging = File(context.cacheDir, "restore")

    /** Что было в телефоне до последнего восстановления. */
    private val previous = File(context.filesDir, "before_restore.zip")

    /** Когда сохранены прежние данные. Null: возвращать нечего. */
    fun previousAt(): Long? = previous.takeIf { it.isFile }?.lastModified()

    /** Записать копию в выбранный человеком файл. Отдаёт размер. */
    suspend fun export(target: Uri): Long = locked {
        val ready = File(context.cacheDir, "copy.zip")
        try {
            // Сначала целиком у себя: ошибка на полпути не оставит человеку обрубок
            guard(BackupFailed.Reason.Unwritable) { ready.outputStream().use { write(it, repository.snapshot(), shrink = true) } }
            try {
                guard(BackupFailed.Reason.Unwritable) {
                    val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("нет доступа")
                    out.use { ready.inputStream().use { input -> input.copyTo(it) } }
                }
            } catch (e: BackupFailed) {
                delete(target)
                throw e
            }
            val bytes = ready.length()
            repository.setCopied(bytes)
            bytes
        } finally {
            ready.delete()
        }
    }

    /** Убрать пустой или неполный файл, который остался после неудачи. */
    private fun delete(target: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
    }

    /** Прочитать и проверить выбранный файл. Ничего в приложении не меняет. */
    suspend fun read(source: Uri): Incoming = locked {
        val local = File(context.cacheDir, "incoming.zip")
        try {
            guard(BackupFailed.Reason.Unreadable) {
                val input = context.contentResolver.openInputStream(source) ?: throw IOException("нет доступа")
                input.use { from -> local.outputStream().use { bounded(from, it, MAX_FILE) } }
            }
            unpack(local)
        } finally {
            local.delete()
        }
    }

    /** То же для прежних данных, сохранённых перед восстановлением. */
    suspend fun readPrevious(): Incoming = locked { unpack(previous) }

    /**
     * Заменить данные копией. Отдаёт true, если прежние данные сохранены и их можно вернуть
     * (пустое приложение сохранять незачем).
     */
    suspend fun apply(incoming: Incoming): Boolean = locked {
        val current = repository.snapshot()
        val keep = !current.isEmpty
        guard(BackupFailed.Reason.Unwritable) {
            if (keep) {
                val next = File(previous.path + ".tmp")
                try {
                    next.outputStream().use { write(it, current, shrink = false) }
                    if (!next.renameTo(previous)) throw IOException("не переименовать")
                } finally {
                    // Не хватило места: обрывок не должен занимать последнее
                    next.delete()
                }
                previous.setLastModified(now())
            }
            incoming.folder.listFiles()?.forEach { photo ->
                val target = repository.photos.file(photo.name)
                if (!target.exists()) {
                    val part = File(target.path + ".part")
                    try {
                        photo.copyTo(part, overwrite = true)
                        if (!part.renameTo(target)) throw IOException("не переименовать")
                    } finally {
                        part.delete()
                    }
                }
            }
        }
        repository.restore(incoming.snapshot)
        incoming.folder.deleteRecursively()
        keep
    }

    private fun write(out: OutputStream, snapshot: Snapshot, shrink: Boolean) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(snapshot.toJson(now()).toByteArray())
            zip.closeEntry()
            for (name in snapshot.photoNames.filter(PHOTO_NAME::matches)) {
                val photo = repository.photos.file(name)
                // Битый снимок пропускаем: из-за него при восстановлении не приняли бы всю копию
                if (!photo.isFile || boundsOf(photo).outWidth <= 0) continue
                zip.putNextEntry(ZipEntry(PHOTOS + name))
                if (!shrink || !shrunk(photo, zip)) photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Крупный снимок уходит в копию уменьшенным, без сведений о месте съёмки. False: уменьшать незачем. */
    private fun shrunk(photo: File, out: OutputStream): Boolean {
        // Рисунок посуды без фона: JPEG залил бы его чёрным, да и крупным он не бывает
        if (isCutout(photo.name)) return false
        val bounds = boundsOf(photo)
        if (max(bounds.outWidth, bounds.outHeight) <= COPY_SIDE) return false
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = COPY_SIDE.toDouble() / max(info.size.width, info.size.height)
                decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
            }
        }.getOrNull() ?: return false
        return bitmap.compress(Bitmap.CompressFormat.JPEG, COPY_QUALITY, out).also { bitmap.recycle() }
    }

    /** Размеры снимка без загрузки. Через поток: он закрывается сразу, и файл можно удалить или заменить. */
    private fun boundsOf(photo: File) = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { bounds ->
        photo.inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
    }

    private fun unpack(file: File): Incoming {
        staging.deleteRecursively()
        // Имя всегда новое: остаток прошлой попытки не должен мешать следующей
        val folder = File(staging, "${now()}-${System.nanoTime()}")
        try {
            if (!folder.mkdirs()) throw IOException("нет временной папки")
            ZipFile(file).use { zip ->
                val manifest = zip.getEntry(MANIFEST) ?: throw BadBackup("нет описи")
                val text = java.io.ByteArrayOutputStream().also { extract(zip, manifest, it, MAX_MANIFEST) }
                // Сначала опись: копии из новой версии скажем об этом, а не назовём её чужой
                val snapshot = snapshotOf(text.toString(Charsets.UTF_8.name()))
                val entries = zip.entries().toList()
                if (entries.size > MAX_ENTRIES) throw BadBackup("слишком много файлов")
                val wanted = snapshot.photoNames
                var total = 0L
                for (entry in entries) {
                    if (entry.name == MANIFEST) continue
                    val name = entry.name.removePrefix(PHOTOS)
                    if (!entry.name.startsWith(PHOTOS) || !PHOTO_NAME.matches(name)) throw BadBackup("посторонний файл")
                    if (name !in wanted) continue
                    val photo = File(folder, name)
                    photo.outputStream().use { total += extract(zip, entry, it, MAX_PHOTO) }
                    if (total > MAX_FILE) throw BadBackup("слишком большая")
                    if (boundsOf(photo).outWidth <= 0) throw BadBackup("вместо снимка не картинка")
                }
                return Incoming(snapshot, folder)
            }
        } catch (e: Exception) {
            folder.deleteRecursively()
            throw when {
                e is CancellationException || e is BadBackup || e is NewerBackup -> e
                e.isNoSpace() -> BackupFailed(BackupFailed.Reason.NoSpace, e)
                else -> BadBackup("файл не разобрать", e)
            }
        }
    }

    /** Один файл из архива, с пределом размера и сверкой контрольной суммы. */
    private fun extract(zip: ZipFile, entry: ZipEntry, out: OutputStream, limit: Long): Long {
        val sum = CRC32()
        val size = zip.getInputStream(entry).use { bounded(it, out, limit, sum) }
        if (entry.crc != -1L && sum.value != entry.crc) throw BadBackup("повреждён ${entry.name}")
        return size
    }

    private fun bounded(from: InputStream, to: OutputStream, limit: Long, sum: CRC32? = null): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = from.read(buffer)
            if (read < 0) return total
            total += read
            if (total > limit) throw BadBackup("слишком большой файл")
            sum?.update(buffer, 0, read)
            to.write(buffer, 0, read)
        }
    }

    private inline fun <T> guard(reason: BackupFailed.Reason, work: () -> T): T = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: BadBackup) {
        throw e
    } catch (e: Exception) {
        throw BackupFailed(if (e.isNoSpace()) BackupFailed.Reason.NoSpace else reason, e)
    }

    private fun Throwable.isNoSpace(): Boolean = generateSequence(this) { it.cause }.any { it.message?.contains("ENOSPC") == true }

    /** По одной работе с копией за раз и не на главном потоке. */
    private suspend fun <T> locked(work: suspend () -> T): T = withContext(Dispatchers.IO) { lock.withLock { work() } }

    private companion object {
        const val MANIFEST = "backup.json"
        const val PHOTOS = "photos/"
        const val COPY_SIDE = 1280
        const val COPY_QUALITY = 85
        const val MAX_MANIFEST = 20L * 1024 * 1024
        const val MAX_PHOTO = 10L * 1024 * 1024
        const val MAX_FILE = 1024L * 1024 * 1024
        const val MAX_ENTRIES = 20_000
    }
}
