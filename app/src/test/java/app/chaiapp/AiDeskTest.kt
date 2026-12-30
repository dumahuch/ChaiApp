package app.chaiapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.ai.AiError
import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.AiService
import app.chaiapp.core.ai.CardRequest
import app.chaiapp.core.ai.PictureRequest
import app.chaiapp.core.ai.TeaAnswer
import app.chaiapp.core.ai.VesselRequest
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.PictureKind
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.data.isCutout
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.feature.ai.AiDesk
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.ai.AiKeeper
import app.chaiapp.feature.ai.AiTarget
import app.chaiapp.feature.ai.AskState
import app.chaiapp.feature.ai.KeyCheck
import app.chaiapp.feature.form.AnswerWords
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Поддельный сервис: ответы готовит проверка, денег никто не берёт. */
class FakeAi : AiService {
    override val id = "fake"
    val cards = AtomicInteger()
    val pictures = AtomicInteger()
    var keyError: AiError? = null
    var lastCard: CardRequest? = null

    @Volatile var card = CompletableDeferred<AiResult<TeaAnswer>>()

    @Volatile var picture = CompletableDeferred<AiResult<ByteArray>>()

    override suspend fun checkKey(key: String) = keyError
    override fun guess(request: CardRequest) = 30_000L
    override fun guess(request: PictureRequest) = 40_000L
    override fun perTea(withPicture: Boolean) = 70_000L

    override suspend fun card(key: String, request: CardRequest): AiResult<TeaAnswer> {
        lastCard = request
        cards.incrementAndGet()
        return card.await()
    }

    @Volatile var lastPicture: PictureRequest? = null

    override suspend fun picture(key: String, request: PictureRequest): AiResult<ByteArray> {
        lastPicture = request
        pictures.incrementAndGet()
        return picture.await()
    }

    override val vesselPrice = 41_000L

    @Volatile var lastVessel: VesselRequest? = null

    override suspend fun vessel(key: String, request: VesselRequest): AiResult<ByteArray> {
        lastVessel = request
        pictures.incrementAndGet()
        return picture.await()
    }

    companion object {
        /** Предмет посередине прозрачной картинки. */
        fun cutout(): ByteArray = ByteArrayOutputStream().also { out ->
            val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawOval(60f, 80f, 140f, 160f, Paint().apply { color = Color.rgb(90, 140, 120) })
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }.toByteArray()

        val ANSWER = TeaAnswer(
            name = "Дянь Хун", type = TeaType.Red, region = "Юньнань", taste = listOf("Мёд"), waterMin = 90, waterMax = 95, rinses = 1, rinseSec = 5,
            gongfu = listOf(10, 10, 15), gongfuRatio = 5.0, western = listOf(180), westernRatio = 0.9, from = NumbersFrom.Knowledge,
        )

        fun jpeg(): ByteArray = ByteArrayOutputStream().also { Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

        private val aes = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        /** В проверках нет Android Keystore: ключ шифрования обычный. */
        fun vault(folder: File) = KeyVault(folder.apply { mkdirs() }) { aes }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiDeskTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private val photos = PhotoStore(context)
    private val repository = TeaRepository(db, photos)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ai = FakeAi()
    private val folder = File(context.cacheDir, "vault-${System.nanoTime()}")
    private val held = AtomicInteger()
    private val keeper = object : AiKeeper {
        override fun begin() { held.incrementAndGet() }
        override fun end() { held.decrementAndGet() }
    }
    private val desk = AiDesk(repository, FakeAi.vault(folder), ai, scope, keeper, { AnswerWords({ "весна" }, { "Гайвань" }, { "$it" }) }, { "Russian" })
    private val secret = "test-0123456789-abcdef"

    @Before
    fun connect() = runBlocking<Unit> {
        assertEquals(KeyCheck.Works, desk.saveKey(secret))
        repository.setAiPay(AiPay.Before, balance = 4_000_000)
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
        folder.deleteRecursively()
    }

    private suspend fun money() = repository.prefsNow().ai
    private suspend fun draft(photo: Boolean = true): Long {
        val leaf = if (photo) photos.store(FakeAi.jpeg()) else null
        return repository.saveDraft(null, FormState(ask = AskData(waiting = true, leaf = leaf)).with(Field.Name, "Мой чай").toJson())
    }

    private suspend fun form(id: Long) = FormState.fromJson(repository.draft(id)!!.form)!!
    private suspend fun state(target: AiTarget, wanted: (AskState?) -> Boolean) = withTimeout(5_000) { desk.asks.first { wanted(it[target]) }[target] }
    private suspend fun until(what: String, ok: suspend () -> Boolean) = runCatching { withTimeout(5_000) { while (!ok()) delay(5) } }.getOrElse { throw AssertionError(what) }

    @Test
    fun answerLandsInTheDraftAndMoneyIsExact() = runBlocking<Unit> {
        val id = draft()
        val target = AiTarget.Draft(id)
        assertEquals(AiGate.Open, desk.fill(id))
        assertEquals("двойное нажатие", AiGate.Open, desk.fill(id))
        until("запрос ушёл") { ai.cards.get() == 1 }
        assertEquals("списано с запасом до ответа", 3_970_000L, money().balance)
        assertEquals(1, held.get())

        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        assertTrue(state(target) { it is AskState.Done } is AskState.Done)
        assertEquals("10, 10, 15", form(id)[Field.Gongfu])
        assertEquals("Мой чай", form(id)[Field.Name])
        assertEquals(1, ai.cards.get())

        until("картинка заказана") { ai.pictures.get() == 1 }
        assertTrue(target in desk.drawing.value)
        ai.picture.complete(AiResult.Ok(FakeAi.jpeg(), 38_000))
        until("картинка в черновике") { form(id).photo != null }
        until("всё кончилось") { held.get() == 0 && desk.drawing.value.isEmpty() }
        assertEquals("4 $ минус точный счёт", 3_950_000L, money().balance)
        assertEquals(50_000L, money().spent)
    }

    @Test
    fun lostPhotoOrDraftSendsNothingAndEndsTheWait() = runBlocking<Unit> {
        val gone = photos.store(FakeAi.jpeg())!!.also { photos.file(it).delete() }
        val empty = photos.store(FakeAi.jpeg())!!.also { photos.file(it).writeBytes(ByteArray(0)) }
        val forms = listOf(
            FormState(ask = AskData(waiting = true, pack = gone)).toJson() to AiError.Lost,
            FormState(ask = AskData(waiting = true, leaf = empty)).toJson() to AiError.Lost,
            "битый" to AiError.LostDraft,
        )
        for ((text, error) in forms) {
            val id = repository.saveDraft(null, text)
            desk.fill(id)
            val end = state(AiTarget.Draft(id)) { it is AskState.Failed } as AskState.Failed
            assertEquals(text, error, end.error)
        }
        until("служба отпущена") { held.get() == 0 }
        assertEquals(0, ai.cards.get())
        assertEquals("ничего не списано", 4_000_000L, money().balance)
    }

    @Test
    fun lostPhotoIsNotRedrawn() = runBlocking<Unit> {
        val drawn = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(5_000) { desk.drawn.first() } }
        assertEquals(AiGate.Open, desk.redraw(AiTarget.Card(1), "net-takogo.jpg", null, "Чай", TeaType.Red, null))
        assertEquals(AiError.Lost, drawn.await().error)
        assertEquals(0, ai.pictures.get())
        assertEquals(4_000_000L, money().balance)
    }

    @Test
    fun cancelledRequestStaysPaidAndDoesNotComeBack() = runBlocking<Unit> {
        val id = draft()
        desk.fill(id)
        until("запрос ушёл") { ai.cards.get() == 1 }
        desk.cancel(AiTarget.Draft(id))
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        until("служба отпущена") { held.get() == 0 }
        assertNull(desk.asks.value[AiTarget.Draft(id)])
        assertTrue("черновик остался с фото", form(id).ask.waiting)
        assertEquals(3_970_000L, money().balance)
        assertEquals(0, ai.pictures.get())
    }

    @Test
    fun failuresReturnMoneyOnlyWhenItIsKnown() = runBlocking<Unit> {
        for ((cost, left) in listOf(0L to 4_000_000L, null to 3_970_000L)) {
            repository.setAiPay(AiPay.Before, balance = 4_000_000)
            ai.card = CompletableDeferred(AiResult.Failed(if (cost == null) AiError.Slow else AiError.Busy, cost))
            val id = draft()
            desk.fill(id)
            assertTrue(state(AiTarget.Draft(id)) { it is AskState.Failed } is AskState.Failed)
            assertEquals("цена $cost", left, money().balance)
        }
    }

    @Test
    fun refusedKeyClosesTheGateUntilReplaced() = runBlocking<Unit> {
        ai.card.complete(AiResult.Failed(AiError.BadKey, 0))
        val id = draft()
        desk.fill(id)
        state(AiTarget.Draft(id)) { it is AskState.Failed }
        assertEquals(AiGate.BadKey, desk.gate())
        assertEquals(KeyCheck.Works, desk.saveKey("$secret-new"))
        assertEquals(AiGate.Open, desk.gate())
        assertEquals("-new", desk.key.value.tail)
    }

    @Test
    fun underOneDollarNothingIsSent() = runBlocking<Unit> {
        repository.setAiPay(AiPay.Before, balance = 999_999)
        assertEquals(AiGate.NoMoney, desk.fill(draft()))
        repository.setAiPay(AiPay.After, limit = 2)
        repository.chargeAi(2_000_000)
        assertEquals(AiGate.NoMoney, desk.fill(draft()))
        assertEquals(0, ai.cards.get())
    }

    @Test
    fun oneDollarMayRunOutBetweenCardAndPicture() = runBlocking<Unit> {
        repository.setAiPay(AiPay.Before, balance = 1_010_000)
        val id = draft()
        desk.fill(id)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 20_000))
        state(AiTarget.Draft(id)) { it is AskState.Done }
        until("конец") { held.get() == 0 }
        assertEquals("начатый дошёл, картинка не заказана", 0, ai.pictures.get())
    }

    @Test
    fun withoutPhotoNoPicture() = runBlocking<Unit> {
        val id = draft(photo = false)
        desk.fill(id)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        state(AiTarget.Draft(id)) { it is AskState.Done }
        until("конец") { held.get() == 0 }
        assertEquals(0, ai.pictures.get())
    }

    @Test
    fun uglyPackageIsReadButNotDrawn() = runBlocking<Unit> {
        val shot = photos.store(FakeAi.jpeg())
        val ask = AskData(waiting = true, pack = shot, picture = PictureKind.Tea)
        val id = repository.saveDraft(null, FormState(ask = ask).toJson())
        desk.fill(id)
        until("запрос ушёл") { ai.cards.get() == 1 }
        assertNotNull("упаковка ушла за сведениями", ai.lastCard!!.pack)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        until("картинка заказана") { ai.pictures.get() == 1 }
        assertNull(ai.lastPicture!!.pack)
        assertNull(ai.lastPicture!!.tea)
    }

    @Test
    fun readyPictureCostsNothing() = runBlocking<Unit> {
        val id = repository.saveDraft(null, FormState(ask = AskData(waiting = true, pack = photos.store(FakeAi.jpeg()), picture = PictureKind.Ready)).toJson())
        desk.fill(id)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        until("служба отпущена") { held.get() == 0 }
        assertEquals(0, ai.pictures.get())
        assertEquals(3_988_000L, money().balance)
    }

    @Test
    fun pictureFindsTheTeaSavedMeanwhile() = runBlocking<Unit> {
        val id = draft()
        desk.fill(id)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        until("картинка заказана") { ai.pictures.get() == 1 }
        val filled = form(id)
        val teaId = repository.saveTea(null, id) { old, now -> filled.toTea(old, now) to emptyList() }
        // Картинка пришла, пока форма ещё не сказала, каким чаем стал черновик
        ai.picture.complete(AiResult.Ok(FakeAi.jpeg(), 38_000))
        delay(150)
        desk.moved(id, teaId)
        until("картинка у чая") { repository.tea(teaId)!!.tea.photo != null }
    }

    @Test
    fun ownPhotoWinsOverTheDrawing() = runBlocking<Unit> {
        val id = draft()
        desk.fill(id)
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        until("картинка заказана") { ai.pictures.get() == 1 }
        val filled = form(id).copy(photo = "own.jpg")
        val teaId = repository.saveTea(null, id) { old, now -> filled.toTea(old, now) to emptyList() }
        desk.moved(id, teaId)
        ai.picture.complete(AiResult.Ok(FakeAi.jpeg(), 38_000))
        until("дорисовано") { held.get() == 0 }
        assertEquals("own.jpg", repository.tea(teaId)!!.tea.photo)
    }

    @Test
    fun refillAnswersTheOpenCard() = runBlocking<Unit> {
        val teaId = repository.saveTea(null, null) { old, now -> FormState(type = TeaType.Red).with(Field.Name, "Чай").with(Field.Gongfu, "10").toTea(old, now) to emptyList() }
        val form = FormState.edit(repository.tea(teaId)!!) { "$it" }
        assertEquals(AiGate.Open, desk.refill(teaId, form))
        ai.card.complete(AiResult.Ok(FakeAi.ANSWER, 12_000))
        val done = state(AiTarget.Card(teaId)) { it is AskState.Done } as AskState.Done
        assertEquals("Мёд", form.refilled(done.answer, AnswerWords({ "" }, { "" }, { "$it" }))[Field.Taste])
        assertNull("фото для этого не нужны", ai.lastCard!!.pack)
    }

    private fun vessel(shot: String) = OwnVessel(name = "Селадон", kind = VesselKind.Gaiwan, gongfu = true, volume = 110, pick = VesselPick.Art, shot = shot)

    /** Посуду сохранили и ушли, пока ИИ рисует: рисунок находит её сам. */
    @Test
    fun drawingFindsTheSavedVessel() = runBlocking<Unit> {
        val shot = photos.store(FakeAi.jpeg())!!
        val fresh = AiTarget.NewVessel(77)
        desk.edit(fresh, open = true)
        assertEquals(AiGate.Open, desk.drawVessel(fresh, VesselKind.Gaiwan, shot, byteArrayOf(1)))
        until("запрос ушёл") { ai.pictures.get() == 1 }
        assertEquals("списано до ответа", 3_959_000L, money().balance)
        assertEquals("второе касание", AiGate.Open, desk.drawVessel(fresh, VesselKind.Gaiwan, shot, byteArrayOf(1)))

        val id = repository.saveVessel(vessel(shot))
        desk.moved(fresh, AiTarget.Vessel(id))
        desk.edit(fresh, open = false)
        assertTrue(AiTarget.Vessel(id) in desk.drawing.value)
        ai.picture.complete(AiResult.Ok(FakeAi.cutout(), 38_000))
        until("рисунок у посуды") { repository.vessel(id)!!.art != null }
        assertEquals(1, ai.pictures.get())
        assertEquals(3_962_000L, money().balance)
        val art = repository.vessel(id)!!.picture!!
        assertTrue("фон прозрачный", isCutout(art))
        val drawn = BitmapFactory.decodeFile(photos.file(art).path)
        assertEquals("пустые поля обрезаны", 80 to 80, drawn.width to drawn.height)
        assertTrue(drawn.hasAlpha())
    }

    @Test
    fun drawingOfTheOldPhotoIsNotPutOnTheNewOne() = runBlocking<Unit> {
        val shot = photos.store(FakeAi.jpeg())!!
        val id = repository.saveVessel(vessel(shot))
        desk.drawVessel(AiTarget.Vessel(id), VesselKind.Gaiwan, shot, byteArrayOf(1))
        until("запрос ушёл") { ai.pictures.get() == 1 }
        repository.saveVessel(repository.vessel(id)!!.copy(shot = "other.jpg"))
        ai.picture.complete(AiResult.Ok(FakeAi.jpeg(), 38_000))
        until("дорисовано") { held.get() == 0 }
        assertNull(repository.vessel(id)!!.art)
        // Снимок пропал: платный запрос не уходит
        photos.file(shot).delete()
        desk.drawVessel(AiTarget.Vessel(id), VesselKind.Gaiwan, shot, byteArrayOf(1))
        assertEquals(1, ai.pictures.get())
    }

    @Test
    fun keyIsCheckedBeforeItIsStored() = runBlocking<Unit> {
        desk.deleteKey()
        assertEquals(AiGate.NoKey, desk.gate())
        assertNull("остаток относился к прежнему ключу", money().pay)
        for ((error, result) in listOf(AiError.BadKey to KeyCheck.Wrong, AiError.Network to KeyCheck.NoConnection)) {
            ai.keyError = error
            assertEquals(result, desk.saveKey(secret))
            assertFalse(desk.key.value.exists)
        }
        ai.keyError = null
        assertEquals(KeyCheck.Wrong, desk.saveKey("мимо"))
        assertEquals(KeyCheck.Works, desk.saveKey(" $secret\n"))
        assertEquals("cdef", desk.key.value.tail)
        val stored = folder.listFiles()!!.single().readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("в файле ключ зашифрован", secret in stored)
        assertNotNull(stored)
    }

    @Test
    fun nothingAboutMoneyOrKeyGoesIntoTheCopy() = runBlocking<Unit> {
        repository.chargeAi(5)
        assertTrue(repository.snapshot().settings.none { it.name.startsWith("ai_") })
    }
}
