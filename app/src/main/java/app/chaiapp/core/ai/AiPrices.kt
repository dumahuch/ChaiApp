package app.chaiapp.core.ai

import java.time.Instant
import kotlin.math.ceil

/**
 * Цены Google, доллары за миллион токенов, они же миллионные доли доллара за токен.
 * Проверено 26.12.2026: https://ai.google.dev/gemini-api/docs/pricing. Сверять перед каждым выпуском.
 */
object AiPrices {
    /** До конца 2026 года у Google вводная цена, дальше вдвое дороже. */
    private val fullPriceFrom = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()

    fun card(input: Int, output: Int, now: Long): Long {
        val part = if (now < fullPriceFrom) 0.5 else 1.0
        return ceil((input * 1.5 + output * 7.5) * part).toLong()
    }

    /** [output]: слова и размышления, [image]: сама картинка. */
    fun picture(input: Int, output: Int, image: Int): Long = ceil(input * 1.5 + output * 7.5 + image * 30.0).toLong()

    /** С запасом: столько считается потраченным, пока не пришёл точный счёт. */
    fun cardGuess(photos: Int, link: Boolean, now: Long): Long = card(3_500 + photos * 1_200 + if (link) 8_000 else 0, 3_000, now)

    fun pictureGuess(photos: Int): Long = picture(1_500 + photos * 1_200, 500, IMAGE_TOKENS)

    /** Картинка 1K. */
    const val IMAGE_TOKENS = 1_120
}
