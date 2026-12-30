package app.chaiapp.feature.ai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.CONNECT
import app.chaiapp.ChaiApplication
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.open
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun CoroutineScope.launchUnit(work: suspend () -> Unit) {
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
    if (ai == null) return
    val after = if (toPhoto) "photo&link=${Uri.encode(link)}" else ""
    SheetHost(gate.takeIf { it != AiGate.Open }, onClose) { why ->
        GateSheet(
            why, ai.prefs,
            onFix = {
                onClose()
                when (why) {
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

internal fun ClipboardManager.text(): String? = primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
