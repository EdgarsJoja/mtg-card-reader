package com.mtgreader.ui.deck

import com.mtgreader.data.ImageUrls
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DeckStatsTest {
    private fun e(name: String, qty: Int, cmc: Double, cost: String, type: String, board: Board = Board.MAIN, price: String? = null) =
        DeckEntryEntity(
            id = 0, deckId = 1, cardId = name, board = board, quantity = qty, name = name, setCode = "x", setName = "X",
            collectorNumber = "1", rarity = "common", typeLine = type, manaCost = cost, cmc = cmc, colors = "",
            imageSmall = "s", imageNormal = "n-$name", priceUsd = price, addedAt = 0,
        )

    private val deck = listOf(
        e("Lightning Bolt", 4, 1.0, "{R}", "Instant", price = "1.00"),
        e("Boros Charm", 2, 2.0, "{R}{W}", "Instant", price = "0.50"),
        e("Kitchen Finks", 3, 3.0, "{1}{G/W}{G/W}", "Creature — Ouphe"),
        e("Emrakul, the Aeons Torn", 1, 15.0, "{15}", "Legendary Creature — Eldrazi Titan", price = "20.00"),
        e("Mountain", 20, 0.0, "", "Basic Land — Mountain"),
        e("Pyroblast", 3, 1.0, "{R}", "Instant", Board.SIDE),
    )

    @Test fun curveExcludesLandsAndSideboard() {
        val s = DeckStats.of(deck)
        assertArrayEquals(intArrayOf(0, 4, 2, 3, 0, 0, 0, 1), s.curve)
        assertEquals(10, s.nonLand)
        assertEquals(20, s.lands)
        assertEquals((4 * 1 + 2 * 2 + 3 * 3 + 15).toDouble() / 10, s.averageManaValue, 1e-9)
    }

    @Test fun colorSymbolsCountHybridHalves() {
        val s = DeckStats.of(deck)
        assertEquals(mapOf("W" to 2 + 6, "U" to 0, "B" to 0, "R" to 4 + 2, "G" to 6), s.colorSymbols)
    }

    @Test fun keyCardIsPriciestNonLand() = assertEquals("Emrakul, the Aeons Torn", DeckStats.keyCard(deck)?.name)

    @Test fun keyCardFallsBackToMostCopies() {
        val cheap = deck.map { it.copy(priceUsd = null) }
        assertEquals("Lightning Bolt", DeckStats.keyCard(cheap)?.name)
    }

    @Test fun artCropUrl() {
        assertEquals(
            "https://cards.scryfall.io/art/front/a/b/ab12.webp?1562",
            ImageUrls.artCrop("https://cards.scryfall.io/normal/front/a/b/ab12.jpg?1562"),
        )
        assertEquals(null, ImageUrls.artCrop(null))
    }

    @Test fun cropUrlFromAnyStoredFormat() {
        val expected = "https://cards.scryfall.io/crop/front/3/5/35187d28.webp?1794618311"
        for (src in listOf(
            "https://cards.scryfall.io/small/front/3/5/35187d28.jpg?1794618311",
            "https://cards.scryfall.io/normal/front/3/5/35187d28.jpg?1794618311",
            "https://cards.scryfall.io/png/front/3/5/35187d28.png?1794618311",
            "https://cards.scryfall.io/crop/front/3/5/35187d28.webp?1794618311",
        )) assertEquals(src, expected, ImageUrls.crop(src))
        // back faces and URLs without a query keep their path
        assertEquals("https://cards.scryfall.io/crop/back/3/5/x.webp", ImageUrls.crop("https://cards.scryfall.io/normal/back/3/5/x.jpg"))
        assertEquals(null, ImageUrls.crop(""))
        assertEquals("https://example.com/a.jpg", ImageUrls.crop("https://example.com/a.jpg"))
    }
}
