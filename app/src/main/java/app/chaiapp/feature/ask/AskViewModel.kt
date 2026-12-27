package app.chaiapp.feature.ask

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
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.tea.linkOf
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Новый чай через ИИ: фото, ожидание, ошибка. Готовый ответ открывает уже обычная форма. */
class AskViewModel(
    private val repository: TeaRepository,
    private val desk: AiDesk,
    private val background: CoroutineScope,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val draft = MutableStateFlow(saved.get<Long>(DRAFT) ?: saved.get<String>("draft")?.toLongOrNull())
    val draftId: Long? get() = draft.value

    /** Null: черновик ещё читается. */
    var form by mutableStateOf<FormState?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var photoFailed by mutableStateOf(false)

    /** Почему запрос не ушёл. */
    var gate by mutableStateOf<AiGate?>(null)

    /** Карточка уже заполнена (или её решили заполнить самим): дальше форма. */
    var ready by mutableStateOf(false)
        private set

    /** Черновика больше нет. */
    var gone by mutableStateOf(false)
        private set

    val state: StateFlow<AskState?> = combine(desk.asks, draft) { asks, id -> id?.let { asks[AiTarget.Draft(it)] } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val isEmpty: Boolean get() = form.let { it == null || (!it.ask.hasPhoto && it[Field.Name].isBlank() && it.ask.link.isBlank()) }

    init {
        // Незаконченное после выгрузки приложения важнее того, что лежит в базе
        val kept = saved.get<String>(FORM)?.let(FormState::fromJson)
        viewModelScope.launch {
            val stored = draft.value?.let { id -> repository.draft(id)?.let { FormState.fromJson(it.form) } }
            when {
                stored != null && !stored.ask.waiting -> ready = true
                kept != null -> form = kept
                stored != null -> form = stored
                draft.value != null -> gone = true
                else -> {
                    // Ссылкой могли поделиться из браузера: она уже проверена, но доверия к чужому тексту нет
                    val link = saved.get<String>("link")?.let(::linkIn).orEmpty()
                    form = FormState(ask = AskData(waiting = true, link = link, picture = repository.prefsNow().ai.picture))
                }
            }
        }
    }

    private fun change(block: (FormState) -> FormState) {
        val next = form?.let(block) ?: return
        form = next
        saved[FORM] = next.toJson()
    }

    private fun changeAsk(block: (AskData) -> AskData) = change { it.copy(ask = block(it.ask), touched = true) }

    fun photo(name: String) = repository.photos.file(name)
    fun cameraTarget(): Uri = repository.photos.cameraTarget()
    fun setName(text: String) = change { it.with(Field.Name, text) }
    fun setLink(text: String) = changeAsk { it.copy(link = text.take(1000)) }
    fun setPicture(kind: PictureKind) {
        changeAsk { it.copy(picture = kind) }
        background.launch { repository.setAiPicture(kind) }
    }
    fun remove(shot: Shot) = put(shot, null)

    private fun put(shot: Shot, name: String?) = changeAsk { if (shot == Shot.Pack) it.copy(pack = name) else it.copy(leaf = name) }

    fun importPhoto(shot: Shot, uri: Uri) {
        importing = true
        viewModelScope.launch {
            val name = repository.photos.import(uri)
            importing = false
            if (name == null) photoFailed = true else put(shot, name)
        }
    }

    private suspend fun store(form: FormState): Long = repository.saveDraft(draft.value, form.toJson()).also {
        draft.value = it
        saved[DRAFT] = it
    }

    /** Черновик записан раньше, чем ушёл запрос: ответу есть куда лечь, что бы ни случилось с экраном. */
    fun fill() {
        val current = form ?: return
        if (askProblem(current) != null || importing) return
        viewModelScope.launch {
            val clean = current.copy(ask = current.ask.copy(link = linkOf(current.ask.link).orEmpty(), waiting = true))
            val id = store(clean)
            desk.clear(AiTarget.Draft(id))
            gate = desk.fill(id).takeIf { it != AiGate.Open }
        }
    }

    fun cancelRequest() {
        draftId?.let { desk.cancel(AiTarget.Draft(it)) }
    }

    fun dismissError() {
        draftId?.let { desk.clear(AiTarget.Draft(it)) }
        // Пропавший снимок освобождает своё место: туда можно снять новый
        if (form?.let { present(it) != it } == true) change(::present)
    }

    /** «Повторить». Снимка больше нет: сначала показываем пустое место, без него молча не отправляем. */
    fun retry() {
        val current = form ?: return
        val lost = (state.value as? AskState.Failed)?.error == AiError.Lost
        if (lost && present(current) != current) dismissError() else fill()
    }

    /**
     * Черновик не открылся: снимаем заново в новый черновик, прежний не трогаем.
     * Название и ссылка ещё в памяти, они остаются.
     */
    fun startOver() {
        draftId?.let { desk.clear(AiTarget.Draft(it)) }
        draft.value = null
        saved.remove<Long>(DRAFT)
        saved.remove<String>("draft")
        change { it.copy(ask = it.ask.copy(pack = null, leaf = null)) }
    }

    /** Без имён снимков, файлов которых уже нет. */
    private fun present(form: FormState) = form.copy(
        ask = form.ask.copy(pack = form.ask.pack?.takeIf(repository.photos::has), leaf = form.ask.leaf?.takeIf(repository.photos::has)),
    )

    /** Дальше без ИИ: название и снимок чая переходят в обычную форму. */
    fun manual() {
        val current = present(form ?: return)
        val link = linkOf(current.ask.link).orEmpty()
        viewModelScope.launch {
            val id = store(current.copy(photo = current.ask.leaf, ask = current.ask.copy(waiting = false, link = link), sources = listOf(link).filter { it.isNotEmpty() }, touched = true))
            desk.clear(AiTarget.Draft(id))
            ready = true
        }
    }

    /** Уйти. True: снятое осталось черновиком. */
    fun leave(): Boolean {
        val id = draftId
        if (id != null) desk.clear(AiTarget.Draft(id))
        val current = form
        if (current == null || isEmpty) {
            if (id != null) background.launch { repository.deleteDraft(id) }
            return false
        }
        background.launch { draft.value = repository.saveDraft(draft.value, current.toJson()) }
        return true
    }

    fun throwAway() {
        // Черновик пишется в фоне: номер у него появится чуть позже нажатия
        background.launch { draftId?.let { repository.deleteDraft(it) } }
    }

    companion object {
        private const val FORM = "form"
        private const val DRAFT = "made"
        val Factory = viewModelFactory { initializer { AskViewModel(chai.repository, chai.ai, chai.background, createSavedStateHandle()) } }
    }
}
