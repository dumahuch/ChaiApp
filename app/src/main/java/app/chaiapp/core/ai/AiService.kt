package app.chaiapp.core.ai

import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind

/** Общий вход к сервису ИИ. Экраны и [app.chaiapp.feature.ai.AiDesk] не знают, какой сервис за ним стоит. */
interface AiService {
    /** Под этим именем ключ лежит в сейфе. */
    val id: String

    /** Проверить ключ, ничего не потратив. Null: ключ работает. */
    suspend fun checkKey(key: String): AiError?

    suspend fun card(key: String, request: CardRequest): AiResult<TeaAnswer>

    /** С запасом: столько считается потраченным, пока не пришёл точный счёт. */
    fun guess(request: CardRequest): Long
    fun guess(request: PictureRequest): Long

    /** Сколько в среднем стоит один чай: для «хватит примерно на 50 чаёв». */
    fun perTea(withPicture: Boolean): Long

    /** Готовая картинка, как её прислал сервис. */
    suspend fun picture(key: String, request: PictureRequest): AiResult<ByteArray>

    /** Сколько считать за рисунок посуды, пока нет точного счёта, и какую цену показать до запроса. */
    val vesselPrice: Long

    /** Рисунок посуды с прозрачным фоном. */
    suspend fun vessel(key: String, request: VesselRequest): AiResult<ByteArray>
}

sealed interface AiResult<out T> {
    /** [cost]: сколько стоил запрос, в миллионных долях доллара. */
    class Ok<T>(val value: T, val cost: Long) : AiResult<T>

    /**
     * [cost] null: сервис мог успеть списать деньги, но сколько, неизвестно.
     * [detail]: что именно ответил сервис, для разбора причины. Ключа в нём нет.
     */
    class Failed(val reason: AiError, val cost: Long?, val detail: String = "") : AiResult<Nothing>
}

enum class AiError {
    /** Ключ удалён, скопирован не целиком или ему запрещён этот сервис. */
    BadKey,

    /** Сервис просит подключить или пополнить счёт. */
    Billing,

    /** Слишком много запросов подряд. */
    Limit,

    /** Такой модели больше нет. */
    Model,

    /** Перегружен или сломался. */
    Busy,
    Network,

    /** Ответа не дождались. */
    Slow,

    /** Ответ пришёл, но не такой, как нужно. */
    Answer,

    /** Не прочиталось ни названия, ни вида чая. */
    Unreadable,

    /** Снимок из черновика не открылся: запрос не отправлен и не оплачен. */
    Lost,

    /** Не открылся сам черновик: запрос не отправлен и не оплачен. */
    LostDraft,
}

/** Что известно о чае до запроса. Снимки в формате JPEG, уже без места съёмки. */
class CardRequest(
    val name: String,
    val type: TeaType?,
    val link: String,
    val pack: ByteArray?,
    val tea: ByteArray?,
    /** Язык ответа по-английски: Russian или English. */
    val language: String,
)

/** Снимка упаковки нет: на картинке её не будет. Нет и снимка чая: он рисуется обычным для своего типа. */
class PictureRequest(
    val name: String,
    val type: TeaType,
    val pack: ByteArray?,
    val tea: ByteArray?,
)

/** Своя посуда: [photo] её снимок в формате JPEG, [sample] готовый рисунок такого вида в формате WebP, образец манеры. */
class VesselRequest(val kind: VesselKind, val photo: ByteArray, val sample: ByteArray)
