package app.chaiapp.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.tea.GRAMS_RANGE
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.theme.ChaiSpace

private val Vessel.picture: Int
    get() = when (this) {
        Vessel.Gaiwan -> R.drawable.vessel_art_gaiwan
        Vessel.Yixing -> R.drawable.vessel_art_yixing
        Vessel.Western -> R.drawable.vessel_art_western
    }

/** Маленькая картинка посуды. Рядом всегда стоит её название, поэтому для незрячих она молчит. */
@Composable
fun VesselPicture(vessel: Vessel, size: Dp = 32.dp) = Image(ImageBitmap.imageResource(vessel.picture), null, Modifier.size(size))

/** В чём заваривать. [vessels]: только посуда, для способа которой есть время. */
@Composable
fun VesselSheet(vessels: List<Vessel>, current: Vessel, onPick: (Vessel) -> Unit) {
    SheetTitle(stringResource(R.string.vessel_title))
    vessels.forEachIndexed { index, vessel ->
        PickRow(
            stringResource(vessel.label),
            vessel == current,
            { onPick(vessel) },
            caption = stringResource(if (vessel.gongfu) R.string.vessel_gongfu_about else R.string.vessel_western_about),
            first = index == 0,
            picture = { VesselPicture(vessel, 40.dp) },
        )
    }
}

/** Вписать объём или граммы. Прежнее число стоит подсказкой, стирать его не нужно. */
@Composable
fun NumberSheet(volume: Boolean, now: String, onDone: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val value = parseNumber(text)?.takeIf { if (volume) it % 1.0 == 0.0 && it.toInt() in VOLUME_RANGE else it in GRAMS_RANGE }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetTitle(stringResource(if (volume) R.string.volume_question else R.string.grams_question))
    ChaiField(
        stringResource(if (volume) R.string.volume_field else R.string.grams_field),
        text,
        { text = it.take(6) },
        placeholder = now,
        hint = stringResource(if (volume) R.string.volume_limits else R.string.grams_limits),
        keys = if (volume) Keys.Whole else Keys.Decimal,
        focus = focus,
        onDone = { value?.let(onDone) },
    )
    ChaiButton(stringResource(R.string.done), { value?.let(onDone) }, Modifier.padding(top = ChaiSpace.s4).fillMaxWidth(), enabled = value != null)
}
