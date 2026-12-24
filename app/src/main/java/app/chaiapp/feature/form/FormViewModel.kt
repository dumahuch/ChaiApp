package app.chaiapp.feature.form

import android.app.Application
import android.net.Uri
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
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Чем закончилась форма: экран сам решает, куда идти. */
sealed interface FormResult {
    data class Added(val id: Long) : FormResult
    data object Saved : FormResult
    data object Closed : FormResult
}

class FormViewModel(private val app: Application, private val repository: TeaRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val teaId = saved.get<String>("tea")?.toLongOrNull()
    private val draftId = saved.get<String>("draft")?.toLongOrNull()

    /** Null: карточка или черновик ещё читаются. */
    var form by mutableStateOf<FormState?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var photoFailed by mutableStateOf(false)
    var result by mutableStateOf<FormResult?>(null)
        private set

    /** Поле с ошибкой, к которому надо подвинуть экран. */
    var jumpTo by mutableStateOf<Field?>(null)
    private var saving = false
    private var photoJob: Job? = null

    val currency: StateFlow<String> = repository.currency.stateIn(viewModelScope, SharingStarted.Eagerly, TeaRepository.DEFAULT_CURRENCY)

    init {
        // Android мог закрыть приложение, пока форма была открыта: тогда продолжаем с того же места
        val kept = saved.get<String>(FORM)?.let(FormState::fromJson)
        if (kept != null) {
            form = kept.copy(draftId = draftId)
        } else {
            viewModelScope.launch {
                form = when {
                    teaId != null -> repository.tea(teaId)?.takeIf { !it.isGone }?.let { FormState.edit(it, ::number) }
                    draftId != null -> repository.draft(draftId)?.let { FormState.fromJson(it.form) }?.copy(draftId = draftId)
                    else -> FormState()
                }
                if (form == null) result = FormResult.Closed
            }
        }
    }

    fun photo(name: String) = repository.photos.file(name)
    private fun number(value: Double) = numberText(value, app.resources.appLocale())

    private fun change(block: (FormState) -> FormState) {
        val next = form?.let(block) ?: return
        form = next
        saved[FORM] = next.toJson()
    }

    fun setValue(field: Field, value: String) = change { it.with(field, value) }
    fun leave(field: Field) = change { it.checked(field) }
    fun setType(type: TeaType) = change { it.withType(type, ::number) }
    fun stepRinses(direction: Int) = change { it.withRinses(it.rinses + direction) }
    fun removePhoto() = change { it.copy(photo = null, touched = true) }

    fun cameraTarget(): Uri = repository.photos.cameraTarget()

    fun importPhoto(uri: Uri) {
        importing = true
        photoJob = viewModelScope.launch {
            val name = repository.photos.import(uri)
            importing = false
            if (name == null) photoFailed = true else change { it.copy(photo = name, touched = true) }
        }
    }

    fun save() {
        val checked = form?.checkedAll() ?: return
        form = checked
        if (!checked.canSave) {
            jumpTo = Field.entries.firstOrNull { it in checked.errors }
            return
        }
        if (saving) return
        saving = true
        viewModelScope.launch {
            val ready = checked.copy(photo = photoWhenLoaded())
            val id = repository.saveTea(teaId, ready.draftId) { old, now -> ready.toTea(old, now) to ready.toPacks(old?.packs.orEmpty(), currency.value) }
            finish(if (teaId == null) FormResult.Added(id) else FormResult.Saved)
        }
    }

    /** Снимок ещё пережимается: сохранять без него нельзя, он бы молча пропал. */
    private suspend fun photoWhenLoaded(): String? {
        photoJob?.join()
        return form?.photo
    }

    fun keepDraft() = closing { repository.saveDraft(it.draftId, it.copy(photo = photoWhenLoaded()).toJson()) }
    fun discard() = closing { form -> form.draftId?.let { repository.deleteDraft(it) } }

    private fun closing(block: suspend (FormState) -> Unit) {
        val current = form ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            block(current)
            finish(FormResult.Closed)
        }
    }

    private fun finish(value: FormResult) {
        saved.remove<String>(FORM)
        result = value
    }

    companion object {
        private const val FORM = "form"
        val Factory = viewModelFactory { initializer { FormViewModel(chai, chai.repository, createSavedStateHandle()) } }
    }
}
