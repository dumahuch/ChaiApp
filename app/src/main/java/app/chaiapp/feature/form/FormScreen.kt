package app.chaiapp.feature.form

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.hostOf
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
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSelect
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.DockButtonWidth
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.FieldLabel
import app.chaiapp.core.ui.FieldPair
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.MoreNote
import app.chaiapp.core.ui.NumberSheet
import app.chaiapp.core.ui.PaintingElephant
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StepRow
import app.chaiapp.core.ui.SuggestChips
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.TypeDot
import app.chaiapp.core.ui.VesselPicture
import app.chaiapp.core.ui.VesselSheet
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
    val onVessel: (Vessel) -> Unit = {},
    val onStepVolume: (Int) -> Unit = {},
    val onVolume: (Int) -> Unit = {},
    val onCamera: () -> Unit = {},
    val onGallery: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onRefill: () -> Unit = {},
    /** Рисовать без нового снимка: из тех, по которым заполнена карточка, или по типу чая. */
    val onDraw: (PictureKind) -> Unit = {},
    /** Рисовать из нового снимка: с камеры или из галереи. */
    val onDrawCamera: (PictureKind) -> Unit = {},
    val onDrawGallery: (PictureKind) -> Unit = {},
    val onSource: (String) -> Unit = {},
)

/** Что умеет ИИ на этой форме. [connected]: подключён и включён. */
data class FormAi(val connected: Boolean = false, val draws: Boolean = false, val drawing: Boolean = false)

private enum class FormSheet { Type, Photo, Draw, DrawPack, DrawTea, Vessel, Volume }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormScreen(
    form: FormState,
    currency: String,
    photo: (String) -> File,
    importing: Boolean,
    jumpTo: Field?,
    onJumped: () -> Unit,
    actions: FormActions,
    ai: FormAi = FormAi(),
    shops: List<String> = emptyList(),
) {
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
        note: String? = null,
    ) = ChaiField(
        label = label,
        value = form[field],
        onChange = { actions.onValue(field, it) },
        modifier = modifier,
        placeholder = placeholder,
        ai = field in form.ai,
        hint = if (field in form.none && form[field].isBlank()) stringResource(R.string.ai_not_found) else note,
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
                if (form.fromAi) {
                    CheckCard(form, onNext = { runCatching { focus.getValue(it).requestFocus() } }, onSource = actions.onSource)
                } else if (form.isEdit && ai.connected && form.holes.isNotEmpty()) {
                    ChaiCard(padding = RowsOnlyPadding) {
                        ChaiRow(stringResource(R.string.refill), caption = stringResource(R.string.refill_note), first = true, onClick = actions.onRefill)
                    }
                }
                FormCard {
                    PhotoBlock(
                        form, photo, importing, ai.drawing,
                        onChange = { sheet = FormSheet.Photo },
                        onRemove = actions.onRemovePhoto,
                        onDraw = if (ai.connected && ai.draws && !ai.drawing && (form.isEdit || form.fromAi)) ({ sheet = FormSheet.Draw }) else null,
                    )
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
                        ai = form.aiType,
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
                    // Что ИИ посоветовал для этого чая. Выбор посуды это не меняет
                    val advised = form[Field.BestVessel].takeIf { Field.BestVessel in form.ai && it.isNotBlank() }
                    ChaiSelect(
                        stringResource(R.string.vessel_plan),
                        stringResource(form.shownVessel.label),
                        stringResource(R.string.choose),
                        onClick = {
                            keyboard.clearFocus()
                            sheet = FormSheet.Vessel
                        },
                        hint = advised?.let { stringResource(R.string.vessel_advised, it.inSentence()) },
                        leading = { VesselPicture(form.shownVessel) },
                    )
                    val volume = stringResource(R.string.millilitres, form.volume)
                    StepRow(
                        stringResource(R.string.volume), volume,
                        lessLabel = stringResource(R.string.volume_less), moreLabel = stringResource(R.string.volume_more),
                        typeLabel = stringResource(R.string.type_number, stringResource(R.string.volume), volume),
                        onLess = { actions.onStepVolume(-1) }, onMore = { actions.onStepVolume(1) },
                        onType = {
                            keyboard.clearFocus()
                            sheet = FormSheet.Volume
                        },
                        first = true,
                    )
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
                        { field(Field.Left, stringResource(R.string.field_left), it, keys = Keys.Decimal, note = if (form.stocked) null else stringResource(R.string.field_left_hint)) },
                    )
                    field(Field.Price, stringResource(R.string.price_field, currency), keys = Keys.Decimal)
                    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
                        field(Field.Shop, stringResource(R.string.shop))
                        SuggestChips(shops, form[Field.Shop]) {
                            keyboard.clearFocus()
                            actions.onValue(Field.Shop, it)
                        }
                    }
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
        FormSheet.Draw -> ChaiSheet(close) {
            DrawKinds(form.ask) { kind, fromPhoto ->
                if (fromPhoto) {
                    sheet = if (kind == PictureKind.Pack) FormSheet.DrawPack else FormSheet.DrawTea
                } else {
                    close()
                    actions.onDraw(kind)
                }
            }
        }
        FormSheet.DrawPack, FormSheet.DrawTea -> ChaiSheet(close) {
            val kind = if (sheet == FormSheet.DrawPack) PictureKind.Pack else PictureKind.Tea
            SheetTitle(stringResource(if (kind == PictureKind.Pack) R.string.redraw_pack_note else R.string.redraw_tea_photo_note), stringResource(R.string.ai_draws_note))
            ActionRow(R.drawable.ic_camera, stringResource(R.string.photo_take), first = true, onClick = {
                close()
                actions.onDrawCamera(kind)
            })
            ActionRow(R.drawable.ic_picture, stringResource(R.string.photo_pick), onClick = {
                close()
                actions.onDrawGallery(kind)
            })
        }
        FormSheet.Vessel -> ChaiSheet(close) {
            VesselSheet(form.vessels, form.shownVessel) {
                close()
                actions.onVessel(it)
            }
        }
        FormSheet.Volume -> ChaiSheet(close) {
            NumberSheet(volume = true, form.volume.toString()) {
                close()
                actions.onVolume(it.toInt())
            }
        }
        null -> Unit
    }
}

/** Что нарисовать. Снимки, по которым ИИ заполнил карточку, второй раз не просим. [onPick]: выбор и нужен ли новый снимок. */
@Composable
fun DrawKinds(ask: AskData, onPick: (PictureKind, Boolean) -> Unit) {
    SheetTitle(stringResource(R.string.redraw_kind), stringResource(R.string.ai_draws_note))
    val same = stringResource(R.string.redraw_same_photos)
    ActionRow(
        R.drawable.ic_picture, stringResource(R.string.picture_pack), { onPick(PictureKind.Pack, ask.pack == null) }, first = true,
        caption = if (ask.pack != null) same else stringResource(R.string.redraw_pack_note),
    )
    if (ask.leaf != null) {
        ActionRow(R.drawable.ic_leaf, stringResource(R.string.picture_tea), { onPick(PictureKind.Tea, false) }, caption = same)
    } else {
        ActionRow(R.drawable.ic_leaf, stringResource(R.string.redraw_tea_photo), { onPick(PictureKind.Tea, true) }, caption = stringResource(R.string.redraw_tea_photo_note))
        ActionRow(R.drawable.ic_leaf, stringResource(R.string.redraw_tea_type), { onPick(PictureKind.Tea, false) }, caption = stringResource(R.string.redraw_tea_type_note))
    }
}

/** Над карточкой от ИИ: просьба проверить, чего не хватает и откуда цифры. */
@Composable
private fun CheckCard(form: FormState, onNext: (Field) -> Unit, onSource: (String) -> Unit) {
    val waiting = form.waitingFields
    val from = form.numbersFrom?.let { stringResource(it.label) }
    ChaiCard(Modifier.tourAnchor("check"), tint = form.type?.colors?.tint ?: ChaiColors.surface, padding = RowsPadding) {
        Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3)) {
            if (form.low && LocalPets.current) {
                Pet(R.drawable.monkey_search, 68.dp, stringResource(R.string.check_low_picture))
            } else {
                Image(ImageBitmap.imageResource(R.drawable.leaf_2), null, Modifier.size(36.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (form.low) R.string.check_low else R.string.check_title), style = ChaiType.card, color = ChaiColors.ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(if (form.low) R.string.check_low_text else R.string.check_text), style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
        }
        if (waiting.isNotEmpty() || from != null || form.sources.isNotEmpty()) Box(Modifier.size(ChaiSpace.s2))
        if (from != null) ChaiRow(stringResource(R.string.numbers_from), caption = if (form.numbersEdited) stringResource(R.string.numbers_edited) else null, value = from, first = true)
        form.sources.firstOrNull()?.let { link -> ChaiRow(stringResource(R.string.source), value = hostOf(link), first = from == null, onClick = { onSource(link) }) }
        if (waiting.isNotEmpty()) {
            ChaiRow(pluralStringResource(R.plurals.check_waiting, waiting.size, waiting.size), first = from == null && form.sources.isEmpty(), onClick = { onNext(waiting.first()) })
        }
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
private fun PhotoBlock(
    form: FormState,
    photo: (String) -> File,
    importing: Boolean,
    drawing: Boolean,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onDraw: (() -> Unit)?,
) {
    val ready = form.type?.readyPhoto() != null
    val empty = form.photo == null && !ready
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(ChaiShape.field),
        ) {
            if (drawing && LocalPets.current) {
                // Снизу кнопка своего фото: слонёнок сидит над ней
                PaintingElephant(form.type, PaddingValues(top = ChaiSpace.s2, bottom = ChaiSize.touch + ChaiSpace.s2), Modifier.fillMaxSize())
            } else {
                TeaPhoto(form.type, form.photo?.let(photo), 960, Modifier.fillMaxSize(), stringResource(R.string.photo_of_tea).takeUnless { empty })
                if (empty) Box(Modifier.fillMaxSize().padding(1.dp).dashedFrame())
            }
            if (drawing) {
                Text(
                    stringResource(R.string.drawing), style = ChaiType.caption, color = ChaiColors.ink,
                    modifier = Modifier.align(Alignment.TopStart).padding(ChaiSpace.s2).background(ChaiColors.surfaceHigh, ChaiShape.pill)
                        .padding(horizontal = ChaiSpace.s3, vertical = ChaiSpace.s1).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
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
        } else if (!drawing) {
            val text = when {
                ready -> R.string.photo_ready
                form.type != null -> R.string.photo_none
                else -> R.string.photo_choose_type
            }
            Text(stringResource(text), style = ChaiType.caption, color = ChaiColors.inkSoft)
        }
        if (onDraw != null) ChaiButton(stringResource(R.string.redraw), onDraw, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text, enabled = !importing)
    }
}

/** Название посуды посреди фразы: русское пишется с маленькой, английское как есть. */
private fun String.inSentence() = if (firstOrNull() in 'А'..'Я') replaceFirstChar { it.lowercase() } else this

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
fun LeaveSheet(edit: Boolean, fromAi: Boolean, onStay: () -> Unit, onKeep: () -> Unit, onDrop: () -> Unit) {
    if (edit) {
        SheetTitle(stringResource(R.string.leave_edit), stringResource(R.string.leave_edit_text))
        DangerChoice(stringResource(R.string.stay), stringResource(R.string.leave), onStay, onDrop)
    } else {
        SheetTitle(stringResource(R.string.leave_new), stringResource(if (fromAi) R.string.leave_ai_text else R.string.leave_new_text))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ChaiButton(stringResource(R.string.keep), onKeep, Modifier.fillMaxWidth())
            ChaiButton(stringResource(R.string.discard), onDrop, kind = ChaiButtonKind.Danger)
        }
    }
}
