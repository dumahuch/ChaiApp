package app.chaiapp

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.chaiapp.core.data.Brew
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.ui.Dishes
import app.chaiapp.core.ui.LocalDishes
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SnackController
import app.chaiapp.core.ui.SnackHost
import app.chaiapp.core.ui.fog
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.secondsText
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiRoute
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ai.ConnectRoute
import app.chaiapp.feature.ai.GateHost
import app.chaiapp.feature.ask.AskRoute
import app.chaiapp.feature.ask.LostRoute
import app.chaiapp.feature.brew.BrewNote
import app.chaiapp.feature.brew.Brewing
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.brew.TimerRoute
import app.chaiapp.feature.brew.brewing
import app.chaiapp.feature.card.CardRoute
import app.chaiapp.feature.diary.HistoryRoute
import app.chaiapp.feature.diary.LogRoute
import app.chaiapp.feature.diary.ProfileRoute
import app.chaiapp.feature.form.FormRoute
import app.chaiapp.feature.home.HomeRoute
import app.chaiapp.feature.home.Tab
import app.chaiapp.feature.probe.ProbeScreen
import app.chaiapp.feature.rate.RateRoute
import app.chaiapp.feature.settings.BackupRoute
import app.chaiapp.feature.settings.SettingsRoute
import app.chaiapp.feature.stand.StandRoute
import app.chaiapp.feature.tour.HelloRoute
import app.chaiapp.feature.tour.TourRoute
import app.chaiapp.feature.update.UpdateSheet
import app.chaiapp.feature.update.Updater
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.feature.vessel.VesselRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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
    CompositionLocalProvider(LocalSnack provides snack, LocalPets provides (pets ?: false), LocalDishes provides rememberDishes()) {
        VesselNotes(nav, snack)
        app.updates?.let { UpdateHost(it, atHome = route == HOME) }
        SharedLink(nav, shared, onSharedOpened)
        val moves = rememberMoves()
        Box(Modifier.fillMaxSize().fog().calmWhileMoving(nav)) {
            NavHost(
                nav,
                HOME,
                enterTransition = { moves.enter },
                exitTransition = { moves.exit },
                popEnterTransition = { moves.popEnter },
                popExitTransition = { moves.popExit },
                predictivePopEnterTransition = { moves.underFinger },
                predictivePopExitTransition = { edge -> moves.followFinger(edge) },
            ) {
                composable(HOME) { HomeRoute(nav, it.savedStateHandle) }
                composable(CARD, arguments = listOf(navArgument("pack") { nullable = true })) { CardRoute(nav, addPack = it.arguments?.getString("pack") != null) }
                composable(TIMER) { TimerRoute(nav) }
                composable(RATE, arguments = listOf(navArgument("brew") { nullable = true })) { RateRoute(nav) }
                composable(HISTORY, arguments = listOf(navArgument("day") { nullable = true })) { HistoryRoute(nav, it.arguments?.getString("day")?.toLongOrNull()) }
                composable(PROFILE) { ProfileRoute(nav) }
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
                    arguments = listOf(navArgument("tea") { nullable = true }, navArgument("draft") { nullable = true }, navArgument("link") { nullable = true }, navArgument("vessel") { nullable = true }),
                ) { FormRoute(nav, it.savedStateHandle) }
                composable(VESSEL, arguments = listOf("id", "kind", "tea", "form").map { name -> navArgument(name) { nullable = true } }) { VesselRoute(nav) }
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

/** Шторка обновления. Сама выезжает один раз на версию и только на полке: чай и формы не перебивает. */
@Composable
private fun UpdateHost(updates: Updater, atHome: Boolean) {
    val state by updates.state.collectAsStateWithLifecycle()
    val open by updates.open.collectAsStateWithLifecycle()
    val offered by updates.offeredVersion.collectAsStateWithLifecycle()
    val found = state.found
    LaunchedEffect(found?.version, offered, atHome) {
        if (atHome && found != null && found.version != offered) updates.show()
    }
    SheetHost(open && found != null, updates::close) { UpdateSheet(state, updates::download, updates::install, updates::close) }
}

/** Своя посуда для имён и рисунков на всех экранах. */
@Composable
private fun rememberDishes(): Dishes {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val all by remember { app.repository.vessels }.collectAsStateWithLifecycle(null)
    val drawing by remember { app.ai.drawing.map { it.filterIsInstance<AiTarget.Vessel>().map { target -> target.id }.toSet() } }.collectAsStateWithLifecycle(emptySet())
    return remember(all, drawing) { Dishes(all.orEmpty(), all == null, drawing, app.repository.photos::file) }
}

/** Рисунок посуды закончился, когда её экран уже закрыт. */
@Composable
private fun VesselNotes(nav: NavHostController, snack: SnackController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val resources = LocalResources.current
    LaunchedEffect(resources) {
        app.ai.drawn.collect { drawn ->
            val target = drawn.target as? AiTarget.Vessel ?: return@collect
            if (nav.currentDestination?.route == VESSEL) return@collect
            val vessel = app.repository.vessel(target.id)?.takeIf { !it.gone } ?: return@collect
            snack.show(resources.getString(if (drawn.photo != null) R.string.vessel_art_ready else R.string.vessel_art_lost, vessel.name))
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
    isLowWindow() -> ChaiSize.snackLow
    route == TIMER || route == RATE || route == HELLO -> ChaiSize.snackTwo
    else -> ChaiSize.snack
}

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
