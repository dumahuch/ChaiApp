package app.chaiapp.feature.diary

import app.chaiapp.core.data.BrewFull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

/* Расчёты дневника: дни, месяц и настроение жабы. Чистые функции, их проверяют тесты. */

/** Календарный день записи там, где сейчас телефон. */
fun dayOf(at: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** Записи по дням. Порядок внутри дня тот же, что и пришёл: свежие сверху. */
fun byDay(brews: List<BrewFull>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<BrewFull>> = brews.groupBy { dayOf(it.brew.at, zone) }

/** Неделя дневника: шесть прошлых дней и сегодня. */
fun lastWeek(today: LocalDate): List<LocalDate> = (6L downTo 0L).map(today::minusDays)

/** Клетки месяца по неделям, null там, где число принадлежит соседнему месяцу. */
fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
    val before = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val days = List(before) { null } + (1..month.lengthOfMonth()).map(month::atDay)
    return days + List((7 - days.size % 7) % 7) { null }
}

/** С какого дня начинается неделя: по стране телефона, а если она неизвестна, с понедельника. */
fun firstDayOfWeek(locale: Locale): DayOfWeek = if (locale.country.isEmpty()) DayOfWeek.MONDAY else WeekFields.of(locale).firstDayOfWeek

/** С какого числа чаепитий у жабы новая фраза. */
val TOAD_STAGES = listOf(0, 10, 30, 60, 105)

fun toadStage(count: Int): Int = TOAD_STAGES.indexOfLast { count >= it }.coerceAtLeast(0)
