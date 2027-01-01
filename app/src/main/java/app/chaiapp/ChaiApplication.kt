package app.chaiapp

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import app.chaiapp.core.data.Backup
import app.chaiapp.core.ai.AnswerVessel
import app.chaiapp.core.ai.GeminiClient
import app.chaiapp.core.ai.Season
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiKeepService
import app.chaiapp.feature.brew.Brewing
import app.chaiapp.feature.form.AnswerWords
import app.chaiapp.feature.settings.AppLanguageSwitch
import app.chaiapp.feature.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChaiApplication : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguageSwitch.wrapContext(base))
    }
    val repository by lazy { TeaRepository.create(this) }

    /** Дела, которые должны закончиться, даже если экран уже закрыт. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val backup by lazy { Backup(this, repository) }

    /** Идущее чаепитие: одно на всё приложение, экраны к нему только подключаются. */
    val brewing by lazy { Brewing(this, repository, background) }

    /** Запросы к ИИ: одни на всё приложение, ответ доходит и без экрана. */
    val ai by lazy { makeAi(this) }

    /** Новые версии. Null: пробная сборка, ей обновляться неоткуда. */
    val updates by lazy { if (BuildConfig.DEBUG) null else Updater(this, background, BuildConfig.VERSION_NAME) }

    /** Слова, которыми записывается ответ ИИ, на языке приложения. */
    fun answerWords() = AnswerWords(
        season = {
            getString(
                when (it) {
                    Season.Spring -> R.string.season_spring
                    Season.Summer -> R.string.season_summer
                    Season.Autumn -> R.string.season_autumn
                    Season.Winter -> R.string.season_winter
                },
            )
        },
        vessel = {
            getString(
                when (it) {
                    AnswerVessel.Gaiwan -> R.string.vessel_gaiwan
                    AnswerVessel.Yixing -> R.string.vessel_yixing
                    AnswerVessel.Porcelain -> R.string.vessel_porcelain
                    AnswerVessel.Glass -> R.string.vessel_glass
                    AnswerVessel.Mug -> R.string.vessel_mug
                },
            )
        },
        number = { numberText(it, resources.appLocale()) },
    )

    fun answerLanguage(): String = if (resources.appLocale().language == "ru") "Russian" else "English"

    override fun onCreate() {
        super.onCreate()
        background.launch {
            runCatching { repository.cleanPhotos() }
            runCatching { repository.pruneHistory() }
        }
        updates?.checkDaily()
    }

    companion object {
        /** Проверки ставят сюда свой сервис: настоящий платный. */
        var makeAi: (ChaiApplication) -> AiDesk = { app ->
            AiDesk(app.repository, KeyVault(app), GeminiClient(), app.background, AiKeepService.keeper(app), app::answerWords, app::answerLanguage)
        }
    }
}

val CreationExtras.chai: ChaiApplication get() = checkNotNull(this[APPLICATION_KEY]) as ChaiApplication
