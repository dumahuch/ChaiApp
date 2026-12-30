package app.chaiapp.feature.form

import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.tea.parseSeconds
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/*
 * Числа формы правят овалами. Хранятся они по-прежнему текстом, как в черновиках прежних версий,
 * поэтому всё меняется через FormState.with: там же листик ИИ, «своё» и «числа поправлены».
 */

/** Пределы и шаг одного числа. */
class NumberRule(val range: ClosedFloatingPointRange<Double>, val step: Double, val decimal: Boolean = false)

private val GONGFU = NumberRule(3.0..600.0, 5.0)
private val WESTERN = NumberRule(30.0..900.0, 30.0)

val Field.rule: NumberRule
    get() = when (this) {
        Field.TempMin, Field.TempMax -> NumberRule(40.0..100.0, 5.0)
        Field.RinseSec -> NumberRule(1.0..60.0, 1.0)
        Field.Rest -> NumberRule(0.0..1800.0, 10.0)
        Field.GongfuRatio -> NumberRule(1.0..20.0, 0.5, decimal = true)
        Field.WesternRatio -> NumberRule(0.2..5.0, 0.1, decimal = true)
        Field.Gongfu -> GONGFU
        Field.Western -> WESTERN
        else -> error("у $name нет овала")
    }

/** Следующее круглое число в сторону [direction]: после 88 идёт 90, а не 93. */
fun NumberRule.next(value: Double, direction: Int): Double {
    val steps = value / step
    val near = Math.round(steps).toDouble()
    val next = when {
        abs(steps - near) < 1e-6 -> near + direction
        direction > 0 -> ceil(steps)
        else -> floor(steps)
    }
    return (Math.round(next * step * 100) / 100.0).coerceIn(range)
}

/** Число поля; null: пусто или там не число. */
fun FormState.number(field: Field): Double? = parseNumber(get(field).trim())

/** Записать число. Границы температуры двигают друг друга: «от» не бывает больше «до». */
fun FormState.withNumber(field: Field, value: Double, format: (Double) -> String): FormState {
    val fit = value.coerceIn(field.rule.range)
    val set = with(field, format(fit)).checked(field)
    return when (field) {
        Field.TempMin -> if ((number(Field.TempMax) ?: fit) < fit) set.with(Field.TempMax, format(fit)).checked(field) else set
        Field.TempMax -> if ((number(Field.TempMin) ?: fit) > fit) set.with(Field.TempMin, format(fit)).checked(field) else set
        else -> set
    }
}

/** «−» и «+». Поле пустое: первое касание ставит обычное для типа. */
fun FormState.stepped(field: Field, direction: Int, format: (Double) -> String): FormState {
    val now = number(field) ?: return withNumber(field, usual(field), format)
    return withNumber(field, field.rule.next(now, direction), format)
}

private fun FormState.usual(field: Field): Double {
    val scheme = (type ?: TeaType.Other).scheme
    return when (field) {
        Field.TempMin -> scheme.tempMin.toDouble()
        Field.TempMax -> scheme.tempMax.toDouble()
        Field.RinseSec -> scheme.rinseSec.coerceAtLeast(5).toDouble()
        Field.Rest -> scheme.restSec.toDouble()
        Field.GongfuRatio -> scheme.gongfuRatio
        else -> scheme.westernRatio
    }
}

/** Секунды проливов способа [field]. Не разобрать, что там: пусто, а почему, скажет ошибка поля. */
fun FormState.infusions(field: Field): List<Int> = parseSeconds(get(field)).orEmpty()

private fun FormState.withInfusions(field: Field, seconds: List<Int>) = with(field, seconds.joinToString(", ")).checked(field)

fun FormState.withInfusion(field: Field, index: Int, seconds: Int): FormState {
    val list = infusions(field)
    if (index !in list.indices) return this
    val range = field.rule.range
    return withInfusions(field, list.mapIndexed { i, old -> if (i == index) seconds.toDouble().coerceIn(range).toInt() else old })
}

fun FormState.steppedInfusion(field: Field, index: Int, direction: Int): FormState {
    val now = infusions(field).getOrNull(index) ?: return this
    return withInfusion(field, index, field.rule.next(now.toDouble(), direction).toInt())
}

/** Ещё один пролив: длиннее прошлого на столько же, на сколько тот длиннее своего прошлого. */
fun FormState.withMoreInfusions(field: Field): FormState {
    val list = infusions(field)
    if (list.isEmpty()) return withUsualInfusions(field)
    if (list.size >= FormState.MAX_INFUSIONS) return this
    val last = list.last()
    val grow = last - (list.getOrNull(list.size - 2) ?: last)
    return withInfusions(field, list + (last + maxOf(grow, field.rule.step.toInt())).coerceAtMost(field.rule.range.endInclusive.toInt()))
}

fun FormState.withFewerInfusions(field: Field): FormState = withInfusions(field, infusions(field).dropLast(1))

/** Времени нет совсем: начать с обычного для этого типа. */
fun FormState.withUsualInfusions(field: Field): FormState {
    val scheme = (type ?: TeaType.Other).scheme
    val own = if (field == Field.Gongfu) scheme.gongfu else scheme.western
    val red = TeaType.Red.scheme
    return withInfusions(field, own.ifEmpty { if (field == Field.Gongfu) red.gongfu else red.western })
}

/** Вкус по проливам: в поле каждый на своей строке. */
fun FormState.taste(index: Int): String = get(Field.GongfuNotes).split('\n').getOrNull(index).orEmpty().trim()

fun FormState.withTaste(index: Int, text: String): FormState {
    val lines = get(Field.GongfuNotes).split('\n').toMutableList()
    while (lines.size <= index) lines.add("")
    lines[index] = text.replace('\n', ' ')
    return with(Field.GongfuNotes, lines.dropLastWhile { it.isBlank() }.joinToString("\n"))
}
