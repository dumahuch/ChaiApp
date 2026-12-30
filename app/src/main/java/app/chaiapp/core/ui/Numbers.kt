package app.chaiapp.core.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import kotlinx.coroutines.flow.first

/* Число в приложении правится одинаково: овал с «−» и «+», а касание самого числа открывает шторку, где его можно вписать. */

/**
 * Овал с числом. Видно 40, нажимается 48. [name]: что это за число, вслух.
 * [onType] null: вписать нельзя, только прибавить и убавить. [wide]: во всю ширину места, а не по числу.
 */
@Composable
fun Stepper(name: String, value: String, onLess: () -> Unit, onMore: () -> Unit, onType: (() -> Unit)?, modifier: Modifier = Modifier, wide: Boolean = false) {
    Box(modifier.heightIn(min = ChaiSize.touch), contentAlignment = Alignment.Center) {
        Row(
            (if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(min = ChaiSize.stepper))
                .heightIn(min = ChaiSize.pill)
                .border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(R.drawable.ic_minus, stringResource(R.string.step_less, name), onLess)
            val label = stringResource(R.string.type_number, name, value)
            val type = if (onType == null) Modifier else Modifier
                .clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onType)
                .semantics { contentDescription = label }
            Box((if (wide) Modifier.weight(1f) else Modifier).then(type).heightIn(min = ChaiSize.pill).widthIn(min = ChaiSpace.s8), contentAlignment = Alignment.Center) {
                Text(value, style = ChaiType.strong, color = ChaiColors.ink, textAlign = TextAlign.Center, maxLines = 1)
            }
            StepButton(R.drawable.ic_plus, stringResource(R.string.step_more, name), onMore)
        }
    }
}

@Composable
private fun StepButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(ChaiSize.pill)
            .clip(ChaiShape.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(ChaiSize.iconSmall), tint = ChaiColors.ink) }
}

/** Строка листа с овалом справа. [ai]: значение заполнил ИИ. */
@Composable
fun StepRow(
    title: String,
    value: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    onType: (() -> Unit)?,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    ai: Boolean = false,
) {
    SplitRow(
        modifier = modifier.topLine(!first).heightIn(min = ChaiSize.touch).padding(vertical = ChaiSpace.s1),
        left = { FieldLabel(title, ai, row = true) },
        right = { Stepper(title, value, onLess, onMore, onType) },
    )
}

/** Подпись и овал под ней во всю ширину: два таких стоят рядом. */
@Composable
fun StepColumn(title: String, value: String, onLess: () -> Unit, onMore: () -> Unit, onType: (() -> Unit)?, modifier: Modifier = Modifier, ai: Boolean = false) {
    Column(modifier) {
        FieldLabel(title, ai)
        Stepper(title, value, onLess, onMore, onType, wide = true)
    }
}

/** Две части рядом поровну. Каждой не хватает [column] (она растёт со шрифтом): друг под другом. */
@Composable
fun SideBySide(column: Dp, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit, gap: Dp = ChaiSpace.s3) {
    val need = column * LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= need * 2 + ChaiSpace.s3) {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Что вписывают в шторке: вопрос, подпись поля, прежнее число и пределы. */
class NumberAsk(val question: String, val label: String, val now: String, val range: ClosedFloatingPointRange<Double>, val decimal: Boolean = false)

/** Вписать число. Прежнее стоит подсказкой, стирать его не нужно. */
@Composable
fun ColumnScope.NumberSheet(ask: NumberAsk, onDone: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val value = parseNumber(text)?.takeIf { it in ask.range && (ask.decimal || it % 1.0 == 0.0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetTitle(ask.question)
    ChaiField(
        ask.label,
        text,
        { text = it.take(6) },
        placeholder = ask.now,
        hint = stringResource(R.string.error_between, numberText(ask.range.start), numberText(ask.range.endInclusive)),
        keys = if (ask.decimal) Keys.Decimal else Keys.Whole,
        focus = focus,
        onDone = { value?.let(onDone) },
    )
    ChaiButton(stringResource(R.string.done), { value?.let(onDone) }, Modifier.padding(top = ChaiSpace.s4).fillMaxWidth(), enabled = value != null)
}
