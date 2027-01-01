package app.chaiapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.BACKUP_FORMAT
import app.chaiapp.core.data.Backup
import app.chaiapp.core.data.BackupFailed
import app.chaiapp.core.data.BadBackup
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.Draft
import app.chaiapp.core.data.Incoming
import app.chaiapp.core.data.NewerBackup
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.Setting
import app.chaiapp.core.data.Snapshot
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.TimerSound
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.data.snapshotOf
import app.chaiapp.core.data.toJson
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Резервная копия: всё возвращается как было, а плохой файл и обрыв ничего не портят. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private var now = 1_798_000_000_000
    private val photos = PhotoStore(context)
    private val repository = TeaRepository(db, photos) { now }
    private val backup = Backup(context, repository) { now }
    private val file = File(context.cacheDir, "test-copy.zip")

    /** Все поля не по умолчанию: пропущенное в описи поле сразу видно по неравенству. */
    private val tea = Tea(
        id = 3, name = "Лао Ча Тоу «№1»", type = TeaType.Shu, status = TeaStatus.Archive, createdAt = 11, lastBrewAt = 12,
        ratingCount = 2, ratingSum = 9, tempMin = 90, tempMax = 98, rinses = 2, rinseSec = 7, restSec = 40,
        gongfu = listOf(5, 10, 20), gongfuNotes = listOf("Мёд", "", "Дерево"), western = listOf(60, 90),
        gongfuRatio = 6.5, westernRatio = 1.5, taste = listOf("орех", "сухофрукты"), region = "Юньнань",
        processing = "выдержка", bestVessel = "исин", note = "две\nстроки", photo = "one.jpg", vessel = Vessel.Yixing,
        gaiwanVolume = 110, yixingVolume = 120, westernVolume = 300,
        numbersFrom = NumbersFrom.Page, numbersEdited = true, sources = listOf("https://shop.example/tea"), ownVessel = 6, ownVolumes = mapOf(6L to 130, 5L to 90), palate = listOf(3, 2, 1, 0, 1, 1),
    )
    private val gone = tea.copy(id = 7, name = "Удалённый", status = TeaStatus.Gone, photo = null, lastBrewAt = null, gongfuRatio = null, westernRatio = null, ownVessel = null, ownVolumes = emptyMap(), palate = emptyList())
    private val original = Snapshot(
        teas = listOf(tea, gone),
        packs = listOf(Pack(2, 3, 100.0, 42.5, 12.3, "₽", "2019", "Лавка", "https://shop.example/tea"), Pack(5, 3, 50.0, 50.0, null, "€", "", "")),
        tweaks = listOf(Tweak(3, Vessel.Yixing, Tweak.RINSE, 9.0)),
        brews = listOf(
            Brew(4, 3, 100, Vessel.Yixing, 120, 6.5, listOf(5, 10), 5, "хорошо", true, 6.5),
            Brew(9, 7, 200, Vessel.Gaiwan, 100, 5.0, emptyList(), 0, "", false, null, 5),
        ),
        vessels = listOf(
            OwnVessel(5, "Разбитая", VesselKind.Glass, true, 90, 13, VesselPick.Shot, "four.jpg", null, true),
            OwnVessel(6, "Селадон", VesselKind.Yixing, true, 130, 14, VesselPick.Art, "four.jpg", "five.webp"),
        ),
        drafts = listOf(Draft(8, 300, """{"version":1,"photo":"two.jpg","pack":"three.jpg","values":{}}""")),
        settings = listOf(Setting("currency", "₽"), Setting("pets", "0"), Setting("timer_sound", "Bowl"), Setting("timer_silent", "0"), Setting("toad", "17")),
    )

    @Before
    fun fill() {
        runBlocking { repository.restore(original) }
        picture("one.jpg", 800, 600)
        picture("two.jpg", 40, 30)
        picture("three.jpg", 40, 30)
        picture("four.jpg", 40, 30)
        photos.file("five.webp").outputStream().use { Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        file.delete()
    }

    @After
    fun close() = db.close()

    private fun picture(name: String, width: Int, height: Int) {
        photos.file(name).outputStream().use { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private suspend fun export() = backup.export(Uri.fromFile(file))
    private suspend fun read() = backup.read(Uri.fromFile(file))

    private suspend fun wipe() {
        repository.restore(Snapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
        photos.file("one.jpg").delete()
        photos.file("two.jpg").delete()
    }

    private fun sorted(s: Snapshot) = s.copy(settings = s.settings.sortedBy { it.name })

    private suspend inline fun <reified T : Exception> refuses(work: () -> Unit): T {
        try {
            work()
        } catch (e: Exception) {
            if (e is T) return e
            throw e
        }
        fail("должно было не получиться: ${T::class.simpleName}")
        throw AssertionError()
    }

    private fun zip(vararg entries: Pair<String, ByteArray>) = ZipOutputStream(file.outputStream()).use { out ->
        entries.forEach { (name, bytes) ->
            out.putNextEntry(ZipEntry(name))
            out.write(bytes)
            out.closeEntry()
        }
    }

    private fun manifest(snapshot: Snapshot = original) = "backup.json" to snapshot.toJson(now).toByteArray()

    /** Плохой файл: отказ, а в приложении всё на месте. */
    private suspend inline fun <reified T : Exception> rejected() {
        refuses<T> { read() }
        assertEquals(sorted(original), sorted(repository.snapshot()))
    }

    @Test
    fun everythingComesBack() = runBlocking {
        val bytes = export()
        assertEquals(file.length(), bytes)
        assertEquals(now, repository.prefsNow().copiedAt)
        ZipFile(file).use { zip -> assertEquals(listOf("backup.json", "photos/five.webp", "photos/four.jpg", "photos/one.jpg", "photos/three.jpg", "photos/two.jpg"), zip.entries().toList().map { it.name }.sorted()) }

        wipe()
        val incoming = read()
        assertEquals(1, incoming.snapshot.shownTeas)
        assertEquals("чтение ничего не меняет", 0, repository.teas.first().size)
        assertFalse("пустое приложение сохранять незачем", backup.apply(incoming))
        assertNull(backup.previousAt())

        assertEquals(sorted(original), sorted(repository.snapshot()))
        assertTrue(photos.file("one.jpg").isFile && photos.file("two.jpg").isFile)
        val prefs = repository.prefsNow()
        assertEquals(TimerSound.Bowl, prefs.sound)
        assertFalse(prefs.silent)
        assertFalse(prefs.pets)
        assertEquals("₽", prefs.currency)
        assertEquals("сведения о копии остаются за телефоном", now, prefs.copiedAt)
        // После восстановления новые чаи получают свободные номера
        repository.saveBrewSession(null)
        assertEquals(17, repository.toad.first())
    }

    @Test
    fun currentDataIsKeptAndCanBeBroughtBack() = runBlocking {
        export()
        val later = original.copy(teas = original.teas + tea.copy(id = 20, name = "Новый", photo = "three.jpg"))
        repository.restore(later)
        picture("three.jpg", 50, 50)
        repository.saveBrewSession("{}")

        assertTrue(backup.apply(read()))
        assertEquals(sorted(original), sorted(repository.snapshot()))
        assertNull("начатое чаепитие не переезжает", repository.brewSession())
        assertNotNull(backup.previousAt())

        photos.file("three.jpg").delete()
        assertTrue(backup.apply(backup.readPrevious()))
        assertEquals(sorted(later), sorted(repository.snapshot()))
        assertTrue(photos.file("three.jpg").isFile)
    }

    @Test
    fun bigPhotoShrinksInTheCopyButNotInTheKeptData() = runBlocking {
        picture("one.jpg", 1600, 1200)
        val before = photos.file("one.jpg").readBytes()
        export()
        photos.file("one.jpg").delete()
        backup.apply(read())
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        photos.file("one.jpg").inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
        assertEquals(1280, bounds.outWidth)

        // Прежние данные сохраняются без потерь
        photos.file("one.jpg").writeBytes(before)
        backup.apply(read())
        photos.file("one.jpg").delete()
        backup.apply(backup.readPrevious())
        assertArrayEquals(before, photos.file("one.jpg").readBytes())
    }

    @Test
    fun cutOffFileIsRefused() = runBlocking {
        export()
        val bytes = file.readBytes()
        for (part in listOf(0, 10, bytes.size / 2, bytes.size - 1)) {
            file.writeBytes(bytes.copyOf(part))
            rejected<BadBackup>()
        }
    }

    @Test
    fun damagedFileIsRefused() = runBlocking {
        export()
        val bytes = file.readBytes()
        // Портим сжатую опись сразу после её заголовка
        for (at in 45..60) bytes[at] = (bytes[at].toInt() xor 0x55).toByte()
        file.writeBytes(bytes)
        rejected<BadBackup>()
    }

    @Test
    fun foreignFilesAreRefused() = runBlocking {
        file.writeText("обычный текст")
        rejected<BadBackup>()
        zip("readme.txt" to "привет".toByteArray())
        rejected<BadBackup>()
        zip("backup.json" to """{"app":"Other","format":1}""".toByteArray())
        rejected<BadBackup>()
        zip("backup.json" to "не json".toByteArray())
        rejected<BadBackup>()
        zip(manifest(), "evil.sh" to ByteArray(3))
        rejected<BadBackup>()
        zip(manifest(), "photos/../../databases/chai.db" to ByteArray(3))
        rejected<BadBackup>()
        zip(manifest(), "photos/one.jpg" to "не картинка".toByteArray())
        rejected<BadBackup>()
    }

    @Test
    fun brokenLinksAndNamesAreRefused() = runBlocking {
        val bad = listOf(
            original.copy(packs = listOf(Pack(2, 99, 1.0, 1.0))),
            original.copy(teas = listOf(tea, tea)),
            original.copy(teas = listOf(tea.copy(photo = "../../x.jpg"), gone)),
            original.copy(drafts = listOf(Draft(8, 1, """{"photo":"../chai.db"}"""))),
            original.copy(vessels = original.vessels.map { it.copy(art = "../chai.webp") }),
            original.copy(vessels = original.vessels.take(1)),
            original.copy(vessels = original.vessels.map { it.copy(gone = true) }),
            original.copy(vessels = original.vessels.map { it.copy(volume = 0) }),
            original.copy(teas = listOf(tea, gone.copy(vessel = Vessel.MugGongfu))),
        )
        for (snapshot in bad) {
            zip(manifest(snapshot))
            rejected<BadBackup>()
        }
    }

    /** Копия из 0.2: своей посуды и страниц магазина в ней ещё нет. */
    @Test
    fun copyFromTheOldAppStillOpens() = runBlocking {
        val old = original.copy(
            teas = original.teas.map { it.copy(ownVessel = null, ownVolumes = emptyMap()) }, packs = original.packs.map { it.copy(link = "") },
            brews = original.brews.map { it.copy(ownVessel = null) }, vessels = emptyList(),
        )
        val json = JSONObject(old.toJson(now)).put("format", 1).apply { remove("vessels") }
        json.getJSONArray("teas").let { list -> for (i in 0 until list.length()) list.getJSONObject(i).apply { remove("ownVolumes") } }
        json.getJSONArray("packs").let { list -> for (i in 0 until list.length()) list.getJSONObject(i).remove("link") }
        zip("backup.json" to json.toString().toByteArray())
        backup.apply(read())
        assertEquals(sorted(old), sorted(repository.snapshot()))
    }

    @Test
    fun copyFromNewerAppSaysSo() = runBlocking {
        val newer = original.toJson(now).replace("\"format\":$BACKUP_FORMAT", "\"format\":${BACKUP_FORMAT + 1}")
        zip("backup.json" to newer.toByteArray(), "new-things/a.bin" to ByteArray(3))
        rejected<NewerBackup>()
    }

    @Test
    fun manifestKeepsEveryField() {
        assertEquals(original, snapshotOf(original.toJson(now)))
    }

    @Test
    fun interruptedReplaceLeavesOldData() = runBlocking {
        // Запись без чая проходит мимо проверки и роняет замену на середине, когда старое уже стёрто
        val broken = original.copy(teas = listOf(gone), packs = emptyList(), tweaks = emptyList(), brews = listOf(original.brews.first()))
        val folder = File(context.cacheDir, "broken").apply { mkdirs() }
        refuses<Exception> { backup.apply(Incoming(broken, folder)) }
        assertEquals(sorted(original), sorted(repository.snapshot()))
    }

    @Test
    fun failedSaveDoesNotCountAsCopy() = runBlocking {
        val error = refuses<BackupFailed> { backup.export(Uri.fromFile(File(context.cacheDir, "нет/такой/папки.zip"))) }
        assertEquals(BackupFailed.Reason.Unwritable, error.reason)
        assertNull(repository.prefsNow().copiedAt)
    }

    @Test
    fun unreadableSourceIsNotCalledForeign() = runBlocking {
        val error = refuses<BackupFailed> { backup.read(Uri.fromFile(File(context.cacheDir, "нет.zip"))) }
        assertEquals(BackupFailed.Reason.Unreadable, error.reason)
    }

    @Test
    fun brokenOwnPhotoDoesNotSpoilTheWholeCopy() = runBlocking {
        // Телефон выключился на записи снимка: файл есть, а картинки в нём нет
        photos.file("one.jpg").writeBytes(ByteArray(0))
        photos.file("two.jpg").writeText("обрывок")
        export()
        assertEquals(sorted(original), sorted(read().snapshot))
    }

    @Test
    fun absurdNumbersAreRefused() = runBlocking {
        val brew = original.brews.first()
        val bad = listOf(
            original.copy(teas = listOf(tea.copy(rinses = 1_000_000_000), gone)),
            original.copy(teas = listOf(tea.copy(yixingVolume = 0), gone)),
            original.copy(packs = listOf(Pack(2, 3, -5.0, 1.0))),
            original.copy(brews = listOf(brew.copy(rating = 1_000_000))),
            original.copy(brews = listOf(brew.copy(volume = 0))),
            original.copy(brews = listOf(brew.copy(at = Long.MAX_VALUE))),
        )
        for (snapshot in bad) {
            zip(manifest(snapshot))
            rejected<BadBackup>()
        }
    }
}
