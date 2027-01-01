package app.chaiapp.core.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import androidx.room3.ColumnTypeConverter
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind

/** Gone: карточка удалена, но записи дневника ещё знают имя, тип и фото. */
enum class TeaStatus { Shelf, Archive, Gone }

/** Чай и его рецепт. Рецепт меняет только форма, поправки «под себя» лежат отдельно в [Tweak]. */
@Entity(tableName = "tea")
data class Tea(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TeaType,
    val status: TeaStatus = TeaStatus.Shelf,
    val createdAt: Long,
    val lastBrewAt: Long? = null,
    val ratingCount: Int = 0,
    val ratingSum: Int = 0,
    val tempMin: Int,
    val tempMax: Int,
    val rinses: Int = 0,
    val rinseSec: Int = 0,
    val restSec: Int = 0,
    val gongfu: List<Int> = emptyList(),
    val gongfuNotes: List<String> = emptyList(),
    val western: List<Int> = emptyList(),
    /** Граммы на 100 мл; null: вес не указан, строки «Чай» на карточке нет. */
    val gongfuRatio: Double? = null,
    val westernRatio: Double? = null,
    val taste: List<String> = emptyList(),
    val region: String = "",
    val processing: String = "",
    val bestVessel: String = "",
    val note: String = "",
    /** Имя файла в папке фотографий; null: готовый снимок типа. */
    val photo: String? = null,
    val vessel: Vessel = Vessel.Gaiwan,
    val gaiwanVolume: Int = Vessel.Gaiwan.defaultVolume,
    val yixingVolume: Int = Vessel.Yixing.defaultVolume,
    val westernVolume: Int = Vessel.Western.defaultVolume,
    /** Откуда время, вода и граммы; null: вписаны самим или чай старше этой отметки. */
    val numbersFrom: NumbersFrom? = null,
    /** Числа с тех пор правили. */
    @ColumnInfo(defaultValue = "0") val numbersEdited: Boolean = false,
    /** Страницы, с которых ИИ взял сведения. */
    @ColumnInfo(defaultValue = "") val sources: List<String> = emptyList(),
    /** Своя посуда [OwnVessel]; null: обычная. [vessel] тогда говорит, чьи граммы и время брать. */
    val ownVessel: Long? = null,
    /** Сколько воды наливают в каждую свою посуду именно этому чаю. */
    @ColumnInfo(defaultValue = "") val ownVolumes: Map<Long, Int> = emptyMap(),
    /** Шесть ощущений во рту (0..3, порядок [app.chaiapp.core.tea.PalateAxis]); пусто: не задано. */
    @ColumnInfo(defaultValue = "") val palate: List<Int> = emptyList(),
)

/** Что показывать у своей посуды: рисунок ИИ, свой снимок или готовый рисунок вида. */
enum class VesselPick { Art, Shot, Ready }

/** Своя посуда. Удалённая остаётся с [gone]: на неё ссылается дневник. */
@Entity(tableName = "vessel")
data class OwnVessel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: VesselKind,
    val gongfu: Boolean,
    val volume: Int,
    val createdAt: Long = 0,
    val pick: VesselPick = VesselPick.Ready,
    /** Имена файлов в папке фотографий. С прозрачным фоном: [isCutout]. */
    val shot: String? = null,
    val art: String? = null,
    val gone: Boolean = false,
) {
    val memory: Vessel get() = kind.memory(gongfu)

    /** Файл картинки; null: готовый рисунок вида. */
    val picture: String?
        get() = when (pick) {
            VesselPick.Art -> art
            VesselPick.Shot -> shot
            VesselPick.Ready -> null
        }
}

/** Пачка. Граммы уходят сначала из старой. */
@Entity(
    tableName = "pack",
    foreignKeys = [ForeignKey(entity = Tea::class, parentColumns = ["id"], childColumns = ["teaId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("teaId")],
)
data class Pack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val teaId: Long = 0,
    val grams: Double = 0.0,
    val left: Double = 0.0,
    val price: Double? = null,
    val currency: String = "",
    val harvest: String = "",
    val shop: String = "",
    /** Страница в магазине, только https: по ней покупают снова. */
    @ColumnInfo(defaultValue = "") val link: String = "",
)

/** Поправка к рецепту для одной посуды: граммы на 100 мл или секунды одного шага. */
@Entity(
    tableName = "tweak",
    primaryKeys = ["teaId", "vessel", "step"],
    foreignKeys = [ForeignKey(entity = Tea::class, parentColumns = ["id"], childColumns = ["teaId"], onDelete = ForeignKey.CASCADE)],
)
data class Tweak(val teaId: Long, val vessel: Vessel, val step: String, val value: Double) {
    companion object {
        const val GRAMS = "grams"
        const val RINSE = "rinse"
        const val REST = "rest"
        fun brew(index: Int) = "b$index"
        fun brewIndex(step: String) = step.removePrefix("b").toIntOrNull()
    }
}

/** Одно чаепитие. Граммы, посуда и секунды такие, какими были на самом деле. */
@Entity(
    tableName = "brew",
    foreignKeys = [ForeignKey(entity = Tea::class, parentColumns = ["id"], childColumns = ["teaId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("teaId"), Index("at")],
)
data class Brew(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val teaId: Long,
    val at: Long,
    val vessel: Vessel,
    val volume: Int,
    /** 0: вес не указан. */
    val grams: Double,
    /** По порядку проливов; у пропущенного 0. */
    val seconds: List<Int>,
    /** 0: ещё не оценено. */
    val rating: Int = 0,
    val note: String = "",
    /** Записано само: шесть часов без проливов. */
    val auto: Boolean = false,
    /** Сколько граммов ушло из остатка: чая могло быть меньше заварки. Null: запись старше этого счёта. */
    val taken: Double? = null,
    /** Своя посуда; null: обычная. */
    val ownVessel: Long? = null,
)

/** Незаконченная форма целиком. */
@Entity(tableName = "draft")
data class Draft(@PrimaryKey(autoGenerate = true) val id: Long = 0, val savedAt: Long, val form: String)

@Entity(tableName = "setting")
data class Setting(@PrimaryKey val name: String, val value: String)

data class TeaFull(
    @Embedded val tea: Tea,
    @Relation(parentColumns = ["id"], entityColumns = ["teaId"]) val packs: List<Pack> = emptyList(),
    @Relation(parentColumns = ["id"], entityColumns = ["teaId"]) val tweaks: List<Tweak> = emptyList(),
)

/** Запись дневника вместе с её чаем, даже если карточку чая удалили. */
data class BrewFull(
    @Embedded val brew: Brew,
    @Relation(parentColumns = ["teaId"], entityColumns = ["id"]) val tea: Tea,
)

class Converters {
    @ColumnTypeConverter fun intsToText(value: List<Int>): String = value.joinToString(",")
    @ColumnTypeConverter fun textToInts(value: String): List<Int> = value.split(',').mapNotNull { it.toIntOrNull() }

    @ColumnTypeConverter fun volumesToText(value: Map<Long, Int>): String = value.entries.joinToString(",") { "${it.key}:${it.value}" }
    @ColumnTypeConverter fun textToVolumes(value: String): Map<Long, Int> = value.split(',').mapNotNull { pair ->
        val id = pair.substringBefore(':').toLongOrNull()
        val ml = pair.substringAfter(':', "").toIntOrNull()
        if (id == null || ml == null) null else id to ml
    }.toMap()

    // Пустые строки внутри нужны: вкус может быть известен у первого и третьего пролива
    @ColumnTypeConverter fun linesToText(value: List<String>): String = value.joinToString("\n")
    @ColumnTypeConverter fun textToLines(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split('\n')
}
