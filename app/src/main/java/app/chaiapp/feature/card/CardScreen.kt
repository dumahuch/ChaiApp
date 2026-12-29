package app.chaiapp.feature.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.WaterStage
import app.chaiapp.core.tea.activeTweaks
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
import app.chaiapp.core.tea.vesselsFor
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.BowlPicture
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.ChaiTag
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.DockButtonWidth
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.InfusionRow
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.PaintingElephant
import app.chaiapp.core.ui.StockPicture
import app.chaiapp.core.ui.NumberSheet
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.SectionLabel
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StepRow
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.TypeDot
import app.chaiapp.core.ui.VesselPicture
import app.chaiapp.core.ui.VesselSheet
import app.chaiapp.core.ui.WideAlignment
import app.chaiapp.core.ui.agoText
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.isWideWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.secondsText
import app.chaiapp.core.ui.topLine
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.waterText
import app.chaiapp.feature.diary.bestBrew
import app.chaiapp.feature.diary.dayText
import app.chaiapp.feature.diary.shortVesselText
import java.io.File

class CardActions(
    val onBrew: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onVessel: (Vessel) -> Unit = {},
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
    /** Открыть страницу, с которой ИИ взял сведения. */
    val onSource: (String) -> Unit = {},
)

private enum class CardSheet { Vessel, Volume, Grams, Pack, Delete }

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
    val tint = tea.type.colors.tint
    val low = isLowWindow()
    var sheet by rememberSaveable { mutableStateOf(if (addPack) CardSheet.Pack else null) }
    val scroll = rememberScrollState()

    Box(Modifier.fillMaxSize().paper(tint)) {
        // Фото стоит на месте и гаснет, когда карточки наезжают на него
        val hero = Modifier
            .fillMaxWidth()
            .height(if (low) 190.dp else if (isWideWindow()) 300.dp else 290.dp)
            .graphicsLayer {
                alpha = (1f - scroll.value / 170.dp.toPx()).coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                val solid = ChaiColors.ink
                drawRect(Brush.verticalGradient(0.62f to solid, 1f to solid.copy(alpha = 0f)), blendMode = BlendMode.DstIn)
            }
        if (drawing && LocalPets.current) {
            // Низ фото закрыт карточками, верх строкой состояния телефона
            PaintingElephant(
                tea.type,
                PaddingValues(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + ChaiSpace.s2, bottom = 76.dp),
                hero,
                stringResource(R.string.drawing),
            )
        } else {
            TeaPhoto(tea.type, tea.photo?.let(photo), HERO_PX, hero, alignment = if (isWideWindow()) WideAlignment else Alignment.TopCenter)
        }
        val brew = clock?.let { stringResource(R.string.to_timer_time, it()) } ?: stringResource(R.string.brew)
        DockScreen(dock = { ChaiButton(brew, actions.onBrew, DockButtonWidth.tourAnchor("brew", 28.dp), icon = R.drawable.ic_cup) }) { bottom ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = ChaiSize.contentMax)
                    .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = if (low) 120.dp else 220.dp, bottom = bottom + ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            ) {
                BrewCard(full, actions, onVessel = { sheet = CardSheet.Vessel }, onVolume = { sheet = CardSheet.Volume }, onGrams = { sheet = CardSheet.Grams })
                if (full.packTotal > 0) StockCard(full, now, onPack = { sheet = CardSheet.Pack }, onArchive = actions.onArchive)
                if (tea.infusions.isNotEmpty()) InfusionsCard(full)
                if (brews.isNotEmpty()) DiaryCard(full, brews, now, actions)
                AboutCard(full, actions.onSource)
                ChaiCard(tint = tint, padding = RowsOnlyPadding) {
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
        }
        // Когда карточки доехали до верха, часы телефона не должны спорить с текстом под ними
        val edge = with(LocalDensity.current) { 120.dp.toPx() }
        val covered by remember(edge) { derivedStateOf { scroll.value > edge } }
        if (covered) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(tint))
    }

    val close = { sheet = null }
    when (sheet) {
        CardSheet.Vessel -> ChaiSheet(close) {
            VesselSheet(vesselsFor(full.tea), full.tea.vessel) {
                actions.onVessel(it)
                close()
            }
        }
        CardSheet.Volume -> ChaiSheet(close) {
            NumberSheet(volume = true, now = tea.volume.toString()) {
                actions.onVolume(it.toInt())
                close()
            }
        }
        CardSheet.Grams -> ChaiSheet(close) {
            NumberSheet(volume = false, now = numberText(full.grams ?: 0.0)) {
                actions.onGrams(it)
                close()
            }
        }
        CardSheet.Pack -> ChaiSheet(close) {
            PackSheet(full.packs.lastOrNull(), currency, shops) {
                actions.onPack(it)
                close()
            }
        }
        CardSheet.Delete -> ChaiSheet(close) {
            SheetTitle(stringResource(R.string.delete_question, tea.name), stringResource(R.string.delete_text))
            DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), close) {
                close()
                actions.onDelete()
            }
        }
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrewCard(full: TeaFull, actions: CardActions, onVessel: () -> Unit, onVolume: () -> Unit, onGrams: () -> Unit) {
    val tea = full.tea
    ChaiCard(tint = tea.type.colors.tint, padding = RowsPadding) {
        Text(tea.name, style = ChaiType.title, color = ChaiColors.ink, modifier = Modifier.tourAnchor("card-name", 14.dp).semantics { heading() })
        Row(
            Modifier.padding(top = ChaiSpace.s1, bottom = ChaiSpace.s3).tourAnchor("card-type", 14.dp),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeDot(tea.type)
            val type = stringResource(tea.type.label)
            Text(if (tea.region.isEmpty()) type else "$type · ${tea.region}", style = ChaiType.caption, color = ChaiColors.inkSoft)
        }
        if (tea.taste.isNotEmpty()) {
            FlowRow(
                Modifier.padding(bottom = ChaiSpace.s4).tourAnchor("card-taste", 14.dp),
                horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            ) { tea.taste.forEach { ChaiTag(it) } }
        }
        SectionLabel(stringResource(R.string.card_brewing))
        ChaiRow(stringResource(R.string.vessel), value = stringResource(tea.vessel.label), first = true, picture = { VesselPicture(tea.vessel) }, onClick = onVessel)
        val volume = stringResource(R.string.millilitres, tea.volume)
        StepRow(
            stringResource(R.string.volume), volume,
            lessLabel = stringResource(R.string.volume_less), moreLabel = stringResource(R.string.volume_more),
            typeLabel = stringResource(R.string.type_number, stringResource(R.string.volume), volume),
            onLess = { actions.onStepVolume(-1) }, onMore = { actions.onStepVolume(1) }, onType = onVolume,
        )
        full.grams?.let {
            val grams = gramsText(it)
            StepRow(
                stringResource(R.string.tea), grams,
                lessLabel = stringResource(R.string.tea_less), moreLabel = stringResource(R.string.tea_more),
                typeLabel = stringResource(R.string.type_number, stringResource(R.string.tea), grams),
                onLess = { actions.onStepGrams(-1) }, onMore = { actions.onStepGrams(1) }, onType = onGrams,
                modifier = Modifier.tourAnchor("grams", 0.dp),
            )
        }
        ChaiRow(stringResource(R.string.water), caption = stringResource(WaterStage.of(tea.tempMax).label), value = waterText(tea))
        val was = recipeText(full)
        if (was != null) {
            SplitRow(
                Modifier.tourAnchor("reset", 0.dp).topLine().padding(vertical = ChaiSpace.s2),
                left = {
                    Text(stringResource(R.string.tuned), style = ChaiType.body, color = ChaiColors.ink)
                    Text(was, style = ChaiType.caption, color = ChaiColors.inkSoft)
                },
                right = { ChaiButton(stringResource(R.string.back_to_recipe), actions.onReset, kind = ChaiButtonKind.Text) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockCard(full: TeaFull, now: Long, onPack: () -> Unit, onArchive: () -> Unit) {
    val tea = full.tea
    val left = full.left
    val brews = full.brewsLeft
    ChaiCard(Modifier.tourAnchor("stock"), tint = tea.type.colors.tint, padding = PaddingValues(horizontal = ChaiSpace.s5, vertical = 14.dp)) {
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
            FlowRow(
                Modifier.padding(top = ChaiSpace.s3),
                horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            ) {
                ChaiButton(stringResource(R.string.pack_new), onPack, kind = ChaiButtonKind.Second)
                if (tea.status == TeaStatus.Shelf) ChaiButton(stringResource(R.string.to_archive), onArchive, kind = ChaiButtonKind.Text)
            }
        }
    }
}

@Composable
private fun InfusionsCard(full: TeaFull) {
    val tea = full.tea
    val infusions = tea.infusions
    ChaiCard(tint = tea.type.colors.tint, padding = RowsPadding) {
        SectionLabel(stringResource(if (tea.isGongfu) R.string.infusions_gongfu else R.string.infusions_western))
        repeat(tea.rinses) { index ->
            InfusionRow(
                first = index == 0,
                picture = { SoftIcon(R.drawable.ic_cup) },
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
                picture = { SoftIcon(R.drawable.ic_leaf) },
                label = { Text(stringResource(R.string.leaf_rests), style = ChaiType.body, color = ChaiColors.inkSoft) },
                time = { StepTime(full, Tweak.REST) },
                modifier = Modifier.tourAnchor("inf-rest", 0.dp),
            )
        }
        infusions.indices.forEach { index ->
            val note = if (tea.isGongfu) tea.gongfuNotes.getOrNull(index).orEmpty() else ""
            InfusionRow(
                first = index == 0 && tea.rinses == 0,
                picture = { BowlPicture(tea.type, index, infusions.size, 40.dp) },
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
    ChaiCard(tint = full.tea.type.colors.tint, padding = RowsPadding) {
        SectionLabel(stringResource(R.string.from_diary))
        val best = bestBrew(brews)
        if (best != null) {
            val vessel = shortVesselText(best)
            val how = if (best.grams > 0) "${gramsText(best.grams)}, $vessel" else vessel
            ChaiRow(
                stringResource(R.string.best_brew),
                caption = stringResource(R.string.best_caption, dayText(best.at, now), how),
                value = stringResource(R.string.rating_of_five, best.rating.toString()),
                first = true,
                onClick = { actions.onBrewEntry(best.id) },
            )
        }
        ChaiRow(stringResource(R.string.all_brews), value = brews.size.toString(), first = best == null, onClick = actions.onLog)
    }
}

@Composable
private fun SoftIcon(icon: Int) = Icon(painterResource(icon), null, Modifier.size(ChaiSize.icon), tint = ChaiColors.inkSoft)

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
    val source = tea.sources.firstOrNull()
    val hasRows = rows.isNotEmpty() || from != null || source != null
    if (!hasRows && tea.note.isEmpty()) return
    ChaiCard(tint = tea.type.colors.tint, padding = if (tea.note.isEmpty()) RowsPadding else PaddingValues(ChaiSpace.s5)) {
        if (hasRows) SectionLabel(stringResource(R.string.about_tea))
        rows.forEachIndexed { index, (title, value) -> ChaiRow(stringResource(title), value = value, first = index == 0) }
        if (from != null) {
            ChaiRow(
                stringResource(R.string.numbers_from), value = stringResource(from.label),
                caption = if (tea.numbersEdited) stringResource(R.string.numbers_edited) else null, first = rows.isEmpty(),
            )
        }
        if (source != null) ChaiRow(stringResource(R.string.source), value = hostOf(source), first = rows.isEmpty() && from == null, onClick = { onSource(source) })
        if (tea.note.isNotEmpty()) {
            SectionLabel(stringResource(R.string.my_note), Modifier.padding(top = if (!hasRows) 0.dp else ChaiSpace.s3))
            Text(tea.note, style = ChaiType.body, color = ChaiColors.ink)
        }
    }
}

private const val HERO_PX = 960
