package app.chaiapp.feature.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.data.Pack
import app.chaiapp.core.tea.GRAMS_RANGE
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.FieldPair
import app.chaiapp.core.ui.Keys
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.numberText

/** Вписать объём или граммы. Прежнее число стоит подсказкой, стирать его не нужно. */
@Composable
fun NumberSheet(volume: Boolean, now: String, onDone: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val value = parseNumber(text)?.takeIf { if (volume) it % 1.0 == 0.0 && it.toInt() in VOLUME_RANGE else it in GRAMS_RANGE }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetTitle(stringResource(if (volume) R.string.volume_question else R.string.grams_question))
    ChaiField(
        stringResource(if (volume) R.string.volume_field else R.string.grams_field),
        text,
        { text = it.take(6) },
        placeholder = now,
        hint = stringResource(if (volume) R.string.volume_limits else R.string.grams_limits),
        keys = if (volume) Keys.Whole else Keys.Decimal,
        focus = focus,
        onDone = { value?.let(onDone) },
    )
    ChaiButton(stringResource(R.string.done), { value?.let(onDone) }, Modifier.padding(top = ChaiSpace.s4).fillMaxWidth(), enabled = value != null)
}

/** Новая пачка. Вес, цена и продавец подставлены из прошлой: чаще всего берут то же самое. */
@Composable
fun PackSheet(last: Pack?, currency: String, onDone: (Pack) -> Unit) {
    val weight = numberText(last?.grams?.takeIf { it > 0 } ?: 100.0)
    val cost = last?.price?.takeIf { it > 0 }?.let { numberText(it) }.orEmpty()
    var grams by rememberSaveable { mutableStateOf(weight) }
    var price by rememberSaveable { mutableStateOf(cost) }
    var harvest by rememberSaveable { mutableStateOf("") }
    var shop by rememberSaveable { mutableStateOf(last?.shop.orEmpty()) }
    val gramsValue = parseNumber(grams)?.takeIf { it in 1.0..10_000.0 }
    val priceValue = parseNumber(price)?.takeIf { it <= 100_000.0 }
    val priceOk = price.isBlank() || priceValue != null
    val number = stringResource(R.string.error_number)
    val save = {
        if (gramsValue != null && priceOk) {
            onDone(Pack(grams = gramsValue, price = priceValue, currency = currency, harvest = harvest.trim(), shop = shop.trim()))
        }
    }
    SheetTitle(stringResource(R.string.pack_new))
    Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
        FieldPair(
            {
                ChaiField(
                    stringResource(R.string.pack_weight), grams, { grams = it.take(8) }, it, keys = Keys.Decimal,
                    error = when {
                        grams.isBlank() || gramsValue != null -> null
                        parseNumber(grams) == null -> number
                        else -> stringResource(R.string.error_between, "1", "10000")
                    },
                )
            },
            {
                ChaiField(
                    stringResource(R.string.price_field, currency), price, { price = it.take(9) }, it, keys = Keys.Decimal,
                    error = when {
                        priceOk -> null
                        parseNumber(price) == null -> number
                        else -> stringResource(R.string.error_between, "0", "100000")
                    },
                )
            },
        )
        FieldPair(
            { ChaiField(stringResource(R.string.harvest), harvest, { harvest = it.take(40) }, it, placeholder = stringResource(R.string.harvest_example)) },
            { ChaiField(stringResource(R.string.shop), shop, { shop = it.take(80) }, it, onDone = save) },
        )
    }
    ChaiButton(
        stringResource(R.string.pack_add),
        save,
        Modifier.padding(top = ChaiSpace.s4).fillMaxWidth(),
        enabled = gramsValue != null && priceOk,
    )
}
