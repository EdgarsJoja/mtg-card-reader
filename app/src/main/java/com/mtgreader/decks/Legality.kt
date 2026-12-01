package com.mtgreader.decks

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity

/** Formats the deck checker understands. [key] matches Scryfall's legality keys. */
enum class Format(
    val key: String,
    val label: String,
    /** Minimum main-deck size, or exact total for singleton formats. */
    val deckSize: Int,
    val exactSize: Boolean = false,
    val maxSideboard: Int? = 15,
    val maxCopies: Int = 4,
) {
    STANDARD("standard", "Standard", 60),
    PIONEER("pioneer", "Pioneer", 60),
    MODERN("modern", "Modern", 60),
    LEGACY("legacy", "Legacy", 60),
    VINTAGE("vintage", "Vintage", 60),
    PAUPER("pauper", "Pauper", 60),
    COMMANDER("commander", "Commander", 100, exactSize = true, maxSideboard = null, maxCopies = 1),
}

enum class LegalityStatus { LEGAL, ISSUES, UNKNOWN }

data class LegalityIssue(val message: String, val cardName: String? = null)

data class FormatResult(val format: Format, val status: LegalityStatus, val issues: List<LegalityIssue>, val unknownCards: List<String>)

/** Checks deck construction rules and card legality for a format. Pure, unit tested. */
object LegalityChecker {

    /** Cards whose rules text lets a deck contain any number of copies. */
    private val ANY_NUMBER = setOf(
        "Relentless Rats", "Shadowborn Apostle", "Persistent Petitioners", "Rat Colony",
        "Dragon's Approach", "Slime Against Humanity", "Hare Apparent", "Templar Knight", "Tempest Hawk",
    )

    /** Cards with their own copy limit. */
    private val CUSTOM_LIMIT = mapOf("Seven Dwarves" to 7, "Nazgûl" to 9)

    /** Parses "standard:legal,modern:banned" into a map. */
    fun parse(encoded: String?): Map<String, String> =
        encoded.orEmpty().split(',').mapNotNull { part ->
            val i = part.indexOf(':')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()

    fun checkAll(entries: List<DeckEntryEntity>, legalityByName: Map<String, Map<String, String>>): List<FormatResult> =
        Format.entries.map { check(it, entries, legalityByName) }

    fun check(format: Format, entries: List<DeckEntryEntity>, legalityByName: Map<String, Map<String, String>>): FormatResult {
        val issues = mutableListOf<LegalityIssue>()
        val main = entries.filter { it.board == Board.MAIN }.sumOf { it.quantity }
        val side = entries.filter { it.board == Board.SIDE }.sumOf { it.quantity }

        if (format.exactSize) {
            val total = main + side
            if (total != format.deckSize) issues += LegalityIssue("Deck has $total cards — needs exactly ${format.deckSize}")
        } else {
            if (main < format.deckSize) issues += LegalityIssue("Main deck has $main cards — needs at least ${format.deckSize}")
            format.maxSideboard?.let { max ->
                if (side > max) issues += LegalityIssue("Sideboard has $side cards — max $max")
            }
        }

        val unknown = mutableListOf<String>()
        val byName = entries.groupBy { it.name }
        for ((name, rows) in byName.toSortedMap(String.CASE_INSENSITIVE_ORDER)) {
            val copies = rows.sumOf { it.quantity }
            val legality = legalityByName[name]?.get(format.key)
            when (legality) {
                null -> unknown += name
                "banned" -> issues += LegalityIssue("$name — banned", name)
                "not_legal" -> issues += LegalityIssue("$name — not legal in ${format.label}", name)
                "restricted" -> if (copies > 1) issues += LegalityIssue("$copies × $name — restricted to 1", name)
            }
            val limit = copyLimit(format, name, rows.first().typeLine)
            if (limit != null && copies > limit && legality != "restricted") {
                issues += LegalityIssue("$copies × $name — max $limit", name)
            }
        }

        val status = when {
            issues.isNotEmpty() -> LegalityStatus.ISSUES
            unknown.isNotEmpty() -> LegalityStatus.UNKNOWN
            else -> LegalityStatus.LEGAL
        }
        return FormatResult(format, status, issues, unknown)
    }

    /** Null = unlimited. */
    private fun copyLimit(format: Format, name: String, typeLine: String): Int? {
        if (typeLine.substringBefore("//").contains("Basic")) return null
        if (name in ANY_NUMBER) return null
        CUSTOM_LIMIT[name]?.let { return it }
        return format.maxCopies
    }
}
