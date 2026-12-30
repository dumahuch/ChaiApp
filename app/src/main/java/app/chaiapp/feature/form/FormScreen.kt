package app.chaiapp.feature.form

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.hostOf
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ActionRow
import app.chaiapp.core.ui.CardPadding
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.FieldLabel
import app.chaiapp.core.ui.FieldPair
import app.chaiapp.core.ui.FoldRow
import app.chaiapp.core.ui.FormPage
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.KindSheet
import app.chaiapp.core.ui.LinkField
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.MoreNote
import app.chaiapp.core.ui.NumberAsk
import app.chaiapp.core.ui.NumberSheet
import app.chaiapp.core.ui.OwnVesselActions
import app.chaiapp.core.ui.PageTitle
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.PhotoBehind
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SideBySide
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StepColumn
import app.chaiapp.core.ui.StepRow
import app.chaiapp.core.ui.Stepper
import app.chaiapp.core.ui.SuggestChips
import app.chaiapp.core.ui.VesselPicture
import app.chaiapp.core.ui.VesselSheet
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.about
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.readyPhoto
import app.chaiapp.core.ui.secondsText
import app.chaiapp.core.ui.topLine
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.vesselName
import app.chaiapp.feature.card.volumeAsk
import app.chaiapp.open
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class FormActions(
    val onValue: (Field, String) -> Unit = { _, _ -> },
    val onLeave: (Field) -> Unit = {},
    val onType: (TeaType) -> Unit = {},
    val onRinses: (Int) -> Unit = {},
    val onVessel: (Vessel) -> Unit = {},
    val onOwnVessel: (OwnVessel) -> Unit = {},
    val onNewVessel: (VesselKind) -> Unit = {},
    val onPasteLink: () -> Unit = {},
    val onStepVolume: (Int) -> Unit = {},
    val onVolume: (Int) -> Unit = {},
    /** Число поля целиком и на шаг. */
    val onNumber: (Field, Double) -> Unit = { _, _ -> },
    val onStep: (Field, Int) -> Unit = { _, _ -> },
    /** Проливы способа: Field.Gongfu или Field.Western. */
    val onInfusion: (Field, Int, Int) -> Unit = { _, _, _ -> },
    val onStepInfusion: (Field, Int, Int) -> Unit = { _, _, _ -> },
    /** Ещё пролив; проливов нет совсем: обычные для типа. */
    val onAddInfusion: (Field) -> Unit = {},
    val onCutInfusion: (Field) -> Unit = {},
    val onTaste: (Int, String) -> Unit = { _, _ -> },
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

private enum class FormSheet { Type, Photo, Draw, DrawPack, DrawTea, Vessel, Kind, Volume, Number, Infusion, Taste }

/** Поля, спрятанные в сложенных листах: перед переходом к ним лист раскрывается. */
private val aboutFields = setOf(Field.Taste, Field.Region, Field.Processing, Field.BestVessel, Field.Harvest)
private val purchaseFields = setOf(Field.PackGrams, Field.Left, Field.Price, Field.Shop, Field.Link)

/** Одна форма на всё: новый чай, ответ ИИ, правка. */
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
    // О каком числе или проливе спрашивает шторка
    var asked by rememberSaveable { mutableStateOf(Field.TempMin) }
    var askedAt by rememberSaveable { mutableIntStateOf(0) }
    // Какой способ показан; null: тот, для которого выбрана посуда
    var western by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val method = if (western ?: !form.shownVessel.gongfu) Field.Western else Field.Gongfu
    var about by rememberSaveable { mutableStateOf(form.fromAi) }
    var purchase by rememberSaveable { mutableStateOf(false) }
    // ИИ дозаполнил готовую карточку: видно, что именно
    val filled = form.ai.isNotEmpty()
    LaunchedEffect(filled) { if (filled) about = true }

    val focus = remember { Field.entries.associateWith { FocusRequester() } }
    val infusionsView = remember { BringIntoViewRequester() }
    var target by rememberSaveable { mutableStateOf<Field?>(null) }
    LaunchedEffect(jumpTo) {
        if (jumpTo != null) {
            target = jumpTo
            onJumped()
        }
    }
    LaunchedEffect(target) {
        val to = target ?: return@LaunchedEffect
        if (to == Field.Gongfu || to == Field.Western) western = to == Field.Western
        if (to in aboutFields) about = true
        if (to in purchaseFields) purchase = true
        // Раскрытый лист появляется в следующем кадре
        repeat(2) { withFrameNanos { } }
        if (to == Field.Gongfu || to == Field.Western) infusionsView.bringIntoView() else runCatching { focus.getValue(to).requestFocus() }
        target = null
    }
    val keyboard = LocalFocusManager.current
    val open = { next: FormSheet ->
        keyboard.clearFocus()
        sheet = next
    }

    @Composable
    fun field(field: Field, label: String, modifier: Modifier = Modifier, placeholder: String = "", keys: Keys = Keys.Text, lines: Int = 1, note: String? = null) = ChaiField(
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
    val ask = { field: Field ->
        asked = field
        open(FormSheet.Number)
    }

    @Composable
    fun numberRow(field: Field, title: String, show: @Composable (Double) -> String) = StepRow(
        title, form.number(field)?.let { show(it) } ?: stringResource(R.string.none),
        { actions.onStep(field, -1) }, { actions.onStep(field, 1) }, { ask(field) }, ai = field in form.ai,
    )

    val type = form.type
    val leaf = type?.colors?.leaf ?: ChaiColors.surface
    val painting = ai.drawing && LocalPets.current
    val own = form.photo?.let(photo)
    val hasPhoto = painting || own != null || type?.readyPhoto() != null
    val scroll = rememberScrollState()
    val why = missingText(form)
    FormPage(
        Dock(DockAction(stringResource(if (form.isEdit) R.string.save else R.string.add_to_shelf), actions.onSave, enabled = why == null), hint = why),
        type, scroll,
        behind = { if (hasPhoto) PhotoBehind(type, own, scroll, painting) },
        top = if (!hasPhoto) null else if (isLowWindow()) ChaiSize.overPhotoFormLow else ChaiSize.overPhotoForm,
        corner = if (!hasPhoto) null else ({ ChaiIconButton(R.drawable.ic_close, stringResource(R.string.close), actions.onCancel, onPhoto = true) }),
    ) {
        if (!hasPhoto) PageTitle(stringResource(if (form.isEdit) R.string.form_edit else R.string.new_tea), actions.onCancel)
        if (type != null || own != null) PhotoBar(ai.drawing, importing, own != null) { open(FormSheet.Photo) }
        if (form.fromAi) CheckCard(form, onNext = { target = it }, onSource = actions.onSource)

        ChaiCard(tint = leaf, padding = RowsPadding) {
            field(Field.Name, stringResource(R.string.field_name), Modifier.padding(bottom = ChaiSpace.s2).tourAnchor("form-name", ChaiShape.fieldCorner), placeholder = stringResource(R.string.field_name_example))
            ChaiRow(
                stringResource(R.string.field_type), Modifier.tourAnchor("form-type", 0.dp), first = true, ai = form.aiType,
                value = stringResource(type?.label ?: R.string.choose), soft = type == null, onClick = { open(FormSheet.Type) },
            )
            if (type != null) {
                ChaiRow(
                    stringResource(R.string.vessel_plan), caption = advice(form)?.takeIf { !form[Field.BestVessel].equals(stringResource(form.shownVessel.label), ignoreCase = true) }, value = vesselName(form.shownVessel, form.shownOwn),
                    picture = { VesselPicture(form.shownVessel, form.shownOwn) }, onClick = { open(FormSheet.Vessel) },
                )
                StepRow(
                    stringResource(R.string.volume), stringResource(R.string.millilitres, form.volume),
                    { actions.onStepVolume(-1) }, { actions.onStepVolume(1) }, { open(FormSheet.Volume) },
                )
            }
        }
        if (type == null) return@FormPage

        ChaiCard(title = stringResource(R.string.form_water), tint = leaf, padding = RowsPadding) {
            @Composable
            fun degrees(field: Field, title: Int, modifier: Modifier) = StepColumn(
                stringResource(title), form.number(field)?.let { stringResource(R.string.degrees, it.toInt()) } ?: stringResource(R.string.none),
                { actions.onStep(field, -1) }, { actions.onStep(field, 1) }, { ask(field) }, modifier, ai = field in form.ai,
            )
            Box(Modifier.padding(top = ChaiSpace.s2, bottom = ChaiSpace.s2)) {
                SideBySide(ChaiSize.pairColumn, { degrees(Field.TempMin, R.string.temp_from, it) }, { degrees(Field.TempMax, R.string.temp_to, it) })
            }
            StepRow(
                stringResource(R.string.field_rinses), if (form.rinses == 0) stringResource(R.string.none) else form.rinses.toString(),
                { actions.onRinses(-1) }, { actions.onRinses(1) }, null, ai = Field.RinseSec in form.ai,
            )
            if (form.rinses > 0) {
                numberRow(Field.RinseSec, stringResource(R.string.rinse)) { secondsText(it.toInt()) }
                numberRow(Field.Rest, stringResource(R.string.leaf_rest)) { if (it == 0.0) stringResource(R.string.none) else secondsText(it.toInt()) }
            }
            // Пока числа из таблицы типа. Вписано своё: пометка не нужна
            if (form.fromScheme) MoreNote(stringResource(R.string.scheme_note), stringResource(R.string.scheme_note_more))
        }

        InfusionsForm(
            form, method, Modifier.bringIntoViewRequester(infusionsView), leaf, actions,
            onMethod = { western = it == Field.Western },
            onNumber = ask,
            onInfusion = {
                askedAt = it
                open(FormSheet.Infusion)
            },
            onTaste = {
                askedAt = it
                open(FormSheet.Taste)
            },
        )

        ChaiCard(tint = leaf, padding = RowsOnlyPadding) {
            val inside = form[Field.Taste].ifBlank { form[Field.Region] }
            FoldRow(stringResource(R.string.about_tea), about, { about = !about }, inside.ifBlank { stringResource(R.string.optional) }, soft = inside.isBlank()) {
                FoldBody {
                    field(Field.Taste, stringResource(R.string.field_taste), placeholder = stringResource(R.string.field_taste_example))
                    field(Field.Region, stringResource(R.string.region))
                    field(Field.Processing, stringResource(R.string.processing))
                    field(Field.BestVessel, stringResource(R.string.best_vessel))
                    field(Field.Harvest, stringResource(R.string.harvest), placeholder = stringResource(R.string.harvest_example))
                }
            }
        }
        ChaiCard(tint = leaf, padding = RowsOnlyPadding) {
            val inside = purchaseText(form)
            FoldRow(stringResource(R.string.form_purchase), purchase, { purchase = !purchase }, inside ?: stringResource(R.string.optional), soft = inside == null) {
                FoldBody {
                    FieldPair(
                        { field(Field.PackGrams, stringResource(R.string.field_pack), it, keys = Keys.Decimal) },
                        { field(Field.Left, stringResource(R.string.field_left), it, keys = Keys.Decimal, note = if (form.stocked) null else stringResource(R.string.field_left_hint)) },
                    )
                    field(Field.Price, stringResource(R.string.price_field, currency), keys = Keys.Decimal)
                    Column {
                        field(Field.Shop, stringResource(R.string.shop))
                        SuggestChips(shops, form[Field.Shop]) {
                            keyboard.clearFocus()
                            actions.onValue(Field.Shop, it)
                        }
                    }
                    LinkField(
                        stringResource(R.string.shop_page), form[Field.Link], { actions.onValue(Field.Link, it) }, actions.onPasteLink,
                        placeholder = stringResource(R.string.shop_page_hint), error = form.errors[Field.Link]?.let { stringResource(it.text) },
                        focus = focus.getValue(Field.Link), onLeave = { actions.onLeave(Field.Link) },
                    )
                }
            }
        }
        ChaiCard(tint = leaf) { field(Field.Note, stringResource(R.string.my_note), lines = 2) }

        val refill = form.isEdit && ai.connected && form.holes.isNotEmpty()
        val draw = ai.connected && ai.draws && !ai.drawing && (form.isEdit || form.fromAi)
        if (refill || draw) {
            ChaiCard(tint = leaf, padding = RowsOnlyPadding) {
                if (refill) ChaiRow(stringResource(R.string.refill), caption = stringResource(R.string.refill_note), first = true, onClick = actions.onRefill)
                if (draw) ChaiRow(stringResource(R.string.redraw), caption = stringResource(R.string.ai_draws_note), first = !refill, onClick = { open(FormSheet.Draw) })
            }
        }
    }

    val close = { sheet = null }
    fun closing(action: () -> Unit) = {
        close()
        action()
    }
    SheetHost(sheet, { sheet = null }) { shown ->
        when (shown) {
            FormSheet.Type -> {
                TypeSheet(form.type) {
                    actions.onType(it)
                    close()
                }
            }
            FormSheet.Photo -> {
                SheetTitle(stringResource(R.string.own_photo))
                ActionRow(R.drawable.ic_camera, stringResource(R.string.photo_take), closing(actions.onCamera), first = true)
                ActionRow(R.drawable.ic_picture, stringResource(R.string.photo_pick), closing(actions.onGallery))
                if (form.photo != null) {
                    ChaiButton(
                        stringResource(if (type?.readyPhoto() != null) R.string.photo_back_to_ready else R.string.photo_remove),
                        closing(actions.onRemovePhoto), Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text,
                    )
                }
            }
            FormSheet.Draw -> {
                DrawKinds(form.ask, onReady = if (form.photo != null && type?.readyPhoto() != null) closing(actions.onRemovePhoto) else null) { kind, fromPhoto ->
                    if (fromPhoto) {
                        sheet = if (kind == PictureKind.Pack) FormSheet.DrawPack else FormSheet.DrawTea
                    } else {
                        close()
                        actions.onDraw(kind)
                    }
                }
            }
            FormSheet.DrawPack, FormSheet.DrawTea -> {
                val kind = if (shown == FormSheet.DrawPack) PictureKind.Pack else PictureKind.Tea
                SheetTitle(stringResource(if (kind == PictureKind.Pack) R.string.redraw_pack_note else R.string.redraw_tea_photo_note), stringResource(R.string.ai_draws_note))
                ActionRow(R.drawable.ic_camera, stringResource(R.string.photo_take), closing { actions.onDrawCamera(kind) }, first = true)
                ActionRow(R.drawable.ic_picture, stringResource(R.string.photo_pick), closing { actions.onDrawGallery(kind) })
            }
            FormSheet.Vessel -> {
                VesselSheet(
                    stringResource(R.string.vessel_plan), form.vessels, form.shownVessel, form.shownOwn, advice(form),
                    OwnVesselActions(
                        onPick = {
                            close()
                            western = null
                            actions.onOwnVessel(it)
                        },
                        onNoTime = {
                            close()
                            actions.onOwnVessel(it)
                            target = if (it.gongfu) Field.Gongfu else Field.Western
                        },
                        onAdd = { sheet = FormSheet.Kind },
                    ),
                ) {
                    close()
                    western = null
                    actions.onVessel(it)
                }
            }
            FormSheet.Kind -> KindSheet(stringResource(R.string.vessel_kind_new), null) {
                close()
                actions.onNewVessel(it)
            }
            FormSheet.Volume -> {
                NumberSheet(volumeAsk(form.volume)) {
                    close()
                    actions.onVolume(it.toInt())
                }
            }
            FormSheet.Number -> {
                NumberSheet(numberAsk(form, asked)) {
                    close()
                    actions.onNumber(asked, it)
                }
            }
            FormSheet.Infusion -> {
                val name = stringResource(R.string.infusion_number, askedAt + 1)
                NumberSheet(NumberAsk(name, stringResource(R.string.infusion_field, askedAt + 1), form.infusions(method).getOrNull(askedAt)?.toString().orEmpty(), method.rule.range)) {
                    close()
                    actions.onInfusion(method, askedAt, it.toInt())
                }
            }
            FormSheet.Taste -> {
                var text by rememberSaveable { mutableStateOf(form.taste(askedAt)) }
                val save = closing { actions.onTaste(askedAt, text.trim()) }
                val here = remember { FocusRequester() }
                LaunchedEffect(Unit) { here.requestFocus() }
                SheetTitle(stringResource(R.string.infusion_number, askedAt + 1))
                ChaiField(stringResource(R.string.taste_field), text, { text = it.take(TASTE_MAX) }, placeholder = stringResource(R.string.taste_example), focus = here, onDone = save)
                ChaiButton(stringResource(R.string.done), save, Modifier.padding(top = ChaiSpace.s4).fillMaxWidth())
            }
        }
    }
}

private const val TASTE_MAX = 30

@Composable
private fun FoldBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.padding(bottom = ChaiSpace.s3), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4), content = content)

/** «Советуем: исинский чайник»: посуда из ответа ИИ. Выбор человека её не меняет. */
@Composable
private fun advice(form: FormState): String? =
    form[Field.BestVessel].takeIf { Field.BestVessel in form.ai && it.isNotBlank() }?.let { stringResource(R.string.vessel_advised, it.inSentence()) }

/** «62 г из 100» в сложенном листе «Покупка». */
@Composable
private fun purchaseText(form: FormState): String? {
    val pack = form.number(Field.PackGrams) ?: return form[Field.Shop].ifBlank { null }
    val left = form.number(Field.Left)
    return if (left == null || left == pack) gramsText(pack) else stringResource(R.string.left_of, gramsText(left), numberText(pack))
}

@Composable
private fun numberAsk(form: FormState, field: Field): NumberAsk {
    val (question, label) = when (field) {
        Field.TempMin -> R.string.temp_from to R.string.field_temp_min
        Field.TempMax -> R.string.temp_to_question to R.string.field_temp_max
        Field.RinseSec -> R.string.rinse to R.string.field_rinse
        Field.Rest -> R.string.leaf_rest to R.string.field_rest
        else -> R.string.field_ratio to R.string.field_ratio_grams
    }
    return NumberAsk(stringResource(question), stringResource(label), form.number(field)?.let { numberText(it) }.orEmpty(), field.rule.range, field.rule.decimal)
}

/** Проливы: способ двумя словами, граммы на 100 мл и время каждого овалом. Вкус вписывается касанием строки. */
@Composable
private fun InfusionsForm(
    form: FormState,
    method: Field,
    modifier: Modifier,
    tint: Color,
    actions: FormActions,
    onMethod: (Field) -> Unit,
    onNumber: (Field) -> Unit,
    onInfusion: (Int) -> Unit,
    onTaste: (Int) -> Unit,
) {
    val gongfu = method == Field.Gongfu
    val seconds = form.infusions(method)
    val error = form.errors[method]?.let { stringResource(it.text, *it.args.toTypedArray()) }
    ChaiCard(modifier, stringResource(R.string.form_infusions), tint) {
        val methods = listOf(Field.Gongfu to stringResource(R.string.method_gongfu), Field.Western to stringResource(R.string.method_western))
        Words(methods, method, stringResource(R.string.method), onMethod)
        if (seconds.isEmpty()) {
            val text = error ?: when {
                method in form.none -> stringResource(R.string.infusions_not_found)
                gongfu -> stringResource(R.string.infusions_none_gongfu)
                else -> stringResource(R.string.infusions_none_western)
            }
            Text(text, style = ChaiType.body, color = if (error != null) ChaiColors.danger else ChaiColors.inkSoft)
            ChaiButton(stringResource(R.string.infusions_seed), { actions.onAddInfusion(method) }, Modifier.padding(top = ChaiSpace.s3).fillMaxWidth(), ChaiButtonKind.Second)
            return@ChaiCard
        }
        val ratio = if (gongfu) Field.GongfuRatio else Field.WesternRatio
        StepRow(
            stringResource(R.string.field_ratio), form.number(ratio)?.let { gramsText(it) } ?: stringResource(R.string.none),
            { actions.onStep(ratio, -1) }, { actions.onStep(ratio, 1) }, { onNumber(ratio) }, first = true, ai = ratio in form.ai,
        )
        Box(Modifier.fillMaxWidth().topLine().padding(top = ChaiSpace.s3)) { FieldLabel(stringResource(R.string.infusions_time), method in form.ai) }
        if (error != null) Text(error, style = ChaiType.caption, color = ChaiColors.danger)
        seconds.forEachIndexed { index, time ->
            val name = stringResource(R.string.infusion_number, index + 1)
            SplitRow(
                Modifier.topLine(index > 0).heightIn(min = ChaiSize.touch).padding(vertical = ChaiSpace.s1),
                left = { if (gongfu) TasteLabel(index, name, form.taste(index)) { onTaste(index) } else Text(name, style = ChaiType.body, color = ChaiColors.ink) },
                right = {
                    Stepper(name, secondsText(time), { actions.onStepInfusion(method, index, -1) }, { actions.onStepInfusion(method, index, 1) }, { onInfusion(index) })
                },
            )
        }
        Box(Modifier.padding(top = ChaiSpace.s3)) {
            val cut: @Composable (Modifier) -> Unit = {
                ChaiButton(stringResource(R.string.infusion_cut, seconds.size), { actions.onCutInfusion(method) }, it, ChaiButtonKind.Second)
            }
            if (seconds.size < FormState.MAX_INFUSIONS) {
                SideBySide(ChaiSize.duoColumn, { ChaiButton(stringResource(R.string.timer_another), { actions.onAddInfusion(method) }, it, ChaiButtonKind.Second) }, cut)
            } else {
                cut(Modifier.fillMaxWidth())
            }
        }
    }
}

/** «3 – какао» с карандашом: касание открывает шторку вкуса. */
@Composable
private fun TasteLabel(index: Int, name: String, taste: String, onClick: () -> Unit) {
    val label = stringResource(R.string.taste_label, name)
    Row(
        Modifier.heightIn(min = ChaiSize.touch).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append(if (taste.isEmpty()) name else "${index + 1}")
                if (taste.isNotEmpty()) withStyle(ChaiType.body.toSpanStyle().copy(color = ChaiColors.inkSoft)) { append(" – $taste") }
            },
            style = ChaiType.body, color = ChaiColors.ink, modifier = Modifier.weight(1f, fill = false),
        )
        Icon(painterResource(R.drawable.ic_pen), null, Modifier.size(ChaiSize.iconSmall), tint = ChaiColors.inkSoft)
    }
}

/** Что нарисовать. Снимки, по которым ИИ заполнил карточку, второй раз не просим. [onPick]: выбор и нужен ли новый снимок. [onReady]: вернуть готовую, она бесплатная. */
@Composable
fun DrawKinds(ask: AskData, onReady: (() -> Unit)? = null, onPick: (PictureKind, Boolean) -> Unit) {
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
    if (onReady != null) ActionRow(R.drawable.ic_picture, stringResource(R.string.picture_ready), onReady, caption = stringResource(R.string.picture_ready_note))
}

/** Над карточкой от ИИ: просьба проверить, чего не хватает и откуда цифры. */
@Composable
private fun CheckCard(form: FormState, onNext: (Field) -> Unit, onSource: (String) -> Unit) {
    val waiting = form.waitingFields
    val from = form.numbersFrom?.let { stringResource(it.label) }
    val rows = waiting.isNotEmpty() || from != null || form.sources.isNotEmpty()
    ChaiCard(Modifier.tourAnchor("check"), tint = form.type?.colors?.leaf ?: ChaiColors.surface, padding = if (rows) RowsPadding else CardPadding) {
        Row(Modifier.padding(bottom = if (rows) ChaiSpace.s2 else 0.dp), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
            if (form.low && LocalPets.current) {
                Pet(R.drawable.monkey_search, ChaiSize.petLens, stringResource(R.string.check_low_picture))
            } else {
                Image(ImageBitmap.imageResource(R.drawable.leaf_2), null, Modifier.size(ChaiSize.leaf))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (form.low) R.string.check_low else R.string.check_title), style = ChaiType.card, color = ChaiColors.ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(if (form.low) R.string.check_low_text else R.string.check_text), style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
        }
        if (waiting.isNotEmpty()) ChaiRow(pluralStringResource(R.plurals.check_waiting, waiting.size, waiting.size), onClick = { onNext(waiting.first()) })
        if (from != null) ChaiRow(stringResource(R.string.numbers_from), caption = if (form.numbersEdited) stringResource(R.string.numbers_edited) else null, value = from)
        form.sources.firstOrNull()?.let { link -> ChaiRow(stringResource(R.string.source), value = hostOf(link), onClick = { onSource(link) }) }
    }
}

/** Над листами, поверх фото: «Рисую картинку…» и кнопка своего фото. */
@Composable
private fun PhotoBar(drawing: Boolean, importing: Boolean, replace: Boolean, onChange: () -> Unit) {
    // Рядом, если оба помещаются целиком, иначе друг под другом
    SplitRow(
        Modifier.widthIn(max = ChaiSize.content), leftMin = ChaiSize.content, gap = ChaiSpace.s3,
        left = {
            if (drawing) {
                Text(
                    stringResource(R.string.drawing), style = ChaiType.label, color = ChaiColors.ink,
                    modifier = Modifier.background(ChaiColors.surface, ChaiShape.pill)
                        .padding(horizontal = ChaiSpace.s3, vertical = ChaiSpace.s2).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        right = {
            ChaiButton(
                stringResource(if (importing) R.string.photo_loading else if (replace) R.string.photo_replace else R.string.own_photo),
                onChange, Modifier.background(ChaiColors.surface, ChaiShape.pill), ChaiButtonKind.Second, enabled = !importing, icon = R.drawable.ic_picture,
            )
        },
    )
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
        PickRow(stringResource(it.label), it == current, { onPick(it) }, caption = stringResource(it.about), first = it.ordinal == 0)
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
        ChaiButton(stringResource(R.string.discard), onDrop, Modifier.fillMaxWidth(), ChaiButtonKind.Danger)
        ChaiButton(stringResource(R.string.keep), onKeep, Modifier.padding(top = ChaiSpace.s3).fillMaxWidth())
    }
}
