package app.chaiapp

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.ChaiDatabase
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.PhotoStore
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.inStandard
import app.chaiapp.core.tea.isGongfu
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.shopLink
import app.chaiapp.core.tea.volume
import app.chaiapp.core.ui.suggestions
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.stand.Samples
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Настоящая база на компьютере: сохранение, правка, пачки, черновики, фото. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, ChaiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
    private var now = 1_798_000_000_000
    private val repository = TeaRepository(db, PhotoStore(context)) { now }

    @After
    fun close() = db.close()

    private fun form(name: String = "Дянь Хун") = FormState().with(Field.Name, name).withType(TeaType.Red) { "$it" }.with(Field.PackGrams, "100")

    private suspend fun save(form: FormState, id: Long? = null, draft: Long? = null) =
        repository.saveTea(id, draft) { old, time -> form.toTea(old, time) to form.toPacks(old?.packs.orEmpty(), "€") }

    @Test
    fun teaIsSavedAndReadBack() = runBlocking {
        val full = repository.tea(save(form().with(Field.GongfuNotes, "Мёд\n\nСолод")))!!
        assertEquals(listOf(10, 10, 15, 20, 30, 40, 60), full.tea.gongfu)
        assertEquals(listOf("Мёд", "", "Солод"), full.tea.gongfuNotes)
        assertEquals(100.0, full.left, 0.0)
        assertEquals(5.0, full.grams!!, 0.0)
        assertEquals(1, repository.teas.first().size)
    }

    @Test
    fun editKeepsHistoryAndDropsOnlyStaleTweaks() = runBlocking {
        val id = save(form())
        repository.setGrams(id, 6.0)
        val before = repository.tea(id)!!
        assertEquals(6.0, before.grams!!, 0.0)
        now += 1000
        save(FormState.edit(before) { "$it" }.with(Field.Name, "Дянь Хун «Золотой»"), id)
        val renamed = repository.tea(id)!!
        assertEquals("Дянь Хун «Золотой»", renamed.tea.name)
        assertEquals(before.tea.createdAt, renamed.tea.createdAt)
        assertEquals("имя сменили, граммы свои", 6.0, renamed.grams!!, 0.0)
        save(FormState.edit(renamed) { "$it" }.with(Field.GongfuRatio, "4"), id)
        assertEquals("рецепт сменили, поправка ушла", 4.0, repository.tea(id)!!.grams!!, 0.0)
        assertEquals("пачка не удвоилась", 1, repository.tea(id)!!.packs.size)
    }

    @Test
    fun fastTapsAreAllCounted() = runBlocking {
        val id = save(form())
        repeat(5) { repository.stepVolume(id, 1) }
        repeat(2) { repository.stepGrams(id, 1) }
        val full = repository.tea(id)!!
        assertEquals(150, full.tea.volume)
        assertEquals(8.5, full.grams!!, 0.0)
        val gone = repository.resetTweaks(id)
        assertEquals(7.5, repository.tea(id)!!.grams!!, 0.0)
        repository.restoreTweaks(gone)
        assertEquals(8.5, repository.tea(id)!!.grams!!, 0.0)
    }

    @Test
    fun resetTouchesOnlyTheCurrentVessel() = runBlocking {
        val id = save(form())
        repository.setGrams(id, 7.0)
        repository.setVessel(id, Vessel.Western)
        repository.setGrams(id, 6.0)
        repository.resetTweaks(id)
        assertEquals(listOf(Tweak.GRAMS), repository.tea(id)!!.tweaks.map { it.step })
        assertEquals(Vessel.Gaiwan, repository.tea(id)!!.tweaks.single().vessel)
    }

    @Test
    fun newPackReplacesEmptyOnesAndBringsTheTeaBack() = runBlocking {
        val id = save(form())
        repository.addPack(id, Pack(grams = 50.0, currency = "€"))
        assertEquals(150.0, repository.tea(id)!!.left, 0.0)
        save(FormState.edit(repository.tea(id)!!) { "$it" }.with(Field.Left, "0"), id)
        assertEquals(0.0, repository.tea(id)!!.left, 0.0)
        repository.setStatus(id, TeaStatus.Archive)
        repository.addPack(id, Pack(grams = 25.0, currency = "€"))
        val full = repository.tea(id)!!
        assertEquals(listOf(25.0), full.packs.map { it.grams })
        assertEquals(TeaStatus.Shelf, full.tea.status)
    }

    @Test
    fun deletedTeaLeavesTheShelfButNotTheDatabase() = runBlocking {
        val id = save(form())
        repository.setStatus(id, TeaStatus.Gone)
        assertTrue(repository.teas.first().isEmpty())
        assertNotNull("дневнику ещё нужно имя", repository.tea(id))
    }

    @Test
    fun draftsWaitAndLeaveAfterSaving() = runBlocking {
        val first = form("Первый")
        repository.saveDraft(null, first.toJson())
        now += 1
        repository.saveDraft(null, form("Второй").toJson())
        assertEquals(2, repository.drafts.first().size)
        val draft = repository.drafts.first().last()
        repository.saveDraft(draft.id, first.with(Field.Region, "Юньнань").toJson())
        assertEquals("тот же черновик, а не третий", 2, repository.drafts.first().size)
        save(FormState.fromJson(repository.draft(draft.id)!!.form)!!, draft = draft.id)
        assertNull(repository.draft(draft.id))
        assertEquals(1, repository.drafts.first().size)
    }

    @Test
    fun sortIsRemembered() = runBlocking {
        assertEquals(SortOrder.Recent, repository.sort.first())
        repository.setSort(SortOrder.Rating)
        assertEquals(SortOrder.Rating, repository.sort.first())
    }

    @Test
    fun brokenPhotoIsRefusedAndForgottenOnesAreCleaned() = runBlocking {
        val text = File(context.cacheDir, "text.jpg").apply { writeText("это не картинка") }
        assertNull(repository.photos.import(Uri.fromFile(text)))
        val picture = File(context.cacheDir, "big.png")
        picture.outputStream().use { Bitmap.createBitmap(3200, 2000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val used = repository.photos.import(Uri.fromFile(picture))!!
        val lost = repository.photos.import(Uri.fromFile(picture))!!
        val drafted = repository.photos.import(Uri.fromFile(picture))!!
        save(form().copy(photo = used))
        repository.saveDraft(null, form().copy(photo = drafted).toJson())
        now = System.currentTimeMillis()
        repository.cleanPhotos()
        assertTrue("свежее фото не трогаем", repository.photos.file(lost).exists())
        now += 2 * 24 * 60 * 60 * 1000L
        repository.cleanPhotos()
        assertTrue(repository.photos.file(used).exists())
        assertTrue(repository.photos.file(drafted).exists())
        assertFalse(repository.photos.file(lost).exists())
    }

    private fun brew(teaId: Long, rating: Int = 0, grams: Double = 5.0) =
        Brew(teaId = teaId, at = now, vessel = Vessel.Gaiwan, volume = 100, grams = grams, seconds = listOf(10, 0, 15), rating = rating)

    @Test
    fun brewGoesToTheDiaryAndTakesGrams() = runBlocking {
        val id = save(form())
        repository.saveBrewSession("{}")
        val after = repository.recordBrew(brew(id, rating = 4))!!
        assertEquals(95.0, after.left, 0.0)
        assertEquals(now, after.tea.lastBrewAt)
        assertEquals(1 to 4, after.tea.ratingCount to after.tea.ratingSum)
        assertNull("начатое чаепитие больше не ждёт", repository.brewSession())
        val entry = repository.diary.first().single()
        assertEquals(listOf(10, 0, 15), entry.brew.seconds)
        assertEquals("Дянь Хун", entry.tea.name)
        repository.recordBrew(brew(id, grams = 0.0))
        assertEquals("вес не указан, остаток прежний", 95.0, repository.tea(id)!!.left, 0.0)
        repository.recordBrew(brew(id, grams = 200.0))
        assertEquals("больше, чем есть, не спишется", 0.0, repository.tea(id)!!.left, 0.0)
        assertNull("чая нет, писать некуда", repository.recordBrew(brew(999)))
    }

    @Test
    fun ratingCanComeLaterAndChange() = runBlocking {
        val id = save(form())
        repository.recordBrew(brew(id))
        assertEquals(0, repository.tea(id)!!.tea.ratingCount)
        val entry = repository.diary.first().single().brew.id
        val old = repository.rateBrew(entry, 5, " Мёд ")!!
        assertEquals(0, old.rating)
        assertEquals("Мёд", repository.brew(entry)!!.note)
        repository.rateBrew(entry, 3, "Мёд")
        repository.tea(id)!!.tea.let { assertEquals(1 to 3, it.ratingCount to it.ratingSum) }
        repository.rateBrew(entry, old.rating, old.note)
        repository.tea(id)!!.tea.let { assertEquals("отмена вернула всё", 0 to 0, it.ratingCount to it.ratingSum) }
    }

    @Test
    fun ownTimeIsRememberedPerVessel() = runBlocking {
        val id = save(form())
        val old = repository.tweakSeconds(id, Vessel.Gaiwan, Tweak.brew(2), 20)!!
        assertNull(old.value)
        assertEquals(20, repository.tea(id)!!.seconds(Tweak.brew(2)))
        assertNull("то же время второй раз не новость", repository.tweakSeconds(id, Vessel.Gaiwan, Tweak.brew(2), 20))
        assertNull("такого пролива в рецепте нет", repository.tweakSeconds(id, Vessel.Gaiwan, Tweak.brew(15), 20))
        assertEquals(20.0, repository.tweakSeconds(id, Vessel.Gaiwan, Tweak.brew(2), 15)!!.value!!, 0.0)
        assertTrue("совпало с рецептом, хранить нечего", repository.tea(id)!!.tweaks.isEmpty())
        repository.tweakSeconds(id, Vessel.Western, Tweak.brew(0), 200)
        assertEquals("гайвань о чайнике не знает", 10, repository.tea(id)!!.seconds(Tweak.brew(0)))
        repository.restoreTweak(id, Vessel.Western, Tweak.brew(0), null)
        assertTrue(repository.tea(id)!!.tweaks.isEmpty())
    }

    @Test
    fun standFillsTheShelf() = runBlocking {
        repository.replaceAll(Samples.many(now), emptyList())
        assertEquals(15, repository.teas.first().size)
        repository.replaceAll(emptyList(), emptyList())
        assertEquals(0, repository.teas.first().size)
        repository.replaceAll(Samples.teas(now), Samples.brews(now))
        assertEquals(listOf("Шу «Мэнхай»", "Лун Цзин", "Те Гуань Инь", "Да Хун Пао"), repository.diary.first().map { it.tea.name }.take(4))
        assertEquals(Samples.brews(now).size, repository.toad.first())
        repository.replaceAll(emptyList(), emptyList())
        assertEquals("на пустой полке жаба новая", 0, repository.toad.first())
    }

    @Test
    fun deletedBrewGivesBackGramsRatingAndToad() = runBlocking {
        val id = save(form())
        val first = now
        repository.recordBrew(brew(id, rating = 4))
        now += 1000
        repository.recordBrew(brew(id, rating = 2))
        val last = repository.diary.first().first().brew
        val deleted = repository.deleteBrew(last.id)!!
        assertEquals(5.0, deleted.returned, 0.0)
        repository.tea(id)!!.let {
            assertEquals(95.0, it.left, 0.0)
            assertEquals(1 to 4, it.tea.ratingCount to it.tea.ratingSum)
            assertEquals("пили последний раз тогда", first, it.tea.lastBrewAt)
        }
        assertEquals(1, repository.toad.first())
        assertNull("второй раз удалять нечего", repository.deleteBrew(last.id))

        repository.restoreBrew(deleted)
        repository.restoreBrew(deleted)
        repository.tea(id)!!.let {
            assertEquals(90.0, it.left, 0.0)
            assertEquals(2 to 6, it.tea.ratingCount to it.tea.ratingSum)
            assertEquals(now, it.tea.lastBrewAt)
        }
        assertEquals(2, repository.toad.first())
        assertEquals("та же запись, а не копия", last, repository.brew(last.id))

        repository.diary.first().forEach { repository.deleteBrew(it.brew.id) }
        repository.tea(id)!!.let {
            assertEquals(100.0, it.left, 0.0)
            assertEquals(0 to 0, it.tea.ratingCount to it.tea.ratingSum)
            assertNull("записей нет: чай снова новый", it.tea.lastBrewAt)
        }
        assertEquals(0, repository.toad.first())
    }

    @Test
    fun deletionReturnsOnlyWhatWasTaken() = runBlocking {
        val id = save(form())
        save(FormState.edit(repository.tea(id)!!) { "$it" }.with(Field.Left, "3"), id)
        repository.recordBrew(brew(id))
        val entry = repository.diary.first().single().brew
        assertEquals("в дневнике вся заварка, из остатка только то, что было", 5.0 to 3.0, entry.grams to entry.taken)
        assertEquals(3.0, repository.deleteBrew(entry.id)!!.returned, 0.0)
        assertEquals(3.0, repository.tea(id)!!.left, 0.0)
    }

    @Test
    fun undoPutsThePacksBackAsTheyWere() = runBlocking {
        val id = save(form())
        save(FormState.edit(repository.tea(id)!!) { "$it" }.with(Field.Left, "3"), id)
        repository.addPack(id, Pack(grams = 50.0, currency = "€"))
        repository.recordBrew(brew(id))
        assertEquals("старая пачка кончилась и ушла", listOf(48.0), repository.tea(id)!!.packs.map { it.left })
        val entry = repository.diary.first().single().brew.id
        val deleted = repository.deleteBrew(entry)!!
        repository.tea(id)!!.packs.single().let { assertEquals("в пачке больше, чем было на упаковке", 53.0 to 53.0, it.left to it.grams) }
        repository.restoreBrew(deleted)
        repository.tea(id)!!.packs.single().let { assertEquals(48.0 to 50.0, it.left to it.grams) }

        // Между удалением и отменой купили ещё: списывается заново
        val again = repository.deleteBrew(entry)!!
        repository.addPack(id, Pack(grams = 10.0, currency = "€"))
        repository.restoreBrew(again)
        assertEquals(58.0, repository.tea(id)!!.left, 0.0)
    }

    @Test
    fun newTeaTakesTheChosenVesselAndItsVolume() = runBlocking {
        val shown = form().with(Field.BestVessel, "Исинский чайник")
        assertEquals("советуют исинский", Vessel.Yixing, shown.shownVessel)
        val first = repository.tea(save(shown.withVessel(Vessel.Gaiwan).withVolume(150)))!!
        assertEquals(Vessel.Gaiwan to 150, first.tea.vessel to first.tea.volume)
        assertEquals("граммы считаются от объёма", 7.5, first.grams!!, 0.0)
        assertEquals("следующий чай начнёт с привычного", mapOf(Vessel.Gaiwan to 150), repository.usualVolumes())

        // Посуда без времени проливов не годится, даже если её выбрали раньше
        val western = form().withVessel(Vessel.Gaiwan).with(Field.Gongfu, "")
        assertEquals(listOf(Vessel.Western), western.vessels)
        assertEquals(Vessel.Western, repository.tea(save(western))!!.tea.vessel)

        val back = FormState.fromJson(shown.withVolume(90).toJson())!!
        assertEquals(Vessel.Yixing to 90, back.shownVessel to back.volume)
    }

    private suspend fun dish(name: String, kind: VesselKind, volume: Int, gongfu: Boolean = kind.gongfu) =
        repository.vessel(repository.saveVessel(OwnVessel(name = name, kind = kind, gongfu = gongfu, volume = volume)))!!

    @Test
    fun ownVesselSetsVolumeAndSharesTheMemoryOfItsKind() = runBlocking {
        val id = save(form())
        repository.setGrams(id, 7.0)
        val celadon = dish("Селадон", VesselKind.Gaiwan, 200)
        assertTrue(repository.setOwnVessel(id, celadon.id))
        val inOwn = repository.tea(id)!!
        assertEquals(200, inOwn.tea.volume)
        assertEquals("7 г на 100 мл обычной гайвани это 14 г на 200 мл своей", 14.0, inOwn.grams!!, 0.0)

        // Объём поправили только этому чаю, обычная гайвань помнит свой
        repository.stepVolume(id, 1)
        assertEquals(210, repository.tea(id)!!.tea.volume)
        repository.setVessel(id, Vessel.Gaiwan)
        assertEquals(100, repository.tea(id)!!.tea.volume)
        repository.setOwnVessel(id, celadon.id)
        assertEquals("чай помнит, сколько наливали", 210, repository.tea(id)!!.tea.volume)

        // У самой посуды сменили объём: он важнее прежней поправки
        repository.saveVessel(celadon.copy(volume = 120))
        assertEquals(120, repository.tea(id)!!.tea.volume)

        // Чайник, в котором заваривают гунфу, помнит своё, а не гайвань и не кружку
        val pot = dish("Белый", VesselKind.Porcelain, 100, gongfu = true)
        repository.setOwnVessel(id, pot.id)
        assertEquals(5.0, repository.tea(id)!!.grams!!, 0.0)
        assertTrue(repository.tea(id)!!.tea.isGongfu)
        repository.tweakSeconds(id, pot.memory, Tweak.brew(0), 25)
        assertEquals(25, repository.tea(id)!!.seconds(Tweak.brew(0)))
        assertEquals(10, repository.tea(id)!!.copy(tea = repository.tea(id)!!.tea.inStandard(Vessel.Gaiwan)).seconds(Tweak.brew(0)))
    }

    @Test
    fun ownVesselChangesAndLeavesWithoutBreakingTheTea() = runBlocking {
        val both = save(form("А"))
        val gongfuOnly = save(form("Б").with(Field.Western, ""))
        val mug = dish("Кружка", VesselKind.Mug, 300)
        assertFalse("нет времени по-европейски", repository.setOwnVessel(gongfuOnly, mug.id))
        val pot = dish("Белый", VesselKind.Porcelain, 150, gongfu = true)
        for (id in listOf(both, gongfuOnly)) assertTrue(repository.setOwnVessel(id, pot.id))

        // Теперь в нём заваривают по-европейски: чай без такого времени уходит на обычную посуду
        repository.saveVessel(pot.copy(gongfu = false))
        repository.tea(both)!!.tea.let { assertEquals(Vessel.Western to pot.id, it.vessel to it.ownVessel) }
        repository.tea(gongfuOnly)!!.tea.let { assertEquals(Vessel.Gaiwan to null, it.vessel to it.ownVessel) }

        now += 1000
        repository.recordBrew(Brew(teaId = both, at = now, vessel = Vessel.Western, volume = 150, grams = 1.0, seconds = listOf(60), ownVessel = pot.id))
        repository.deleteVessel(pot.id)
        repository.tea(both)!!.tea.let { assertEquals(Vessel.Western to null, it.vessel to it.ownVessel) }
        assertEquals("дневник помнит имя", "Белый", repository.vessel(repository.diary.first().single().brew.ownVessel!!)!!.name)
        assertFalse("удалённую не выбрать", repository.setOwnVessel(both, pot.id))
        assertEquals("в которой заваривали, та первая", listOf("Белый", "Кружка"), repository.vessels.first().map { it.name })
        assertEquals("обычный объём от своей посуды не меняется", emptyMap<Vessel, Int>(), repository.usualVolumes().filterValues { it == 150 })
    }

    /** Снимки удалённой посуды нужны дневнику: уборка их не трогает. */
    @Test
    fun picturesOfVesselsSurviveTheCleaning() = runBlocking {
        val id = repository.saveVessel(OwnVessel(name = "С", kind = VesselKind.Mug, gongfu = false, volume = 300, shot = "shot.jpg", art = "art.webp"))
        repository.deleteVessel(id)
        // Не через файлы: само приложение при запуске проверки тоже убирает старые снимки из этой папки
        assertEquals(setOf("shot.jpg", "art.webp"), db.dao().photos().toSet())
    }

    @Test
    fun formKnowsOwnVessels() = runBlocking {
        val old = dish("Старая", VesselKind.Gaiwan, 90)
        now += 1000
        val new = dish("Новая", VesselKind.Gaiwan, 130)
        val mug = dish("Кружка", VesselKind.Mug, 350)
        val all = repository.vessels.first()
        val fresh = form().with(Field.BestVessel, "Гайвань").withDishes(all)
        assertEquals("новый чай сразу на своей", new.id to 130, fresh.shownOwn to fresh.volume)
        assertNull("исинского своего нет", form().with(Field.BestVessel, "Исинский чайник").withDishes(all).shownOwn)
        assertNull("выбрали обычную", fresh.withVessel(Vessel.Gaiwan).shownOwn)

        val picked = fresh.withOwn(old).withVolume(95)
        val back = FormState.fromJson(picked.toJson())!!.withDishes(all)
        assertEquals(old.id to 95, back.shownOwn to back.volume)
        val tea = repository.tea(save(back))!!.tea
        assertEquals(old.id to 95, tea.ownVessel to tea.volume)
        assertEquals("обычная гайвань своего не знает", 100, tea.gaiwanVolume)
        assertEquals(old.id to 95, FormState.edit(repository.tea(tea.id)!!) { "$it" }.withDishes(all).let { it.shownOwn to it.volume })

        // Без времени по-европейски кружка в форме не встаёт, а впишут время, и встанет
        val gongfu = form().with(Field.Western, "").withDishes(all).withOwn(mug)
        assertEquals(Vessel.Gaiwan to null, gongfu.shownVessel to gongfu.shownOwn)
        assertEquals(mug.id, gongfu.with(Field.Western, "180").shownOwn)

        // Пока черновик лежал, посуду удалили
        repository.deleteVessel(old.id)
        val later = FormState.fromJson(picked.toJson())!!.withDishes(repository.vessels.first())
        assertEquals(Vessel.Gaiwan to null, later.shownVessel to later.shownOwn)
    }

    @Test
    fun shopPageStaysWithThePack() = runBlocking {
        assertNotNull(form().with(Field.Link, "лавка").checkedAll().errors[Field.Link])
        val id = save(form().with(Field.Shop, "Лавка").with(Field.Link, "lavka.example/a").checkedAll())
        assertEquals("https://lavka.example/a", repository.tea(id)!!.shopLink)
        assertEquals("Лавка", repository.shopAt("lavka.example"))
        repository.addPack(id, Pack(grams = 50.0, currency = "€"))
        assertEquals("у новой пачки страницы нет, помним прежнюю", "https://lavka.example/a", repository.tea(id)!!.shopLink)
        repository.addPack(id, Pack(grams = 50.0, currency = "€", link = "https://new.example/b"))
        assertEquals("https://new.example/b", repository.tea(id)!!.shopLink)
        assertEquals("https://new.example/b", FormState.edit(repository.tea(id)!!) { "$it" }[Field.Link])
        val shared = save(form("По ссылке").copy(sources = listOf("https://page.example/c")))
        assertEquals("карточку заполняли по странице", "https://page.example/c", repository.tea(shared)!!.shopLink)
        assertNull(repository.tea(save(form("Без ссылки")))!!.shopLink)
    }

    @Test
    fun openedPackIsNotCountedAsFull() = runBlocking {
        val opened = repository.tea(save(form().with(Field.Left, "35")))!!
        assertEquals(100.0 to 35.0, opened.packTotal to opened.left)
        assertEquals("пусто значит целая", 100.0, repository.tea(save(form("Б")))!!.left, 0.0)
        assertEquals("пачка кончилась", 0.0, repository.tea(save(form("В").with(Field.Left, "0")))!!.left, 0.0)
        val weighed = repository.tea(save(form("Г").with(Field.PackGrams, "").with(Field.Left, "40")))!!
        assertEquals("известен только остаток", 40.0 to 40.0, weighed.packTotal to weighed.left)
        assertNotNull(form().with(Field.Left, "120").checkedAll().errors[Field.Left])
        assertNull("вес исправили, ошибка ушла", form().with(Field.Left, "120").checked(Field.Left).with(Field.PackGrams, "200").checked(Field.PackGrams).errors[Field.Left])
        assertNull("у готового чая остаток бывает больше последней пачки", FormState.edit(opened) { "$it" }.with(Field.Left, "120").checkedAll().errors[Field.Left])
    }

    @Test
    fun sellersAreRemembered() = runBlocking {
        save(form("А").with(Field.Shop, "Moychay"))
        save(form("Б").with(Field.Shop, "Чайная лавка").copy(sources = listOf("https://www.lavka.example/a")))
        save(form("В").with(Field.Shop, "moychay "))
        assertEquals(listOf("moychay", "Чайная лавка"), repository.shops.first())
        assertEquals("Чайная лавка", repository.shopAt("lavka.example"))
        assertNull(repository.shopAt("other.example"))

        val all = listOf("Moychay", "Чайная лавка", "Чай 108", "Yunnan", "What-Cha")
        assertEquals("пусто: последние четыре", all.take(4), suggestions(all, ""))
        assertEquals(listOf("Чайная лавка", "Чай 108"), suggestions(all, "чай"))
        assertEquals("вписано целиком", emptyList<String>(), suggestions(all, "чай 108"))
    }
}
