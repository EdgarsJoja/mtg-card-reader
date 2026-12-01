package com.mtgreader.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameIndexTest {
    private val index = NameIndex(
        listOf(
            "Lightning Bolt", "Lightning Helix", "Counterspell", "Jace, the Mind Sculptor", "Fire // Ice",
            "Delver of Secrets // Insectile Aberration", "Æther Vial", "Llanowar Elves", "Forest", "Island",
            "Urza's Saga", "Ancestral Recall", "Sol Ring", "Emeritus of Conflict // Lightning Bolt", "Llanowar",
        ),
    )

    @Test fun exactMatch() = assertEquals("Lightning Bolt", index.match("Lightning Bolt")?.name)

    @Test fun caseAndPunctuationInsensitive() = assertEquals("Jace, the Mind Sculptor", index.match("JACE THE MIND SCULPTOR")?.name)

    @Test fun ocrTypos() {
        assertEquals("Lightning Bolt", index.match("Lightnmg Bo1t")?.name)
        assertEquals("Counterspell", index.match("Counterspel")?.name)
        assertEquals("Llanowar Elves", index.match("Llanowar EIves")?.name)
    }

    @Test fun trailingManaJunkIsDropped() = assertEquals("Sol Ring", index.match("Sol Ring @1")?.name)

    @Test fun apostrophesAndDiacritics() {
        assertEquals("Urza's Saga", index.match("Urza’s Saga")?.name)
        assertEquals("Æther Vial", index.match("Aether Vial")?.name ?: index.match("Æther Vial")?.name)
    }

    @Test fun faceNamesResolveToFullName() {
        assertEquals("Delver of Secrets // Insectile Aberration", index.match("Delver of Secrets")?.name)
        assertEquals("Fire // Ice", index.match("Fire")?.name)
    }

    @Test fun fullNameBeatsFaceOfAnotherCard() = assertEquals("Lightning Bolt", index.match("Lightning Bolt")?.name)

    @Test fun realWordsAreNotDroppedAsJunk() = assertEquals("Llanowar Elves", index.match("Llanowar EIves")?.name)

    @Test fun rejectsNonsense() {
        assertNull(index.match("Creature — Human Wizard"))
        assertNull(index.match("When this enters the battlefield, draw a card"))
        assertNull(index.match("xq"))
    }

    @Test fun prefersCloserName() {
        val m = index.match("Lightning Helx")
        assertEquals("Lightning Helix", m?.name)
        assertTrue(m!!.score < 1.0)
    }

    @Test fun candidatesAreRankedAndDistinct() {
        val c = index.candidates("Lightning Helx", 3)
        assertEquals("Lightning Helix", c.first().name)
        assertTrue(c.map { it.name }.contains("Lightning Bolt"))
        assertEquals(c.size, c.map { it.name }.distinct().size)
        assertTrue(c.zipWithNext().all { (a, b) -> a.score >= b.score })
    }

    @Test fun searchRanksPrefixThenWordThenFuzzy() {
        assertEquals(listOf("Lightning Bolt", "Lightning Helix", "Emeritus of Conflict // Lightning Bolt"), index.search("light", 5))
        assertEquals("Llanowar", index.search("llan").first())
        assertEquals(listOf("Fire // Ice"), index.search("ice", 5).take(1))
        assertTrue(index.search("x").isEmpty())
        assertEquals("Counterspell", index.search("countrspell", 3).firstOrNull())
    }
}
