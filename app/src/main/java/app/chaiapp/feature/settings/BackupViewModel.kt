package app.chaiapp.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.chaiapp.ChaiApplication
import app.chaiapp.chai
import app.chaiapp.core.data.Backup
import app.chaiapp.core.data.BackupFailed
import app.chaiapp.core.data.Incoming
import app.chaiapp.core.data.NewerBackup
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupBusy { Saving, Reading, Restoring }

/** Почему файл не подошёл или замена не удалась. */
enum class BackupProblem { Bad, Newer, Unreadable, NoSpace, Failed }

/** Что спросить перед заменой данных. */
data class RestoreAsk(val teas: Int, val brews: Int, val replaces: Boolean, val brewing: Boolean)

data class BackupState(
    val busy: BackupBusy? = null,
    /** Копия не записалась. Держится на экране, пока не получится. */
    val saveError: BackupFailed.Reason? = null,
    val ask: RestoreAsk? = null,
    val problem: BackupProblem? = null,
    /** Когда сохранены данные, бывшие до восстановления. */
    val previousAt: Long? = null,
)

enum class BackupEvent { Saved, Restored, RestoredWithUndo, Undone }

/** Долгие дела идут в общей области приложения: уход с экрана их не обрывает. */
class BackupViewModel(private val app: ChaiApplication) : ViewModel() {
    private val backup: Backup = app.backup
    private val mutable = MutableStateFlow(BackupState(previousAt = backup.previousAt()))
    private val events = Channel<BackupEvent>(Channel.UNLIMITED)
    private var incoming: Incoming? = null

    val state = mutable.asStateFlow()
    val done = events.receiveAsFlow()

    fun export(target: Uri) = work(BackupBusy.Saving, onError = { error -> mutable.update { it.copy(saveError = error) } }) {
        mutable.update { it.copy(saveError = null) }
        backup.export(target)
        events.send(BackupEvent.Saved)
    }

    fun pick(source: Uri) = work(BackupBusy.Reading) { offer(backup.read(source)) }

    fun previous() = work(BackupBusy.Reading) { offer(backup.readPrevious()) }

    fun confirm() {
        val chosen = incoming ?: return
        incoming = null
        mutable.update { it.copy(ask = null) }
        work(BackupBusy.Restoring) {
            val kept = replace(chosen)
            events.send(if (kept) BackupEvent.RestoredWithUndo else BackupEvent.Restored)
        }
    }

    /** «Отменить» сразу после восстановления: без вопросов. */
    fun undo() = work(BackupBusy.Restoring) {
        replace(backup.readPrevious())
        events.send(BackupEvent.Undone)
    }

    fun dismiss() {
        incoming = null
        mutable.update { it.copy(ask = null, problem = null) }
    }

    private fun offer(found: Incoming) {
        incoming = found
        val current = app.brewing.session.value
        viewModelScope.launch {
            val replaces = !app.repository.snapshot().isEmpty
            val ask = RestoreAsk(found.snapshot.shownTeas, found.snapshot.brews.size, replaces, current?.started == true)
            mutable.update { it.copy(ask = ask) }
        }
    }

    private suspend fun replace(with: Incoming): Boolean {
        val kept = backup.apply(with)
        // Начатое чаепитие было про прежние чаи
        withContext(Dispatchers.Main) { app.brewing.drop() }
        return kept
    }

    private fun work(busy: BackupBusy, onError: ((BackupFailed.Reason) -> Unit)? = null, job: suspend () -> Unit) {
        if (mutable.value.busy != null) return
        mutable.update { it.copy(busy = busy, problem = null) }
        app.background.launch {
            try {
                job()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (onError != null) {
                    onError((e as? BackupFailed)?.reason ?: BackupFailed.Reason.Unwritable)
                } else {
                    mutable.update { it.copy(problem = problemOf(e)) }
                }
            } finally {
                mutable.update { it.copy(busy = null, previousAt = backup.previousAt()) }
            }
        }
    }

    private fun problemOf(e: Exception): BackupProblem = when {
        e is NewerBackup -> BackupProblem.Newer
        e is BackupFailed && e.reason == BackupFailed.Reason.NoSpace -> BackupProblem.NoSpace
        e is BackupFailed && e.reason == BackupFailed.Reason.Unreadable -> BackupProblem.Unreadable
        e is BackupFailed -> BackupProblem.Failed
        else -> BackupProblem.Bad
    }

    companion object {
        val Factory = viewModelFactory { initializer { BackupViewModel(chai) } }
    }
}
