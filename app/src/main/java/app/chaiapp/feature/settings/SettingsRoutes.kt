package app.chaiapp.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.BACKUP
import app.chaiapp.BuildConfig
import app.chaiapp.ChaiApp
import app.chaiapp.ChaiApplication
import app.chaiapp.R
import app.chaiapp.STAND
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.feature.ai.rememberAi
import app.chaiapp.feature.ask.openPage
import app.chaiapp.feature.brew.PreviewPlayer
import app.chaiapp.feature.diary.dateText
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.open
import app.chaiapp.rememberNow
import kotlinx.coroutines.launch

private const val BACKUP_TYPE = "application/zip"
private const val GITHUB_URL = "https://github.com/dumahuch/ChaiApp"

@Composable
internal fun SettingsRoute(nav: NavHostController) {
    val context = LocalContext.current
    val app = context.applicationContext as ChaiApplication
    val prefs by remember { app.repository.prefs }.collectAsStateWithLifecycle(null)
    val snack = LocalSnack.current
    val resources = LocalResources.current
    val now = rememberNow()
    // Проба звука одна: новая обрывает прежнюю, уход с экрана тоже
    val player = remember { PreviewPlayer(context.applicationContext) }
    DisposableEffect(player) { onDispose { player.stop() } }
    // Какой значок стоит, знает только сам Android
    val icons = remember { AppIconSwitch(context.applicationContext) }
    var icon by remember { mutableStateOf(icons.current()) }
    var language by remember { mutableStateOf(AppLanguageSwitch.current(context)) }
    val update = app.updates?.let { it.state.collectAsStateWithLifecycle().value }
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
            countHistoryBefore = { app.repository.countBrewsBefore(it) },
            countHistory = { app.repository.countBrews() },
            onHistoryKeep = { save { setHistoryKeep(it) } },
            onClearHistory = {
                app.background.launch {
                    app.repository.clearHistory()
                    snack.show(resources.getString(R.string.history_cleared))
                }
            },
            onEmptyHistory = { snack.show(resources.getString(R.string.history_already_empty)) },
            onCurrency = { save { setCurrency(it) } },
            onPets = { save { setPets(it) } },
            onExplain = { chapter -> nav.open(if (chapter == null) "tour" else "tour?chapter=${chapter.name}") },
            onIcon = {
                icons.set(it)
                icon = it
            },
            onLanguage = {
                language = it
                AppLanguageSwitch.set(context, it)
            },
            onGithub = { context.openPage(GITHUB_URL) },
            onAi = { nav.open("ai") },
            onUpdate = { app.updates?.tap() },
            onStand = if (BuildConfig.DEBUG) ({ nav.open(STAND) }) else null,
        ),
        icon,
        rememberAi(),
        update,
        BuildConfig.VERSION_NAME,
        language,
    )
}

@Composable
internal fun BackupRoute(nav: NavHostController, model: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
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
