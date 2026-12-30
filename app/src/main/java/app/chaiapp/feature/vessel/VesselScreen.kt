package app.chaiapp.feature.vessel

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.chaiapp.R
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ActionRow
import app.chaiapp.core.ui.CardPadding
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.FormPage
import app.chaiapp.core.ui.KindSheet
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.MoreNote
import app.chaiapp.core.ui.NumberSheet
import app.chaiapp.core.ui.PageTitle
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.StepRow
import app.chaiapp.core.ui.VesselArt
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.picture
import app.chaiapp.feature.card.volumeAsk
import java.io.File

class VesselActions(
    val onName: (String) -> Unit = {},
    val onKind: (VesselKind) -> Unit = {},
    val onGongfu: (Boolean) -> Unit = {},
    val onStepVolume: (Int) -> Unit = {},
    val onVolume: (Int) -> Unit = {},
    val onCamera: () -> Unit = {},
    val onGallery: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onPick: (VesselPick) -> Unit = {},
    val onDraw: () -> Unit = {},
    val onConnect: () -> Unit = {},
    val onTea: (Long) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

/** Чем страница занята: читает снимок, ждёт рисунок. [failed]: рисунок не вышел. */
data class VesselWork(val importing: Boolean = false, val drawing: Boolean = false, val failed: Boolean = false)

private enum class VesselSheetKind { Kind, Volume, Delete }

/** Своя посуда: одна страница на новую и правку. [price]: сколько стоит рисунок, в миллионных долях доллара. */
@Composable
fun VesselScreen(
    form: VesselForm,
    photo: (String) -> File,
    work: VesselWork,
    canDraw: Boolean,
    price: Long,
    brews: List<BrewFull>,
    teas: Int,
    actions: VesselActions,
) {
    var sheet by rememberSaveable { mutableStateOf<VesselSheetKind?>(null) }
    FormPage(Dock(DockAction(stringResource(if (form.isNew) R.string.vessel_add_done else R.string.save), actions.onSave, enabled = !work.importing))) {
        PageTitle(stringResource(if (form.isNew) R.string.vessel_new else R.string.vessel_edit), actions.onCancel)
        Hero(form, photo, work)
        PictureCard(form, photo, work, canDraw, price, actions)
        ChaiCard(padding = RowsPadding) {
            ChaiField(
                stringResource(R.string.field_name), form.name, actions.onName, Modifier.padding(bottom = ChaiSpace.s2),
                placeholder = stringResource(form.kind.label),
            )
            ChaiRow(stringResource(R.string.vessel_kind), value = stringResource(form.kind.label), first = true, onClick = { sheet = VesselSheetKind.Kind })
            StepRow(
                stringResource(R.string.volume), stringResource(R.string.millilitres, form.volume),
                { actions.onStepVolume(-1) }, { actions.onStepVolume(1) }, { sheet = VesselSheetKind.Volume },
            )
            MoreNote(stringResource(R.string.vessel_measure), stringResource(R.string.vessel_measure_text))
        }
        ChaiCard(title = stringResource(R.string.vessel_how)) {
            val methods = listOf(true to stringResource(R.string.method_gongfu), false to stringResource(R.string.method_western))
            Words(methods, form.gongfu, stringResource(R.string.method), actions.onGongfu)
            Caption(stringResource(if (form.gongfu) R.string.vessel_how_gongfu else R.string.vessel_how_western))
        }
        if (brews.isNotEmpty()) DiaryCard(brews, actions.onTea)
        if (!form.isNew) {
            ChaiCard(padding = RowsOnlyPadding) { ChaiRow(stringResource(R.string.vessel_delete), first = true, danger = true, onClick = { sheet = VesselSheetKind.Delete }) }
        }
    }
    val close = { sheet = null }
    SheetHost(sheet, close) { shown ->
        when (shown) {
            VesselSheetKind.Kind -> KindSheet(stringResource(R.string.vessel_kind_title), form.kind) {
                close()
                actions.onKind(it)
            }
            VesselSheetKind.Volume -> NumberSheet(volumeAsk(form.volume)) {
                close()
                actions.onVolume(it.toInt())
            }
            VesselSheetKind.Delete -> DeleteVesselSheet(form.name.ifBlank { stringResource(form.kind.label) }, teas, close) {
                close()
                actions.onDelete()
            }
        }
    }
}

/** Рисунок стоит прямо в тумане. Пока рисует ИИ, на его месте слонёнок. */
@Composable
private fun Hero(form: VesselForm, photo: (String) -> File, work: VesselWork) {
    val size = if (isLowWindow()) ChaiSize.vesselLarge else ChaiSize.vesselHero
    Box(Modifier.fillMaxWidth().height(size), contentAlignment = Alignment.Center) {
        if (work.drawing && LocalPets.current) {
            Image(ImageBitmap.imageResource(R.drawable.elephant_paints), stringResource(R.string.vessel_elephant), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            val own = when (form.pick) {
                VesselPick.Art -> form.art
                VesselPick.Shot -> form.shot
                VesselPick.Ready -> null
            }
            VesselArt(own?.let(photo), form.kind.picture, size)
        }
    }
}

@Composable
private fun Caption(text: String, danger: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, style = ChaiType.caption, color = if (danger) ChaiColors.danger else ChaiColors.inkSoft, modifier = modifier)

/** Что показывать: рисунок ИИ, сам снимок или готовый рисунок. */
@Composable
private fun PictureCard(form: VesselForm, photo: (String) -> File, work: VesselWork, canDraw: Boolean, price: Long, actions: VesselActions) {
    val shot = form.shot
    val offerAi = shot != null && !canDraw && form.art == null && !form.cutout
    ChaiCard(title = stringResource(R.string.vessel_picture), padding = if (shot == null || offerAi) RowsPadding else CardPadding) {
        if (shot == null) {
            if (work.importing) return@ChaiCard Caption(stringResource(R.string.photo_loading), modifier = Modifier.padding(bottom = ChaiSpace.s3))
            ActionRow(
                R.drawable.ic_camera, stringResource(R.string.vessel_shoot), actions.onCamera, first = true,
                caption = stringResource(if (canDraw) R.string.vessel_shoot_ai else R.string.vessel_shoot_plain),
            )
            ActionRow(R.drawable.ic_picture, stringResource(R.string.photo_pick), actions.onGallery, caption = stringResource(R.string.vessel_gallery_note))
            return@ChaiCard
        }
        Row(Modifier.fillMaxWidth().padding(vertical = ChaiSpace.s2), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
            Box(Modifier.size(ChaiSize.vesselLarge)) {
                VesselArt(photo(shot), form.kind.picture, ChaiSize.vesselLarge, stringResource(R.string.vessel_your_photo))
                if (!work.drawing) ChaiIconButton(R.drawable.ic_close, stringResource(R.string.ask_remove_photo), actions.onRemovePhoto, Modifier.align(Alignment.TopEnd), onPhoto = true)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                if (work.drawing) {
                    Caption(stringResource(R.string.vessel_drawing_note), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                } else {
                    Picks(form, work.failed, canDraw, price, actions)
                }
            }
        }
        if (offerAi) ChaiRow(stringResource(R.string.vessel_connect), caption = stringResource(R.string.vessel_connect_note), onClick = actions.onConnect)
    }
}

@Composable
private fun Picks(form: VesselForm, failed: Boolean, canDraw: Boolean, price: Long, actions: VesselActions) {
    val words = form.picks(canDraw).map {
        it to stringResource(
            when (it) {
                VesselPick.Art -> R.string.vessel_pick_art
                VesselPick.Shot -> if (form.cutout) R.string.vessel_pick_own else R.string.vessel_pick_shot
                VesselPick.Ready -> R.string.picture_ready
            },
        )
    }
    Words(words, form.pick, stringResource(R.string.vessel_picture), actions.onPick)
    val art = form.pick == VesselPick.Art
    if (art && failed) {
        Caption(stringResource(R.string.vessel_draw_failed), danger = true)
    } else {
        Caption(
            when (form.pick) {
                VesselPick.Art -> if (form.art != null) stringResource(R.string.vessel_art_done) else stringResource(R.string.vessel_art_offer, stringResource(R.string.money_about, moneyText(price)))
                VesselPick.Shot -> stringResource(if (form.cutout) R.string.vessel_cutout_note else R.string.vessel_shot_note)
                VesselPick.Ready -> stringResource(R.string.vessel_ready_note)
            },
        )
    }
    if (art && canDraw) {
        ChaiButton(stringResource(if (form.art != null) R.string.vessel_draw_again else R.string.vessel_draw), actions.onDraw, kind = ChaiButtonKind.Second)
    }
}

/** Сколько раз в ней заваривали и какой чай чаще всего. */
@Composable
private fun DiaryCard(brews: List<BrewFull>, onTea: (Long) -> Unit) {
    val favourite = brews.filter { it.tea.status != TeaStatus.Gone }.groupBy { it.tea.id }.maxByOrNull { it.value.size }?.value?.first()?.tea
    ChaiCard(title = stringResource(R.string.from_diary), padding = RowsPadding) {
        ChaiRow(stringResource(R.string.vessel_brews), value = brews.size.toString(), first = true)
        if (favourite != null) ChaiRow(stringResource(R.string.vessel_favourite), value = favourite.name, onClick = { onTea(favourite.id) })
    }
}

@Composable
fun DeleteVesselSheet(name: String, teas: Int, onStay: () -> Unit, onDelete: () -> Unit) {
    val move = if (teas > 0) " " + pluralStringResource(R.plurals.vessel_delete_teas, teas, teas) else ""
    SheetTitle(stringResource(R.string.delete_question, name), stringResource(R.string.vessel_delete_text) + move)
    DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), onStay, onDelete)
}

/** Уйти без сохранения. [paid]: рисунок уже оплачен. */
@Composable
fun LeaveVesselSheet(paid: Boolean, onDrop: () -> Unit, onSave: () -> Unit) {
    SheetTitle(stringResource(R.string.vessel_leave), stringResource(if (paid) R.string.vessel_leave_paid else R.string.vessel_leave_text))
    ChaiButton(stringResource(R.string.discard), onDrop, Modifier.fillMaxWidth(), ChaiButtonKind.Danger)
    ChaiButton(stringResource(R.string.save), onSave, Modifier.padding(top = ChaiSpace.s3).fillMaxWidth())
}
