package app.chaiapp.core.ai

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Запросы к Gemini (Interactions API). store = false: Google не складывает переписку.
 * Ключ идёт только в заголовке, не в адресе. Ответ сервера не пишется в журнал.
 * Повтор один и только при перегрузке (503): такой запрос не оплачивается, вместо него спрашивают запасную модель.
 */
class GeminiClient(private val base: String = BASE, private val now: () -> Long = System::currentTimeMillis) : AiService {
    override val id = "gemini"

    override fun guess(request: CardRequest) = AiPrices.cardGuess(listOfNotNull(request.pack, request.tea).size, request.link.isNotEmpty(), now())

    override fun guess(request: PictureRequest) = AiPrices.pictureGuess(listOfNotNull(request.pack, request.tea).size)

    override fun perTea(withPicture: Boolean) = AiPrices.cardGuess(1, false, now()) + if (withPicture) AiPrices.pictureGuess(1) else 0

    override suspend fun checkKey(key: String): AiError? {
        // Список моделей бесплатный
        val reply = send("$base/models?pageSize=1", key, null)
        return if (reply is Reply.Text) null else (reply as Reply.Problem).error
    }

    override suspend fun card(key: String, request: CardRequest): AiResult<TeaAnswer> {
        val first = send("$base/interactions", key, cardBody(MODEL, request))
        val reply = if (first is Reply.Problem && first.code == 503) send("$base/interactions", key, cardBody(SPARE_MODEL, request)) else first
        if (reply is Reply.Problem) return reply.failed()
        val body = (reply as Reply.Text).body
        val output = Output.of(body) ?: return AiResult.Failed(AiError.Answer, null, answerDetail(body, key))
        val cost = AiPrices.card(output.input, output.words, now())
        val answer = TeaAnswer.parse(output.text) ?: return AiResult.Failed(AiError.Answer, cost, answerDetail(body, key))
        return if (answer.isUseless && request.name.isBlank()) AiResult.Failed(AiError.Unreadable, cost) else AiResult.Ok(answer, cost)
    }

    override val vesselPrice get() = AiPrices.pictureGuess(2)

    override suspend fun picture(key: String, request: PictureRequest) = paint(key, pictureBody(request))

    override suspend fun vessel(key: String, request: VesselRequest) = paint(key, vesselBody(request))

    private suspend fun paint(key: String, body: JSONObject): AiResult<ByteArray> {
        val reply = send("$base/interactions", key, body)
        if (reply is Reply.Problem) return reply.failed()
        val output = Output.of((reply as Reply.Text).body) ?: return AiResult.Failed(AiError.Answer, null)
        val picture = output.image
        // Картинки нет: оплачены только слова
        if (picture == null) return AiResult.Failed(AiError.Answer, AiPrices.picture(output.input, output.words, 0), output.text.take(DETAIL_LIMIT))
        val image = if (output.imageTokens > 0) output.imageTokens else AiPrices.IMAGE_TOKENS
        return AiResult.Ok(picture, AiPrices.picture(output.input, output.words - output.imageTokens, image))
    }

    private sealed interface Reply {
        class Text(val body: String) : Reply
        class Problem(val error: AiError, val code: Int, val charged: Boolean, val detail: String) : Reply {
            fun failed() = AiResult.Failed(error, if (charged) null else 0L, detail)
        }
    }

    private suspend fun send(address: String, key: String, body: JSONObject?): Reply = withContext(Dispatchers.IO) {
        // Запрос ушёл целиком: дальше Google мог его посчитать, даже если ответ потерялся
        var sent = false
        try {
            val connection = URI(address).toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = CONNECT_MS
                connection.readTimeout = if (body == null) CONNECT_MS else ANSWER_MS
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("x-goog-api-key", key)
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    val bytes = body.toString().toByteArray()
                    // Тело не держится в памяти связи, поэтому она не может молча послать запрос второй раз
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                    sent = true
                }
                val code = connection.responseCode
                if (code == 200) {
                    Reply.Text(connection.inputStream.use { it.readLimited() })
                } else {
                    val text = connection.errorStream?.use { it.readLimited() }.orEmpty()
                    Reply.Problem(errorFor(code, text), code, charged = false, errorDetail(code, text, key))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: SocketTimeoutException) {
            Reply.Problem(if (sent) AiError.Slow else AiError.Network, 0, sent, e.javaClass.simpleName)
        } catch (e: IOException) {
            Reply.Problem(AiError.Network, 0, sent, e.javaClass.simpleName)
        }
    }

    /** Разобранный ответ: слова, картинка и счёт. */
    class Output(val text: String, val image: ByteArray?, val input: Int, val words: Int, val imageTokens: Int) {
        companion object {
            fun of(json: String): Output? = try {
                val root = JSONObject(json)
                val steps = root.getJSONArray("steps")
                val text = StringBuilder()
                var image: ByteArray? = null
                for (i in 0 until steps.length()) {
                    val step = steps.getJSONObject(i)
                    if (step.optString("type") != "model_output") continue
                    val content = step.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val part = content.getJSONObject(j)
                        when (part.optString("type")) {
                            "text" -> text.append(part.optString("text"))
                            "image" -> image = part.optString("data").takeIf { it.isNotEmpty() }?.let { Base64.getMimeDecoder().decode(it) } ?: image
                        }
                    }
                }
                val usage = root.optJSONObject("usage")
                fun count(vararg names: String) = names.firstNotNullOfOrNull { name -> usage?.optInt(name)?.takeIf { it > 0 } } ?: 0
                val kinds = usage?.optJSONArray("output_tokens_by_modality") ?: JSONArray()
                val drawn = (0 until kinds.length()).map { kinds.getJSONObject(it) }.filter { it.optString("modality").equals("image", ignoreCase = true) }.sumOf { it.optInt("tokens") }
                Output(
                    text.toString().trim(), image,
                    // Прочитанная страница оплачивается как вопрос, размышления как ответ
                    input = count("total_input_tokens") + count("total_tool_use_tokens", "tool_use_input_tokens"),
                    words = count("total_output_tokens") + count("total_thought_tokens"),
                    imageTokens = drawn,
                )
            } catch (_: JSONException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    companion object {
        const val MODEL = "gemini-3.8-flash"

        /** Цена та же, что у основной. */
        const val SPARE_MODEL = "gemini-3.6-flash"
        const val PICTURE_MODEL = "gemini-nano-banana-3"
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        private const val CONNECT_MS = 15_000
        private const val ANSWER_MS = 120_000
        private const val MAX_REPLY = 40 * 1024 * 1024
        private const val DETAIL_LIMIT = 500

        private fun words(text: String) = JSONObject().put("type", "text").put("text", text)
        private fun photo(bytes: ByteArray, type: String = "image/jpeg") =
            JSONObject().put("type", "image").put("mime_type", type).put("data", Base64.getEncoder().encodeToString(bytes))

        fun cardBody(model: String, request: CardRequest): JSONObject = JSONObject()
            .put("model", model)
            .put("system_instruction", cardInstruction(request.language))
            .put("input", JSONArray(listOfNotNull(words(cardMessage(request)), request.pack?.let { photo(it) }, request.tea?.let { photo(it) })))
            .put("store", false)
            .put("response_format", JSONObject().put("type", "text").put("mime_type", "application/json").put("schema", cardSchema()))
            .put("generation_config", JSONObject().put("thinking_level", "low").put("max_output_tokens", 8192))
            .apply { if (request.link.isNotEmpty()) put("tools", JSONArray().put(JSONObject().put("type", "url_context"))) }

        fun pictureBody(request: PictureRequest): JSONObject = JSONObject()
            .put("model", PICTURE_MODEL)
            .put("input", JSONArray(listOfNotNull(words(pictureInstruction(request)), request.pack?.let { photo(it) }, request.tea?.let { photo(it) })))
            .put("store", false)
            .put("response_format", JSONObject().put("type", "image").put("mime_type", "image/jpeg").put("aspect_ratio", "4:3").put("image_size", "1K"))

        /** Прозрачный фон Google отдаёт только в PNG. */
        fun vesselBody(request: VesselRequest): JSONObject = JSONObject()
            .put("model", PICTURE_MODEL)
            .put("input", JSONArray(listOf(words(vesselInstruction(request.kind)), photo(request.photo), photo(request.sample, "image/webp"))))
            .put("store", false)
            .put(
                "response_format",
                JSONObject().put("type", "image").put("mime_type", "image/png").put("background", "transparent").put("aspect_ratio", "1:1").put("image_size", "1K"),
            )

        fun errorFor(code: Int, body: String): AiError {
            val text = body.lowercase()
            fun has(vararg words: String) = words.any { it in text }
            return when {
                // Неверный ключ Google отдаёт и как 400 с пометкой API_KEY_INVALID
                code == 401 || (code == 400 && has("api_key_invalid", "api key not valid", "api key expired")) -> AiError.BadKey
                // «Бесплатно в твоей стране нельзя, подключи счёт»
                code == 402 || ((code == 400 || code == 403) && has("billing", "failed_precondition", "prepay", "free tier")) -> AiError.Billing
                code == 403 -> AiError.BadKey
                // Обычный отказ по частоте тоже упоминает billing, поэтому слова здесь точнее
                code == 429 && has("prepay", "prepaid", "credits are depleted", "spend cap", "spending cap") -> AiError.Billing
                code == 429 -> AiError.Limit
                code == 404 -> AiError.Model
                code >= 500 || code in 300..399 -> AiError.Busy
                else -> AiError.Answer
            }
        }

        /** «HTTP 403 PERMISSION_DENIED: текст Google». Если Google вернул ключ в тексте, он вырезается. */
        fun errorDetail(code: Int, body: String, apiKey: String): String {
            val error = try {
                // Бывает и объект, и список из одного объекта
                val json = body.trim().removePrefix("[").removeSuffix("]")
                JSONObject(json).optJSONObject("error")
            } catch (_: JSONException) {
                null
            }
            val status = error?.optString("status").orEmpty().ifEmpty { error?.optString("code").orEmpty() }
            val message = error?.optString("message").orEmpty().ifEmpty { body.trim() }
            val head = "HTTP $code $status".trim()
            val tail = message.replace(apiKey, "***").take(DETAIL_LIMIT)
            return if (tail.isEmpty()) head else "$head: $tail"
        }

        /** Начало непонятного ответа. Длинные служебные подписи модели выброшены, чтобы влезла суть. */
        fun answerDetail(body: String, apiKey: String): String = "HTTP 200: " + body
            .take(20_000)
            .replace(Regex("\"signature\"\\s*:\\s*\"[^\"]*\""), "\"signature\":\"…\"")
            .replace(Regex("\\s+"), " ")
            .replace(apiKey, "***")
            .take(DETAIL_LIMIT)

        private fun InputStream.readLimited(): String {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = read(buffer)
                if (read < 0) return out.toString(Charsets.UTF_8.name())
                if (out.size() + read > MAX_REPLY) throw IOException("слишком длинный ответ")
                out.write(buffer, 0, read)
            }
        }
    }
}
