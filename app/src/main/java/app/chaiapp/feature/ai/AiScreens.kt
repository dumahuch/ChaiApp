package app.chaiapp.feature.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.AddressChip
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiChip
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.DangerChoice
import app.chaiapp.core.ui.DockButtonWidth
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.EmptyState
import app.chaiapp.core.ui.FoldRow
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.NumberedStep
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.PickRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SecretField
import app.chaiapp.core.ui.SectionLabel
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StateSheet
import app.chaiapp.core.ui.SwitchRow
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.moneyText
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.tourAnchor

/** Всё, что нужно экранам ИИ. [perTea]: примерная цена одного чая. */
data class AiUi(val key: KeyState, val prefs: AiPrefs, val month: String, val perTea: Long) {
    val connected: Boolean get() = key.exists && prefs.pay != null
    val stopped: Boolean get() = prefs.stopped(month)
    val spent: Long get() = prefs.spentIn(month)
    val teasLeft: Int get() = prefs.teasLeft(perTea)
}

class AiActions(
    val onConnect: () -> Unit = {},
    val onNewKey: () -> Unit = {},
    val onDeleteKey: () -> Unit = {},
    val onOn: (Boolean) -> Unit = {},
    val onDraw: (Boolean) -> Unit = {},
    /** Способ оплаты с его числом: остаток в миллионных долях доллара или предел в долларах. */
    val onPay: (AiPay, Long?, Int?) -> Unit = { _, _, _ -> },
    val onCopy: (String) -> Unit = {},
)

private enum class AiSheet { Key, Delete, TopUp, Limit, Pay }

/** ИИ-помощник: деньги, что он делает, подключение. */
@Composable
fun AiHelperScreen(ui: AiUi, actions: AiActions, topUp: Boolean = false) {
    val wanted = if (!topUp) null else if (ui.prefs.pay == AiPay.After) AiSheet.Limit else AiSheet.TopUp
    var sheet by rememberSaveable { mutableStateOf(wanted) }
    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.ai_title), Modifier.widthIn(max = ChaiSize.contentMax)) }
        if (!ui.connected) {
            item("intro") { Intro(actions.onConnect) }
            return@ScreenList
        }
        val card = Modifier.widthIn(max = ChaiSize.contentMax)
        if (ui.prefs.on && ui.prefs.keyBad) {
            item("bad") {
                ChaiCard(card) {
                    Text(stringResource(R.string.ai_bad_title), style = ChaiType.card, color = ChaiColors.danger, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.ai_bad_text), style = ChaiType.caption, color = ChaiColors.inkSoft)
                    ChaiButton(stringResource(R.string.ai_new_key), actions.onNewKey, Modifier.padding(top = ChaiSpace.s3), ChaiButtonKind.Second)
                }
            }
        }
        if (ui.prefs.on) item("money") { MoneyCard(ui, card.tourAnchor("ai-money")) { sheet = if (ui.prefs.pay == AiPay.Before) AiSheet.TopUp else AiSheet.Limit } }
        item("what-label") { Label(R.string.ai_what) }
        item("what") {
            ChaiCard(card, padding = RowsOnlyPadding) {
                SwitchRow(stringResource(R.string.ai_fills), ui.prefs.on, actions.onOn, stringResource(R.string.ai_fills_note), first = true)
                if (ui.prefs.on) SwitchRow(stringResource(R.string.ai_draws), ui.prefs.draw, actions.onDraw, stringResource(R.string.ai_draws_note))
            }
        }
        item("connection-label") { Label(R.string.ai_connection) }
        item("connection") {
            ChaiCard(card, padding = RowsOnlyPadding) {
                ChaiRow(stringResource(R.string.ai_service_row), value = stringResource(R.string.ai_service), first = true)
                ChaiRow(stringResource(R.string.ai_key), value = stringResource(if (ui.prefs.keyBad) R.string.ai_key_bad else R.string.ai_key_works)) { sheet = AiSheet.Key }
                ChaiRow(stringResource(R.string.ai_pay_row), value = stringResource(if (ui.prefs.pay == AiPay.Before) R.string.ai_pay_before else R.string.ai_pay_after)) {
                    sheet = AiSheet.Pay
                }
            }
        }
        if (ui.prefs.on) {
            item("about") {
                Text(stringResource(R.string.ai_about_money), style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = card.fillMaxWidth().padding(ChaiSpace.s1))
            }
        }
    }
    val close = { sheet = null }
    when (sheet) {
        AiSheet.Key -> ChaiSheet(close) {
            KeySheet(ui, onReplace = {
                close()
                actions.onNewKey()
            }, onDelete = { sheet = AiSheet.Delete })
        }
        AiSheet.Delete -> ChaiSheet(close) {
            SheetTitle(stringResource(R.string.ai_key_delete_title), stringResource(R.string.ai_key_delete_text))
            DangerChoice(stringResource(R.string.keep), stringResource(R.string.delete), close) {
                close()
                actions.onDeleteKey()
            }
        }
        AiSheet.TopUp -> ChaiSheet(close) {
            TopUpSheet(moneyText(ui.prefs.balance), actions.onCopy) {
                close()
                actions.onPay(AiPay.Before, it, null)
            }
        }
        AiSheet.Limit -> ChaiSheet(close) {
            LimitSheet(ui.prefs.limit.takeIf { ui.prefs.pay == AiPay.After }) {
                close()
                actions.onPay(AiPay.After, null, it)
            }
        }
        AiSheet.Pay -> ChaiSheet(close) {
            SheetTitle(stringResource(R.string.ai_pay_row))
            PayPicks(ui.prefs.pay) { sheet = if (it == ui.prefs.pay) null else if (it == AiPay.Before) AiSheet.TopUp else AiSheet.Limit }
        }
        null -> Unit
    }
}

@Composable
private fun Label(text: Int) =
    SectionLabel(stringResource(text), Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(start = ChaiSpace.s2, top = ChaiSpace.s2))

@Composable
private fun Intro(onConnect: () -> Unit) {
    EmptyState(
        stringResource(R.string.ai_intro),
        stringResource(R.string.ai_intro_text),
        Modifier.widthIn(max = ChaiSize.contentMax),
        picture = { Pet(R.drawable.monkey, 180.dp, stringResource(R.string.monkey)) },
        action = {
            ChaiButton(stringResource(R.string.ai_connect), onConnect, Modifier.padding(top = ChaiSpace.s3))
            Text(stringResource(R.string.ai_connect_note), style = ChaiType.caption, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        },
    )
}

@Composable
private fun MoneyCard(ui: AiUi, modifier: Modifier, onChange: () -> Unit) {
    val before = ui.prefs.pay == AiPay.Before
    ChaiCard(modifier, padding = if (before) RowsPadding else PaddingValues(ChaiSpace.s5)) {
        Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4), verticalAlignment = Alignment.CenterVertically) {
            // Крупному шрифту нужнее место, чем поросёнку
            val side = if (LocalDensity.current.fontScale > 1.5f) 64.dp else 116.dp
            if (LocalPets.current) Pet(if (ui.stopped || ui.prefs.low) R.drawable.piglet else R.drawable.piglet_happy, side, stringResource(R.string.piglet))
            Column(Modifier.weight(1f)) {
                val sum = if (before) stringResource(R.string.money_about, moneyText(ui.prefs.balance)) else stringResource(R.string.money, moneyText(ui.spent))
                Text(sum, style = ChaiType.title, color = ChaiColors.ink)
                val note = when {
                    before && ui.stopped -> stringResource(R.string.ai_stopped)
                    before -> pluralStringResource(R.plurals.ai_teas_left, ui.teasLeft, ui.teasLeft)
                    ui.stopped -> stringResource(R.string.ai_stopped_limit, ui.prefs.limit.toString())
                    else -> stringResource(R.string.ai_spent_limit, ui.prefs.limit.toString())
                }
                Text(note, style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
        }
        ChaiButton(
            stringResource(if (before) R.string.ai_top_up else R.string.ai_change_limit), onChange,
            Modifier.fillMaxWidth().padding(top = ChaiSpace.s3), ChaiButtonKind.Second,
        )
        if (before) ChaiRow(stringResource(R.string.ai_spent_month), Modifier.padding(top = ChaiSpace.s2), value = stringResource(R.string.money, moneyText(ui.spent)), first = true)
    }
}

@Composable
fun KeySheet(ui: AiUi, onReplace: () -> Unit, onDelete: () -> Unit) {
    SheetTitle(stringResource(R.string.ai_key_field), stringResource(R.string.ai_key_sheet_text))
    ChaiRow("••••••••${ui.key.tail.orEmpty()}", value = stringResource(if (ui.prefs.keyBad) R.string.ai_key_bad else R.string.ai_key_works), first = true)
    ChaiRow(stringResource(R.string.ai_key_replace), onClick = onReplace)
    ChaiRow(stringResource(R.string.ai_key_delete), danger = true, onClick = onDelete)
}

/** Сумма из поля в миллионные доли доллара. Null: не число или слишком много. */
fun parseMoney(text: String): Long? = parseNumber(text)?.takeIf { it <= MAX_BALANCE }?.let { (it * AiPrefs.DOLLAR).toLong() }

@Composable
fun ColumnScope.TopUpSheet(now: String, onCopy: (String) -> Unit, onSave: (Long) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val sum = parseMoney(typed)
    SheetTitle(stringResource(R.string.ai_topup_title))
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
        NumberedStep(1, stringResource(R.string.ai_topup_step1)) { AddressChip(BILLING_ADDRESS, stringResource(R.string.address_copy)) { onCopy(BILLING_ADDRESS) } }
        NumberedStep(2, stringResource(R.string.ai_topup_step2)) {
            ChaiField(
                stringResource(R.string.ai_topup_field), typed, { typed = it.take(9) },
                placeholder = now, hint = stringResource(R.string.ai_balance_hint), keys = Keys.Decimal, onDone = { sum?.let(onSave) },
            )
        }
    }
    ChaiButton(stringResource(R.string.save), { sum?.let(onSave) }, Modifier.fillMaxWidth().padding(top = ChaiSpace.s5), enabled = sum != null)
}

@Composable
fun LimitSheet(current: Int?, onPick: (Int) -> Unit) {
    SheetTitle(stringResource(R.string.ai_limit_sheet))
    AiPrefs.LIMITS.forEachIndexed { index, sum -> PickRow(stringResource(R.string.money, sum.toString()), sum == current, { onPick(sum) }, first = index == 0) }
}

@Composable
private fun PayPicks(current: AiPay?, onPick: (AiPay) -> Unit) {
    PickRow(stringResource(R.string.ai_pay_before_title), current == AiPay.Before, { onPick(AiPay.Before) }, stringResource(R.string.ai_pay_before_note), first = true)
    PickRow(stringResource(R.string.ai_pay_after_title), current == AiPay.After, { onPick(AiPay.After) }, stringResource(R.string.ai_pay_after_note))
}

/* Подключение: один вопрос на экран */

enum class ConnectStep { Service, Key, Money }

data class ConnectUi(
    val step: ConnectStep = ConnectStep.Service,
    /** Меняют ключ у уже подключённого сервиса: шаг один. */
    val keyOnly: Boolean = false,
    val checking: Boolean = false,
    /** Чем кончилась последняя проверка; null: ещё не проверяли или ключ поменяли. */
    val problem: KeyCheck? = null,
    val pay: AiPay = AiPay.Before,
    val balance: String = "",
    val limit: Int = AiPrefs.DEFAULT_LIMIT,
)

class ConnectActions(
    val onCancel: () -> Unit = {},
    val onService: () -> Unit = {},
    val onPaste: () -> Unit = {},
    val onCheck: () -> Unit = {},
    val onPay: (AiPay) -> Unit = {},
    val onBalance: (String) -> Unit = {},
    val onLimit: (Int) -> Unit = {},
    val onDone: () -> Unit = {},
    val onCopy: (String) -> Unit = {},
)

/** [key]: набранный ключ живёт только здесь и вместе с экраном пропадает. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectScreen(ui: ConnectUi, key: TextFieldState, actions: ConnectActions) {
    val typing = WindowInsets.isImeVisible
    val dock: @Composable ColumnScope.() -> Unit = {
        if (ui.step == ConnectStep.Service) {
            ChaiButton(stringResource(R.string.next), actions.onService, DockButtonWidth)
        } else if (ui.step == ConnectStep.Key) {
            val text = if (ui.checking) R.string.ai_key_checking else if (ui.problem == KeyCheck.NoConnection) R.string.ai_key_again else R.string.ai_key_check
            ChaiButton(stringResource(text), actions.onCheck, DockButtonWidth, enabled = key.text.isNotBlank() && !ui.checking)
        } else {
            ChaiButton(stringResource(R.string.done), actions.onDone, DockButtonWidth, enabled = ui.pay == AiPay.After || parseMoney(ui.balance) != null)
        }
    }
    Box(Modifier.fillMaxSize().paper()) {
        DockScreen(dock) { bottom ->
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = ChaiSize.contentMax)
                    .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, bottom = if (typing) ChaiSpace.s4 else bottom + ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            ) {
                SplitRow(
                    Modifier.heightIn(min = if (isLowWindow()) 48.dp else 72.dp),
                    left = {
                        val step = if (ui.keyOnly) stringResource(R.string.ai_step_key_only) else stringResource(R.string.ai_step, ui.step.ordinal + 1, ConnectStep.entries.size)
                        Text(step, style = ChaiType.caption, color = ChaiColors.inkSoft)
                    },
                    right = { ChaiButton(stringResource(R.string.cancel), actions.onCancel, kind = ChaiButtonKind.Text) },
                )
                when (ui.step) {
                    ConnectStep.Service -> ServiceStep()
                    ConnectStep.Key -> KeyStep(ui, key, actions)
                    ConnectStep.Money -> MoneyStep(ui, actions)
                }
            }
        }
    }
}

@Composable
private fun StepTitle(title: Int, text: Int) {
    Column(Modifier.padding(horizontal = ChaiSpace.s1), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        Text(stringResource(title), style = ChaiType.title, color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
        Text(stringResource(text), style = ChaiType.body, color = ChaiColors.inkSoft)
    }
}

@Composable
private fun ServiceStep() {
    StepTitle(R.string.ai_service_title, R.string.ai_service_text)
    ChaiCard(padding = RowsOnlyPadding) { PickRow(stringResource(R.string.ai_service), true, {}, stringResource(R.string.ai_service_note), first = true) }
    Text(stringResource(R.string.ai_service_more), style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(ChaiSpace.s1))
}

@Composable
private fun KeyStep(ui: ConnectUi, key: TextFieldState, actions: ConnectActions) {
    var help by rememberSaveable { mutableStateOf(!ui.keyOnly) }
    StepTitle(R.string.ai_key_title, R.string.ai_key_text)
    ChaiCard {
        val error = when (ui.problem) {
            KeyCheck.Wrong -> R.string.ai_key_wrong
            KeyCheck.NoConnection -> R.string.ai_key_no_net
            KeyCheck.NotSaved -> R.string.ai_key_not_saved
            else -> null
        }
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            SecretField(
                stringResource(R.string.ai_key_field), key, stringResource(R.string.ai_key_example),
                showLabel = stringResource(R.string.ai_key_show), hideLabel = stringResource(R.string.ai_key_hide),
                hint = key.text.trim().takeIf { it.length > 8 }?.let { stringResource(R.string.ai_key_tail, it.takeLast(4).toString()) },
                error = error?.let { stringResource(it) },
            )
        }
        if (key.text.isEmpty()) {
            // Кнопка без фона: сдвигаем, чтобы её текст встал по левому краю
            ChaiButton(stringResource(R.string.ai_key_paste), actions.onPaste, Modifier.padding(top = ChaiSpace.s1).offset(x = -ChaiSpace.s3), ChaiButtonKind.Text)
        }
    }
    ChaiCard(padding = RowsOnlyPadding) {
        FoldRow(stringResource(R.string.ai_key_help), help, { help = !help }) {
            Column(Modifier.padding(bottom = ChaiSpace.s3), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
                Text(stringResource(R.string.ai_key_help_text), style = ChaiType.body, color = ChaiColors.ink)
                val copy = stringResource(R.string.address_copy)
                NumberedStep(1, stringResource(R.string.ai_key_step1)) { AddressChip(KEY_ADDRESS, copy) { actions.onCopy(KEY_ADDRESS) } }
                NumberedStep(2, stringResource(R.string.ai_key_step2))
                NumberedStep(3, stringResource(R.string.ai_key_step3))
                NumberedStep(4, stringResource(R.string.ai_key_step4)) { AddressChip(SPEND_ADDRESS, copy) { actions.onCopy(SPEND_ADDRESS) } }
                Text(stringResource(R.string.ai_key_tip), style = ChaiType.caption, color = ChaiColors.inkSoft)
                Text(stringResource(R.string.ai_adult), style = ChaiType.caption, color = ChaiColors.inkSoft)
            }
        }
    }
    Text(stringResource(R.string.ai_key_safe), style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.padding(ChaiSpace.s1))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoneyStep(ui: ConnectUi, actions: ConnectActions) {
    StepTitle(R.string.ai_money_title, if (ui.pay == AiPay.Before) R.string.ai_money_text else R.string.ai_money_text_after)
    ChaiCard(padding = RowsOnlyPadding) { PayPicks(ui.pay, actions.onPay) }
    ChaiCard {
        if (ui.pay == AiPay.Before) {
            ChaiField(
                stringResource(R.string.ai_balance_field), ui.balance, actions.onBalance,
                placeholder = stringResource(R.string.ai_balance_example), hint = stringResource(R.string.ai_balance_hint), keys = Keys.Decimal,
                onDone = { if (parseMoney(ui.balance) != null) actions.onDone() },
            )
        } else {
            Text(stringResource(R.string.ai_limit_title), style = ChaiType.label, color = ChaiColors.ink)
            FlowRow(Modifier.padding(top = ChaiSpace.s1), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                AiPrefs.LIMITS.forEach { sum -> ChaiChip(stringResource(R.string.money, sum.toString()), ui.limit == sum, { actions.onLimit(sum) }) }
            }
        }
    }
}

/* Почему запрос не отправлен */

/** Шторка вместо запроса. Для [AiGate.Open] её нет. */
@Composable
fun GateSheet(gate: AiGate, prefs: AiPrefs, onFix: () -> Unit, onManual: () -> Unit, manual: Int = R.string.add_manual) {
    val spare = stringResource(manual)
    when (gate) {
        AiGate.NoKey -> StateSheet(
            { Pet(R.drawable.monkey, 180.dp, stringResource(R.string.monkey)) },
            stringResource(R.string.nokey_title), stringResource(R.string.nokey_text), stringResource(R.string.ai_connect), onFix, spare, onManual,
        )
        AiGate.Off -> StateSheet(
            { Pet(R.drawable.monkey, 180.dp, stringResource(R.string.monkey)) },
            stringResource(R.string.aioff_title), stringResource(R.string.aioff_text), stringResource(R.string.aioff_on), onFix, spare, onManual,
        )
        AiGate.BadKey -> StateSheet(
            { Pet(R.drawable.monkey_key, 200.dp, stringResource(R.string.err_picture)) },
            stringResource(R.string.ai_bad_title), stringResource(R.string.ai_bad_text), stringResource(R.string.ai_new_key), onFix, spare, onManual,
        )
        AiGate.NoMoney -> StateSheet(
            { Pet(R.drawable.piglet, 200.dp, stringResource(R.string.piglet)) },
            stringResource(R.string.nomoney_title),
            if (prefs.pay == AiPay.After) stringResource(R.string.nomoney_limit) else stringResource(R.string.nomoney_text, moneyText(prefs.balance)),
            stringResource(if (prefs.pay == AiPay.After) R.string.ai_change_limit else R.string.ai_top_up), onFix, spare, onManual,
        )
        AiGate.Open -> Unit
    }
}

private const val KEY_ADDRESS = "aistudio.google.com/apikey"
private const val SPEND_ADDRESS = "aistudio.google.com/spend"
private const val BILLING_ADDRESS = "aistudio.google.com/billing"
private const val MAX_BALANCE = 100_000.0
