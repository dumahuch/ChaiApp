package app.chaiapp.feature.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.GRAMS_RANGE
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.WaterStage
import app.chaiapp.core.tea.activeTweaks
import app.chaiapp.core.tea.bestVessel
import app.chaiapp.core.tea.brewsLeft
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.hostOf
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.isGongfu
import app.chaiapp.core.tea.isLow
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.tea.recipeGrams
import app.chaiapp.core.tea.recipeSeconds
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.shopLink
import app.chaiapp.core.tea.vesselsFor
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.brewAt
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.CardPadding
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.InfusionRow
import app.chaiapp.core.ui.KindSheet
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.NumberAsk
import app.chaiapp.core.ui.NumberSheet
import app.chaiapp.core.ui.OwnVesselActions
import app.chaiapp.core.ui.PhotoBehind
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SideBySide
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StatusShade
import app.chaiapp.core.ui.StepColumn
import app.chaiapp.core.ui.StockPicture
import app.chaiapp.core.ui.VesselPicture
import app.chaiapp.core.ui.VesselSheet
import app.chaiapp.core.ui.agoText
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.readyPhoto
import app.chaiapp.core.ui.secondsText
import app.chaiapp.core.ui.topLine
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.vesselName
import app.chaiapp.core.ui.waterText
import app.chaiapp.feature.diary.BrewCard
import app.chaiapp.feature.diary.bestBrew
import app.chaiapp.feature.diary.dayText
import app.chaiapp.feature.diary.shortVesselText
import app.chaiapp.feature.form.taste
import java.io.File
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class CardActions(
    val onBrew: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onVessel: (Vessel) -> Unit = {},
    val onOwnVessel: (OwnVessel) -> Unit = {},
    /** Вписать время проливов, чтобы заваривать в этой посуде. */
    val onNoTime: (OwnVessel) -> Unit = {},
    val onNewVessel: (VesselKind) -> Unit = {},
    val onStepVolume: (Int) -> Unit = {},
    val onStepGrams: (Int) -> Unit = {},
    val onVolume: (Int) -> Unit = {},
    val onGrams: (Double) -> Unit = {},
    val onReset: () -> Unit = {},
    val onPack: (Pack) -> Unit = {},
    val onArchive: () -> Unit = {},
    val onUnarchive: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onBrewEntry: (Long) -> Unit = {},
    val onLog: () -> Unit = {},
    /** Открыть страницу магазина или ту, с которой ИИ взял сведения. */
    val onSource: (String) -> Unit = {},
)

private enum class CardSheet { Vessel, Kind, Volume, Grams, Pack, Delete }

@Composable
fun CardScreen(
    full: TeaFull,
    currency: String,
    photo: (String) -> File,
    now: Long,
    actions: CardActions,
    /** Время, если этот чай сейчас заваривают. */
    clock: (@Composable () -> String)? = null,
    /** Открыть сразу шторку новой пачки: пришли из сообщения «чай кончается». */
    addPack: Boolean = false,
    /** Чаепития этого чая из дневника. */
    brews: List<Brew> = emptyList(),
    /** Прежние продавцы: их предложит шторка новой пачки. */
    shops: List<String> = emptyList(),
    /** ИИ ещё рисует картинку этого чая. */
    drawing: Boolean = false,
) {
    val tea = full.tea
    val low = isLowWindow()
    var sheet by rememberSaveable { mutableStateOf(if (addPack) CardSheet.Pack else null) }
    val scroll = rememberScrollState()
    val brew = clock?.let { stringResource(R.string.to_timer_time, it()) } ?: stringResource(R.string.brew)
    val painting = drawing && LocalPets.current
    val hasPhoto = tea.photo != null || tea.type.readyPhoto() != null || painting

    DockScreen(Dock(DockAction(brew, actions.onBrew, Modifier.tourAnchor("brew", ChaiShape.sheetCorner), icon = R.drawable.ic_cup)), tea.type) { bottom ->
        PhotoBehind(tea.type, tea.photo?.let(photo), scroll, painting)
        val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = ChaiSize.content + ChaiSpace.s8)
                .padding(
                    start = ChaiSpace.s4, end = ChaiSpace.s4, bottom = bottom + ChaiSpace.s2,
                    top = if (!hasPhoto) status + ChaiSpace.s3 else if (low) ChaiSize.overPhotoLow else ChaiSize.overPhoto,
                ),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
        ) {
            BrewCard(full, actions, onVessel = { sheet = CardSheet.Vessel }, onVolume = { sheet = CardSheet.Volume }, onGrams = { sheet = CardSheet.Grams })
            if (full.packTotal > 0) StockCard(full, now, onPack = { sheet = CardSheet.Pack }, actions)
            if (tea.infusions.isNotEmpty()) InfusionsCard(full)
            if (brews.isNotEmpty()) DiaryCard(full, brews, now, actions)
            AboutCard(full, actions.onSource)
            if (tea.note.isNotEmpty()) {
                TeaSheet(tea, stringResource(R.string.my_note), CardPadding) { Text(tea.note, style = ChaiType.body, color = ChaiColors.ink) }
            }
            TeaSheet(tea, padding = RowsOnlyPadding) {
                ChaiRow(stringResource(R.string.card_edit), Modifier.tourAnchor("edit", 0.dp), first = true, onClick = actions.onEdit)
                if (!full.isLow) {
                    ChaiRow(stringResource(R.string.pack_new), Modifier.tourAnchor("pack", 0.dp), caption = stringResource(R.string.pack_new_caption), onClick = { sheet = CardSheet.Pack })
                }
                if (tea.status == TeaStatus.Shelf) {
                    ChaiRow(stringResource(R.string.to_archive_row), Modifier.tourAnchor("archive", 0.dp), onClick = actions.onArchive)
                } else {
                    ChaiRow(stringResource(R.string.from_archive), onClick = actions.onUnarchive)
                }
                ChaiRow(stringResource(R.string.delete_tea), Modifier.tourAnchor("delete", 0.dp), danger = true, onClick = { sheet = CardSheet.Delete })
            }
        }
        StatusShade(tea.type, scroll)
    }

    val close = { sheet = null }
    SheetHost(sheet, { sheet = null }) { shown ->
        when (shown) {
            CardSheet.Vessel -> {
                fun closing(action: (OwnVessel) -> Unit): (OwnVessel) -> Unit = {
                    close()
                    action(it)
                }
                VesselSheet(
                    stringResource(R.string.vessel_title), vesselsFor(tea), tea.vessel, tea.ownVessel,
                    own = OwnVesselActions(closing(actions.onOwnVessel), closing(actions.onNoTime)) { sheet = CardSheet.Kind },
                ) {
                    actions.onVessel(it)
                    close()
                }
            }
            CardSheet.Kind -> {
                KindSheet(stringResource(R.string.vessel_kind_new), null) {
                    close()
                    actions.onNewVessel(it)
                }
            }
            CardSheet.Volume -> {
                NumberSheet(volumeAsk(tea.volume)) {
                    actions.onVolume(it.toInt())
                    close()
                }
            }
            CardSheet.Grams -> {
                NumberSheet(
                    NumberAsk(stringResource(R.string.grams_question), stringResource(R.string.grams_field), numberText(full.grams ?: 0.0), GRAMS_RANGE, decimal = true),
                ) {
                    actions.onGrams(it)
                    close()
                }
            }
            CardSheet.Pack -> {
                PackSheet(full.packs.lastOrNull(), currency, shops, full.shopLink.orEmpty()) {
                    actions.onPack(it)
                    close()
                }
            }
            CardSheet.Delete -> {
                SheetTitle(stringResource(R.string.delete_question, tea.name), stringResource(R.string.delete_text))
                DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), close) {
                    close()
                    actions.onDelete()
                }
            }
        }
    }
}

/** Вопрос шторки «сколько воды»: он один и на карточке, и в форме. */
@Composable
fun volumeAsk(now: Int) = NumberAsk(
    stringResource(R.string.volume_question), stringResource(R.string.volume_field), now.toString(),
    VOLUME_RANGE.first.toDouble()..VOLUME_RANGE.last.toDouble(),
)

/** Лист на странице чая: в тон чаю. */
@Composable
private fun TeaSheet(tea: Tea, title: String? = null, padding: PaddingValues = RowsPadding, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    ChaiCard(modifier, title, tea.type.colors.leaf, padding, content = content)

@Composable
private fun BrewCard(full: TeaFull, actions: CardActions, onVessel: () -> Unit, onVolume: () -> Unit, onGrams: () -> Unit) {
    val tea = full.tea
    TeaSheet(tea) {
        Text(
            tea.name, style = ChaiType.title.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink,
            modifier = Modifier.tourAnchor("card-name", ChaiShape.fieldCorner).semantics { heading() },
        )
        val type = stringResource(tea.type.label)
        Text(
            if (tea.region.isEmpty()) type else stringResource(R.string.dotted, type, tea.region),
            style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.tourAnchor("card-type", ChaiShape.fieldCorner),
        )
        if (tea.taste.isNotEmpty()) {
            Text(
                tea.taste.mapIndexed { i, taste -> if (i == 0) taste else taste.lowercase() }.joinToString(", "),
                style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.tourAnchor("card-taste", ChaiShape.fieldCorner),
            )
        }
        Box(Modifier.height(ChaiSpace.s2))
        ChaiRow(stringResource(R.string.vessel), value = vesselName(tea.vessel, tea.ownVessel), picture = { VesselPicture(tea.vessel, tea.ownVessel) }, onClick = onVessel)
        val volume: @Composable (Modifier) -> Unit = {
            StepColumn(
                stringResource(R.string.volume), stringResource(R.string.millilitres, tea.volume),
                onLess = { actions.onStepVolume(-1) }, onMore = { actions.onStepVolume(1) }, onType = onVolume, modifier = it,
            )
        }
        val grams = full.grams
        Box(Modifier.topLine().padding(vertical = ChaiSpace.s2)) {
            if (grams == null) volume(Modifier.fillMaxWidth()) else SideBySide(
                ChaiSize.pairColumn, volume,
                {
                    StepColumn(
                        stringResource(R.string.tea), gramsText(grams),
                        onLess = { actions.onStepGrams(-1) }, onMore = { actions.onStepGrams(1) }, onType = onGrams,
                        modifier = it.tourAnchor("grams", ChaiShape.fieldCorner),
                    )
                },
            )
        }
        ChaiRow(stringResource(R.string.water), aside = stringResource(WaterStage.of(tea.tempMax).label), value = waterText(tea))
        val was = recipeText(full)
        if (was != null) {
            SplitRow(
                Modifier.tourAnchor("reset", 0.dp).topLine().padding(vertical = ChaiSpace.s1),
                left = {
                    Text(stringResource(R.string.tuned), style = ChaiType.body, color = ChaiColors.ink)
                    Text(was, style = ChaiType.caption, color = ChaiColors.inkSoft)
                },
                right = { ChaiButton(stringResource(R.string.back_to_recipe), actions.onReset, Modifier.offset(x = ChaiSpace.s3), ChaiButtonKind.Text) },
            )
        }
    }
}

/** «По рецепту 6 г, 3-й пролив 15 с»: что было до поправок. Null: поправок нет. */
@Composable
private fun recipeText(full: TeaFull): String? {
    val tweaks = full.activeTweaks
    if (tweaks.isEmpty()) return null
    val parts = buildList {
        full.tea.recipeGrams?.takeIf { tweaks.any { t -> t.step == Tweak.GRAMS } }?.let { add(gramsText(it)) }
        if (tweaks.any { it.step == Tweak.RINSE }) add(stringResource(R.string.recipe_rinse, secondsText(full.tea.rinseSec)))
        if (tweaks.any { it.step == Tweak.REST }) add(stringResource(R.string.recipe_rest, secondsText(full.tea.restSec)))
        val brews = tweaks.mapNotNull { Tweak.brewIndex(it.step) }.sorted()
        if (brews.size > 2) {
            add(pluralStringResource(R.plurals.recipe_many, brews.size, brews.size))
        } else {
            brews.forEach { add(stringResource(R.string.recipe_infusion, it + 1, secondsText(full.tea.infusions[it]))) }
        }
    }
    return if (parts.isEmpty()) null else stringResource(R.string.by_recipe, parts.joinToString(", "))
}

@Composable
private fun StockCard(full: TeaFull, now: Long, onPack: () -> Unit, actions: CardActions) {
    val tea = full.tea
    val left = full.left
    val brews = full.brewsLeft
    TeaSheet(tea, padding = PaddingValues(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3), modifier = Modifier.tourAnchor("stock")) {
        Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4), verticalAlignment = Alignment.CenterVertically) {
            StockPicture(full)
            Column {
                Text(
                    if (left <= 0) stringResource(R.string.stock_none) else stringResource(R.string.stock_left, gramsText(left), numberText(full.packTotal)),
                    style = ChaiType.strong,
                    color = ChaiColors.ink,
                )
                val caption = when {
                    left <= 0 -> tea.lastBrewAt?.let { stringResource(R.string.stock_last, agoText(it, now).lowercase()) }
                    brews == null -> null
                    brews < 1 -> stringResource(R.string.stock_not_enough)
                    full.isLow -> pluralStringResource(R.plurals.stock_brews_low, brews, brews)
                    else -> pluralStringResource(R.plurals.stock_brews, brews, brews)
                }
                if (caption != null) Text(caption, style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
        }
        if (full.isLow) {
            full.shopLink?.let { link ->
                Box(Modifier.padding(top = ChaiSpace.s2)) { ChaiRow(stringResource(R.string.buy_again), caption = hostOf(link), onClick = { actions.onSource(link) }) }
            }
            Box(Modifier.padding(top = ChaiSpace.s3)) {
                val pack: @Composable (Modifier) -> Unit = { ChaiButton(stringResource(R.string.pack_new), onPack, it, ChaiButtonKind.Second) }
                if (tea.status == TeaStatus.Shelf) {
                    SideBySide(ChaiSize.duoColumn, pack, { ChaiButton(stringResource(R.string.to_archive), actions.onArchive, it, ChaiButtonKind.Second) })
                } else {
                    pack(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun InfusionsCard(full: TeaFull) {
    val tea = full.tea
    val infusions = tea.infusions
    TeaSheet(tea, stringResource(if (tea.isGongfu) R.string.infusions_gongfu else R.string.infusions_western)) {
        repeat(tea.rinses) { index ->
            InfusionRow(
                first = index == 0,
                label = {
                    Text(
                        if (tea.rinses > 1) stringResource(R.string.rinse_number, index + 1) else stringResource(R.string.rinse),
                        style = ChaiType.body,
                        color = ChaiColors.inkSoft,
                    )
                },
                time = { StepTime(full, Tweak.RINSE) },
                modifier = Modifier.tourAnchor("inf-rinse$index", 0.dp),
            )
        }
        if (tea.rinses > 0 && full.seconds(Tweak.REST) > 0) {
            InfusionRow(
                first = false,
                label = { Text(stringResource(R.string.leaf_rests), style = ChaiType.body, color = ChaiColors.inkSoft) },
                time = { StepTime(full, Tweak.REST) },
                modifier = Modifier.tourAnchor("inf-rest", 0.dp),
            )
        }
        infusions.indices.forEach { index ->
            val note = if (tea.isGongfu) tea.gongfuNotes.getOrNull(index).orEmpty() else ""
            InfusionRow(
                first = index == 0 && tea.rinses == 0,
                picture = { Bowl(tea.type.brewAt(index, infusions.size)) },
                label = {
                    val name = stringResource(R.string.infusion_number, index + 1)
                    Text(
                        buildAnnotatedString {
                            append(name)
                            if (note.isNotEmpty()) withStyle(ChaiType.body.toSpanStyle().copy(color = ChaiColors.inkSoft)) { append(" – $note") }
                        },
                        style = ChaiType.body,
                        color = ChaiColors.ink,
                    )
                },
                time = { StepTime(full, Tweak.brew(index)) },
                modifier = Modifier.tourAnchor("inf$index", 0.dp),
            )
        }
    }
}

/** «Из дневника»: что получилось лучше всего и все чаепития с этим чаем. */
@Composable
private fun DiaryCard(full: TeaFull, brews: List<Brew>, now: Long, actions: CardActions) {
    TeaSheet(full.tea, stringResource(R.string.from_diary)) {
        val best = bestBrew(brews)
        if (best != null) {
            val vessel = shortVesselText(best)
            val how = if (best.grams > 0) "${gramsText(best.grams)}, $vessel" else vessel
            ChaiRow(
                stringResource(R.string.best_brew),
                caption = stringResource(R.string.best_caption, dayText(best.at, now), how),
                first = true,
                mark = {
                    Bowl(full.tea.type.colors.brew, BowlSize.Small, best.rating.toString(), label = stringResource(R.string.rating_of_five, best.rating.toString()))
                },
                onClick = { actions.onBrewEntry(best.id) },
            )
        }
        ChaiRow(stringResource(R.string.all_brews), value = brews.size.toString(), first = best == null, onClick = actions.onLog)
    }
}

/** Время шага, а рядом прежнее, если оно поправлено. */
@Composable
private fun StepTime(full: TeaFull, step: String) {
    val time = full.seconds(step)
    val recipe = full.tea.recipeSeconds(step)
    if (recipe != null && recipe != time) {
        Text(
            stringResource(R.string.was, secondsText(recipe)),
            style = ChaiType.caption,
            color = ChaiColors.inkSoft,
            modifier = Modifier.padding(end = ChaiSpace.s2),
        )
    }
    Text(secondsText(time), style = ChaiType.strong, color = ChaiColors.ink)
}

@Composable
private fun AboutCard(full: TeaFull, onSource: (String) -> Unit) {
    val tea = full.tea
    val last = full.packs.lastOrNull()
    val price = last?.price?.takeIf { it > 0 }?.let {
        if (last.grams > 0) {
            stringResource(R.string.price_per_100, numberText(it / last.grams * 100), last.currency)
        } else {
            stringResource(R.string.price_plain, numberText(it), last.currency)
        }
    }
    val harvests = full.packs.filter { it.left > 0 || full.packs.size == 1 }.map { it.harvest }.filter { it.isNotEmpty() }.distinct()
    val rows = listOf(
        R.string.region to tea.region,
        R.string.processing to tea.processing,
        R.string.best_vessel to tea.bestVessel,
        R.string.harvest to harvests.joinToString(", "),
        R.string.shop to last?.shop.orEmpty(),
        R.string.price to price.orEmpty(),
    ).filter { it.second.isNotEmpty() }
    val from = tea.numbersFrom?.takeIf { tea.infusions.isNotEmpty() }
    // Чай кончается: страница магазина уже стоит у остатка. Одну и ту же ссылку дважды не показываем
    val shop = full.packs.lastOrNull { it.link.isNotEmpty() }?.link
    val page = shop.takeIf { !full.isLow }
    val source = tea.sources.firstOrNull()?.takeIf { it != shop && !(shop == null && full.isLow) }
    val hasRows = rows.isNotEmpty() || from != null || page != null || source != null
    if (!hasRows) return
    TeaSheet(tea, stringResource(R.string.about_tea)) {
        rows.forEachIndexed { index, (title, value) -> ChaiRow(stringResource(title), value = value, first = index == 0) }
        if (from != null) {
            ChaiRow(
                stringResource(R.string.numbers_from), value = stringResource(from.label),
                caption = if (tea.numbersEdited) stringResource(R.string.numbers_edited) else null, first = rows.isEmpty(),
            )
        }
        if (page != null) ChaiRow(stringResource(R.string.shop_page), value = hostOf(page), first = rows.isEmpty() && from == null, onClick = { onSource(page) })
        if (source != null) ChaiRow(stringResource(R.string.source), value = hostOf(source), first = rows.isEmpty() && from == null && page == null, onClick = { onSource(source) })
    }
}
