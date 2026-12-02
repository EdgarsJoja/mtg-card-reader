package com.mtgreader.ui.deck

import com.mtgreader.data.db.DeckEntryEntity

/** "Basic Land — Forest", "Basic Snow Land — Forest", "Basic Land" (Wastes). */
fun isBasicLand(typeLine: String) = typeLine.startsWith("Basic")

/**
 * Deck entries with basic lands of the same name and board collapsed into one display entry.
 * [members] maps a collapsed entry's id to the real entries it stands for (only for groups of 2+).
 */
data class GroupedEntries(val entries: List<DeckEntryEntity>, val members: Map<Long, List<DeckEntryEntity>>)

/**
 * Collapses printings of the same basic land. The representative is the oldest entry (lowest id) so
 * list keys stay stable while copies are added; its quantity becomes the group total.
 */
fun groupBasics(entries: List<DeckEntryEntity>): GroupedEntries {
    val groups = entries.filter { isBasicLand(it.typeLine) }
        .groupBy { it.name.lowercase() to it.board }
        .values.filter { it.size > 1 }
    if (groups.isEmpty()) return GroupedEntries(entries, emptyMap())

    val members = HashMap<Long, List<DeckEntryEntity>>()
    val replaced = HashMap<Long, DeckEntryEntity?>() // entry id -> display entry, or null to drop
    for (group in groups) {
        val rep = group.minBy { it.id }
        members[rep.id] = group
        group.forEach { replaced[it.id] = null }
        replaced[rep.id] = rep.copy(quantity = group.sumOf { it.quantity })
    }
    val out = entries.mapNotNull { e -> if (e.id in replaced) replaced[e.id] else e }
    return GroupedEntries(out, members)
}
