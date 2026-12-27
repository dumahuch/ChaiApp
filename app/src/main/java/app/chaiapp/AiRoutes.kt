package app.chaiapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.moneyText
import app.chaiapp.feature.ai.AiActions
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiHelperScreen
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.ai.ConnectActions
import app.chaiapp.feature.ai.ConnectScreen
import app.chaiapp.feature.ai.ConnectStep
import app.chaiapp.feature.ai.ConnectViewModel
import app.chaiapp.feature.ai.GateSheet
import app.chaiapp.feature.ask.AskActions
import app.chaiapp.feature.ask.AskScreen
import app.chaiapp.feature.ask.AskViewModel
import app.chaiapp.feature.ask.BrokenDraftScreen
import app.chaiapp.feature.ask.ErrorFix
import app.chaiapp.feature.ask.ErrorScreen
import app.chaiapp.feature.ask.Shot
import app.chaiapp.feature.ask.WaitScreen
import app.chaiapp.feature.form.Field
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/* Экраны ИИ: помощник, подключение, новый чай по фото. */

internal const val AI = "ai?topup={topup}"
internal const val CONNECT = "connect?only={only}&after={after}&link={link}"
internal const val ASK = "ask?draft={draft}&link={link}&camera={camera}"

/** Повреждённый черновик с полки. */
internal const val LOST = "lost?draft={draft}"

private fun CoroutineScope.launchUnit(work: suspend () -> Unit) {
    launch { work() }
}

/** Состояние ИИ для экранов. Null: ещё читается. */
@Composable
internal fun rememberAi(): AiUi? {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val prefs by remember { app.repository.prefs.map { it.ai } }.collectAsStateWithLifecycle(null)
    val key by app.ai.key.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(AiPrefs.monthOf(System.currentTimeMillis())) }
    LifecycleResumeEffect(Unit) {
        month = AiPrefs.monthOf(System.currentTimeMillis())
        onPauseOrDispose { }
    }
    val shown = prefs ?: return null
    return if (key.loading) null else AiUi(key, shown, month, app.ai.service.perTea(shown.draw))
}

/** Шторка «почему нельзя» и что с этим сделать. [toPhoto]: после починки сразу открыть экран с фото и ссылкой [link]. */
@Composable
internal fun GateHost(
    gate: AiGate?,
    nav: NavHostController,
    onClose: () -> Unit,
    onManual: () -> Unit,
    toPhoto: Boolean,
    manual: Int = R.string.add_manual,
    link: String = "",
) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val ai = rememberAi()
    if (gate == null || gate == AiGate.Open || ai == null) return
    val after = if (toPhoto) "photo&link=${Uri.encode(link)}" else ""
    ChaiSheet(onClose) {
        GateSheet(
            gate, ai.prefs,
            onFix = {
                onClose()
                when (gate) {
                    AiGate.NoKey -> nav.open("connect?after=$after")
                    AiGate.BadKey -> nav.open("connect?only=1&after=$after")
                    AiGate.NoMoney -> nav.open("ai?topup=1")
                    else -> {
                        app.background.launchUnit { app.repository.setAiOn(true) }
                        if (toPhoto) nav.open(askWith(link))
                    }
                }
            },
            onManual = {
                onClose()
                onManual()
            },
            manual = manual,
        )
    }
}

private fun askWith(link: String) = if (link.isEmpty()) "ask" else "ask?link=${Uri.encode(link)}"

/** Адрес в буфер: открыть его человек решит сам. */
private fun Context.copyAddress(address: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("address", "https://$address"))

@Composable
internal fun AiRoute(nav: NavHostController, topUp: Boolean) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val ai = rememberAi() ?: return
    AiHelperScreen(
        ai,
        AiActions(
            onConnect = { nav.open("connect") },
            onNewKey = { nav.open("connect?only=1") },
            onDeleteKey = {
                app.background.launchUnit { app.ai.deleteKey() }
                snack.show(resources.getString(R.string.ai_key_deleted))
            },
            onOn = { on -> app.background.launchUnit { app.repository.setAiOn(on) } },
            onDraw = { on -> app.background.launchUnit { app.repository.setAiDraw(on) } },
            onPay = { pay, balance, limit ->
                app.background.launchUnit { app.repository.setAiPay(pay, balance, limit) }
                if (balance != null) snack.show(resources.getString(R.string.ai_topup_saved))
            },
            onCopy = {
                app.copyAddress(it)
                snack.show(resources.getString(R.string.address_copied))
            },
        ),
        topUp && ai.connected,
    )
}

@Composable
internal fun ConnectRoute(nav: NavHostController, toPhoto: Boolean, link: String, model: ConnectViewModel = viewModel(factory = ConnectViewModel.Factory)) {
    val context = LocalContext.current
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }
    val ui = model.ui
    // Пока на экране поле ключа, снимок и запись экрана запрещены
    DisposableEffect(ui.step) {
        val window = (context as? Activity)?.window?.takeIf { ui.step == ConnectStep.Key }
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(model.finished) {
        if (!model.finished) return@LaunchedEffect
        if (toPhoto) nav.navigate(askWith(link)) { popUpTo(CONNECT) { inclusive = true } } else nav.close()
        snack.show(resources.getString(if (ui.keyOnly) R.string.ai_key_changed else R.string.ai_connected))
    }
    val leave = {
        model.cancel()
        nav.close()
    }
    BackHandler { if (!model.back()) leave() }
    ConnectScreen(
        ui, model.key,
        ConnectActions(
            onCancel = leave,
            onService = model::serviceChosen,
            onPaste = { clipboard.text()?.let { model.key.setTextAndPlaceCursorAtEnd(it.trim().take(400)) } },
            onCheck = {
                model.check { saved ->
                    // Ключ не должен лежать в буфере обмена после сохранения
                    if (clipboard.text()?.trim() == saved) clipboard.clearPrimaryClip()
                }
            },
            onPay = model::setPay,
            onBalance = model::setBalance,
            onLimit = model::setLimit,
            onDone = model::done,
            onCopy = {
                context.copyAddress(it)
                snack.show(resources.getString(R.string.address_copied))
            },
        ),
    )
}

private fun ClipboardManager.text(): String? = primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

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
    val title = form[Field.Name].ifBlank { stringResource(R.string.new_tea) }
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
            WaitScreen(title, form.ask.pack != null, form.ask.link.isNotEmpty(), cancel)
        }
        is AskState.Failed -> {
            BackHandler { leave() }
            ErrorScreen(
                title, asked.error,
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
        stringResource(R.string.new_tea),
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
    if (deleting) {
        ChaiSheet({ deleting = false }) {
            SheetTitle(stringResource(R.string.draft_broken), stringResource(R.string.draft_broken_text))
            DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), onStay = { deleting = false }) {
                deleting = false
                draft?.let { app.background.launchUnit { app.repository.deleteDraft(it) } }
                nav.close()
            }
        }
    }
    GateHost(gate, nav, { gate = null }, onManual = manual, toPhoto = true)
}

/** Камера и галерея для одного экрана. */
internal class Pictures(val camera: (android.net.Uri) -> Unit, val gallery: () -> Unit)

@Composable
internal fun rememberPictures(onPicture: (android.net.Uri) -> Unit): Pictures {
    val snack = LocalSnack.current
    val noCamera = stringResource(R.string.camera_missing)
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> target?.takeIf { taken }?.let { onPicture(it.toUri()) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPicture) }
    return Pictures(
        camera = { uri ->
            target = uri.toString()
            try {
                camera.launch(uri)
            } catch (_: ActivityNotFoundException) {
                snack.show(noCamera)
            }
        },
        gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

/** Открыть страницу в браузере. Только https: другого в карточке быть не может. */
internal fun Context.openPage(link: String): Boolean = try {
    if (!link.startsWith("https://")) false else {
        startActivity(Intent(Intent.ACTION_VIEW, link.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    }
} catch (_: ActivityNotFoundException) {
    false
}
