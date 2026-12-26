package app.chaiapp.feature.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.Prefs
import app.chaiapp.core.data.TimerSound
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SectionLabel
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SwitchRow
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.tour.TourChapter

class SettingsActions(
    val onSound: (TimerSound) -> Unit = {},
    val onSilent: (Boolean) -> Unit = {},
    val onBackup: () -> Unit = {},
    val onHistory: () -> Unit = {},
    val onCurrency: (String) -> Unit = {},
    val onPets: (Boolean) -> Unit = {},
    val onIcon: (AppIcon) -> Unit = {},
    val onExplain: (TourChapter?) -> Unit = {},
    /** Только в отладочной сборке: экран с образцами. */
    val onStand: (() -> Unit)? = null,
    val onAi: () -> Unit = {},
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

private enum class SettingsSheet { Sound, Currency, Icon, Tour }

/** [copied]: когда сохранена последняя копия, уже словами. */
@Composable
fun SettingsScreen(prefs: Prefs, copied: String?, actions: SettingsActions, icon: AppIcon = AppIcon.Cat, ai: AiUi? = null) {
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.settings_title), Modifier.widthIn(max = ChaiSize.contentMax)) }
        if (ai != null) {
            item("ai") {
                ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax), padding = RowsOnlyPadding) {
                    ChaiRow(stringResource(R.string.ai_title), caption = aiNote(ai), value = aiValue(ai), first = true, onClick = actions.onAi)
                }
            }
        }
        section("timer", R.string.settings_timer, "sound") {
            ChaiRow(stringResource(R.string.settings_sound), value = stringResource(soundText(prefs.sound).name), first = true) {
                sheet = SettingsSheet.Sound
            }
            SwitchRow(stringResource(R.string.settings_silent), prefs.silent, actions.onSilent, stringResource(R.string.settings_silent_note))
        }
        section("data", R.string.settings_data) {
            ChaiRow(stringResource(R.string.backup_title), Modifier.tourAnchor("backup", 0.dp), value = copied, first = true, onClick = actions.onBackup)
            ChaiRow(stringResource(R.string.settings_history), onClick = actions.onHistory)
        }
        section("general", R.string.settings_general) {
            ChaiRow(stringResource(R.string.settings_currency), caption = stringResource(R.string.settings_currency_note), value = prefs.currency, first = true) {
                sheet = SettingsSheet.Currency
            }
            SwitchRow(stringResource(R.string.settings_pets), prefs.pets, actions.onPets, stringResource(R.string.settings_pets_note))
            ChaiRow(
                stringResource(R.string.icon_title),
                Modifier.tourAnchor("icon", 0.dp),
                value = stringResource(icon.title),
                picture = { IconPicture(icon, 32.dp) },
            ) { sheet = SettingsSheet.Icon }
        }
        item("explain") {
            ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax).tourAnchor("explain")) {
                ChaiRow(stringResource(R.string.tour_row), caption = stringResource(R.string.tour_row_note), first = true) { sheet = SettingsSheet.Tour }
            }
        }
        actions.onStand?.let { open ->
            item("stand") {
                ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax)) { ChaiRow(stringResource(R.string.stand_title), first = true, onClick = open) }
            }
        }
    }
    when (sheet) {
        // Шторка звуков не закрывается по нажатию: их слушают по очереди
        SettingsSheet.Sound -> ChaiSheet({ sheet = null }) { SoundSheet(prefs.sound, actions.onSound) }
        SettingsSheet.Currency -> ChaiSheet({ sheet = null }) {
            CurrencySheet(prefs.currency) {
                actions.onCurrency(it)
                sheet = null
            }
        }
        SettingsSheet.Icon -> ChaiSheet({ sheet = null }) {
            IconSheet(icon) {
                sheet = null
                actions.onIcon(it)
            }
        }
        SettingsSheet.Tour -> ChaiSheet({ sheet = null }) {
            TourSheet {
                actions.onExplain(it)
                sheet = null
            }
        }
        null -> Unit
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

@Composable
private fun aiValue(ai: AiUi): String =
    stringResource(if (!ai.connected) R.string.ai_state_none else if (!ai.prefs.on) R.string.ai_state_off else R.string.ai_service)

private fun androidx.compose.foundation.lazy.LazyListScope.section(key: String, title: Int, anchor: String? = null, rows: @Composable ColumnScope.() -> Unit) {
    item("$key-label") {
        SectionLabel(stringResource(title), Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(start = ChaiSpace.s2, top = ChaiSpace.s2))
    }
    item(key) {
        val mark = if (anchor == null) Modifier else Modifier.tourAnchor(anchor)
        ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax).then(mark), content = rows)
    }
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
        PickRow(stringResource(R.string.dotted, sign, stringResource(name)), sign == selected, { onPick(sign) }, first = index == 0)
    }
}
