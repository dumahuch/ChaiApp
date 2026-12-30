package app.chaiapp.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.theme.floatShadow
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Размер окна решает, какая раскладка: модель телефона здесь ни при чём. */
@Composable
fun isWideWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= ChaiSize.wideFrom

@Composable
fun isLowWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < ChaiSize.lowBelow

/** Крупный шрифт в телефоне: рисунки уступают место словам. */
@Composable
fun isBigFont(): Boolean = LocalDensity.current.fontScale >= BIG_FONT

private const val BIG_FONT = 1.3f

/** Туман: фон экрана. [type]: страницы одного чая, фон в его цвете. [calm]: светлеет к середине, для таймера. */
fun Modifier.fog(type: TeaType? = null, calm: Boolean = false): Modifier = drawBehind {
    val colors = type?.colors
    if (colors != null && calm) {
        val center = Offset(size.width / 2, size.height * 0.38f)
        val radius = hypot(size.width / 2, size.height * 0.62f)
        drawRect(Brush.radialGradient(0f to colors.calm, 0.85f to colors.tint, center = center, radius = radius))
    } else {
        drawRect(Brush.verticalGradient(listOf(colors?.tint ?: ChaiColors.ground, colors?.deep ?: ChaiColors.groundDeep)))
    }
}

/** Край, у которого содержимое тает. */
enum class MeltSide { Bottom, End }

/** Растворяет край: у фото, у ряда слов. [length]: какая часть тает. */
fun Modifier.melt(side: MeltSide, length: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val solid = ChaiColors.ink
        val none = solid.copy(alpha = 0f)
        val whole = if (side == MeltSide.Bottom) size.height else size.width
        val from = (1 - length.toPx() / whole).coerceIn(0f, 1f)
        val rtl = side == MeltSide.End && layoutDirection == LayoutDirection.Rtl
        val brush = when {
            side == MeltSide.Bottom -> Brush.verticalGradient(from to solid, 1f to none)
            rtl -> Brush.horizontalGradient(0f to none, 1 - from to solid)
            else -> Brush.horizontalGradient(from to solid, 1f to none)
        }
        drawRect(brush, blendMode = BlendMode.DstIn)
    }

/** Действие внизу экрана. */
class DockAction(
    val text: String,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
    val enabled: Boolean = true,
    @param:DrawableRes val icon: Int? = null,
)

/** Все действия экрана: одна или две вторые кнопки, под ними главная, под ней почему она не нажимается. */
class Dock(val main: DockAction?, val second: List<DockAction> = emptyList(), val hint: String? = null)

/** Кнопки столбиком: пара вторых над главной. */
@Composable
fun DockButtons(dock: Dock, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = ChaiSize.dock).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
        val pair = dock.second
        if (pair.size == 2) {
            SideBySide(ChaiSize.duoColumn, { SecondButton(pair[0], it) }, { SecondButton(pair[1], it) })
        } else {
            pair.forEach { SecondButton(it, Modifier.fillMaxWidth()) }
        }
        dock.main?.let { MainButton(it, Modifier.fillMaxWidth()) }
        dock.hint?.let { DockHint(it, TextAlign.Center) }
    }
}

@Composable
private fun SecondButton(action: DockAction, modifier: Modifier) =
    ChaiButton(action.text, action.onClick, modifier.then(action.modifier), ChaiButtonKind.Second, action.enabled, action.icon)

@Composable
private fun MainButton(action: DockAction, modifier: Modifier) =
    ChaiButton(action.text, action.onClick, modifier.then(action.modifier), ChaiButtonKind.Main, action.enabled, action.icon)

@Composable
private fun DockHint(text: String, align: TextAlign, modifier: Modifier = Modifier) =
    Text(text, style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = align, modifier = modifier)

/**
 * Экран с кнопками внизу. Содержимое получает их высоту, чтобы его конец не прятался под ними, и тает у их края.
 * [dock] null: кнопок сейчас нет, например открыта клавиатура.
 */
@Composable
fun DockScreen(dock: Dock?, type: TeaType? = null, calm: Boolean = false, content: @Composable (bottom: Dp) -> Unit) {
    val low = isLowWindow()
    val navigation = WindowInsets.navigationBars
    val shade = type?.colors?.let { if (calm) it.tint else it.deep } ?: ChaiColors.groundDeep
    SubcomposeLayout(Modifier.fillMaxSize().fog(type, calm)) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val panel = dock?.let {
            subcompose("dock") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val fade = ChaiSpace.s8.toPx() / size.height
                            drawRect(Brush.verticalGradient(0f to shade.copy(alpha = 0f), fade.coerceAtMost(1f) to shade, 1f to shade))
                        }
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .padding(
                            start = ChaiSpace.s4,
                            end = ChaiSpace.s4,
                            top = if (low) ChaiSpace.s3 else ChaiSpace.s8,
                            bottom = if (low) ChaiSpace.s2 else ChaiSpace.s4,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!low) {
                        DockButtons(dock)
                    } else {
                        // Телефон боком: всё в один ряд, вровень с листами; трём кнопкам нужна вся ширина
                        Row(if (dock.second.size > 1) Modifier else Modifier.widthIn(max = ChaiSize.content), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                            dock.hint?.let { DockHint(it, TextAlign.Start, Modifier.weight(1f)) }
                            dock.second.forEach { SecondButton(it, Modifier.weight(1f)) }
                            dock.main?.let { MainButton(it, Modifier.weight(1f)) }
                        }
                    }
                }
            }.first().measure(loose)
        }
        val bottom = (panel?.height ?: navigation.getBottom(this)).toDp()
        val body = subcompose("body") { Box { content(bottom) } }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            body.forEach { it.place(0, 0) }
            panel?.place(0, constraints.maxHeight - panel.height)
        }
    }
}

/** Поле, к которому перешли, встаёт над кнопками, а не под ними. [dock]: их высота. */
@OptIn(ExperimentalFoundationApi::class)
private class AboveDock(private val dock: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val end = offset + size - (containerSize - dock)
        return when {
            offset >= 0f && end <= 0f -> 0f
            // Больше видимого места: пусть будет видно начало
            offset < 0f || size > containerSize - dock -> offset
            else -> end
        }
    }
}

/**
 * Содержимое, которое листается над кнопками: форма, оценка, подключение. Пока открыта клавиатура,
 * кнопки спрятаны и не отнимают у поля последнее место.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FormPage(
    dock: Dock,
    type: TeaType? = null,
    scroll: ScrollState = rememberScrollState(),
    /** Под листами, на весь экран: фото. */
    behind: @Composable () -> Unit = {},
    /** Отступ сверху, когда листы лежат на фото. Null: содержимое начинается под строкой состояния. */
    top: Dp? = null,
    /** В правом верхнем углу фото, листается вместе с ним. */
    corner: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val typing = WindowInsets.isImeVisible
    DockScreen(dock.takeUnless { typing }, type) { bottom ->
        behind()
        val density = LocalDensity.current
        val above = remember(bottom, typing, density) { AboveDock(with(density) { if (typing) 0f else bottom.toPx() }) }
        val sides = if (top == null) WindowInsetsSides.Top + WindowInsetsSides.Horizontal else WindowInsetsSides.Horizontal
        CompositionLocalProvider(LocalBringIntoViewSpec provides above) {
            Box(Modifier.fillMaxSize().imePadding().verticalScroll(scroll).windowInsetsPadding(WindowInsets.safeDrawing.only(sides))) {
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = ChaiSize.content + ChaiSpace.s8)
                        .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = top ?: 0.dp, bottom = if (typing) ChaiSpace.s4 else bottom + ChaiSpace.s2),
                    verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
                if (corner != null) {
                    Box(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(end = ChaiSpace.s1)) { corner() }
                }
            }
        }
        StatusShade(type, scroll, onPhoto = top != null)
    }
}

/** Заголовок раздела, справа значки. [subtitle]: о чём этот экран. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, subtitle: String? = null, actions: @Composable () -> Unit = {}) = TitleRow(modifier, actions) {
    Text(text, style = ChaiType.display.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
    if (subtitle != null) Text(subtitle, style = ChaiType.caption, color = ChaiColors.inkSoft)
}

/** Верх раздела: [title] слева, значки справа. */
@Composable
fun TitleRow(modifier: Modifier = Modifier, actions: @Composable () -> Unit, title: @Composable ColumnScope.() -> Unit) {
    Row(
        modifier.widthIn(max = ChaiSize.content).fillMaxWidth().heightIn(min = ChaiSize.head).padding(vertical = ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), content = title)
        // Значки стоят у самого края: их поля нажатия заходят на поле экрана
        Row(Modifier.offset(x = ChaiSpace.s3)) { actions() }
    }
}

/** Заголовок страницы, которую заполняют: имя помельче и крестик в правом углу. */
@Composable
fun PageTitle(text: String, onClose: (() -> Unit)?, over: String? = null, under: List<String> = emptyList(), lead: String? = null) {
    Row(Modifier.widthIn(max = ChaiSize.content).fillMaxWidth().heightIn(min = ChaiSize.head).padding(vertical = ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (over != null) Text(over, style = ChaiType.caption, color = ChaiColors.inkSoft)
            Text(text, style = ChaiType.title.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
            under.forEach { Text(it, style = ChaiType.caption, color = ChaiColors.inkSoft) }
            if (lead != null) Text(lead, style = ChaiType.body, color = ChaiColors.inkSoft)
        }
        if (onClose != null) ChaiIconButton(R.drawable.ic_close, stringResource(R.string.close), onClose, Modifier.offset(x = ChaiSpace.s3).align(if (lead != null) Alignment.Top else Alignment.CenterVertically))
    }
}

/** Экран-список без нижней панели. [type]: страница одного чая. */
@Composable
fun ScreenList(type: TeaType? = null, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize().fog(type)) {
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

/** Сценка: питомец в тумане, заголовок, одна мысль. [action]: действие контуром там, где внизу «Заварить». */
@Composable
fun Scene(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    picture: (@Composable () -> Unit)? = null,
    extra: @Composable () -> Unit = {},
) {
    Column(
        modifier.widthIn(max = ChaiSize.dock).fillMaxWidth().padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2, Alignment.CenterVertically),
    ) {
        if (picture != null && LocalPets.current) Box(Modifier.padding(bottom = if (isLowWindow()) 0.dp else ChaiSpace.s4)) { picture() }
        Text(title, style = ChaiType.title.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        if (text != null) Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        extra()
    }
}

/** Экран из одной сценки: ожидание, ошибка, первый запуск. Главное действие внизу. */
@Composable
fun SceneScreen(dock: Dock, content: @Composable () -> Unit) {
    DockScreen(dock) { bottom ->
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(bottom = bottom),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.verticalScroll(rememberScrollState())) { content() }
        }
    }
}

/** Содержимое шторки «что случилось»: сценка, запасной выход контуром, под ним главное действие. */
@Composable
fun StateSheet(picture: (@Composable () -> Unit)?, title: String, text: String, main: String, onMain: () -> Unit, spare: String, onSpare: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Scene(title, text, picture = picture)
        ChaiButton(spare, onSpare, Modifier.fillMaxWidth(), ChaiButtonKind.Second)
        ChaiButton(main, onMain, Modifier.fillMaxWidth().padding(top = ChaiSpace.s3))
    }
}

/** Пунктирная рамка: место, которое ждёт фото. */
fun Modifier.dashedFrame(): Modifier = drawBehind {
    val line = ChaiSize.hairline.toPx()
    val outline = ChaiShape.field.createOutline(size, layoutDirection, this)
    drawOutline(outline, ChaiColors.outline, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(line * 4, line * 3))))
}

/**
 * Шторка снизу. На широком окне не шире 520. Закрывается жестом «назад», свайпом и нажатием мимо.
 * [open]: что показать; null: закрыта. Уезжает вниз с последним содержимым, а не пропадает.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> SheetHost(open: T?, onClose: () -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    var shown by remember { mutableStateOf(open) }
    if (open != null) shown = open
    val now = shown ?: return
    val state = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(open == null) {
        if (open == null) {
            leaving = true
            state.hide()
            shown = null
        } else if (leaving) {
            // Открыли снова, пока прежняя ещё уезжала
            leaving = false
            state.show()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = state,
        sheetMaxWidth = ChaiSize.sheet,
        shape = ChaiShape.sheet,
        containerColor = ChaiColors.surface,
        contentColor = ChaiColors.ink,
        scrimColor = ChaiColors.scrim,
        dragHandle = { SheetHandle() },
    ) { SheetBody { content(now) } }
}

/** Шторка с одним содержимым. */
@Composable
fun SheetHost(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = SheetHost(open.takeIf { it }, onClose) { _: Boolean -> content() }

@Composable
fun SheetHandle() {
    Box(Modifier.padding(top = ChaiSpace.s3, bottom = ChaiSpace.s4).size(ChaiSpace.s8, ChaiSpace.s1).background(ChaiColors.outline, ChaiShape.pill))
}

/** Содержимое шторки отдельно от окна: так его можно снять на проверочный снимок. */
@Composable
fun SheetBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, bottom = ChaiSpace.s6),
        content = content,
    )
}

@Composable
fun SheetTitle(title: String, text: String? = null, modifier: Modifier = Modifier) {
    Text(title, style = ChaiType.title, color = ChaiColors.ink, modifier = modifier.semantics { heading() })
    if (text != null) Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, modifier = Modifier.padding(top = ChaiSpace.s1))
    Box(Modifier.size(ChaiSpace.s2))
}

/** Удаление: обе кнопки без заливки, чтобы главной не стала опасная. */
@Composable
fun DangerChoice(stay: String, danger: String, onStay: () -> Unit, onDanger: () -> Unit) {
    Box(Modifier.padding(top = ChaiSpace.s2)) {
        SideBySide(
            ChaiSize.duoColumn,
            { ChaiButton(stay, onStay, it, ChaiButtonKind.Second) },
            { ChaiButton(danger, onDanger, it, ChaiButtonKind.Danger) },
        )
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
                .widthIn(max = ChaiSize.sheet)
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
