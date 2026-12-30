package app.chaiapp.feature.brew

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.res.Resources
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.R
import app.chaiapp.TIMER
import app.chaiapp.close
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.brewsLeft
import app.chaiapp.core.tea.isLow
import app.chaiapp.core.tea.left
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SnackController
import app.chaiapp.core.ui.secondsText
import app.chaiapp.feature.home.Tab
import app.chaiapp.open
import app.chaiapp.toHome
import app.chaiapp.toTimer
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
internal fun TimerRoute(nav: NavHostController) {
    val context = LocalContext.current
    val app = context.applicationContext as ChaiApplication
    val brewing = app.brewing
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val ready by brewing.ready.collectAsStateWithLifecycle()
    val session by brewing.session.collectAsStateWithLifecycle()
    // Уходящий экран дотаивает с последним содержимым
    var last by remember { mutableStateOf<BrewSession?>(null) }
    session?.let { last = it }
    var asking by rememberSaveable { mutableStateOf(false) }
    // Окно после «Закончить»; «позже» уже пишет в дневник, и пустая [session] не должна закрыть экран раньше
    var finishing by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val teaId = last?.teaId
    val tea by remember(teaId) { teaId?.let(app.repository::watchTea) ?: emptyFlow() }.collectAsStateWithLifecycle(null)

    LaunchedEffect(ready, session == null) {
        // Чаепития уже нет: например, оно само ушло в дневник
        if (ready && session == null && !saving && nav.currentDestination?.route == TIMER) nav.close()
    }
    val latest by rememberUpdatedState(session)
    DisposableEffect(Unit) { onDispose { if ((context as? Activity)?.isChangingConfigurations != true) brewing.leave(latest) } }

    // Таймер идёт и при отказе: звук и отсчёт на экране от уведомлений не зависят
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { brewing.start() }
    val shown = last ?: return
    val full = tea ?: return
    TimerScreen(
        shown, full.tea, brewing.clock::elapsed,
        TimerActions(
            onStart = {
                scope.launch {
                    val open = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
                    if (open || app.repository.ringAsked()) brewing.start() else asking = true
                }
            },
            onPause = brewing::pause,
            onAdvance = brewing::advance,
            onAdjust = brewing::adjust,
            onSkip = {
                brewing.skip()?.let { (index, seconds) ->
                    snack.show(resources.getString(R.string.infusion_logged, index + 1, resources.secondsText(seconds)))
                }
            },
            onAnother = brewing::another,
            onFinish = {
                if (nav.currentDestination?.route != TIMER || saving) {
                    // Второе касание, пока экран уже уходит
                } else if (brewing.finish()) {
                    finishing = true
                } else {
                    snack.show(resources.getString(R.string.brew_nothing))
                }
            },
        ),
    )
    SheetHost(finishing && session != null, { finishing = false }) {
        FinishSheet(
            onRate = {
                if (nav.currentDestination?.route == TIMER) {
                    finishing = false
                    nav.navigate("rate") { popUpTo(TIMER) { inclusive = true } }
                }
            },
            onLater = {
                if (!saving && nav.currentDestination?.route == TIMER) {
                    saving = true
                    finishing = false
                    scope.launch {
                        val full = brewing.record(0, brewing.session.value?.note.orEmpty())
                        if (full != null) nav.brewSaved(full, rated = false, snack, resources) else nav.close()
                    }
                }
            },
        )
    }
    val answered = {
        asking = false
        app.background.launch { app.repository.setRingAsked() }
    }
    SheetHost(asking, { asking = false }) {
        RingSheet(
            onAllow = {
                answered()
                if (Build.VERSION.SDK_INT >= 33) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    // До Android 13 спросить нельзя, уведомления включают только в настройках телефона
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            },
            onSkip = {
                answered()
                brewing.start()
            },
        )
    }
}

@Composable
internal fun brewing(): Brewing = (LocalContext.current.applicationContext as ChaiApplication).brewing

/** Начать чай. [fromShelf]: с круглой кнопки, тогда «назад» с таймера ведёт на карточку чая. */
internal suspend fun openBrew(id: Long, brewing: Brewing, nav: NavHostController, snack: SnackController, resources: Resources, fromShelf: Boolean = false) {
    when (val opening = brewing.open(id)) {
        BrewOpening.Ready -> {
            if (fromShelf) nav.navigate("card/$id")
            nav.toTimer()
        }
        BrewOpening.NoInfusions -> snack.show(resources.getString(R.string.brew_no_infusions), resources.getString(R.string.brew_fill_in)) { nav.open("form?tea=$id") }
        is BrewOpening.Busy -> busy(opening, nav, snack, resources)
    }
}

/** Уже заваривают другое: молча заменять нельзя. */
private fun busy(opening: BrewOpening.Busy, nav: NavHostController, snack: SnackController, resources: Resources) {
    snack.show(
        resources.getString(if (opening.running) R.string.brew_busy_running else R.string.brew_busy, opening.teaName),
        resources.getString(R.string.to_timer),
    ) { nav.toTimer() }
}

/** «Заварить так же». */
internal suspend fun repeatBrew(brewId: Long, brewing: Brewing, nav: NavHostController, snack: SnackController, resources: Resources) {
    when (val opening = brewing.again(brewId)) {
        BrewOpening.Ready -> nav.toTimer()
        BrewOpening.NoInfusions -> snack.show(resources.getString(R.string.brew_no_infusions))
        is BrewOpening.Busy -> busy(opening, nav, snack, resources)
    }
}

/** Чаепитие записано: в дневник, а если чай кончается, то с напоминанием. */
internal fun NavHostController.brewSaved(full: TeaFull, rated: Boolean, snack: SnackController, resources: Resources) {
    toHome(Tab.Diary)
    if (full.isLow && full.tea.status != TeaStatus.Gone) {
        snack.show(resources.lowText(full), resources.getString(R.string.pack_new)) { open("card/${full.tea.id}?pack=1") }
    } else {
        snack.show(resources.getString(if (rated) R.string.brew_saved else R.string.brew_saved_unrated))
    }
}

/** «Лун Цзин»: осталось на 3 заварки. */
private fun Resources.lowText(full: TeaFull): String {
    val brews = full.brewsLeft ?: 0
    return when {
        full.left <= 0 -> getString(R.string.low_none, full.tea.name)
        brews < 1 -> getString(R.string.low_not_enough, full.tea.name)
        else -> getQuantityString(R.plurals.low_brews, brews, full.tea.name, brews)
    }
}
