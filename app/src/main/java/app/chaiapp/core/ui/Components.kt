package app.chaiapp.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.cardShadow
import app.chaiapp.core.theme.colors
import app.chaiapp.core.theme.floatShadow

/** Три вида кнопок из дизайн-кода, других в приложении нет (кроме круглой в панели). */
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
        main && enabled -> Modifier
            .floatShadow()
            .background(ChaiColors.accent, ChaiShape.pill)
        main -> Modifier.background(ChaiColors.line, ChaiShape.pill)
        kind == ChaiButtonKind.Second -> Modifier
            .background(ChaiColors.surfaceHigh, ChaiShape.pill)
            .border(BorderStroke(1.dp, ChaiColors.outline), ChaiShape.pill)
        else -> Modifier
    }
    Row(
        modifier = modifier
            .heightIn(min = if (main) ChaiSize.main else ChaiSize.touch)
            .widthIn(min = ChaiSize.touch)
            .then(background)
            .clip(ChaiShape.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (kind == ChaiButtonKind.Text) ChaiSpace.s3 else ChaiSpace.s5, vertical = ChaiSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(ChaiSize.icon))
        // Слово длиннее кнопки (крупный шрифт, узкий экран) переносится по слогам, а не рвётся где попало
        Text(text, style = ChaiType.strong.copy(hyphens = Hyphens.Auto), color = color, textAlign = TextAlign.Center)
    }
}

/** Круглая кнопка со значком: видно 40, нажимается 48. [plain]: без кружка, внутри поля. */
@Composable
fun ChaiIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, plain: Boolean = false) {
    Box(
        modifier
            .size(ChaiSize.touch)
            .clip(ChaiShape.pill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val circle = if (plain) Modifier else Modifier
            .background(ChaiColors.surfaceHigh, ChaiShape.pill)
            .border(1.dp, ChaiColors.outline, ChaiShape.pill)
        Box(circle.size(ChaiSize.chip), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = ChaiColors.ink, modifier = Modifier.size(20.dp))
        }
    }
}

/** Карточка. [tint]: подкраска под тип чая. С [onClick] нажимается вся. */
@Composable
fun ChaiCard(
    modifier: Modifier = Modifier,
    tint: Color = ChaiColors.surface,
    padding: PaddingValues = PaddingValues(ChaiSpace.s5),
    gap: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow()
            .background(tint, ChaiShape.card)
            .clip(ChaiShape.card)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** Карточка из строк: последняя строка уже даёт отступ снизу. */
val RowsPadding = PaddingValues(start = ChaiSpace.s5, end = ChaiSpace.s5, top = ChaiSpace.s5, bottom = ChaiSpace.s2)
val RowsOnlyPadding = PaddingValues(horizontal = ChaiSpace.s5, vertical = ChaiSpace.s2)

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = ChaiType.label, color = ChaiColors.inkSoft, modifier = modifier.padding(bottom = ChaiSpace.s1).semantics { heading() })
}

/** Точка цвета типа. Всегда рядом со словом: одна она ничего не сообщает. */
@Composable
fun TypeDot(type: TeaType, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).background(type.colors.dot, ChaiShape.pill))
}

/** Фишка фильтра: видно 40, нажимается 48. */
@Composable
fun ChaiChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dot: TeaType? = null) {
    Box(
        modifier
            .heightIn(min = ChaiSize.touch)
            .selectable(selected = selected, role = Role.RadioButton, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ChipFace(text, selected, dot) }
}

/** Готовый ответ под полем: выглядит как фишка, но ничего не держит выбранным. */
@Composable
fun SuggestChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = ChaiSize.touch).clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ChipFace(text, selected = false, dot = null) }
}

@Composable
private fun ChipFace(text: String, selected: Boolean, dot: TeaType?) {
    Row(
        Modifier
            .heightIn(min = ChaiSize.chip)
            .background(if (selected) ChaiColors.ink else ChaiColors.surface, ChaiShape.pill)
            .border(1.dp, if (selected) ChaiColors.ink else ChaiColors.outline, ChaiShape.pill)
            .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s1),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) TypeDot(dot)
        Text(text, style = ChaiType.label, color = if (selected) ChaiColors.surface else ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ярлычок вкуса: только читается, не нажимается. */
@Composable
fun ChaiTag(text: String) {
    Text(
        text,
        style = ChaiType.caption,
        color = ChaiColors.ink,
        modifier = Modifier
            .border(1.dp, ChaiColors.line, ChaiShape.pill)
            .padding(horizontal = ChaiSpace.s3, vertical = ChaiSpace.s1),
    )
}

/** Содержимое шторки «что случилось»: питомец, заголовок, одна мысль, действие и запасной выход. */
@Composable
fun StateSheet(picture: @Composable () -> Unit, title: String, text: String, main: String, onMain: () -> Unit, spare: String, onSpare: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
        picture()
        Text(title, style = ChaiType.title, color = ChaiColors.ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        ChaiButton(main, onMain, Modifier.fillMaxWidth().padding(top = ChaiSpace.s2))
        ChaiButton(spare, onSpare, kind = ChaiButtonKind.Text)
    }
}

/** Пустой экран: кот, заголовок и что делать. */
@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    picture: @Composable () -> Unit = {},
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = ChaiSpace.s8, vertical = ChaiSpace.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3, Alignment.CenterVertically),
    ) {
        picture()
        Text(title, style = ChaiType.title, color = ChaiColors.ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        action()
    }
}
