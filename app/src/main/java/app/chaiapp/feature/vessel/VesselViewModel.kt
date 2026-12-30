package app.chaiapp.feature.vessel

import android.annotation.SuppressLint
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
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.picture
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Чем закончилась страница посуды. */
sealed interface VesselResult {
    /** [onCard]: её сразу поставили чаю, с карточки которого добавляли. */
    data class Added(val id: Long, val name: String, val onCard: Boolean) : VesselResult
    data object Saved : VesselResult
    data object Deleted : VesselResult
    data object Closed : VesselResult
}

class VesselViewModel(private val app: Application, private val repository: TeaRepository, private val desk: AiDesk, private val saved: SavedStateHandle) : ViewModel() {
    private val vesselId = saved.get<String>("id")?.toLongOrNull()
    private val teaId = saved.get<String>("tea")?.toLongOrNull()

    /** Null: ещё читается. */
    var form by mutableStateOf<VesselForm?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var photoFailed by mutableStateOf(false)
    var drawFailed by mutableStateOf(false)
        private set
    var gate by mutableStateOf<AiGate?>(null)
    var result by mutableStateOf<VesselResult?>(null)
        private set
    private var saving = false

    /** Номер, под которым посуду уже записали. */
    private var storedAs: Long? = null
    private var photoJob: Job? = null

    private val token = saved.get<Long>(TOKEN) ?: System.nanoTime().also { saved[TOKEN] = it }
    private val target: AiTarget = vesselId?.let { AiTarget.Vessel(it) } ?: AiTarget.NewVessel(token)

    val drawing: StateFlow<Boolean> = desk.drawing.map { target in it }.stateIn(viewModelScope, SharingStarted.Eagerly, target in desk.drawing.value)

    /** Чаепития в этой посуде. */
    val brews: StateFlow<List<BrewFull>> = (vesselId?.let(repository::brewsIn) ?: flowOf(emptyList())).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Сколько чаёв стоят на этой посуде и перейдут на обычную. */
    val teas: StateFlow<Int> = repository.teas.map { all -> all.count { it.tea.ownVessel != null && it.tea.ownVessel == vesselId && it.tea.status != TeaStatus.Gone } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        desk.edit(target, open = true)
        viewModelScope.launch {
            desk.drawn.filter { it.target == target }.collect { drawn ->
                val stored = storedAs
                when {
                    drawn.photo == null -> drawFailed = true
                    // Рисунок пришёл, когда посуда уже записана, а страница ещё не закрылась
                    stored != null -> repository.setVesselArt(stored, drawn.photo, form?.shot)
                    else -> change { it.withArt(drawn.photo) }
                }
            }
        }
        val kept = saved.get<String>(FORM)?.let(VesselForm::fromJson)
        if (kept != null) {
            form = kept
        } else if (vesselId == null) {
            val kind = VesselKind.entries.firstOrNull { it.name == saved.get<String>("kind") } ?: VesselKind.Gaiwan
            form = VesselForm(token, kind = kind)
        } else {
            viewModelScope.launch {
                val vessel = repository.vessel(vesselId)?.takeIf { !it.gone }
                if (vessel == null) result = VesselResult.Closed else form = VesselForm.edit(vessel, token)
            }
        }
    }

    private fun change(block: (VesselForm) -> VesselForm) {
        val next = form?.let(block) ?: return
        form = next
        saved[FORM] = next.toJson()
    }

    fun photo(name: String) = repository.photos.file(name)
    fun setName(text: String) = change { it.copy(name = text.take(VesselForm.NAME_MAX), touched = true) }
    fun setKind(kind: VesselKind) = change { it.withKind(kind) }
    fun setGongfu(gongfu: Boolean) = change { it.copy(gongfu = gongfu, touched = true) }
    fun setVolume(ml: Int) = change { it.withVolume(ml) }
    fun stepVolume(direction: Int) = change { it.withVolume(it.volume + direction * it.kind.memory(it.gongfu).step) }
    fun setPick(pick: VesselPick) = change { it.copy(pick = pick, touched = true) }

    fun cameraTarget(): Uri = repository.photos.cameraTarget()

    fun importPhoto(uri: Uri, canDraw: Boolean) {
        desk.cancelDrawing(target)
        importing = true
        drawFailed = false
        photoJob = viewModelScope.launch {
            val name = repository.photos.importVessel(uri)
            importing = false
            if (name == null) photoFailed = true else change { it.withShot(name, canDraw) }
        }
    }

    fun removePhoto() {
        drawFailed = false
        change { it.withoutShot() }
    }

    /** Платный запрос: уходит только по кнопке. Рисунок-образец читается файлом: openRawResource это умеет, проверка кода об этом не знает. */
    @SuppressLint("ResourceType")
    fun draw() {
        val now = form ?: return
        val shot = now.shot ?: return
        drawFailed = false
        viewModelScope.launch {
            val sample = withContext(Dispatchers.IO) { app.resources.openRawResource(now.kind.picture).use { it.readBytes() } }
            gate = desk.drawVessel(target, now.kind, shot, sample).takeIf { it != AiGate.Open }
        }
    }

    fun save() {
        if (form == null || saving) return
        saving = true
        viewModelScope.launch {
            photoJob?.join()
            val ready = checkNotNull(form)
            val vessel = ready.toVessel(app.getString(ready.kind.label), drawing.value)
            val id = repository.saveVessel(vessel)
            storedAs = id
            desk.moved(target, AiTarget.Vessel(id))
            // Рисунок успел прийти, пока посуда записывалась
            form?.art?.takeIf { it != ready.art }?.let { repository.setVesselArt(id, it, ready.shot) }
            val onCard = teaId != null && repository.setOwnVessel(teaId, id)
            finish(if (ready.isNew) VesselResult.Added(id, vessel.name, onCard) else VesselResult.Saved)
        }
    }

    fun delete() {
        val id = vesselId ?: return
        if (saving) return
        saving = true
        desk.cancelDrawing(target)
        viewModelScope.launch {
            repository.deleteVessel(id)
            finish(VesselResult.Deleted)
        }
    }

    /** Уйти без сохранения: рисунок для новой посуды или нового снимка класть уже некуда. */
    fun discard() {
        if (saving) return
        desk.cancelDrawing(target)
        finish(VesselResult.Closed)
    }

    private fun finish(value: VesselResult) {
        saved.remove<String>(FORM)
        desk.edit(target, open = false)
        result = value
    }

    override fun onCleared() = desk.edit(target, open = false)

    companion object {
        private const val FORM = "vessel_form"
        private const val TOKEN = "vessel_token"
        val Factory = viewModelFactory { initializer { VesselViewModel(chai, chai.repository, chai.ai, createSavedStateHandle()) } }
    }
}
