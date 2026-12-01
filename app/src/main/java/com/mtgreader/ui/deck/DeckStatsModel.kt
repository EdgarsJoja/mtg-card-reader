package com.mtgreader.ui.deck

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity

/**
 * Numbers behind the deck screen's charts. Pure so it can be unit tested. Never mutated after
 * construction; declared stable for Compose in app/compose_stability.conf.
 */
data class DeckStats(
    /** Non-land main-deck card counts per mana value: index 0..6, index 7 = "7+". */
    val curve: IntArray,
    /** Coloured mana symbols per colour in W, U, B, R, G order (hybrid counts for each half). */
    val colorSymbols: Map<String, Int>,
    val nonLand: Int,
    val lands: Int,
    val averageManaValue: Double,
) {
    val curveMax: Int get() = curve.maxOrNull() ?: 0
    val hasColors: Boolean get() = colorSymbols.values.any { it > 0 }

    override fun equals(other: Any?) = other is DeckStats && curve.contentEquals(other.curve) &&
        colorSymbols == other.colorSymbols && nonLand == other.nonLand && lands == other.lands
    override fun hashCode() = curve.contentHashCode() * 31 + colorSymbols.hashCode()

    companion object {
        val COLORS = listOf("W", "U", "B", "R", "G")
        private val SYMBOL = Regex("""\{([^}]+)\}""")

        fun isLand(typeLine: String) = typeLine.substringBefore("//").contains("Land")

        fun of(entries: List<DeckEntryEntity>): DeckStats {
            val main = entries.filter { it.board == Board.MAIN }
            val (lands, spells) = main.partition { isLand(it.typeLine) }
            val curve = IntArray(8)
            val symbols = COLORS.associateWith { 0 }.toMutableMap()
            var mvSum = 0.0
            for (e in spells) {
                curve[e.cmc.toInt().coerceIn(0, 7)] += e.quantity
                mvSum += e.cmc * e.quantity
                SYMBOL.findAll(e.manaCost).forEach { m ->
                    m.groupValues[1].split('/').forEach { part ->
                        if (part in symbols) symbols[part] = symbols.getValue(part) + e.quantity
                    }
                }
            }
            val nonLand = spells.sumOf { it.quantity }
            return DeckStats(
                curve = curve,
                colorSymbols = symbols,
                nonLand = nonLand,
                lands = lands.sumOf { it.quantity },
                averageManaValue = if (nonLand == 0) 0.0 else mvSum / nonLand,
            )
        }

        /** Card shown in the deck hero: priciest non-land main card, else the one with most copies. */
        fun keyCard(entries: List<DeckEntryEntity>): DeckEntryEntity? {
            val pool = entries.filter { it.board == Board.MAIN && !isLand(it.typeLine) && it.imageNormal != null }
                .ifEmpty { entries.filter { it.imageNormal != null } }
            return pool.maxByOrNull { it.priceUsd?.toDoubleOrNull() ?: -1.0 }
                ?.takeIf { (it.priceUsd?.toDoubleOrNull() ?: 0.0) > 0.0 }
                ?: pool.maxByOrNull { it.quantity }
        }
    }
}
