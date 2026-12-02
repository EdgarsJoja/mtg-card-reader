package com.mtgreader.ui.deck

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BasicLandGroupingTest {
    private fun e(id: Long, name: String, set: String, qty: Int, type: String, board: Board = Board.MAIN) =
        DeckEntryEntity(
            id = id, deckId = 1, cardId = "$name-$set", board = board, quantity = qty, name = name, setCode = set, setName = set,
            collectorNumber = "1", rarity = "common", typeLine = type, manaCost = "", cmc = 0.0, colors = "",
            imageSmall = null, imageNormal = null, priceUsd = null, addedAt = id,
        )

    private val forest = "Basic Land — Forest"

    @Test fun mergesPrintingsOfSameBasic() {
        val entries = listOf(e(5, "Forest", "dom", 2, forest), e(3, "Forest", "m21", 1, forest), e(9, "Forest", "zen", 4, forest))
        val g = groupBasics(entries)
        assertEquals(1, g.entries.size)
        assertEquals(3L, g.entries[0].id)
        assertEquals(7, g.entries[0].quantity)
        assertEquals(entries.toSet(), g.members.getValue(3L).toSet())
    }

    @Test fun snowBasicsAreSeparateFromRegular() {
        val g = groupBasics(
            listOf(
                e(1, "Forest", "m21", 1, forest), e(2, "Forest", "dom", 1, forest),
                e(3, "Snow-Covered Forest", "khm", 1, "Basic Snow Land — Forest"), e(4, "Snow-Covered Forest", "mh1", 1, "Basic Snow Land — Forest"),
            ),
        )
        assertEquals(listOf("Forest" to 2, "Snow-Covered Forest" to 2), g.entries.map { it.name to it.quantity })
    }

    @Test fun boardsAreGroupedSeparately() {
        val g = groupBasics(
            listOf(e(1, "Island", "a", 1, "Basic Land — Island"), e(2, "Island", "b", 1, "Basic Land — Island"), e(3, "Island", "c", 1, "Basic Land — Island", Board.SIDE)),
        )
        assertEquals(listOf(Board.MAIN to 2, Board.SIDE to 1), g.entries.map { it.board to it.quantity })
        assertEquals(setOf(1L), g.members.keys)
    }

    @Test fun nonBasicsAreLeftAlone() {
        val entries = listOf(e(1, "Lightning Bolt", "m10", 2, "Instant"), e(2, "Lightning Bolt", "2xm", 2, "Instant"))
        val g = groupBasics(entries)
        assertSame(entries, g.entries)
        assertTrue(g.members.isEmpty())
    }

    @Test fun singlePrintingPassesThrough() {
        val entries = listOf(e(1, "Wastes", "ogw", 3, "Basic Land"), e(2, "Opt", "xln", 1, "Instant"))
        assertEquals(entries, groupBasics(entries).entries)
        assertTrue(groupBasics(entries).members.isEmpty())
    }
}
