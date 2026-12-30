package app.chaiapp.feature.vessel

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.FORM
import app.chaiapp.NEW_VESSEL
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.feature.ai.GateHost
import app.chaiapp.feature.ai.rememberAi
import app.chaiapp.feature.ask.rememberPictures
import app.chaiapp.open

@Composable
internal fun VesselRoute(nav: NavHostController, model: VesselViewModel = viewModel(factory = VesselViewModel.Factory)) {
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val ai = rememberAi()
    val canDraw = ai != null && ai.connected && ai.prefs.on && ai.prefs.draw
    val drawing by model.drawing.collectAsStateWithLifecycle()
    val brews by model.brews.collectAsStateWithLifecycle()
    val teas by model.teas.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf(false) }
    val pictures = rememberPictures { model.importPhoto(it, canDraw) }
    val app = LocalContext.current.applicationContext as ChaiApplication

    LaunchedEffect(model.result) {
        val result = model.result ?: return@LaunchedEffect
        val from = nav.previousBackStackEntry
        nav.close()
        when (result) {
            is VesselResult.Added -> if (from?.destination?.route == FORM) {
                // Что выбрана, скажет форма: она знает, есть ли для неё время
                from.savedStateHandle[NEW_VESSEL] = result.id
            } else {
                snack.show(if (result.onCard) resources.getString(R.string.vessel_added_card, result.name) else resources.getString(R.string.vessel_added))
            }
            VesselResult.Saved -> snack.show(resources.getString(R.string.saved))
            VesselResult.Deleted -> snack.show(resources.getString(R.string.vessel_deleted))
            VesselResult.Closed -> Unit
        }
    }
    LaunchedEffect(model.photoFailed) {
        if (model.photoFailed) snack.show(resources.getString(R.string.photo_failed))
        model.photoFailed = false
    }
    val form = model.form ?: return
    val leave = { if (form.touched) leaving = true else nav.close() }
    BackHandler(form.touched) { leaving = true }
    VesselScreen(
        form, model::photo, VesselWork(model.importing, drawing, model.drawFailed), canDraw, app.ai.service.vesselPrice, brews, teas,
        VesselActions(
            onName = model::setName,
            onKind = model::setKind,
            onGongfu = model::setGongfu,
            onStepVolume = model::stepVolume,
            onVolume = model::setVolume,
            onCamera = { pictures.camera(model.cameraTarget()) },
            onGallery = pictures.gallery,
            onRemovePhoto = model::removePhoto,
            onPick = model::setPick,
            onDraw = model::draw,
            onConnect = { nav.open("ai") },
            onTea = { nav.open("card/$it") },
            onDelete = model::delete,
            onSave = model::save,
            onCancel = leave,
        ),
    )
    GateHost(model.gate, nav, { model.gate = null }, onManual = { model.setPick(VesselPick.Ready) }, toPhoto = false, manual = R.string.vessel_take_ready)
    SheetHost(leaving, { leaving = false }) {
        LeaveVesselSheet(
            paid = form.freshArt || drawing,
            onDrop = {
                leaving = false
                model.discard()
            },
            onSave = {
                leaving = false
                model.save()
            },
        )
    }
}
