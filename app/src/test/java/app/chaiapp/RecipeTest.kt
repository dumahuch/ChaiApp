package app.chaiapp

import app.chaiapp.core.data.Draft
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.CakeStock
import app.chaiapp.core.tea.JarLevel
import app.chaiapp.core.tea.TeaGroup
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.activeTweaks
import app.chaiapp.core.tea.bestVessel
import app.chaiapp.core.tea.brewsLeft
import app.chaiapp.core.tea.cakeStock
import app.chaiapp.core.tea.consume
import app.chaiapp.core.tea.editLastPack
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.gramsTweak
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.isLow
import app.chaiapp.core.tea.jarLevel
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.parseNumber
import app.chaiapp.core.tea.parseSeconds
import app.chaiapp.core.tea.recipeGrams
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.survivingTweaks
import app.chaiapp.core.tea.vesselsFor
import app.chaiapp.core.tea.withVolume
import app.chaiapp.core.ui.daysSince
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.form.Missing
import app.chaiapp.feature.home.ShelfFilter
import app.chaiapp.feature.home.buildShelf
import app.chaiapp.feature.stand.Samples
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Граммы, остаток, поправки, форма и полка. */
@RunWith(RobolectricTestRunner::class)
class RecipeTest {
    private val now = 1_798_000_000_000
    private val ru = Locale.forLanguageTag("ru")
    private val teas = Samples.teas(now)
    private val shu = teas[0]
    private val format = { value: Double -> numberText(value, ru) }

    private fun TeaFull.tweak(value: Double) = copy(tweaks = listOfNotNull(gramsTweak(value)))

    @Test
    fun gramsFollowTheVolume() {
        assertEquals(6.0, shu.grams!!, 0.0)
        val tuned = shu.tweak(7.0)
        assertEquals(7.0, tuned.grams!!, 0.0)
        // Поправка это 7 г на 100 мл: посуда вдвое больше, чая вдвое больше
        assertEquals(14.0, tuned.copy(tea = tuned.tea.withVolume(200)).grams!!, 0.0)
        assertEquals("рецепт не изменился", 6.0, tuned.tea.recipeGrams!!, 0.0)
    }

    @Test
    fun tweakEqualToTheRecipeIsNotStored() {
        assertNull(shu.gramsTweak(6.0))
        assertEquals(50.0, shu.tweak(900.0).grams!!, 0.0)
        assertEquals(0.5, shu.tweak(0.0).grams!!, 0.0)
    }

    @Test
    fun tweaksBelongToOneVessel() {
        val tuned = shu.copy(tweaks = listOf(Tweak(1, Vessel.Gaiwan, Tweak.brew(2), 25.0), Tweak(1, Vessel.Western, Tweak.GRAMS, 2.0)))
        assertEquals(25, tuned.seconds("b2"))
        assertEquals(1, tuned.activeTweaks.size)
        val western = tuned.copy(tea = tuned.tea.copy(vessel = Vessel.Western))
        assertEquals(listOf(120, 150), western.tea.infusions)
        assertEquals(8.0, western.grams!!, 0.0)
    }

    @Test
    fun editingTheRecipeDropsOnlyItsOwnTweak() {
        val tweaks = listOf(
            Tweak(1, Vessel.Gaiwan, Tweak.GRAMS, 7.0), Tweak(1, Vessel.Gaiwan, "b0", 12.0),
            Tweak(1, Vessel.Gaiwan, "b1", 12.0), Tweak(1, Vessel.Western, "b0", 100.0),
        )
        val edited = shu.tea.copy(gongfu = listOf(15) + shu.tea.gongfu.drop(1))
        assertEquals(listOf(Tweak.GRAMS, "b1", "b0"), survivingTweaks(tweaks, shu.tea, edited).map { it.step })
        assertTrue(survivingTweaks(tweaks, shu.tea, shu.tea.copy(gongfu = emptyList())).all { it.vessel == Vessel.Western })
    }

    @Test
    fun vesselComesFromTheDescription() {
        assertEquals(Vessel.Yixing, bestVessel("Исинский чайник", vesselsFor(shu.tea)))
        assertEquals(Vessel.Western, bestVessel("стеклянный стакан", vesselsFor(shu.tea)))
        val western = shu.tea.copy(gongfu = emptyList())
        assertEquals(listOf(Vessel.Western), vesselsFor(western))
        assertEquals("способа для гайвани нет", Vessel.Western, bestVessel("гайвань", vesselsFor(western)))
    }

    @Test
    fun oldPackGoesFirst() {
        val packs = teas[2].packs
        assertEquals(listOf(1.0, 50.0), consume(packs, 5.0).map { it.left })
        assertEquals("пустая пачка ушла", listOf(49.0), consume(packs, 7.0).map { it.left })
        assertEquals("последняя остаётся и пустой", listOf(0.0), consume(packs, 500.0).map { it.left })
    }

    @Test
    fun lowStockStartsBelowFiveBrews() {
        fun withLeft(grams: Double) = shu.copy(packs = listOf(Pack(grams = 100.0, left = grams)))
        assertEquals(5, withLeft(30.0).brewsLeft)
        assertFalse(withLeft(30.0).isLow)
        assertTrue(withLeft(29.5).isLow)
        assertTrue(withLeft(0.0).isLow)
        assertFalse("пачку не вписали, пугать нечем", shu.copy(packs = emptyList()).isLow)
        val noRatio = shu.copy(tea = shu.tea.copy(gongfuRatio = null))
        assertNull(noRatio.grams)
        assertFalse(noRatio.isLow)
    }

    @Test
    fun packEditsKeepTheRest() {
        val used = listOf(Pack(grams = 100.0, left = 62.0))
        assertEquals("вес поправили, остаток на месте", 62.0, editLastPack(used, 150.0, 62.0).single().left, 0.0)
        assertEquals("нетронутая пачка полна и после правки веса", 50.0, editLastPack(listOf(Pack(grams = 100.0, left = 100.0)), 50.0, 100.0).single().left, 0.0)
        assertEquals(40.0, editLastPack(used, 100.0, 40.0).single().left, 0.0)
        val more = editLastPack(used, 100.0, 130.0).single()
        assertEquals(130.0, more.left, 0.0)
        assertEquals("в пачке не бывает больше, чем в ней было", 130.0, more.grams, 0.0)
        assertEquals("вес вписали впервые", 100.0, editLastPack(listOf(Pack(price = 5.0)), 100.0, null).single().left, 0.0)
    }

    @Test
    fun numbersAreReadStrictly() {
        assertEquals(0.9, parseNumber(" 0,9 ")!!, 0.0)
        listOf("", "1,2,3", "-5", "5г", "1e5", ".5").forEach { assertNull(it, parseNumber(it)) }
        assertEquals(listOf(10, 15, 20), parseSeconds("10, 15; 20"))
        assertNull("промежутки запрещены", parseSeconds("10-15, 20"))
        assertNull(parseSeconds("99999999999"))
    }

    @Test
    fun typeFillsTheFormAndOwnTimeStays() {
        val red = FormState().withType(TeaType.Red, format)
        assertEquals("10, 10, 15, 20, 30, 40, 60", red[Field.Gongfu])
        assertEquals("0,9", red[Field.WesternRatio])
        assertEquals("сменили тип, сменилась и схема", "75", red.withType(TeaType.Green, format)[Field.TempMin])
        assertEquals(0, red.withType(TeaType.Green, format).rinses)
        val own = red.with(Field.Gongfu, "12, 14").withType(TeaType.Green, format)
        assertEquals("12, 14", own[Field.Gongfu])
        assertEquals("90", own[Field.TempMin])
    }

    @Test
    fun typeKeepsWhatWasTypedByHand() {
        val own = FormState().with(Field.TempMin, "80").withType(TeaType.Red, format)
        assertEquals("80", own[Field.TempMin])
        assertEquals("95", own[Field.TempMax])
        assertEquals("10, 10, 15, 20, 30, 40, 60", own[Field.Gongfu])
        assertFalse("есть своё число, пометки про средние нет", own.fromScheme)
        val other = own.withType(TeaType.Green, format)
        assertEquals("80", other[Field.TempMin])
        assertEquals("остальное от нового типа", TeaType.Green.scheme.gongfu.joinToString(", "), other[Field.Gongfu])
        assertEquals("стёрто своё: снова средняя", "75", other.with(Field.TempMin, "").withType(TeaType.Green, format)[Field.TempMin])

        val rinsed = FormState().withRinses(2).withType(TeaType.Green, format)
        assertEquals(2, rinsed.rinses)
        assertEquals("5", rinsed[Field.RinseSec])
        assertTrue("промывки не делают числа своими", rinsed.fromScheme)

        val crossed = FormState().with(Field.TempMin, "98").withType(TeaType.Green, format)
        assertTrue("своя нижняя выше средней верхней", Field.TempMin in crossed.errors)
    }

    @Test
    fun draftRemembersWhatWasTyped() {
        val form = FormState().with(Field.TempMin, "80").withRinses(2).withType(TeaType.Red, format)
        assertEquals(form, FormState.fromJson(form.toJson()))
        val old = org.json.JSONObject(form.toJson()).apply { remove("own"); remove("ownRinses") }
        assertEquals("80", FormState.fromJson(old.toString())!!.withType(TeaType.Green, format)[Field.TempMin])
    }

    @Test
    fun formSaysWhatIsMissingOrWrong() {
        assertEquals(listOf(Missing.Name, Missing.Type, Missing.Infusions), FormState().missing)
        val good = FormState().with(Field.Name, "Дянь Хун").withType(TeaType.Red, format)
        assertTrue(good.checkedAll().canSave)
        mapOf(
            Field.Gongfu to "10, 9000", Field.Western to "10", Field.TempMin to "39", Field.TempMax to "80", Field.RinseSec to "0",
            Field.GongfuRatio to "50", Field.PackGrams to "0", Field.Price to "дорого",
        ).forEach { (field, text) -> assertTrue("$field", good.with(field, text).checkedAll().errors.containsKey(field)) }
        assertTrue("спрятанная промывка не держит кнопку", good.with(Field.RinseSec, "999").checked(Field.RinseSec).withRinses(0).checkedAll().canSave)
        val swapped = good.with(Field.TempMin, "99").checked(Field.TempMin)
        assertEquals("поправили одну границу, ушла ошибка с обеих", 0, swapped.with(Field.TempMin, "90").checked(Field.TempMin).errors.size)
    }

    @Test
    fun editAndSaveChangesNothing() {
        teas.forEach { full ->
            val form = FormState.edit(full, format)
            assertEquals(full.tea, form.toTea(full, now))
            assertEquals(full.packs, form.toPacks(full.packs, "$"))
        }
    }

    @Test
    fun draftSurvivesTheTrip() {
        val form = FormState(photo = "a.jpg").with(Field.Name, "Чай «с кавычками» \"и\" переносом").with(Field.GongfuNotes, "Земля\n\nКакао").withType(TeaType.Shu, format)
        assertEquals(form, FormState.fromJson(form.toJson()))
        assertNull(FormState.fromJson("не json"))
        assertNull(FormState.fromJson("{}"))
    }

    @Test
    fun shelfFiltersSortsAndFinds() {
        fun shelf(all: List<TeaFull>, sort: SortOrder = SortOrder.Recent, filter: ShelfFilter = ShelfFilter.All, query: String = "") =
            buildShelf(all, listOf(Draft(1, now, FormState().toJson()), Draft(2, now, "битый")), sort, filter, query, ru) { it.name }
        assertEquals("Шу «Мэнхай»", shelf(teas).teas.first().tea.name)
        assertEquals("Да Хун Пао", shelf(teas, SortOrder.Rating).teas.first().tea.name)
        assertEquals("Бай Му Дань", shelf(teas, SortOrder.Name).teas.first().tea.name)
        assertEquals("обжаренный тоже улун", 2, shelf(teas, filter = ShelfFilter.Group(TeaGroup.Oolong)).teas.size)
        assertEquals(1, shelf(teas, filter = ShelfFilter.Archive).teas.size)
        assertEquals("такого типа нет, показываем всё", ShelfFilter.All, shelf(teas, filter = ShelfFilter.Group(TeaGroup.Herbal)).filter)
        assertEquals("чаёв мало, поиска нет", 7, shelf(teas, query = "шу").teas.size)
        val many = Samples.many(now)
        assertEquals("поиск видит и архив", listOf(TeaStatus.Archive), shelf(many, query = "алишань").teas.map { it.tea.status })
        assertEquals("битый черновик не роняет полку и не пропадает", listOf(false, true), shelf(teas).drafts.map { it.broken })
        assertNotNull(shelf(emptyList()).recent)
    }

    @Test
    fun yesterdayIsACalendarDay() {
        val zone = ZoneId.of("Europe/Berlin")
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(1, daysSince(at(22, 23), at(23, 1), zone))
        assertEquals(0, daysSince(at(23, 1), at(23, 23), zone))
    }

    @Test
    fun jarHasFourLevels() {
        val levels = listOf(1.0, 0.71, 0.7, 0.3, 0.29, 0.01, 0.0).map(::jarLevel)
        assertEquals(listOf(JarLevel.Full, JarLevel.Full, JarLevel.Half, JarLevel.Half, JarLevel.Low, JarLevel.Low, JarLevel.Empty), levels)
    }

    @Test
    fun cakeShowsTheOneBeingDrunkAndTheSpare() {
        fun pack(left: Double) = Pack(grams = 100.0, left = left)
        assertEquals(CakeStock(1.0, false), cakeStock(listOf(pack(100.0))))
        assertEquals(CakeStock(0.62, true), cakeStock(listOf(pack(62.0), pack(100.0))))
        assertEquals(CakeStock(0.4, false), cakeStock(listOf(pack(0.0), pack(40.0))))
        assertEquals(null, cakeStock(listOf(pack(0.0))))
    }
}
