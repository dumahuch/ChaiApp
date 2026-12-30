package app.chaiapp.feature.tour

import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.tea.left
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiMotion
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiTour
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.floatShadow
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.TourAnchors
import app.chaiapp.core.ui.TourSpot
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Что написано на подсказке и что на ней нажимается. */
class TourTip(
    val caption: String,
    val dot: Int,
    val dots: Int,
    val title: String,
    val text: String,
    /** Кнопки «Пропустить главу» нет на последней подсказке и когда глава одна. */
    val canSkip: Boolean,
    val last: Boolean,
    val onNext: () -> Unit,
    val onSkip: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * Затемнение, окно в нём и подсказка с хвостиком. Подсказка не закрывает то, на что показывает:
 * встаёт снизу, не помещается: сверху, в низком широком окне сбоку.
 * Касание мимо кнопок ведёт дальше, до экрана под затемнением не доходит ничего.
 */
@Composable
fun TourOverlay(anchors: TourAnchors, targets: List<String>, turn: Int, tip: TourTip) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val found = targets.mapNotNull { anchors.spots[it] }.filter { it.rect.width > 0 && it.rect.height > 0 }
    val goal = union(found)?.translate(-origin)
    var area by remember { mutableStateOf(IntSize.Zero) }
    // Все части нашлись и видны: по этой метке тесты отличают окно на месте от подсказки «в пустоту»
    val onSpot = goal != null && found.size == targets.size && goal.bottom > 0 && goal.top < area.height && goal.right > 0 && goal.left < area.width
    // Пока новая часть не нашлась, окно стоит на прежнем месте
    var kept by remember { mutableStateOf<Rect?>(null) }
    var corner by remember { mutableStateOf(0.dp) }
    if (goal != null) {
        kept = goal
        corner = found.maxOf { it.corner }
    }
    // Части так и нет: подсказка всё равно показывается, по центру
    var late by remember(turn) { mutableStateOf(false) }
    LaunchedEffect(turn) {
        delay(WAIT_MS)
        late = true
    }
    val hole = kept?.let { target ->
        val moving by animateRectAsState(target, tween(ChaiMotion.MOVE), label = "tour")
        moving
    }
    val single = found.size == 1
    val next by rememberUpdatedState(tip.onNext)
    val insets = WindowInsets.safeDrawing
    SubcomposeLayout(
        Modifier
            .fillMaxSize()
            .testTag(if (onSpot) "tour-ready" else "tour")
            .onGloballyPositioned {
                origin = it.positionInRoot()
                area = it.size
            }
            .pointerInput(Unit) { detectTapGestures { next() } },
    ) { constraints ->
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // Низкое окно или очень крупный шрифт: подсказка плотнее, чтобы тексту хватило места
        val tight = h.toDp() / fontScale < ChaiTour.tightBelow
        val pad = ChaiTour.pad.toPx()
        val gap = (if (tight) ChaiTour.gapTight else ChaiTour.gap).toPx()
        val margin = (if (tight) ChaiTour.marginTight else ChaiTour.margin).toPx()
        val top = insets.getTop(this) + margin
        val bottom = h - insets.getBottom(this) - margin
        val left = insets.getLeft(this, layoutDirection) + margin
        val right = w - insets.getRight(this, layoutDirection) - margin
        val edge = ChaiTour.edge.toPx()

        var window = hole?.let {
            Rect(
                (it.left - pad).coerceIn(edge, w - edge),
                (it.top - pad).coerceIn(edge, h - edge),
                (it.right + pad).coerceIn(edge, w - edge),
                (it.bottom + pad).coerceIn(edge, h - edge),
            )
        }
        val ready = window != null && (goal != null || late)
        var cut = false
        var side = Side.None
        var x = 0f
        var y = 0f
        var placed: androidx.compose.ui.layout.Placeable? = null

        if (ready || late) {
            val box = window
            val sideRoom = if (box == null) 0f else maxOf(right - box.right - gap, box.left - gap - left)
            val beside = box != null && h < ChaiSize.lowBelow.toPx() && w > h && sideRoom >= ChaiTour.sideMin.toPx()
            // В низком широком окне подсказка шире: меньше строк, меньше высота
            val widest = if (tight && w > h) ChaiSize.content else ChaiSize.sheet
            val width = if (beside) minOf(sideRoom, ChaiTour.sideWidth.toPx()) else minOf(w - 2 * (if (w < ChaiTour.narrowBelow.toPx()) ChaiSpace.s2 else ChaiSpace.s4).toPx(), widest.toPx())
            val wide = width.roundToInt()
            // Высоту меряем на отдельной копии, которая не ставится и не читается вслух
            val measured = subcompose("probe") { Box(Modifier.clearAndSetSemantics { }) { TipCard(tip, tight) } }
                .first().measure(Constraints(minWidth = wide, maxWidth = wide, maxHeight = (h * 4).roundToInt()))
                .height.toFloat()
            var height = minOf(measured, bottom - top)

            if (box == null) {
                x = (w - width) / 2
                y = (h - height) / 2
            } else if (beside) {
                val toRight = right - box.right - gap >= box.left - gap - left
                side = if (toRight) Side.Right else Side.Left
                x = if (toRight) box.right + gap else box.left - gap - width
                y = (box.center.y - height / 2).coerceIn(top, maxOf(top, bottom - height))
            } else {
                x = (w - width) / 2
                // Сколько окна остаётся видно, если подсказке не хватает места
                val keep = minOf(box.height, (h * KEEP_PART).coerceIn(ChaiTour.keepMin.toPx(), ChaiTour.keepMax.toPx()))
                val under = bottom - gap - (box.top + keep)
                val over = box.bottom - keep - gap - top
                // Не помещается ни там, ни там: лучше снизу, тогда видно начало показанного
                val below = bottom - box.bottom - gap >= height ||
                    (box.top - gap - top < height && (under >= ChaiTour.tipMin.toPx() || under >= over))
                val room = if (below) under else over
                height = minOf(height, maxOf(room, ChaiTour.tipMin.toPx())).coerceAtMost(bottom - top)
                if (below) {
                    side = Side.Below
                    y = box.bottom + gap
                    if (y + height > bottom) {
                        y = bottom - height
                        window = box.copy(bottom = y - gap)
                        cut = true
                    }
                } else {
                    side = Side.Above
                    y = box.top - gap - height
                    if (y < top) {
                        y = top
                        window = box.copy(top = y + height + gap)
                        cut = true
                    }
                }
            }
            placed = subcompose("tip") { TipCard(tip, tight) }.first()
                .measure(Constraints(minWidth = wide, maxWidth = wide, maxHeight = maxOf(0, height.roundToInt())))
        }

        val shown = window
        val dim = subcompose("dim") {
            val surface = ChaiColors.surface
            Canvas(Modifier.fillMaxSize()) {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                }
                var round = CornerRadius.Zero
                if (shown != null) {
                    // Кругом обводятся только круглые кнопки и значки, а не всё, что вышло почти квадратным
                    val circle = single && !cut && shown.width < ChaiTour.roundBelow.toPx() && abs(shown.width - shown.height) < ChaiTour.almostRound.toPx()
                    val r = if (circle) shown.width / 2 else (corner + ChaiTour.pad).toPx().coerceIn(ChaiTour.cornerMin.toPx(), ChaiShape.sheetCorner.toPx())
                    round = CornerRadius(r, r)
                    path.addRoundRect(RoundRect(shown, round))
                }
                drawPath(path, ChaiColors.ink.copy(alpha = DIM))
                if (shown == null) return@Canvas
                val line = ChaiTour.frame.toPx()
                drawRoundRect(
                    surface,
                    shown.topLeft - Offset(line / 2, line / 2),
                    Size(shown.width + line, shown.height + line),
                    CornerRadius(round.x + line / 2),
                    Stroke(line),
                )
                val card = placed ?: return@Canvas
                // Хвостик от подсказки к окну
                val half = ChaiTour.tailHalf.toPx()
                val long = ChaiTour.tailLong.toPx()
                val inset = ChaiTour.tailInset.toPx()
                val alongX = shown.center.x.coerceIn(x + inset, maxOf(x + inset, x + card.width - inset))
                val alongY = shown.center.y.coerceIn(y + inset, maxOf(y + inset, y + card.height - inset))
                val arrow = Path()
                when (side) {
                    Side.Below -> { arrow.moveTo(alongX - half, y + 1); arrow.lineTo(alongX, y - long); arrow.lineTo(alongX + half, y + 1) }
                    Side.Above -> { arrow.moveTo(alongX - half, y + card.height - 1); arrow.lineTo(alongX, y + card.height + long); arrow.lineTo(alongX + half, y + card.height - 1) }
                    Side.Right -> { arrow.moveTo(x + 1, alongY - half); arrow.lineTo(x - long, alongY); arrow.lineTo(x + 1, alongY + half) }
                    Side.Left -> { arrow.moveTo(x + card.width - 1, alongY - half); arrow.lineTo(x + card.width + long, alongY); arrow.lineTo(x + card.width - 1, alongY + half) }
                    Side.None -> return@Canvas
                }
                arrow.close()
                drawPath(arrow, surface)
            }
        }.first().measure(constraints)

        layout(constraints.maxWidth, constraints.maxHeight) {
            dim.place(0, 0)
            placed?.place(x.roundToInt(), y.roundToInt())
        }
    }
}

private enum class Side { None, Below, Above, Left, Right }

private fun union(spots: List<TourSpot>): Rect? = spots.map { it.rect }.reduceOrNull { a, b ->
    Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TipCard(tip: TourTip, tight: Boolean) {
    val close: @Composable () -> Unit = {
        ChaiIconButton(R.drawable.ic_close, stringResource(R.string.tour_close), tip.onClose, Modifier.offset(x = ChaiSpace.s3))
    }
    val title: @Composable (Modifier) -> Unit = {
        Text(tip.title, style = ChaiType.title.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, modifier = it.semantics { heading() })
    }
    Column(
        Modifier
            .floatShadow(ChaiShape.card)
            .background(ChaiColors.surface, ChaiShape.card)
            .padding(
                start = ChaiSpace.s4,
                end = ChaiSpace.s4,
                top = ChaiSpace.s2,
                bottom = if (tight) ChaiSpace.s2 else ChaiSpace.s4,
            ),
    ) {
        // Шапка и кнопки растут слабее текста: иначе на крупном шрифте для него не остаётся места
        Calm {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
                    // В плотной подсказке подписи главы нет, а заголовок стоит рядом с крестиком
                    if (!tight) Text(tip.caption, style = ChaiType.caption, color = ChaiColors.inkSoft)
                    Leaves(tip.dot, tip.dots)
                    if (tight) title(Modifier)
                }
                close()
            }
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = if (tight) 0.dp else ChaiSpace.s1),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
        ) {
            if (!tight) title(Modifier)
            Text(tip.text, style = ChaiType.body.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink)
        }
        Calm {
            FlowRow(
                Modifier.fillMaxWidth().padding(top = if (tight) ChaiSpace.s1 else ChaiSpace.s3),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (tip.canSkip) ChaiButton(stringResource(R.string.tour_skip), tip.onSkip, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text) else Box(Modifier)
                ChaiButton(stringResource(if (tip.last) R.string.tour_done else R.string.tour_next), tip.onNext, kind = ChaiButtonKind.Second)
            }
        }
    }
}

@Composable
private fun Calm(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.4f)), content = content)
}

/** Подсказки главы листьями, как проливы на таймере. Номер вслух не нужен: рядом стоит глава. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Leaves(current: Int, count: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
        repeat(count) { index ->
            val leaf = if (index < current) R.drawable.leaf_2 else if (index == current) R.drawable.leaf_1 else R.drawable.leaf_0
            Image(ImageBitmap.imageResource(leaf), null, Modifier.size(ChaiSize.iconSmall))
        }
    }
}

private const val DIM = 0.72f
private const val WAIT_MS = 600L
private const val KEEP_PART = 0.13f
