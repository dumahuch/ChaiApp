package app.chaiapp.core.data

import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.linkOf
import org.json.JSONArray
import org.json.JSONObject

/* Опись резервной копии: всё из базы одним текстом. Ключей ИИ здесь нет и быть не может: в базе их нет. */

/** Растёт, когда старое приложение уже не сможет прочитать новую копию правильно. 2: своя посуда и страница магазина. */
const val BACKUP_FORMAT = 2

private const val APP = "ChaiApp"
private const val MAX_TEXT = 100_000
private const val MAX_LIST = 200

/** С 1970 до 9999 года. */
private val TIMES = 0..253_402_300_799_999L

/** Имя своего снимка. Всё прочее в копии не принимается: по имени строится путь к файлу. */
val PHOTO_NAME = Regex("[A-Za-z0-9_-]{1,64}\\.(jpg|webp)")

/** Копию сделала более новая версия приложения. */
class NewerBackup : Exception()

/** Это не копия ChaiApp, или она повреждена. */
class BadBackup(why: String, cause: Throwable? = null) : Exception(why, cause)

private fun need(ok: Boolean, why: () -> String) {
    if (!ok) throw BadBackup(why())
}

/** Снимки из черновика: картинка чая и то, что снято для ИИ. */
fun draftPhotos(form: String): List<String> =
    runCatching { JSONObject(form) }.getOrNull()?.let { json -> listOf("photo", "pack", "leaf").map { json.optString(it) }.filter { it.isNotEmpty() } }.orEmpty()

/** Все снимки, на которые ссылается копия. */
val Snapshot.photoNames: Set<String>
    get() = (teas.mapNotNull { it.photo } + vessels.flatMap { listOfNotNull(it.shot, it.art) } + drafts.flatMap { draftPhotos(it.form) }).toSet()

fun Snapshot.toJson(createdAt: Long): String = JSONObject().apply {
    put("app", APP)
    put("format", BACKUP_FORMAT)
    put("createdAt", createdAt)
    put("teas", array(teas) { tea ->
        put("id", tea.id)
        put("name", tea.name)
        put("type", tea.type.name)
        put("status", tea.status.name)
        put("createdAt", tea.createdAt)
        tea.lastBrewAt?.let { put("lastBrewAt", it) }
        put("ratingCount", tea.ratingCount)
        put("ratingSum", tea.ratingSum)
        put("tempMin", tea.tempMin)
        put("tempMax", tea.tempMax)
        put("rinses", tea.rinses)
        put("rinseSec", tea.rinseSec)
        put("restSec", tea.restSec)
        put("gongfu", JSONArray(tea.gongfu))
        put("gongfuNotes", JSONArray(tea.gongfuNotes))
        put("western", JSONArray(tea.western))
        tea.gongfuRatio?.let { put("gongfuRatio", it) }
        tea.westernRatio?.let { put("westernRatio", it) }
        put("taste", JSONArray(tea.taste))
        put("region", tea.region)
        put("processing", tea.processing)
        put("bestVessel", tea.bestVessel)
        put("note", tea.note)
        tea.photo?.let { put("photo", it) }
        put("vessel", tea.vessel.name)
        put("gaiwanVolume", tea.gaiwanVolume)
        put("yixingVolume", tea.yixingVolume)
        put("westernVolume", tea.westernVolume)
        tea.numbersFrom?.let { put("numbersFrom", it.name) }
        put("numbersEdited", tea.numbersEdited)
        put("sources", JSONArray(tea.sources))
        tea.ownVessel?.let { put("ownVessel", it) }
        put("ownVolumes", array(tea.ownVolumes.entries.toList()) { put("vessel", it.key).put("volume", it.value) })
        if (tea.palate.isNotEmpty()) put("palate", JSONArray(tea.palate))
    })
    put("vessels", array(vessels) { vessel ->
        put("id", vessel.id)
        put("name", vessel.name)
        put("kind", vessel.kind.name)
        put("gongfu", vessel.gongfu)
        put("volume", vessel.volume)
        put("createdAt", vessel.createdAt)
        put("pick", vessel.pick.name)
        vessel.shot?.let { put("shot", it) }
        vessel.art?.let { put("art", it) }
        put("gone", vessel.gone)
    })
    put("packs", array(packs) { pack ->
        put("id", pack.id)
        put("teaId", pack.teaId)
        put("grams", pack.grams)
        put("left", pack.left)
        pack.price?.let { put("price", it) }
        put("currency", pack.currency)
        put("harvest", pack.harvest)
        put("shop", pack.shop)
        put("link", pack.link)
    })
    put("tweaks", array(tweaks) { tweak ->
        put("teaId", tweak.teaId)
        put("vessel", tweak.vessel.name)
        put("step", tweak.step)
        put("value", tweak.value)
    })
    put("brews", array(brews) { brew ->
        put("id", brew.id)
        put("teaId", brew.teaId)
        put("at", brew.at)
        put("vessel", brew.vessel.name)
        put("volume", brew.volume)
        put("grams", brew.grams)
        put("seconds", JSONArray(brew.seconds))
        put("rating", brew.rating)
        put("note", brew.note)
        put("auto", brew.auto)
        brew.taken?.let { put("taken", it) }
        brew.ownVessel?.let { put("ownVessel", it) }
    })
    put("drafts", array(drafts) { draft ->
        put("id", draft.id)
        put("savedAt", draft.savedAt)
        put("form", draft.form)
    })
    put("settings", array(settings) { setting ->
        put("name", setting.name)
        put("value", setting.value)
    })
}.toString()

/** Разбирает опись и проверяет связи и пределы. Бросает [BadBackup] или [NewerBackup]. */
fun snapshotOf(text: String): Snapshot {
    val snapshot = try {
        val root = JSONObject(text)
        need(root.getString("app") == APP) { "чужой файл" }
        val format = root.getInt("format")
        if (format > BACKUP_FORMAT) throw NewerBackup()
        need(format >= 1) { "версия описи $format" }
        read(root)
    } catch (e: NewerBackup) {
        throw e
    } catch (e: BadBackup) {
        throw e
    } catch (e: Exception) {
        throw BadBackup("опись не разобрать", e)
    }
    check(snapshot)
    return snapshot
}

private fun read(root: JSONObject) = Snapshot(
    teas = root.objects("teas") { o ->
        Tea(
            id = o.getLong("id"),
            name = o.text("name"),
            type = TeaType.valueOf(o.getString("type")),
            status = TeaStatus.valueOf(o.getString("status")),
            createdAt = o.getLong("createdAt"),
            lastBrewAt = if (o.has("lastBrewAt")) o.getLong("lastBrewAt") else null,
            ratingCount = o.getInt("ratingCount"),
            ratingSum = o.getInt("ratingSum"),
            tempMin = o.getInt("tempMin"),
            tempMax = o.getInt("tempMax"),
            rinses = o.getInt("rinses"),
            rinseSec = o.getInt("rinseSec"),
            restSec = o.getInt("restSec"),
            gongfu = o.numbers("gongfu"),
            gongfuNotes = o.texts("gongfuNotes"),
            western = o.numbers("western"),
            gongfuRatio = o.optionalNumber("gongfuRatio"),
            westernRatio = o.optionalNumber("westernRatio"),
            taste = o.texts("taste"),
            region = o.text("region"),
            processing = o.text("processing"),
            bestVessel = o.text("bestVessel"),
            note = o.text("note"),
            photo = if (o.has("photo")) o.getString("photo") else null,
            vessel = Vessel.valueOf(o.getString("vessel")),
            gaiwanVolume = o.getInt("gaiwanVolume"),
            yixingVolume = o.getInt("yixingVolume"),
            westernVolume = o.getInt("westernVolume"),
            // В копиях из 0.1 этого нет
            numbersFrom = NumbersFrom.entries.firstOrNull { it.name == o.optString("numbersFrom") },
            numbersEdited = o.optBoolean("numbersEdited"),
            sources = if (o.has("sources")) o.texts("sources").filter { it.startsWith("https://") } else emptyList(),
            // В копиях из 0.1 и 0.2 своей посуды нет
            ownVessel = if (o.has("ownVessel")) o.getLong("ownVessel") else null,
            ownVolumes = if (o.has("ownVolumes")) o.objects("ownVolumes") { it.getLong("vessel") to it.getInt("volume") }.toMap() else emptyMap(),
            palate = if (o.has("palate")) app.chaiapp.core.tea.normalizePalate(o.numbers("palate")) else emptyList(),
        )
    },
    packs = root.objects("packs") { o ->
        Pack(
            id = o.getLong("id"),
            teaId = o.getLong("teaId"),
            grams = o.number("grams"),
            left = o.number("left"),
            price = o.optionalNumber("price"),
            currency = o.text("currency"),
            harvest = o.text("harvest"),
            shop = o.text("shop"),
            link = linkOf(o.optString("link")).orEmpty(),
        )
    },
    tweaks = root.objects("tweaks") { o ->
        Tweak(o.getLong("teaId"), Vessel.valueOf(o.getString("vessel")), o.text("step"), o.number("value"))
    },
    brews = root.objects("brews") { o ->
        Brew(
            id = o.getLong("id"),
            teaId = o.getLong("teaId"),
            at = o.getLong("at"),
            vessel = Vessel.valueOf(o.getString("vessel")),
            volume = o.getInt("volume"),
            grams = o.number("grams"),
            seconds = o.numbers("seconds"),
            rating = o.getInt("rating"),
            note = o.text("note"),
            auto = o.getBoolean("auto"),
            taken = o.optionalNumber("taken"),
            ownVessel = if (o.has("ownVessel")) o.getLong("ownVessel") else null,
        )
    },
    vessels = if (!root.has("vessels")) emptyList() else root.objects("vessels") { o ->
        OwnVessel(
            id = o.getLong("id"),
            name = o.text("name"),
            kind = VesselKind.valueOf(o.getString("kind")),
            gongfu = o.getBoolean("gongfu"),
            volume = o.getInt("volume"),
            createdAt = o.getLong("createdAt"),
            pick = VesselPick.valueOf(o.getString("pick")),
            shot = if (o.has("shot")) o.getString("shot") else null,
            art = if (o.has("art")) o.getString("art") else null,
            gone = o.getBoolean("gone"),
        )
    },
    drafts = root.objects("drafts") { o -> Draft(o.getLong("id"), o.getLong("savedAt"), o.text("form")) },
    settings = root.objects("settings") { o -> Setting(o.text("name"), o.text("value")) },
)

private fun check(snapshot: Snapshot) = with(snapshot) {
    fun unique(ids: List<Long>, what: String) = need(ids.all { it > 0 } && ids.toSet().size == ids.size) { "номера: $what" }
    unique(teas.map { it.id }, "чаи")
    unique(packs.map { it.id }, "пачки")
    unique(brews.map { it.id }, "записи")
    unique(drafts.map { it.id }, "черновики")
    unique(vessels.map { it.id }, "посуда")
    val dishes = vessels.associateBy { it.id }
    need(teas.all { it.ownVessel == null || dishes[it.ownVessel]?.gone == false } && brews.all { it.ownVessel == null || it.ownVessel in dishes }) { "посуды нет" }
    // Посуда для гунфу без своей посуды не бывает: рисовать и считать её нечем
    need(teas.all { it.ownVessel != null || it.vessel in Vessel.standard }) { "посуда чая" }
    need(vessels.all { it.volume in VOLUME_RANGE } && teas.all { tea -> tea.ownVolumes.values.all { it > 0 } }) { "объём посуды" }
    val known = teas.mapTo(HashSet()) { it.id }
    need(packs.all { it.teaId in known } && brews.all { it.teaId in known } && tweaks.all { it.teaId in known }) { "запись без чая" }
    need(tweaks.map { Triple(it.teaId, it.vessel, it.step) }.toSet().size == tweaks.size) { "повтор настройки чая" }
    need(settings.map { it.name }.toSet().size == settings.size) { "повтор настройки" }
    need(settings.all { it.name != TeaRepository.CURRENCY || it.value.length <= 8 }) { "валюта" }
    need(photoNames.all(PHOTO_NAME::matches)) { "имя снимка" }
    // Только то, от чего приложение зависло бы или упало: обычные пределы полей проверяет форма
    need(teas.all { it.rinses in 0..MAX_LIST && minOf(it.gaiwanVolume, it.yixingVolume, it.westernVolume) > 0 && it.createdAt in TIMES && it.palate.size <= 6 && it.palate.all { v -> v in 0..3 } }) { "числа: чаи" }
    need(packs.all { it.grams >= 0 && it.left >= 0 }) { "числа: пачки" }
    need(brews.all { it.volume > 0 && it.grams >= 0 && it.rating in 0..5 && it.at in TIMES }) { "числа: записи" }
}

private fun <T> array(items: List<T>, fill: JSONObject.(T) -> Unit): JSONArray =
    JSONArray().also { out -> items.forEach { out.put(JSONObject().apply { fill(it) }) } }

private fun <T> JSONObject.objects(name: String, make: (JSONObject) -> T): List<T> {
    val list = getJSONArray(name)
    return List(list.length()) { make(list.getJSONObject(it)) }
}

private fun JSONObject.text(name: String): String = getString(name).also { need(it.length <= MAX_TEXT) { "слишком длинно: $name" } }

private fun JSONObject.number(name: String): Double = getDouble(name).also { need(it.isFinite()) { "не число: $name" } }

private fun JSONObject.optionalNumber(name: String): Double? = if (has(name)) number(name) else null

private fun JSONObject.numbers(name: String): List<Int> {
    val list = getJSONArray(name)
    need(list.length() <= MAX_LIST) { "слишком много: $name" }
    return List(list.length()) { list.getInt(it) }
}

private fun JSONObject.texts(name: String): List<String> {
    val list = getJSONArray(name)
    need(list.length() <= MAX_LIST) { "слишком много: $name" }
    return List(list.length()) { list.getString(it).also { text -> need(text.length <= MAX_TEXT) { "слишком длинно: $name" } } }
}
