package app.chaiapp.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.PROFILE
import app.chaiapp.SETTINGS
import app.chaiapp.TAB
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.GateHost
import app.chaiapp.feature.ask.AddSheet
import app.chaiapp.feature.brew.brewing
import app.chaiapp.feature.brew.openBrew
import app.chaiapp.feature.brew.sessionText
import app.chaiapp.feature.diary.RecordSheet
import app.chaiapp.open
import app.chaiapp.rememberNow
import app.chaiapp.toTimer
import kotlinx.coroutines.launch

@Composable
internal fun HomeRoute(nav: NavHostController, entry: SavedStateHandle, model: HomeViewModel = viewModel(factory = HomeViewModel.Factory)) {
    val ui by model.shelf.collectAsStateWithLifecycle()
    val brews by model.brews.collectAsStateWithLifecycle()
    val toad by model.toad.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var side by rememberSaveable { mutableStateOf(ShelfSide.Teas) }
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
            onProfile = { nav.open(PROFILE) },
            onSettings = { nav.open(SETTINGS) },
            onVessel = { nav.open("vessel?id=$it") },
            onNewVessel = { nav.open("vessel?kind=${it.name}") },
        ),
        tab = Tab.valueOf(tab),
        onTab = { entry[TAB] = it.name },
        brews = brews,
        clock = session?.takeIf { it.started }?.let { { sessionText(it, brewing.clock::elapsed) } },
        toad = toad,
        side = side,
        onSide = { side = it },
    )
    RecordSheet(brews?.firstOrNull { it.brew.id == open }, now, fromTea = false, nav) { open = null }
    SheetHost(adding, { adding = false }) {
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
    GateHost(gate, nav, { gate = null }, onManual = { nav.open("form") }, toPhoto = true)
}
