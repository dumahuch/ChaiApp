package app.chaiapp.feature.ai

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.chaiapp.chai
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.TeaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Подключение: чей ИИ, ключ, деньги. Набранный ключ не сохраняется в состоянии экрана. */
class ConnectViewModel(private val repository: TeaRepository, private val desk: AiDesk, private val background: CoroutineScope, saved: SavedStateHandle) : ViewModel() {
    var ui by mutableStateOf(saved.get<String>("only").let { ConnectUi(if (it != null) ConnectStep.Key else ConnectStep.Service, keyOnly = it != null) })
        private set
    val key = TextFieldState()

    /** Подключение закончено. */
    var finished by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            // Ключ уже проверен, а про деньги ещё не ответили: приложение закрыли на середине
            if (!ui.keyOnly && desk.key.first { !it.loading }.exists && repository.prefsNow().ai.pay == null) ui = ui.copy(step = ConnectStep.Money)
        }
        viewModelScope.launch {
            // Ключ правят: прежний отказ к нему уже не относится
            snapshotFlow { key.text.toString() }.drop(1).collect { if (!ui.checking) ui = ui.copy(problem = null) }
        }
    }

    /** Сервис пока один, но человек должен увидеть, чей он и кому платить. */
    fun serviceChosen() { ui = ui.copy(step = ConnectStep.Key) }

    /** «Назад» с ключа ведёт к выбору сервиса. False: возвращаться некуда. */
    fun back(): Boolean {
        if (ui.keyOnly || ui.step != ConnectStep.Key || ui.checking) return false
        ui = ui.copy(step = ConnectStep.Service, problem = null)
        return true
    }

    /** [onSaved]: ключ в сейфе, из буфера обмена его пора убрать. */
    fun check(onSaved: (String) -> Unit) {
        if (ui.checking) return
        ui = ui.copy(checking = true, problem = null)
        viewModelScope.launch {
            val typed = key.text.toString()
            val result = desk.saveKey(typed)
            if (result != KeyCheck.Works) {
                ui = ui.copy(checking = false, problem = result)
                return@launch
            }
            onSaved(typed.trim())
            key.clearText()
            ui = ui.copy(checking = false, step = if (ui.keyOnly) ConnectStep.Key else ConnectStep.Money)
            if (ui.keyOnly) finished = true
        }
    }

    fun setPay(pay: AiPay) { ui = ui.copy(pay = pay) }
    fun setBalance(text: String) { ui = ui.copy(balance = text.take(9)) }
    fun setLimit(sum: Int) { ui = ui.copy(limit = sum) }

    fun done() {
        val balance = parseMoney(ui.balance)
        if (finished || ui.pay == AiPay.Before && balance == null) return
        viewModelScope.launch {
            repository.setAiPay(ui.pay, balance.takeIf { ui.pay == AiPay.Before }, ui.limit.takeIf { ui.pay == AiPay.After })
            repository.setAiOn(true)
            finished = true
        }
    }

    /** Передумали на середине: ключ без счёта приложению не нужен. */
    fun cancel() {
        key.clearText()
        if (ui.step == ConnectStep.Money && !finished) background.launch { if (repository.prefsNow().ai.pay == null) desk.deleteKey() }
    }

    companion object {
        val Factory = viewModelFactory { initializer { ConnectViewModel(chai.repository, chai.ai, chai.background, createSavedStateHandle()) } }
    }
}
