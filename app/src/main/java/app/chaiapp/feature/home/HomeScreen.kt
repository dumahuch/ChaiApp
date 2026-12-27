package app.chaiapp.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.cardShadow
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiChip
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ChaiNavBar
import app.chaiapp.core.ui.ChaiNavRail
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSearch
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.EmptyState
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.NavItem
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.TeaThumb
import app.chaiapp.core.ui.TypeDot
import app.chaiapp.core.ui.agoText
import app.chaiapp.core.ui.dot
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isWideWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.ratingText
import app.chaiapp.core.ui.rememberTourList
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.diary.diaryPage
import java.io.File
import java.time.LocalDate

enum class Tab { Teas, Diary }

/** Что можно сделать на полке. Одним набором, чтобы экран можно было снять без базы. */
class ShelfActions(
    val onAdd: () -> Unit = {},
    val onTea: (Long) -> Unit = {},
    val onDraft: (Long) -> Unit = {},
    val onFilter: (ShelfFilter) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSort: (SortOrder) -> Unit = {},
    /** Заварить этот чай сразу, минуя карточку. */
    val onBrew: (Long) -> Unit = {},
    val onTimer: () -> Unit = {},
    /** Открыть запись дневника. */
    val onEntry: (Long) -> Unit = {},
    /** Оценить запись, не открывая. */
    val onRate: (Long) -> Unit = {},
    /** Null: вся история; иначе сразу с выбранным днём. */
    val onHistory: (LocalDate?) -> Unit = {},
    val onSettings: () -> Unit = {},
)

private enum class HomeSheet { Sort, Quick }

@Composable
fun HomeScreen(
    ui: ShelfUi,
    typed: String,
    photo: (String) -> File,
    now: Long,
    actions: ShelfActions,
    tab: Tab,
    onTab: (Tab) -> Unit,
    /** Null: дневник ещё читается. */
    brews: List<BrewFull>?,
    /** Время идущего чаепития для круглой кнопки. Null: сейчас ничего не заваривают. */
    clock: (@Composable () -> String)? = null,
    /** Сколько чаепитий видела жаба. */
    toad: Int = 0,
) {
    var sheet by rememberSaveable { mutableStateOf<HomeSheet?>(null) }
    BackHandler(tab == Tab.Diary) { onTab(Tab.Teas) }

    val teas = NavItem(stringResource(R.string.tab_teas), R.drawable.ic_leaf, tab == Tab.Teas) { onTab(Tab.Teas) }
    val diary = NavItem(stringResource(R.string.tab_diary), R.drawable.ic_diary, tab == Tab.Diary) { onTab(Tab.Diary) }
    val go = stringResource(if (clock == null) R.string.brew else R.string.to_timer)
    val onGo = if (clock == null) ({ sheet = HomeSheet.Quick }) else actions.onTimer

    val body: @Composable (Modifier, Dp) -> Unit = { modifier, bottom ->
        Box(modifier) {
            when (tab) {
                Tab.Teas -> Shelf(ui, typed, photo, now, bottom, actions, onSort = { sheet = HomeSheet.Sort })
                // Кот встречает только тех, кто ещё ни разу не заваривал: дальше на этом месте жаба
                Tab.Diary -> if (brews == null || brews.isEmpty() && toad == 0) DiaryEmpty(ui, brews == null, bottom, actions) else Diary(brews, toad, photo, now, bottom, actions)
            }
        }
    }
    if (isWideWindow()) {
        Row(Modifier.fillMaxSize().paper()) {
            ChaiNavRail(teas, diary, go, onGo, clock = clock)
            body(Modifier.weight(1f).fillMaxHeight(), WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ChaiSpace.s8)
        }
    } else {
        Box(Modifier.fillMaxSize().paper()) {
            // Список уходит под панель, поэтому снизу у него запас на её высоту
            val bars = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            body(Modifier.fillMaxSize(), bars + ChaiSize.navBar + 56.dp)
            ChaiNavBar(teas, diary, go, onGo, Modifier.align(Alignment.BottomCenter), clock)
        }
    }

    val close = { sheet = null }
    when (sheet) {
        HomeSheet.Sort -> ChaiSheet(close) {
            SortSheet(ui.sort) {
                actions.onSort(it)
                close()
            }
        }
        HomeSheet.Quick -> ChaiSheet(close) {
            QuickSheet(
                ui.recent,
                onTea = {
                    close()
                    actions.onBrew(it)
                },
                onAll = {
                    close()
                    onTab(Tab.Teas)
                    actions.onFilter(ShelfFilter.All)
                },
                onAdd = {
                    close()
                    actions.onAdd()
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun sidePadding(): PaddingValues {
    val insets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(start = if (isWideWindow()) 0.dp else insets.calculateLeftPadding(direction), end = insets.calculateRightPadding(direction))
}

@Composable
private fun Shelf(ui: ShelfUi, typed: String, photo: (String) -> File, now: Long, bottom: Dp, actions: ShelfActions, onSort: () -> Unit) {
    if (ui.loading) return
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    if (ui.isEmpty) {
        Column(Modifier.fillMaxSize().padding(sidePadding()).verticalScroll(rememberScrollState()).padding(top = top, bottom = bottom)) {
            ScreenTitle(stringResource(R.string.title_teas), Modifier.padding(horizontal = ChaiSpace.s4))
            EmptyState(
                stringResource(R.string.shelf_empty),
                stringResource(if (LocalPets.current) R.string.shelf_empty_text else R.string.shelf_empty_text_plain),
                picture = { Pet(R.drawable.pet_cat, 300.dp, stringResource(R.string.cat_shelf), live = R.raw.cat_live) },
                action = { ChaiButton(stringResource(R.string.add_tea), actions.onAdd, kind = ChaiButtonKind.Second, icon = R.drawable.ic_plus) },
            )
        }
        return
    }
    val scale = LocalDensity.current.fontScale
    val cell = (if (isWideWindow()) 176.dp else 156.dp) * maxOf(1f, scale / 1.25f)
    val archive = ui.filter == ShelfFilter.Archive && !ui.searching
    LazyVerticalGrid(
        columns = GridCells.Adaptive(cell),
        modifier = Modifier.fillMaxSize().padding(sidePadding()),
        contentPadding = PaddingValues(start = ChaiSpace.s4, end = ChaiSpace.s4, top = top, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
    ) {
        wide("title") {
            ScreenTitle(stringResource(if (archive) R.string.archive else R.string.title_teas)) {
                ChaiIconButton(R.drawable.ic_sort, stringResource(R.string.sort_label, stringResource(ui.sort.label)), onSort)
                ChaiIconButton(R.drawable.ic_jar_add, stringResource(R.string.add_tea), actions.onAdd, Modifier.tourAnchor("add", 24.dp))
            }
        }
        if (ui.hasSearch) {
            wide("search") { ChaiSearch(typed, actions.onQuery, stringResource(R.string.search), stringResource(R.string.clear)) }
        }
        if (!ui.searching) {
            wide("filters") { Box(Modifier.tourAnchor("filters", 16.dp)) { Filters(ui, actions.onFilter) } }
            ui.drafts.forEach { draft ->
                wide("draft-${draft.id}") { DraftCard(draft, photo) { actions.onDraft(draft.id) } }
            }
        }
        if (ui.teas.isEmpty()) {
            wide("empty") { NothingHere(ui, archive) }
        } else {
            items(ui.teas, key = { it.tea.id }) {
                TeaCard(it, photo, now, ui.searching, Modifier.animateItem().tourAnchor("tea-${it.tea.id}")) { actions.onTea(it.tea.id) }
            }
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** Ряд фильтров выходит за поля экрана и тает у краёв, чтобы было видно, что он листается. */
@Composable
private fun Filters(ui: ShelfUi, onFilter: (ShelfFilter) -> Unit) {
    Row(
        Modifier
            .layout { measurable, constraints ->
                val side = ChaiSpace.s4.roundToPx()
                val row = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + side * 2, maxWidth = constraints.maxWidth + side * 2))
                layout(constraints.maxWidth, row.height) { row.place(-side, 0) }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val a = ChaiSpace.s4.toPx() / size.width
                val b = ChaiSpace.s8.toPx() / size.width
                val solid = ChaiColors.ink
                val none = solid.copy(alpha = 0f)
                drawRect(Brush.horizontalGradient(0f to none, a to solid, 1 - b to solid, 1f to none), blendMode = BlendMode.DstIn)
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ChaiSpace.s4),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
    ) {
        ChaiChip(stringResource(R.string.group_all), ui.filter == ShelfFilter.All, { onFilter(ShelfFilter.All) })
        ui.groups.forEach { group ->
            ChaiChip(stringResource(group.label), ui.filter == ShelfFilter.Group(group), { onFilter(ShelfFilter.Group(group)) }, dot = group.dot)
        }
        val archive = stringResource(R.string.archive)
        ChaiChip(if (ui.archived > 0) "$archive ${ui.archived}" else archive, ui.filter == ShelfFilter.Archive, { onFilter(ShelfFilter.Archive) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeaCard(full: TeaFull, photo: (String) -> File, now: Long, markArchive: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tea = full.tea
    Column(
        modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(ChaiShape.card)
            .background(tea.type.colors.tint)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        TeaPhoto(tea.type, tea.photo?.let(photo), CELL_PX, Modifier.fillMaxWidth().aspectRatio(1.6f))
        Column(
            Modifier.padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = ChaiSpace.s3, bottom = ChaiSpace.s4),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
        ) {
            Text(tea.name, style = ChaiType.card, color = ChaiColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.CenterVertically) {
                TypeDot(tea.type)
                val type = stringResource(tea.type.label)
                Text(
                    if (markArchive && tea.status == TeaStatus.Archive) stringResource(R.string.type_in_archive, type) else type,
                    style = ChaiType.caption,
                    color = ChaiColors.inkSoft,
                )
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = ChaiSpace.s1), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(agoText(tea.lastBrewAt, now), style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(end = ChaiSpace.s2))
                Text(ratingText(tea), style = ChaiType.caption, color = ChaiColors.ink)
            }
        }
    }
}

@Composable
private fun DraftCard(draft: DraftItem, photo: (String) -> File, onClick: () -> Unit) {
    ChaiCard(padding = PaddingValues(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3), onClick = onClick) {
        SplitRow(
            leftMin = 180.dp,
            left = {
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3), verticalAlignment = Alignment.CenterVertically) {
                    TeaThumb(draft.type, draft.photo?.let(photo))
                    Column {
                        val name = if (draft.broken) stringResource(R.string.draft_broken) else draft.name.ifEmpty { stringResource(R.string.new_tea) }
                        Text(name, style = ChaiType.card, color = ChaiColors.ink)
                        Text(stringResource(if (draft.broken) R.string.draft_broken_caption else R.string.draft_caption), style = ChaiType.caption, color = ChaiColors.inkSoft)
                    }
                }
            },
            right = { Text(stringResource(if (draft.broken) R.string.draft_open else R.string.draft_continue), style = ChaiType.strong, color = ChaiColors.accentInk) },
        )
    }
}

@Composable
private fun NothingHere(ui: ShelfUi, archive: Boolean) {
    val (title, text) = when {
        ui.searching -> R.string.search_none to if (LocalPets.current) R.string.search_none_text else R.string.search_none_text_plain
        archive -> R.string.archive_empty to R.string.archive_empty_text
        // Повреждённый черновик закончить нельзя: тогда это просто пустая полка
        ui.total == 0 && ui.drafts.all { it.broken } -> R.string.shelf_empty to if (LocalPets.current) R.string.shelf_empty_text else R.string.shelf_empty_text_plain
        ui.total == 0 -> R.string.shelf_empty to R.string.shelf_drafts_only
        else -> R.string.shelf_all_archived to R.string.shelf_all_archived_text
    }
    EmptyState(
        stringResource(title),
        stringResource(text),
        picture = {
            if (ui.searching) {
                Pet(R.drawable.pet_cat_search, 240.dp, stringResource(R.string.cat_search))
            } else {
                Pet(R.drawable.pet_cat, 240.dp, stringResource(R.string.cat_shelf), live = R.raw.cat_live)
            }
        },
    )
}

@Composable
private fun Diary(brews: List<BrewFull>, toad: Int, photo: (String) -> File, now: Long, bottom: Dp, actions: ShelfActions) {
    val pets = LocalPets.current
    LazyColumn(
        Modifier.fillMaxSize().padding(sidePadding()),
        state = rememberTourList(),
        contentPadding = PaddingValues(
            start = ChaiSpace.s4,
            end = ChaiSpace.s4,
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            bottom = bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item("title") { DiaryTitle(actions, Modifier.widthIn(max = ChaiSize.contentMax)) }
        diaryPage(brews, toad, now, photo, actions.onEntry, actions.onRate, actions.onHistory, pets)
    }
}

@Composable
private fun DiaryTitle(actions: ShelfActions, modifier: Modifier = Modifier) = ScreenTitle(stringResource(R.string.title_diary), modifier) {
    ChaiIconButton(R.drawable.ic_settings, stringResource(R.string.settings_title), actions.onSettings, Modifier.tourAnchor("settings", 24.dp))
}

@Composable
private fun DiaryEmpty(ui: ShelfUi, loading: Boolean, bottom: Dp, actions: ShelfActions) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().padding(sidePadding()).verticalScroll(rememberScrollState()).padding(top = top, bottom = bottom)) {
        DiaryTitle(actions, Modifier.padding(horizontal = ChaiSpace.s4))
        if (loading) return@Column
        EmptyState(
            stringResource(R.string.diary_empty),
            stringResource(R.string.diary_empty_text),
            picture = { Pet(R.drawable.pet_cat, 280.dp, stringResource(R.string.cat_shelf), live = R.raw.cat_live) },
            action = {
                if (!ui.loading && ui.total == 0) {
                    ChaiButton(stringResource(R.string.add_tea), actions.onAdd, kind = ChaiButtonKind.Second, icon = R.drawable.ic_plus)
                }
            },
        )
    }
}

@Composable
fun SortSheet(current: SortOrder, onPick: (SortOrder) -> Unit) {
    SheetTitle(stringResource(R.string.sort))
    SortOrder.entries.forEach { PickRow(stringResource(it.label), it == current, { onPick(it) }, first = it.ordinal == 0) }
}

@Composable
fun QuickSheet(teas: List<TeaFull>, onTea: (Long) -> Unit, onAll: () -> Unit, onAdd: () -> Unit) {
    SheetTitle(stringResource(R.string.quick_title))
    if (teas.isEmpty()) {
        Text(stringResource(R.string.quick_none), style = ChaiType.body, color = ChaiColors.inkSoft)
        ChaiButton(stringResource(R.string.add_tea), onAdd, Modifier.padding(top = ChaiSpace.s4), ChaiButtonKind.Second, icon = R.drawable.ic_plus)
        return
    }
    teas.forEachIndexed { index, full ->
        val volume = stringResource(R.string.millilitres, full.tea.volume)
        ChaiRow(
            full.tea.name,
            value = full.grams?.let { stringResource(R.string.grams_and_volume, gramsText(it), volume) } ?: volume,
            dot = full.tea.type,
            first = index == 0,
            onClick = { onTea(full.tea.id) },
        )
    }
    ChaiButton(stringResource(R.string.quick_all), onAll, kind = ChaiButtonKind.Text)
}

private val SortOrder.label: Int
    get() = when (this) {
        SortOrder.Recent -> R.string.sort_recent
        SortOrder.Name -> R.string.sort_name
        SortOrder.Rating -> R.string.sort_rating
    }

private const val CELL_PX = 480
