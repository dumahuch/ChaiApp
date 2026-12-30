package app.chaiapp.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.cardShadow
import app.chaiapp.core.theme.floatShadow

/**
 * Четыре вида кнопок из дизайн-кода, других в приложении нет (кроме круглой в панели).
 * [Main]: заливка, одна на экран. [Second]: контур. [Danger]: она же с текстом danger. [Text]: тихая, словом.
 */
enum class ChaiButtonKind { Main, Second, Text, Danger }

@Composable
fun ChaiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ChaiButtonKind = ChaiButtonKind.Main,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val main = kind == ChaiButtonKind.Main
    val color = when {
        !enabled -> ChaiColors.inkSoft
        main -> ChaiColors.onAccent
        kind == ChaiButtonKind.Danger -> ChaiColors.danger
        kind == ChaiButtonKind.Text -> ChaiColors.accentInk
        else -> ChaiColors.ink
    }
    val background = when {
        main && enabled -> Modifier.floatShadow().background(ChaiColors.accent, ChaiShape.pill)
        main -> Modifier.background(ChaiColors.line, ChaiShape.pill)
        kind == ChaiButtonKind.Text -> Modifier
        else -> Modifier.border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill)
    }
    val side = when (kind) {
        ChaiButtonKind.Main -> ChaiSpace.s6
        ChaiButtonKind.Text -> ChaiSpace.s3
        else -> ChaiSpace.s4
    }
    Row(
        modifier = modifier
            .heightIn(min = if (main) ChaiSize.main else ChaiSize.touch)
            .widthIn(min = ChaiSize.touch)
            .then(background)
            .clip(ChaiShape.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = side, vertical = ChaiSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(ChaiSize.icon))
        // Слово длиннее кнопки (крупный шрифт, узкий экран) переносится по слогам, а не рвётся где попало
        Text(text, style = ChaiType.strong.copy(hyphens = Hyphens.Auto), color = color, textAlign = TextAlign.Center)
    }
}

/** Кнопка-значок без рамки, нажимается 48. [onPhoto]: в светлом круге, чтобы не терялась на снимке. */
@Composable
fun ChaiIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPhoto: Boolean = false,
    tint: Color = ChaiColors.ink,
) {
    Box(
        modifier
            .size(ChaiSize.touch)
            .clip(ChaiShape.pill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val circle = if (onPhoto) Modifier.background(ChaiColors.surface, ChaiShape.pill) else Modifier
        Box(circle.size(ChaiSpace.s8), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(ChaiSize.icon))
        }
    }
}

/** Лист с текстом, полями, кнопками. */
val CardPadding = PaddingValues(ChaiSpace.s4)

/** Лист кончается строкой: она уже даёт отступ снизу. */
val RowsPadding = PaddingValues(start = ChaiSpace.s4, end = ChaiSpace.s4, top = ChaiSpace.s4, bottom = ChaiSpace.s1)

/** Лист из одних строк. */
val RowsOnlyPadding = PaddingValues(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s1)

/** Лист на тумане. [tint]: на странице чая его leaf, в остальных местах surface. [title]: мелкий заголовок внутри. */
@Composable
fun ChaiCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    tint: Color = ChaiColors.surface,
    padding: PaddingValues = CardPadding,
    gap: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .widthIn(max = ChaiSize.content)
            .fillMaxWidth()
            .cardShadow()
            .background(tint, ChaiShape.card)
            .clip(ChaiShape.card)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (title != null) {
            Text(
                title, style = ChaiType.caption, color = ChaiColors.inkSoft,
                modifier = Modifier.padding(bottom = if (gap == 0.dp) ChaiSpace.s1 else 0.dp).semantics { heading() },
            )
        }
        content()
    }
}

/** Мелкое пояснение под листами. */
@Composable
fun Lead(text: String, modifier: Modifier = Modifier) {
    Text(text, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = modifier.widthIn(max = ChaiSize.content).fillMaxWidth().padding(ChaiSpace.s1))
}

/**
 * Слова в ряд, выбранное подчёркнуто: разделы полки, порядок, способ, картинка.
 * [scroll]: ряд листается и тает у правого края; иначе переносится на вторую строку. [title]: крупно, это заголовок полки.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Words(items: List<Pair<T, String>>, selected: T, label: String, onPick: (T) -> Unit, modifier: Modifier = Modifier, scroll: Boolean = false, title: Boolean = false) {
    val named = modifier.semantics { contentDescription = label }.selectableGroup()
    if (scroll) {
        Row(
            named.melt(MeltSide.End, ChaiSpace.s8).horizontalScroll(rememberScrollState()).padding(horizontal = ChaiSpace.s4),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s6),
        ) { items.forEach { (value, text) -> Word(text, value == selected) { onPick(value) } } }
    } else {
        FlowRow(named, horizontalArrangement = Arrangement.spacedBy(if (title) ChaiSpace.s4 else ChaiSpace.s6)) {
            items.forEach { (value, text) -> Word(text, value == selected, title) { onPick(value) } }
        }
    }
}

@Composable
private fun Word(text: String, selected: Boolean, title: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = ChaiSize.touch)
            .widthIn(min = ChaiSpace.s8)
            .selectable(selected = selected, role = Role.RadioButton, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        val line = if (!selected) Modifier else Modifier.drawBehind {
            val thick = ChaiSize.stroke.toPx()
            drawLine(ChaiColors.ink, Offset(0f, size.height - thick / 2), Offset(size.width, size.height - thick / 2), thick)
        }
        Text(
            text,
            style = if (title) ChaiType.display else if (selected) ChaiType.strong else ChaiType.body,
            color = if (selected) ChaiColors.ink else ChaiColors.inkSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = line.padding(vertical = ChaiSpace.s1),
        )
    }
}

/** Готовый ответ под полем: касание вписывает. Видно 40, нажимается 48. */
@Composable
fun SuggestChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = ChaiSize.touch).clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = ChaiSize.pill)
                .border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill)
                .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s1),
            contentAlignment = Alignment.Center,
        ) { Text(text, style = ChaiType.label, color = ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * Запись: фото чая тает в его цвете, рядом текст, справа оценка или слово.
 * Так выглядят дневник, черновик на полке и список чаепитий. Крупный шрифт: фото уходит, текст остаётся целым.
 */
@Composable
fun Entry(
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    photo: (@Composable (Modifier) -> Unit)? = null,
    mark: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shown = photo.takeUnless { isBigFont() }
    Box(
        modifier
            .widthIn(max = ChaiSize.content)
            .fillMaxWidth()
            .cardShadow()
            .background(tint, ChaiShape.card)
            .clip(ChaiShape.card)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (shown != null) {
            Box(Modifier.matchParentSize()) { shown(Modifier.size(width = ChaiSize.photoRow, height = Dp.Unspecified).fillMaxHeight().melt(MeltSide.End, ChaiSize.photoRow * 0.55f)) }
        }
        // Слово или пиала не помещаются рядом с текстом: уходят вниз, а текст не рвётся по буквам
        SplitRow(
            Modifier
                .fillMaxWidth()
                .heightIn(min = ChaiSize.row)
                .padding(start = if (shown != null) ChaiSize.photoRowText else ChaiSpace.s4, end = ChaiSpace.s3, top = ChaiSpace.s3, bottom = ChaiSpace.s3),
            leftMin = ChaiSize.rowText * LocalDensity.current.fontScale,
            gap = ChaiSpace.s2,
            left = { Column(content = content) },
            right = mark,
        )
    }
}
