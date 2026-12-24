package app.chaiapp.feature.tour

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.DockPair
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.paper

/** Один вопрос перед показом. Отказ окончательный: сам он больше не появится. */
@Composable
fun TourOffer(onShow: () -> Unit, onSkip: () -> Unit) {
    BackHandler(onBack = onSkip)
    // В невысоком окне или при крупном шрифте кот меньше: иначе вопрос уезжает под кнопки
    val density = LocalDensity.current
    val tall = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } / density.fontScale
    val cat = if (tall < 520.dp) 160.dp else 280.dp
    Box(Modifier.fillMaxSize().paper()) {
        DockScreen(dock = {
            DockPair(
                second = { ChaiButton(stringResource(R.string.tour_hello_no), onSkip, kind = ChaiButtonKind.Text) },
                secondFirst = false,
            ) { ChaiButton(stringResource(R.string.tour_hello_yes), onShow, it) }
        }) { bottom ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = ChaiSize.contentMax)
                    .padding(start = ChaiSpace.s5, end = ChaiSpace.s5, top = ChaiSpace.s8, bottom = bottom),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3, Alignment.CenterVertically),
            ) {
                Pet(R.drawable.pet_cat, cat, stringResource(R.string.cat_shelf), Modifier.heightIn(max = 320.dp), live = R.raw.cat_live)
                Text(
                    stringResource(R.string.tour_hello),
                    style = ChaiType.title, color = ChaiColors.ink, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                val count = TourChapter.entries.size
                Text(
                    pluralStringResource(R.plurals.tour_hello_text, count, count),
                    style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
