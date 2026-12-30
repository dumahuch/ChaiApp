package app.chaiapp.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.tea.left
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiMotion
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType

/** Название слева, значение справа. Вместе не помещаются: значение уходит вниз, к правому краю. */
@Composable
fun SplitRow(modifier: Modifier = Modifier, leftMin: Dp = ChaiSize.stepper, gap: Dp = ChaiSpace.s4, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Layout(
        content = {
            Column { left() }
            Row(verticalAlignment = Alignment.CenterVertically) { right() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { (start, end), constraints ->
        val width = constraints.maxWidth
        val space = gap.roundToPx()
        val value = end.measure(Constraints(maxWidth = width))
        // Не уже самого длинного слова: иначе оно рвётся посередине
        val wanted = maxOf(start.minIntrinsicWidth(Constraints.Infinity), minOf(start.maxIntrinsicWidth(Constraints.Infinity), leftMin.roundToPx()))
        val oneLine = value.width == 0 || wanted + space + value.width <= width
        val room = if (oneLine && value.width > 0) width - space - value.width else width
        val label = start.measure(Constraints(maxWidth = room))
        if (oneLine) {
            val height = maxOf(label.height, value.height, constraints.minHeight)
            layout(width, height) {
                label.placeRelative(0, (height - label.height) / 2)
                value.placeRelative(width - value.width, (height - value.height) / 2)
            }
        } else {
            val body = label.height + value.height
            val height = maxOf(body, constraints.minHeight)
            layout(width, height) {
                label.placeRelative(0, (height - body) / 2)
                value.placeRelative(width - value.width, (height - body) / 2 + label.height)
            }
        }
    }
}

/** Тонкая черта над строкой. */
fun Modifier.topLine(show: Boolean = true) =
    if (show) drawBehind { drawLine(ChaiColors.line, Offset.Zero, Offset(size.width, 0f), ChaiSize.hairline.toPx()) } else this

private fun Modifier.rowFrame(first: Boolean) = topLine(!first)
private fun Modifier.rowSize() = heightIn(min = ChaiSize.touch).padding(vertical = ChaiSpace.s1)

/**
 * Строка листа. С [onClick] нажимается вся. [first]: без черты сверху. [aside]: мелко сразу после названия.
 * [picture] стоит перед значением, [mark] после него.
 */
@Composable
fun ChaiRow(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    value: String? = null,
    first: Boolean = false,
    danger: Boolean = false,
    ai: Boolean = false,
    aside: String? = null,
    soft: Boolean = false,
    picture: (@Composable () -> Unit)? = null,
    mark: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    SplitRow(
        modifier = modifier
            .rowFrame(first)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .rowSize(),
        left = { RowTitle(title, caption, danger, ai, aside) },
        right = {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
                picture?.invoke()
                if (!value.isNullOrEmpty()) {
                    Text(
                        value, style = ChaiType.strong, color = if (soft) ChaiColors.inkSoft else ChaiColors.ink,
                        textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false),
                    )
                }
                mark?.invoke()
                if (onClick != null && !danger) RowIcon(R.drawable.ic_chevron)
            }
        },
    )
}

@Composable
private fun RowTitle(title: String, caption: String?, danger: Boolean = false, ai: Boolean = false, aside: String? = null) {
    Column {
        if (aside == null) {
            FieldLabel(title, ai, row = true, color = if (danger) ChaiColors.danger else ChaiColors.ink)
        } else {
            Text(
                buildAnnotatedString {
                    append(title)
                    withStyle(ChaiType.caption.toSpanStyle().copy(color = ChaiColors.inkSoft)) { append(" $aside") }
                },
                style = ChaiType.body, color = ChaiColors.ink,
            )
        }
        if (!caption.isNullOrEmpty()) Text(caption, style = ChaiType.caption, color = ChaiColors.inkSoft)
    }
}

@Composable
private fun RowIcon(icon: Int, modifier: Modifier = Modifier) =
    Icon(painterResource(icon), null, modifier.size(ChaiSize.iconSmall), tint = ChaiColors.inkSoft)

/** Стрелка вниз поворачивается, когда раскрыто. */
@Composable
private fun FoldIcon(open: Boolean) {
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(ChaiMotion.TAP), label = "fold")
    RowIcon(R.drawable.ic_down, Modifier.rotate(turn))
}

private fun Modifier.foldable(open: Boolean, onToggle: () -> Unit) = this
    .semantics { if (open) collapse { onToggle(); true } else expand { onToggle(); true } }
    .clickable(role = Role.Button, onClick = onToggle)

/** Короткая пометка со значком. Касание раскрывает пояснение тут же, ничего не заслоняя. */
@Composable
fun MoreNote(title: String, more: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().topLine()) {
        Row(
            Modifier.fillMaxWidth().foldable(open) { open = !open }.heightIn(min = ChaiSize.touch),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIcon(R.drawable.ic_info)
            Text(title, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.weight(1f, fill = false))
        }
        if (open) Text(more, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(bottom = ChaiSpace.s3))
    }
}

/** Строка с переключателем: нажимается вся. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, caption: String? = null, first: Boolean = false) {
    SplitRow(
        modifier = Modifier.rowFrame(first).toggleable(value = checked, role = Role.Switch, onValueChange = onChange).rowSize(),
        left = { RowTitle(title, caption) },
        right = { Switch(checked) },
    )
}

/** Переключатель. Включён: залит ink, как всё выбранное. */
@Composable
private fun Switch(on: Boolean) {
    Box(
        Modifier
            .size(width = ChaiSize.switchWidth, height = ChaiSize.switchHeight)
            .background(if (on) ChaiColors.ink else ChaiColors.surface, ChaiShape.pill)
            .border(ChaiSize.stroke, if (on) ChaiColors.ink else ChaiColors.outline, ChaiShape.pill),
    ) {
        Box(
            Modifier
                .align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = if (on) ChaiSpace.s1 else ChaiSpace.s2)
                .size(if (on) ChaiSize.switchOn else ChaiSize.switchOff)
                .background(if (on) ChaiColors.surface else ChaiColors.outline, ChaiShape.pill),
        )
    }
}

/** Рисунок или значок слева, за ним название с пояснением. */
@Composable
private fun WithPicture(picture: (@Composable () -> Unit)?, title: String, caption: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
        picture?.invoke()
        RowTitle(title, caption)
    }
}

/** Строка выбора: галочка у выбранного. */
@Composable
fun PickRow(title: String, selected: Boolean, onClick: () -> Unit, caption: String? = null, first: Boolean = false, picture: (@Composable () -> Unit)? = null) {
    SplitRow(
        modifier = Modifier.rowFrame(first).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).rowSize(),
        left = { WithPicture(picture, title, caption) },
        right = { if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.ink) },
    )
}

/** Строка со значком слева: действие в шторке. [iconRoom]: сколько места под значок, чтобы название встало вровень с соседними. */
@Composable
fun ActionRow(icon: Int, title: String, onClick: () -> Unit, first: Boolean = false, caption: String? = null, iconRoom: Dp = ChaiSize.icon) =
    PictureRow(title, onClick, first, caption) {
        Box(Modifier.width(iconRoom), contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.ink) }
    }

/** То же с рисунком вместо значка. */
@Composable
fun PictureRow(title: String, onClick: () -> Unit, first: Boolean = false, caption: String? = null, picture: @Composable () -> Unit) {
    SplitRow(
        modifier = Modifier.rowFrame(first).clickable(role = Role.Button, onClick = onClick).rowSize(),
        left = { WithPicture(picture, title, caption) },
        right = { RowIcon(R.drawable.ic_chevron) },
    )
}

/** Раскрывающаяся строка: стрелка вниз, содержимое тут же под ней. [value]: коротко, что внутри, пока закрыто. */
@Composable
fun FoldRow(title: String, open: Boolean, onToggle: () -> Unit, value: String? = null, soft: Boolean = false, content: @Composable () -> Unit) {
    SplitRow(
        Modifier.foldable(open, onToggle).rowSize(),
        left = { RowTitle(title, null) },
        right = {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
                if (!open && !value.isNullOrEmpty()) {
                    Text(
                        value, style = if (soft) ChaiType.body else ChaiType.strong, color = if (soft) ChaiColors.inkSoft else ChaiColors.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                }
                FoldIcon(open)
            }
        },
    )
    if (open) content()
}

/** Дело за пределами приложения: номер и что сделать. */
@Composable
fun NumberedStep(number: Int, text: String, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
        Text(number.toString(), style = ChaiType.strong, color = ChaiColors.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = ChaiSize.leaf))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
            Text(text, style = ChaiType.body, color = ChaiColors.ink)
            extra()
        }
    }
}

/** Адрес сайта: касание копирует. */
@Composable
fun AddressChip(address: String, label: String, onCopy: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = ChaiSize.touch)
            .clickable(role = Role.Button, onClickLabel = label, interactionSource = null, indication = null, onClick = onCopy),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .heightIn(min = ChaiSize.pill)
                .border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill)
                .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s1),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(address, style = ChaiType.label, color = ChaiColors.ink, modifier = Modifier.weight(1f, fill = false))
            Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(ChaiSize.iconSmall), tint = ChaiColors.ink)
        }
    }
}

/** Строка пролива: пиала, подпись, время. Промывку и отдых не пьют, у них пиалы нет. */
@Composable
fun InfusionRow(
    first: Boolean,
    label: @Composable () -> Unit,
    time: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    picture: (@Composable () -> Unit)? = null,
) {
    SplitRow(
        modifier.rowFrame(first).rowSize(),
        left = {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                picture?.invoke()
                label()
            }
        },
        right = time,
    )
}
