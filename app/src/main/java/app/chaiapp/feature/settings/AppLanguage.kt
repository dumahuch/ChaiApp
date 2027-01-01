package app.chaiapp.feature.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import app.chaiapp.R
import java.util.Locale

private const val LANG_PREFS = "chai_lang"
private const val KEY_LANG = "tag"

/** Язык интерфейса: как в системе, русский или английский. */
enum class AppLanguage(val tag: String, val title: Int) {
    System("", R.string.lang_system),
    Russian("ru", R.string.lang_ru),
    English("en", R.string.lang_en),
    ;

    companion object {
        fun ofTag(tag: String): AppLanguage = when {
            tag.startsWith("ru", ignoreCase = true) -> Russian
            tag.startsWith("en", ignoreCase = true) -> English
            else -> System
        }
    }
}

object AppLanguageSwitch {
    fun current(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            val tag = if (locales == null || locales.isEmpty) "" else locales[0]?.language.orEmpty()
            return AppLanguage.ofTag(tag)
        }
        val tag = context.getSharedPreferences(LANG_PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, "").orEmpty()
        return AppLanguage.ofTag(tag)
    }

    fun set(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return
            manager.applicationLocales = if (language == AppLanguage.System) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            return
        }
        context.getSharedPreferences(LANG_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, language.tag)
            .apply()
        applyLegacyLocale(context.applicationContext, language.tag)
        context.findActivity()?.recreate()
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = base.getSharedPreferences(LANG_PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, "").orEmpty()
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    @Suppress("DEPRECATION")
    private fun applyLegacyLocale(appContext: Context, tag: String) {
        val locale = if (tag.isEmpty()) {
            LocaleList.getDefault()[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
        Locale.setDefault(locale)
        val res = appContext.resources
        val config = Configuration(res.configuration)
        config.setLocale(locale)
        res.updateConfiguration(config, res.displayMetrics)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
