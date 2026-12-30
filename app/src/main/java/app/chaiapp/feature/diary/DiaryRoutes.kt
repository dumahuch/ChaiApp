package app.chaiapp.feature.diary

import android.content.res.Resources
import androidx.compose.foundation.background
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
import app.chaiapp.core.tea.grams
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SnackController
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.brew.brewing
import app.chaiapp.feature.brew.repeatBrew
import app.chaiapp.feature.card.CardViewModel
import app.chaiapp.open
import app.chaiapp.rememberNow
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun HistoryRoute(nav: NavHostController, day: Long?) {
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
internal fun LogRoute(nav: NavHostController, model: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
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

/** Запись дневника поверх экрана, с которого её открыли. [record] null: ничего не открыто. */
@Composable
internal fun RecordSheet(record: BrewFull?, now: Long, fromTea: Boolean, nav: NavHostController, onClose: () -> Unit) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val resources = LocalResources.current
    // Живёт дольше самой шторки: она закрывается раньше, чем таймер успеет открыться
    val scope = rememberCoroutineScope()
    SheetHost(record, onClose) { full ->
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
