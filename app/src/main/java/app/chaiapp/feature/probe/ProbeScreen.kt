package app.chaiapp.feature.probe

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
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
import kotlinx.coroutines.launch

private val DURATIONS = listOf(10, 30, 180)

/** Проба таймера в фоне. Есть только в пробной сборке, по ней ходит проверка на эмуляторе. */
@Composable
fun ProbeScreen(onBack: () -> Unit) {
    val timer by BrewTimer.state.collectAsStateWithLifecycle()
    ProbeContent(timer, onBack)
}

@Composable
fun ProbeContent(timer: TimerState, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = ChaiSize.content)
            .padding(ChaiSpace.s4),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4),
    ) {
        ChaiButton(stringResource(R.string.back), onBack, kind = ChaiButtonKind.Text)
        Text(stringResource(R.string.probe_title), style = ChaiType.display, color = ChaiColors.ink)
        TimerCard(timer)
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
private fun Note(id: Int) {
    Text(stringResource(id), style = ChaiType.caption, color = ChaiColors.inkSoft)
}
