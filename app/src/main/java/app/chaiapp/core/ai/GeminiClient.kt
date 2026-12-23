package app.chaiapp.core.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

sealed interface AiResult {
    data class Ok(val text: String, val inputTokens: Int, val outputTokens: Int) : AiResult
    /** [detail]: что именно ответил Google, для разбора причины. Ключа в нём нет. */
    data class Failed(val reason: AiError, val detail: String = "") : AiResult
}

enum class AiError { BadKey, Denied, Limit, UnknownModel, Server, Network, Answer }

/**
 * Один запрос к Gemini (Interactions API). store = false: Google не складывает переписку.
 * Ключ идёт только в заголовке, не в адресе. Ответ сервера не пишется в журнал.
 * Повторов нет: платный запрос сам не повторяется.
 */
class GeminiClient(private val endpoint: String = ENDPOINT) {

    suspend fun ask(apiKey: String, prompt: String): AiResult = withContext(Dispatchers.IO) {
        try {
            val connection = URI(endpoint).toURL().openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.doOutput = true
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("x-goog-api-key", apiKey)
                val request = requestBody(prompt).toByteArray()
                // Тело не держится в памяти связи, поэтому она не может молча послать запрос второй раз
                connection.setFixedLengthStreamingMode(request.size)
                connection.outputStream.use { it.write(request) }
                val code = connection.responseCode
                if (code == 200) {
                    val body = connection.inputStream.use { it.readBytes().decodeToString() }
                    when (val answer = parseAnswer(body)) {
                        is AiResult.Failed -> answer.copy(detail = answerDetail(body, apiKey))
                        is AiResult.Ok -> answer
                    }
                } else {
                    val body = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                    AiResult.Failed(errorFor(code, body), errorDetail(code, body, apiKey))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            AiResult.Failed(AiError.Network, e.javaClass.simpleName)
        }
    }

    companion object {
        const val SERVICE = "gemini"
        const val MODEL = "gemini-3.8-flash"
        private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"

        fun requestBody(prompt: String): String = JSONObject()
            .put("model", MODEL)
            .put("input", prompt)
            .put("store", false)
            .put("generation_config", JSONObject().put("thinking_level", "low").put("max_output_tokens", 1024))
            .toString()

        fun errorFor(code: Int, body: String): AiError = when {
            // Неверный ключ Google отдаёт и как 400 с пометкой API_KEY_INVALID
            code == 401 || (code == 400 && ("API_KEY_INVALID" in body || "API key not valid" in body)) -> AiError.BadKey
            code == 403 -> AiError.Denied
            code == 429 -> AiError.Limit
            code == 404 -> AiError.UnknownModel
            else -> AiError.Server
        }

        /** «HTTP 403 PERMISSION_DENIED: текст Google». Если Google вернул ключ в тексте, он вырезается. */
        fun errorDetail(code: Int, body: String, apiKey: String): String {
            val error = try {
                // Бывает и объект, и список из одного объекта
                val json = body.trim().removePrefix("[").removeSuffix("]")
                JSONObject(json).optJSONObject("error")
            } catch (e: JSONException) {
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
            .replace(Regex("\"signature\"\\s*:\\s*\"[^\"]*\""), "\"signature\":\"…\"")
            .replace(Regex("\\s+"), " ")
            .replace(apiKey, "***")
            .take(DETAIL_LIMIT)

        private const val DETAIL_LIMIT = 500

        fun parseAnswer(json: String): AiResult = try {
            val root = JSONObject(json)
            val steps = root.getJSONArray("steps")
            val text = StringBuilder()
            for (i in 0 until steps.length()) {
                val step = steps.getJSONObject(i)
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val part = content.getJSONObject(j)
                    if (part.optString("type") == "text") text.append(part.optString("text"))
                }
            }
            val usage = root.optJSONObject("usage")
            val input = usage?.optInt("total_input_tokens") ?: 0
            // Размышления модели оплачиваются как ответ
            val output = (usage?.optInt("total_output_tokens") ?: 0) + (usage?.optInt("total_thought_tokens") ?: 0)
            if (text.isBlank()) AiResult.Failed(AiError.Answer) else AiResult.Ok(text.toString().trim(), input, output)
        } catch (e: JSONException) {
            AiResult.Failed(AiError.Answer)
        }
    }
}
