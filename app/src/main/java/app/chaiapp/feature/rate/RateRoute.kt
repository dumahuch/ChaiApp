package app.chaiapp.feature.rate

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import app.chaiapp.R
import app.chaiapp.RATE
import app.chaiapp.TIMER
import app.chaiapp.close
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.feature.brew.brewSaved
import app.chaiapp.feature.brew.brewing

@Composable
internal fun RateRoute(nav: NavHostController, model: RateViewModel = viewModel(factory = RateViewModel.Factory)) {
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
