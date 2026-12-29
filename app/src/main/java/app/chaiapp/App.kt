package app.chaiapp

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.tea.brewsLeft
import app.chaiapp.core.tea.isLow
import app.chaiapp.core.tea.left
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SnackController
import app.chaiapp.core.ui.SnackHost
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.secondsText
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.ask.AddSheet
import app.chaiapp.feature.ask.ErrorFix
import app.chaiapp.feature.ask.ErrorScreen
import app.chaiapp.feature.ask.WaitScreen
import app.chaiapp.feature.brew.BrewNote
import app.chaiapp.feature.brew.BrewOpening
import app.chaiapp.feature.brew.BrewSession
import app.chaiapp.feature.brew.FinishSheet
import app.chaiapp.feature.brew.Brewing
import app.chaiapp.feature.brew.PreviewPlayer
import app.chaiapp.feature.brew.RingSheet
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.brew.TimerActions
import app.chaiapp.feature.brew.TimerScreen
import app.chaiapp.feature.brew.sessionText
import app.chaiapp.feature.card.CardActions
import app.chaiapp.feature.card.CardScreen
import app.chaiapp.feature.card.CardViewModel
import app.chaiapp.feature.diary.BrewActions
import app.chaiapp.feature.diary.BrewSheet
import app.chaiapp.feature.diary.HistoryScreen
import app.chaiapp.feature.diary.LogScreen
import app.chaiapp.feature.diary.dateText
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormActions
import app.chaiapp.feature.form.FormAi
import app.chaiapp.feature.form.FormResult
import app.chaiapp.feature.form.FormScreen
import app.chaiapp.feature.form.FormViewModel
import app.chaiapp.feature.form.LeaveSheet
import app.chaiapp.feature.home.HomeScreen
import app.chaiapp.feature.home.HomeViewModel
import app.chaiapp.feature.home.ShelfActions
import app.chaiapp.feature.home.Tab
import app.chaiapp.feature.probe.ProbeScreen
import app.chaiapp.feature.rate.RateActions
import app.chaiapp.feature.rate.RateScreen
import app.chaiapp.feature.rate.RateViewModel
import app.chaiapp.feature.settings.AppIconSwitch
import app.chaiapp.feature.settings.BackupActions
import app.chaiapp.feature.settings.BackupEvent
import app.chaiapp.feature.settings.BackupScreen
import app.chaiapp.feature.settings.BackupViewModel
import app.chaiapp.feature.settings.SettingsActions
import app.chaiapp.feature.settings.SettingsScreen
import app.chaiapp.feature.stand.ControlRun
import app.chaiapp.feature.stand.Samples
import app.chaiapp.feature.stand.StandScreen
import app.chaiapp.feature.tour.TourChapter
import app.chaiapp.feature.tour.TourEnd
import app.chaiapp.feature.tour.TourOffer
import app.chaiapp.feature.tour.TourScreen
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOME = "home"
private const val CARD = "card/{id}?pack={pack}"
private const val FORM = "form?tea={tea}&draft={draft}"
private const val TIMER = "timer"
private const val RATE = "rate?brew={brew}"
private const val STAND = "stand"
private const val PROBE = "probe"
private const val HISTORY = "history?day={day}"
private const val LOG = "log/{id}"
private const val SETTINGS = "settings"
private const val BACKUP = "backup"
private const val HELLO = "hello"
private const val TOUR = "tour?chapter={chapter}&first={first}"
private const val BACKUP_TYPE = "application/zip"

/** Второе касание, пока экран уже меняется, ничего не открывает. */
internal fun NavHostController.open(route: String) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false) navigate(route)
}

internal fun NavHostController.close() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Таймер в стопке экранов один: «назад» с него ведёт туда, где человек был до чая. */
private fun NavHostController.toTimer() {
    if (currentDestination?.route == TIMER) return
    navigate(TIMER) {
        popUpTo(TIMER) { inclusive = true }
        launchSingleTop = true
    }
}

/** На главный экран, сразу на нужную вкладку. */
private fun NavHostController.toHome(tab: Tab) {
    popBackStack(HOME, inclusive = false)
    getBackStackEntry(HOME).savedStateHandle[TAB] = tab.name
}

/** [openTimer]: приложение открыли с уведомления таймера. */
@Composable
fun ChaiApp(openTimer: Boolean, onTimerOpened: () -> Unit, shared: String? = null, onSharedOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val snack = remember { SnackController() }
    val brewing = brewing()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(openTimer) {
        if (openTimer) {
            brewing.ready.first { it }
            if (brewing.session.value?.started == true && nav.currentDestination?.route != RATE) nav.toTimer()
            onTimerOpened()
        }
    }
    BrewNotes(brewing, nav, snack)
    FirstRun(nav, route, openTimer || shared != null)
    val app = LocalContext.current.applicationContext as ChaiApplication
    // Пока настройки не прочитаны, питомцев нет: выключенные не должны мелькать при запуске
    val pets by remember { app.repository.prefs.map { it.pets } }.collectAsStateWithLifecycle(null)
    CompositionLocalProvider(LocalSnack provides snack, LocalPets provides (pets ?: false)) {
        SharedLink(nav, shared, onSharedOpened)
        Box(Modifier.fillMaxSize()) {
            NavHost(
                nav,
                HOME,
                enterTransition = { fadeIn(tween(MOVE_MS)) },
                exitTransition = { fadeOut(tween(MOVE_MS)) },
            ) {
                composable(HOME) { HomeRoute(nav, it.savedStateHandle) }
                composable(CARD, arguments = listOf(navArgument("pack") { nullable = true })) { CardRoute(nav, addPack = it.arguments?.getString("pack") != null) }
                composable(TIMER) { TimerRoute(nav) }
                composable(RATE, arguments = listOf(navArgument("brew") { nullable = true })) { RateRoute(nav) }
                composable(HISTORY, arguments = listOf(navArgument("day") { nullable = true })) { HistoryRoute(nav, it.arguments?.getString("day")?.toLongOrNull()) }
                composable(LOG) { LogRoute(nav) }
                composable(SETTINGS) { SettingsRoute(nav) }
                composable(BACKUP) { BackupRoute(nav) }
                composable(HELLO) { HelloRoute(nav) }
                composable(
                    TOUR,
                    arguments = listOf(navArgument("chapter") { nullable = true }, navArgument("first") { nullable = true }),
                ) { TourRoute(nav, it.arguments?.getString("chapter"), first = it.arguments?.getString("first") != null) }
                composable(
                    FORM,
                    arguments = listOf(navArgument("tea") { nullable = true }, navArgument("draft") { nullable = true }, navArgument("link") { nullable = true }),
                ) { FormRoute(nav) }
                composable(AI, arguments = listOf(navArgument("topup") { nullable = true })) { AiRoute(nav, topUp = it.arguments?.getString("topup") != null) }
                composable(
                    CONNECT,
                    arguments = listOf(navArgument("only") { nullable = true }, navArgument("after") { nullable = true }, navArgument("link") { nullable = true }),
                ) { ConnectRoute(nav, toPhoto = it.arguments?.getString("after") == "photo", link = it.arguments?.getString("link").orEmpty()) }
                composable(
                    ASK,
                    arguments = listOf(navArgument("draft") { nullable = true }, navArgument("link") { nullable = true }, navArgument("camera") { nullable = true }),
                ) { AskRoute(nav, camera = it.arguments?.getString("camera") != null) }
                composable(LOST, arguments = listOf(navArgument("draft") { nullable = true })) { LostRoute(nav, it.arguments?.getString("draft")?.toLongOrNull()) }
                if (BuildConfig.DEBUG) {
                    composable(STAND) { StandRoute(nav) }
                    composable(PROBE) { ProbeScreen(onBack = { nav.close() }) }
                }
            }
            SnackHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = snackAbove(route)))
        }
    }
}

/** Страницей чая поделились из браузера: новый чай с этой ссылкой, а без ИИ обычная форма. */
@Composable
private fun SharedLink(nav: NavHostController, shared: String?, onOpened: () -> Unit) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val resources = LocalResources.current
    var gate by rememberSaveable { mutableStateOf<AiGate?>(null) }
    var link by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(shared) {
        if (shared == null) return@LaunchedEffect
        // Пока приложение только открывается, идти ещё некуда
        nav.currentBackStackEntryFlow.first()
        if (shared.isEmpty()) {
            snack.show(resources.getString(R.string.share_no_link))
        } else {
            link = shared
            val now = app.ai.gate()
            if (now == AiGate.Open) nav.navigate("ask?link=${Uri.encode(shared)}") else gate = now
        }
        onOpened()
    }
    GateHost(gate, nav, { gate = null }, onManual = { nav.open("form?link=${Uri.encode(link)}") }, toPhoto = true, link = link)
}

/** Сообщение не закрывает кнопки: на таймере и оценке их внизу две. */
@Composable
private fun snackAbove(route: String?): Dp = when {
    isLowWindow() -> 76.dp
    route == TIMER || route == RATE -> 168.dp
    else -> 120.dp
}

@Composable
private fun brewing(): Brewing = (LocalContext.current.applicationContext as ChaiApplication).brewing

/** То, что таймер делает сам: запомнил время, записал забытое чаепитие. */
@Composable
private fun BrewNotes(brewing: Brewing, nav: NavHostController, snack: SnackController) {
    val resources = LocalResources.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(brewing, resources, owner) {
        // Сообщение ждёт, пока приложение снова на экране
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            brewing.notes.collect { note ->
                when (note) {
                    is BrewNote.Remembered -> {
                        val time = resources.secondsText(note.step.seconds)
                        val text = when (note.step.kind) {
                            StepKind.Rinse -> resources.getString(R.string.remembered_rinse, time)
                            StepKind.Rest -> resources.getString(R.string.remembered_rest, time)
                            StepKind.Brew -> resources.getString(R.string.remembered_infusion, note.step.index + 1, time)
                        }
                        snack.show(text, resources.getString(R.string.undo)) {
                            note.undo()
                            snack.show(resources.getString(R.string.time_restored))
                        }
                    }
                    is BrewNote.AutoSaved -> {
                        // Оценку записи из дневника не закрываем, она про другое чаепитие
                        val rating = nav.currentDestination?.route == RATE && nav.currentBackStackEntry?.arguments?.getString("brew") == null
                        if (rating || nav.currentDestination?.route == TIMER) nav.toHome(Tab.Diary)
                        snack.show(resources.getString(R.string.brew_auto_saved, note.teaName))
                    }
                    BrewNote.NoSound -> snack.show(resources.getString(R.string.timer_no_sound))
                }
            }
        }
    }
}

/** Начать чай. [fromShelf]: с круглой кнопки, тогда «назад» с таймера ведёт на карточку чая. */
private suspend fun openBrew(id: Long, brewing: Brewing, nav: NavHostController, snack: SnackController, resources: Resources, fromShelf: Boolean = false) {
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
private suspend fun repeatBrew(brewId: Long, brewing: Brewing, nav: NavHostController, snack: SnackController, resources: Resources) {
    when (val opening = brewing.again(brewId)) {
        BrewOpening.Ready -> nav.toTimer()
        BrewOpening.NoInfusions -> snack.show(resources.getString(R.string.brew_no_infusions))
        is BrewOpening.Busy -> busy(opening, nav, snack, resources)
    }
}

/** Удалить запись с отменой. Экран к этому времени может уже закрыться, поэтому всё идёт мимо него. */
private fun deleteBrew(app: ChaiApplication, brewId: Long, snack: SnackController, resources: Resources) {
    app.background.launch {
        val deleted = app.repository.deleteBrew(brewId) ?: return@launch
        withContext(Dispatchers.Main) {
            val text = if (deleted.returned > 0) {
                val grams = resources.getString(R.string.grams, numberText(deleted.returned, resources.appLocale()))
                resources.getString(R.string.brew_deleted_grams, grams)
            } else {
                resources.getString(R.string.brew_deleted)
            }
            snack.show(text, resources.getString(R.string.undo)) { app.background.launch { app.repository.restoreBrew(deleted) } }
        }
    }
}

/** Запись дневника поверх экрана, с которого её открыли. [full] null: ничего не открыто. */
@Composable
private fun RecordSheet(full: BrewFull?, now: Long, fromTea: Boolean, nav: NavHostController, onClose: () -> Unit) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val resources = LocalResources.current
    // Живёт дольше самой шторки: она закрывается раньше, чем таймер успеет открыться
    val scope = rememberCoroutineScope()
    if (full == null) return
    ChaiSheet(onClose) {
        BrewSheet(
            full, now, fromTea,
            BrewActions(
                onRepeat = {
                    onClose()
                    scope.launch { repeatBrew(full.brew.id, app.brewing, nav, snack, resources) }
                },
                onRate = {
                    onClose()
                    nav.open("rate?brew=${full.brew.id}")
                },
                onOpenTea = {
                    onClose()
                    nav.open("card/${full.tea.id}")
                },
                onDelete = {
                    onClose()
                    deleteBrew(app, full.brew.id, snack, resources)
                },
            ),
        )
    }
}

/** При первом запуске один вопрос: показать ли, как всё устроено. */
@Composable
private fun FirstRun(nav: NavHostController, route: String?, openTimer: Boolean) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val toured by remember { app.repository.prefs.map { it.toured } }.collectAsStateWithLifecycle(null)
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(toured, route) {
        // Пришли по уведомлению таймера: человек здесь не впервые и занят чаем
        if (toured == false && !asked && !openTimer && route == HOME) {
            asked = true
            nav.navigate(HELLO)
        }
    }
}

@Composable
private fun HelloRoute(nav: NavHostController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val answered = { app.background.launch { app.repository.setToured() } }
    TourOffer(
        onShow = {
            answered()
            nav.navigate("tour?first=1") { popUpTo(HELLO) { inclusive = true } }
        },
        onSkip = {
            answered()
            nav.close()
        },
    )
}

/** [chapter]: одна глава из настроек; null: все. [first]: первый запуск. */
@Composable
private fun TourRoute(nav: NavHostController, chapter: String?, first: Boolean) {
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val only = TourChapter.entries.firstOrNull { it.name == chapter }
    TourScreen(only, onEnd = { end ->
        // Касание во время ухода с экрана не должно закрыть ещё и тот, что под ним
        if (nav.currentDestination?.route != TOUR) return@TourScreen
        if (end == TourEnd.BackedOut && first) {
            nav.navigate(HELLO) { popUpTo(TOUR) { inclusive = true } }
            return@TourScreen
        }
        nav.close()
        val message = when {
            end == TourEnd.Finished && first -> R.string.tour_end_first
            end == TourEnd.Finished && only == null -> R.string.tour_end_all
            end == TourEnd.Closed && first -> R.string.tour_end_early
            else -> null
        }
        if (message != null) snack.show(resources.getString(message))
    })
}

@Composable
private fun SettingsRoute(nav: NavHostController) {
    val context = LocalContext.current
    val app = context.applicationContext as ChaiApplication
    val prefs by remember { app.repository.prefs }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    // Проба звука одна: новая обрывает прежнюю, уход с экрана тоже
    val player = remember { PreviewPlayer(context.applicationContext) }
    DisposableEffect(player) { onDispose { player.stop() } }
    // Какой значок стоит, знает только сам Android
    val icons = remember { AppIconSwitch(context.applicationContext) }
    var icon by remember { mutableStateOf(icons.current()) }
    val shown = prefs ?: return
    fun save(change: suspend TeaRepository.() -> Unit) {
        app.background.launch { app.repository.change() }
    }
    SettingsScreen(
        shown,
        shown.copiedAt?.let { dateText(dayOf(it), dayOf(now)) },
        SettingsActions(
            onSound = {
                player.play(it, shown.silent)
                save { setSound(it) }
            },
            onSilent = { save { setSilent(it) } },
            onBackup = { nav.open(BACKUP) },
            onHistory = { nav.open("history") },
            onCurrency = { save { setCurrency(it) } },
            onPets = { save { setPets(it) } },
            onExplain = { chapter -> nav.open(if (chapter == null) "tour" else "tour?chapter=${chapter.name}") },
            onIcon = {
                icons.set(it)
                icon = it
            },
            onAi = { nav.open("ai") },
            onStand = if (BuildConfig.DEBUG) ({ nav.open(STAND) }) else null,
        ),
        icon,
        rememberAi(),
    )
}

@Composable
private fun BackupRoute(nav: NavHostController, model: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val state by model.state.collectAsStateWithLifecycle()
    val prefs by remember { app.repository.prefs }.collectAsStateWithLifecycle(null)
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val now = rememberNow()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { uri -> uri?.let(model::export) }
    // Диски называют тип файла по-разному, поэтому показываем всё: лишнее отсеет проверка
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::pick) }
    LaunchedEffect(model, resources) {
        model.done.collect { event ->
            when (event) {
                BackupEvent.Saved -> snack.show(resources.getString(R.string.backup_saved))
                BackupEvent.Restored -> snack.show(resources.getString(R.string.restored))
                BackupEvent.RestoredWithUndo -> snack.show(resources.getString(R.string.restored), resources.getString(R.string.undo)) { model.undo() }
                BackupEvent.Undone -> snack.show(resources.getString(R.string.restore_undone))
            }
        }
    }
    val shown = prefs ?: return
    BackupScreen(
        state, shown.copiedAt, shown.copiedBytes, now,
        BackupActions(
            onSave = { create.launch("ChaiApp-${dayOf(System.currentTimeMillis())}.zip") },
            onRestore = {
                model.dismiss()
                open.launch(arrayOf("*/*"))
            },
            onPrevious = model::previous,
            onConfirm = model::confirm,
            onDismiss = model::dismiss,
        ),
    )
}

@Composable
private fun HistoryRoute(nav: NavHostController, day: Long?) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val brews by remember { app.repository.diary }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    var selected by rememberSaveable { mutableStateOf(day?.let(LocalDate::ofEpochDay)) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(selected ?: dayOf(now))) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val shown = brews ?: return
    HistoryScreen(
        shown, month, selected, now, app.repository.photos::file,
        onMonth = {
            month = it
            selected = null
        },
        onDay = { selected = it },
        onOpen = { open = it },
        onRate = { nav.open("rate?brew=$it") },
    )
    RecordSheet(shown.firstOrNull { it.brew.id == open }, now, fromTea = false, nav) { open = null }
}

/** Все чаепития одного чая. */
@Composable
private fun LogRoute(nav: NavHostController, model: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
    val ui by model.ui.collectAsStateWithLifecycle()
    var tasty by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    // Удалили последнюю запись: списка больше нет, возвращаемся на карточку
    LaunchedEffect(ui.loading, ui.brews.isEmpty()) {
        if (!ui.loading && ui.brews.isEmpty()) nav.close()
    }
    val full = ui.full ?: return
    val now = rememberNow()
    LogScreen(full.tea, ui.brews, tasty, now, { tasty = it }, { open = it }, { nav.open("rate?brew=$it") })
    RecordSheet(ui.brews.firstOrNull { it.id == open }?.let { BrewFull(it, full.tea) }, now, fromTea = true, nav) { open = null }
}

/** «Сегодня» и «вчера» считаются заново, когда человек вернулся в приложение. */
@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        onPauseOrDispose { }
    }
    return now
}

@Composable
private fun HomeRoute(nav: NavHostController, entry: SavedStateHandle, model: HomeViewModel = viewModel(factory = HomeViewModel.Factory)) {
    val ui by model.shelf.collectAsStateWithLifecycle()
    val brews by model.brews.collectAsStateWithLifecycle()
    val toad by model.toad.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val now = rememberNow()
    val tab by entry.getStateFlow(TAB, Tab.Teas.name).collectAsStateWithLifecycle()
    val brewing = brewing()
    val session by brewing.session.collectAsStateWithLifecycle()
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext as ChaiApplication
    var adding by rememberSaveable { mutableStateOf(false) }
    var gate by rememberSaveable { mutableStateOf<AiGate?>(null) }
    HomeScreen(
        ui, model.typed, model.repository.photos::file, now,
        ShelfActions(
            onAdd = { adding = true },
            onTea = { nav.open("card/$it") },
            onDraft = { id ->
                val draft = ui.drafts.firstOrNull { it.id == id }
                nav.open(
                    when {
                        draft?.broken == true -> "lost?draft=$id"
                        draft?.asking == true -> "ask?draft=$id"
                        else -> "form?draft=$id"
                    },
                )
            },
            onFilter = model::setFilter,
            onQuery = model::setQuery,
            onSort = model::setSort,
            onBrew = { scope.launch { openBrew(it, brewing, nav, snack, resources, fromShelf = true) } },
            onTimer = { nav.toTimer() },
            onEntry = { open = it },
            onRate = { nav.open("rate?brew=$it") },
            onHistory = { day -> nav.open(if (day == null) "history" else "history?day=${day.toEpochDay()}") },
            onSettings = { nav.open(SETTINGS) },
        ),
        tab = Tab.valueOf(tab),
        onTab = { entry[TAB] = it.name },
        brews = brews,
        clock = session?.takeIf { it.started }?.let { { sessionText(it, brewing.clock::elapsed) } },
        toad = toad,
    )
    RecordSheet(brews?.firstOrNull { it.brew.id == open }, now, fromTea = false, nav) { open = null }
    if (adding) {
        ChaiSheet({ adding = false }) {
            AddSheet(
                onPhoto = {
                    adding = false
                    scope.launch { app.ai.gate().let { if (it == AiGate.Open) nav.open("ask") else gate = it } }
                },
                onManual = {
                    adding = false
                    nav.open("form")
                },
            )
        }
    }
    GateHost(gate, nav, { gate = null }, onManual = { nav.open("form") }, toPhoto = true)
}

@Composable
private fun CardRoute(nav: NavHostController, addPack: Boolean, model: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
    val context = LocalContext.current
    val ui by model.ui.collectAsStateWithLifecycle()
    val snack = LocalSnack.current
    val resources = LocalResources.current
    // Удалённая карточка дотаивает с последним содержимым, а не мигает пустотой
    var last by remember { mutableStateOf<TeaFull?>(null) }
    ui.full?.let { last = it }
    var leaving by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.loading, ui.full == null) {
        if (!ui.loading && ui.full == null && !leaving) nav.close()
    }
    val full = last ?: return
    val undo = resources.getString(R.string.undo)
    val brewing = brewing()
    val session by brewing.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val shops by model.shops.collectAsStateWithLifecycle()
    val app = context.applicationContext as ChaiApplication
    val painting by app.ai.drawing.collectAsStateWithLifecycle()
    CardScreen(
        full, ui.currency, model::photo, now,
        CardActions(
            onBrew = { scope.launch { openBrew(full.tea.id, brewing, nav, snack, resources) } },
            onEdit = { nav.open("form?tea=${full.tea.id}") },
            onVessel = model::setVessel,
            onStepVolume = model::stepVolume,
            onStepGrams = model::stepGrams,
            onVolume = model::setVolume,
            onGrams = model::setGrams,
            onReset = {
                model.resetTweaks { gone ->
                    snack.show(resources.getString(R.string.recipe_back), undo) { model.restoreTweaks(gone) }
                }
            },
            onPack = { pack ->
                val archived = full.tea.status == TeaStatus.Archive
                model.addPack(pack)
                val grams = resources.getString(R.string.grams, numberText(pack.grams, resources.appLocale()))
                snack.show(resources.getString(if (archived) R.string.pack_added_archive else R.string.pack_added, grams))
            },
            onArchive = {
                leaving = true
                model.setStatus(TeaStatus.Archive)
                nav.close()
                snack.show(resources.getString(R.string.archived, full.tea.name), undo) { model.setStatus(TeaStatus.Shelf) }
            },
            onUnarchive = {
                model.setStatus(TeaStatus.Shelf)
                snack.show(resources.getString(R.string.unarchived))
            },
            onDelete = {
                leaving = true
                model.setStatus(TeaStatus.Gone)
                nav.close()
                snack.show(resources.getString(R.string.deleted, full.tea.name))
            },
            onBrewEntry = { open = it },
            onLog = { nav.open("log/${full.tea.id}") },
            onSource = { if (!context.openPage(it)) snack.show(resources.getString(R.string.link_failed)) },
        ),
        clock = session?.takeIf { it.started && it.teaId == full.tea.id }?.let { { sessionText(it, brewing.clock::elapsed) } },
        addPack = addPack,
        brews = ui.brews,
        shops = shops,
        drawing = AiTarget.Card(full.tea.id) in painting,
    )
    RecordSheet(ui.brews.firstOrNull { it.id == open }?.let { BrewFull(it, full.tea) }, now, fromTea = true, nav) { open = null }
}

@Composable
private fun TimerRoute(nav: NavHostController) {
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
    if (finishing && session != null) {
        ChaiSheet({ finishing = false }) {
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
    }
    if (asking) {
        val answered = {
            asking = false
            app.background.launch { app.repository.setRingAsked() }
        }
        ChaiSheet({ asking = false }) {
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
}

@Composable
private fun RateRoute(nav: NavHostController, model: RateViewModel = viewModel(factory = RateViewModel.Factory)) {
    val brewing = brewing()
    val snack = LocalSnack.current
    val resources = LocalResources.current
    LaunchedEffect(model.gone) { if (model.gone) nav.close() }
    val subject = model.subject ?: return
    val isNew = subject.old == null
    if (isNew) {
        DisposableEffect(Unit) {
            brewing.rating = true
            onDispose { brewing.rating = false }
        }
    }
    val brewMore = { nav.navigate(TIMER) { popUpTo(RATE) { inclusive = true } } }
    val saveEdit = {
        // Второе касание во время ухода закрыло бы и экран под этим
        if (nav.currentDestination?.route == RATE) {
            val undo = model.saveEdit()
            nav.close()
            snack.show(resources.getString(R.string.saved), resources.getString(R.string.undo), undo)
        }
    }
    // «Назад» ничего не теряет: новое чаепитие возвращается к таймеру, правка записи сохраняется
    BackHandler(isNew || model.changed) { if (isNew) brewMore() else saveEdit() }
    val record = { withRating: Boolean ->
        model.record(withRating) { full -> nav.brewSaved(full, withRating, snack, resources) }
    }
    RateScreen(
        subject, model.rating, model.note, model.canSave,
        RateActions(
            onRating = model::setStars,
            onNote = model::setText,
            onSave = { if (isNew) record(true) else saveEdit() },
            onLater = { record(false) },
            onBrewMore = brewMore,
        ),
    )
}

/** Чаепитие записано: в дневник, а если чай кончается, то с напоминанием. */
private fun NavHostController.brewSaved(full: TeaFull, rated: Boolean, snack: SnackController, resources: Resources) {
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

@Composable
private fun FormRoute(nav: NavHostController, model: FormViewModel = viewModel(factory = FormViewModel.Factory)) {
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
        WaitScreen(form[Field.Name], pack = false, link = form.sources.isNotEmpty(), cancel)
        return
    }
    if (form.isEdit && waiting is AskState.Failed) {
        BackHandler { model.dismissError() }
        ErrorScreen(
            form[Field.Name], waiting.error,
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
            onVessel = model::setVessel,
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
    if (leaving) {
        ChaiSheet({ leaving = false }) {
            LeaveSheet(form.isEdit, form.fromAi, onStay = { leaving = false }, onKeep = model::keepDraft, onDrop = model::discard)
        }
    }
}

@Composable
private fun StandRoute(nav: NavHostController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val done = stringResource(R.string.stand_done)
    fun replace(teas: List<TeaFull>, brews: List<Pair<Int, Brew>> = emptyList(), toad: Int = 0) {
        app.brewing.drop()
        app.background.launch { app.repository.replaceAll(teas, brews, toad) }
        nav.close()
        snack.show(done)
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    // Прогон живёт в приложении, а не на экране: за каждый запрос уже заплачено
    val control by ControlState.text.collectAsStateWithLifecycle()
    StandScreen(
        control = control?.let { (step, all) -> resources.getString(R.string.stand_control_step, step, all) },
        onControl = {
            app.background.launch {
                if (control != null) return@launch
                val key = withContext(Dispatchers.IO) { KeyVault(app).load(app.ai.service.id) }
                if (key == null || app.ai.gate() != AiGate.Open) {
                    withContext(Dispatchers.Main) { snack.show(resources.getString(R.string.nokey_title)) }
                    return@launch
                }
                try {
                    val report = ControlRun(app.ai, key, app.repository).run { step, all -> ControlState.text.value = step to all }
                    withContext(Dispatchers.Main) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                        runCatching { context.startActivity(Intent.createChooser(send, null)) }
                    }
                } finally {
                    ControlState.text.value = null
                }
            }
        },
        onFill = { System.currentTimeMillis().let { replace(Samples.teas(it), Samples.brews(it), Samples.TOAD) } },
        onMany = { replace(Samples.many(System.currentTimeMillis())) },
        onClear = { replace(emptyList()) },
        onProbes = { nav.open(PROBE) },
    )
}

/** Ход контрольного набора: какой запрос из скольких. */
private object ControlState {
    val text = MutableStateFlow<Pair<Int, Int>?>(null)
}

private const val MOVE_MS = 250
private const val TAB = "tab"
