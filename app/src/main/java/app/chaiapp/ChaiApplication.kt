package app.chaiapp

import android.app.Application
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import app.chaiapp.core.data.TeaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChaiApplication : Application() {
    val repository by lazy { TeaRepository.create(this) }

    /** Дела, которые должны закончиться, даже если экран уже закрыт. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        background.launch { runCatching { repository.cleanPhotos() } }
    }
}

val CreationExtras.chai: ChaiApplication get() = checkNotNull(this[APPLICATION_KEY]) as ChaiApplication
