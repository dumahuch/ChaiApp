package app.chaiapp

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.draftPhotos
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormViewModel
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** Форма не теряет того, что в неё вложили. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FormPhotoTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(app, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private val repository = TeaRepository(db, PhotoStore(app))

    @After
    fun close() = db.close()

    private fun loadingForm() = FormViewModel(app, repository, (app as ChaiApplication).ai, SavedStateHandle()).also { model ->
        val shot = File(app.cacheDir, "shot.jpg")
        shot.outputStream().use { Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        model.setValue(Field.Name, "Лао Ча Тоу")
        model.setType(TeaType.Shu)
        model.importPhoto(Uri.fromFile(shot))
        assertTrue(model.importing)
    }

    private fun waitFor(model: FormViewModel) {
        val end = System.nanoTime() + 10_000_000_000
        while (model.result == null) {
            assertTrue("форма не закрылась", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test
    fun saveWaitsForThePhoto() {
        val model = loadingForm()
        model.save()
        waitFor(model)
        assertNotNull(runBlocking { repository.teas.first().single().tea.photo })
    }

    @Test
    fun draftWaitsForThePhoto() {
        val model = loadingForm()
        model.keepDraft()
        waitFor(model)
        assertEquals(1, draftPhotos(runBlocking { repository.drafts.first().single().form }).size)
    }

    @Test
    fun numbersInTheFormCanBeReadBackInAnyLanguage() {
        for (tag in listOf("ru", "en", "de", "fa", "ar-EG", "bn", "mr")) {
            assertEquals(tag, 12.5, parseNumber(numberText(12.5, Locale.forLanguageTag(tag)))!!, 0.0)
        }
    }
}
