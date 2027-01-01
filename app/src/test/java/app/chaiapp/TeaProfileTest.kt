package app.chaiapp

import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.PROFILE_MIN_BREWS
import app.chaiapp.core.tea.PalateAxis
import app.chaiapp.core.tea.TasteFamily
import app.chaiapp.core.tea.TasteMood
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.buildTeaProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeaProfileTest {
    private fun tea(id: Long, type: TeaType, name: String, taste: List<String>, palate: List<Int> = emptyList()) = Tea(
        id = id, name = name, type = type, createdAt = id, tempMin = 95, tempMax = 100, taste = taste, palate = palate,
    )

    private fun record(id: Long, tea: Tea, rating: Int) = BrewFull(
        Brew(id = id, teaId = tea.id, at = id * 1000, vessel = Vessel.Gaiwan, volume = 100, grams = 5.0, seconds = listOf(10), rating = rating),
        tea,
    )

    @Test
    fun notReadyUntilMinimumRatedBrews() {
        val shu = tea(1, TeaType.Shu, "Мэнхай", listOf("Какао"))
        val brews = listOf(record(1, shu, 5), record(2, shu, 4), record(3, shu, 0))
        val profile = buildTeaProfile(brews, "Russian")
        assertFalse(profile.ready)
        assertEquals(2, profile.ratedBrews)
        assertEquals(PROFILE_MIN_BREWS - 2, profile.remaining)
    }

    @Test
    fun separatesLikedDislikedAndUntried() {
        val shu1 = tea(1, TeaType.Shu, "Мэнхай 7572", listOf("Какао", "Мёд"), palate = listOf(3, 3, 2, 1, 1, 1))
        val shu2 = tea(2, TeaType.Shu, "Гун Тин", listOf("Грецкий орех", "Кора"), palate = listOf(3, 2, 1, 1, 1, 1))
        val smoky = tea(3, TeaType.Red, "Лапсанг", listOf("Дым", "Костёр"), palate = listOf(1, 1, 1, 1, 3, 3))
        val brews = listOf(
            record(1, shu1, 5),
            record(2, shu1, 5),
            record(3, shu2, 4),
            record(4, smoky, 2),
            record(5, smoky, 1),
        )
        val profile = buildTeaProfile(brews, "Russian")
        assertTrue(profile.ready)
        assertTrue(profile.hasPalate)
        assertTrue(PalateAxis.Body in profile.likedAxes)
        assertTrue(PalateAxis.Bitter in profile.dislikedAxes || PalateAxis.Astringent in profile.dislikedAxes)

        val nutty = profile.families.first { it.family == TasteFamily.Nutty }
        assertEquals(TasteMood.Liked, nutty.mood)
        assertEquals(3, nutty.likeBrews)
        assertEquals(0, nutty.dislikeBrews)
        assertEquals(2, nutty.teas.size)

        val smokyStat = profile.families.first { it.family == TasteFamily.Smoky }
        assertEquals(TasteMood.Disliked, smokyStat.mood)
        assertEquals(0, smokyStat.likeBrews)
        assertEquals(2, smokyStat.dislikeBrews)
        assertEquals(1.5, smokyStat.average!!, 0.01)

        val mineral = profile.families.first { it.family == TasteFamily.Mineral }
        assertEquals(TasteMood.Untried, mineral.mood)
        assertNull(mineral.average)

        val shuType = profile.types.first { it.type == TeaType.Shu }
        assertEquals(3, shuType.brews)
        assertEquals(2, shuType.teas.size)
        assertEquals("Мэнхай 7572", shuType.teas.first().name)
    }
}
