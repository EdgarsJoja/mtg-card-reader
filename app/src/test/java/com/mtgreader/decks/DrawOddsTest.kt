package com.mtgreader.decks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawOddsTest {
    @Test fun distributionSumsToOne() {
        val h = DrawOdds.openingHand(60, 24)
        assertEquals(1.0, h.distribution.sum(), 1e-9)
        assertEquals(1.0, h.keepable + h.tooFew + h.flood, 1e-9)
    }

    @Test fun knownValues() {
        // Reference values computed with exact integer combinatorics (Python math.comb).
        // 24 lands in 60: P(2..4 lands in 7) = 0.77457
        assertEquals(0.77457, DrawOdds.openingHand(60, 24).keepable, 1e-4)
        // 4 copies in 60: P(>=1 in 7) ≈ 0.3995
        assertEquals(0.39950, Hypergeometric.atLeast(60, 4, 7, 1), 1e-4)
        // P(exactly 3 lands) with 24/60 in 7 = 0.30870
        assertEquals(0.30870, Hypergeometric.exactly(60, 24, 7, 3), 1e-4)
    }

    @Test fun drawSeesOneMoreCard() {
        assertEquals(7, DrawOdds.cardsSeen(1, onPlay = true))
        assertEquals(8, DrawOdds.cardsSeen(1, onPlay = false))
        val play = DrawOdds.landDrops(60, 24, onPlay = true)
        val draw = DrawOdds.landDrops(60, 24, onPlay = false)
        assertEquals(6, play.size)
        play.zip(draw).forEach { (p, d) -> assertTrue(d.second >= p.second) }
        // later land drops get harder
        assertTrue(play.first().second > play.last().second)
    }

    @Test fun cardOddsIncreaseByTurn() {
        val odds = DrawOdds.cardOdds(60, 4, onPlay = true)
        assertEquals(listOf("Hand", "T2", "T3", "T4", "T5"), odds.map { it.first })
        assertTrue(odds.zipWithNext().all { (a, b) -> b.second > a.second })
    }

    @Test fun edgeCases() {
        assertEquals(0.0, Hypergeometric.atLeast(60, 0, 7, 1), 0.0)
        assertEquals(1.0, Hypergeometric.atLeast(5, 5, 7, 5), 1e-9) // draws clamped to deck size
        assertEquals(3..5, DrawOdds.openingHand(100, 38).keepRange)
    }
}
