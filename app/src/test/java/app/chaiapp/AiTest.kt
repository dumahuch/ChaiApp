package app.chaiapp

import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiPrices
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.AnswerVessel
import app.chaiapp.core.ai.CardRequest
import app.chaiapp.core.ai.GeminiClient
import app.chaiapp.core.ai.PictureRequest
import app.chaiapp.core.ai.Season
import app.chaiapp.core.ai.TeaAnswer
import app.chaiapp.core.ai.VesselRequest
import app.chaiapp.core.ai.cardSchema
import app.chaiapp.core.ai.pictureInstruction
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.hostOf
import app.chaiapp.core.tea.linkIn
import app.chaiapp.core.tea.linkOf
import app.chaiapp.feature.form.AnswerWords
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.time.Instant
import java.util.Base64
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Запросы к ИИ и проверка ответа. Настоящий Google не участвует: вместо него сервер на этом же компьютере. */
@RunWith(RobolectricTestRunner::class)
class AiTest {
    private val secret = "test-0123456789-abcdef"
    private val now2026 = Instant.parse("2026-12-26T12:00:00Z").toEpochMilli()
    private val now2027 = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()

    private class Seen(val path: String, val key: String?, val body: String)

    /** Отвечает по очереди; последний ответ повторяется. */
    private fun <T> serve(vararg replies: Pair<Int, String>, seen: MutableList<Seen> = mutableListOf(), use: suspend (GeminiClient) -> T): T {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val worker = thread {
            var index = 0
            while (true) {
                val socket = try { server.accept() } catch (_: SocketException) { break }
                socket.use { answer(it, replies[minOf(index++, replies.lastIndex)], seen) }
            }
        }
        return try {
            runBlocking { use(GeminiClient("http://127.0.0.1:${server.localPort}") { now2027 }) }
        } finally {
            server.close()
            worker.join()
        }
    }

    private fun answer(socket: Socket, reply: Pair<Int, String>, seen: MutableList<Seen>) {
        val input = socket.getInputStream().buffered()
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
            val value = header.substringAfter(':').trim()
            when (header.substringBefore(':').lowercase()) {
                "x-goog-api-key" -> key = value
                "content-length" -> length = value.toInt()
            }
        }
        val body = ByteArrayOutputStream().also { out -> repeat(length) { out.write(input.read()) } }
        seen += Seen(path, key, body.toString("UTF-8"))
        val bytes = reply.second.toByteArray()
        val redirect = if (reply.first in 300..399) "Location: /elsewhere\r\n" else ""
        socket.getOutputStream().apply {
            write("HTTP/1.1 ${reply.first} X\r\n${redirect}Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(bytes)
            flush()
        }
    }

    private val good = JSONObject(
        """{"name":"Дянь Хун 滇红","type":"red","region":"Фэнцин, Юньнань","processing":"Полная ферментация","harvest":{"season":"spring","year":2025},
        "vessel":"gaiwan","taste":["Мёд","Какао"],"water_min_c":90,"water_max_c":95,"rinse_count":1,"rinse_sec":5,"rest_sec":null,
        "gongfu":[{"sec":10,"note":"Мёд"},{"sec":10,"note":null},{"sec":15,"note":"Какао"}],"gongfu_dg_per_100ml":55,
        "western_sec":[180,240],"western_dg_per_100ml":9,"brewing_from":"package","confidence":"high","sources":[]}""",
    )

    private fun reply(text: String, usage: String = """{"total_input_tokens":1000,"total_output_tokens":400,"total_thought_tokens":600}""") = JSONObject()
        .put("status", "completed")
        .put("steps", JSONArray().put(JSONObject().put("type", "thought").put("signature", "x"))
            .put(JSONObject().put("type", "model_output").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))))
        .put("usage", JSONObject(usage)).toString()

    private fun request(name: String = "", link: String = "") = CardRequest(name, null, link, byteArrayOf(1, 2, 3), null, "Russian")

    @Test
    fun goodAnswerIsReadAndPaidExactly() {
        val seen = mutableListOf<Seen>()
        val result = serve(200 to reply(good.toString()), seen = seen) { it.card(secret, request()) } as AiResult.Ok
        val tea = result.value
        assertEquals("иероглифы убраны", "Дянь Хун", tea.name)
        assertEquals(TeaType.Red, tea.type)
        assertEquals(listOf(10, 10, 15), tea.gongfu)
        assertEquals(listOf("Мёд", "", "Какао"), tea.gongfuNotes)
        assertEquals(5.5, tea.gongfuRatio!!, 0.0)
        assertEquals(0.9, tea.westernRatio!!, 0.0)
        assertEquals(Season.Spring to 2025, tea.season to tea.year)
        assertEquals(AnswerVessel.Gaiwan, tea.vessel)
        assertEquals(NumbersFrom.Package, tea.from)
        // 1000 по 1,5 и 1000 (ответ с размышлениями) по 7,5 доллара за миллион
        assertEquals(9_000L, result.cost)

        val sent = seen.single()
        assertEquals("/interactions" to secret, sent.path to sent.key)
        assertFalse("ключа нет в теле", secret in sent.body)
        val body = JSONObject(sent.body)
        assertFalse(body.getBoolean("store"))
        assertEquals(GeminiClient.MODEL, body.getString("model"))
        assertEquals("AQID", body.getJSONArray("input").getJSONObject(1).getString("data"))
        assertFalse("без ссылки страницы не читаем", body.has("tools"))
        assertFalse(cardSchema().toString().contains("null,null"))
    }

    @Test
    fun linkTurnsOnReadingThePage() {
        val body = GeminiClient.cardBody("m", request(link = "https://shop.example/tea"))
        assertEquals("url_context", body.getJSONArray("tools").getJSONObject(0).getString("type"))
        assertFalse("поиска в сети нет", "google_search" in body.toString())
    }

    @Test
    fun badNumbersAreDroppedOneByOne() {
        fun with(name: String, value: Any?) = TeaAnswer.parse(JSONObject(good.toString()).put(name, value ?: JSONObject.NULL).toString())!!
        fun steps(vararg seconds: Any) = JSONArray(seconds.map { JSONObject().put("sec", it).put("note", JSONObject.NULL) })
        assertEquals("промежуток", emptyList<Int>(), with("gongfu", steps("10-15", 20)).gongfu)
        assertEquals("дробь", emptyList<Int>(), with("gongfu", steps(12.5, 20)).gongfu)
        assertEquals("слишком долго", emptyList<Int>(), with("gongfu", steps(10, 9000)).gongfu)
        assertEquals("убывает", emptyList<Int>(), with("gongfu", steps(10, 30, 20)).gongfu)
        assertEquals("первый может быть длиннее", listOf(20, 10, 15), with("gongfu", steps(20, 10, 15)).gongfu)
        assertEquals("остальное на месте", listOf(180, 240), with("gongfu", steps(10, 9000)).western)
        assertNull(with("water_max_c", 200).waterMax)
        assertNull("от больше до", with("water_min_c", 99).waterMin)
        assertNull(with("type", "purple").type)
        assertNull(with("gongfu_dg_per_100ml", 6).gongfuRatio)
        assertNull("без промывки её времени нет", with("rinse_count", 0).rinseSec)
        assertEquals("", with("region", null).region)
        assertNull(TeaAnswer.parse("Вот ваш чай!"))
    }

    @Test
    fun errorsAreNamedAndCostNothing() {
        val cases = mapOf(
            (400 to """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}""") to AiError.BadKey,
            (400 to """{"error":{"status":"FAILED_PRECONDITION","message":"Free tier is not available in your country. Please enable billing."}}""") to AiError.Billing,
            (400 to "{}") to AiError.Answer,
            (401 to "") to AiError.BadKey,
            (402 to "") to AiError.Billing,
            (403 to "") to AiError.BadKey,
            (404 to "") to AiError.Model,
            (429 to """{"error":{"message":"You exceeded your current quota, please check your plan and billing details."}}""") to AiError.Limit,
            (429 to """{"error":{"message":"Your prepaid credits are depleted."}}""") to AiError.Billing,
            (500 to "") to AiError.Busy,
            (302 to "") to AiError.Busy,
        )
        cases.forEach { (reply, expected) ->
            val seen = mutableListOf<Seen>()
            val failed = serve(reply, seen = seen) { it.card(secret, request()) } as AiResult.Failed
            assertEquals("$reply", expected, failed.reason)
            assertEquals("$reply", 0L, failed.cost)
            assertEquals("$reply: без повторов", 1, seen.size)
        }
    }

    @Test
    fun overloadAsksTheSpareModelOnce() {
        val seen = mutableListOf<Seen>()
        val ok = serve(503 to "", 200 to reply(good.toString()), seen = seen) { it.card(secret, request()) }
        assertTrue(ok is AiResult.Ok)
        assertEquals(listOf(GeminiClient.MODEL, GeminiClient.SPARE_MODEL), seen.map { JSONObject(it.body).getString("model") })

        seen.clear()
        val failed = serve(503 to "", seen = seen) { it.card(secret, request()) } as AiResult.Failed
        assertEquals(AiError.Busy, failed.reason)
        assertEquals("второй раз и всё", 2, seen.size)
    }

    @Test
    fun strangeAnswersArePaidButNotTrusted() {
        val broken = serve(200 to reply("не json")) { it.card(secret, request()) } as AiResult.Failed
        assertEquals(AiError.Answer to 9_000L, broken.reason to broken.cost)
        val noUsage = serve(200 to "не json") { it.card(secret, request()) } as AiResult.Failed
        assertEquals("счёта нет, остаётся запас", null, noUsage.cost)

        val nameless = JSONObject(good.toString()).put("name", JSONObject.NULL).put("confidence", "low").toString()
        val unread = serve(200 to reply(nameless)) { it.card(secret, request()) } as AiResult.Failed
        assertEquals(AiError.Unreadable, unread.reason)
        assertTrue("название вписали сами", serve(200 to reply(nameless)) { it.card(secret, request("Дянь Хун")) } is AiResult.Ok)
    }

    @Test
    fun noConnectionCostsNothing() {
        val failed = runBlocking { GeminiClient("http://127.0.0.1:1").card(secret, request()) } as AiResult.Failed
        assertEquals(AiError.Network to 0L, failed.reason to failed.cost)
    }

    @Test
    fun keyIsCheckedForFree() {
        val seen = mutableListOf<Seen>()
        assertNull(serve(200 to "{}", seen = seen) { it.checkKey(secret) })
        assertEquals("/models?pageSize=1", seen.single().path)
        assertEquals("", seen.single().body)
        assertEquals(AiError.BadKey, serve(400 to "API key not valid") { it.checkKey(secret) })
    }

    @Test
    fun googleTextIsShownWithoutTheKey() {
        val text = """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"Key $secret is denied"}}"""
        assertEquals("HTTP 403 PERMISSION_DENIED: Key *** is denied", GeminiClient.errorDetail(403, text, secret))
        assertEquals("HTTP 500", GeminiClient.errorDetail(500, "", secret))
    }

    @Test
    fun pictureIsReadAndPaid() {
        val bytes = ByteArray(300) { it.toByte() }
        val answer = JSONObject()
            .put("steps", JSONArray().put(JSONObject().put("type", "model_output").put("content", JSONArray()
                .put(JSONObject().put("type", "image").put("mime_type", "image/jpeg").put("data", Base64.getEncoder().encodeToString(bytes))))))
            .put("usage", JSONObject("""{"total_input_tokens":2000,"total_output_tokens":1120,"output_tokens_by_modality":[{"modality":"image","tokens":1120}],"total_thought_tokens":100}"""))
        val ok = serve(200 to answer.toString()) { it.picture(secret, PictureRequest("Лун Цзин", TeaType.Green, null, byteArrayOf(1))) } as AiResult.Ok
        assertArrayEquals(bytes, ok.value)
        assertEquals(2000 * 3 / 2 + 750 + 33_600L, ok.cost)

        val none = serve(200 to reply("Не могу")) { it.picture(secret, PictureRequest("Лун Цзин", TeaType.Green, null, byteArrayOf(1))) } as AiResult.Failed
        assertEquals(AiError.Answer to 9_000L, none.reason to none.cost)
    }

    @Test
    fun vesselIsAskedWithoutBackground() {
        val seen = mutableListOf<Seen>()
        serve(200 to reply("Не могу"), seen = seen) { it.vessel(secret, VesselRequest(VesselKind.Glass, byteArrayOf(1), byteArrayOf(2))) }
        val body = JSONObject(seen.single().body)
        val format = body.getJSONObject("response_format")
        assertEquals("transparent" to "image/png", format.getString("background") to format.getString("mime_type"))
        assertEquals("1:1", format.getString("aspect_ratio"))
        val input = body.getJSONArray("input")
        assertEquals(listOf("image/jpeg", "image/webp"), listOf(1, 2).map { input.getJSONObject(it).getString("mime_type") })
        assertTrue("glass teapot" in input.getJSONObject(0).getString("text"))
        assertFalse(body.getBoolean("store"))
    }

    @Test
    fun picturePromptInventsNoPackage() {
        val leaf = pictureInstruction(PictureRequest("Лун Цзин", TeaType.Green, null, byteArrayOf(1)))
        assertFalse("PACKAGE\n" in leaf)
        assertTrue("PACKAGE\n" in pictureInstruction(PictureRequest("Лун Цзин", TeaType.Green, byteArrayOf(1), null)))
        assertTrue("sage and moss" in leaf)
        assertTrue("any package, box, bag" in leaf)
        val words = pictureInstruction(PictureRequest("Лун Цзин", TeaType.Green, null, null))
        assertTrue("No photo is attached" in words)
        assertFalse("attached photo" in words)
        assertFalse("PACKAGE\n" in words)
    }

    @Test
    fun onlyTheAddressIsTakenFromSharedText() {
        assertEquals("https://shop.example/shu?id=7", linkIn("Шу пуэр 2016\nhttps://shop.example/shu?id=7"))
        assertEquals("https://shop.example/a", linkIn("Смотри (http://shop.example/a), дёшево"))
        assertEquals("https://shop.example/a", linkIn("shop.example/a"))
        listOf(null, "", "Лун Цзин", "12.50", "me@shop.example", "javascript:alert(1)", "http://localhost/a", "file:///data", "https://user:pass@shop.example").forEach {
            assertNull("$it", linkIn(it))
        }
        assertEquals("shop.example", hostOf("https://www.Shop.Example/tea?x=1"))
    }

    @Test
    fun pictureChoiceNeedsWhatItIsMadeFrom() {
        assertEquals(PictureKind.Pack, AskData(pack = "a").shown)
        assertEquals(PictureKind.Tea, AskData(leaf = "b").shown)
        assertEquals(PictureKind.Ready, AskData().shown)
        assertEquals("сам выбор не теряется", PictureKind.Pack, AskData().picture)
        assertEquals(PictureKind.Tea, AskData(picture = PictureKind.Tea).shown)
        // Черновик прежнего вида
        val old = JSONObject(FormState(ask = AskData(waiting = true)).toJson()).apply { remove("picture"); put("draw", false) }
        assertEquals(PictureKind.Ready, FormState.fromJson(old.toString())!!.ask.picture)
    }

    @Test
    fun priceDoublesWithTheNewYear() {
        assertEquals(4_500L, AiPrices.card(1000, 1000, now2026))
        assertEquals(9_000L, AiPrices.card(1000, 1000, now2027))
    }

    @Test
    fun moneyStopsInTime() {
        val before = AiPrefs(pay = AiPay.Before, balance = 1_000_000)
        assertFalse(before.stopped("2026-12"))
        assertTrue(before.copy(balance = 999_999).stopped("2026-12"))
        assertTrue(before.low)
        assertEquals(50, before.copy(balance = 4_500_000).teasLeft(70_000))
        val after = AiPrefs(pay = AiPay.After, limit = 5, spent = 5_000_000, spentMonth = "2026-12")
        assertTrue(after.stopped("2026-12"))
        assertFalse("новый месяц, новый предел", after.stopped("2027-01"))
        assertTrue("не подключено", AiPrefs().stopped("2026-12"))
    }

    /* Форма */

    private val words = AnswerWords({ if (it == Season.Spring) "весна" else "осень" }, { "Гайвань" }, { it.toString().removeSuffix(".0") })
    private val answer = TeaAnswer.parse(good.toString())!!

    @Test
    fun answerFillsTheFormAndMarksIt() {
        val link = "https://shop.example/tea"
        val asked = FormState(ask = AskData(waiting = true, pack = "one.jpg", link = link))
        val form = asked.answered(answer.copy(usedLink = true, region = ""), words)
        assertEquals("10, 10, 15", form[Field.Gongfu])
        assertEquals("Мёд\n\nКакао", form[Field.GongfuNotes])
        assertEquals("Весна 2025", form[Field.Harvest])
        assertTrue(form.canSave && form.fromAi && form.aiType)
        assertFalse(form.ask.waiting)
        assertEquals(listOf(Field.Region), form.waitingFields)
        assertEquals(listOf(link), form.sources)
        assertEquals("черновик хранит всё", form, FormState.fromJson(form.toJson()))

        val fixed = form.with(Field.Gongfu, "10, 12")
        assertFalse("поправлено, листика нет", Field.Gongfu in fixed.ai)
        assertTrue(fixed.numbersEdited)
        assertEquals("тип не стирает найденное", "10, 12", fixed.withType(TeaType.Green) { "$it" }[Field.Gongfu])

        val tea = fixed.toTea(null, 1)
        assertEquals(NumbersFrom.Package to true, tea.numbersFrom to tea.numbersEdited)
        assertEquals(listOf(link), tea.sources)
    }

    @Test
    fun ownNameAndTypeStay() {
        val form = FormState(type = TeaType.Other, ask = AskData(waiting = true)).with(Field.Name, "Мой чай").answered(answer, words)
        assertEquals("Мой чай", form[Field.Name])
        assertEquals(TeaType.Other, form.type)
        assertFalse(form.aiType || Field.Name in form.ai)
    }

    @Test
    fun refillTouchesOnlyEmptyFields() {
        val form = FormState(teaId = 1).withType(TeaType.Red) { "$it" }.with(Field.Name, "Чай").with(Field.Gongfu, "7, 8").with(Field.Region, "Юньнань")
        val filled = form.refilled(answer.copy(processing = ""), words)
        assertEquals("7, 8", filled[Field.Gongfu])
        assertEquals("Юньнань", filled[Field.Region])
        assertEquals("Мёд, Какао", filled[Field.Taste])
        assertEquals("180, 240", filled[Field.Western])
        assertEquals(setOf(Field.Processing), filled.none)
        assertFalse(Field.Gongfu in filled.ai)
    }

    @Test
    fun typedByHandRemembersWhereNumbersCameFrom() {
        val typical = FormState().withType(TeaType.Green) { "$it" }
        assertEquals(NumbersFrom.Type to false, typical.numbersFrom to typical.numbersEdited)
        assertTrue(typical.with(Field.TempMin, "70").numbersEdited)
        assertNull("всё вписано самим", FormState().with(Field.Gongfu, "10, 20").withType(TeaType.Green) { "$it" }.numbersFrom)
    }

    @Test
    fun onlyRealSecureLinksPass() {
        assertEquals("", linkOf("  "))
        assertEquals("https://shop.com/tea?id=1", linkOf("shop.com/tea?id=1"))
        assertEquals("https://чай.рф/лист", linkOf("чай.рф/лист"))
        for (bad in listOf("http://shop.com", "javascript:alert(1)", "shop", "https://", "https://a b.com", "https://user@shop.com", "file:///etc")) assertNull(bad, linkOf(bad))
        assertEquals("shop.com", hostOf("https://www.shop.com/tea?id=1"))
    }
}
