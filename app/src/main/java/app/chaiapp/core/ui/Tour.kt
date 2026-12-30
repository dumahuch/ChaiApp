package app.chaiapp.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import app.chaiapp.core.tea.left
import app.chaiapp.core.theme.ChaiShape

/** Где на экране стоит помеченная часть. [corner]: её скругление, окно подсветки повторяет его. */
data class TourSpot(val rect: Rect, val corner: Dp)

/** Метки частей экрана для объяснения приложения. Вне показа их никто не собирает. */
class TourAnchors {
    val spots = mutableStateMapOf<String, TourSpot>()

    /** Что подсказка показывает сейчас, сверху вниз. */
    var wanted: List<String> = emptyList()

    /** Номер подсказки: сменился, значит снова подвинуть экран. */
    var turn: Int = 0

    /** Сколько места под подсказку просить у прокрутки, точки экрана. */
    var room: Float = 0f
}

val LocalTourAnchors = compositionLocalOf<TourAnchors?> { null }

/** Номер подсказки и список, который надо показать: части ленивого списка без прокрутки не существуют. */
data class TourTurn(val turn: Int = 0, val item: Int = 0)

val LocalTourTurn = compositionLocalOf<TourTurn?> { null }

/** Экран стоит на месте: идёт показ на примере, отсчётам и анимациям бежать незачем. */
val LocalStill = staticCompositionLocalOf { false }

fun Modifier.tourAnchor(key: String, corner: Dp = ChaiShape.cardCorner): Modifier = composed {
    val anchors = LocalTourAnchors.current ?: return@composed Modifier
    val turn = LocalTourTurn.current?.turn ?: 0
    val requester = remember { BringIntoViewRequester() }
    val own = remember { Holder() }
    DisposableEffect(anchors, key) { onDispose { anchors.spots.remove(key) } }
    // Прокрутку просит одна часть, самая верхняя из показываемых: сразу на все вместе
    LaunchedEffect(anchors, key, turn) {
        if (anchors.wanted.firstOrNull() != key) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        val mine = own.rect ?: return@LaunchedEffect
        val all = anchors.wanted.mapNotNull { anchors.spots[it]?.rect }.fold(mine) { a, b ->
            Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
        }
        requester.bringIntoView(Rect(0f, all.top - mine.top, mine.width, all.bottom - mine.top + anchors.room))
    }
    Modifier
        .bringIntoViewRequester(requester)
        .onGloballyPositioned {
            val rect = it.size.toSize().toRect().translate(it.positionInRoot())
            own.rect = rect
            anchors.spots[key] = TourSpot(rect, corner)
        }
}

private class Holder {
    var rect: Rect? = null
}

/** Список экрана, который объяснение само подвигает к нужной части. */
@Composable
fun rememberTourList(): LazyListState {
    val state = rememberLazyListState()
    val turn = LocalTourTurn.current
    LaunchedEffect(turn) { if (turn != null) state.scrollToItem(turn.item) }
    return state
}
