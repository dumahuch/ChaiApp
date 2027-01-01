package app.chaiapp.core.tea

import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.TeaStatus

/** Сколько оценённых чаепитий нужно, чтобы собрать осмысленный профиль. */
const val PROFILE_MIN_BREWS = 5

/** Как в среднем заходит вкус или тип чая. */
enum class TasteMood { Liked, Disliked, Mixed, Untried }

/** Конкретный чай внутри шторки типа или вкуса. */
data class ProfileTea(
    val id: Long,
    val name: String,
    val type: TeaType,
    val brews: Int,
    val average: Double?,
    val tastes: List<String>,
    val gone: Boolean,
)

/** Одна ось ощущений во рту: где в среднем любимые чаи (4–5) и где «не пошло» (1–2). */
data class PalateStat(
    val axis: PalateAxis,
    val likeAvg: Double?,
    val dislikeAvg: Double?,
    val likeCount: Int,
    val dislikeCount: Int,
)

/** Один из 9 секторов круга вкусов. */
data class FamilyStat(
    val family: TasteFamily,
    val brews: Int,
    val likeBrews: Int,
    val dislikeBrews: Int,
    val average: Double?,
    val mood: TasteMood,
    val noteHits: Map<String, Int>,
    val teas: List<ProfileTea>,
)

/** Один тип чая в профиле и конкретные чаи этого типа. */
data class TypeStat(
    val type: TeaType,
    val brews: Int,
    val ratedBrews: Int,
    val average: Double?,
    val mood: TasteMood,
    val teas: List<ProfileTea>,
)

/** Весь чайный профиль: считается на телефоне без ИИ по дневнику. */
data class TeaProfile(
    val totalBrews: Int,
    val ratedBrews: Int,
    val ratedTeas: Int,
    val palate: List<PalateStat>,
    val likedAxes: List<PalateAxis>,
    val dislikedAxes: List<PalateAxis>,
    val families: List<FamilyStat>,
    val types: List<TypeStat>,
) {
    val ready: Boolean get() = ratedBrews >= PROFILE_MIN_BREWS
    val remaining: Int get() = maxOf(0, PROFILE_MIN_BREWS - ratedBrews)
    val hasPalate: Boolean get() = palate.any { it.likeAvg != null || it.dislikeAvg != null }
    val likedFamilies: List<TasteFamily> get() = families.filter { it.mood == TasteMood.Liked }.sortedByDescending { it.likeBrews }.map { it.family }
    val dislikedFamilies: List<TasteFamily> get() = families.filter { it.mood == TasteMood.Disliked }.sortedByDescending { it.dislikeBrews }.map { it.family }
}

private fun moodOf(average: Double?): TasteMood = when {
    average == null -> TasteMood.Untried
    average >= 3.8 -> TasteMood.Liked
    average <= 2.5 -> TasteMood.Disliked
    else -> TasteMood.Mixed
}

/** Собрать чайный профиль из записей дневника. [language]: "Russian" или "English". */
fun buildTeaProfile(brews: List<BrewFull>, language: String): TeaProfile {
    val rated = brews.filter { it.brew.rating > 0 }
    val ratedTeas = rated.map { it.tea.id }.toSet().size

    // 1. Ощущения во рту (6 осей: любимые 4–5 против «не пошло» 1–2)
    val palate = PalateAxis.entries.mapIndexed { index, axis ->
        val liked = rated.filter { it.brew.rating >= 4 }.mapNotNull { it.tea.palate.getOrNull(index)?.takeIf { v -> v in PALATE_MIN..PALATE_MAX } }
        val disliked = rated.filter { it.brew.rating <= 2 }.mapNotNull { it.tea.palate.getOrNull(index)?.takeIf { v -> v in PALATE_MIN..PALATE_MAX } }
        PalateStat(
            axis = axis,
            likeAvg = liked.takeIf { it.isNotEmpty() }?.average(),
            dislikeAvg = disliked.takeIf { it.isNotEmpty() }?.average(),
            likeCount = liked.size,
            dislikeCount = disliked.size,
        )
    }
    val likedAxes = palate
        .filter { (it.likeAvg ?: 0.0) >= 2.2 }
        .sortedByDescending { it.likeAvg ?: 0.0 }
        .take(2)
        .map { it.axis }
    val dislikedAxes = palate
        .filter { stat ->
            val bad = stat.dislikeAvg ?: return@filter false
            val good = stat.likeAvg
            bad >= 2.2 && (good == null || bad > good + 0.3)
        }
        .sortedByDescending { it.dislikeAvg ?: 0.0 }
        .take(2)
        .map { it.axis }

    // 2. Круг вкусов (9 семейств ITMA, считаем по оценённым чаепитиям)
    val families = TasteFamily.entries.map { family ->
        val matchingBrews = rated.filter { full -> family in tasteFamiliesOf(full.tea.taste) }
        val avg = matchingBrews.takeIf { it.isNotEmpty() }?.map { it.brew.rating }?.average()
        val likeBrews = matchingBrews.count { it.brew.rating >= 4 }
        val dislikeBrews = matchingBrews.count { it.brew.rating <= 2 }
        val teasById = matchingBrews.groupBy { it.tea.id }
        val notes = family.notes(language)
        val hits = LinkedHashMap<String, Int>()
        teasById.values.forEach { teaBrews ->
            val tea = teaBrews.first().tea
            val matchedInTea = HashSet<String>()
            tea.taste.forEach { raw ->
                if (tasteFamilyOf(raw) != family) return@forEach
                val exact = notes.firstOrNull { it.equals(raw.trim(), ignoreCase = true) }
                val label = exact ?: raw.trim().replaceFirstChar { it.uppercase() }
                if (matchedInTea.add(label.lowercase())) hits[label] = (hits[label] ?: 0) + 1
            }
        }
        val teas = teasById.values.map { list ->
            val first = list.first().tea
            ProfileTea(
                id = first.id,
                name = first.name,
                type = first.type,
                brews = list.size,
                average = list.map { it.brew.rating }.average(),
                tastes = first.taste,
                gone = first.status == TeaStatus.Gone,
            )
        }.sortedWith(compareByDescending<ProfileTea> { it.brews }.thenByDescending { it.average ?: 0.0 })
        FamilyStat(
            family = family,
            brews = matchingBrews.size,
            likeBrews = likeBrews,
            dislikeBrews = dislikeBrews,
            average = avg,
            mood = moodOf(avg),
            noteHits = hits,
            teas = teas,
        )
    }

    // 3. По типам чая: сколько раз пьёшь (все чаепития) + средняя оценка + конкретные чаи
    val types = brews.groupBy { it.tea.type }.map { (type, list) ->
        val typeRated = list.filter { it.brew.rating > 0 }
        val avg = typeRated.takeIf { it.isNotEmpty() }?.map { it.brew.rating }?.average()
        val teas = list.groupBy { it.tea.id }.values.map { teaBrews ->
            val first = teaBrews.first().tea
            val teaRated = teaBrews.filter { it.brew.rating > 0 }
            ProfileTea(
                id = first.id,
                name = first.name,
                type = first.type,
                brews = teaBrews.size,
                average = teaRated.takeIf { it.isNotEmpty() }?.map { it.brew.rating }?.average(),
                tastes = first.taste,
                gone = first.status == TeaStatus.Gone,
            )
        }.sortedWith(compareByDescending<ProfileTea> { it.brews }.thenByDescending { it.average ?: 0.0 })
        TypeStat(
            type = type,
            brews = list.size,
            ratedBrews = typeRated.size,
            average = avg,
            mood = moodOf(avg),
            teas = teas,
        )
    }.sortedWith(compareByDescending<TypeStat> { it.brews }.thenByDescending { it.average ?: 0.0 })

    return TeaProfile(
        totalBrews = brews.size,
        ratedBrews = rated.size,
        ratedTeas = ratedTeas,
        palate = palate,
        likedAxes = likedAxes,
        dislikedAxes = dislikedAxes,
        families = families,
        types = types,
    )
}
