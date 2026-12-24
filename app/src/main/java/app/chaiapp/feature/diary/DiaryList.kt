package app.chaiapp.feature.diary

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.TeaThumb
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.ratingWord
import app.chaiapp.core.ui.vesselText
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Записи по дням, свежие сверху. */
fun LazyListScope.diaryRows(brews: List<BrewFull>, now: Long, photo: (String) -> File, onOpen: (Long) -> Unit, onRate: (Long) -> Unit) {
    byDay(brews).forEach { (day, ofDay) ->
        item("day$day") { DayHeading(dayText(ofDay.first().brew.at, now)) }
        items(ofDay, key = { it.brew.id }) { BrewCard(it, photo, { onOpen(it.brew.id) }) { onRate(it.brew.id) } }
    }
}

@Composable
fun DayHeading(text: String) {
    Text(
        text,
        style = ChaiType.label,
        color = ChaiColors.inkSoft,
        modifier = Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(start = ChaiSpace.s1, top = ChaiSpace.s2).semantics { heading() },
    )
}

/** «Сегодня», «Вчера», «20 декабря», а прошлый год с годом. */
@Composable
fun dayText(at: Long, now: Long): String = dateText(dayOf(at), dayOf(now))

@Composable
fun dateText(date: LocalDate, today: LocalDate): String {
    if (date >= today) return stringResource(R.string.ago_today)
    if (date == today.minusDays(1)) return stringResource(R.string.ago_yesterday)
    val locale = LocalResources.current.appLocale()
    val pattern = DateFormat.getBestDateTimePattern(locale, if (date.year == today.year) "dMMMM" else "dMMMMyyyy")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/** Время записи по часам телефона. */
@Composable
fun timeText(at: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(at)

/** «гайвань 100 мл»; у европейского способа посуда любая, достаточно объёма. */
@Composable
fun shortVesselText(brew: Brew): String =
    if (brew.vessel.gongfu) vesselText(brew.vessel, brew.volume).replaceFirstChar { it.lowercase() } else stringResource(R.string.millilitres, brew.volume)

/** Оценка справа: числом или кнопкой «Оценить». */
@Composable
fun RatingMark(rating: Int, onRate: () -> Unit) {
    if (rating > 0) {
        val label = stringResource(R.string.rating_label, rating, stringResource(rating.ratingWord))
        Text(rating.toString(), style = ChaiType.strong, color = ChaiColors.ink, modifier = Modifier.semantics { contentDescription = label })
    } else {
        ChaiButton(stringResource(R.string.timer_rate), onRate, kind = ChaiButtonKind.Text)
    }
}

@Composable
fun BrewCard(full: BrewFull, photo: (String) -> File, onOpen: () -> Unit, onRate: () -> Unit) {
    val (brew, tea) = full
    val count = brew.seconds.count { it > 0 }
    val time = timeText(brew.at)
    val vessel = shortVesselText(brew)
    ChaiCard(
        Modifier.widthIn(max = ChaiSize.contentMax),
        tint = tea.type.colors.tint,
        padding = PaddingValues(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3),
        onClick = onOpen,
    ) {
        SplitRow(
            leftMin = 200.dp,
            left = {
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                    TeaThumb(tea.type, tea.photo?.let(photo))
                    Column {
                        Text(tea.name, style = ChaiType.card, color = ChaiColors.ink)
                        Text(
                            stringResource(R.string.dotted, stringResource(R.string.dotted, time, vessel), pluralStringResource(R.plurals.infusions, count, count)),
                            style = ChaiType.caption,
                            color = ChaiColors.inkSoft,
                        )
                        if (brew.note.isNotEmpty()) {
                            Text(brew.note, style = ChaiType.caption, color = ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            right = { RatingMark(brew.rating, onRate) },
        )
    }
}
