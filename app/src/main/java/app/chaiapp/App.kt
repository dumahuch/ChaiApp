package app.chaiapp

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SnackController
import app.chaiapp.core.ui.SnackHost
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.card.CardActions
import app.chaiapp.feature.card.CardScreen
import app.chaiapp.feature.card.CardViewModel
import app.chaiapp.feature.form.FormActions
import app.chaiapp.feature.form.FormResult
import app.chaiapp.feature.form.FormScreen
import app.chaiapp.feature.form.FormViewModel
import app.chaiapp.feature.form.LeaveSheet
import app.chaiapp.feature.home.HomeScreen
import app.chaiapp.feature.home.HomeViewModel
import app.chaiapp.feature.home.ShelfActions
import app.chaiapp.feature.probe.ProbeScreen
import app.chaiapp.feature.stand.Samples
import app.chaiapp.feature.stand.StandScreen
import kotlinx.coroutines.launch

private const val HOME = "home"
private const val CARD = "card/{id}"
private const val FORM = "form?tea={tea}&draft={draft}"
private const val STAND = "stand"
private const val PROBE = "probe"

/** Второе касание, пока экран уже меняется, ничего не открывает. */
private fun NavHostController.open(route: String) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false) navigate(route)
}

private fun NavHostController.close() {
    if (previousBackStackEntry != null) popBackStack()
}

@Composable
fun ChaiApp() {
    val nav = rememberNavController()
    val snack = remember { SnackController() }
    CompositionLocalProvider(LocalSnack provides snack) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                nav,
                HOME,
                enterTransition = { fadeIn(tween(MOVE_MS)) },
                exitTransition = { fadeOut(tween(MOVE_MS)) },
            ) {
                composable(HOME) { HomeRoute(nav) }
                composable(CARD) { CardRoute(nav) }
                composable(
                    FORM,
                    arguments = listOf(navArgument("tea") { nullable = true }, navArgument("draft") { nullable = true }),
                ) { FormRoute(nav) }
                if (BuildConfig.DEBUG) {
                    composable(STAND) { StandRoute(nav) }
                    composable(PROBE) { ProbeScreen(onBack = { nav.close() }) }
                }
            }
            SnackHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = SNACK_ABOVE))
        }
    }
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
private fun HomeRoute(nav: NavHostController, model: HomeViewModel = viewModel(factory = HomeViewModel.Factory)) {
    val ui by model.shelf.collectAsStateWithLifecycle()
    HomeScreen(
        ui, model.typed, model.repository.photos::file, rememberNow(),
        ShelfActions(
            onAdd = { nav.open("form") },
            onTea = { nav.open("card/$it") },
            onDraft = { nav.open("form?draft=$it") },
            onFilter = model::setFilter,
            onQuery = model::setQuery,
            onSort = model::setSort,
            onStand = if (BuildConfig.DEBUG) ({ nav.open(STAND) }) else null,
        ),
    )
}

@Composable
private fun CardRoute(nav: NavHostController, model: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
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
    CardScreen(
        full, ui.currency, model::photo, rememberNow(),
        CardActions(
            onBrew = { snack.show(resources.getString(R.string.timer_later)) },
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
        ),
    )
}

@Composable
private fun FormRoute(nav: NavHostController, model: FormViewModel = viewModel(factory = FormViewModel.Factory)) {
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val currency by model.currency.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        target?.takeIf { taken }?.let { model.importPhoto(it.toUriSafe()) }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::importPhoto) }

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
    val noCamera = stringResource(R.string.camera_missing)
    FormScreen(
        form, currency, model::photo, model.importing, model.jumpTo, { model.jumpTo = null },
        FormActions(
            onValue = model::setValue,
            onLeave = model::leave,
            onType = model::setType,
            onRinses = model::stepRinses,
            onCamera = {
                val uri = model.cameraTarget()
                target = uri.toString()
                try {
                    camera.launch(uri)
                } catch (_: ActivityNotFoundException) {
                    snack.show(noCamera)
                }
            },
            onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemovePhoto = model::removePhoto,
            onSave = model::save,
            onCancel = leave,
        ),
    )
    if (leaving) {
        ChaiSheet({ leaving = false }) {
            LeaveSheet(form.isEdit, onStay = { leaving = false }, onKeep = model::keepDraft, onDrop = model::discard)
        }
    }
}

private fun String.toUriSafe() = toUri()

@Composable
private fun StandRoute(nav: NavHostController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val done = stringResource(R.string.stand_done)
    fun replace(teas: List<TeaFull>) {
        app.background.launch { app.repository.replaceAll(teas, emptyList()) }
        nav.close()
        snack.show(done)
    }
    StandScreen(
        onFill = { replace(Samples.teas(System.currentTimeMillis())) },
        onMany = { replace(Samples.many(System.currentTimeMillis())) },
        onClear = { replace(emptyList()) },
        onProbes = { nav.open(PROBE) },
    )
}

private const val MOVE_MS = 250
private val SNACK_ABOVE = 120.dp
