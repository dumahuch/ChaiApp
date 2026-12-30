package app.chaiapp.feature.form

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.error
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.HOME
import app.chaiapp.NEW_VESSEL
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.rememberLinkPaste
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.ai.GateHost
import app.chaiapp.feature.ai.rememberAi
import app.chaiapp.feature.ask.ErrorFix
import app.chaiapp.feature.ask.ErrorScreen
import app.chaiapp.feature.ask.WaitScreen
import app.chaiapp.feature.ask.openPage
import app.chaiapp.feature.ask.rememberPictures
import app.chaiapp.open
import kotlinx.coroutines.cancel

@Composable
internal fun FormRoute(nav: NavHostController, entry: SavedStateHandle, model: FormViewModel = viewModel(factory = FormViewModel.Factory)) {
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val currency by model.currency.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val ai = rememberAi()
    val asked by model.ask.collectAsStateWithLifecycle()
    val drawing by model.drawing.collectAsStateWithLifecycle()
    // Один и тот же выбор снимка: поставить его как есть или нарисовать из него картинку
    var toDraw by rememberSaveable { mutableStateOf<PictureKind?>(null) }
    val pictures = rememberPictures { uri -> toDraw?.let { model.redraw(it, uri) } ?: model.importPhoto(uri) }

    LaunchedEffect(model.result) {
        when (val result = model.result) {
            is FormResult.Added -> {
                nav.navigate("card/${result.id}") { popUpTo(HOME) }
                snack.show(resources.getString(R.string.tea_added))
            }
            FormResult.Saved -> {
                nav.close()
                snack.show(resources.getString(R.string.saved))
            }
            FormResult.Closed -> nav.close()
            null -> Unit
        }
    }
    LaunchedEffect(model.photoFailed) {
        if (model.photoFailed) {
            snack.show(resources.getString(R.string.photo_failed))
            model.photoFailed = false
        }
    }
    val form = model.form ?: return
    // Вернулись с экрана посуды, которую добавляли отсюда
    val added by entry.getStateFlow<Long?>(NEW_VESSEL, null).collectAsStateWithLifecycle()
    LaunchedEffect(added) {
        val id = added ?: return@LaunchedEffect
        entry[NEW_VESSEL] = null
        model.vesselAdded(id) { picked -> snack.show(resources.getString(if (picked) R.string.vessel_added_form else R.string.vessel_added)) }
    }
    val paste = rememberLinkPaste { if (it == null) snack.show(resources.getString(R.string.ask_paste_none)) else model.setLink(it) }
    val leave = { if (form.touched) leaving = true else nav.close() }
    BackHandler(form.touched) { leaving = true }
    LaunchedEffect(model.drawFailed) {
        if (model.drawFailed) snack.show(resources.getString(R.string.draw_failed))
        model.drawFailed = false
    }
    LaunchedEffect(model.refilled) {
        val count = model.refilled ?: return@LaunchedEffect
        snack.show(if (count == 0) resources.getString(R.string.refill_none) else resources.getQuantityString(R.plurals.refill_done, count, count))
        model.refilled = null
    }
    val waiting = asked
    if (form.isEdit && waiting is AskState.Waiting) {
        val cancel = {
            model.cancelRefill()
            snack.show(resources.getString(R.string.ask_cancelled))
        }
        BackHandler { cancel() }
        WaitScreen(pack = false, link = form.sources.isNotEmpty(), cancel)
        return
    }
    if (form.isEdit && waiting is AskState.Failed) {
        BackHandler { model.dismissError() }
        ErrorScreen(
            waiting.error,
            onFix = {
                when (it) {
                    ErrorFix.Retry -> model.refill()
                    // NewShot бывает только у нового чая: у готовой карточки черновика нет
                    ErrorFix.Reshoot, ErrorFix.NewShot -> model.dismissError()
                    ErrorFix.NewKey -> {
                        model.dismissError()
                        nav.open("connect?only=1")
                    }
                }
            },
            spare = R.string.add_manual, onSpare = model::dismissError,
        )
        return
    }
    FormScreen(
        form, currency, model::photo, model.importing, model.jumpTo, { model.jumpTo = null },
        FormActions(
            onValue = model::setValue,
            onLeave = model::leave,
            onType = model::setType,
            onRinses = model::stepRinses,
            onNumber = model::setNumber,
            onStep = model::step,
            onInfusion = model::setInfusion,
            onStepInfusion = model::stepInfusion,
            onAddInfusion = model::addInfusion,
            onCutInfusion = model::cutInfusion,
            onTaste = model::setTaste,
            onVessel = model::setVessel,
            onOwnVessel = model::setOwnVessel,
            onNewVessel = { nav.open("vessel?kind=${it.name}&form=1") },
            onPasteLink = paste,
            onStepVolume = model::stepVolume,
            onVolume = model::setVolume,
            onCamera = {
                toDraw = null
                pictures.camera(model.cameraTarget())
            },
            onGallery = {
                toDraw = null
                pictures.gallery()
            },
            onDraw = model::redraw,
            onDrawCamera = {
                toDraw = it
                pictures.camera(model.cameraTarget())
            },
            onDrawGallery = {
                toDraw = it
                pictures.gallery()
            },
            onRefill = model::refill,
            onSource = { if (!context.openPage(it)) snack.show(resources.getString(R.string.link_failed)) },
            onRemovePhoto = model::removePhoto,
            onSave = model::save,
            onCancel = leave,
        ),
        FormAi(connected = ai != null && ai.connected && ai.prefs.on, draws = ai?.prefs?.draw == true, drawing = drawing),
        shops = model.shops,
    )
    GateHost(model.gate, nav, { model.gate = null }, onManual = {}, toPhoto = false, manual = R.string.not_now)
    SheetHost(leaving, { leaving = false }) {
        LeaveSheet(form.isEdit, form.fromAi, onStay = { leaving = false }, onKeep = model::keepDraft, onDrop = model::discard)
    }
}
