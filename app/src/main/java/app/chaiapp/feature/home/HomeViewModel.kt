package app.chaiapp.feature.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.chaiapp.chai
import app.chaiapp.core.data.Draft
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.TeaGroup
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.averageRating
import app.chaiapp.core.tea.lastSeenAt
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.label
import app.chaiapp.feature.form.FormState
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Что показывает полка: всё, одна группа или архив. */
sealed interface ShelfFilter {
    data object All : ShelfFilter
    data object Archive : ShelfFilter
    data class Group(val group: TeaGroup) : ShelfFilter

    val key: String
        get() = when (this) {
            All -> "all"
            Archive -> "archive"
            is Group -> group.name
        }

    companion object {
        fun of(key: String): ShelfFilter = when (key) {
            "archive" -> Archive
            else -> TeaGroup.entries.firstOrNull { it.name == key }?.let(::Group) ?: All
        }
    }
}

/** [asking]: карточки ещё нет, есть только снимки для ИИ. [broken]: запись не разобрать, её можно только удалить. */
data class DraftItem(val id: Long, val name: String, val type: TeaType?, val photo: String?, val asking: Boolean = false, val broken: Boolean = false)

data class ShelfUi(
    /** Данные ещё читаются: пустую полку показывать рано. */
    val loading: Boolean = true,
    val teas: List<TeaFull> = emptyList(),
    val groups: List<TeaGroup> = emptyList(),
    val filter: ShelfFilter = ShelfFilter.All,
    val query: String = "",
    val archived: Int = 0,
    val total: Int = 0,
    val drafts: List<DraftItem> = emptyList(),
    val sort: SortOrder = SortOrder.Recent,
    /** Последние чаи для кнопки «Заварить». */
    val recent: List<TeaFull> = emptyList(),
) {
    val searching: Boolean get() = query.isNotBlank()
    val hasSearch: Boolean get() = total >= SEARCH_FROM
    val isEmpty: Boolean get() = !loading && total == 0 && drafts.isEmpty()

    companion object {
        const val SEARCH_FROM = 10
    }
}

/** Собрать полку. Чистая функция: её проверяют тесты. */
fun buildShelf(
    all: List<TeaFull>,
    drafts: List<Draft>,
    sort: SortOrder,
    wanted: ShelfFilter,
    typed: String,
    locale: Locale,
    typeName: (TeaType) -> String,
): ShelfUi {
    val shelf = all.filter { it.tea.status == TeaStatus.Shelf }
    val archive = all.filter { it.tea.status == TeaStatus.Archive }
    val groups = TeaGroup.entries.filter { group -> shelf.any { it.tea.type.group == group } }
    // Последний чай группы ушёл в архив: фильтр без чаёв не держим
    val filter = if (wanted is ShelfFilter.Group && wanted.group !in groups) ShelfFilter.All else wanted
    val query = if (all.size >= ShelfUi.SEARCH_FROM) typed else ""
    val words = query.trim().lowercase(locale)
    val shown = when {
        words.isNotEmpty() -> all.filter { "${it.tea.name} ${typeName(it.tea.type)} ${it.tea.region}".lowercase(locale).contains(words) }
        filter == ShelfFilter.Archive -> archive
        filter is ShelfFilter.Group -> shelf.filter { it.tea.type.group == filter.group }
        else -> shelf
    }
    val names = Collator.getInstance(locale)
    val recent = compareByDescending<TeaFull> { it.tea.lastSeenAt }.thenByDescending { it.tea.id }
    val order = when (sort) {
        SortOrder.Recent -> recent
        SortOrder.Name -> Comparator<TeaFull> { a, b -> names.compare(a.tea.name, b.tea.name) }.then(recent)
        SortOrder.Rating -> compareByDescending<TeaFull> { it.tea.averageRating ?: 0.0 }.then(recent)
    }
    return ShelfUi(
        loading = false,
        teas = shown.sortedWith(order),
        groups = groups,
        filter = filter,
        query = query,
        archived = archive.size,
        total = all.size,
        drafts = drafts.map { draft ->
            // Нечитаемый черновик остаётся на виду: молча пропавшее выглядит потерей данных
            FormState.fromJson(draft.form)?.let { DraftItem(draft.id, it[app.chaiapp.feature.form.Field.Name].trim(), it.type, it.photo ?: it.ask.pack ?: it.ask.leaf, it.ask.waiting) }
                ?: DraftItem(draft.id, "", null, null, broken = true)
        },
        sort = sort,
        recent = shelf.sortedWith(recent).take(4),
    )
}

class HomeViewModel(app: Application, val repository: TeaRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val filter = saved.getStateFlow("filter", "all")
    private val query = saved.getStateFlow("query", "")

    val shelf: StateFlow<ShelfUi> =
        combine(repository.teas, repository.drafts, repository.sort, filter, query) { teas, drafts, sort, filter, query ->
            buildShelf(teas, drafts, sort, ShelfFilter.of(filter), query, app.resources.appLocale()) { app.getString(it.label) }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfUi())

    /** Null: ещё читается. */
    val brews: StateFlow<List<BrewFull>?> = repository.diary.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val toad: StateFlow<Int> = repository.toad.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Текст поиска отдельно от полки: поле не должно ждать, пока список пересчитается. */
    var typed by mutableStateOf(query.value)
        private set

    fun setFilter(value: ShelfFilter) {
        saved["filter"] = value.key
    }

    fun setQuery(value: String) {
        typed = value
        saved["query"] = value
    }

    fun deleteDraft(id: Long) {
        viewModelScope.launch { repository.deleteDraft(id) }
    }

    fun setSort(order: SortOrder) {
        viewModelScope.launch { repository.setSort(order) }
    }

    companion object {
        val Factory = viewModelFactory { initializer { HomeViewModel(chai, chai.repository, createSavedStateHandle()) } }
    }
}
