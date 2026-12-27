package app.chaiapp

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AnswerVessel
import app.chaiapp.core.ai.Season
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.data.Prefs
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.feature.ai.AiActions
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiHelperScreen
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.ai.ConnectActions
import app.chaiapp.feature.ai.ConnectScreen
import app.chaiapp.feature.ai.ConnectStep
import app.chaiapp.feature.ai.ConnectUi
import app.chaiapp.feature.ai.GateSheet
import app.chaiapp.feature.ai.KeyCheck
import app.chaiapp.feature.ai.KeySheet
import app.chaiapp.feature.ai.KeyState
import app.chaiapp.feature.ai.TopUpSheet
import app.chaiapp.feature.ask.AddSheet
import app.chaiapp.feature.ask.AskActions
import app.chaiapp.feature.ask.AskScreen
import app.chaiapp.feature.ask.BrokenDraftScreen
import app.chaiapp.feature.ask.ErrorScreen
import app.chaiapp.feature.ask.PictureSheet
import app.chaiapp.feature.ask.WaitScreen
import app.chaiapp.feature.form.AnswerWords
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.DrawKinds
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormActions
import app.chaiapp.feature.form.FormAi
import app.chaiapp.feature.form.FormScreen
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.settings.SettingsActions
import app.chaiapp.feature.settings.SettingsScreen
import app.chaiapp.feature.stand.Samples
import java.io.File
import org.junit.Test

/** Экраны ИИ на разных окнах и шрифтах. */
class AiShots : Shots() {
    private val key = KeyState(loading = false, tail = "4f2a")
    private val ui = AiUi(key, AiPrefs(pay = AiPay.Before, balance = 4_100_000, spent = 840_000, spentMonth = "m"), "m", 70_000)
    private val few = setOf("phone", "narrow")

    /** Снимок упаковки: берём готовое фото, лишь бы было что показать. */
    private val shot = File("src/main/res/drawable-nodpi/photo_shu.jpg").absolutePath
    private val answered = FormState(ask = AskData(waiting = true, pack = shot, link = "https://puerh.example/7572")).answered(
        FakeAi.ANSWER.copy(name = "Шу пуэр Мэнхай 7572", region = "", season = Season.Spring, year = 2019, vessel = AnswerVessel.Yixing, usedLink = true, from = NumbersFrom.Page),
        AnswerWords({ "весна" }, { "Исинский чайник" }, format),
    )

    @Composable
    private fun Helper(ui: AiUi) = AiHelperScreen(ui, AiActions())

    @Test
    fun helper() = shoot("ai-helper") { Helper(ui) }

    @Test
    fun helperNone() = shoot("ai-none") { Helper(ui.copy(key = KeyState(loading = false))) }

    @Test
    fun helperBad() = shoot("ai-bad", on = few) { Helper(ui.copy(prefs = ui.prefs.copy(keyBad = true, balance = 700_000))) }

    @Test
    fun helperAfter() = shoot("ai-after", on = few) { Helper(ui.copy(prefs = ui.prefs.copy(pay = AiPay.After))) }

    @Test
    fun connectService() = shoot("ai-service") { ConnectScreen(ConnectUi(), TextFieldState(), ConnectActions()) }

    @Test
    fun connectKey() = shoot("ai-key") { ConnectScreen(ConnectUi(ConnectStep.Key), TextFieldState(), ConnectActions()) }

    @Test
    fun connectLong() = shootLong("ai-key") { ConnectScreen(ConnectUi(ConnectStep.Key, problem = KeyCheck.Wrong), TextFieldState("test-0123456789-abcdef"), ConnectActions()) }

    @Test
    fun connectMoney() = shoot("ai-money") { ConnectScreen(ConnectUi(ConnectStep.Money), TextFieldState(), ConnectActions()) }

    @Test
    fun connectLimit() = shoot("ai-limit", on = few) { ConnectScreen(ConnectUi(ConnectStep.Money, pay = AiPay.After), TextFieldState(), ConnectActions()) }

    @Test
    fun ask() = shoot("ask") { AskScreen(FormState(ask = AskData(waiting = true)), ui, { File(it) }, false, AskActions()) }

    @Test
    fun askShot() = shoot("ask-shot") {
        AskScreen(FormState(ask = AskData(waiting = true, pack = shot)).with(Field.Name, "Лао Ча Тоу"), ui, { File(it) }, false, AskActions())
    }

    @Test
    fun waiting() = shoot("ask-wait") { WaitScreen("Новый чай", pack = true, link = true, {}, firstScene = 0) }

    @Test
    fun waits() = (1..8).forEach { scene -> shoot("ask-wait$scene", english = false, on = setOf("phone")) { WaitScreen("Лао Ча Тоу", pack = false, link = false, {}, scene) } }

    @Test
    fun errors() = AiError.entries.forEach { error ->
        shoot("ask-error-$error", on = if (error == AiError.Limit || error == AiError.LostDraft) windows.keys else setOf("phone")) { ErrorScreen("Лао Ча Тоу", error, {}, R.string.add_manual, {}) }
    }

    @Test
    fun brokenDraft() = listOf(true, false).forEach { withAi ->
        shoot("draft-broken-${if (withAi) "ai" else "manual"}", on = windows.keys) { BrokenDraftScreen("Новый чай", withAi, {}, {}, {}) }
    }

    @Test
    fun check() = shoot("ai-check") { FormScreen(answered, "€", { File(it) }, false, null, {}, FormActions(), FormAi(true, true, drawing = true)) }

    @Test
    fun checkLow() = shoot("ai-check-low", on = few) {
        FormScreen(answered.copy(low = true, sources = emptyList(), numbersFrom = NumbersFrom.Knowledge), "€", { File(it) }, false, null, {}, FormActions(), FormAi(true, true))
    }

    @Test
    fun checkLong() = shootLong("ai-check") { FormScreen(answered, "€", { File(it) }, false, null, {}, FormActions(), FormAi(true, true)) }

    @Test
    fun edit() = shoot("ai-edit", english = false, on = few) {
        FormScreen(FormState.edit(Samples.teas(now)[1], format).with(Field.Region, ""), "€", { File(it) }, false, null, {}, FormActions(), FormAi(true, true))
    }

    @Test
    fun card() = shootLong("ai-card") {
        val full = Samples.teas(now)[0]
        Card(full.copy(tea = full.tea.copy(numbersFrom = NumbersFrom.Page, numbersEdited = true, sources = listOf("https://www.puerh.example/7572"))))
    }

    @Test
    fun gates() = AiGate.entries.filter { it != AiGate.Open }.forEach { gate ->
        shoot("sheet-gate-$gate", on = if (gate == AiGate.NoMoney) windows.keys else few) { Sheet { GateSheet(gate, ui.prefs.copy(balance = 940_000), {}, {}) } }
    }

    @Test
    fun pictures() {
        shoot("sheet-picture", on = few) { Sheet { PictureSheet(AskData(pack = shot)) {} } }
        shoot("sheet-draw", on = few) { Sheet { DrawKinds(AskData()) { _, _ -> } } }
    }

    @Test
    fun add() = shoot("sheet-add", on = few) { Sheet { AddSheet({}, {}) } }

    @Test
    fun topUp() = shoot("sheet-topup", on = few) { Sheet { TopUpSheet("0,94", {}, {}) } }

    @Test
    fun keySheet() = shoot("sheet-key", on = few) { Sheet { KeySheet(ui, {}, {}) } }

    @Test
    fun settings() = shoot("ai-settings", on = few) { SettingsScreen(Prefs(), null, SettingsActions(), ai = ui) }

    @Test
    fun noPets() = shoot("ai-no-pets", english = false, on = setOf("phone")) {
        CompositionLocalProvider(LocalPets provides false) { WaitScreen("Лао Ча Тоу", pack = true, link = false, {}, 0) }
    }
}
