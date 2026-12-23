package app.chaiapp.feature.probe

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.chaiapp.R
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.feature.brew.BrewTimer
import app.chaiapp.feature.brew.BrewTimerService
import app.chaiapp.feature.brew.TimerState
import app.chaiapp.feature.brew.secondsLeft
import kotlinx.coroutines.delay

private val DURATIONS = listOf(10, 30, 180)

/** Временный экран этапа 1. В готовом приложении его не будет. */
@Composable
fun ProbeScreen(onBack: () -> Unit, model: ProbeViewModel = viewModel()) {
    val context = LocalContext.current
    val ui by model.ui.collectAsStateWithLifecycle()
    val timer by BrewTimer.state.collectAsStateWithLifecycle()

    // Пока на экране поле ключа, снимок и запись экрана запрещены
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    ProbeContent(
        ui = ui,
        timer = timer,
        onBack = onBack,
        onSaveKey = { input, onSaved ->
            model.saveKey(input) {
                clearClipboard(context.getSystemService(ClipboardManager::class.java), input.trim())
                onSaved()
            }
        },
        onDeleteKey = model::deleteKey,
        onSend = model::send,
        onCopy = { text ->
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("error", text))
        },
    )
}

/** Ключ не должен лежать в буфере обмена после сохранения. */
private fun clearClipboard(clipboard: ClipboardManager, key: String) {
    val clip: ClipData = clipboard.primaryClip ?: return
    if (clip.itemCount > 0 && clip.getItemAt(0).text?.toString()?.trim() == key) clipboard.clearPrimaryClip()
}

@Composable
fun ProbeContent(
    ui: ProbeUi,
    timer: TimerState,
    onBack: () -> Unit,
    onSaveKey: (String, () -> Unit) -> Unit,
    onDeleteKey: () -> Unit,
    onSend: () -> Unit,
    onCopy: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = ChaiSize.contentMax)
            .padding(ChaiSpace.s4),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4),
    ) {
        ChaiButton(stringResource(R.string.back), onBack, kind = ChaiButtonKind.Text)
        Text(stringResource(R.string.probe_title), style = ChaiType.display, color = ChaiColors.ink)
        TimerCard(timer)
        KeyCard(ui.key, onSaveKey, onDeleteKey)
        AiCard(ui, onSend, onCopy)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerCard(timer: TimerState) {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var notificationsOff by remember { mutableStateOf(false) }

    fun start(seconds: Int) {
        notificationsOff = !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        failed = !BrewTimerService.start(context, SystemClock.elapsedRealtime() + seconds * 1000L)
    }

    // Таймер запускается и при отказе: звук важнее уведомления
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pending > 0) start(pending)
        pending = 0
    }

    ChaiCard(gap = ChaiSpace.s3) {
        Text(stringResource(R.string.probe_timer), style = ChaiType.title, color = ChaiColors.ink)
        Text(stringResource(R.string.probe_timer_hint), style = ChaiType.body, color = ChaiColors.inkSoft)

        if (timer is TimerState.Running) {
            var left by remember(timer) { mutableIntStateOf(secondsLeft(timer.endAt, SystemClock.elapsedRealtime())) }
            LaunchedEffect(timer) {
                while (left > 0) {
                    delay(200)
                    left = secondsLeft(timer.endAt, SystemClock.elapsedRealtime())
                }
            }
            Text(stringResource(R.string.probe_running, left), style = ChaiType.strong, color = ChaiColors.ink)
            ChaiButton(stringResource(R.string.probe_stop), { BrewTimerService.stop(context) }, kind = ChaiButtonKind.Second)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                DURATIONS.forEach { seconds ->
                    ChaiButton(
                        stringResource(R.string.probe_seconds, seconds),
                        {
                            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                                PackageManager.PERMISSION_GRANTED
                            if (Build.VERSION.SDK_INT >= 33 && !granted) {
                                pending = seconds
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                start(seconds)
                            }
                        },
                        kind = ChaiButtonKind.Second,
                    )
                }
            }
        }

        if (timer is TimerState.Done) {
            val text = if (timer.screenWasOn) R.string.probe_result_on else R.string.probe_result_off
            Text(stringResource(text, timer.lateMillis / 1000f), style = ChaiType.strong, color = ChaiColors.ink)
        }
        if (notificationsOff) Note(R.string.probe_notifications_off)
        if (failed) Note(R.string.probe_start_failed)
    }
}

@Composable
private fun KeyCard(status: KeyStatus, onSave: (String, () -> Unit) -> Unit, onDelete: () -> Unit) {
    // Набранный ключ не сохраняется в состоянии экрана и пропадает вместе с ним
    val field = remember { TextFieldState() }
    ChaiCard(gap = ChaiSpace.s3) {
        Text(stringResource(R.string.probe_key), style = ChaiType.title, color = ChaiColors.ink)
        Text(stringResource(R.string.probe_key_hint), style = ChaiType.body, color = ChaiColors.inkSoft)
        OutlinedSecureTextField(
            state = field,
            label = { Text(stringResource(R.string.probe_key_field)) },
            textObfuscationMode = TextObfuscationMode.Hidden,
            shape = ChaiShape.field,
            modifier = Modifier.fillMaxWidth(),
        )
        ChaiButton(
            stringResource(R.string.probe_key_save),
            { onSave(field.text.toString()) { field.clearText() } },
            enabled = field.text.isNotBlank(),
            kind = ChaiButtonKind.Second,
        )
        Note(
            when (status) {
                KeyStatus.None -> R.string.probe_key_none
                KeyStatus.Saved -> R.string.probe_key_saved
                KeyStatus.Invalid -> R.string.probe_key_bad
                KeyStatus.SaveFailed -> R.string.probe_key_error
            },
        )
        if (status == KeyStatus.Saved) {
            ChaiButton(stringResource(R.string.probe_key_delete), onDelete, kind = ChaiButtonKind.Danger)
        }
    }
}

@Composable
private fun AiCard(ui: ProbeUi, onSend: () -> Unit, onCopy: (String) -> Unit) {
    ChaiCard(gap = ChaiSpace.s3) {
        Text(stringResource(R.string.probe_ai), style = ChaiType.title, color = ChaiColors.ink)
        Text(stringResource(R.string.probe_ai_hint), style = ChaiType.body, color = ChaiColors.inkSoft)
        ChaiButton(stringResource(R.string.probe_ai_send), onSend, enabled = !ui.sending)
        if (ui.sending) Note(R.string.probe_ai_sending)
        if (ui.needsKey) Note(R.string.probe_ai_no_key)
        when (val result = ui.result) {
            is AiResult.Ok -> {
                Text(stringResource(R.string.probe_ai_ok, result.text), style = ChaiType.strong, color = ChaiColors.ink)
                Text(
                    stringResource(R.string.probe_ai_tokens, result.inputTokens, result.outputTokens),
                    style = ChaiType.caption,
                    color = ChaiColors.inkSoft,
                )
            }
            is AiResult.Failed -> {
                Text(stringResource(result.reason.message()), style = ChaiType.body, color = ChaiColors.danger)
                if (result.detail.isNotEmpty()) {
                    Text(result.detail, style = ChaiType.caption, color = ChaiColors.inkSoft)
                    ChaiButton(stringResource(R.string.probe_ai_copy), { onCopy(result.detail) }, kind = ChaiButtonKind.Second)
                }
            }
            null -> Unit
        }
    }
}

@Composable
private fun Note(id: Int) {
    Text(stringResource(id), style = ChaiType.caption, color = ChaiColors.inkSoft)
}

private fun AiError.message(): Int = when (this) {
    AiError.BadKey -> R.string.probe_ai_bad_key
    AiError.Denied -> R.string.probe_ai_denied
    AiError.Limit -> R.string.probe_ai_limit
    AiError.UnknownModel -> R.string.probe_ai_model
    AiError.Server -> R.string.probe_ai_server
    AiError.Network -> R.string.probe_ai_network
    AiError.Answer -> R.string.probe_ai_answer
}
