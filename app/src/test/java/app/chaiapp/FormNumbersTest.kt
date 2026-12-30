package app.chaiapp

import app.chaiapp.core.tea.TeaType
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.form.infusions
import app.chaiapp.feature.form.next
import app.chaiapp.feature.form.rule
import app.chaiapp.feature.form.stepped
import app.chaiapp.feature.form.steppedInfusion
import app.chaiapp.feature.form.taste
import app.chaiapp.feature.form.withFewerInfusions
import app.chaiapp.feature.form.withInfusion
import app.chaiapp.feature.form.withMoreInfusions
import app.chaiapp.feature.form.withNumber
import app.chaiapp.feature.form.withTaste
import org.junit.Assert.assertEquals
import org.junit.Test

/** Овалы формы: шаги, пределы, проливы. */
class FormNumbersTest {
    private val format = { value: Double -> if (value % 1.0 == 0.0) value.toInt().toString() else value.toString().replace('.', ',') }
    private fun form(vararg values: Pair<Field, String>) = values.fold(FormState(type = TeaType.Red)) { form, (field, text) -> form.with(field, text) }

    @Test
    fun stepGoesToTheNextRoundNumberAndStopsAtTheEdge() {
        val temp = Field.TempMin.rule
        assertEquals(90.0, temp.next(88.0, 1), 0.0)
        assertEquals(85.0, temp.next(88.0, -1), 0.0)
        assertEquals(95.0, temp.next(90.0, 1), 0.0)
        assertEquals(100.0, temp.next(100.0, 1), 0.0)
        assertEquals(40.0, temp.next(40.0, -1), 0.0)
        // Десятые доли не копят ошибку
        assertEquals(0.9, Field.WesternRatio.rule.next(0.8, 1), 0.0)
        assertEquals(6.5, Field.GongfuRatio.rule.next(6.0, 1), 0.0)
    }

    @Test
    fun temperaturesPushEachOther() {
        val up = form(Field.TempMin to "90", Field.TempMax to "95").withNumber(Field.TempMin, 100.0, format)
        assertEquals("100", up[Field.TempMax])
        val down = form(Field.TempMin to "90", Field.TempMax to "95").withNumber(Field.TempMax, 80.0, format)
        assertEquals("80", down[Field.TempMin])
        assertEquals("предел", "100", form().withNumber(Field.TempMax, 900.0, format)[Field.TempMax])
    }

    @Test
    fun emptyNumberStartsFromTheUsualOne() {
        val empty = form(Field.GongfuRatio to "").stepped(Field.GongfuRatio, 1, format)
        assertEquals(format(TeaType.Red.scheme.gongfuRatio), empty[Field.GongfuRatio])
    }

    @Test
    fun infusionsGrowShrinkAndKeepTheirLimits() {
        val start = form(Field.Gongfu to "10, 15, 25")
        assertEquals(listOf(10, 20, 25), start.steppedInfusion(Field.Gongfu, 1, 1).infusions(Field.Gongfu))
        assertEquals("шаг как у прошлого", listOf(10, 15, 25, 35), start.withMoreInfusions(Field.Gongfu).infusions(Field.Gongfu))
        assertEquals(listOf(10, 15), start.withFewerInfusions(Field.Gongfu).infusions(Field.Gongfu))
        assertEquals(listOf(3, 15, 25), start.withInfusion(Field.Gongfu, 0, 1).infusions(Field.Gongfu))
        assertEquals("такого пролива нет", start, start.withInfusion(Field.Gongfu, 7, 20))
        val full = (1..60).fold(start) { form, _ -> form.withMoreInfusions(Field.Gongfu) }
        assertEquals(FormState.MAX_INFUSIONS, full.infusions(Field.Gongfu).size)
        assertEquals("после пустого обычное для типа", TeaType.Red.scheme.gongfu, form(Field.Gongfu to "").withMoreInfusions(Field.Gongfu).infusions(Field.Gongfu))
    }

    @Test
    fun tasteStaysAtItsInfusion() {
        val third = form().withTaste(2, "какао")
        assertEquals(listOf("", "", "какао", ""), (0..3).map(third::taste))
        assertEquals("", third.withTaste(2, "")[Field.GongfuNotes])
        assertEquals("одна строка", "мёд и липа", form().withTaste(0, "мёд\nи липа").taste(0))
    }
}
