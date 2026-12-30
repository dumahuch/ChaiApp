package app.chaiapp.feature.diary

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.Entry
import app.chaiapp.core.ui.LocalDishes
import app.chaiapp.core.ui.ROW_PX
import app.chaiapp.core.ui.RowAlignment
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.ratingWord
import app.chaiapp.core.ui.readyPhoto
import app.chaiapp.core.ui.vesselText
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

/** Записи по дням, свежие сверху. [first]: действие в строке первого дня. */
fun LazyListScope.diaryRows(brews: List<BrewFull>, now: Long, photo: (String) -> File, onOpen: (Long) -> Unit, onRate: (Long) -> Unit, first: @Composable () -> Unit = {}) {
    byDay(brews).entries.forEachIndexed { index, (day, ofDay) ->
        item("day$day") { DayHeading(dayText(ofDay.first().brew.at, now)) { if (index == 0) first() } }
        items(ofDay, key = { it.brew.id }) { BrewCard(it, photo, { onOpen(it.brew.id) }) { onRate(it.brew.id) } }
    }
}

@Composable
fun DayHeading(text: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.widthIn(max = ChaiSize.content).fillMaxWidth().heightIn(min = ChaiSize.touch), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.weight(1f).semantics { heading() })
        action()
    }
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

/** «гайвань 100 мл», своя по имени; у европейского способа обычная посуда любая, достаточно объёма. */
@Composable
fun shortVesselText(brew: Brew): String =
    if (LocalDishes.current[brew.ownVessel] != null) vesselText(brew.vessel, brew.volume, brew.ownVessel) else if (brew.vessel.gongfu) vesselText(brew.vessel, brew.volume).replaceFirstChar { it.lowercase() } else stringResource(R.string.millilitres, brew.volume)

/** Оценка справа: пиала с цифрой. Не оценено: пустая пиала и слово «Оценить». */
@Composable
fun RatingMark(type: TeaType, rating: Int, onRate: () -> Unit) {
    if (rating > 0) {
        val label = stringResource(R.string.rating_label, rating, stringResource(rating.ratingWord))
        Bowl(type.colors.brew, BowlSize.Medium, rating.toString(), label = label)
    } else {
        Column(
            Modifier.heightIn(min = ChaiSize.touch).widthIn(min = ChaiSize.touch).clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onRate),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Bowl(null, BowlSize.Medium)
            Text(stringResource(R.string.timer_rate), style = ChaiType.label, color = ChaiColors.ink)
        }
    }
}

@Composable
fun BrewCard(full: BrewFull, photo: (String) -> File, onOpen: () -> Unit, onRate: () -> Unit) {
    val (brew, tea) = full
    val count = brew.seconds.count { it > 0 }
    val own = tea.photo?.let(photo)
    Entry(
        tea.type.colors.tint, onOpen,
        photo = if (own == null && tea.type.readyPhoto() == null) null else ({ TeaPhoto(tea.type, own, ROW_PX, it, alignment = RowAlignment) }),
        mark = { RatingMark(tea.type, brew.rating, onRate) },
    ) {
        Text(tea.name, style = ChaiType.card, color = ChaiColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(R.string.dotted, shortVesselText(brew).replaceFirstChar { it.uppercase() }, pluralStringResource(R.plurals.infusions, count, count)),
            style = ChaiType.caption,
            color = ChaiColors.inkSoft,
        )
        if (brew.note.isNotEmpty()) Text(brew.note, style = ChaiType.caption, color = ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
