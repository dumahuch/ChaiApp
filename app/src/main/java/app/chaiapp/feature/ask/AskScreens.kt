package app.chaiapp.feature.ask

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import app.chaiapp.R
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.linkOf
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ActionRow
import app.chaiapp.core.ui.CELL_PX
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.FormPage
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.PageTitle
import app.chaiapp.core.ui.Scene
import app.chaiapp.core.ui.ScenePet
import app.chaiapp.core.ui.SceneScreen
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SideBySide
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.dashedFrame
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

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

@Composable
fun AskScreen(form: FormState, ai: AiUi, photo: (String) -> File, importing: Boolean, actions: AskActions) {
    val problem = askProblem(form)
    val money = if (ai.prefs.pay == AiPay.After) {
        stringResource(R.string.ask_sent_after, moneyText(ai.spent), ai.prefs.limit.toString())
    } else {
        pluralStringResource(R.plurals.ask_sent_before, ai.teasLeft, moneyText(ai.prefs.balance), ai.teasLeft)
    }
    FormPage(
        Dock(
            DockAction(stringResource(R.string.ask_fill), actions.onFill, enabled = problem == null && !importing),
            hint = if (problem != null) stringResource(problem) else stringResource(R.string.ask_sent) + " " + money,
        ),
    ) {
        PageTitle(stringResource(R.string.new_tea), actions.onCancel)
        ChaiCard(gap = ChaiSpace.s4) {
            Box(Modifier.tourAnchor("ask-shots", ChaiShape.fieldCorner)) {
                SideBySide(
                    ChaiSize.shotColumn,
                    { Slot(Shot.Pack, form.ask.pack, photo, importing, actions, it) },
                    { Slot(Shot.Leaf, form.ask.leaf, photo, importing, actions, it) },
                )
            }
            ChaiField(stringResource(R.string.ask_name), form[Field.Name], actions.onName, placeholder = stringResource(R.string.field_name_example))
            Column {
                ChaiField(
                    stringResource(R.string.ask_link), form.ask.link, actions.onLink,
                    placeholder = stringResource(R.string.ask_link_example), info = stringResource(R.string.ask_link_hint), keys = Keys.Link,
                )
                if (form.ask.link.isEmpty()) {
                    // Кнопка без фона: сдвигаем, чтобы её текст встал по левому краю
                    ChaiButton(stringResource(R.string.ask_link_paste), actions.onPasteLink, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text)
                }
            }
        }
        if (ai.prefs.draw) {
            ChaiCard(title = stringResource(R.string.picture_title)) {
                val kinds = PictureKind.entries.filter { it != PictureKind.Pack || form.ask.pack != null }
                Words(kinds.map { it to stringResource(it.label) }, form.ask.shown, stringResource(R.string.picture_title), actions.onPicture)
                Text(stringResource(form.ask.shown.note(form.ask)), style = ChaiType.caption, color = ChaiColors.inkSoft)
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

/** Место под снимок: пусто, нажми и сними; снято, видно и можно убрать. */
@Composable
private fun Slot(shot: Shot, name: String?, photo: (String) -> File, importing: Boolean, actions: AskActions, modifier: Modifier) {
    val pack = shot == Shot.Pack
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (name != null) {
            Box(Modifier.fillMaxWidth().height(ChaiSize.shotSlot).clip(ChaiShape.field)) {
                TeaPhoto(null, photo(name), CELL_PX, Modifier.fillMaxSize(), stringResource(if (pack) R.string.ask_pack_photo else R.string.ask_leaf_photo))
                ChaiIconButton(R.drawable.ic_close, stringResource(R.string.ask_remove_photo), { actions.onRemove(shot) }, Modifier.align(Alignment.TopEnd), onPhoto = true)
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ChaiSize.shotSlot)
                    .clip(ChaiShape.field)
                    .dashedFrame()
                    .clickable(enabled = !importing, role = Role.Button) { actions.onCamera(shot) }
                    .padding(ChaiSpace.s3),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2, Alignment.CenterVertically),
            ) {
                Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.inkSoft)
                val text = if (importing) R.string.photo_loading else if (pack) R.string.ask_pack else R.string.ask_leaf
                Text(stringResource(text), style = ChaiType.strong.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, textAlign = TextAlign.Center)
                Text(stringResource(if (pack) R.string.ask_pack_note else R.string.ask_leaf_note), style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
            }
            ChaiButton(stringResource(R.string.ask_from_gallery), { actions.onGallery(shot) }, kind = ChaiButtonKind.Text, enabled = !importing)
        }
    }
}

/* Ожидание */

private class WaitScene(val picture: Int, val text: Int, val live: Int? = null)

private val scenes = listOf(
    WaitScene(R.drawable.monkey_wait, R.string.wait_1, R.raw.monkey_live),
    WaitScene(R.drawable.monkey_climb, R.string.wait_2),
    WaitScene(R.drawable.monkey_wait, R.string.wait_3, R.raw.monkey_live),
    WaitScene(R.drawable.monkey_climb, R.string.wait_4),
    WaitScene(R.drawable.monkey_wait, R.string.wait_5, R.raw.monkey_live),
    WaitScene(R.drawable.monkey_market, R.string.wait_6),
    WaitScene(R.drawable.monkey_count, R.string.wait_7),
    WaitScene(R.drawable.monkey_climb, R.string.wait_8),
    WaitScene(R.drawable.monkey_write, R.string.wait_9),
)

/** Ждём ответ. Шаги идут по часам: сервис о ходе дела не сообщает, поэтому последний шаг ждёт сам ответ. */
@Composable
fun WaitScreen(pack: Boolean, link: Boolean, onCancel: () -> Unit, firstScene: Int? = null) {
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
    SceneScreen(Dock(null, listOf(DockAction(stringResource(R.string.cancel), onCancel)))) {
        val now = scenes[scene]
        Scene(
            stringResource(if (LocalPets.current) now.text else R.string.wait_plain), null,
            picture = { ScenePet(now.picture, stringResource(R.string.monkey), now.live) },
        ) {
            Column(
                Modifier.padding(top = ChaiSpace.s4).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            ) {
                steps.forEachIndexed { index, text ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                        val leaf = if (index < step) R.drawable.leaf_2 else if (index == step) R.drawable.leaf_1 else R.drawable.leaf_0
                        Image(ImageBitmap.imageResource(leaf), null, Modifier.size(ChaiSize.leaf))
                        Text(stringResource(text), style = ChaiType.body, color = if (index > step) ChaiColors.inkSoft else ChaiColors.ink)
                    }
                }
            }
            if (long) Text(stringResource(R.string.wait_long), style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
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
fun ErrorScreen(error: AiError, onFix: (ErrorFix) -> Unit, spare: Int, onSpare: () -> Unit) {
    val shown = error.shown
    val fix = when (shown.fix) {
        ErrorFix.Retry -> R.string.err_retry
        ErrorFix.NewKey -> R.string.ai_new_key
        ErrorFix.Reshoot -> R.string.err_reshoot
        ErrorFix.NewShot -> R.string.err_new_shot
    }
    SceneScreen(Dock(DockAction(stringResource(fix), { onFix(shown.fix) }), listOf(DockAction(stringResource(spare), onSpare)))) {
        Scene(stringResource(shown.title), stringResource(shown.text), picture = { ScenePet(shown.picture, stringResource(shown.description)) })
    }
}

/** Повреждённый черновик с полки: запрос никто не отправлял, про деньги тут ни слова. Без ИИ ([withAi]) вместо снимка форма вручную. */
@Composable
fun BrokenDraftScreen(withAi: Boolean, onPhoto: () -> Unit, onManual: () -> Unit, onDelete: () -> Unit) {
    SceneScreen(
        Dock(
            DockAction(stringResource(if (withAi) R.string.err_new_shot else R.string.add_manual), if (withAi) onPhoto else onManual),
            listOf(DockAction(stringResource(R.string.draft_delete), onDelete)),
        ),
    ) {
        Scene(
            stringResource(R.string.err_draft), stringResource(if (withAi) R.string.err_draft_gone_text else R.string.err_draft_gone_manual),
            picture = { ScenePet(R.drawable.cat_wrapper, stringResource(R.string.err_draft_picture)) },
        )
    }
}

private const val STEP_MS = 4_000L
private const val SCENE_MS = 6_500L
private const val LONG_MS = 35_000L
