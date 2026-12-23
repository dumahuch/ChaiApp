package app.chaiapp.feature.probe

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.GeminiClient
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.secure.cleanApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KeyStatus { None, Saved, Invalid, SaveFailed }

data class ProbeUi(
    val key: KeyStatus = KeyStatus.None,
    val sending: Boolean = false,
    val result: AiResult? = null,
    val needsKey: Boolean = false,
)

private const val PROMPT = "Назови один китайский чай. Ответь только названием, по-русски."

class ProbeViewModel(application: Application) : AndroidViewModel(application) {
    private val vault = KeyVault(application)
    private val client = GeminiClient()
    private val mutable = MutableStateFlow(ProbeUi())
    val ui = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { vault.load(GeminiClient.SERVICE) != null }
            if (saved) mutable.update { it.copy(key = KeyStatus.Saved) }
        }
    }

    /** [onSaved] вызывается, только если ключ действительно записан. */
    fun saveKey(input: String, onSaved: () -> Unit) {
        val key = cleanApiKey(input)
        if (key == null) {
            mutable.update { it.copy(key = KeyStatus.Invalid) }
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { vault.save(GeminiClient.SERVICE, key) }
            mutable.update {
                it.copy(key = if (saved) KeyStatus.Saved else KeyStatus.SaveFailed, result = null, needsKey = false)
            }
            if (saved) onSaved()
        }
    }

    fun deleteKey() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { vault.delete(GeminiClient.SERVICE) }
            mutable.update { it.copy(key = KeyStatus.None, result = null) }
        }
    }

    fun send() {
        // Двойное нажатие не должно платить дважды
        if (mutable.value.sending) return
        mutable.update { it.copy(sending = true, result = null, needsKey = false) }
        viewModelScope.launch {
            val key = withContext(Dispatchers.IO) { vault.load(GeminiClient.SERVICE) }
            if (key == null) {
                mutable.update { it.copy(sending = false, needsKey = true, key = KeyStatus.None) }
                return@launch
            }
            val result = try {
                client.ask(key, PROMPT)
            } catch (e: IllegalArgumentException) {
                AiResult.Failed(AiError.BadKey)
            }
            mutable.update { it.copy(sending = false, result = result) }
        }
    }
}
