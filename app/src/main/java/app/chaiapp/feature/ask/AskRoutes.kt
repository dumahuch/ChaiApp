package app.chaiapp.feature.ask

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.ASK
import app.chaiapp.ChaiApplication
import app.chaiapp.LOST
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.Pack
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.moneyText
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.ai.GateHost
import app.chaiapp.feature.ai.launchUnit
import app.chaiapp.feature.ai.rememberAi
import app.chaiapp.feature.ai.text
import app.chaiapp.open
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Новый чай по фото: снимки, ожидание, ошибка, а готовый ответ открывает форму. */
@Composable
internal fun AskRoute(nav: NavHostController, camera: Boolean, model: AskViewModel = viewModel(factory = AskViewModel.Factory)) {
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val state by model.state.collectAsStateWithLifecycle()
    val ai = rememberAi()
    val asked = state
    LaunchedEffect(model.ready, asked is AskState.Done, model.gone) {
        val id = model.draftId
        if (model.gone) nav.close()
        if (id == null || !(model.ready || asked is AskState.Done)) return@LaunchedEffect
        nav.navigate("form?draft=$id") { popUpTo(ASK) { inclusive = true } }
        if (asked is AskState.Done && ai?.prefs?.low == true) {
            snack.show(resources.getString(R.string.ai_low_balance, moneyText(ai.prefs.balance, resources.appLocale())))
        }
    }
    LaunchedEffect(model.photoFailed) {
        if (model.photoFailed) snack.show(resources.getString(R.string.photo_failed))
        model.photoFailed = false
    }
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }
    var shot by rememberSaveable { mutableStateOf(Shot.Pack) }
    val pictures = rememberPictures { model.importPhoto(shot, it) }
    val form = model.form ?: return
    if (model.ready || asked is AskState.Done || ai == null) return
    // Пришли с повреждённого черновика кнопкой «Сфотографировать заново»: камера открывается сразу и один раз
    var openCamera by rememberSaveable { mutableStateOf(camera) }
    LaunchedEffect(openCamera) {
        if (!openCamera) return@LaunchedEffect
        openCamera = false
        shot = Shot.Pack
        pictures.camera(model.cameraTarget())
    }
    val leave = {
        val kept = model.leave()
        nav.close()
        if (kept) snack.show(resources.getString(R.string.ask_kept), resources.getString(R.string.ask_throw)) { model.throwAway() }
    }
    when (asked) {
        is AskState.Waiting -> {
            val cancel = {
                model.cancelRequest()
                snack.show(resources.getString(R.string.ask_cancelled))
            }
            BackHandler { cancel() }
            WaitScreen(form.ask.pack != null, form.ask.link.isNotEmpty(), cancel)
        }
        is AskState.Failed -> {
            BackHandler { leave() }
            ErrorScreen(
                asked.error,
                onFix = {
                    when (it) {
                        ErrorFix.Retry -> model.retry()
                        ErrorFix.Reshoot -> model.dismissError()
                        ErrorFix.NewShot -> {
                            model.startOver()
                            shot = Shot.Pack
                            pictures.camera(model.cameraTarget())
                        }
                        ErrorFix.NewKey -> {
                            model.dismissError()
                            nav.open("connect?only=1")
                        }
                    }
                },
                spare = R.string.add_manual, onSpare = model::manual,
            )
        }
        else -> {
            BackHandler { leave() }
            AskScreen(
                form, ai, model::photo, model.importing,
                AskActions(
                    onName = model::setName,
                    onLink = model::setLink,
                    onCamera = {
                        shot = it
                        pictures.camera(model.cameraTarget())
                    },
                    onGallery = {
                        shot = it
                        pictures.gallery()
                    },
                    onRemove = model::remove,
                    onPasteLink = {
                        val found = linkIn(clipboard.text())
                        if (found == null) snack.show(resources.getString(R.string.ask_paste_none)) else model.setLink(found)
                    },
                    onPicture = model::setPicture,
                    onFill = model::fill,
                    onCancel = leave,
                ),
            )
        }
    }
    GateHost(model.gate, nav, { model.gate = null }, model::manual, toPhoto = false)
}

/** Повреждённый черновик: прочитать его нечем, можно начать заново или удалить. */
@Composable
internal fun LostRoute(nav: NavHostController, draft: Long?) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val scope = rememberCoroutineScope()
    val ai = rememberAi() ?: return
    var gate by rememberSaveable { mutableStateOf<AiGate?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val manual: () -> Unit = { nav.navigate("form") { popUpTo(LOST) { inclusive = true } } }
    BrokenDraftScreen(
        withAi = ai.connected && ai.prefs.on,
        onPhoto = {
            scope.launch {
                val now = app.ai.gate()
                if (now == AiGate.Open) nav.navigate("ask?camera=1") { popUpTo(LOST) { inclusive = true } } else gate = now
            }
        },
        onManual = manual,
        onDelete = { deleting = true },
    )
    SheetHost(deleting, { deleting = false }) {
        SheetTitle(stringResource(R.string.draft_broken), stringResource(R.string.draft_broken_text))
        DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), onStay = { deleting = false }) {
            deleting = false
            draft?.let { app.background.launchUnit { app.repository.deleteDraft(it) } }
            nav.close()
        }
    }
    GateHost(gate, nav, { gate = null }, onManual = manual, toPhoto = true)
}
