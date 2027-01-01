package app.chaiapp.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.averageRating
import app.chaiapp.core.tea.brewsLeft
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.cardShadow
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.CELL_PX
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiFade
import app.chaiapp.core.ui.ChaiIconButton
import app.chaiapp.core.ui.ChaiNavBar
import app.chaiapp.core.ui.ChaiNavRail
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSearch
import app.chaiapp.core.ui.Entry
import app.chaiapp.core.ui.HERO_PX
import app.chaiapp.core.ui.KindSheet
import app.chaiapp.core.ui.LocalDishes
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.MeltSide
import app.chaiapp.core.ui.NavItem
import app.chaiapp.core.ui.OwnPicture
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.ROW_PX
import app.chaiapp.core.ui.RowAlignment
import app.chaiapp.core.ui.Scene
import app.chaiapp.core.ui.ScenePet
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.ShelfAlignment
import app.chaiapp.core.ui.TeaPhoto
import app.chaiapp.core.ui.TitleRow
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.agoText
import app.chaiapp.core.ui.fog
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isWideWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.melt
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.ratingText
import app.chaiapp.core.ui.readyPhoto
import app.chaiapp.core.ui.rememberTourList
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.diary.diaryPage
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

enum class Tab { Teas, Diary }

/** Полка из двух сторон: чаи и своя посуда. */
enum class ShelfSide { Teas, Vessels }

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
    val onProfile: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onVessel: (Long) -> Unit = {},
    val onNewVessel: (VesselKind) -> Unit = {},
)

private enum class HomeSheet { Sort, Quick, Kind }

/** Что сейчас показано над панелью. */
private enum class Place { Teas, Vessels, Diary }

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
    side: ShelfSide = ShelfSide.Teas,
    onSide: (ShelfSide) -> Unit = {},
) {
    var sheet by rememberSaveable { mutableStateOf<HomeSheet?>(null) }

    val teas = NavItem(stringResource(R.string.tab_teas), R.drawable.ic_leaf, tab == Tab.Teas) { onTab(Tab.Teas) }
    val diary = NavItem(stringResource(R.string.tab_diary), R.drawable.ic_diary, tab == Tab.Diary) { onTab(Tab.Diary) }
    val go = stringResource(if (clock == null) R.string.brew else R.string.to_timer)
    val onGo = if (clock == null) ({ sheet = HomeSheet.Quick }) else actions.onTimer

    // Полка и дневник помнят, до какого места их пролистали
    val places = rememberSaveableStateHolder()
    val page: @Composable (Place, Dp) -> Unit = { which, bottom ->
        places.SaveableStateProvider(which.name) {
            when (which) {
                Place.Teas -> Shelf(ui, typed, photo, now, bottom, actions, onSide, onSort = { sheet = HomeSheet.Sort })
                Place.Vessels -> Vessels(bottom, actions, onSide, onAdd = { sheet = HomeSheet.Kind })
                // Кот встречает только тех, кто ещё ни разу не заваривал: дальше на этом месте жаба
                Place.Diary -> if (brews == null || brews.isEmpty() && toad == 0) DiaryEmpty(ui, brews == null, bottom, actions) else Diary(brews, toad, photo, now, bottom, actions)
            }
        }
    }
    val place = if (tab == Tab.Diary) Place.Diary else if (side == ShelfSide.Vessels) Place.Vessels else Place.Teas
    val body: @Composable (Modifier, Dp) -> Unit = { modifier, bottom ->
        AnimatedContent(place, modifier, transitionSpec = { ChaiFade.tabs() }, label = "tab") { page(it, bottom) }
    }
    BackHandler(place != Place.Teas) { if (tab == Tab.Diary) onTab(Tab.Teas) else onSide(ShelfSide.Teas) }
    if (isWideWindow()) {
        Row(Modifier.fillMaxSize().fog()) {
            ChaiNavRail(teas, diary, go, onGo, clock = clock)
            body(Modifier.weight(1f).fillMaxHeight(), WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ChaiSpace.s8)
        }
    } else {
        Box(Modifier.fillMaxSize().fog()) {
            // Список уходит под панель, поэтому снизу у него запас на её высоту
            val bars = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            body(Modifier.fillMaxSize(), bars + ChaiSize.underNav)
            ChaiNavBar(teas, diary, go, onGo, Modifier.align(Alignment.BottomCenter), clock)
        }
    }

    val close = { sheet = null }
    SheetHost(sheet, { sheet = null }) { shown ->
        when (shown) {
            HomeSheet.Sort -> {
                SortSheet(ui.sort) {
                    actions.onSort(it)
                    close()
                }
            }
            HomeSheet.Kind -> {
                KindSheet(stringResource(R.string.vessel_kind_new), null) {
                    close()
                    actions.onNewVessel(it)
                }
            }
            HomeSheet.Quick -> {
                QuickSheet(
                    ui.recent, now,
                    onTea = {
                        close()
                        actions.onBrew(it)
                    },
                    onAll = {
                        close()
                        onTab(Tab.Teas)
                        onSide(ShelfSide.Teas)
                        actions.onFilter(ShelfFilter.All)
                    },
                    onAdd = {
                        close()
                        actions.onAdd()
                    },
                )
            }
        }
    }
}

@Composable
private fun sidePadding(): PaddingValues {
    val insets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(start = if (isWideWindow()) 0.dp else insets.calculateLeftPadding(direction), end = insets.calculateRightPadding(direction))
}

@Composable
private fun Shelf(ui: ShelfUi, typed: String, photo: (String) -> File, now: Long, bottom: Dp, actions: ShelfActions, onSide: (ShelfSide) -> Unit, onSort: () -> Unit) {
    if (ui.loading) return
    if (ui.isEmpty) {
        EmptyPage(
            bottom,
            title = { ShelfTitle(ShelfSide.Teas, onSide) },
            text = R.string.shelf_empty to if (LocalPets.current) R.string.shelf_empty_text else R.string.shelf_empty_text_plain,
            onAdd = R.string.add_tea to actions.onAdd,
        )
        return
    }
    val archive = ui.filter == ShelfFilter.Archive && !ui.searching
    // «Недавние»: первый чай крупно, его чаще всего и заваривают
    val big = ui.teas.firstOrNull()?.tea?.id.takeIf { ui.sort == SortOrder.Recent && !ui.searching && !archive }
    ShelfGrid(bottom) {
        wide("title") {
            ShelfTitle(ShelfSide.Teas, onSide) {
                ChaiIconButton(R.drawable.ic_sort, stringResource(R.string.sort_label, stringResource(ui.sort.label)), onSort)
                ChaiIconButton(R.drawable.ic_jar_add, stringResource(R.string.add_tea), actions.onAdd, Modifier.tourAnchor("add"))
            }
        }
        if (ui.hasSearch) {
            wide("search") { ChaiSearch(typed, actions.onQuery, stringResource(R.string.search), stringResource(R.string.clear)) }
        }
        if (!ui.searching) {
            wide("filters") { Box(Modifier.tourAnchor("filters", ChaiShape.fieldCorner)) { Filters(ui, actions.onFilter) } }
            ui.drafts.forEach { draft ->
                wide("draft-${draft.id}") { DraftRow(draft, photo) { actions.onDraft(draft.id) } }
            }
        }
        if (ui.teas.isEmpty()) {
            wide("empty") { NothingHere(ui, archive) }
        } else {
            items(ui.teas, key = { it.tea.id }, span = { if (it.tea.id == big) GridItemSpan(maxLineSpan) else GridItemSpan(1) }) {
                TeaCard(it, photo, now, ui.searching, it.tea.id == big, Modifier.animateItem().tourAnchor("tea-${it.tea.id}")) { actions.onTea(it.tea.id) }
            }
        }
    }
}

/** Заголовок полки он же переключатель «Чаи / Посуда». */
@Composable
private fun ShelfTitle(side: ShelfSide, onSide: (ShelfSide) -> Unit, actions: @Composable () -> Unit = {}) = TitleRow(actions = actions) {
    val sides = listOf(ShelfSide.Teas to stringResource(R.string.side_teas), ShelfSide.Vessels to stringResource(R.string.side_vessels))
    Words(sides, side, stringResource(R.string.shelf_sides), onSide, title = true)
}

/** Своя посуда на полке. */
@Composable
private fun Vessels(bottom: Dp, actions: ShelfActions, onSide: (ShelfSide) -> Unit, onAdd: () -> Unit) {
    val dishes = LocalDishes.current
    if (dishes.loading) return
    if (dishes.here.isEmpty()) {
        EmptyPage(bottom, { ShelfTitle(ShelfSide.Vessels, onSide) }, R.string.vessels_empty to R.string.vessels_empty_text, R.string.vessel_add to onAdd)
        return
    }
    ShelfGrid(bottom) {
        wide("title") {
            ShelfTitle(ShelfSide.Vessels, onSide) { ChaiIconButton(R.drawable.ic_plus, stringResource(R.string.vessel_add), onAdd) }
        }
        items(dishes.here, key = { it.id }) { own ->
            VesselCard(own, own.id in dishes.drawing, Modifier.animateItem().tourAnchor("vessel-${own.id}")) { actions.onVessel(own.id) }
        }
    }
}

/** Плитка посуды светлая: цвет на полку приносит только чай. */
@Composable
private fun VesselCard(own: OwnVessel, drawing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(ChaiShape.card)
            .background(ChaiColors.surface)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = ChaiSpace.s4, bottom = ChaiSpace.s2).height(ChaiSize.vesselLarge), contentAlignment = Alignment.Center) {
            if (drawing) {
                Text(stringResource(R.string.vessel_drawing), style = ChaiType.caption, color = ChaiColors.inkSoft)
            } else {
                OwnPicture(own, ChaiSize.vesselLarge)
            }
        }
        Column(Modifier.padding(start = ChaiSpace.s3, end = ChaiSpace.s3, bottom = ChaiSpace.s3)) {
            Text(own.name, style = ChaiType.card, color = ChaiColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.millilitres, own.volume), style = ChaiType.caption, color = ChaiColors.inkSoft)
        }
    }
}

/** Сетка полки: и для чаёв, и для посуды. */
@Composable
private fun ShelfGrid(bottom: Dp, content: LazyGridScope.() -> Unit) {
    val scale = LocalDensity.current.fontScale
    val cell = (if (isWideWindow()) ChaiSize.shelfCellWide else ChaiSize.shelfCell) * maxOf(1f, scale)
    Box(Modifier.fillMaxSize().padding(sidePadding()), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(cell),
            modifier = Modifier.widthIn(max = ChaiSize.content + ChaiSpace.s8).fillMaxHeight(),
            contentPadding = PaddingValues(start = ChaiSpace.s4, end = ChaiSpace.s4, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            content = content,
        )
    }
}

/** Заголовок и посередине кот: полка или дневник без записей. */
@Composable
private fun EmptyPage(bottom: Dp, title: @Composable () -> Unit, text: Pair<Int, Int>, onAdd: Pair<Int, () -> Unit>?) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(
        Modifier.fillMaxSize().padding(sidePadding()).padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = top),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        title()
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = bottom), contentAlignment = Alignment.Center) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Scene(stringResource(text.first), stringResource(text.second), picture = { ShelfCat() }) {
                    if (onAdd != null) ChaiButton(stringResource(onAdd.first), onAdd.second, Modifier.padding(top = ChaiSpace.s4), ChaiButtonKind.Second, icon = R.drawable.ic_plus)
                }
            }
        }
    }
}

@Composable
private fun ShelfCat() = ScenePet(R.drawable.pet_cat, stringResource(R.string.cat_shelf))

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { Box(contentAlignment = Alignment.Center) { content() } }

/** Ряд разделов выходит за поля экрана и тает у правого края, чтобы было видно, что он листается. */
@Composable
private fun Filters(ui: ShelfUi, onFilter: (ShelfFilter) -> Unit) {
    val archive = stringResource(R.string.archive)
    val items = buildList {
        add(ShelfFilter.All to stringResource(R.string.group_all))
        ui.groups.forEach { add(ShelfFilter.Group(it) to stringResource(it.label)) }
        add(ShelfFilter.Archive to if (ui.archived > 0) "$archive ${ui.archived}" else archive)
    }
    Words(
        items, ui.filter, stringResource(R.string.field_type), onFilter,
        Modifier.layout { measurable, constraints ->
            val side = ChaiSpace.s4.roundToPx()
            val row = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + side * 2, maxWidth = constraints.maxWidth + side * 2))
            layout(constraints.maxWidth, row.height) { row.place(-side, 0) }
        },
        scroll = true,
    )
}

/** Чай на полке: фото тает в цвете типа, ниже имя, тип и дата, справа пиала со средней оценкой. */
@Composable
private fun TeaCard(full: TeaFull, photo: (String) -> File, now: Long, markArchive: Boolean, big: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tea = full.tea
    val side = if (big) ChaiSpace.s4 else ChaiSpace.s3
    val height = if (big) ChaiSize.photoBig else ChaiSize.photoSmall
    Column(
        modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(ChaiShape.card)
            .background(tea.type.colors.tint)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        val frame = Modifier.fillMaxWidth().height(height).melt(MeltSide.Bottom, height * 0.38f)
        TeaPhoto(tea.type, tea.photo?.let(photo), if (big) HERO_PX else CELL_PX, frame, alignment = ShelfAlignment)
        Column(Modifier.padding(start = side, end = side, bottom = side)) {
            Text(tea.name, style = if (big) ChaiType.title else ChaiType.card, color = ChaiColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    val type = stringResource(tea.type.label)
                    Text(
                        if (markArchive && tea.status == TeaStatus.Archive) stringResource(R.string.type_in_archive, type) else type,
                        style = ChaiType.caption, color = ChaiColors.inkSoft,
                    )
                    val ago = agoText(tea.lastBrewAt, now)
                    val left = if (big) leftText(full) else null
                    Text(if (left == null) ago else "$ago, $left", style = ChaiType.caption, color = ChaiColors.inkSoft)
                }
                tea.averageRating?.let {
                    Bowl(tea.type.colors.brew, BowlSize.Small, numberText(it, 1), label = ratingText(tea))
                }
            }
        }
    }
}

/** «осталось на 10 заварок»: у первого чая на полке. */
@Composable
private fun leftText(full: TeaFull): String? {
    val brews = full.brewsLeft
    return when {
        full.packTotal <= 0 -> null
        full.left <= 0 -> stringResource(R.string.shelf_gone)
        brews == null -> null
        brews < 1 -> stringResource(R.string.shelf_not_enough)
        else -> pluralStringResource(R.plurals.shelf_brews, brews, brews)
    }
}

@Composable
private fun DraftRow(draft: DraftItem, photo: (String) -> File, onClick: () -> Unit) {
    val own = draft.photo?.let(photo)
    val hasPhoto = own != null || draft.type?.readyPhoto() != null
    Entry(
        (draft.type ?: TeaType.Other).colors.tint, onClick,
        photo = if (!hasPhoto) null else ({ TeaPhoto(draft.type, own, ROW_PX, it, alignment = RowAlignment) }),
        mark = { Text(stringResource(if (draft.broken) R.string.draft_open else R.string.draft_continue), style = ChaiType.label, color = ChaiColors.ink) },
    ) {
        val name = if (draft.broken) stringResource(R.string.draft_broken) else draft.name.ifEmpty { stringResource(R.string.new_tea) }
        Text(name, style = ChaiType.card, color = ChaiColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(stringResource(if (draft.broken) R.string.draft_broken_caption else R.string.draft_caption), style = ChaiType.caption, color = ChaiColors.inkSoft)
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
    Scene(
        stringResource(title), stringResource(text), Modifier.padding(top = ChaiSpace.s8),
        picture = { if (ui.searching) ScenePet(R.drawable.pet_cat_search, stringResource(R.string.cat_search)) else ShelfCat() },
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
        item("title") { DiaryTitle(actions) }
        diaryPage(brews, toad, now, photo, actions.onEntry, actions.onRate, actions.onHistory, pets, actions.onProfile)
    }
}

@Composable
private fun DiaryTitle(actions: ShelfActions) = ScreenTitle(stringResource(R.string.title_diary)) {
    ChaiIconButton(R.drawable.ic_settings, stringResource(R.string.settings_title), actions.onSettings, Modifier.tourAnchor("settings"))
}

@Composable
private fun DiaryEmpty(ui: ShelfUi, loading: Boolean, bottom: Dp, actions: ShelfActions) {
    if (loading) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Box(Modifier.fillMaxWidth().padding(sidePadding()).padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = top), contentAlignment = Alignment.TopCenter) { DiaryTitle(actions) }
        return
    }
    EmptyPage(
        bottom, { DiaryTitle(actions) }, R.string.diary_empty to R.string.diary_empty_text,
        onAdd = (R.string.add_tea to actions.onAdd).takeIf { !ui.loading && ui.total == 0 },
    )
}

@Composable
fun SortSheet(current: SortOrder, onPick: (SortOrder) -> Unit) {
    SheetTitle(stringResource(R.string.sort))
    SortOrder.entries.forEach { PickRow(stringResource(it.label), it == current, { onPick(it) }, first = it.ordinal == 0) }
}

@Composable
fun QuickSheet(teas: List<TeaFull>, now: Long, onTea: (Long) -> Unit, onAll: () -> Unit, onAdd: () -> Unit) {
    SheetTitle(stringResource(R.string.quick_title))
    if (teas.isEmpty()) {
        Text(stringResource(R.string.quick_none), style = ChaiType.body, color = ChaiColors.inkSoft)
        ChaiButton(stringResource(R.string.add_tea), onAdd, Modifier.padding(top = ChaiSpace.s4).fillMaxWidth(), ChaiButtonKind.Second, icon = R.drawable.ic_plus)
        return
    }
    teas.forEachIndexed { index, full ->
        val volume = stringResource(R.string.millilitres, full.tea.volume)
        ChaiRow(
            full.tea.name,
            caption = stringResource(R.string.dotted, stringResource(full.tea.type.label), agoText(full.tea.lastBrewAt, now).lowercase()),
            value = full.grams?.let { stringResource(R.string.grams_and_volume, gramsText(it), volume) } ?: volume,
            first = index == 0,
            onClick = { onTea(full.tea.id) },
        )
    }
    ChaiButton(stringResource(R.string.quick_all), onAll, Modifier.offset(x = -ChaiSpace.s3), ChaiButtonKind.Text)
}

private val SortOrder.label: Int
    get() = when (this) {
        SortOrder.Recent -> R.string.sort_recent
        SortOrder.Name -> R.string.sort_name
        SortOrder.Rating -> R.string.sort_rating
    }

