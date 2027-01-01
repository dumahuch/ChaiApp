package app.chaiapp.feature.diary

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.chaiapp.R
import app.chaiapp.core.tea.FamilyStat
import app.chaiapp.core.tea.PALATE_MAX
import app.chaiapp.core.tea.PALATE_MIN
import app.chaiapp.core.tea.PROFILE_MIN_BREWS
import app.chaiapp.core.tea.PalateAxis
import app.chaiapp.core.tea.PalateStat
import app.chaiapp.core.tea.ProfileTea
import app.chaiapp.core.tea.TasteFamily
import app.chaiapp.core.tea.TasteMood
import app.chaiapp.core.tea.TeaProfile
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.TypeStat
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.isBigFont
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.numberText
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** Режим отображения круга вкусов. */
enum class WheelMode { All, Liked, Disliked }

@Composable
fun ProfileScreen(
    profile: TeaProfile,
    language: String,
    onOpenTea: (Long) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(WheelMode.All) }
    var openFamily by rememberSaveable { mutableStateOf<TasteFamily?>(null) }
    var openType by rememberSaveable { mutableStateOf<TeaType?>(null) }

    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.profile_title)) }
        if (!profile.ready) {
            item("early") { EarlyCard(profile) }
            return@ScreenList
        }
        item("summary") { SummaryCard(profile) }
        item("wheel") { WheelCard(profile, mode, onMode = { mode = it }, onPick = { openFamily = it }) }
        if (profile.types.isNotEmpty()) {
            item("types") { TypesCard(profile.types, onPick = { openType = it }) }
        }
    }

    SheetHost(openFamily?.let { fam -> profile.families.firstOrNull { it.family == fam } }, { openFamily = null }) { stat ->
        FamilySheet(stat, language) { teaId ->
            openFamily = null
            onOpenTea(teaId)
        }
    }
    SheetHost(openType?.let { type -> profile.types.firstOrNull { it.type == type } }, { openType = null }) { stat ->
        TypeSheet(stat) { teaId ->
            openType = null
            onOpenTea(teaId)
        }
    }
}

@Composable
private fun EarlyCard(profile: TeaProfile) {
    ChaiCard {
        Text(stringResource(R.string.profile_early_title), style = ChaiType.title, color = ChaiColors.ink)
        Text(
            pluralStringResource(R.plurals.profile_early_text, profile.remaining, profile.remaining, profile.ratedBrews, PROFILE_MIN_BREWS),
            style = ChaiType.body,
            color = ChaiColors.inkSoft,
        )
        Row(Modifier.fillMaxWidth().padding(top = ChaiSpace.s2), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
            repeat(PROFILE_MIN_BREWS) { index ->
                val filled = index < profile.ratedBrews
                Box(
                    Modifier
                        .weight(1f)
                        .height(ChaiSize.profileArc)
                        .clip(ChaiShape.pill)
                        .background(if (filled) ChaiColors.accent else ChaiColors.line),
                )
            }
        }
    }
}

/** 1. Выжимка и ощущения во рту (главный портрет сверху). */
@Composable
private fun SummaryCard(profile: TeaProfile) {
    val summary = profileHeadline(profile)
    ChaiCard {
        Text(
            pluralStringResource(R.plurals.profile_subtitle, profile.ratedBrews, profile.ratedBrews, profile.ratedTeas),
            style = ChaiType.caption,
            color = ChaiColors.inkSoft,
        )
        Text(summary, style = ChaiType.title, color = ChaiColors.ink)
        if (profile.hasPalate) {
            Row(Modifier.padding(top = ChaiSpace.s2), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4), verticalAlignment = Alignment.CenterVertically) {
                LegendItem(stringResource(R.string.profile_liked_short), liked = true)
                LegendItem(stringResource(R.string.profile_disliked_short), liked = false)
            }
            Column(Modifier.padding(top = ChaiSpace.s2), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
                profile.palate.filter { it.likeAvg != null || it.dislikeAvg != null }.forEach { stat ->
                    PalateAxisRow(stat)
                }
            }
        }
    }
}

@Composable
private fun profileHeadline(profile: TeaProfile): String {
    val likedWords = if (profile.likedAxes.isNotEmpty()) {
        profile.likedAxes.map { stringResource(it.adjective).lowercase() }
    } else {
        profile.likedFamilies.take(2).map { stringResource(it.label).lowercase() }
    }
    val dislikedWords = if (profile.dislikedAxes.isNotEmpty()) {
        profile.dislikedAxes.map { stringResource(it.noun).lowercase() }
    } else {
        profile.dislikedFamilies.take(2).map { stringResource(it.label).lowercase() }
    }
    val likeText = likedWords.joinToString(", ")
    val dislikeText = dislikedWords.joinToString(", ")
    return when {
        likeText.isNotEmpty() && dislikeText.isNotEmpty() -> stringResource(R.string.profile_summary_both, likeText, dislikeText)
        likeText.isNotEmpty() -> stringResource(R.string.profile_summary_liked, likeText)
        dislikeText.isNotEmpty() -> stringResource(R.string.profile_summary_disliked, dislikeText)
        else -> stringResource(R.string.profile_summary_even)
    }
}

@Composable
private fun LegendItem(label: String, liked: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
        StatusDot(if (liked) TasteMood.Liked else TasteMood.Disliked)
        Text(label, style = ChaiType.caption, color = ChaiColors.inkSoft)
    }
}

@Composable
private fun StatusDot(mood: TasteMood) {
    val base = Modifier.size(ChaiSize.profileDot).clip(ChaiShape.pill)
    when (mood) {
        TasteMood.Liked -> Box(base.background(ChaiColors.accent))
        TasteMood.Disliked -> Box(base.background(ChaiColors.surface).border(ChaiSize.stroke, ChaiColors.danger, ChaiShape.pill))
        TasteMood.Mixed -> Box(base.background(ChaiColors.outline))
        TasteMood.Untried -> Box(base.border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill))
    }
}

@Composable
private fun PalateAxisRow(stat: PalateStat) {
    val axisName = stringResource(stat.axis.label)
    val low = stringResource(stat.axis.low)
    val high = stringResource(stat.axis.high)
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        SplitRow(
            left = { Text(axisName, style = ChaiType.strong, color = ChaiColors.ink) },
            right = { Text("$low — $high", style = ChaiType.caption, color = ChaiColors.inkSoft) },
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(ChaiSize.profileAxis)
                .semantics { contentDescription = axisName },
        ) {
            val pad = ChaiSize.profileDot.toPx() / 2f
            val trackW = (size.width - pad * 2).coerceAtLeast(1f)
            val cy = size.height / 2f
            drawLine(ChaiColors.line, Offset(pad, cy), Offset(size.width - pad, cy), ChaiSize.stroke.toPx(), StrokeCap.Round)
            fun xOf(value: Double): Float {
                val frac = ((value - PALATE_MIN) / (PALATE_MAX - PALATE_MIN)).toFloat().coerceIn(0f, 1f)
                return pad + trackW * frac
            }
            val dotR = ChaiSize.profileDot.toPx() / 2f
            stat.dislikeAvg?.let { bad ->
                val x = xOf(bad)
                drawCircle(ChaiColors.surface, dotR, Offset(x, cy))
                drawCircle(ChaiColors.danger, dotR, Offset(x, cy), style = Stroke(ChaiSize.stroke.toPx()))
            }
            stat.likeAvg?.let { good ->
                val x = xOf(good)
                drawCircle(ChaiColors.accent, dotR, Offset(x, cy))
            }
        }
    }
}

/** 2. Круг вкусов строго в стиле ChaiApp: спокойное кольцо из 9 дуг (без лепестков) + строки семейств. */
@Composable
private fun WheelCard(profile: TeaProfile, mode: WheelMode, onMode: (WheelMode) -> Unit, onPick: (TasteFamily) -> Unit) {
    val locale = LocalResources.current.appLocale()
    ChaiCard {
        Text(stringResource(R.string.profile_wheel_title), style = ChaiType.caption, color = ChaiColors.inkSoft)
        Words(
            listOf(
                WheelMode.All to stringResource(R.string.profile_mode_all),
                WheelMode.Liked to stringResource(R.string.profile_mode_liked),
                WheelMode.Disliked to stringResource(R.string.profile_mode_disliked),
            ),
            mode,
            stringResource(R.string.profile_wheel_title),
            onMode,
        )
        if (!isBigFont()) {
            Box(Modifier.fillMaxWidth().padding(vertical = ChaiSpace.s2), contentAlignment = Alignment.Center) {
                TasteRing(profile.families, mode, onPick)
            }
        }
        Text(stringResource(R.string.profile_wheel_hint), style = ChaiType.caption, color = ChaiColors.inkSoft)
        Column {
            profile.families.forEachIndexed { index, stat ->
                val value = when (mode) {
                    WheelMode.All -> stat.average?.let { numberText(it, locale) } ?: "—"
                    WheelMode.Liked -> if (stat.likeBrews > 0) stat.likeBrews.toString() else "—"
                    WheelMode.Disliked -> if (stat.dislikeBrews > 0) stat.dislikeBrews.toString() else "—"
                }
                val mood = shownMood(stat, mode)
                val caption = when (mood) {
                    TasteMood.Disliked -> stringResource(R.string.profile_mood_disliked)
                    TasteMood.Liked -> if (stat.brews > 0) pluralStringResource(R.plurals.profile_brews_count, stat.brews, stat.brews) else null
                    TasteMood.Mixed -> pluralStringResource(R.plurals.profile_brews_count, stat.brews, stat.brews)
                    TasteMood.Untried -> null
                }
                ChaiRow(
                    stringResource(stat.family.label),
                    caption = caption,
                    value = value,
                    first = index == 0,
                    soft = mood == TasteMood.Untried,
                    picture = { StatusDot(mood) },
                    onClick = { onPick(stat.family) },
                )
            }
        }
    }
}

private fun shownMood(stat: FamilyStat, mode: WheelMode): TasteMood = when (mode) {
    WheelMode.All -> stat.mood
    WheelMode.Liked -> if (stat.likeBrews > 0) TasteMood.Liked else TasteMood.Untried
    WheelMode.Disliked -> if (stat.dislikeBrews > 0) TasteMood.Disliked else TasteMood.Untried
}

private fun shownCount(stat: FamilyStat, mode: WheelMode): Int = when (mode) {
    WheelMode.All -> stat.brews
    WheelMode.Liked -> stat.likeBrews
    WheelMode.Disliked -> stat.dislikeBrews
}

/**
 * Спокойное 9-сегментное кольцо вкусов в геометрии TimerRing: без цветочных лепестков,
 * три тонких концентрических дуговых уровня в фирменных цветах ChaiApp.
 */
@Composable
private fun TasteRing(families: List<FamilyStat>, mode: WheelMode, onPick: (TasteFamily) -> Unit) {
    val maxCount = maxOf(1, families.maxOf { shownCount(it, mode) })
    val description = stringResource(R.string.profile_wheel_title)
    Canvas(
        Modifier
            .size(ChaiSize.profileRing)
            .semantics { contentDescription = description }
            .pointerInput(families) {
                detectTapGestures { pos ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    if (hypot(dx, dy) < size.width * 0.14f) return@detectTapGestures
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
                    if (deg < 0) deg += 360.0
                    val index = ((deg / (360.0 / families.size)).toInt()).coerceIn(0, families.lastIndex)
                    onPick(families[index].family)
                }
            },
    ) {
        val count = families.size
        val stepDeg = 360f / count
        val gapDeg = 9f
        val sweep = stepDeg - gapDeg
        val outerR = size.minDimension / 2f - ChaiSize.profileArc.toPx()
        val ringGap = ChaiSize.profileArc.toPx() + ChaiSpace.s2.toPx()
        val radii = listOf(outerR - ringGap * 2, outerR - ringGap, outerR)
        val arcStroke = ChaiSize.profileArc.toPx()
        val thinStroke = ChaiSize.stroke.toPx()
        val hair = ChaiSize.hairline.toPx()

        // Тонкие направляющие круги тумана
        radii.forEach { r ->
            drawCircle(ChaiColors.line, r, style = Stroke(hair))
        }

        families.forEachIndexed { index, stat ->
            val start = -90f + index * stepDeg + gapDeg / 2f
            val mood = shownMood(stat, mode)
            val hits = shownCount(stat, mode)
            val levels = when {
                hits <= 0 -> 0
                hits * 3 >= maxCount * 2 -> 3
                hits * 3 >= maxCount -> 2
                else -> 1
            }
            radii.forEachIndexed { ringIndex, radius ->
                val topLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2, radius * 2)
                if (ringIndex < levels) {
                    when (mood) {
                        TasteMood.Liked -> drawArc(
                            ChaiColors.accent, start, sweep, false, topLeft, arcSize,
                            style = Stroke(arcStroke, cap = StrokeCap.Round),
                        )
                        // По дизайн-коду danger без тяжёлой заливки: двойная тонкая контурная дуга
                        TasteMood.Disliked -> drawArc(
                            ChaiColors.danger, start, sweep, false, topLeft, arcSize,
                            style = Stroke(thinStroke, cap = StrokeCap.Round),
                        )
                        TasteMood.Mixed -> drawArc(
                            ChaiColors.outline, start, sweep, false, topLeft, arcSize,
                            style = Stroke(arcStroke, cap = StrokeCap.Round),
                        )
                        TasteMood.Untried -> Unit
                    }
                }
            }
        }
    }
}

/** 3. По типам чая: полоса настоя в родных цветах и список типов с пиалами. */
@Composable
private fun TypesCard(types: List<TypeStat>, onPick: (TeaType) -> Unit) {
    val total = types.sumOf { it.brews }.coerceAtLeast(1)
    val locale = LocalResources.current.appLocale()
    ChaiCard {
        SplitRow(
            left = { Text(stringResource(R.string.profile_types_title), style = ChaiType.caption, color = ChaiColors.inkSoft) },
            right = { Text(stringResource(R.string.profile_types_hint), style = ChaiType.caption, color = ChaiColors.inkSoft) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(ChaiSize.profileArc)
                .clip(ChaiShape.pill),
            horizontalArrangement = Arrangement.spacedBy(ChaiSize.stroke),
        ) {
            types.forEach { stat ->
                Box(
                    Modifier
                        .weight(stat.brews.toFloat() / total)
                        .height(ChaiSize.profileArc)
                        .background(stat.type.colors.brew),
                )
            }
        }
        Column {
            types.forEachIndexed { index, stat ->
                val countText = pluralStringResource(R.plurals.profile_brews_count, stat.brews, stat.brews)
                val caption = if (stat.mood == TasteMood.Disliked) {
                    stringResource(R.string.dotted, countText, stringResource(R.string.profile_mood_disliked))
                } else {
                    countText
                }
                val score = stat.average?.let { numberText(it, locale) }
                ChaiRow(
                    stringResource(stat.type.label),
                    caption = caption,
                    first = index == 0,
                    mark = score?.let { text ->
                        {
                            Bowl(
                                brew = stat.type.colors.brew.takeIf { stat.mood != TasteMood.Disliked },
                                size = BowlSize.Small,
                                text = text,
                            )
                        }
                    },
                    onClick = { onPick(stat.type) },
                )
            }
        }
    }
}

/** Шторка вкуса: что под ним понимается, ноты семейства и твои чаи. */
@Composable
private fun FamilySheet(stat: FamilyStat, language: String, onOpenTea: (Long) -> Unit) {
    val locale = LocalResources.current.appLocale()
    val subtitle = when (stat.mood) {
        TasteMood.Untried -> stringResource(R.string.profile_mood_untried)
        TasteMood.Liked -> stringResource(R.string.profile_sheet_liked, numberText(stat.average ?: 0.0, locale))
        TasteMood.Disliked -> stringResource(R.string.profile_sheet_disliked, numberText(stat.average ?: 0.0, locale))
        TasteMood.Mixed -> stringResource(R.string.profile_sheet_mixed, numberText(stat.average ?: 0.0, locale))
    }
    SheetTitle(stringResource(stat.family.label), subtitle)
    Text(stringResource(stat.family.about), style = ChaiType.body, color = ChaiColors.inkSoft)
    val notesLine = stat.family.notes(language).joinToString(", ") { note ->
        val hits = stat.noteHits[note] ?: 0
        if (hits > 0) "$note ($hits)" else note
    }
    Text(stringResource(R.string.profile_sheet_notes, notesLine), style = ChaiType.caption, color = ChaiColors.ink)
    if (stat.teas.isNotEmpty()) {
        Text(
            stringResource(R.string.profile_sheet_teas),
            style = ChaiType.caption,
            color = ChaiColors.inkSoft,
            modifier = Modifier.padding(top = ChaiSpace.s2),
        )
        stat.teas.forEachIndexed { index, tea ->
            ProfileTeaRow(tea, first = index == 0, onOpenTea = onOpenTea)
        }
    }
}

/** Шторка типа чая (например, «Шу пуэр»): твои конкретные чаи этого типа. */
@Composable
private fun TypeSheet(stat: TypeStat, onOpenTea: (Long) -> Unit) {
    val locale = LocalResources.current.appLocale()
    val countText = pluralStringResource(R.plurals.profile_brews_count, stat.brews, stat.brews)
    val subtitle = stat.average?.let { avg ->
        stringResource(R.string.profile_type_sheet_sub, countText, numberText(avg, locale))
    } ?: countText
    SheetTitle(stringResource(stat.type.label), subtitle)
    stat.teas.forEachIndexed { index, tea ->
        ProfileTeaRow(tea, first = index == 0, onOpenTea = onOpenTea)
    }
}

@Composable
private fun ProfileTeaRow(tea: ProfileTea, first: Boolean, onOpenTea: (Long) -> Unit) {
    val locale = LocalResources.current.appLocale()
    val countText = pluralStringResource(R.plurals.profile_brews_count, tea.brews, tea.brews)
    val tasteText = tea.tastes.take(3).joinToString(", ")
    val caption = if (tasteText.isNotEmpty()) stringResource(R.string.dotted, countText, tasteText) else countText
    val score = tea.average?.let { numberText(it, locale) }
    val disliked = (tea.average ?: 5.0) <= 2.5
    ChaiRow(
        tea.name,
        caption = caption,
        first = first,
        mark = score?.let { text ->
            {
                Bowl(
                    brew = tea.type.colors.brew.takeIf { !disliked },
                    size = BowlSize.Small,
                    text = text,
                )
            }
        },
        onClick = if (tea.gone) null else ({ onOpenTea(tea.id) }),
    )
}

@get:StringRes
val TasteFamily.label: Int
    get() = when (this) {
        TasteFamily.Floral -> R.string.taste_family_floral
        TasteFamily.Fruity -> R.string.taste_family_fruity
        TasteFamily.Sweet -> R.string.taste_family_sweet
        TasteFamily.Nutty -> R.string.taste_family_nutty
        TasteFamily.Woody -> R.string.taste_family_woody
        TasteFamily.Spicy -> R.string.taste_family_spicy
        TasteFamily.Smoky -> R.string.taste_family_smoky
        TasteFamily.Vegetal -> R.string.taste_family_vegetal
        TasteFamily.Mineral -> R.string.taste_family_mineral
    }

@get:StringRes
private val TasteFamily.about: Int
    get() = when (this) {
        TasteFamily.Floral -> R.string.taste_about_floral
        TasteFamily.Fruity -> R.string.taste_about_fruity
        TasteFamily.Sweet -> R.string.taste_about_sweet
        TasteFamily.Nutty -> R.string.taste_about_nutty
        TasteFamily.Woody -> R.string.taste_about_woody
        TasteFamily.Spicy -> R.string.taste_about_spicy
        TasteFamily.Smoky -> R.string.taste_about_smoky
        TasteFamily.Vegetal -> R.string.taste_about_vegetal
        TasteFamily.Mineral -> R.string.taste_about_mineral
    }

@get:StringRes
private val PalateAxis.label: Int
    get() = when (this) {
        PalateAxis.Body -> R.string.palate_body
        PalateAxis.Sweet -> R.string.palate_sweet
        PalateAxis.Umami -> R.string.palate_umami
        PalateAxis.Sour -> R.string.palate_sour
        PalateAxis.Astringent -> R.string.palate_astringent
        PalateAxis.Bitter -> R.string.palate_bitter
    }

@get:StringRes
private val PalateAxis.low: Int
    get() = when (this) {
        PalateAxis.Body -> R.string.palate_body_low
        PalateAxis.Sweet -> R.string.palate_sweet_low
        PalateAxis.Umami -> R.string.palate_none
        PalateAxis.Sour -> R.string.palate_none
        PalateAxis.Astringent -> R.string.palate_astringent_low
        PalateAxis.Bitter -> R.string.palate_none
    }

@get:StringRes
private val PalateAxis.high: Int
    get() = when (this) {
        PalateAxis.Body -> R.string.palate_body_high
        PalateAxis.Sweet -> R.string.palate_sweet_high
        PalateAxis.Umami -> R.string.palate_umami_high
        PalateAxis.Sour -> R.string.palate_sour_high
        PalateAxis.Astringent -> R.string.palate_astringent_high
        PalateAxis.Bitter -> R.string.palate_bitter_high
    }

@get:StringRes
private val PalateAxis.adjective: Int
    get() = when (this) {
        PalateAxis.Body -> R.string.palate_body_adj
        PalateAxis.Sweet -> R.string.palate_sweet_adj
        PalateAxis.Umami -> R.string.palate_umami_adj
        PalateAxis.Sour -> R.string.palate_sour_adj
        PalateAxis.Astringent -> R.string.palate_astringent_adj
        PalateAxis.Bitter -> R.string.palate_bitter_adj
    }

@get:StringRes
private val PalateAxis.noun: Int
    get() = when (this) {
        PalateAxis.Body -> R.string.palate_body_noun
        PalateAxis.Sweet -> R.string.palate_sweet_noun
        PalateAxis.Umami -> R.string.palate_umami_noun
        PalateAxis.Sour -> R.string.palate_sour_noun
        PalateAxis.Astringent -> R.string.palate_astringent_noun
        PalateAxis.Bitter -> R.string.palate_bitter_noun
    }
