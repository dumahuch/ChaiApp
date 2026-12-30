package app.chaiapp.core.ui

import android.content.ClipboardManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.chaiapp.R
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import kotlinx.coroutines.flow.filter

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
    /** Пояснение, нужное не всем: спрятано за значком «i». */
    info: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        if (info == null) FieldLabel(label, ai) else InfoLabel(label, ai, info)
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

/** Ссылка: пока пусто, под полем тихая кнопка «Вставить ссылку». */
@Composable
fun LinkField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    onPaste: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    info: String? = null,
    error: String? = null,
    focus: FocusRequester? = null,
    onLeave: () -> Unit = {},
    onDone: (() -> Unit)? = null,
) {
    Column(modifier) {
        ChaiField(label, value, onChange, placeholder = placeholder, info = info, error = error, keys = Keys.Link, focus = focus, onLeave = onLeave, onDone = onDone)
        // Кнопка без фона: сдвигаем, чтобы её текст встал по левому краю
        if (value.isEmpty()) ChaiButton(stringResource(R.string.ask_link_paste), onPaste, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text)
    }
}

/** Взять адрес сайта из скопированного. [onLink] получает null, если его там нет. */
@Composable
fun rememberLinkPaste(onLink: (String?) -> Unit): () -> Unit {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    return { onLink(linkIn(clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString())) }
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
                .background(ChaiColors.surface, ChaiShape.pill)
                .border(if (focused) ChaiSize.stroke else ChaiSize.hairline, if (focused) ChaiColors.ink else ChaiColors.outline, ChaiShape.pill)
                .padding(start = ChaiSpace.s4),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(ChaiSize.iconSmall), tint = ChaiColors.inkSoft)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(label, style = ChaiType.body, color = ChaiColors.inkSoft)
                input()
            }
            if (value.isNotEmpty()) ChaiIconButton(R.drawable.ic_close, clearLabel, { onChange("") }, tint = ChaiColors.inkSoft)
        }
    }
}

/** Два коротких поля рядом. Крупный шрифт или узкое окно: друг под другом. */
@Composable
fun FieldPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) = SideBySide(ChaiSize.fieldColumn, first, second)

/** Подпись. [ai]: листик у того, что заполнил ИИ. [row]: название строки листа, а не мелкая подпись над полем. */
@Composable
fun FieldLabel(text: String, ai: Boolean = false, row: Boolean = false, color: Color = if (row) ChaiColors.ink else ChaiColors.inkSoft) {
    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s1), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = if (row) ChaiType.body else ChaiType.caption, color = color, modifier = Modifier.weight(1f, fill = false))
        if (ai) Image(ImageBitmap.imageResource(R.drawable.leaf_2), stringResource(R.string.ai_filled), Modifier.size(ChaiSize.iconSmall))
    }
}

/** Подпись со значком «i»: касание раскрывает пояснение под ней. */
@Composable
private fun InfoLabel(text: String, ai: Boolean, info: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FieldLabel(text, ai) }
        // Значок не раздвигает строку: нажимается 48, а места занимает на высоту подписи
        Box(Modifier.size(width = ChaiSize.icon, height = ChaiSize.iconSmall), contentAlignment = Alignment.Center) {
            ChaiIconButton(R.drawable.ic_info, stringResource(R.string.info), { open = !open }, Modifier.requiredSize(ChaiSize.touch), tint = ChaiColors.inkSoft)
        }
    }
    if (open) Text(info, style = ChaiType.caption, color = ChaiColors.inkSoft)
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
            Box(Modifier.size(ChaiSize.icon), contentAlignment = Alignment.Center) {
                ChaiIconButton(
                    if (shown) R.drawable.ic_eye_off else R.drawable.ic_eye, if (shown) hideLabel else showLabel, { shown = !shown },
                    Modifier.requiredSize(ChaiSize.touch), tint = ChaiColors.inkSoft,
                )
            }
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
            .background(ChaiColors.surface, ChaiShape.field)
            .border(if (error || focused) ChaiSize.stroke else ChaiSize.hairline, color, ChaiShape.field)
            .padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private const val MAX_SUGGESTIONS = 4
