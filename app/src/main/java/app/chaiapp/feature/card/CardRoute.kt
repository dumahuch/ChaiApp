package app.chaiapp.feature.card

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.grams
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ask.openPage
import app.chaiapp.feature.brew.brewing
import app.chaiapp.feature.brew.openBrew
import app.chaiapp.feature.brew.sessionText
import app.chaiapp.feature.diary.RecordSheet
import app.chaiapp.open
import app.chaiapp.rememberNow
import kotlinx.coroutines.launch

@Composable
internal fun CardRoute(nav: NavHostController, addPack: Boolean, model: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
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
            onOwnVessel = model::setOwnVessel,
            onNoTime = { nav.open("form?tea=${full.tea.id}&vessel=${it.id}") },
            onNewVessel = { nav.open("vessel?kind=${it.name}&tea=${full.tea.id}") },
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
