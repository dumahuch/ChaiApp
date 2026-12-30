package app.chaiapp.feature.tour

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.HELLO
import app.chaiapp.R
import app.chaiapp.TOUR
import app.chaiapp.close
import app.chaiapp.core.ui.LocalSnack
import kotlinx.coroutines.launch

@Composable
internal fun HelloRoute(nav: NavHostController) {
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
internal fun TourRoute(nav: NavHostController, chapter: String?, first: Boolean) {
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
