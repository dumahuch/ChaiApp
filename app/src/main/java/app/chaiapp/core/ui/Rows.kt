package app.chaiapp.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType

/** Название слева, значение справа. Вместе не помещаются: значение уходит вниз, к правому краю. */
@Composable
fun SplitRow(modifier: Modifier = Modifier, leftMin: Dp = 140.dp, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Layout(
        content = {
            Column { left() }
            Row(verticalAlignment = Alignment.CenterVertically) { right() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { (start, end), constraints ->
        val width = constraints.maxWidth
        val gap = ChaiSpace.s4.roundToPx()
        val value = end.measure(Constraints(maxWidth = width))
        val wanted = minOf(start.maxIntrinsicWidth(Constraints.Infinity), leftMin.roundToPx())
        val oneLine = value.width == 0 || wanted + gap + value.width <= width
        val room = if (oneLine && value.width > 0) width - gap - value.width else width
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
    if (show) drawBehind { drawLine(ChaiColors.line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) } else this

/** Строка карточки. С [onClick] нажимается вся. [first]: без черты сверху. */
@Composable
fun ChaiRow(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    value: String? = null,
    first: Boolean = false,
    danger: Boolean = false,
    dot: TeaType? = null,
    picture: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    SplitRow(
        modifier = modifier
            .topLine(!first)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = ChaiSize.touch)
            .padding(vertical = ChaiSpace.s2),
        left = { RowTitle(title, caption, dot, danger) },
        right = {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
                picture?.invoke()
                if (!value.isNullOrEmpty()) {
                    Text(value, style = ChaiType.strong, color = ChaiColors.ink, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
                }
                if (onClick != null && !danger) RowIcon(R.drawable.ic_chevron)
            }
        },
    )
}

/** Короткая пометка со значком. Касание раскрывает пояснение тут же, ничего не заслоняя. */
@Composable
fun MoreNote(title: String, more: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .semantics { if (open) collapse { open = false; true } else expand { open = true; true } }
                .clickable(role = Role.Button) { open = !open }
                .heightIn(min = ChaiSize.touch),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.weight(1f, fill = false))
            Icon(
                painterResource(if (open) R.drawable.ic_down else R.drawable.ic_info),
                null,
                Modifier.size(20.dp).rotate(if (open) 180f else 0f),
                tint = ChaiColors.inkSoft,
            )
        }
        if (open) Text(more, style = ChaiType.caption, color = ChaiColors.inkSoft)
    }
}

/** Строка с переключателем: нажимается вся. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, caption: String? = null, first: Boolean = false) {
    SplitRow(
        modifier = Modifier
            .topLine(!first)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = ChaiSize.touch)
            .padding(vertical = ChaiSpace.s2),
        left = { RowTitle(title, caption, null, false) },
        right = { Switch(checked) },
    )
}

/** Переключатель из дизайн-кода: чёрный, не терракотовый. */
@Composable
private fun Switch(on: Boolean) {
    Box(
        Modifier
            .size(width = 52.dp, height = 32.dp)
            .background(if (on) ChaiColors.ink else ChaiColors.surfaceHigh, ChaiShape.pill)
            .border(2.dp, if (on) ChaiColors.ink else ChaiColors.outline, ChaiShape.pill),
    ) {
        Box(
            Modifier
                .align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = if (on) 4.dp else 8.dp)
                .size(if (on) 22.dp else 16.dp)
                .background(if (on) ChaiColors.surfaceHigh else ChaiColors.outline, ChaiShape.pill),
        )
    }
}

/** Строка выбора в шторке: галочка у выбранного. */
@Composable
fun PickRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    caption: String? = null,
    first: Boolean = false,
    dot: TeaType? = null,
    picture: (@Composable () -> Unit)? = null,
) {
    SplitRow(
        modifier = Modifier
            .topLine(!first)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = ChaiSize.touch)
            .padding(vertical = ChaiSpace.s2),
        left = {
            if (picture == null) {
                RowTitle(title, caption, dot, false)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                    picture()
                    RowTitle(title, caption, dot, false)
                }
            }
        },
        right = { if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = ChaiColors.ink) },
    )
}

/** Строка со значком слева: действие в шторке. */
@Composable
fun ActionRow(icon: Int, title: String, onClick: () -> Unit, first: Boolean = false, caption: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .topLine(!first)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = ChaiSize.touch)
            .padding(vertical = ChaiSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        RowTitle(title, caption, null, false)
    }
}

/** Раскрывающаяся строка карточки: стрелка вниз, содержимое тут же под ней. */
@Composable
fun FoldRow(title: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    SplitRow(
        Modifier
            .semantics { if (open) collapse { onToggle(); true } else expand { onToggle(); true } }
            .clickable(role = Role.Button, onClick = onToggle)
            .heightIn(min = ChaiSize.touch)
            .padding(vertical = ChaiSpace.s2),
        left = { Text(title, style = ChaiType.strong, color = ChaiColors.ink) },
        right = { Icon(painterResource(R.drawable.ic_down), null, Modifier.size(20.dp).rotate(if (open) 180f else 0f), tint = ChaiColors.inkSoft) },
    )
    if (open) content()
}

/** Дело за пределами приложения: номер в кружке и что сделать. */
@Composable
fun NumberedStep(number: Int, text: String, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
        val side = with(LocalDensity.current) { 28.dp * fontScale.coerceAtLeast(1f) }
        Box(Modifier.size(side).border(1.dp, ChaiColors.outline, ChaiShape.pill), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = ChaiType.label, color = ChaiColors.ink)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
            Text(text, style = ChaiType.body, color = ChaiColors.ink, modifier = Modifier.padding(top = 2.dp))
            extra()
        }
    }
}

/** Адрес сайта: касание копирует. */
@Composable
fun AddressChip(address: String, label: String, onCopy: () -> Unit) {
    Row(
        Modifier
            .clip(ChaiShape.field)
            .background(ChaiColors.surfaceHigh, ChaiShape.field)
            .border(1.dp, ChaiColors.outline, ChaiShape.field)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onCopy)
            .heightIn(min = ChaiSize.touch)
            .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(address, style = ChaiType.label, color = ChaiColors.ink, modifier = Modifier.weight(1f, fill = false))
        Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(18.dp), tint = ChaiColors.inkSoft)
    }
}

@Composable
private fun RowIcon(icon: Int) = Icon(painterResource(icon), null, Modifier.size(18.dp), tint = ChaiColors.inkSoft)

@Composable
private fun RowTitle(title: String, caption: String?, dot: TeaType?, danger: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
        if (dot != null) TypeDot(dot, Modifier.padding(top = with(LocalDensity.current) { (ChaiType.body.lineHeight.toDp() - 8.dp) / 2 }))
        Column {
            Text(title, style = ChaiType.body, color = if (danger) ChaiColors.danger else ChaiColors.ink)
            if (!caption.isNullOrEmpty()) Text(caption, style = ChaiType.caption, color = ChaiColors.inkSoft)
        }
    }
}

/** «−», число и «+». Число можно вписать: касание открывает шторку. */
@Composable
fun StepRow(
    title: String,
    value: String,
    lessLabel: String,
    moreLabel: String,
    typeLabel: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    onType: (() -> Unit)?,
    modifier: Modifier = Modifier,
    first: Boolean = false,
) {
    SplitRow(
        modifier = modifier.topLine(!first).heightIn(min = ChaiSize.touch).padding(vertical = ChaiSpace.s2),
        leftMin = 100.dp,
        left = { Text(title, style = ChaiType.body, color = ChaiColors.ink) },
        right = {
            Row(Modifier.offset(x = ChaiSpace.s1), verticalAlignment = Alignment.CenterVertically) {
                ChaiIconButton(R.drawable.ic_minus, lessLabel, onLess)
                val type = if (onType == null) Modifier else Modifier
                    .clip(ChaiShape.field)
                    .clickable(role = Role.Button, onClick = onType)
                    .semantics { contentDescription = typeLabel }
                Row(
                    type.heightIn(min = ChaiSize.touch).widthIn(min = 64.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        value,
                        style = ChaiType.strong,
                        color = ChaiColors.ink,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = if (onType == null) Modifier else Modifier.dottedUnderline(),
                    )
                }
                ChaiIconButton(R.drawable.ic_plus, moreLabel, onMore)
            }
        },
    )
}

/** Точки под числом: его можно вписать. */
private fun Modifier.dottedUnderline() = drawBehind {
    val step = 4.dp.toPx()
    val y = size.height + 1.dp.toPx()
    drawLine(
        ChaiColors.outline, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
        cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, step)),
    )
}

/** Строка пролива: рисунок, подпись, время. */
@Composable
fun InfusionRow(
    first: Boolean,
    picture: @Composable () -> Unit,
    label: @Composable () -> Unit,
    time: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().topLine(!first).heightIn(min = ChaiSize.touch).padding(vertical = ChaiSpace.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
    ) {
        Row(Modifier.widthIn(min = 40.dp), horizontalArrangement = Arrangement.Center) { picture() }
        SplitRow(left = label, right = time, leftMin = 110.dp)
    }
}
