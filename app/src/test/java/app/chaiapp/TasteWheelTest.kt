package app.chaiapp

import app.chaiapp.core.ai.CARD_PROMPT_VERSION
import app.chaiapp.core.ai.cardInstruction
import app.chaiapp.core.tea.TasteFamily
import app.chaiapp.core.tea.tasteFamiliesOf
import app.chaiapp.core.tea.tasteFamilyOf
import app.chaiapp.core.tea.tasteVocabulary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteWheelTest {
    @Test
    fun allCanonicalNotesMatchTheirOwnFamily() {
        TasteFamily.entries.forEach { family ->
            assertEquals(6, family.notesRu.size)
            assertEquals(6, family.notesEn.size)
            (family.notesRu + family.notesEn).forEach { note ->
                assertEquals("note=$note", family, tasteFamilyOf(note))
                assertEquals("lower=$note", family, tasteFamilyOf(note.lowercase()))
            }
        }
    }

    @Test
    fun commonSynonymsAndStemsMapCorrectly() {
        assertEquals(TasteFamily.Sweet, tasteFamilyOf("медовый"))
        assertEquals(TasteFamily.Sweet, tasteFamilyOf("honeyed"))
        assertEquals(TasteFamily.Fruity, tasteFamilyOf("сухофрукты"))
        assertEquals(TasteFamily.Fruity, tasteFamilyOf("dried fruit"))
        assertEquals(TasteFamily.Nutty, tasteFamilyOf("тёмный шоколад"))
        assertEquals(TasteFamily.Nutty, tasteFamilyOf("roasted almond"))
        assertEquals(TasteFamily.Floral, tasteFamilyOf("цветочный"))
        assertEquals(TasteFamily.Woody, tasteFamilyOf("землистый"))
        assertEquals(TasteFamily.Smoky, tasteFamilyOf("копчёный"))
        assertEquals(TasteFamily.Spicy, tasteFamilyOf("пряности"))
        assertEquals(TasteFamily.Vegetal, tasteFamilyOf("луговая трава"))
        assertEquals(TasteFamily.Mineral, tasteFamilyOf("минеральный"))
    }

    @Test
    fun unknownWordsStayUnclassifiedWithoutCrashing() {
        assertNull(tasteFamilyOf(""))
        assertNull(tasteFamilyOf("   "))
        assertNull(tasteFamilyOf("неожиданный"))
        assertNull(tasteFamilyOf("customnote"))
        assertEquals(
            setOf(TasteFamily.Sweet, TasteFamily.Nutty),
            tasteFamiliesOf(listOf("Мёд", "какао", "неожиданный", "карамель")),
        )
    }

    @Test
    fun cardPromptIncludesFixedVocabulary() {
        assertTrue(CARD_PROMPT_VERSION >= 7)
        val ruPrompt = cardInstruction("Russian")
        val enPrompt = cardInstruction("English")
        assertTrue(ruPrompt.contains(tasteVocabulary("Russian")))
        assertTrue(enPrompt.contains(tasteVocabulary("English")))
    }
}
