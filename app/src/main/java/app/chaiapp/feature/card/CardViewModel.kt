package app.chaiapp.feature.card

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.chaiapp.chai
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.Vessel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [loading]: чай ещё читается. Прочитан, а [full] пуст: такой карточки уже нет. */
data class CardUi(
    val loading: Boolean = true,
    val full: TeaFull? = null,
    val currency: String = TeaRepository.DEFAULT_CURRENCY,
    /** Чаепития этого чая из дневника, свежие сверху. */
    val brews: List<Brew> = emptyList(),
)

class CardViewModel(private val repository: TeaRepository, private val background: CoroutineScope, saved: SavedStateHandle) : ViewModel() {
    private val id = checkNotNull(saved.get<String>("id")).toLong()
    val shops = repository.shops.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ui: StateFlow<CardUi> = combine(repository.watchTea(id), repository.currency, repository.brews(id)) { full, currency, brews ->
        CardUi(false, full?.takeIf { it.tea.status != TeaStatus.Gone }, currency, brews)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardUi())

    fun photo(name: String) = repository.photos.file(name)

    fun setVessel(vessel: Vessel) = run { repository.setVessel(id, vessel) }
    fun setOwnVessel(own: OwnVessel) = run { repository.setOwnVessel(id, own.id) }
    fun setVolume(volume: Int) = run { repository.setVolume(id, volume) }
    fun stepVolume(direction: Int) = run { repository.stepVolume(id, direction) }
    fun setGrams(value: Double) = run { repository.setGrams(id, value) }
    fun stepGrams(direction: Int) = run { repository.stepGrams(id, direction) }
    fun addPack(pack: Pack) = run { repository.addPack(id, pack) }
    fun setStatus(status: TeaStatus) = run { repository.setStatus(id, status) }

    fun resetTweaks(onDone: (List<Tweak>) -> Unit) {
        viewModelScope.launch { onDone(repository.resetTweaks(id)) }
    }

    fun restoreTweaks(tweaks: List<Tweak>) = run { repository.restoreTweaks(tweaks) }

    /** Экран может закрыться раньше, чем база запишет, поэтому запись от него не зависит. */
    private fun run(block: suspend () -> Unit) {
        background.launch { block() }
    }

    companion object {
        val Factory = viewModelFactory { initializer { CardViewModel(chai.repository, chai.background, createSavedStateHandle()) } }
    }
}
