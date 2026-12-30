package app.chaiapp.feature.diary

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.VesselPicture
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.ratingWord
import app.chaiapp.core.ui.secondsText
import app.chaiapp.core.ui.topLine
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.vesselText
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

class BrewActions(
    val onRepeat: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onOpenTea: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/** Секунды проливов по порядку, пропущенные не в счёт: «10, 10, 15 с», а долгие словами. */
@Composable
fun secondsListText(brew: Brew): String {
    val seconds = brew.seconds.filter { it > 0 }
    if (seconds.all { it < 60 }) return stringResource(R.string.seconds_list, seconds.joinToString(", "))
    return seconds.map { secondsText(it) }.joinToString(", ")
}

/**
 * Запись дневника целиком: что заварили, как оценили и что с этим сделать.
 * [fromTea]: открыта с карточки этого чая, поэтому в заголовке день, а перейти к чаю незачем.
 */
@Composable
fun BrewSheet(full: BrewFull, now: Long, fromTea: Boolean, actions: BrewActions) {
    val (brew, tea) = full
    val gone = tea.status == TeaStatus.Gone
    val day = dayText(brew.at, now)
    val time = timeText(brew.at)
    val moment = if (fromTea) time else stringResource(R.string.date_time, day, time)
    val note = if (brew.auto) "$moment. ${stringResource(R.string.brew_auto_note)}" else moment
    SheetTitle(if (fromTea) day else tea.name)
    Text(note, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(bottom = ChaiSpace.s2))
    ChaiRow(
        stringResource(R.string.vessel), Modifier.tourAnchor("record", 0.dp), value = vesselText(brew.vessel, brew.volume, brew.ownVessel), first = true,
        picture = { VesselPicture(brew.vessel, brew.ownVessel) },
    )
    if (brew.grams > 0) ChaiRow(stringResource(R.string.tea), value = gramsText(brew.grams))
    val count = brew.seconds.count { it > 0 }
    ChaiRow(pluralStringResource(R.plurals.infusions, count, count), value = secondsListText(brew))
    if (brew.rating > 0) {
        val locale = LocalResources.current.appLocale()
        ChaiRow(
            stringResource(R.string.rate_title_edit), value = stringResource(brew.rating.ratingWord).replaceFirstChar { it.titlecase(locale) },
            mark = { Bowl(tea.type.colors.brew, BowlSize.Small, brew.rating.toString()) },
        )
    }
    if (brew.note.isNotEmpty()) {
        Text(brew.note, style = ChaiType.body, color = ChaiColors.ink, modifier = Modifier.fillMaxWidth().topLine().padding(vertical = ChaiSpace.s3))
    }
    ChaiRow(stringResource(if (brew.rating > 0) R.string.brew_edit else R.string.timer_rate), onClick = actions.onRate)
    if (!fromTea && !gone) ChaiRow(stringResource(R.string.brew_open_tea), onClick = actions.onOpenTea)
    ChaiRow(stringResource(R.string.brew_delete), danger = true, onClick = actions.onDelete)
    if (!gone) {
        ChaiButton(
            stringResource(R.string.brew_again),
            actions.onRepeat,
            Modifier.padding(top = ChaiSpace.s3).fillMaxWidth().tourAnchor("again", ChaiShape.sheetCorner),
            icon = R.drawable.ic_cup,
        )
    }
}
