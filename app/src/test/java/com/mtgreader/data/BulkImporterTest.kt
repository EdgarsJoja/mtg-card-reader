package com.mtgreader.data

import com.mtgreader.data.db.CardEntity
import com.mtgreader.data.scryfall.BulkImporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class BulkImporterTest {
    @Test fun importsOnlyScannableEnglishPaperCards() = runBlocking {
        val stream = javaClass.classLoader!!.getResourceAsStream("bulk_sample.json")!!
        val imported = mutableListOf<CardEntity>()
        val count = BulkImporter.import(stream, generation = 7, batchSize = 2) { imported += it }

        assertEquals(3, count)
        assertEquals(listOf("Lightning Bolt", "Delver of Secrets // Insectile Aberration", "Fire // Ice"), imported.map { it.name })
        val bolt = imported[0]
        assertEquals("m10", bolt.setCode)
        assertEquals("146", bolt.collectorNumber)
        assertEquals("R", bolt.colors)
        assertEquals(CardEntity.SOURCE_BULK, bolt.source)
        assertEquals(7, bolt.generation)
        assertEquals("standard:not_legal,modern:legal,vintage:legal", bolt.legalities)
        val delver = imported[1]
        assertEquals("https://img/delver-front-small.jpg", delver.imageSmall)
        assertEquals("{U}", delver.manaCost)
        assertEquals("Creature — Human Wizard // Creature — Human Insect", delver.typeLine)
        assertEquals("{1}{R} // {1}{U}", imported[2].manaCost)
    }
}
