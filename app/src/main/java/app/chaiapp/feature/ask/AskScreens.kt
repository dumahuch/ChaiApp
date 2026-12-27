package app.chaiapp.feature.ask

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.tea.linkOf
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ActionRow
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DockButtonWidth
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.EmptyState
import app.chaiapp.core.ui.FieldPair
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.dashedFrame
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.File
import kotlinx.coroutines.delay

/** Два места для снимка: упаковка и сам чай. */
enum class Shot { Pack, Leaf }

class AskActions(
    val onName: (String) -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onCamera: (Shot) -> Unit = {},
    val onGallery: (Shot) -> Unit = {},
    val onRemove: (Shot) -> Unit = {},
    /** Вставить ссылку из буфера обмена. */
    val onPasteLink: () -> Unit = {},
    val onPicture: (PictureKind) -> Unit = {},
    val onFill: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

/** Куда идти с чайницы: снять упаковку или заполнить самому. */
@Composable
fun AddSheet(onPhoto: () -> Unit, onManual: () -> Unit) {
    SheetTitle(stringResource(R.string.add_tea))
    ActionRow(R.drawable.ic_camera, stringResource(R.string.add_photo), onPhoto, first = true, caption = stringResource(R.string.add_photo_note))
    ActionRow(R.drawable.ic_pen, stringResource(R.string.add_manual), onManual, caption = stringResource(R.string.add_manual_note))
}

/** Чего не хватает для запроса. Null: можно отправлять. */
fun askProblem(form: FormState): Int? = when {
    linkOf(form.ask.link) == null -> R.string.ask_link_bad
    form.ask.pack == null && form[Field.Name].isBlank() && form.ask.link.isBlank() -> R.string.ask_need
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskScreen(form: FormState, ai: AiUi, photo: (String) -> File, importing: Boolean, actions: AskActions) {
    val problem = askProblem(form)
    var choosing by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalFocusManager.current
    val typing = WindowInsets.isImeVisible
    val dock: @Composable ColumnScope.() -> Unit = {
        ChaiButton(stringResource(R.string.ask_fill), actions.onFill, DockButtonWidth, enabled = problem == null && !importing)
        Text(stringResource(problem ?: R.string.ask_sent), style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
    }
    Box(Modifier.fillMaxSize().paper()) {
        DockScreen(dock.takeUnless { typing }) { bottom ->
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = ChaiSize.contentMax)
                    .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, bottom = if (typing) ChaiSpace.s4 else bottom + ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            ) {
                Head(stringResource(R.string.new_tea), actions.onCancel)
                ChaiCard(gap = ChaiSpace.s4) {
                    Box(Modifier.tourAnchor("ask-shots", 14.dp)) {
                        FieldPair(
                            { Slot(Shot.Pack, form.ask.pack, photo, importing, actions, it) },
                            { Slot(Shot.Leaf, form.ask.leaf, photo, importing, actions, it) },
                        )
                    }
                    ChaiField(stringResource(R.string.ask_name), form[Field.Name], actions.onName, placeholder = stringResource(R.string.field_name_example))
                    Column {
                        ChaiField(
                            stringResource(R.string.ask_link), form.ask.link, actions.onLink,
                            placeholder = stringResource(R.string.ask_link_example), hint = stringResource(R.string.ask_link_hint), keys = Keys.Link,
                        )
                        if (form.ask.link.isEmpty()) {
                            // Кнопка без фона: сдвигаем, чтобы её текст встал по левому краю
                            ChaiButton(stringResource(R.string.ask_link_paste), actions.onPasteLink, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text)
                        }
                    }
                }
                ChaiCard(padding = RowsOnlyPadding) {
                    if (ai.prefs.draw) {
                        val kind = form.ask.shown
                        ChaiRow(
                            stringResource(R.string.picture_row), caption = stringResource(kind.note(form.ask)), value = stringResource(if (kind == PictureKind.Ready) R.string.picture_ready_short else kind.label), first = true,
                            onClick = {
                                keyboard.clearFocus()
                                choosing = true
                            },
                        )
                    }
                    if (ai.prefs.pay == AiPay.After) {
                        ChaiRow(stringResource(R.string.ai_spent_month), value = stringResource(R.string.money_of, moneyText(ai.spent), ai.prefs.limit.toString()), first = !ai.prefs.draw)
                    } else {
                        ChaiRow(
                            stringResource(R.string.ask_balance), caption = pluralStringResource(R.plurals.ai_teas_short, ai.teasLeft, ai.teasLeft),
                            value = stringResource(R.string.money_about, moneyText(ai.prefs.balance)), first = !ai.prefs.draw,
                        )
                    }
                }
            }
        }
    }
    if (choosing) {
        ChaiSheet({ choosing = false }) {
            PictureSheet(form.ask) {
                choosing = false
                actions.onPicture(it)
            }
        }
    }
}

private val PictureKind.label: Int
    get() = when (this) {
        PictureKind.Pack -> R.string.picture_pack
        PictureKind.Tea -> R.string.picture_tea
        PictureKind.Ready -> R.string.picture_ready
    }

/** Из чего выйдет картинка и платная ли она. */
private fun PictureKind.note(ask: AskData): Int = when (this) {
    PictureKind.Pack -> R.string.picture_pack_note
    PictureKind.Tea -> if (ask.leaf != null) R.string.picture_tea_photo_note else R.string.picture_tea_type_note
    PictureKind.Ready -> R.string.picture_ready_note
}

/** Какая картинка встанет в коллекцию. Чего выбрать нельзя, того в списке нет. */
@Composable
fun PictureSheet(ask: AskData, onPick: (PictureKind) -> Unit) {
    SheetTitle(stringResource(R.string.picture_title), if (ask.pack == null) stringResource(R.string.picture_need_pack) else null)
    PictureKind.entries.filter { it != PictureKind.Pack || ask.pack != null }.forEachIndexed { index, kind ->
        PickRow(stringResource(kind.label), kind == ask.shown, { onPick(kind) }, stringResource(kind.note(ask)), first = index == 0)
    }
}

@Composable
private fun Head(title: String, onCancel: (() -> Unit)?) {
    SplitRow(
        Modifier.heightIn(min = 72.dp).padding(vertical = ChaiSpace.s3),
        left = { Text(title, style = ChaiType.title, color = ChaiColors.ink, modifier = Modifier.semantics { heading() }) },
        right = { if (onCancel != null) ChaiButton(stringResource(R.string.cancel), onCancel, kind = ChaiButtonKind.Text) },
    )
}

/** Место под снимок: пусто, нажми и сними; снято, видно и можно убрать. */
@Composable
private fun Slot(shot: Shot, name: String?, photo: (String) -> File, importing: Boolean, actions: AskActions, modifier: Modifier) {
    val pack = shot == Shot.Pack
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (name != null) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(ChaiShape.field)) {
                TeaPhoto(null, photo(name), 480, Modifier.fillMaxSize(), stringResource(if (pack) R.string.ask_pack_photo else R.string.ask_leaf_photo))
                ChaiIconButton(R.drawable.ic_close, stringResource(R.string.ask_remove_photo), { actions.onRemove(shot) }, Modifier.align(Alignment.TopEnd))
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .clip(ChaiShape.field)
                    .background(ChaiColors.surfaceHigh)
                    .dashedFrame()
                    .clickable(enabled = !importing, role = Role.Button) { actions.onCamera(shot) }
                    .padding(ChaiSpace.s3),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2, Alignment.CenterVertically),
            ) {
                Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.ink)
                val text = if (importing) R.string.photo_loading else if (pack) R.string.ask_pack else R.string.ask_leaf
                Text(stringResource(text), style = ChaiType.label, color = ChaiColors.ink, textAlign = TextAlign.Center)
            }
        }
        Text(
            stringResource(if (pack) R.string.ask_pack_note else R.string.ask_leaf_note), style = ChaiType.caption, color = ChaiColors.inkSoft,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = ChaiSpace.s1),
        )
        if (name == null) ChaiButton(stringResource(R.string.ask_from_gallery), { actions.onGallery(shot) }, kind = ChaiButtonKind.Text, enabled = !importing)
    }
}

/* Ожидание */

private class Scene(val picture: Int, val text: Int, val live: Int? = null)

private val scenes = listOf(
    Scene(R.drawable.monkey_wait, R.string.wait_1, R.raw.monkey_live),
    Scene(R.drawable.monkey_climb, R.string.wait_2),
    Scene(R.drawable.monkey_wait, R.string.wait_3, R.raw.monkey_live),
    Scene(R.drawable.monkey_climb, R.string.wait_4),
    Scene(R.drawable.monkey_wait, R.string.wait_5, R.raw.monkey_live),
    Scene(R.drawable.monkey_market, R.string.wait_6),
    Scene(R.drawable.monkey_count, R.string.wait_7),
    Scene(R.drawable.monkey_climb, R.string.wait_8),
    Scene(R.drawable.monkey_write, R.string.wait_9),
)

/** Ждём ответ. Шаги идут по часам: сервис о ходе дела не сообщает, поэтому последний шаг ждёт сам ответ. */
@Composable
fun WaitScreen(title: String, pack: Boolean, link: Boolean, onCancel: () -> Unit, firstScene: Int? = null) {
    val steps = listOfNotNull(R.string.wait_pack.takeIf { pack }, R.string.wait_link.takeIf { link }, R.string.wait_recall, R.string.wait_card)
    var step by rememberSaveable { mutableIntStateOf(0) }
    var long by rememberSaveable { mutableStateOf(false) }
    var scene by rememberSaveable { mutableIntStateOf(firstScene ?: scenes.indices.random()) }
    LaunchedEffect(Unit) {
        while (step < steps.lastIndex) {
            delay(STEP_MS)
            step++
        }
        delay(LONG_MS)
        long = true
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(SCENE_MS)
            scene = (scene + 1) % scenes.size
        }
    }
    Plain(title, onCancel) {
        val now = scenes[scene]
        if (LocalPets.current) Pet(now.picture, 250.dp, stringResource(R.string.monkey), live = now.live)
        Text(
            stringResource(if (LocalPets.current) now.text else R.string.wait_plain), style = ChaiType.title, color = ChaiColors.ink, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Column(
            Modifier.padding(top = ChaiSpace.s2).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
        ) {
            steps.forEachIndexed { index, text ->
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                    val leaf = if (index < step) R.drawable.leaf_2 else if (index == step) R.drawable.leaf_1 else R.drawable.leaf_0
                    Image(ImageBitmap.imageResource(leaf), null, Modifier.size(26.dp), alpha = if (index > step) 0.6f else 1f)
                    Text(stringResource(text), style = if (index == step) ChaiType.strong else ChaiType.body, color = if (index > step) ChaiColors.inkSoft else ChaiColors.ink)
                }
            }
        }
        if (long) Text(stringResource(R.string.wait_long), style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Plain(title: String, onCancel: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().paper()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = ChaiSize.contentMax)
                .padding(horizontal = ChaiSpace.s4),
        ) {
            Head(title, onCancel)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s4),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
                    content = content,
                )
            }
        }
    }
}

/* Ошибки */

/** Что делать с ошибкой, кроме «заполнить вручную». */
enum class ErrorFix { Retry, NewKey, Reshoot, NewShot }

private class ErrorText(val picture: Int, val title: Int, val text: Int, val fix: ErrorFix, val description: Int = R.string.err_picture)

private val AiError.shown: ErrorText
    get() = when (this) {
        AiError.Network -> ErrorText(R.drawable.monkey_string, R.string.err_net, R.string.err_net_text, ErrorFix.Retry)
        AiError.Slow -> ErrorText(R.drawable.monkey_phone, R.string.err_slow, R.string.err_slow_text, ErrorFix.Retry)
        AiError.Busy -> ErrorText(R.drawable.monkey_phone, R.string.err_slow, R.string.err_busy_text, ErrorFix.Retry)
        AiError.Model -> ErrorText(R.drawable.monkey_phone, R.string.err_slow, R.string.err_model_text, ErrorFix.Retry)
        AiError.Answer -> ErrorText(R.drawable.monkey_phone, R.string.err_answer, R.string.err_answer_text, ErrorFix.Retry)
        AiError.BadKey -> ErrorText(R.drawable.monkey_key, R.string.err_key, R.string.err_key_text, ErrorFix.NewKey)
        AiError.Billing -> ErrorText(R.drawable.monkey_market, R.string.err_billing, R.string.err_billing_text, ErrorFix.Retry)
        AiError.Limit -> ErrorText(R.drawable.monkey_sand, R.string.err_limit, R.string.err_limit_text, ErrorFix.Retry)
        AiError.Unreadable -> ErrorText(R.drawable.monkey_blur, R.string.err_read, R.string.err_read_text, ErrorFix.Reshoot)
        AiError.Lost -> ErrorText(R.drawable.rabbit_leaf, R.string.err_lost, R.string.err_lost_text, ErrorFix.Retry, R.string.err_lost_picture)
        AiError.LostDraft -> ErrorText(R.drawable.cat_wrapper, R.string.err_draft, R.string.err_draft_text, ErrorFix.NewShot, R.string.err_draft_picture)
    }

@Composable
fun ErrorScreen(title: String, error: AiError, onFix: (ErrorFix) -> Unit, spare: Int, onSpare: () -> Unit) {
    val shown = error.shown
    Plain(title, null) {
        EmptyState(
            stringResource(shown.title), stringResource(shown.text),
            picture = { Pet(shown.picture, 220.dp, stringResource(shown.description)) },
            action = {
                val fix = when (shown.fix) {
                    ErrorFix.Retry -> R.string.err_retry
                    ErrorFix.NewKey -> R.string.ai_new_key
                    ErrorFix.Reshoot -> R.string.err_reshoot
                    ErrorFix.NewShot -> R.string.err_new_shot
                }
                ChaiButton(stringResource(fix), { onFix(shown.fix) }, Modifier.padding(top = ChaiSpace.s2), ChaiButtonKind.Second)
                ChaiButton(stringResource(spare), onSpare, kind = ChaiButtonKind.Text)
            },
        )
    }
}

/** Повреждённый черновик с полки: запрос никто не отправлял, про деньги тут ни слова. Без ИИ ([withAi]) вместо снимка форма вручную. */
@Composable
fun BrokenDraftScreen(title: String, withAi: Boolean, onPhoto: () -> Unit, onManual: () -> Unit, onDelete: () -> Unit) {
    Plain(title, null) {
        EmptyState(
            stringResource(R.string.err_draft), stringResource(if (withAi) R.string.err_draft_gone_text else R.string.err_draft_gone_manual),
            picture = { Pet(R.drawable.cat_wrapper, 220.dp, stringResource(R.string.err_draft_picture)) },
            action = {
                ChaiButton(
                    stringResource(if (withAi) R.string.err_new_shot else R.string.add_manual),
                    if (withAi) onPhoto else onManual,
                    Modifier.padding(top = ChaiSpace.s2),
                    ChaiButtonKind.Second,
                )
                ChaiButton(stringResource(R.string.draft_delete), onDelete, kind = ChaiButtonKind.Text)
            },
        )
    }
}

private const val STEP_MS = 4_000L
private const val SCENE_MS = 6_500L
private const val LONG_MS = 35_000L
