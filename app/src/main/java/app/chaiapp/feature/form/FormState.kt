package app.chaiapp.feature.form

import androidx.annotation.StringRes
import app.chaiapp.R
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.bestVessel
import app.chaiapp.core.tea.clean
import app.chaiapp.core.tea.editLastPack
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.tea.parseSeconds
import app.chaiapp.core.tea.vesselsFor
import org.json.JSONArray
import org.json.JSONObject

/** Поля формы. [max]: сколько знаков можно ввести. */
enum class Field(val max: Int) {
    Name(60), TempMin(3), TempMax(3), RinseSec(3), Rest(4),
    Gongfu(120), GongfuNotes(600), Western(60), GongfuRatio(5), WesternRatio(5),
    Taste(120), Region(80), Processing(80), BestVessel(80), Harvest(40),
    PackGrams(8), Price(9), Left(8), Shop(80), Note(2000),
}

/** Что не так в поле, понятными словами. */
data class FieldError(@param:StringRes val text: Int, val args: List<Any> = emptyList())

/** Чего ещё не хватает, чтобы сохранить. */
enum class Missing { Name, Type, Infusions }

/** Вся форма: новый чай и правка готового. Значения хранятся так, как их ввели. */
data class FormState(
    val teaId: Long? = null,
    val draftId: Long? = null,
    val type: TeaType? = null,
    val rinses: Int = 0,
    val photo: String? = null,
    val values: Map<Field, String> = emptyMap(),
    val errors: Map<Field, FieldError> = emptyMap(),
    val touched: Boolean = false,
    /** Время, вода и вес стоят обычные для типа: сменится тип, сменятся и они. */
    val fromScheme: Boolean = false,
    /** Поля схемы, вписанные самим: тип их не заменяет. */
    val own: Set<Field> = emptySet(),
    /** Число промывок выбрано самим. */
    val ownRinses: Boolean = false,
) {
    val isEdit: Boolean get() = teaId != null

    operator fun get(field: Field): String = values[field].orEmpty()

    val missing: List<Missing>
        get() = buildList {
            if (get(Field.Name).isBlank()) add(Missing.Name)
            if (type == null) add(Missing.Type)
            if (get(Field.Gongfu).isBlank() && get(Field.Western).isBlank()) add(Missing.Infusions)
        }
    val canSave: Boolean get() = missing.isEmpty() && errors.isEmpty()

    fun with(field: Field, value: String): FormState = copy(
        values = values + (field to value.take(field.max)),
        errors = errors - field,
        touched = true,
        fromScheme = fromScheme && field !in SCHEME_FIELDS,
        own = when {
            field !in SCHEME_FIELDS -> own
            value.isBlank() -> own - field
            else -> own + field
        },
    )

    /** Проверка после ухода из поля. Границы температуры зависят друг от друга, поэтому проверяются вместе. */
    fun checked(field: Field): FormState {
        val group = if (field == Field.TempMin || field == Field.TempMax) listOf(Field.TempMin, Field.TempMax) else listOf(field)
        return copy(errors = errors - group.toSet() + group.mapNotNull { f -> check(f)?.let { f to it } })
    }

    fun checkedAll(): FormState = copy(errors = Field.entries.mapNotNull { f -> check(f)?.let { f to it } }.toMap())

    fun withRinses(count: Int): FormState = copy(
        rinses = count.coerceIn(0, 2),
        values = if (count > 0 && get(Field.RinseSec).isBlank()) values + (Field.RinseSec to "5") else values,
        // Поля промывки спрятаны, и ошибка в них не должна молча держать кнопку
        errors = if (count > 0) errors else errors - Field.RinseSec - Field.Rest,
        touched = true,
        ownRinses = true,
    )

    /** Тип подставляет обычную схему. Вписанное самим не заменяет, а при своих проливах не меняет ничего. */
    fun withType(next: TeaType, format: (Double) -> String): FormState {
        val typed = copy(type = next, touched = true)
        if (isEdit || Field.Gongfu in own || Field.Western in own) return typed
        val s = next.scheme
        val count = if (ownRinses) rinses else s.rinses
        val filled = mapOf(
            Field.TempMin to s.tempMin.toString(),
            Field.TempMax to s.tempMax.toString(),
            Field.RinseSec to s.rinseSec.takeIf { it > 0 }?.toString().orEmpty(),
            Field.Rest to s.restSec.takeIf { it > 0 }?.toString().orEmpty(),
            Field.Gongfu to s.gongfu.joinToString(", "),
            Field.Western to s.western.joinToString(", "),
            Field.GongfuRatio to format(s.gongfuRatio),
            Field.WesternRatio to format(s.westernRatio),
            // Свои промывки у типа без них: секунды промывки не стираем
        ).filter { (field, text) -> field !in own && !(field == Field.RinseSec && text.isEmpty() && count > 0) }
        val result = typed.copy(
            rinses = count,
            values = values + filled,
            errors = errors - filled.keys,
            fromScheme = own.isEmpty() && s.gongfu.isNotEmpty(),
        )
        // Своя граница рядом с подставленной может ей противоречить: сказать сразу
        return if (Field.TempMin in own || Field.TempMax in own) result.checked(Field.TempMin) else result
    }

    private fun check(field: Field): FieldError? {
        val text = get(field).trim()
        if (text.isEmpty()) return null
        return when (field) {
            Field.Gongfu -> checkInfusions(text, 3..600)
            Field.Western -> checkInfusions(text, 30..900)
            Field.TempMin, Field.TempMax -> {
                val value = text.toWhole() ?: return FieldError(R.string.error_whole)
                val min = get(Field.TempMin).trim().toWhole()
                val max = get(Field.TempMax).trim().toWhole()
                when {
                    value !in 40..100 -> FieldError(R.string.error_between, listOf("40", "100"))
                    min != null && max != null && min > max ->
                        FieldError(if (field == Field.TempMin) R.string.error_temp_min else R.string.error_temp_max)
                    else -> null
                }
            }
            Field.RinseSec -> if (rinses > 0) checkWhole(text, 1..60) else null
            Field.Rest -> if (rinses > 0) checkWhole(text, 0..1800) else null
            Field.GongfuRatio -> checkNumber(text, 1.0, 20.0, "1", "20")
            Field.WesternRatio -> checkNumber(text, 0.2, 5.0, if (',' in text) "0,2" else "0.2", "5")
            Field.PackGrams -> checkNumber(text, 1.0, 10_000.0, "1", "10000")
            Field.Price -> checkNumber(text, 0.0, 100_000.0, "0", "100000")
            Field.Left -> checkNumber(text, 0.0, 20_000.0, "0", "20000")
            else -> null
        }
    }

    private fun checkInfusions(text: String, range: IntRange): FieldError? {
        val list = parseSeconds(text) ?: return FieldError(R.string.error_infusions_whole)
        return when {
            list.isEmpty() -> FieldError(R.string.error_infusions_whole)
            list.size > MAX_INFUSIONS -> FieldError(R.string.error_infusions_many, listOf(MAX_INFUSIONS))
            list.any { it !in range } -> FieldError(R.string.error_infusions_range, listOf(range.first, range.last))
            else -> null
        }
    }

    private fun checkWhole(text: String, range: IntRange): FieldError? {
        val value = text.toWhole() ?: return FieldError(R.string.error_whole)
        return if (value in range) null else FieldError(R.string.error_between, listOf("${range.first}", "${range.last}"))
    }

    private fun checkNumber(text: String, min: Double, max: Double, minText: String, maxText: String): FieldError? {
        val value = parseNumber(text) ?: return FieldError(R.string.error_number)
        return if (value in min..max) null else FieldError(R.string.error_between, listOf(minText, maxText))
    }

    /** Черновик и память на случай, если Android закроет приложение. */
    fun toJson(): String = JSONObject().apply {
        put("version", 1)
        teaId?.let { put("teaId", it) }
        type?.let { put("type", it.name) }
        put("rinses", rinses)
        photo?.let { put("photo", it) }
        put("touched", touched)
        put("fromScheme", fromScheme)
        put("own", JSONArray(own.map { it.name }))
        put("ownRinses", ownRinses)
        put("values", JSONObject().apply { values.forEach { (field, text) -> put(field.name, text) } })
    }.toString()

    /** Готовый чай. Вызывать, только когда [canSave]. */
    fun toTea(old: TeaFull?, now: Long): Tea {
        val low = get(Field.TempMin).trim().toWhole()
        val high = get(Field.TempMax).trim().toWhole()
        val before = old?.tea
        val tea = (before ?: Tea(name = "", type = checkNotNull(type), createdAt = now, tempMin = 0, tempMax = 0)).copy(
            name = get(Field.Name).trim(),
            type = checkNotNull(type),
            tempMin = low ?: high ?: DEFAULT_TEMP,
            tempMax = high ?: low ?: DEFAULT_TEMP,
            rinses = rinses,
            rinseSec = if (rinses > 0) get(Field.RinseSec).trim().toWhole() ?: 5 else 0,
            restSec = if (rinses > 0) get(Field.Rest).trim().toWhole() ?: 0 else 0,
            gongfu = parseSeconds(get(Field.Gongfu)).orEmpty(),
            gongfuNotes = get(Field.GongfuNotes).split('\n').map { it.trim() }.take(MAX_INFUSIONS).dropLastWhile { it.isEmpty() },
            western = parseSeconds(get(Field.Western)).orEmpty(),
            gongfuRatio = parseNumber(get(Field.GongfuRatio)),
            westernRatio = parseNumber(get(Field.WesternRatio)),
            taste = get(Field.Taste).split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_TASTES),
            region = get(Field.Region).trim(),
            processing = get(Field.Processing).trim(),
            bestVessel = get(Field.BestVessel).trim(),
            note = get(Field.Note).trim(),
            photo = photo,
        )
        return when {
            before == null -> tea.copy(vessel = bestVessel(tea.bestVessel, tea))
            tea.vessel !in vesselsFor(tea) -> tea.copy(vessel = vesselsFor(tea).firstOrNull() ?: tea.vessel)
            else -> tea
        }
    }

    /** Пачки после сохранения. Пустая покупка пачки не заводит. */
    fun toPacks(old: List<Pack>, currency: String): List<Pack> {
        val weight = parseNumber(get(Field.PackGrams))
        val price = parseNumber(get(Field.Price))
        val harvest = get(Field.Harvest).trim()
        val shop = get(Field.Shop).trim()
        if (old.isEmpty() && weight == null && price == null && harvest.isEmpty() && shop.isEmpty()) return emptyList()
        val packs = editLastPack(old, weight?.let(::clean), if (old.sumOf { it.grams } > 0) parseNumber(get(Field.Left)) else null)
        val last = packs.last()
        return packs.dropLast(1) + last.copy(
            price = price,
            // Прежняя цена остаётся в своей валюте, новая берёт нынешнюю
            currency = if (price == last.price && last.currency.isNotEmpty()) last.currency else currency,
            harvest = harvest,
            shop = shop,
        )
    }

    companion object {
        const val MAX_INFUSIONS = 20
        private const val MAX_TASTES = 5
        private const val DEFAULT_TEMP = 95
        private val SCHEME_FIELDS = setOf(
            Field.TempMin, Field.TempMax, Field.RinseSec, Field.Rest,
            Field.Gongfu, Field.Western, Field.GongfuRatio, Field.WesternRatio,
        )

        private fun String.toWhole(): Int? = if (isNotEmpty() && all { it in '0'..'9' }) toIntOrNull() else null

        fun edit(full: TeaFull, format: (Double) -> String): FormState {
            val tea = full.tea
            val pack = full.packs.lastOrNull()
            fun Int.orBlank() = takeIf { it > 0 }?.toString().orEmpty()
            fun Double?.orBlank() = this?.takeIf { it > 0 }?.let(format).orEmpty()
            return FormState(
                teaId = tea.id,
                type = tea.type,
                rinses = tea.rinses,
                photo = tea.photo,
                values = mapOf(
                    Field.Name to tea.name,
                    Field.TempMin to tea.tempMin.toString(),
                    Field.TempMax to tea.tempMax.toString(),
                    Field.RinseSec to tea.rinseSec.orBlank(),
                    Field.Rest to tea.restSec.orBlank(),
                    Field.Gongfu to tea.gongfu.joinToString(", "),
                    Field.GongfuNotes to tea.gongfuNotes.joinToString("\n"),
                    Field.Western to tea.western.joinToString(", "),
                    Field.GongfuRatio to tea.gongfuRatio.orBlank(),
                    Field.WesternRatio to tea.westernRatio.orBlank(),
                    Field.Taste to tea.taste.joinToString(", "),
                    Field.Region to tea.region,
                    Field.Processing to tea.processing,
                    Field.BestVessel to tea.bestVessel,
                    Field.Harvest to pack?.harvest.orEmpty(),
                    Field.PackGrams to pack?.grams.orBlank(),
                    Field.Price to pack?.price.orBlank(),
                    Field.Left to if (full.packTotal > 0) format(full.left) else "",
                    Field.Shop to pack?.shop.orEmpty(),
                    Field.Note to tea.note,
                ).filterValues { it.isNotEmpty() },
            )
        }

        /** Null: запись не разобрать. */
        fun fromJson(text: String): FormState? = runCatching {
            val json = JSONObject(text)
            val values = json.getJSONObject("values")
            FormState(
                teaId = if (json.has("teaId")) json.getLong("teaId") else null,
                type = TeaType.entries.firstOrNull { it.name == json.optString("type") },
                rinses = json.getInt("rinses").coerceIn(0, 2),
                photo = json.optString("photo").ifEmpty { null },
                values = Field.entries.filter { values.has(it.name) }.associateWith { values.getString(it.name) },
                touched = json.getBoolean("touched"),
                fromScheme = json.getBoolean("fromScheme"),
                // В черновике прежнего вида списка нет: раз числа не из таблицы, считаем их своими
                own = json.optJSONArray("own")?.let { list -> SCHEME_FIELDS.filter { field -> (0 until list.length()).any { list.getString(it) == field.name } }.toSet() }
                    ?: if (json.getBoolean("fromScheme")) emptySet() else SCHEME_FIELDS.filter { values.optString(it.name).isNotBlank() }.toSet(),
                ownRinses = json.optBoolean("ownRinses"),
            )
        }.getOrNull()
    }
}

/** Удалённый чай править уже нельзя. */
val TeaFull.isGone: Boolean get() = tea.status == TeaStatus.Gone
