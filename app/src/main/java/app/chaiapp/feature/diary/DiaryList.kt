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
import app.chaiapp.core.ui.daysSince
import app.chaiapp.core.ui.ratingWord
import app.chaiapp.core.ui.vesselText
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Записи по дням, свежие сверху. */
fun LazyListScope.diaryRows(brews: List<BrewFull>, now: Long, photo: (String) -> File, onOpen: (Long) -> Unit) {
    brews.groupBy { daysSince(it.brew.at, now) }.forEach { (days, ofDay) ->
        item("day$days") {
            Text(
                dayText(ofDay.first().brew.at, now),
                style = ChaiType.label,
                color = ChaiColors.inkSoft,
                modifier = Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(start = ChaiSpace.s1, top = ChaiSpace.s2).semantics { heading() },
            )
        }
        items(ofDay, key = { it.brew.id }) { BrewCard(it, photo) { onOpen(it.brew.id) } }
    }
}

/** «Сегодня», «Вчера», «20 декабря», а прошлый год с годом. */
@Composable
fun dayText(at: Long, now: Long): String {
    val days = daysSince(at, now)
    if (days <= 0) return stringResource(R.string.ago_today)
    if (days == 1) return stringResource(R.string.ago_yesterday)
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(at).atZone(zone)
    val sameYear = date.year == Instant.ofEpochMilli(now).atZone(zone).year
    val locale = LocalResources.current.appLocale()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (sameYear) "dMMMM" else "dMMMMyyyy"), locale).format(date)
}

@Composable
private fun BrewCard(full: BrewFull, photo: (String) -> File, onOpen: () -> Unit) {
    val (brew, tea) = full
    val count = brew.seconds.count { it > 0 }
    val time = DateFormat.getTimeFormat(LocalContext.current).format(brew.at)
    // У европейского способа посуда любая, достаточно объёма
    val vessel = if (brew.vessel.gongfu) vesselText(brew.vessel, brew.volume).replaceFirstChar { it.lowercase() } else stringResource(R.string.millilitres, brew.volume)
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
            right = {
                if (brew.rating > 0) {
                    val label = stringResource(R.string.rating_label, brew.rating, stringResource(brew.rating.ratingWord))
                    Text(brew.rating.toString(), style = ChaiType.strong, color = ChaiColors.ink, modifier = Modifier.semantics { contentDescription = label })
                } else {
                    ChaiButton(stringResource(R.string.timer_rate), onOpen, kind = ChaiButtonKind.Text)
                }
            },
        )
    }
}
