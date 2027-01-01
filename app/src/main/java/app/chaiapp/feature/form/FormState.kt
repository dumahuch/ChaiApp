package app.chaiapp.feature.form

import androidx.annotation.StringRes
import app.chaiapp.R
import app.chaiapp.core.ai.AnswerVessel
import app.chaiapp.core.ai.Season
import app.chaiapp.core.ai.TeaAnswer
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.bestVessel
import app.chaiapp.core.tea.clean
import app.chaiapp.core.tea.editLastPack
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.linkOf
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.tea.parseSeconds
import org.json.JSONArray
import org.json.JSONObject

/** Поля формы. [max]: сколько знаков можно ввести. */
enum class Field(val max: Int) {
    Name(60), TempMin(3), TempMax(3), RinseSec(3), Rest(4),
    Gongfu(120), GongfuNotes(600), Western(60), GongfuRatio(5), WesternRatio(5),
    Taste(120), Region(80), Processing(80), BestVessel(80), Harvest(40),
    PackGrams(8), Price(9), Left(8), Shop(80), Link(1000), Note(2000),
}

/** Что не так в поле, понятными словами. */
data class FieldError(@param:StringRes val text: Int, val args: List<Any> = emptyList())

/** Чего ещё не хватает, чтобы сохранить. */
enum class Missing { Name, Type, Infusions }

/** Слова, которыми приложение записывает ответ ИИ: их знают только тексты на нужном языке. */
class AnswerWords(val season: (Season) -> String, val vessel: (AnswerVessel) -> String, val number: (Double) -> String)

/** Что человек дал для запроса к ИИ. Пока [waiting], карточки ещё нет: открывается экран с фото, а не форма. */
data class AskData(
    val waiting: Boolean = false,
    val pack: String? = null,
    val leaf: String? = null,
    val link: String = "",
    /** Что выбрал человек. Что выйдет на деле, говорит [shown]. */
    val picture: PictureKind = PictureKind.Pack,
) {
    val hasPhoto: Boolean get() = pack != null || leaf != null

    /** Без снимка упаковки рисовать её не из чего: остаётся сам чай, а совсем без снимков готовая картинка. */
    val shown: PictureKind get() = if (picture != PictureKind.Pack || pack != null) picture else if (leaf != null) PictureKind.Tea else PictureKind.Ready
}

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
    val ask: AskData = AskData(),
    /** Поля, которые заполнил ИИ: у них листик. Поправил, и он пропал. */
    val ai: Set<Field> = emptySet(),
    val aiType: Boolean = false,
    /** Поля, для которых ИИ ничего не нашёл. */
    val none: Set<Field> = emptySet(),
    /** Точно такого чая ИИ не узнал. */
    val low: Boolean = false,
    /** Откуда время, вода и граммы, и правили ли их потом. */
    val numbersFrom: NumbersFrom? = null,
    val numbersEdited: Boolean = false,
    val sources: List<String> = emptyList(),
    /** Выбранная посуда; null: ещё не выбирали, стоит та, что советуют. */
    val vessel: Vessel? = null,
    /** Сколько воды наливают в каждую посуду. */
    val volumes: Map<Vessel, Int> = emptyMap(),
    /** Выбранная своя посуда; [vessel] тогда её вид. */
    val ownVessel: Long? = null,
    val ownVolumes: Map<Long, Int> = emptyMap(),
    /** Своя посуда каждого вида: пока посуду не выбирали, новый чай встаёт на неё. */
    val mine: Map<Vessel, Long> = emptyMap(),
    /** У чая уже есть взвешенные пачки: «Осталось» относится ко всем сразу. */
    val stocked: Boolean = false,
    /** Шесть ощущений во рту (0..3, порядок [app.chaiapp.core.tea.PalateAxis]). */
    val palate: List<Int> = emptyList(),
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

    /** Посуда, для способа которой вписано время. Пока не вписано никакое, годится любая. */
    val vessels: List<Vessel>
        get() {
            val gongfu = get(Field.Gongfu).isNotBlank()
            val western = get(Field.Western).isNotBlank()
            return Vessel.standard.filter { (!gongfu && !western) || (if (it.gongfu) gongfu else western) }
        }

    /** Годится ли посуда с таким способом: для него вписано время или времени нет ещё никакого. */
    fun fits(gongfu: Boolean): Boolean = vessels.any { it.gongfu == gongfu }

    val shownVessel: Vessel get() = vessel?.takeIf { fits(it.gongfu) } ?: bestVessel(get(Field.BestVessel), vessels)

    /** Своя посуда, которая стоит в форме; null: обычная. */
    val shownOwn: Long? get() = if (vessel == null) mine[shownVessel] else ownVessel?.takeIf { vessel == shownVessel }
    val step: Int get() = shownVessel.step
    val volume: Int get() = shownOwn?.let { ownVolumes[it] } ?: volumeOf(shownVessel)
    private fun volumeOf(vessel: Vessel) = volumes[vessel] ?: vessel.defaultVolume

    fun withVessel(next: Vessel): FormState = copy(vessel = next, ownVessel = null, touched = true)
    fun withOwn(own: OwnVessel): FormState =
        copy(vessel = own.memory, ownVessel = own.id, ownVolumes = mapOf(own.id to own.volume) + ownVolumes, touched = true)

    fun withVolume(ml: Int): FormState {
        val fit = ml.coerceIn(VOLUME_RANGE)
        val own = shownOwn ?: return copy(volumes = volumes + (shownVessel to fit), touched = true)
        return copy(ownVolumes = ownVolumes + (own to fit), touched = true)
    }

    /** Сверить с нынешней своей посудой: удалённая уходит, а новый чай узнаёт, на какую вставать. [all]: недавние первыми. */
    fun withDishes(all: List<OwnVessel>): FormState {
        val here = all.filter { !it.gone }
        val chosen = here.firstOrNull { it.id == ownVessel }
        val first = if (isEdit) emptyList() else here.filter { it.gongfu && it.memory in Vessel.standard }
        val picked = when {
            ownVessel == null -> this
            chosen == null -> copy(ownVessel = null, vessel = vessel?.let { if (it in Vessel.standard) it else Vessel.Gaiwan })
            else -> copy(vessel = chosen.memory)
        }
        return picked.copy(
            ownVolumes = here.associate { it.id to it.volume } + ownVolumes.filterKeys { id -> here.any { it.id == id } },
            mine = first.reversed().associate { it.memory to it.id },
        )
    }

    /** Карточку заполнил ИИ, и её ещё не проверили. */
    val fromAi: Boolean get() = !isEdit && (ai.isNotEmpty() || aiType)

    /** Пустые поля, которые умеет заполнить ИИ. */
    val holes: List<Field> get() = HOLES.filter { get(it).isBlank() }

    /** Что ждёт человека после ответа ИИ: ошибки и то, чего он не нашёл. */
    val waitingFields: List<Field> get() = Field.entries.filter { it in errors || (it in none && get(it).isBlank()) }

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
        ai = ai - field,
        none = none - field,
        numbersEdited = numbersEdited || (numbersFrom != null && field in SCHEME_FIELDS),
    )

    /** Ответ ИИ на новый чай. Вписанные человеком название и тип не заменяются. */
    fun answered(answer: TeaAnswer, words: AnswerWords): FormState {
        val found = answer.fields(words)
        val name = get(Field.Name).trim()
        val filled = if (name.isEmpty()) found else found - Field.Name
        val marks = filled.filterValues { it.isNotBlank() }.mapValues { (field, text) -> text.take(field.max) }
        return copy(
            type = type ?: answer.type,
            rinses = answer.rinses ?: 0,
            values = marks + (if (name.isEmpty()) emptyMap() else mapOf(Field.Name to name)) +
                // Страница, по которой заполняли, и есть страница магазина
                (if (ask.link.isEmpty()) emptyMap() else mapOf(Field.Link to ask.link)),
            errors = emptyMap(),
            touched = true,
            fromScheme = false,
            // Тип, выбранный потом, не должен стереть то, что нашёл ИИ
            own = SCHEME_FIELDS.filter { it in marks }.toSet(),
            ownRinses = answer.rinses != null,
            ask = ask.copy(waiting = false),
            ai = marks.keys,
            aiType = type == null && answer.type != null,
            none = HOLES.filter { it !in marks }.toSet(),
            low = answer.low,
            numbersFrom = answer.from.takeIf { answer.gongfu.isNotEmpty() || answer.western.isNotEmpty() },
            numbersEdited = false,
            sources = if (answer.usedLink && ask.link.isNotEmpty()) listOf(ask.link) else emptyList(),
            palate = if (palate.isEmpty()) answer.palate else palate,
        ).checkedAll()
    }

    /** Ответ ИИ на готовую карточку: заполняются только пустые поля. */
    fun refilled(answer: TeaAnswer, words: AnswerWords): FormState {
        val wanted = holes.toMutableSet()
        // Вес и вкус проливов имеют смысл только вместе с самими проливами
        if (Field.Gongfu in wanted) wanted += listOf(Field.GongfuRatio, Field.GongfuNotes).filter { get(it).isBlank() }
        if (Field.Western in wanted) wanted += listOf(Field.WesternRatio).filter { get(it).isBlank() }
        val marks = answer.fields(words).filter { (field, text) -> field in wanted && text.isNotBlank() }.mapValues { (field, text) -> text.take(field.max) }
        val numbers = marks.keys.any { it in SCHEME_FIELDS }
        return copy(
            values = values + marks,
            errors = errors - marks.keys,
            touched = touched || marks.isNotEmpty(),
            fromScheme = fromScheme && !numbers,
            own = own + marks.keys.filter { it in SCHEME_FIELDS },
            ai = ai + marks.keys,
            none = HOLES.filter { it in wanted && it !in marks }.toSet(),
            numbersEdited = numbersEdited || (numbers && numbersFrom != null),
            numbersFrom = numbersFrom ?: answer.from.takeIf { numbers },
            palate = if (palate.isEmpty()) answer.palate else palate,
        )
    }

    private fun TeaAnswer.fields(words: AnswerWords): Map<Field, String> = mapOf(
        Field.Name to name,
        Field.TempMin to (waterMin ?: waterMax)?.toString().orEmpty(),
        Field.TempMax to (waterMax ?: waterMin)?.toString().orEmpty(),
        Field.RinseSec to rinseSec?.toString().orEmpty(),
        Field.Rest to restSec?.toString().orEmpty(),
        Field.Gongfu to gongfu.joinToString(", "),
        Field.GongfuNotes to gongfuNotes.joinToString("\n"),
        Field.Western to western.joinToString(", "),
        Field.GongfuRatio to gongfuRatio?.let(words.number).orEmpty(),
        Field.WesternRatio to westernRatio?.let(words.number).orEmpty(),
        Field.Taste to taste.joinToString(", "),
        Field.Region to region,
        Field.Processing to processing,
        Field.BestVessel to vessel?.let(words.vessel).orEmpty(),
        Field.Harvest to listOfNotNull(season?.let(words.season), year?.toString()).joinToString(" ").replaceFirstChar { it.uppercase() },
    )

    /** Проверка после ухода из поля. Границы температуры, вес и остаток зависят друг от друга, поэтому проверяются вместе. */
    fun checked(field: Field): FormState {
        val group = when (field) {
            Field.TempMin, Field.TempMax -> listOf(Field.TempMin, Field.TempMax)
            Field.PackGrams, Field.Left -> listOf(Field.PackGrams, Field.Left)
            else -> listOf(field)
        }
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
        numbersEdited = numbersEdited || numbersFrom != null,
    )

    /** Тип подставляет обычную схему. Вписанное самим не заменяет, а при своих проливах не меняет ничего. */
    fun withType(next: TeaType, format: (Double) -> String): FormState {
        val typed = copy(type = next, touched = true, aiType = false)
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
            numbersFrom = if (s.gongfu.isNotEmpty()) NumbersFrom.Type else null,
            numbersEdited = own.isNotEmpty() || ownRinses,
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
            Field.Left -> checkNumber(text, 0.0, 20_000.0, "0", "20000") ?: run {
                val weight = parseNumber(get(Field.PackGrams))
                val left = parseNumber(text)
                if (!stocked && weight != null && left != null && left > weight) FieldError(R.string.error_left_more) else null
            }
            Field.Link -> if (linkOf(text) == null) FieldError(R.string.ask_link_bad) else null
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
        if (ask != AskData()) {
            put("waiting", ask.waiting)
            // По этим именам снимки находят копия и уборка (draftPhotos)
            ask.pack?.let { put("pack", it) }
            ask.leaf?.let { put("leaf", it) }
            put("link", ask.link)
            put("picture", ask.picture.name)
        }
        put("ai", JSONArray(ai.map { it.name }))
        put("aiType", aiType)
        put("none", JSONArray(none.map { it.name }))
        put("low", low)
        numbersFrom?.let { put("numbersFrom", it.name) }
        put("numbersEdited", numbersEdited)
        put("sources", JSONArray(sources))
        vessel?.let { put("vessel", it.name) }
        put("volumes", JSONObject().apply { volumes.forEach { (vessel, ml) -> put(vessel.name, ml) } })
        ownVessel?.let { put("ownVessel", it) }
        put("ownVolumes", JSONObject().apply { ownVolumes.forEach { (id, ml) -> put(id.toString(), ml) } })
        put("stocked", stocked)
        if (palate.isNotEmpty()) put("palate", JSONArray(palate))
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
            numbersFrom = numbersFrom,
            numbersEdited = numbersFrom != null && numbersEdited,
            sources = sources,
            palate = app.chaiapp.core.tea.normalizePalate(palate),
        )
        return tea.copy(
            vessel = shownVessel,
            gaiwanVolume = volumeOf(Vessel.Gaiwan),
            yixingVolume = volumeOf(Vessel.Yixing),
            westernVolume = volumeOf(Vessel.Western),
            ownVessel = shownOwn,
            // Чай помнит объём только той посуды, в которой его заваривали
            ownVolumes = before?.ownVolumes.orEmpty() + listOfNotNull(shownOwn).associateWith { volume },
        )
    }

    /** Пачки после сохранения. Пустая покупка пачки не заводит. */
    fun toPacks(old: List<Pack>, currency: String): List<Pack> {
        val weight = parseNumber(get(Field.PackGrams))
        val price = parseNumber(get(Field.Price))
        val harvest = get(Field.Harvest).trim()
        val shop = get(Field.Shop).trim()
        val left = parseNumber(get(Field.Left))
        val link = linkOf(get(Field.Link)).orEmpty()
        if (old.isEmpty() && weight == null && left == null && price == null && harvest.isEmpty() && shop.isEmpty() && link.isEmpty()) return emptyList()
        val packs = if (old.sumOf { it.grams } > 0) {
            editLastPack(old, weight?.let(::clean), left)
        } else {
            // Вес вписан впервые. Пачка могла быть начата, а мог быть известен только остаток
            val grams = clean(weight ?: left ?: 0.0)
            old.dropLast(1) + (old.lastOrNull() ?: Pack()).copy(grams = grams, left = left?.let(::clean) ?: grams)
        }
        val last = packs.last()
        return packs.dropLast(1) + last.copy(
            price = price,
            // Прежняя цена остаётся в своей валюте, новая берёт нынешнюю
            currency = if (price == last.price && last.currency.isNotEmpty()) last.currency else currency,
            harvest = harvest,
            shop = shop,
            link = link,
        )
    }

    companion object {
        const val MAX_INFUSIONS = 20
        private const val MAX_TASTES = 5
        private const val DEFAULT_TEMP = 95
        private val HOLES = listOf(Field.Gongfu, Field.Western, Field.Taste, Field.Region, Field.Processing, Field.BestVessel, Field.Harvest)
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
                numbersFrom = tea.numbersFrom,
                numbersEdited = tea.numbersEdited,
                sources = tea.sources,
                vessel = tea.vessel,
                volumes = mapOf(Vessel.Gaiwan to tea.gaiwanVolume, Vessel.Yixing to tea.yixingVolume, Vessel.Western to tea.westernVolume),
                ownVessel = tea.ownVessel,
                ownVolumes = tea.ownVolumes,
                stocked = full.packTotal > 0,
                palate = tea.palate,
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
                    Field.Link to pack?.link.orEmpty(),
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
                ask = AskData(
                    waiting = json.optBoolean("waiting"),
                    pack = json.optString("pack").ifEmpty { null },
                    leaf = json.optString("leaf").ifEmpty { null },
                    link = json.optString("link"),
                    // В черновике прежнего вида был только переключатель «Нарисовать картинку»
                    picture = PictureKind.entries.firstOrNull { it.name == json.optString("picture") }
                        ?: if (json.optBoolean("draw", true)) PictureKind.Pack else PictureKind.Ready,
                ),
                ai = json.fields("ai"),
                aiType = json.optBoolean("aiType"),
                none = json.fields("none"),
                low = json.optBoolean("low"),
                numbersFrom = NumbersFrom.entries.firstOrNull { it.name == json.optString("numbersFrom") },
                numbersEdited = json.optBoolean("numbersEdited"),
                sources = json.optJSONArray("sources")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty().filter { it.startsWith("https://") },
                vessel = Vessel.entries.firstOrNull { it.name == json.optString("vessel") },
                volumes = json.optJSONObject("volumes")?.let { saved ->
                    Vessel.entries.filter { saved.has(it.name) }.associateWith { saved.getInt(it.name).coerceIn(VOLUME_RANGE) }
                }.orEmpty(),
                ownVessel = if (json.has("ownVessel")) json.getLong("ownVessel") else null,
                ownVolumes = json.optJSONObject("ownVolumes")?.let { saved ->
                    saved.keys().asSequence().associate { it.toLong() to saved.getInt(it).coerceIn(VOLUME_RANGE) }
                }.orEmpty(),
                stocked = json.optBoolean("stocked"),
                palate = json.optJSONArray("palate")?.let { list ->
                    app.chaiapp.core.tea.normalizePalate(List(list.length()) { list.optInt(it, 0) })
                }.orEmpty(),
            )
        }.getOrNull()

        private fun JSONObject.fields(name: String): Set<Field> {
            val saved = optJSONArray(name) ?: return emptySet()
            val names = List(saved.length()) { saved.getString(it) }
            return Field.entries.filter { it.name in names }.toSet()
        }
    }
}

/** Удалённый чай править уже нельзя. */
val TeaFull.isGone: Boolean get() = tea.status == TeaStatus.Gone
