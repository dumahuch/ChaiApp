package app.chaiapp.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType

private val Vessel.picture: Int
    get() = when (this) {
        Vessel.Gaiwan -> R.drawable.vessel_art_gaiwan
        Vessel.Yixing -> R.drawable.vessel_art_yixing
        Vessel.Western -> R.drawable.vessel_art_western
    }

/** Маленькая картинка посуды. Рядом всегда стоит её название, поэтому для незрячих она молчит. */
@Composable
fun VesselPicture(vessel: Vessel, size: Dp = ChaiSize.vesselSmall) = Image(ImageBitmap.imageResource(vessel.picture), null, Modifier.size(size))

/** В чём заваривать. [vessels]: только посуда, для способа которой есть время. [advice]: что посоветовал ИИ. */
@Composable
fun VesselSheet(title: String, vessels: List<Vessel>, current: Vessel, advice: String? = null, onPick: (Vessel) -> Unit) {
    SheetTitle(title)
    vessels.forEachIndexed { index, vessel ->
        PickRow(
            stringResource(vessel.label),
            vessel == current,
            { onPick(vessel) },
            caption = stringResource(if (vessel.gongfu) R.string.vessel_gongfu_about else R.string.vessel_western_about),
            first = index == 0,
            picture = { VesselPicture(vessel, ChaiSize.vessel) },
        )
    }
    if (advice != null) Text(advice, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(top = ChaiSpace.s3))
}
