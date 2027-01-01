package app.chaiapp.core.tea

/**
 * Шесть ощущений во рту (текстура и базовые вкусы настоя, по GB/T 23776).
 * Порядок совпадает с позициями в [app.chaiapp.core.data.Tea.palate]:
 * 0 — нет данных, 1 — слабо, 2 — средне, 3 — ярко.
 */
enum class PalateAxis(val key: String) {
    Body("body"),
    Sweet("sweet"),
    Umami("umami"),
    Sour("sour"),
    Astringent("astringent"),
    Bitter("bitter"),
}

const val PALATE_MIN = 1
const val PALATE_MAX = 3

/** Привести список ощущений к ровно 6 числам 0..3, или к пустому списку, если все нули. */
fun normalizePalate(values: List<Int>): List<Int> {
    if (values.isEmpty()) return emptyList()
    val fixed = List(PalateAxis.entries.size) { index -> values.getOrElse(index) { 0 }.coerceIn(0, PALATE_MAX) }
    return if (fixed.all { it == 0 }) emptyList() else fixed
}
