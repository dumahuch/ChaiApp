package app.chaiapp.core.tea

import kotlin.math.max
import kotlin.math.round

/** Граммы считаем по половинке: точнее кухонные весы не показывают. */
fun toHalf(value: Double): Double = max(0.5, round(value * 2) / 2)

/** Число из поля: запятая и точка равны. Всё, что не число целиком, даёт null. */
fun parseNumber(text: String): Double? {
    val clean = text.trim().replace(',', '.')
    return if (Regex("""\d+(\.\d+)?""").matches(clean)) clean.toDoubleOrNull() else null
}

/** «10, 10, 15» в числа. Null, если среди них есть не целое. */
fun parseSeconds(text: String): List<Int>? =
    text.split(Regex("""[,;\s]+""")).filter { it.isNotEmpty() }.map { part ->
        if (part.all { it in '0'..'9' }) part.toIntOrNull() ?: return null else return null
    }
