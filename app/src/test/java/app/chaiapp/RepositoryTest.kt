package app.chaiapp

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.volume
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.stand.Samples
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Настоящая база на компьютере: сохранение, правка, пачки, черновики, фото. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private var now = 1_798_000_000_000
    private val repository = TeaRepository(db, PhotoStore(context)) { now }

    @After
    fun close() = db.close()

    private fun form(name: String = "Дянь Хун") = FormState().with(Field.Name, name).withType(TeaType.Red) { "$it" }.with(Field.PackGrams, "100")

    private suspend fun save(form: FormState, id: Long? = null, draft: Long? = null) =
        repository.saveTea(id, draft) { old, time -> form.toTea(old, time) to form.toPacks(old?.packs.orEmpty(), "€") }

    @Test
    fun teaIsSavedAndReadBack() = runBlocking {
        val full = repository.tea(save(form().with(Field.GongfuNotes, "Мёд\n\nСолод")))!!
        assertEquals(listOf(10, 10, 15, 20, 30, 40, 60), full.tea.gongfu)
        assertEquals(listOf("Мёд", "", "Солод"), full.tea.gongfuNotes)
        assertEquals(100.0, full.left, 0.0)
        assertEquals(5.0, full.grams!!, 0.0)
        assertEquals(1, repository.teas.first().size)
    }

    @Test
    fun editKeepsHistoryAndDropsOnlyStaleTweaks() = runBlocking {
        val id = save(form())
        repository.setGrams(id, 6.0)
        val before = repository.tea(id)!!
        assertEquals(6.0, before.grams!!, 0.0)
        now += 1000
        save(FormState.edit(before) { "$it" }.with(Field.Name, "Дянь Хун «Золотой»"), id)
        val renamed = repository.tea(id)!!
        assertEquals("Дянь Хун «Золотой»", renamed.tea.name)
        assertEquals(before.tea.createdAt, renamed.tea.createdAt)
        assertEquals("имя сменили, граммы свои", 6.0, renamed.grams!!, 0.0)
        save(FormState.edit(renamed) { "$it" }.with(Field.GongfuRatio, "4"), id)
        assertEquals("рецепт сменили, поправка ушла", 4.0, repository.tea(id)!!.grams!!, 0.0)
        assertEquals("пачка не удвоилась", 1, repository.tea(id)!!.packs.size)
    }

    @Test
    fun fastTapsAreAllCounted() = runBlocking {
        val id = save(form())
        repeat(5) { repository.stepVolume(id, 1) }
        repeat(2) { repository.stepGrams(id, 1) }
        val full = repository.tea(id)!!
        assertEquals(150, full.tea.volume)
        assertEquals(8.5, full.grams!!, 0.0)
        val gone = repository.resetTweaks(id)
        assertEquals(7.5, repository.tea(id)!!.grams!!, 0.0)
        repository.restoreTweaks(gone)
        assertEquals(8.5, repository.tea(id)!!.grams!!, 0.0)
    }

    @Test
    fun resetTouchesOnlyTheCurrentVessel() = runBlocking {
        val id = save(form())
        repository.setGrams(id, 7.0)
        repository.setVessel(id, Vessel.Western)
        repository.setGrams(id, 6.0)
        repository.resetTweaks(id)
        assertEquals(listOf(Tweak.GRAMS), repository.tea(id)!!.tweaks.map { it.step })
        assertEquals(Vessel.Gaiwan, repository.tea(id)!!.tweaks.single().vessel)
    }

    @Test
    fun newPackReplacesEmptyOnesAndBringsTheTeaBack() = runBlocking {
        val id = save(form())
        repository.addPack(id, Pack(grams = 50.0, currency = "€"))
        assertEquals(150.0, repository.tea(id)!!.left, 0.0)
        save(FormState.edit(repository.tea(id)!!) { "$it" }.with(Field.Left, "0"), id)
        assertEquals(0.0, repository.tea(id)!!.left, 0.0)
        repository.setStatus(id, TeaStatus.Archive)
        repository.addPack(id, Pack(grams = 25.0, currency = "€"))
        val full = repository.tea(id)!!
        assertEquals(listOf(25.0), full.packs.map { it.grams })
        assertEquals(TeaStatus.Shelf, full.tea.status)
    }

    @Test
    fun deletedTeaLeavesTheShelfButNotTheDatabase() = runBlocking {
        val id = save(form())
        repository.setStatus(id, TeaStatus.Gone)
        assertTrue(repository.teas.first().isEmpty())
        assertNotNull("дневнику ещё нужно имя", repository.tea(id))
    }

    @Test
    fun draftsWaitAndLeaveAfterSaving() = runBlocking {
        val first = form("Первый")
        repository.saveDraft(null, first.toJson())
        now += 1
        repository.saveDraft(null, form("Второй").toJson())
        assertEquals(2, repository.drafts.first().size)
        val draft = repository.drafts.first().last()
        repository.saveDraft(draft.id, first.with(Field.Region, "Юньнань").toJson())
        assertEquals("тот же черновик, а не третий", 2, repository.drafts.first().size)
        save(FormState.fromJson(repository.draft(draft.id)!!.form)!!, draft = draft.id)
        assertNull(repository.draft(draft.id))
        assertEquals(1, repository.drafts.first().size)
    }

    @Test
    fun sortIsRemembered() = runBlocking {
        assertEquals(SortOrder.Recent, repository.sort.first())
        repository.setSort(SortOrder.Rating)
        assertEquals(SortOrder.Rating, repository.sort.first())
    }

    @Test
    fun brokenPhotoIsRefusedAndForgottenOnesAreCleaned() = runBlocking {
        val text = File(context.cacheDir, "text.jpg").apply { writeText("это не картинка") }
        assertNull(repository.photos.import(Uri.fromFile(text)))
        val picture = File(context.cacheDir, "big.png")
        picture.outputStream().use { Bitmap.createBitmap(3200, 2000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val used = repository.photos.import(Uri.fromFile(picture))!!
        val lost = repository.photos.import(Uri.fromFile(picture))!!
        val drafted = repository.photos.import(Uri.fromFile(picture))!!
        save(form().copy(photo = used))
        repository.saveDraft(null, form().copy(photo = drafted).toJson())
        now = System.currentTimeMillis()
        repository.cleanPhotos()
        assertTrue("свежее фото не трогаем", repository.photos.file(lost).exists())
        now += 2 * 24 * 60 * 60 * 1000L
        repository.cleanPhotos()
        assertTrue(repository.photos.file(used).exists())
        assertTrue(repository.photos.file(drafted).exists())
        assertFalse(repository.photos.file(lost).exists())
    }

    @Test
    fun standFillsTheShelf() = runBlocking {
        repository.replaceAll(Samples.many(now), emptyList())
        assertEquals(15, repository.teas.first().size)
        repository.replaceAll(emptyList(), emptyList())
        assertEquals(0, repository.teas.first().size)
    }
}
