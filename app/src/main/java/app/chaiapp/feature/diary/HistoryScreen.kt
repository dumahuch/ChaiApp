package app.chaiapp.feature.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.tourAnchor
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** История по месяцам: календарь со следами чашек, под ним записи выбранного дня. */
@Composable
fun HistoryScreen(
    brews: List<BrewFull>,
    month: YearMonth,
    selected: LocalDate?,
    now: Long,
    photo: (String) -> File,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate?) -> Unit,
    onOpen: (Long) -> Unit,
    onRate: (Long) -> Unit,
) {
    val today = dayOf(now)
    val days = byDay(brews)
    // Крупному шрифту в клетках тесно: пока день не выбран, весь месяц повторён списком под календарём
    val asList = LocalDensity.current.fontScale >= 1.3f
    val ofMonth = days.filterKeys { YearMonth.from(it) == month }
    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.history_title), Modifier.widthIn(max = ChaiSize.contentMax)) }
        item("month") {
            MonthCard(
                month,
                count = ofMonth.values.sumOf { it.size },
                earliest = brews.minOfOrNull { dayOf(it.brew.at) }?.let(YearMonth::from),
                days, selected, today, onMonth, onDay,
            )
        }
        val ofDay = selected?.let { days[it] }.orEmpty()
        when {
            ofDay.isNotEmpty() -> dayRows(selected!!, today, ofDay, photo, onOpen, onRate)
            selected != null || ofMonth.isEmpty() -> item("hint") { Hint(stringResource(R.string.history_none)) }
            asList -> ofMonth.forEach { (day, rows) -> dayRows(day, today, rows, photo, onOpen, onRate) }
            else -> item("hint") { Hint(stringResource(R.string.history_pick)) }
        }
    }
}

private fun LazyListScope.dayRows(
    day: LocalDate,
    today: LocalDate,
    brews: List<BrewFull>,
    photo: (String) -> File,
    onOpen: (Long) -> Unit,
    onRate: (Long) -> Unit,
) {
    item("day$day") { DayHeading(dateText(day, today)) }
    brews.forEach { full -> item(full.brew.id) { BrewCard(full, photo, { onOpen(full.brew.id) }) { onRate(full.brew.id) } } }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = ChaiType.body,
        color = ChaiColors.inkSoft,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(ChaiSpace.s4),
    )
}

/** «Декабрь 2026». */
private fun YearMonth.title(locale: Locale): String =
    DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(this).replaceFirstChar { it.titlecase(locale) }

@Composable
private fun MonthCard(
    month: YearMonth,
    count: Int,
    /** Месяц самой старой записи: раньше него листать незачем. */
    earliest: YearMonth?,
    days: Map<LocalDate, List<BrewFull>>,
    selected: LocalDate?,
    today: LocalDate,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate?) -> Unit,
) {
    val locale = LocalResources.current.appLocale()
    val firstDay = firstDayOfWeek(LocalConfiguration.current.locales[0])
    ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax).tourAnchor("month"), padding = PaddingValues(ChaiSpace.s3)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(ChaiSize.touch)) {
                if (earliest != null && month > earliest) {
                    ChaiIconButton(R.drawable.ic_back, stringResource(R.string.month_prev), { onMonth(month.minusMonths(1)) })
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(month.title(locale), style = ChaiType.card, color = ChaiColors.ink, textAlign = TextAlign.Center)
                Text(pluralStringResource(R.plurals.sessions, count, count), style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
            Box(Modifier.size(ChaiSize.touch)) {
                if (month < YearMonth.from(today)) {
                    ChaiIconButton(R.drawable.ic_chevron, stringResource(R.string.month_next), { onMonth(month.plusMonths(1)) })
                }
            }
        }
        val cells = monthCells(month, firstDay)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = ChaiSpace.s3)) {
            val stain = minOf(44.dp, maxWidth / 7)
            Column {
                Row {
                    cells.indices.take(7).forEach { index ->
                        val weekday = month.atDay(1).with(TemporalAdjusters.nextOrSame(firstDay.plus(index.toLong())))
                        Text(
                            weekday.weekdayText(locale),
                            style = ChaiType.caption,
                            color = ChaiColors.inkSoft,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).clearAndSetSemantics {},
                        )
                    }
                }
                cells.chunked(7).forEach { week ->
                    Row {
                        week.forEach { day ->
                            Box(Modifier.weight(1f).height(ChaiSize.touch)) {
                                if (day != null) DayCell(day, days[day].orEmpty(), day == selected, day == today, today, stain, onDay)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Число в следе от чашки. Нажимаются только дни с чаем, сегодня подчёркнуто. */
@Composable
private fun DayCell(
    day: LocalDate,
    brews: List<BrewFull>,
    selected: Boolean,
    isToday: Boolean,
    today: LocalDate,
    stain: Dp,
    onDay: (LocalDate?) -> Unit,
) {
    val number = day.dayOfMonth.toString()
    val style = ChaiType.day.copy(
        textDecoration = if (isToday) TextDecoration.Underline else null,
        fontWeight = if (isToday) ChaiType.strong.fontWeight else ChaiType.body.fontWeight,
    )
    val cell = Modifier.fillMaxWidth().height(ChaiSize.touch).clip(ChaiShape.field)
    if (brews.isEmpty()) {
        Box(cell, contentAlignment = Alignment.Center) { Text(number, style = style, color = ChaiColors.inkSoft) }
        return
    }
    val label = stringResource(R.string.day_records, dateText(day, today), brews.size)
    Box(
        cell
            .clickable(role = Role.Button) { onDay(if (selected) null else day) }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(minOf(stain, ChaiSize.chip)).background(ChaiColors.ink, ChaiShape.pill))
        } else {
            Stains(brews, stain, DpOffset((-2).dp, (-3).dp), DpOffset(2.dp, 3.dp), Modifier.fillMaxWidth())
        }
        Text(number, style = style, color = if (selected) ChaiColors.surface else ChaiColors.ink)
    }
}
