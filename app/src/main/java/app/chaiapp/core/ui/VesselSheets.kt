package app.chaiapp.core.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import java.io.File

/** Своя посуда для всех экранов: имена и рисунки нужны и карточке, и дневнику, и таймеру. [all]: недавние первыми, вместе с удалённой. */
class Dishes(
    private val all: List<OwnVessel> = emptyList(),
    /** Ещё читается: говорить «посуды нет» рано. */
    val loading: Boolean = false,
    /** Посуда, которую сейчас рисует ИИ. */
    val drawing: Set<Long> = emptySet(),
    val photo: (String) -> File = { File(it) },
) {
    val here: List<OwnVessel> = all.filter { !it.gone }

    operator fun get(id: Long?): OwnVessel? = if (id == null) null else all.firstOrNull { it.id == id }
}

val LocalDishes = staticCompositionLocalOf { Dishes() }

/** Имя своей посуды или название обычной. */
@Composable
fun vesselName(vessel: Vessel, own: Long? = null): String = LocalDishes.current[own]?.name ?: stringResource(vessel.label)

private val Vessel.picture: Int
    get() = when (this) {
        Vessel.Gaiwan -> VesselKind.Gaiwan
        Vessel.Yixing -> VesselKind.Yixing
        Vessel.Western, Vessel.PorcelainGongfu -> VesselKind.Porcelain
        Vessel.GlassGongfu -> VesselKind.Glass
        Vessel.MugGongfu -> VesselKind.Mug
    }.picture

/** Маленькая картинка посуды. Рядом всегда стоит её название, поэтому для незрячих она молчит. */
@Composable
fun VesselPicture(vessel: Vessel, own: Long? = null, size: Dp = ChaiSize.vesselSmall) {
    val mine = LocalDishes.current[own]
    if (mine != null) OwnPicture(mine, size) else VesselArt(null, vessel.picture, size)
}

@Composable
fun OwnPicture(own: OwnVessel, size: Dp) = VesselArt(own.picture?.let(LocalDishes.current.photo), own.kind.picture, size)

/** Что можно сделать со своей посудой в шторке выбора. [onNoTime]: у чая нет времени для её способа. */
class OwnVesselActions(val onPick: (OwnVessel) -> Unit = {}, val onNoTime: (OwnVessel) -> Unit = {}, val onAdd: () -> Unit = {})

/**
 * В чём заваривать: сначала своя, потом обычная. [vessels]: только обычная посуда, для способа которой есть время.
 * [advice]: что посоветовал ИИ.
 */
@Composable
fun VesselSheet(
    title: String,
    vessels: List<Vessel>,
    current: Vessel,
    currentOwn: Long? = null,
    advice: String? = null,
    own: OwnVesselActions = OwnVesselActions(),
    onPick: (Vessel) -> Unit,
) {
    val (fit, rest) = LocalDishes.current.here.partition { dish -> vessels.any { it.gongfu == dish.gongfu } }
    SheetTitle(title)
    if (fit.isNotEmpty()) {
        Section(stringResource(R.string.vessels_own))
        fit.forEachIndexed { index, dish ->
            val method = stringResource(if (dish.gongfu) R.string.method_gongfu else R.string.method_western)
            PickRow(
                dish.name, dish.id == currentOwn, { own.onPick(dish) },
                caption = stringResource(R.string.dotted, method, stringResource(R.string.millilitres, dish.volume)),
                first = index == 0, picture = { OwnPicture(dish, ChaiSize.vessel) },
            )
        }
        Section(stringResource(R.string.vessels_standard), Modifier.padding(top = ChaiSpace.s3))
    }
    vessels.forEachIndexed { index, vessel ->
        PickRow(
            stringResource(vessel.label),
            currentOwn == null && vessel == current,
            { onPick(vessel) },
            caption = stringResource(if (vessel.gongfu) R.string.vessel_gongfu_about else R.string.vessel_western_about),
            first = index == 0,
            picture = { VesselPicture(vessel, size = ChaiSize.vessel) },
        )
    }
    rest.forEach { dish ->
        PictureRow(
            dish.name, { own.onNoTime(dish) },
            caption = stringResource(if (dish.gongfu) R.string.vessel_no_time_gongfu else R.string.vessel_no_time_western),
        ) { OwnPicture(dish, ChaiSize.vessel) }
    }
    ActionRow(R.drawable.ic_plus, stringResource(R.string.vessel_add_own), own.onAdd, iconRoom = ChaiSize.vessel)
    if (advice != null) Text(advice, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(top = ChaiSpace.s3))
}

@Composable
private fun Section(text: String, modifier: Modifier = Modifier) =
    Text(text, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = modifier.semantics { heading() })

/** Какой вид посуды: с него начинается новая. [current] null: ещё не выбран. */
@Composable
fun KindSheet(title: String, current: VesselKind?, onPick: (VesselKind) -> Unit) {
    SheetTitle(title)
    VesselKind.entries.forEachIndexed { index, kind ->
        PickRow(stringResource(kind.label), kind == current, { onPick(kind) }, first = index == 0, picture = { VesselArt(null, kind.picture, ChaiSize.vessel) })
    }
}
