package app.chaiapp.core.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Как человек платит сервису: кладёт деньги вперёд или по счёту в конце месяца. */
enum class AiPay { Before, After }

/** Картинка для коллекции: вместе с упаковкой, один чай или готовый снимок типа (его рисовать не надо). */
enum class PictureKind { Pack, Tea, Ready }

/** Настройки ИИ и деньги. Суммы в миллионных долях доллара. Самого ключа здесь нет: он в сейфе. */
data class AiPrefs(
    val on: Boolean = true,
    val draw: Boolean = true,
    /** Последний выбор картинки. */
    val picture: PictureKind = PictureKind.Pack,
    /** Null: подключение не закончено. */
    val pay: AiPay? = null,
    val balance: Long = 0,
    /** Предел на месяц, целые доллары. */
    val limit: Int = DEFAULT_LIMIT,
    /** Сколько потрачено в месяце [spentMonth]. */
    val spent: Long = 0,
    val spentMonth: String = "",
    /** Сервис отказался от сохранённого ключа. */
    val keyBad: Boolean = false,
) {
    fun spentIn(month: String): Long = if (month == spentMonth) spent else 0

    /** Меньше доллара на счёте или потрачен месячный предел: новые запросы не отправляются. */
    fun stopped(month: String): Boolean = when (pay) {
        AiPay.Before -> balance < DOLLAR
        AiPay.After -> spentIn(month) >= limit * DOLLAR
        null -> true
    }

    /** Скоро остановимся: пора предупредить. */
    val low: Boolean get() = pay == AiPay.Before && balance < 2 * DOLLAR

    /** На сколько чаёв ещё хватит при такой цене одного. */
    fun teasLeft(perTea: Long): Int = if (perTea <= 0) 0 else ((balance - DOLLAR).coerceAtLeast(0) / perTea).toInt()

    companion object {
        const val DOLLAR = 1_000_000L
        const val DEFAULT_LIMIT = 5
        val LIMITS = listOf(2, 5, 10, 20)

        fun monthOf(now: Long): String = YearMonth.from(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())).toString()

        internal const val ON = "ai_on"
        internal const val DRAW = "ai_draw"
        internal const val PICTURE = "ai_picture"
        internal const val PAY = "ai_pay"
        internal const val BALANCE = "ai_balance"
        internal const val LIMIT = "ai_limit"
        internal const val SPENT = "ai_spent"
        internal const val SPENT_MONTH = "ai_spent_month"
        internal const val KEY_BAD = "ai_key_bad"

        fun of(saved: Map<String, String>) = AiPrefs(
            on = saved[ON] != "0",
            draw = saved[DRAW] != "0",
            picture = PictureKind.entries.firstOrNull { it.name == saved[PICTURE] } ?: PictureKind.Pack,
            pay = AiPay.entries.firstOrNull { it.name == saved[PAY] },
            balance = saved[BALANCE]?.toLongOrNull() ?: 0,
            limit = saved[LIMIT]?.toIntOrNull() ?: DEFAULT_LIMIT,
            spent = saved[SPENT]?.toLongOrNull() ?: 0,
            spentMonth = saved[SPENT_MONTH].orEmpty(),
            keyBad = saved[KEY_BAD] == "1",
        )
    }
}
