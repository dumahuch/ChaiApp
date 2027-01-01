package app.chaiapp.feature.diary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.tea.PROFILE_MIN_BREWS
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.Stain
import app.chaiapp.core.ui.ToadPicture
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.isBigFont
import app.chaiapp.core.ui.tourAnchor
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

/** Дневник под заголовком: жаба, неделя со следами чашек и записи за семь дней. */
fun LazyListScope.diaryPage(
    brews: List<BrewFull>,
    toad: Int,
    now: Long,
    photo: (String) -> File,
    onOpen: (Long) -> Unit,
    onRate: (Long) -> Unit,
    /** Null: вся история; иначе сразу с выбранным днём. */
    onHistory: (LocalDate?) -> Unit,
    /** Питомцы выключены: жабы нет, дневник начинается с недели. */
    pets: Boolean = true,
    onProfile: (() -> Unit)? = null,
) {
    val week = lastWeek(dayOf(now))
    val days = byDay(brews)
    if (pets) item("toad") { Toad(toad) }
    item("week") { Week(week, days, onHistory) }
    if (onProfile != null && brews.isNotEmpty()) {
        val rated = brews.count { it.brew.rating > 0 }
        item("profile") {
            ChaiCard(padding = RowsPadding) {
                val caption = if (rated >= PROFILE_MIN_BREWS) {
                    pluralStringResource(R.plurals.profile_entry_ready, rated, rated)
                } else {
                    pluralStringResource(R.plurals.profile_entry_wait, PROFILE_MIN_BREWS - rated, PROFILE_MIN_BREWS - rated)
                }
                ChaiRow(stringResource(R.string.profile_title), caption = caption, first = true, onClick = onProfile)
            }
        }
    }
    val recent = brews.filter { dayOf(it.brew.at) >= week.first() }
    if (recent.isEmpty()) {
        item("none") {
            Text(
                stringResource(if (brews.isEmpty()) R.string.diary_none else R.string.week_none),
                style = ChaiType.body,
                color = ChaiColors.inkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = ChaiSize.content).fillMaxWidth().padding(ChaiSpace.s4),
            )
        }
        item("all") { AllHistory { onHistory(null) } }
    } else {
        diaryRows(recent, now, photo, onOpen, onRate) { AllHistory { onHistory(null) } }
    }
}

@Composable
private fun AllHistory(onClick: () -> Unit) = ChaiButton(stringResource(R.string.all_history), onClick, kind = ChaiButtonKind.Text)

private val toadWords = listOf(
    R.string.toad_0 to R.string.toad_0_line,
    R.string.toad_10 to R.string.toad_10_line,
    R.string.toad_30 to R.string.toad_30_line,
    R.string.toad_60 to R.string.toad_60_line,
    R.string.toad_105 to R.string.toad_105_line,
)

/** Жаба и её мнение. На крупном шрифте слова уходят под неё. */
@Composable
private fun Toad(count: Int) {
    val (title, line) = toadWords[toadStage(count)]
    val description = stringResource(R.string.toad_label)
    val words: @Composable (Modifier, TextAlign) -> Unit = { modifier, align ->
        Column(modifier) {
            Text(stringResource(title), style = ChaiType.card, color = ChaiColors.ink, textAlign = align, modifier = Modifier.fillMaxWidth())
            Text(
                pluralStringResource(R.plurals.toad_caption, count, count, stringResource(line)),
                style = ChaiType.caption,
                color = ChaiColors.inkSoft,
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    BoxWithConstraints(Modifier.widthIn(max = ChaiSize.content).fillMaxWidth().tourAnchor("toad")) {
        val picture = Modifier.width(minOf(ChaiSize.petToad, maxWidth * 0.44f))
        if (isBigFont()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                ToadPicture(count, description, picture)
                words(Modifier, TextAlign.Center)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4), verticalAlignment = Alignment.CenterVertically) {
                ToadPicture(count, description, picture)
                words(Modifier.weight(1f), TextAlign.Start)
            }
        }
    }
}

/** «Чт», «Пт»: короткое имя дня с большой буквы. */
fun LocalDate.weekdayText(locale: Locale): String =
    dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

/** Число дня. С крупным шрифтом не растёт, иначе числа слипнутся. Сегодня подчёркнуто. */
@Composable
fun DayNumber(day: LocalDate, isToday: Boolean, color: Color, bold: Boolean = isToday) = Text(
    day.dayOfMonth.toString(),
    style = ChaiType.day.copy(
        textDecoration = if (isToday) TextDecoration.Underline else null,
        fontWeight = if (bold || isToday) ChaiType.strong.fontWeight else ChaiType.body.fontWeight,
    ),
    color = color,
)

/** Семь дней прямо под жабой, без листа: число и след чашки вокруг него. Любой день открывает историю на нём. */
@Composable
private fun Week(week: List<LocalDate>, days: Map<LocalDate, List<BrewFull>>, onHistory: (LocalDate?) -> Unit) {
    val locale = LocalResources.current.appLocale()
    BoxWithConstraints(Modifier.widthIn(max = ChaiSize.content).fillMaxWidth().tourAnchor("week")) {
        val stain = minOf(ChaiSize.stainDay, maxWidth / 7)
        Row(Modifier.fillMaxWidth()) {
            week.forEach { day ->
                val brews = days[day].orEmpty()
                val label = stringResource(R.string.day_records, dateText(day, week.last()), brews.size)
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Button, interactionSource = null, indication = null) { onHistory(day) }
                        .semantics(mergeDescendants = true) { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(day.weekdayText(locale), style = ChaiType.caption, color = ChaiColors.inkSoft, maxLines = 1, softWrap = false)
                    Box(Modifier.fillMaxWidth().height(ChaiSize.touch), contentAlignment = Alignment.Center) {
                        Stains(brews, stain, Modifier.fillMaxWidth())
                        DayNumber(day, day == week.last(), ChaiColors.ink)
                    }
                }
            }
        }
    }
}

/** Следы чашек одного дня, не больше двух: все записи видны под календарём. Два лежат внахлёст. */
@Composable
fun Stains(brews: List<BrewFull>, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        val shown = brews.take(2)
        shown.forEachIndexed { index, full ->
            val shift = if (shown.size < 2) 0f else if (index == 0) -SHIFT else SHIFT
            Stain(full.tea.type, (full.brew.id % 1000).toInt() + 1, Modifier.offset(size * shift, size * shift).size(size))
        }
    }
}

/** На какую долю своего размера разъезжаются два следа. */
private const val SHIFT = 0.05f
