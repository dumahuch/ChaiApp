package app.chaiapp.feature.tour

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.Scene
import app.chaiapp.core.ui.ScenePet
import app.chaiapp.core.ui.SceneScreen

/** Один вопрос перед показом. Отказ окончательный: сам он больше не появится. */
@Composable
fun TourOffer(onShow: () -> Unit, onSkip: () -> Unit) {
    BackHandler(onBack = onSkip)
    SceneScreen(Dock(DockAction(stringResource(R.string.tour_hello_yes), onShow), listOf(DockAction(stringResource(R.string.tour_hello_no), onSkip)))) {
        val count = TourChapter.entries.size
        Scene(
            stringResource(R.string.tour_hello), pluralStringResource(R.plurals.tour_hello_text, count, count),
            picture = { ScenePet(R.drawable.pet_cat, stringResource(R.string.cat_shelf), R.raw.cat_live) },
        )
    }
}
