package app.chaiapp

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.HistoryKeep
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.left
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistoryKeepTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private var nowMs = Instant.parse("2027-01-01T12:00:00Z").toEpochMilli()
    private val repo = TeaRepository(db, PhotoStore(context)) { nowMs }

    @After
    fun close() = db.close()

    @Test
    fun prunesByRetentionAndKeepsToadAndPacks() = runBlocking {
        val form = FormState().with(Field.Name, "Шу пуэр").withType(TeaType.Shu) { "$it" }.with(Field.PackGrams, "50")
        val teaId = repo.saveTea(null, null) { old, time ->
            form.toTea(old, time) to form.toPacks(old?.packs.orEmpty(), "€")
        }
        val zone = ZoneId.of("UTC")
        val oldAt = Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
        val recentAt = Instant.parse("2026-11-01T12:00:00Z").toEpochMilli()

        repo.recordBrew(Brew(teaId = teaId, at = oldAt, vessel = Vessel.Gaiwan, volume = 120, grams = 5.0, seconds = listOf(15, 20), rating = 5))
        repo.recordBrew(Brew(teaId = teaId, at = recentAt, vessel = Vessel.Gaiwan, volume = 120, grams = 5.0, seconds = listOf(15, 20), rating = 4))

        assertEquals(2, repo.countBrews())
        assertEquals(1, repo.countBrewsBefore(HistoryKeep.Months6))
        assertEquals(0, repo.countBrewsBefore(HistoryKeep.Years2))
        assertEquals(null, HistoryKeep.Forever.cutoff(nowMs, zone))

        val deleted = repo.setHistoryKeep(HistoryKeep.Months6)
        assertEquals(1, deleted)
        assertEquals(1, repo.countBrews())
        assertEquals(HistoryKeep.Months6, repo.prefs.first().historyKeep)
        assertEquals(2, repo.toad.first())
        assertEquals(40.0, repo.tea(teaId)!!.left, 0.01)

        // Очистка всей истории не трогает полку, остаток и счёт жабы
        repo.clearHistory()
        assertEquals(0, repo.countBrews())
        assertEquals(2, repo.toad.first())
        assertEquals(40.0, repo.tea(teaId)!!.left, 0.01)
    }

    @Test
    fun copiedSettingsIncludesHistoryKeep() {
        assertTrue(TeaRepository.COPIED_SETTINGS.contains(TeaRepository.HISTORY_KEEP))
    }
}
