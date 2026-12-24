package app.chaiapp.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.setFrom
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.floatShadow
import kotlinx.coroutines.delay

/** Размер окна решает, какая раскладка: модель телефона здесь ни при чём. */
@Composable
fun isWideWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= ChaiSize.wideFrom

@Composable
fun isLowWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < ChaiSize.lowBelow

/** Фон: рисовая бумага с едва заметными волокнами. [top]: подкраска под тип чая. */
@Composable
fun Modifier.paper(top: Color = ChaiColors.ground): Modifier {
    val fibres = ImageBitmap.imageResource(R.drawable.paper)
    val scale = LocalDensity.current.density * 240f / fibres.width
    val brush = remember(fibres, scale) {
        ShaderBrush(
            ImageShader(fibres, TileMode.Repeated, TileMode.Repeated).apply {
                setLocalMatrix(android.graphics.Matrix().apply { setFrom(Matrix().apply { scale(scale, scale) }) })
            },
        )
    }
    return drawBehind {
        drawRect(Brush.verticalGradient(listOf(top, ChaiColors.groundDeep)))
        drawRect(brush)
    }
}

/** Экран с кнопкой, прижатой вниз. Содержимое получает высоту кнопки, чтобы конец списка не прятался под ней. */
@Composable
fun DockScreen(dock: (@Composable ColumnScope.() -> Unit)?, content: @Composable (bottom: Dp) -> Unit) {
    val low = isLowWindow()
    val navigation = WindowInsets.navigationBars
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val panel = dock?.let {
            subcompose("dock") {
                val shade = Modifier.background(
                    Brush.verticalGradient(0f to ChaiColors.groundDeep.copy(alpha = 0f), 0.24f to ChaiColors.groundDeep, 1f to ChaiColors.groundDeep),
                )
                Column(
                    shade.fillMaxWidth().navigationBarsPadding().padding(
                        start = ChaiSpace.s4,
                        end = ChaiSpace.s4,
                        top = if (low) ChaiSpace.s3 else ChaiSpace.s6,
                        bottom = if (low) ChaiSpace.s2 else ChaiSpace.s5,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
                    content = dock,
                )
            }.first().measure(loose)
        }
        val bars = navigation.getBottom(this)
        val bottom = (panel?.height ?: bars).toDp()
        val body = subcompose("body") { content(bottom) }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            body.forEach { it.place(0, 0) }
            panel?.place(0, constraints.maxHeight - panel.height)
        }
    }
}

/** Главная кнопка внизу: на телефоне во всю ширину, на широком окне не длиннее 440. */
val DockButtonWidth = Modifier.widthIn(max = 440.dp).fillMaxWidth()

/** Заголовок раздела, справа значки. [subtitle]: о чём этот экран. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, subtitle: String? = null, actions: @Composable () -> Unit = {}) {
    SplitRow(
        modifier.heightIn(min = 72.dp).padding(vertical = ChaiSpace.s3),
        leftMin = 120.dp,
        left = {
            Text(text, style = ChaiType.display, color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = ChaiType.caption, color = ChaiColors.inkSoft)
        },
        right = actions,
    )
}

/** Экран-список поверх главного: без нижней панели. [top]: подкраска бумаги под тип чая. */
@Composable
fun ScreenList(top: Color = ChaiColors.ground, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize().paper(top)) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            state = rememberTourList(),
            contentPadding = PaddingValues(
                start = ChaiSpace.s4,
                end = ChaiSpace.s4,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ChaiSpace.s8,
            ),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** Две кнопки внизу: запасная над главной, а в низком окне рядом с ней. */
@Composable
fun DockPair(second: (@Composable () -> Unit)?, secondFirst: Boolean = true, hint: String? = null, main: @Composable (Modifier) -> Unit) {
    if (isLowWindow()) {
        Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            second?.invoke()
            main(Modifier.widthIn(max = 440.dp).weight(1f, fill = false).fillMaxWidth())
        }
        if (hint != null) Text(hint, style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        return
    }
    if (secondFirst) second?.invoke()
    main(DockButtonWidth)
    if (hint != null) Text(hint, style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
    if (!secondFirst) second?.invoke()
}

/** Пунктирная рамка: место, которое ждёт фото. */
fun Modifier.dashedFrame(): Modifier = drawBehind {
    val line = 1.5.dp.toPx()
    val outline = ChaiShape.field.createOutline(size, layoutDirection, this)
    drawOutline(outline, ChaiColors.outline, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(line * 4, line * 3))))
}

/** Шторка снизу. На широком окне не шире 520. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaiSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        sheetMaxWidth = ChaiSize.sheetMax,
        shape = ChaiShape.sheet,
        containerColor = ChaiColors.surfaceHigh,
        contentColor = ChaiColors.ink,
        scrimColor = ChaiColors.ink.copy(alpha = 0.4f),
        dragHandle = { SheetHandle() },
    ) { SheetBody(content) }
}

@Composable
fun SheetHandle() {
    Box(Modifier.padding(top = ChaiSpace.s3, bottom = ChaiSpace.s4).size(36.dp, 4.dp).background(ChaiColors.outline, ChaiShape.pill))
}

/** Содержимое шторки отдельно от окна: так его можно снять на проверочный снимок. */
@Composable
fun SheetBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = ChaiSpace.s5, end = ChaiSpace.s5, bottom = ChaiSpace.s8 + ChaiSpace.s3),
        content = content,
    )
}

@Composable
fun SheetTitle(title: String, text: String? = null, modifier: Modifier = Modifier) {
    Text(title, style = ChaiType.title, color = ChaiColors.ink, modifier = modifier.semantics { heading() })
    if (text != null) Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, modifier = Modifier.padding(top = ChaiSpace.s1))
    Box(Modifier.size(ChaiSpace.s3))
}

/** Удаление: обе кнопки без заливки, чтобы главной не стала опасная. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DangerChoice(stay: String, danger: String, onStay: () -> Unit, onDanger: () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(top = ChaiSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
    ) {
        ChaiButton(stay, onStay, kind = ChaiButtonKind.Second)
        ChaiButton(danger, onDanger, kind = ChaiButtonKind.Danger)
    }
}

/** Сообщение внизу экрана, иногда с кнопкой отмены. Новое сразу заменяет старое. */
class SnackController {
    class Message(val text: String, val action: String?, val onAction: () -> Unit)

    var message by mutableStateOf<Message?>(null)
        private set

    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) {
        message = Message(text, action, onAction)
    }

    fun hide() {
        message = null
    }
}

val LocalSnack = staticCompositionLocalOf { SnackController() }

@Composable
fun SnackHost(controller: SnackController, modifier: Modifier = Modifier) {
    val current = controller.message
    LaunchedEffect(current) {
        if (current != null) {
            delay(SNACK_MS)
            if (controller.message === current) controller.hide()
        }
    }
    // Пока сообщение тает, на нём остаётся последний текст
    var last by remember { mutableStateOf(current) }
    if (current != null) last = current
    AnimatedVisibility(current != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        val shown = last ?: return@AnimatedVisibility
        Row(
            Modifier
                .padding(horizontal = ChaiSpace.s4)
                .widthIn(max = ChaiSize.contentMax)
                .fillMaxWidth()
                .floatShadow(ChaiShape.field)
                .background(ChaiColors.ink, ChaiShape.field)
                .padding(start = ChaiSpace.s4, end = if (shown.action != null) ChaiSpace.s1 else ChaiSpace.s4)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shown.text, style = ChaiType.body, color = ChaiColors.surface, modifier = Modifier.weight(1f).padding(vertical = ChaiSpace.s3))
            if (shown.action != null) {
                Box(
                    Modifier
                        .heightIn(min = ChaiSize.touch)
                        .clickable(role = Role.Button) {
                            controller.hide()
                            shown.onAction()
                        }
                        .padding(horizontal = ChaiSpace.s3),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        shown.action,
                        style = ChaiType.label.copy(textDecoration = TextDecoration.Underline),
                        color = ChaiColors.surface,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private const val SNACK_MS = 6000L
