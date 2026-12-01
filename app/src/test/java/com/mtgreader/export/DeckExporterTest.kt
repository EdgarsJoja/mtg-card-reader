package com.mtgreader.export

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckExporterTest {
    private fun entry(name: String, qty: Int, board: Board = Board.MAIN, set: String = "m10", num: String = "1") = DeckEntryEntity(
        id = 0, deckId = 1, cardId = "id-$name", board = board, quantity = qty, name = name, setCode = set,
        setName = "Magic 2010", collectorNumber = num, rarity = "common", typeLine = "Instant", manaCost = "{R}",
        cmc = 1.0, colors = "R", imageSmall = null, imageNormal = "https://img/$name", priceUsd = "1.50", addedAt = 0,
    )

    private val entries = listOf(
        entry("Lightning Bolt", 4, num = "146"),
        entry("Jace, the \"Mind\" Sculptor", 1, set = "wwk", num = "31"),
        entry("Pyroblast", 2, Board.SIDE, set = "ice", num = "213"),
    )

    @Test fun decklistFormat() {
        val expected = """
            1 Jace, the "Mind" Sculptor (WWK) 31
            4 Lightning Bolt (M10) 146

            Sideboard
            2 Pyroblast (ICE) 213
        """.trimIndent() + "\n"
        assertEquals(expected, DeckExporter.decklist(entries))
    }

    @Test fun csvQuotesFields() {
        val lines = DeckExporter.csv(entries).split("\r\n")
        assertTrue(lines[0].startsWith("quantity,name,set_code"))
        val expected = "1,\"Jace, the \"\"Mind\"\" Sculptor\",WWK,Magic 2010,31,common,main," +
            "\"id-Jace, the \"\"Mind\"\" Sculptor\",Instant,{R},1.50"
        assertEquals(expected, lines[1])
        assertEquals(5, lines.size) // header + 3 rows + trailing empty
    }

    @Test fun jsonHasCountsAndCards() {
        val root = Json.parseToJsonElement(DeckExporter.json("Burn", 123, entries)).jsonObject
        val deck = root["deck"]!!.jsonObject
        assertEquals(7, deck["totalCards"]!!.jsonPrimitive.int)
        assertEquals(5, deck["mainboard"]!!.jsonPrimitive.int)
        assertEquals(2, deck["sideboard"]!!.jsonPrimitive.int)
        assertEquals(3, root["cards"]!!.jsonArray.size)
    }

    @Test fun safeFileName() = assertEquals("My_Deck_1.csv", DeckExporter.fileName("My Deck #1", ExportFormat.CSV))
}
