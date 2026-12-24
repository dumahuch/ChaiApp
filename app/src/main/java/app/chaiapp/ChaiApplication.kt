package app.chaiapp

import android.app.Application
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import app.chaiapp.core.data.Backup
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.feature.brew.Brewing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChaiApplication : Application() {
    val repository by lazy { TeaRepository.create(this) }

    /** Дела, которые должны закончиться, даже если экран уже закрыт. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val backup by lazy { Backup(this, repository) }

    /** Идущее чаепитие: одно на всё приложение, экраны к нему только подключаются. */
    val brewing by lazy { Brewing(this, repository, background) }

    override fun onCreate() {
        super.onCreate()
        background.launch { runCatching { repository.cleanPhotos() } }
    }
}

val CreationExtras.chai: ChaiApplication get() = checkNotNull(this[APPLICATION_KEY]) as ChaiApplication
