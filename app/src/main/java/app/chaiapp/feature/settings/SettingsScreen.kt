package app.chaiapp.feature.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.HistoryKeep
import app.chaiapp.core.data.Prefs
import app.chaiapp.core.data.TimerSound
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SwitchRow
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.tour.TourChapter
import app.chaiapp.feature.update.UpdateState
import app.chaiapp.feature.update.updateValue
import kotlinx.coroutines.launch

class SettingsActions(
    val onSound: (TimerSound) -> Unit = {},
    val onSilent: (Boolean) -> Unit = {},
    val onBackup: () -> Unit = {},
    val onHistory: () -> Unit = {},
    val countHistoryBefore: suspend (HistoryKeep) -> Int = { 0 },
    val countHistory: suspend () -> Int = { 0 },
    val onHistoryKeep: (HistoryKeep) -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onEmptyHistory: () -> Unit = {},
    val onCurrency: (String) -> Unit = {},
    val onPets: (Boolean) -> Unit = {},
    val onIcon: (AppIcon) -> Unit = {},
    val onLanguage: (AppLanguage) -> Unit = {},
    val onGithub: () -> Unit = {},
    val onExplain: (TourChapter?) -> Unit = {},
    /** Только в отладочной сборке: экран с образцами. */
    val onStand: (() -> Unit)? = null,
    val onAi: () -> Unit = {},
    val onUpdate: () -> Unit = {},
)

private class SoundText(val name: Int, val note: Int)

private fun soundText(sound: TimerSound) = when (sound) {
    TimerSound.Chime -> SoundText(R.string.sound_chime, R.string.sound_chime_note)
    TimerSound.Bowl -> SoundText(R.string.sound_bowl, R.string.sound_bowl_note)
    TimerSound.Drop -> SoundText(R.string.sound_drop, R.string.sound_drop_note)
}

private val currencies = listOf(
    "€" to R.string.currency_eur,
    "$" to R.string.currency_usd,
    "£" to R.string.currency_gbp,
    "₽" to R.string.currency_rub,
    "₴" to R.string.currency_uah,
    "₸" to R.string.currency_kzt,
    "Br" to R.string.currency_byn,
    "zł" to R.string.currency_pln,
)

private enum class SettingsSheet { Sound, Currency, Icon, Language, About, HistoryKeep, PruneHistory, ClearHistory, Tour }

private fun historyKeepTitle(keep: HistoryKeep): Int = when (keep) {
    HistoryKeep.Forever -> R.string.history_keep_forever
    HistoryKeep.Months6 -> R.string.history_keep_6m
    HistoryKeep.Year1 -> R.string.history_keep_1y
    HistoryKeep.Years2 -> R.string.history_keep_2y
}

/** [copied]: когда сохранена последняя копия, уже словами. [update] null: пробная сборка, строки обновления нет. */
@Composable
fun SettingsScreen(
    prefs: Prefs,
    copied: String?,
    actions: SettingsActions,
    icon: AppIcon = AppIcon.Cat,
    ai: AiUi? = null,
    update: UpdateState? = null,
    version: String = "",
    language: AppLanguage = AppLanguage.System,
) {
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    var pendingKeep by rememberSaveable { mutableStateOf<HistoryKeep?>(null) }
    var pendingDeleteCount by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.settings_title)) }
        if (ai != null) {
            item("ai") {
                ChaiCard(padding = RowsOnlyPadding) {
                    ChaiRow(stringResource(R.string.ai_title), caption = aiNote(ai), value = aiValue(ai), first = true, onClick = actions.onAi)
                }
            }
        }
        item("timer") {
            ChaiCard(Modifier.tourAnchor("sound"), stringResource(R.string.settings_timer), padding = RowsPadding) {
                ChaiRow(stringResource(R.string.settings_sound), value = stringResource(soundText(prefs.sound).name), first = true) {
                    sheet = SettingsSheet.Sound
                }
                SwitchRow(stringResource(R.string.settings_silent), prefs.silent, actions.onSilent, stringResource(R.string.settings_silent_note))
            }
        }
        item("data") {
            ChaiCard(title = stringResource(R.string.settings_data), padding = RowsPadding) {
                ChaiRow(stringResource(R.string.backup_title), Modifier.tourAnchor("backup", 0.dp), value = copied, first = true, onClick = actions.onBackup)
                ChaiRow(stringResource(R.string.settings_history), onClick = actions.onHistory)
                ChaiRow(stringResource(R.string.settings_history_keep), value = stringResource(historyKeepTitle(prefs.historyKeep))) {
                    sheet = SettingsSheet.HistoryKeep
                }
                ChaiRow(stringResource(R.string.settings_history_clear)) {
                    scope.launch {
                        val count = actions.countHistory()
                        if (count == 0) {
                            actions.onEmptyHistory()
                        } else {
                            pendingDeleteCount = count
                            sheet = SettingsSheet.ClearHistory
                        }
                    }
                }
            }
        }
        item("general") {
            ChaiCard(title = stringResource(R.string.settings_general), padding = RowsPadding) {
                ChaiRow(stringResource(R.string.settings_currency), caption = stringResource(R.string.settings_currency_note), value = prefs.currency, first = true) {
                    sheet = SettingsSheet.Currency
                }
                SwitchRow(stringResource(R.string.settings_pets), prefs.pets, actions.onPets, stringResource(R.string.settings_pets_note))
                ChaiRow(
                    stringResource(R.string.icon_title),
                    Modifier.tourAnchor("icon", 0.dp),
                    value = stringResource(icon.title),
                    picture = { IconPicture(icon, ChaiSize.iconRow) },
                ) { sheet = SettingsSheet.Icon }
                if (update != null) {
                    ChaiRow(stringResource(R.string.update_row), caption = stringResource(R.string.update_current, version), value = updateValue(update), onClick = actions.onUpdate)
                }
                ChaiRow(stringResource(R.string.settings_language), value = stringResource(language.title)) {
                    sheet = SettingsSheet.Language
                }
                ChaiRow(stringResource(R.string.about_row), value = version.ifEmpty { null }) {
                    sheet = SettingsSheet.About
                }
            }
        }
        item("explain") {
            ChaiCard(Modifier.tourAnchor("explain"), padding = RowsOnlyPadding) {
                ChaiRow(stringResource(R.string.tour_row), caption = stringResource(R.string.tour_row_note), first = true) { sheet = SettingsSheet.Tour }
            }
        }
        actions.onStand?.let { open ->
            item("stand") {
                ChaiCard(padding = RowsOnlyPadding) { ChaiRow(stringResource(R.string.stand_title), first = true, onClick = open) }
            }
        }
    }
    SheetHost(sheet, { sheet = null }) { shown ->
        when (shown) {
            // Шторка звуков не закрывается по нажатию: их слушают по очереди
            SettingsSheet.Sound -> SoundSheet(prefs.sound, actions.onSound)
            SettingsSheet.Currency -> {
                CurrencySheet(prefs.currency) {
                    actions.onCurrency(it)
                    sheet = null
                }
            }
            SettingsSheet.Icon -> {
                IconSheet(icon) {
                    sheet = null
                    actions.onIcon(it)
                }
            }
            SettingsSheet.Language -> {
                LanguageSheet(language) {
                    sheet = null
                    actions.onLanguage(it)
                }
            }
            SettingsSheet.About -> {
                AboutSheet(version) {
                    sheet = null
                    actions.onGithub()
                }
            }
            SettingsSheet.HistoryKeep -> {
                HistoryKeepSheet(prefs.historyKeep) { picked ->
                    if (picked == prefs.historyKeep) {
                        sheet = null
                    } else {
                        scope.launch {
                            val count = actions.countHistoryBefore(picked)
                            if (count > 0) {
                                pendingKeep = picked
                                pendingDeleteCount = count
                                sheet = SettingsSheet.PruneHistory
                            } else {
                                sheet = null
                                actions.onHistoryKeep(picked)
                            }
                        }
                    }
                }
            }
            SettingsSheet.PruneHistory -> {
                val target = pendingKeep ?: HistoryKeep.Forever
                SheetTitle(
                    stringResource(R.string.history_prune_title),
                    pluralStringResource(R.plurals.history_prune_text, pendingDeleteCount, pendingDeleteCount),
                )
                DangerChoice(
                    stringResource(R.string.stay),
                    stringResource(R.string.delete),
                    onStay = { sheet = null },
                    onDanger = {
                        sheet = null
                        actions.onHistoryKeep(target)
                    },
                )
            }
            SettingsSheet.ClearHistory -> {
                SheetTitle(
                    stringResource(R.string.history_clear_title),
                    pluralStringResource(R.plurals.history_clear_text, pendingDeleteCount, pendingDeleteCount),
                )
                DangerChoice(
                    stringResource(R.string.stay),
                    stringResource(R.string.history_clear_confirm),
                    onStay = { sheet = null },
                    onDanger = {
                        sheet = null
                        actions.onClearHistory()
                    },
                )
            }
            SettingsSheet.Tour -> {
                TourSheet {
                    actions.onExplain(it)
                    sheet = null
                }
            }
        }
    }
}

@Composable
private fun aiNote(ai: AiUi): String = when {
    !ai.connected -> stringResource(R.string.ai_row_none)
    !ai.prefs.on -> stringResource(R.string.ai_row_off)
    ai.prefs.keyBad -> stringResource(R.string.ai_row_bad)
    ai.prefs.pay == AiPay.Before -> stringResource(R.string.ai_row_balance, moneyText(ai.prefs.balance))
    else -> stringResource(R.string.ai_row_spent, moneyText(ai.spent), ai.prefs.limit.toString())
}

/** Подключён и работает: строка ниже говорит сама, имя сервиса тут ни к чему. */
@Composable
private fun aiValue(ai: AiUi): String? = when {
    !ai.connected -> stringResource(R.string.ai_state_none)
    !ai.prefs.on -> stringResource(R.string.ai_state_off)
    else -> null
}

@Composable
fun ColumnScope.SoundSheet(selected: TimerSound, onPick: (TimerSound) -> Unit) {
    SheetTitle(stringResource(R.string.sound_title))
    TimerSound.entries.forEach { sound ->
        val text = soundText(sound)
        PickRow(stringResource(text.name), sound == selected, { onPick(sound) }, stringResource(text.note), first = sound.ordinal == 0)
    }
}

/** Null: всё по порядку. */
@Composable
fun ColumnScope.TourSheet(onPick: (TourChapter?) -> Unit) {
    SheetTitle(stringResource(R.string.tour_pick))
    val count = TourChapter.entries.size
    ChaiRow(stringResource(R.string.tour_pick_all), value = pluralStringResource(R.plurals.tour_chapters, count, count), first = true) { onPick(null) }
    TourChapter.entries.forEach { chapter -> ChaiRow(stringResource(chapter.title), onClick = { onPick(chapter) }) }
}

@Composable
fun ColumnScope.CurrencySheet(selected: String, onPick: (String) -> Unit) {
    SheetTitle(stringResource(R.string.settings_currency), stringResource(R.string.currency_text))
    currencies.forEachIndexed { index, (sign, name) ->
        PickRow(stringResource(R.string.dotted, stringResource(name), sign), sign == selected, { onPick(sign) }, first = index == 0)
    }
}

@Composable
fun ColumnScope.LanguageSheet(selected: AppLanguage, onPick: (AppLanguage) -> Unit) {
    SheetTitle(stringResource(R.string.settings_language))
    AppLanguage.entries.forEachIndexed { index, item ->
        PickRow(stringResource(item.title), item == selected, { onPick(item) }, first = index == 0)
    }
}

@Composable
fun ColumnScope.HistoryKeepSheet(selected: HistoryKeep, onPick: (HistoryKeep) -> Unit) {
    SheetTitle(stringResource(R.string.settings_history_keep), stringResource(R.string.history_keep_note))
    HistoryKeep.entries.forEachIndexed { index, item ->
        PickRow(stringResource(historyKeepTitle(item)), item == selected, { onPick(item) }, first = index == 0)
    }
}

@Composable
fun ColumnScope.AboutSheet(version: String, onGithub: () -> Unit) {
    SheetTitle(
        stringResource(R.string.about_title),
        version.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.about_version, it) },
    )
    Text(
        stringResource(R.string.about_text),
        style = ChaiType.body,
        color = ChaiColors.inkSoft,
    )
    ChaiButton(
        stringResource(R.string.about_github),
        onGithub,
        Modifier.fillMaxWidth().padding(top = ChaiSpace.s4),
        ChaiButtonKind.Second,
    )
}
