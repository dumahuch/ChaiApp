package app.chaiapp.feature.tour

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiTour
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.LocalStill
import app.chaiapp.core.ui.LocalTourAnchors
import app.chaiapp.core.ui.LocalTourTurn
import app.chaiapp.core.ui.TourAnchors
import app.chaiapp.core.ui.TourTurn
import kotlinx.coroutines.flow.filter

/** Чем кончился показ: дошли до конца, закрыли крестиком или вернулись назад с первой подсказки. */
enum class TourEnd { Finished, Closed, BackedOut }

/** Объяснение приложения: все главы подряд или одна [only]. Свои данные и идущий таймер не трогает. */
@Composable
fun TourScreen(only: TourChapter?, onEnd: (TourEnd) -> Unit, from: Int = 0) {
    val pets = LocalPets.current
    val steps = remember(only, pets) { tourSteps(pets).filter { only == null || it.chapter == only } }
    var at by rememberSaveable { mutableIntStateOf(from) }
    val index = at.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val chapter = steps.filter { it.chapter == step.chapter }
    val resources = LocalResources.current
    val demo = remember(resources) { TourDemo(resources, System.currentTimeMillis()) }
    val anchors = remember { TourAnchors() }
    val density = LocalDensity.current
    anchors.wanted = step.targets
    anchors.turn = index
    with(density) { anchors.room = ChaiTour.room.toPx() }

    Box(Modifier.fillMaxSize()) {
        // Экран под подсказкой только для глаз: ни касаний, ни чтения вслух
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            CompositionLocalProvider(
                LocalTourAnchors provides anchors,
                LocalTourTurn provides TourTurn(index, step.item),
                LocalStill provides true,
            ) {
                // Соседние подсказки на одном экране не пересобирают его: прокрутка едет, а не прыгает
                key(step.scene.screen) { TourSceneScreen(step.scene, demo) }
            }
        }
        val number = step.chapter.ordinal + 1
        val title = stringResource(step.chapter.title)
        val next = { if (index < steps.lastIndex) at = index + 1 else onEnd(TourEnd.Finished) }
        TourOverlay(
            anchors, step.targets, index,
            TourTip(
                caption = if (only != null) title else stringResource(R.string.tour_chapter_of, number, TourChapter.entries.size, title),
                dot = chapter.indexOf(step),
                dots = chapter.size,
                title = stringResource(step.title),
                text = stringResource(step.text),
                canSkip = only == null && index < steps.lastIndex,
                last = index == steps.lastIndex,
                onNext = next,
                onSkip = {
                    val after = steps.indexOfFirst { it.chapter.ordinal > step.chapter.ordinal }
                    if (after >= 0) at = after else onEnd(TourEnd.Finished)
                },
                onClose = { onEnd(TourEnd.Closed) },
            ),
        )
    }
    // Поставлен после экрана с примером, чтобы «назад» доставалось объяснению, а не ему
    key(index) { BackHandler { if (index > 0) at = index - 1 else onEnd(TourEnd.BackedOut) } }
}

/** Один и тот же экран с поправкой или шторкой поверх. */
private val TourScene.screen: TourScene
    get() = when (this) {
        TourScene.CardVessel, TourScene.CardTuned -> TourScene.Card
        TourScene.Record -> TourScene.Diary
        TourScene.TimerRest -> TourScene.Timer
        else -> this
    }
