package com.mtgreader.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextRegionExtractorTest {
    private val extractor = TextRegionExtractor(NameIndex(listOf("Lightning Bolt", "Shock", "Llanowar Elves")))

    private fun line(text: String, top: Int) = OcrLine(text, 200, top, 800, top + 40)

    @Test fun picksTopmostMatchingLineAndReadsOldStyleInfo() {
        val d = extractor.extract(
            listOf(
                line("Lightning Bolt", 100),
                line("Instant", 600),
                line("Lightning Bolt deals 3 damage to any target.", 700),
                line("117/249 C", 1400),
                line("M10 • EN Christopher Moeller", 1440),
            ),
            1080, 1920,
        )!!
        assertEquals("Lightning Bolt", d.name)
        assertEquals("m10", d.setCode)
        assertEquals("117", d.collectorNumber)
    }

    @Test fun readsNewStyleCollectorNumber() {
        val d = extractor.extract(
            listOf(line("Llanowar Elves", 80), line("C 0234", 1400), line("DMU • EN", 1440)),
            1080, 1920,
        )!!
        assertEquals("dmu", d.setCode)
        assertEquals("234", d.collectorNumber)
    }

    @Test fun noTitleNoDetection() {
        assertNull(extractor.extract(listOf(line("Creature — Elf Druid", 600)), 1080, 1920))
    }

    @Test fun ignoresEdgeText() {
        val edge = OcrLine("Shock", 0, 50, 30, 80)
        assertNull(extractor.extract(listOf(edge), 1080, 1920))
    }
}
