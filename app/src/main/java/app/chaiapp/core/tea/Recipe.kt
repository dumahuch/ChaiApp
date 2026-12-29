package app.chaiapp.core.tea

import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.Tweak
import kotlin.math.abs
import kotlin.math.floor

/* Расчёты карточки. Рецепт и поправки хранятся раздельно, здесь они складываются. */

const val LOW_BREWS = 5
val VOLUME_RANGE = 30..1500
val GRAMS_RANGE = 0.5..50.0

/** Посуда, для способа которой есть время проливов. */
fun vesselsFor(tea: Tea): List<Vessel> =
    Vessel.entries.filter { if (it.gongfu) tea.gongfu.isNotEmpty() else tea.western.isNotEmpty() }

/** С какой посуды начать: по словам из «Лучшая посуда», иначе первая из подходящих [fit]. */
fun bestVessel(words: String, fit: List<Vessel>): Vessel {
    val text = words.lowercase()
    val wanted = when {
        "исин" in text || "yixing" in text -> Vessel.Yixing
        "гайван" in text || "gaiwan" in text -> Vessel.Gaiwan
        listOf("чайник", "кружк", "стакан", "стекл", "teapot", "mug", "glass", "cup").any { it in text } -> Vessel.Western
        else -> null
    }
    return wanted?.takeIf { it in fit } ?: fit.firstOrNull() ?: Vessel.Gaiwan
}

val Tea.isGongfu: Boolean get() = (vessel.gongfu && gongfu.isNotEmpty()) || western.isEmpty()
val Tea.infusions: List<Int> get() = if (isGongfu) gongfu else western
val Tea.volume: Int
    get() = when (vessel) {
        Vessel.Gaiwan -> gaiwanVolume
        Vessel.Yixing -> yixingVolume
        Vessel.Western -> westernVolume
    }

fun Tea.withVolume(value: Int): Tea {
    val ml = value.coerceIn(VOLUME_RANGE)
    return when (vessel) {
        Vessel.Gaiwan -> copy(gaiwanVolume = ml)
        Vessel.Yixing -> copy(yixingVolume = ml)
        Vessel.Western -> copy(westernVolume = ml)
    }
}

/** Граммы по рецепту. Null: вес в рецепте не указан. */
val Tea.recipeGrams: Double?
    get() = (if (isGongfu) gongfuRatio else westernRatio)?.takeIf { it > 0 }?.let { toHalf(it * volume / 100) }

private fun TeaFull.tweak(step: String): Double? = tweaks.firstOrNull { it.vessel == tea.vessel && it.step == step }?.value

/** Граммы с поправкой. Поправка хранится как граммы на 100 мл, поэтому следует за объёмом. */
val TeaFull.grams: Double? get() = tweak(Tweak.GRAMS)?.let { toHalf(it * tea.volume / 100) } ?: tea.recipeGrams

/** Поправка к граммам или null, если они совпали с рецептом и хранить нечего. */
fun TeaFull.gramsTweak(value: Double): Tweak? {
    val grams = toHalf(value).coerceIn(GRAMS_RANGE)
    return if (grams == tea.recipeGrams) null else Tweak(tea.id, tea.vessel, Tweak.GRAMS, grams / tea.volume * 100)
}

/** Время шага по рецепту. */
fun Tea.recipeSeconds(step: String): Int? = when (step) {
    Tweak.RINSE -> rinseSec
    Tweak.REST -> restSec
    else -> Tweak.brewIndex(step)?.let { infusions.getOrNull(it) }
}

/** Время шага с поправкой. */
fun TeaFull.seconds(step: String): Int = tweak(step)?.toInt() ?: tea.recipeSeconds(step) ?: 0

/** Поправки нынешней посуды, которые и правда отличаются от рецепта. */
val TeaFull.activeTweaks: List<Tweak>
    get() = tweaks.filter { it.vessel == tea.vessel }.filter {
        if (it.step == Tweak.GRAMS) grams != tea.recipeGrams else tea.recipeSeconds(it.step).let { base -> base != null && base != it.value.toInt() }
    }

/** После правки рецепта поправка к изменённому полю теряет смысл, остальные живут дальше. */
fun survivingTweaks(tweaks: List<Tweak>, old: Tea, new: Tea): List<Tweak> = tweaks.filter { tweak ->
    val gongfu = tweak.vessel.gongfu
    val before = old.copy(vessel = tweak.vessel)
    val after = new.copy(vessel = tweak.vessel)
    when {
        after.isGongfu != gongfu -> false
        tweak.step == Tweak.GRAMS -> if (gongfu) old.gongfuRatio == new.gongfuRatio else old.westernRatio == new.westernRatio
        else -> before.recipeSeconds(tweak.step) == after.recipeSeconds(tweak.step)
    }
}

/* Остаток */

val TeaFull.packTotal: Double get() = packs.sumOf { it.grams }
val TeaFull.left: Double get() = packs.sumOf { it.left }

/** На сколько полных заварок хватит. Null: граммы не указаны, считать не из чего. */
val TeaFull.brewsLeft: Int? get() = grams?.let { floor(left / it + 1e-6).toInt() }
val TeaFull.isLow: Boolean get() = packTotal > 0 && (left <= 0 || brewsLeft.let { it != null && it < LOW_BREWS })

/** Уровень в чайнице: рисунка четыре, границы из дизайн-кода. */
enum class JarLevel { Full, Half, Low, Empty }

fun jarLevel(part: Double): JarLevel = when {
    part <= 0 -> JarLevel.Empty
    part > 0.7 -> JarLevel.Full
    part >= 0.3 -> JarLevel.Half
    else -> JarLevel.Low
}

/** Блин, из которого пьют: сколько от него осталось и есть ли ещё один за ним. */
data class CakeStock(val part: Double, val spare: Boolean)

/** Null: блинов не осталось. Пьют из старой пачки первой, как в [consume]. */
fun cakeStock(packs: List<Pack>): CakeStock? {
    val current = packs.firstOrNull { it.left > 0 } ?: return null
    val part = if (current.grams > 0) (current.left / current.grams).coerceAtMost(1.0) else 1.0
    return CakeStock(part, packs.count { it.left > 0 } > 1)
}

/** Списать граммы: сначала из старых пачек. Опустевшие уходят, последняя остаётся всегда. */
fun consume(packs: List<Pack>, grams: Double): List<Pack> {
    var rest = grams
    val after = packs.map { pack ->
        val taken = minOf(pack.left, rest)
        rest -= taken
        pack.copy(left = clean(pack.left - taken))
    }
    return after.filterIndexed { index, pack -> pack.left > 0.01 || index == after.lastIndex }
}

/** 0.1 + 0.2 не должно показать лишнего знака и оставить пылинку в пустой пачке. */
fun clean(value: Double): Double = (Math.round(value * 100) / 100.0).let { if (abs(it) < 0.01) 0.0 else it }

/** Правка пачки в форме: [grams] вес на упаковке, [left] сколько осталось всего (null: поле не трогали). */
fun editLastPack(packs: List<Pack>, grams: Double?, left: Double?): List<Pack> {
    val last = packs.lastOrNull() ?: Pack()
    val wasTotal = packs.sumOf { it.left }
    val untouched = last.left == last.grams
    val weight = grams ?: last.grams
    var edited = packs.dropLast(1) + last.copy(grams = weight, left = if (untouched) weight else minOf(last.left, weight))
    if (left != null && left != clean(wasTotal)) {
        val now = edited.sumOf { it.left }
        edited = if (left < now) {
            consume(edited, now - left)
        } else {
            edited.dropLast(1) + edited.last().let { it.copy(left = clean(it.left + left - now)) }
        }
        edited = edited.dropLast(1) + edited.last().let { it.copy(grams = maxOf(it.grams, it.left)) }
    }
    return edited
}

val Tea.averageRating: Double? get() = if (ratingCount > 0) ratingSum.toDouble() / ratingCount else null
val Tea.lastSeenAt: Long get() = lastBrewAt ?: createdAt
