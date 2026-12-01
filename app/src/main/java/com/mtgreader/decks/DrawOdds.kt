package com.mtgreader.decks

import kotlin.math.exp
import kotlin.math.ln

/** Exact hypergeometric probabilities (drawing without replacement). */
object Hypergeometric {
    private fun logChoose(n: Int, k: Int): Double {
        if (k < 0 || k > n) return Double.NEGATIVE_INFINITY
        var s = 0.0
        val kk = minOf(k, n - k)
        for (i in 1..kk) s += ln((n - kk + i).toDouble()) - ln(i.toDouble())
        return s
    }

    /** P(exactly [k] successes) when drawing [draws] cards from [population] containing [successes]. */
    fun exactly(population: Int, successes: Int, draws: Int, k: Int): Double {
        val n = draws.coerceIn(0, population)
        val lp = logChoose(successes, k) + logChoose(population - successes, n - k) - logChoose(population, n)
        return if (lp == Double.NEGATIVE_INFINITY) 0.0 else exp(lp)
    }

    /** P(at least [k] successes). */
    fun atLeast(population: Int, successes: Int, draws: Int, k: Int): Double {
        if (k <= 0) return 1.0
        val n = draws.coerceIn(0, population)
        var p = 0.0
        for (i in k..minOf(successes, n)) p += exactly(population, successes, n, i)
        return p.coerceIn(0.0, 1.0)
    }
}

/** Deck-level draw statistics built on [Hypergeometric]. */
object DrawOdds {
    const val HAND = 7

    /** Cards seen by the end of your draw on [turn] (turn 1 = first turn). */
    fun cardsSeen(turn: Int, onPlay: Boolean) = HAND + turn - if (onPlay) 1 else 0

    data class OpeningHand(
        /** P(exactly i lands) for i = 0..7. */
        val distribution: List<Double>,
        val keepRange: IntRange,
        val keepable: Double,
        val tooFew: Double,
        val flood: Double,
    )

    /** Land count in the opening 7. Keepable = 2–4 lands for decks up to 60 cards, 3–5 for bigger decks. */
    fun openingHand(deckSize: Int, lands: Int): OpeningHand {
        val dist = (0..HAND).map { Hypergeometric.exactly(deckSize, lands, HAND, it) }
        val keep = if (deckSize <= 60) 2..4 else 3..5
        return OpeningHand(
            distribution = dist,
            keepRange = keep,
            keepable = keep.sumOf { dist[it] },
            tooFew = (0 until keep.first).sumOf { dist[it] },
            flood = (keep.last + 1..HAND).sumOf { dist[it] },
        )
    }

    /** P(at least T lands among cards seen by turn T), for T in [turns]. */
    fun landDrops(deckSize: Int, lands: Int, onPlay: Boolean, turns: IntRange = 1..6): List<Pair<Int, Double>> =
        turns.map { t -> t to Hypergeometric.atLeast(deckSize, lands, cardsSeen(t, onPlay), t) }

    /** P(at least one of [copies]) in the opening hand, then by turns 2..5. Labels: "Hand", "T2", … */
    fun cardOdds(deckSize: Int, copies: Int, onPlay: Boolean): List<Pair<String, Double>> =
        listOf("Hand" to Hypergeometric.atLeast(deckSize, copies, HAND, 1)) +
            (2..5).map { t -> "T$t" to Hypergeometric.atLeast(deckSize, copies, cardsSeen(t, onPlay), 1) }
}
