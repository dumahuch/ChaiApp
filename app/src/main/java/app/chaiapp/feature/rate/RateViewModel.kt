package app.chaiapp.feature.rate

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
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.feature.brew.Brewing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Что оцениваем: только что выпитое чаепитие или запись дневника. */
data class RateSubject(
    val teaName: String,
    val type: TeaType,
    /** 0: вес не указан. */
    val grams: Double,
    val vessel: Vessel,
    val volume: Int,
    val infusions: Int,
    /** Запись дневника, какой она была до правки. Null: чаепитие новое. */
    val old: Brew? = null,
    val ownVessel: Long? = null,
)

class RateViewModel(
    private val brewing: Brewing,
    private val repository: TeaRepository,
    private val background: CoroutineScope,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val brewId = saved.get<String>("brew")?.toLongOrNull()

    var subject by mutableStateOf<RateSubject?>(null)
        private set

    /** Оценивать нечего: чаепитие уже записано или запись удалена. */
    var gone by mutableStateOf(false)
        private set
    var rating by mutableStateOf(saved["rating"] ?: 0)
        private set
    var note by mutableStateOf(saved["note"] ?: "")
        private set
    private var saving = false

    val changed: Boolean get() = subject?.old?.let { it.rating != rating || it.note != note.trim() } ?: false
    val canSave: Boolean get() = rating > 0 || changed

    init {
        viewModelScope.launch {
            val found = if (brewId == null) fromSession() else fromDiary(brewId)
            if (found == null) gone = true
            subject = found
        }
    }

    private suspend fun fromSession(): RateSubject? {
        brewing.ready.first { it }
        val session = brewing.session.value ?: return null
        val tea = repository.tea(session.teaId)?.tea ?: return null
        // Возвращались к проливам или приложение закрыл Android: набранное ждёт в самом чаепитии
        if (saved.get<Int>("rating") == null) rating = session.rating
        if (saved.get<String>("note") == null) note = session.note
        val infusions = session.result(brewing.clock, partial = true).count { it > 0 }
        return RateSubject(tea.name, tea.type, session.grams ?: 0.0, session.vessel, session.volume, infusions, ownVessel = session.ownVessel)
    }

    private suspend fun fromDiary(id: Long): RateSubject? {
        val brew = repository.brew(id) ?: return null
        val tea = repository.tea(brew.teaId)?.tea ?: return null
        // После возвращения из фона набранное важнее записанного
        if (saved.get<Int>("rating") == null) rating = brew.rating
        if (saved.get<String>("note") == null) note = brew.note
        return RateSubject(tea.name, tea.type, brew.grams, brew.vessel, brew.volume, brew.seconds.count { it > 0 }, brew, brew.ownVessel)
    }

    fun setStars(value: Int) {
        rating = value
        saved["rating"] = value
        jot()
    }

    fun setText(value: String) {
        note = value.take(NOTE_MAX)
        saved["note"] = note
        jot()
    }

    private fun jot() {
        if (brewId == null && !saving) brewing.jot(rating, note)
    }

    /** Записать новое чаепитие. [onDone] получает чай с новым остатком. */
    fun record(withRating: Boolean, onDone: (TeaFull) -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            val tea = brewing.record(if (withRating) rating else 0, note)
            saving = false
            if (tea != null) onDone(tea) else gone = true
        }
    }

    /** Сохранить правку. Возвращает отмену. */
    fun saveEdit(): () -> Unit {
        val old = subject?.old ?: return {}
        val newRating = rating
        val newNote = note
        background.launch { repository.rateBrew(old.id, newRating, newNote) }
        return { background.launch { repository.rateBrew(old.id, old.rating, old.note) } }
    }

    companion object {
        private const val NOTE_MAX = 2000
        val Factory = viewModelFactory {
            initializer { RateViewModel(chai.brewing, chai.repository, chai.background, createSavedStateHandle()) }
        }
    }
}
