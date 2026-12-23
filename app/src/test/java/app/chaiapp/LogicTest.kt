package app.chaiapp

import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.GeminiClient
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.secure.SecretKeySource
import app.chaiapp.core.secure.cleanApiKey
import app.chaiapp.feature.brew.secondsLeft
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import javax.crypto.KeyGenerator
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogicTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val software = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val secret = "test-key-0123456789-abcdefghij"

    private fun vault(dir: File = folder.root) = KeyVault(dir, SecretKeySource { software })

    @Test
    fun timerRoundsUp() {
        assertEquals(10, secondsLeft(endAt = 10_000, now = 0))
        assertEquals(10, secondsLeft(10_000, 800))
        assertEquals(1, secondsLeft(10_000, 9_999))
        assertEquals(0, secondsLeft(10_000, 12_000))
    }

    @Test
    fun keyComesBackAndIsNotStoredInPlainText() {
        assertTrue(vault().save("gemini", secret))
        assertEquals(secret, vault().load("gemini"))
        val stored = folder.root.listFiles()!!.single().readBytes()
        assertFalse(String(stored, Charsets.ISO_8859_1).contains(secret))
    }

    @Test
    fun damagedOrForeignKeyFileGivesNothing() {
        vault().save("gemini", secret)
        val file = folder.root.listFiles()!!.single()
        file.copyTo(File(folder.root, "key-other.bin"))
        assertNull(vault().load("other"))
        file.writeBytes(file.readBytes().also { it[it.lastIndex] = (it.last() + 1).toByte() })
        assertNull(vault().load("gemini"))
        file.writeBytes(byteArrayOf(-5, 1, 2))
        assertNull(vault().load("gemini"))
        file.writeBytes(ByteArray(0))
        assertNull(vault().load("gemini"))
    }

    @Test
    fun deletedKeyIsGone() {
        vault().save("gemini", secret)
        vault().delete("gemini")
        assertNull(vault().load("gemini"))
    }

    @Test
    fun pastedKeyIsCleaned() {
        assertEquals(secret, cleanApiKey("  $secret\n"))
        assertNull(cleanApiKey("short"))
        assertNull(cleanApiKey("key with spaces 0123456789 abcdef"))
        assertNull(cleanApiKey("ключ-ключ-ключ-ключ-ключ"))
    }

    @Test
    fun requestAsksGoogleNotToStore() {
        val body = JSONObject(GeminiClient.requestBody("hi"))
        assertFalse(body.getBoolean("store"))
        assertEquals("hi", body.getString("input"))
        assertEquals(GeminiClient.MODEL, body.getString("model"))
    }

    private val answer = """{"status":"completed","steps":[
        {"type":"thought","signature":"x"},
        {"type":"model_output","content":[{"type":"text","text":" Лунцзин \n"}]}],
        "usage":{"total_input_tokens":12,"total_output_tokens":4,"total_thought_tokens":30}}"""

    /** Поддельный сервер на этом же компьютере. Настоящий Google тут не участвует. */
    private fun ask(code: Int, reply: String, seen: MutableList<Pair<String, String?>> = mutableListOf()): AiResult {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val worker = thread {
            while (true) {
                val socket = try { server.accept() } catch (e: SocketException) { break }
                socket.use { serve(it, code, reply, seen) }
            }
        }
        return try {
            runBlocking { GeminiClient("http://127.0.0.1:${server.localPort}/ask").ask(secret, "hi") }
        } finally {
            server.close()
            worker.join()
        }
    }

    private fun serve(socket: Socket, code: Int, reply: String, seen: MutableList<Pair<String, String?>>) {
        val input = socket.getInputStream()
        fun line(): String {
            val out = StringBuilder()
            while (true) {
                val next = input.read()
                if (next < 0 || next == '\n'.code) return out.toString().trimEnd('\r')
                out.append(next.toChar())
            }
        }
        val path = line().split(" ").getOrElse(1) { "" }
        var key: String? = null
        var length = 0
        while (true) {
            val header = line()
            if (header.isEmpty()) break
            val name = header.substringBefore(':').lowercase()
            val value = header.substringAfter(':').trim()
            if (name == "x-goog-api-key") key = value
            if (name == "content-length") length = value.toInt()
        }
        repeat(length) { input.read() }
        seen += path to key
        val body = reply.toByteArray()
        val redirect = if (code in 300..399) "Location: /elsewhere\r\n" else ""
        socket.getOutputStream().apply {
            write("HTTP/1.1 $code X\r\n${redirect}Content-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(body)
            flush()
        }
    }

    @Test
    fun answerIsReadAndKeyGoesOnlyInHeader() {
        val seen = mutableListOf<Pair<String, String?>>()
        assertEquals(AiResult.Ok("Лунцзин", 12, 34), ask(200, answer, seen))
        assertEquals(listOf("/ask" to secret), seen)
    }

    @Test
    fun errorsAreNamedAndNeverRetried() {
        val cases = mapOf(
            (400 to """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}""") to AiError.BadKey,
            (400 to "{}") to AiError.Server,
            (401 to "") to AiError.BadKey,
            (403 to "") to AiError.Denied,
            (404 to "") to AiError.UnknownModel,
            (429 to "") to AiError.Limit,
            (500 to "") to AiError.Server,
            (302 to "") to AiError.Server,
            (200 to "not json") to AiError.Answer,
            (200 to """{"steps":[]}""") to AiError.Answer,
        )
        cases.forEach { (request, expected) ->
            val seen = mutableListOf<Pair<String, String?>>()
            assertEquals("$request", expected, (ask(request.first, request.second, seen) as AiResult.Failed).reason)
            assertEquals("$request", 1, seen.size)
        }
    }

    @Test
    fun errorDetailShowsGoogleTextWithoutTheKey() {
        val reply = """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"Key $secret is denied"}}"""
        val failed = ask(403, reply) as AiResult.Failed
        assertEquals("HTTP 403 PERMISSION_DENIED: Key *** is denied", failed.detail)
        assertEquals("HTTP 400 invalid_request: bad", GeminiClient.errorDetail(400, """[{"error":{"code":"invalid_request","message":"bad"}}]""", secret))
        assertEquals("HTTP 500", GeminiClient.errorDetail(500, "", secret))
    }

    @Test
    fun unreadableAnswerKeepsItsBeginning() {
        val reply = """{"status":"incomplete",  "steps":[{"type":"thought","signature":"AAAA"}]}"""
        val failed = ask(200, reply) as AiResult.Failed
        assertEquals("""HTTP 200: {"status":"incomplete", "steps":[{"type":"thought","signature":"…"}]}""", failed.detail)
    }

    @Test
    fun noServerIsNetworkError() {
        val result = runBlocking { GeminiClient("http://127.0.0.1:1/ask").ask(secret, "hi") }
        assertEquals(AiError.Network, (result as AiResult.Failed).reason)
    }
}
