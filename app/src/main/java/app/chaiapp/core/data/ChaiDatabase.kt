package app.chaiapp.core.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.chaiapp.core.tea.Vessel
import kotlinx.coroutines.flow.Flow

class VesselUse(val id: Long, val at: Long)

@Dao
interface TeaDao {
    @Transaction
    @Query("SELECT * FROM tea WHERE status != 'Gone'")
    fun teas(): Flow<List<TeaFull>>

    @Transaction
    @Query("SELECT * FROM tea WHERE id = :id")
    fun watchTea(id: Long): Flow<TeaFull?>

    @Transaction
    @Query("SELECT * FROM tea WHERE id = :id")
    suspend fun tea(id: Long): TeaFull?

    @Insert
    suspend fun insertTea(tea: Tea): Long

    @Update
    suspend fun updateTea(tea: Tea)

    @Query("UPDATE tea SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: TeaStatus)

    @Insert
    suspend fun insertPacks(packs: List<Pack>)

    /** Продавцы всех покупок, последние первыми. */
    @Query("SELECT shop FROM pack WHERE shop != '' ORDER BY id DESC")
    fun shops(): Flow<List<String>>

    @Query("DELETE FROM pack WHERE teaId = :teaId")
    suspend fun deletePacks(teaId: Long)

    @Upsert
    suspend fun putTweaks(tweaks: List<Tweak>)

    @Query("DELETE FROM tweak WHERE teaId = :teaId")
    suspend fun deleteTweaks(teaId: Long)

    @Query("DELETE FROM tweak WHERE teaId = :teaId AND vessel = :vessel AND step = :step")
    suspend fun deleteTweak(teaId: Long, vessel: Vessel, step: String)

    @Query("SELECT * FROM brew WHERE teaId = :teaId ORDER BY at DESC")
    fun brews(teaId: Long): Flow<List<Brew>>

    @Transaction
    @Query("SELECT * FROM brew ORDER BY at DESC, id DESC")
    fun diary(): Flow<List<BrewFull>>

    @Query("SELECT * FROM brew WHERE id = :id")
    suspend fun brew(id: Long): Brew?

    @Insert
    suspend fun insertBrew(brew: Brew): Long

    @Update
    suspend fun updateBrew(brew: Brew)

    @Query("DELETE FROM brew WHERE id = :id")
    suspend fun deleteBrew(id: Long)

    @Query("SELECT COUNT(*) FROM brew WHERE at < :before")
    suspend fun countBrewsBefore(before: Long): Int

    @Query("DELETE FROM brew WHERE at < :before")
    suspend fun deleteBrewsBefore(before: Long): Int

    @Query("DELETE FROM brew")
    suspend fun deleteAllBrews(): Int

    @Query("SELECT COUNT(*) FROM brew")
    suspend fun countBrews(): Int

    @Query("SELECT MAX(at) FROM brew WHERE teaId = :teaId")
    suspend fun lastBrewAt(teaId: Long): Long?

    @Query("SELECT * FROM draft ORDER BY savedAt DESC")
    fun drafts(): Flow<List<Draft>>

    @Query("SELECT * FROM draft WHERE id = :id")
    suspend fun draft(id: Long): Draft?

    @Upsert
    suspend fun putDraft(draft: Draft): Long

    @Query("DELETE FROM draft WHERE id = :id")
    suspend fun deleteDraft(id: Long)

    @Query("SELECT value FROM setting WHERE name = :name")
    fun setting(name: String): Flow<String?>

    @Query("SELECT value FROM setting WHERE name = :name")
    suspend fun settingNow(name: String): String?

    @Upsert
    suspend fun putSetting(setting: Setting)

    @Query("DELETE FROM setting WHERE name = :name")
    suspend fun deleteSetting(name: String)

    /** Снимки, на которые ссылается база. У удалённой посуды тоже: её показывает дневник. */
    @Query("SELECT photo FROM tea WHERE photo IS NOT NULL UNION SELECT shot FROM vessel WHERE shot IS NOT NULL UNION SELECT art FROM vessel WHERE art IS NOT NULL")
    suspend fun photos(): List<String>

    @Query("SELECT * FROM vessel ORDER BY id")
    fun vessels(): Flow<List<OwnVessel>>

    @Query("SELECT * FROM vessel ORDER BY id")
    suspend fun allVessels(): List<OwnVessel>

    @Query("SELECT * FROM vessel WHERE id = :id")
    suspend fun vessel(id: Long): OwnVessel?

    @Upsert
    suspend fun putVessel(vessel: OwnVessel): Long

    @Query("DELETE FROM vessel")
    suspend fun deleteAllVessels()

    /** Когда в какой своей посуде заваривали в последний раз. */
    @Query("SELECT ownVessel AS id, MAX(at) AS at FROM brew WHERE ownVessel IS NOT NULL GROUP BY ownVessel")
    fun vesselUse(): Flow<List<VesselUse>>

    @Transaction
    @Query("SELECT * FROM brew WHERE ownVessel = :id ORDER BY at DESC")
    fun brewsIn(id: Long): Flow<List<BrewFull>>

    @Query("SELECT form FROM draft")
    suspend fun draftForms(): List<String>

    @Query("DELETE FROM tea")
    suspend fun deleteAllTeas()

    @Query("DELETE FROM draft")
    suspend fun deleteAllDrafts()

    @Query("SELECT * FROM setting")
    fun settings(): Flow<List<Setting>>

    @Query("SELECT * FROM setting")
    suspend fun settingsNow(): List<Setting>

    @Query("SELECT * FROM tea ORDER BY id")
    suspend fun allTeas(): List<Tea>

    @Query("SELECT * FROM pack ORDER BY id")
    suspend fun allPacks(): List<Pack>

    @Query("SELECT * FROM tweak")
    suspend fun allTweaks(): List<Tweak>

    @Query("SELECT * FROM brew ORDER BY id")
    suspend fun allBrews(): List<Brew>

    @Query("SELECT * FROM draft ORDER BY id")
    suspend fun allDrafts(): List<Draft>
}

/**
 * База. Новая версия выходит только вместе с переносом данных: удаление базы при обновлении
 * намеренно не включено, приложение скорее упадёт на проверке, чем молча сотрёт дневник.
 */
@Database(
    entities = [Tea::class, Pack::class, Tweak::class, Brew::class, OwnVessel::class, Draft::class, Setting::class],
    version = 5,
    // 2: у записи дневника появилось, сколько граммов ушло из остатка
    // 3: у чая появилось, откуда числа рецепта и сведения
    // 4: своя посуда и страница магазина у пачки
    // 5: шесть ощущений во рту у чая
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
@ColumnTypeConverters(Converters::class)
abstract class ChaiDatabase : RoomDatabase() {
    abstract fun dao(): TeaDao

    companion object {
        const val FILE = "chai.db"

        fun open(context: Context): ChaiDatabase =
            Room.databaseBuilder(context, ChaiDatabase::class.java, FILE).setDriver(AndroidSQLiteDriver()).build()
    }
}
