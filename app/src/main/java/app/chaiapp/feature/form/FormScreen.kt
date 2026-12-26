package app.chaiapp.feature.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ActionRow
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiSelect
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.DockButtonWidth
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.FieldLabel
import app.chaiapp.core.ui.FieldPair
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.MoreNote
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StepRow
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.TypeDot
import app.chaiapp.core.ui.about
import app.chaiapp.core.ui.dashedFrame
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.readyPhoto
import app.chaiapp.core.ui.tourAnchor
import java.io.File

class FormActions(
    val onValue: (Field, String) -> Unit = { _, _ -> },
    val onLeave: (Field) -> Unit = {},
    val onType: (TeaType) -> Unit = {},
    val onRinses: (Int) -> Unit = {},
    val onCamera: () -> Unit = {},
    val onGallery: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

private enum class FormSheet { Type, Photo }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormScreen(form: FormState, currency: String, photo: (String) -> File, importing: Boolean, jumpTo: Field?, onJumped: () -> Unit, actions: FormActions) {
    var sheet by rememberSaveable { mutableStateOf<FormSheet?>(null) }
    val focus = remember { Field.entries.associateWith { FocusRequester() } }
    val keyboard = LocalFocusManager.current
    LaunchedEffect(jumpTo) {
        if (jumpTo != null) {
            runCatching { focus.getValue(jumpTo).requestFocus() }
            onJumped()
        }
    }

    @Composable
    fun field(
        field: Field,
        label: String,
        modifier: Modifier = Modifier,
        placeholder: String = "",
        keys: Keys = Keys.Text,
        lines: Int = 1,
    ) = ChaiField(
        label = label,
        value = form[field],
        onChange = { actions.onValue(field, it) },
        modifier = modifier,
        placeholder = placeholder,
        error = form.errors[field]?.let { stringResource(it.text, *it.args.toTypedArray()) },
        keys = keys,
        lines = lines,
        focus = focus.getValue(field),
        onLeave = { actions.onLeave(field) },
    )

    // Пока открыта клавиатура, кнопка не отнимает у поля последнее место
    val typing = WindowInsets.isImeVisible
    val dock: @Composable ColumnScope.() -> Unit = {
        val why = missingText(form)
        ChaiButton(stringResource(if (form.isEdit) R.string.save else R.string.add_to_shelf), actions.onSave, DockButtonWidth, enabled = why == null)
        if (why != null) Text(why, style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
    }
    Box(Modifier.fillMaxSize().paper(form.type?.colors?.tint?.takeIf { form.type != TeaType.Other } ?: ChaiColors.ground)) {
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
                SplitRow(
                    Modifier.heightIn(min = 72.dp).padding(vertical = ChaiSpace.s3),
                    left = {
                        Text(
                            stringResource(if (form.isEdit) R.string.form_edit else R.string.new_tea),
                            style = ChaiType.title,
                            color = ChaiColors.ink,
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    right = { ChaiButton(stringResource(R.string.cancel), actions.onCancel, kind = ChaiButtonKind.Text) },
                )
                FormCard {
                    PhotoBlock(form, photo, importing, onChange = { sheet = FormSheet.Photo }, onRemove = actions.onRemovePhoto)
                    field(Field.Name, stringResource(R.string.field_name), Modifier.tourAnchor("form-name", 14.dp), placeholder = stringResource(R.string.field_name_example))
                    ChaiSelect(
                        stringResource(R.string.field_type),
                        form.type?.let { stringResource(it.label) },
                        stringResource(R.string.choose),
                        onClick = {
                            keyboard.clearFocus()
                            sheet = FormSheet.Type
                        },
                        modifier = Modifier.tourAnchor("form-type", 14.dp),
                        leading = form.type?.let { type -> { TypeDot(type) } },
                    )
                }
                FormCard(
                    stringResource(R.string.form_brewing),
                    note = {
                        // Пока числа из таблицы типа. Вписано своё: пометка не нужна
                        if (form.fromScheme) MoreNote(stringResource(R.string.scheme_note), stringResource(R.string.scheme_note_more))
                    },
                ) {
                    FieldPair(
                        { field(Field.TempMin, stringResource(R.string.field_temp_min), it, keys = Keys.Whole) },
                        { field(Field.TempMax, stringResource(R.string.field_temp_max), it, keys = Keys.Whole) },
                    )
                    StepRow(
                        stringResource(R.string.field_rinses), form.rinses.toString(),
                        lessLabel = stringResource(R.string.rinses_less), moreLabel = stringResource(R.string.rinses_more), typeLabel = "",
                        onLess = { actions.onRinses(-1) }, onMore = { actions.onRinses(1) }, onType = null, first = true,
                    )
                    if (form.rinses > 0) {
                        FieldPair(
                            { field(Field.RinseSec, stringResource(R.string.field_rinse), it, keys = Keys.Whole) },
                            { field(Field.Rest, stringResource(R.string.field_rest), it, keys = Keys.Whole) },
                        )
                    }
                    field(Field.Gongfu, stringResource(R.string.field_gongfu), placeholder = "10, 15, 20, 25", keys = Keys.Seconds)
                    field(
                        Field.GongfuNotes, stringResource(R.string.field_notes),
                        placeholder = stringResource(R.string.field_notes_example),
                        lines = maxOf(3, form[Field.GongfuNotes].count { it == '\n' } + 1),
                    )
                    field(Field.Western, stringResource(R.string.field_western), placeholder = "120, 150", keys = Keys.Seconds)
                    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
                        FieldLabel(stringResource(R.string.field_ratio))
                        FieldPair(
                            { field(Field.GongfuRatio, stringResource(R.string.ratio_gongfu), it, keys = Keys.Decimal) },
                            { field(Field.WesternRatio, stringResource(R.string.ratio_western), it, keys = Keys.Decimal) },
                        )
                    }
                }
                FormCard(stringResource(R.string.about_tea)) {
                    field(Field.Taste, stringResource(R.string.field_taste), placeholder = stringResource(R.string.field_taste_example))
                    field(Field.Region, stringResource(R.string.region))
                    field(Field.Processing, stringResource(R.string.processing))
                    field(Field.BestVessel, stringResource(R.string.best_vessel))
                    field(Field.Harvest, stringResource(R.string.harvest), placeholder = stringResource(R.string.harvest_example))
                }
                FormCard(stringResource(R.string.form_purchase)) {
                    FieldPair(
                        { field(Field.PackGrams, stringResource(R.string.field_pack), it, keys = Keys.Decimal) },
                        { field(Field.Price, stringResource(R.string.price_field, currency), it, keys = Keys.Decimal) },
                    )
                    if (form.isEdit) field(Field.Left, stringResource(R.string.field_left), keys = Keys.Decimal)
                    field(Field.Shop, stringResource(R.string.shop))
                }
                FormCard { field(Field.Note, stringResource(R.string.my_note), lines = 2) }
            }
        }
    }

    val close = { sheet = null }
    when (sheet) {
        FormSheet.Type -> ChaiSheet(close) {
            TypeSheet(form.type) {
                actions.onType(it)
                close()
            }
        }
        FormSheet.Photo -> ChaiSheet(close) {
            SheetTitle(stringResource(R.string.own_photo))
            ActionRow(R.drawable.ic_camera, stringResource(R.string.photo_take), first = true, onClick = {
                close()
                actions.onCamera()
            })
            ActionRow(R.drawable.ic_picture, stringResource(R.string.photo_pick), onClick = {
                close()
                actions.onGallery()
            })
        }
        null -> Unit
    }
}

@Composable
private fun FormCard(title: String? = null, note: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    ChaiCard(gap = ChaiSpace.s4) {
        if (title != null) {
            Column {
                Text(title, style = ChaiType.card, color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
                note()
            }
        }
        content()
    }
}

@Composable
private fun PhotoBlock(form: FormState, photo: (String) -> File, importing: Boolean, onChange: () -> Unit, onRemove: () -> Unit) {
    val ready = form.type?.readyPhoto() != null
    val empty = form.photo == null && !ready
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(ChaiShape.field),
        ) {
            TeaPhoto(form.type, form.photo?.let(photo), 960, Modifier.fillMaxSize(), stringResource(R.string.photo_of_tea).takeUnless { empty })
            if (empty) Box(Modifier.fillMaxSize().padding(1.dp).dashedFrame())
            ChaiButton(
                stringResource(if (importing) R.string.photo_loading else if (form.photo != null) R.string.photo_replace else R.string.own_photo),
                onChange,
                Modifier.align(Alignment.BottomEnd).padding(ChaiSpace.s2),
                ChaiButtonKind.Second,
                enabled = !importing,
                icon = R.drawable.ic_picture,
            )
        }
        if (form.photo != null) {
            // Кнопка без фона: сдвигаем, чтобы её текст встал по левому краю
            ChaiButton(
                stringResource(if (ready) R.string.photo_back_to_ready else R.string.photo_remove),
                onRemove,
                Modifier.offset(x = -ChaiSpace.s3),
                ChaiButtonKind.Text,
            )
        } else {
            val text = when {
                ready -> R.string.photo_ready
                form.type != null -> R.string.photo_none
                else -> R.string.photo_choose_type
            }
            Text(stringResource(text), style = ChaiType.caption, color = ChaiColors.inkSoft)
        }
    }
}

@Composable
private fun missingText(form: FormState): String? {
    if (form.missing.isNotEmpty()) {
        val parts = form.missing.map {
            stringResource(
                when (it) {
                    Missing.Name -> R.string.missing_name
                    Missing.Type -> R.string.missing_type
                    Missing.Infusions -> R.string.missing_infusions
                },
            )
        }
        return stringResource(R.string.missing, parts.joinToString(", "))
    }
    return when (form.errors.size) {
        0 -> null
        1 -> stringResource(R.string.fix_field)
        else -> stringResource(R.string.fix_fields)
    }
}

@Composable
fun TypeSheet(current: TeaType?, onPick: (TeaType) -> Unit) {
    SheetTitle(stringResource(R.string.type_title))
    TeaType.entries.forEach {
        PickRow(stringResource(it.label), it == current, { onPick(it) }, caption = stringResource(it.about), dot = it, first = it.ordinal == 0)
    }
}

/** Уйти из начатой формы: новый чай можно оставить черновиком, правку либо сохраняют, либо нет. */
@Composable
fun LeaveSheet(edit: Boolean, onStay: () -> Unit, onKeep: () -> Unit, onDrop: () -> Unit) {
    if (edit) {
        SheetTitle(stringResource(R.string.leave_edit), stringResource(R.string.leave_edit_text))
        DangerChoice(stringResource(R.string.stay), stringResource(R.string.leave), onStay, onDrop)
    } else {
        SheetTitle(stringResource(R.string.leave_new), stringResource(R.string.leave_new_text))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ChaiButton(stringResource(R.string.keep), onKeep, Modifier.fillMaxWidth())
            ChaiButton(stringResource(R.string.discard), onDrop, kind = ChaiButtonKind.Danger)
        }
    }
}
