package app.chaiapp

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.volume
import app.chaiapp.feature.diary.bestBrew
import app.chaiapp.feature.diary.firstDayOfWeek
import app.chaiapp.feature.diary.lastWeek
import app.chaiapp.feature.diary.monthCells
import app.chaiapp.feature.diary.sortLog
import app.chaiapp.feature.diary.toadStage
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Расчёты дневника и перенос базы. */
@RunWith(RobolectricTestRunner::class)
class DiaryTest {
    private fun brew(id: Long, rating: Int) =
        Brew(id = id, teaId = 1, at = id, vessel = Vessel.Gaiwan, volume = 100, grams = 5.0, seconds = listOf(10), rating = rating)

    @Test
    fun monthStartsOnTheRightColumn() {
        val december = YearMonth.of(2026, 12)
        val monday = monthCells(december, DayOfWeek.MONDAY)
        assertEquals("1 декабря 2026 это вторник", LocalDate.of(2026, 12, 1), monday[1])
        assertEquals(35, monday.size)
        assertEquals(31, monday.filterNotNull().size)
        assertEquals(LocalDate.of(2026, 12, 1), monthCells(december, DayOfWeek.SUNDAY)[2])
    }

    @Test
    fun weekStartsByCountry() {
        assertEquals(DayOfWeek.MONDAY, firstDayOfWeek(Locale.forLanguageTag("ru")))
        assertEquals(DayOfWeek.MONDAY, firstDayOfWeek(Locale.forLanguageTag("en")))
        assertEquals(DayOfWeek.MONDAY, firstDayOfWeek(Locale.forLanguageTag("ru-DE")))
        assertEquals(DayOfWeek.SUNDAY, firstDayOfWeek(Locale.forLanguageTag("en-US")))
    }

    @Test
    fun weekEndsToday() {
        val today = LocalDate.of(2027, 1, 2)
        val week = lastWeek(today)
        assertEquals(7, week.size)
        assertEquals(LocalDate.of(2026, 12, 27) to today, week.first() to week.last())
    }

    @Test
    fun toadChangesItsMind() {
        assertEquals(listOf(0, 0, 1, 2, 3, 3, 4, 4), listOf(0, 9, 10, 30, 60, 104, 105, 1000).map(::toadStage))
    }

    @Test
    fun bestIsHighestThenFreshest() {
        assertNull("«нормально» лучшим не называем", bestBrew(listOf(brew(1, 3), brew(2, 0))))
        assertEquals(2L, bestBrew(listOf(brew(1, 4), brew(2, 5), brew(3, 4)))!!.id)
        assertEquals(3L, bestBrew(listOf(brew(1, 5), brew(3, 5), brew(2, 4)))!!.id)
        val list = listOf(brew(1, 5), brew(3, 0), brew(2, 4))
        assertEquals(listOf(3L, 2L, 1L), sortLog(list, tasty = false).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), sortLog(list, tasty = true).map { it.id })
    }

    /** База каждой прежней версии с чаем и записью открывается нынешним приложением, и всё на месте. */
    @Test
    fun oldDiarySurvivesTheUpdate() {
        update(from = 1)
        update(from = 2)
        update(from = 3)
        update(from = 4)
    }

    private fun update(from: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Своё имя файла: приложение при запуске уже открывает настоящую базу
        val file = context.getDatabasePath("old$from.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/app.chaiapp.core.data.ChaiDatabase/$from.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val name = table.getString("tableName")
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL(
                "INSERT INTO brew (id, teaId, at, vessel, volume, grams, seconds, rating, note, auto) " +
                    "VALUES (7, 1, 1000, 'Gaiwan', 100, 6.5, '10,15', 4, 'Какао', 0)",
            )
            old.execSQL(
                "INSERT INTO tea (id, name, type, status, createdAt, ratingCount, ratingSum, tempMin, tempMax, rinses, rinseSec, restSec, gongfu, gongfuNotes, " +
                    "western, taste, region, processing, bestVessel, note, vessel, gaiwanVolume, yixingVolume, westernVolume) VALUES " +
                    "(1, 'Лао Ча Тоу', 'Shu', 'Shelf', 5, 0, 0, 95, 100, 1, 5, 30, '10,15', '', '120', '', '', '', '', '', 'Gaiwan', 100, 120, 400)",
            )
            old.execSQL("INSERT INTO pack (id, teaId, grams, left, currency, harvest, shop) VALUES (2, 1, 100, 60, '€', '', 'Лавка')")
            old.version = from
        }
        val db = Room.databaseBuilder(context, ChaiDatabase::class.java, "old$from.db").setDriver(AndroidSQLiteDriver()).build()
        try {
            val brew = db.dao().brew(7)!!
            assertEquals(6.5, brew.grams, 0.0)
            assertEquals("Какао", brew.note)
            val tea = db.dao().tea(1)!!.tea
            assertEquals("Лао Ча Тоу", tea.name)
            assertEquals(listOf(10, 15), tea.gongfu)
            assertNull("откуда числа, тогда не записывали", tea.numbersFrom)
            assertEquals(emptyList<String>(), tea.sources)
            assertNull(brew.ownVessel)
            assertNull(tea.ownVessel)
            assertEquals(100, tea.volume)
            assertEquals("", db.dao().tea(1)!!.packs.single().link)
            assertEquals(emptyList<OwnVessel>(), db.dao().allVessels())
            assertNull("сколько ушло из остатка, тогда не считали", brew.taken)
            assertEquals(emptyList<Int>(), tea.palate)
        } finally {
            db.close()
        }
    }
}
