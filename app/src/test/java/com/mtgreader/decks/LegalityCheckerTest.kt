package com.mtgreader.decks

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalityCheckerTest {
    private var nextId = 1L
    private fun e(name: String, qty: Int, type: String = "Instant", board: Board = Board.MAIN) = DeckEntryEntity(
        id = nextId++, deckId = 1, cardId = name, board = board, quantity = qty, name = name, setCode = "x", setName = "X",
        collectorNumber = "1", rarity = "common", typeLine = type, manaCost = "", cmc = 1.0, colors = "",
        imageSmall = null, imageNormal = null, priceUsd = null, addedAt = 0,
    )

    private val allLegal = mapOf("standard" to "legal", "pioneer" to "legal", "modern" to "legal", "legacy" to "legal",
        "vintage" to "legal", "pauper" to "legal", "commander" to "legal")

    private fun legal(vararg names: String) = names.associateWith { allLegal }

    private val burn = listOf(e("Lightning Bolt", 4), e("Mountain", 56, "Basic Land — Mountain"))

    @Test fun legalDeck() {
        val r = LegalityChecker.check(Format.MODERN, burn, legal("Lightning Bolt", "Mountain"))
        assertEquals(LegalityStatus.LEGAL, r.status)
        assertTrue(r.issues.isEmpty())
    }

    @Test fun bannedAndNotLegal() {
        val leg = legal("Mountain") + mapOf("Lightning Bolt" to allLegal + ("standard" to "not_legal") + ("pauper" to "banned"))
        assertEquals(listOf("Lightning Bolt — not legal in Standard"), LegalityChecker.check(Format.STANDARD, burn, leg).issues.map { it.message })
        assertEquals(listOf("Lightning Bolt — banned"), LegalityChecker.check(Format.PAUPER, burn, leg).issues.map { it.message })
    }

    @Test fun fiveCopiesAcrossBoards() {
        val deck = listOf(e("Opt", 4), e("Opt", 1, board = Board.SIDE), e("Island", 56, "Basic Land — Island"))
        val r = LegalityChecker.check(Format.MODERN, deck, legal("Opt", "Island"))
        assertEquals(listOf("5 × Opt — max 4"), r.issues.map { it.message })
    }

    @Test fun basicsAndAnyNumberCardsAreExempt() {
        val deck = listOf(e("Relentless Rats", 30, "Creature — Rat"), e("Swamp", 30, "Basic Land — Swamp"))
        assertEquals(LegalityStatus.LEGAL, LegalityChecker.check(Format.LEGACY, deck, legal("Relentless Rats", "Swamp")).status)
    }

    @Test fun deckSizeAndSideboard() {
        val deck = listOf(e("Lightning Bolt", 4), e("Mountain", 54, "Basic Land — Mountain"), e("Pyroblast", 4, board = Board.SIDE),
            e("Smash to Smithereens", 4, board = Board.SIDE), e("Roiling Vortex", 4, board = Board.SIDE), e("Skullcrack", 4, board = Board.SIDE))
        val r = LegalityChecker.check(Format.LEGACY, deck, legal("Lightning Bolt", "Mountain", "Pyroblast", "Smash to Smithereens", "Roiling Vortex", "Skullcrack"))
        assertEquals(
            listOf("Main deck has 58 cards — needs at least 60", "Sideboard has 16 cards — max 15"),
            r.issues.map { it.message },
        )
    }

    @Test fun vintageRestricted() {
        val leg = legal("Island") + mapOf("Ancestral Recall" to allLegal + ("vintage" to "restricted"))
        val deck = listOf(e("Ancestral Recall", 2), e("Island", 58, "Basic Land — Island"))
        assertEquals(listOf("2 × Ancestral Recall — restricted to 1"), LegalityChecker.check(Format.VINTAGE, deck, leg).issues.map { it.message })
    }

    @Test fun commanderSingletonAndSize() {
        val deck = listOf(e("Sol Ring", 2, "Artifact"), e("Forest", 97, "Basic Land — Forest"))
        val r = LegalityChecker.check(Format.COMMANDER, deck, legal("Sol Ring", "Forest"))
        assertEquals(listOf("Deck has 99 cards — needs exactly 100", "2 × Sol Ring — max 1"), r.issues.map { it.message })
    }

    @Test fun missingDataIsUnknown() {
        val r = LegalityChecker.check(Format.MODERN, burn, legal("Mountain"))
        assertEquals(LegalityStatus.UNKNOWN, r.status)
        assertEquals(listOf("Lightning Bolt"), r.unknownCards)
    }

    @Test fun parseEncoded() = assertEquals(mapOf("standard" to "legal", "modern" to "banned"), LegalityChecker.parse("standard:legal,modern:banned"))
}
