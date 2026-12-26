package app.chaiapp.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType

/** Какую клавиатуру открыть. */
enum class Keys { Text, Link, Whole, Decimal, Seconds }

/**
 * Ввод текста. Набранное живёт в самом поле, поэтому курсор не скачет, а наружу уходит через [onChange].
 * [value] меняет поле, только если текст сменили снаружи: выбрали тип, стёрли поиск.
 */
@Composable
private fun ChaiInput(
    value: String,
    onChange: (String) -> Unit,
    options: KeyboardOptions,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    onAction: (() -> Unit)? = null,
    decoration: @Composable (@Composable () -> Unit) -> Unit,
) {
    val state = remember { TextFieldState(value) }
    val sent = remember { arrayOf(value) }
    val send by rememberUpdatedState(onChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect {
            if (it != sent[0]) {
                sent[0] = it
                send(it)
            }
        }
    }
    LaunchedEffect(value) {
        if (value != sent[0]) {
            sent[0] = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    BasicTextField(
        state = state,
        modifier = modifier,
        textStyle = ChaiType.body.copy(color = ChaiColors.ink),
        cursorBrush = SolidColor(ChaiColors.accentInk),
        keyboardOptions = options,
        onKeyboardAction = onAction?.let { action -> KeyboardActionHandler { action() } },
        lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = lines),
        decorator = { decoration(it) },
    )
}

/** Поле ввода. [error] важнее [hint]: место под полем одно. */
@Composable
fun ChaiField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    error: String? = null,
    keys: Keys = Keys.Text,
    lines: Int = 1,
    focus: FocusRequester? = null,
    onLeave: () -> Unit = {},
    onDone: (() -> Unit)? = null,
    /** Поле заполнил ИИ: у подписи листик. */
    ai: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        FieldLabel(label, ai)
        ChaiInput(
            value, onChange,
            lines = lines,
            options = KeyboardOptions(
                capitalization = if (keys == Keys.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                keyboardType = when (keys) {
                    Keys.Text -> KeyboardType.Text
                    Keys.Link -> KeyboardType.Uri
                    Keys.Whole -> KeyboardType.Number
                    Keys.Decimal -> KeyboardType.Decimal
                    // У цифровой клавиатуры многих телефонов нет запятой, у телефонной она есть
                    Keys.Seconds -> KeyboardType.Phone
                },
                imeAction = if (lines > 1) ImeAction.Default else if (onDone != null) ImeAction.Done else ImeAction.Next,
            ),
            onAction = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .onFocusChanged {
                    if (focused && !it.isFocused) onLeave()
                    focused = it.isFocused
                }
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                },
        ) { input ->
            FieldBox(focused = focused, error = error != null) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = ChaiType.body, color = ChaiColors.inkSoft)
                    input()
                }
            }
        }
        FieldHint(hint, error)
    }
}

/** Что предложить под полем: пусто, последние; набирают, подходящие; имя вписано целиком, ничего. */
fun suggestions(all: List<String>, typed: String): List<String> {
    val text = typed.trim()
    if (all.any { it.equals(text, ignoreCase = true) }) return emptyList()
    return all.filter { it.contains(text, ignoreCase = true) }.take(MAX_SUGGESTIONS)
}

/** Готовые ответы под полем: касание вписывает. Нечего предложить, места не занимают. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestChips(all: List<String>, typed: String, onPick: (String) -> Unit) {
    val shown = suggestions(all, typed)
    if (shown.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) { shown.forEach { name -> SuggestChip(name) { onPick(name) } } }
}

/** Поле, которое открывает список. */
@Composable
fun ChaiSelect(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    leading: (@Composable () -> Unit)? = null,
    ai: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        FieldLabel(label, ai)
        FieldBox(
            focused = false,
            error = false,
            modifier = Modifier.clip(ChaiShape.field).clickable(role = Role.DropdownList, onClick = onClick),
        ) {
            if (leading != null) leading()
            Text(
                value ?: placeholder,
                style = ChaiType.body,
                color = if (value == null) ChaiColors.inkSoft else ChaiColors.ink,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(R.drawable.ic_down), null, Modifier.size(18.dp), tint = ChaiColors.inkSoft)
        }
        FieldHint(hint, null)
    }
}

/** Поиск по полке. */
@Composable
fun ChaiSearch(value: String, onChange: (String) -> Unit, label: String, clearLabel: String, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    ChaiInput(
        value, onChange,
        options = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
    ) { input ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = ChaiSize.touch)
                .background(ChaiColors.surfaceHigh, ChaiShape.pill)
                .border(if (focused) 2.dp else 1.dp, if (focused) ChaiColors.ink else ChaiColors.outline, ChaiShape.pill)
                .padding(start = ChaiSpace.s4),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.inkSoft)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(label, style = ChaiType.body, color = ChaiColors.inkSoft)
                input()
            }
            if (value.isNotEmpty()) ChaiIconButton(R.drawable.ic_close, clearLabel, { onChange("") }, plain = true)
        }
    }
}

/** Два коротких поля рядом. Крупный шрифт или узкое окно: друг под другом. */
@Composable
fun FieldPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    val column = 124.dp * LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= column * 2 + ChaiSpace.s3) {
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        }
    }
}

/** [ai]: листик у того, что заполнил ИИ. */
@Composable
fun FieldLabel(text: String, ai: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s1), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = ChaiType.label, color = ChaiColors.ink, modifier = Modifier.weight(1f, fill = false))
        if (ai) Image(ImageBitmap.imageResource(R.drawable.leaf_2), stringResource(R.string.ai_filled), Modifier.size(20.dp))
    }
}

/**
 * Поле ключа: закрыто точками, глаз справа показывает. Набранное живёт только в [state]
 * и не попадает в сохранённое состояние экрана.
 */
@Composable
fun SecretField(label: String, state: TextFieldState, placeholder: String, showLabel: String, hideLabel: String, hint: String? = null, error: String? = null) {
    var focused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        FieldLabel(label)
        FieldBox(focused, error != null) {
            Box(Modifier.weight(1f)) {
                if (state.text.isEmpty()) Text(placeholder, style = ChaiType.body, color = ChaiColors.inkSoft)
                BasicSecureTextField(
                    state = state,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics {
                        contentDescription = label
                        if (error != null) error(error)
                    },
                    textStyle = ChaiType.body.copy(color = ChaiColors.ink),
                    cursorBrush = SolidColor(ChaiColors.accentInk),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                )
            }
            Box(
                Modifier.size(ChaiSize.icon).clickable(role = Role.Button) { shown = !shown }.semantics { contentDescription = if (shown) hideLabel else showLabel },
            ) { Icon(painterResource(if (shown) R.drawable.ic_eye_off else R.drawable.ic_eye), null, tint = ChaiColors.inkSoft) }
        }
        FieldHint(hint, error)
    }
}

@Composable
private fun FieldHint(hint: String?, error: String?) {
    val text = error ?: hint
    if (!text.isNullOrEmpty()) Text(text, style = ChaiType.caption, color = if (error != null) ChaiColors.danger else ChaiColors.inkSoft)
}

@Composable
private fun FieldBox(
    focused: Boolean,
    error: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val color = if (error) ChaiColors.danger else if (focused) ChaiColors.ink else ChaiColors.outline
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ChaiSize.main)
            .background(ChaiColors.surfaceHigh, ChaiShape.field)
            .border(if (error || focused) 2.dp else 1.dp, color, ChaiShape.field)
            .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private const val MAX_SUGGESTIONS = 4
