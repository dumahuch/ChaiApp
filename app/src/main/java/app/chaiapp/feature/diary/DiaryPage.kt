package app.chaiapp.feature.diary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.Stain
import app.chaiapp.core.ui.ToadPicture
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.tourAnchor
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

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
) {
    val week = lastWeek(dayOf(now))
    val days = byDay(brews)
    if (pets) item("toad") { ToadCard(toad) }
    item("week") { WeekCard(week, days, onHistory) }
    val recent = brews.filter { dayOf(it.brew.at) >= week.first() }
    if (recent.isEmpty()) {
        item("none") {
            Text(
                stringResource(if (brews.isEmpty()) R.string.diary_none else R.string.week_none),
                style = ChaiType.body,
                color = ChaiColors.inkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(ChaiSpace.s4),
            )
        }
    } else {
        diaryRows(recent, now, photo, onOpen, onRate)
    }
}

private val toadWords = listOf(
    R.string.toad_0 to R.string.toad_0_line,
    R.string.toad_10 to R.string.toad_10_line,
    R.string.toad_30 to R.string.toad_30_line,
    R.string.toad_60 to R.string.toad_60_line,
    R.string.toad_105 to R.string.toad_105_line,
)

/** Жаба и её мнение. На крупном шрифте слова уходят под неё. */
@Composable
private fun ToadCard(count: Int) {
    val (title, line) = toadWords[toadStage(count)]
    val description = stringResource(R.string.toad_label)
    val scale = LocalDensity.current.fontScale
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
    ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax).tourAnchor("toad")) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val most = if (isLowWindow()) 120.dp else 170.dp
            val room = maxWidth
            // Крупный шрифт, а на узком окне уже и средний: слова под жабой
            if (scale >= 1.5f || scale >= 1.3f && room < 320.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                    ToadPicture(count, description, Modifier.width(minOf(most, room * 0.6f)))
                    words(Modifier, TextAlign.Center)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4), verticalAlignment = Alignment.Bottom) {
                    ToadPicture(count, description, Modifier.width(minOf(most, room * 0.44f)))
                    words(Modifier.weight(1f).padding(bottom = ChaiSpace.s2), TextAlign.Start)
                }
            }
        }
    }
}

/** «Чт», «Пт»: короткое имя дня с большой буквы. */
fun LocalDate.weekdayText(locale: Locale): String =
    dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

/** Число дня. С крупным шрифтом не растёт, иначе числа слипнутся. Сегодня подчёркнуто. */
@Composable
fun DayNumber(day: LocalDate, isToday: Boolean, color: Color) = Text(
    day.dayOfMonth.toString(),
    style = ChaiType.day.copy(
        textDecoration = if (isToday) TextDecoration.Underline else null,
        fontWeight = if (isToday) ChaiType.strong.fontWeight else ChaiType.body.fontWeight,
    ),
    color = color,
)

/** Семь дней: число и след чашки вокруг него. Любой день открывает историю на нём. */
@Composable
private fun WeekCard(week: List<LocalDate>, days: Map<LocalDate, List<BrewFull>>, onHistory: (LocalDate?) -> Unit) {
    val locale = LocalResources.current.appLocale()
    ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax).tourAnchor("week"), padding = PaddingValues(horizontal = ChaiSpace.s1, vertical = ChaiSpace.s3)) {
        Row(Modifier.fillMaxWidth()) {
            week.forEach { day ->
                val brews = days[day].orEmpty()
                val label = stringResource(R.string.day_records, dateText(day, week.last()), brews.size)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(ChaiShape.field)
                        .clickable(role = Role.Button) { onHistory(day) }
                        .semantics(mergeDescendants = true) { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(day.weekdayText(locale), style = ChaiType.caption, color = ChaiColors.inkSoft, maxLines = 1)
                    Box(Modifier.fillMaxWidth().height(ChaiSize.touch), contentAlignment = Alignment.Center) {
                        Stains(brews, 38.dp, DpOffset((-2).dp, (-3).dp), DpOffset(2.dp, 3.dp), Modifier.fillMaxWidth())
                        DayNumber(day, day == week.last(), if (brews.isEmpty()) ChaiColors.inkSoft else ChaiColors.ink)
                    }
                }
            }
        }
        ChaiButton(
            stringResource(R.string.all_history),
            { onHistory(null) },
            Modifier.padding(top = ChaiSpace.s1).align(Alignment.CenterHorizontally),
            ChaiButtonKind.Text,
            icon = R.drawable.ic_calendar,
        )
    }
}

/** Следы чашек одного дня, не больше двух. Два лежат внахлёст. */
@Composable
fun Stains(brews: List<BrewFull>, size: Dp, first: DpOffset, second: DpOffset, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        val shown = brews.take(2)
        shown.forEachIndexed { index, full ->
            val shift = if (shown.size < 2) DpOffset(0.dp, 0.dp) else if (index == 0) first else second
            Stain(full.tea.type, (full.brew.id % 1000).toInt() + 1, Modifier.offset(shift.x, shift.y).size(size))
        }
    }
}
