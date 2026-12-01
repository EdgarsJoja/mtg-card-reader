package com.mtgreader.data

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.CardEntity
import com.mtgreader.data.db.DeckDao
import com.mtgreader.data.db.DeckEntity
import com.mtgreader.data.db.DeckEntryEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeckRepository(private val dao: DeckDao) {

    fun summaries() = dao.observeSummaries()
    fun deck(id: Long) = dao.observeDeck(id)
    fun entries(deckId: Long) = dao.observeEntries(deckId)
    fun count(deckId: Long) = dao.observeCount(deckId)

    fun tags(deckId: Long) = dao.observeTags(deckId)
    fun allTags() = dao.observeAllTags()
    fun cardHits(query: String) = dao.observeCardHits(query)

    /** Replaces a deck's tags; trims and de-duplicates case-insensitively. */
    suspend fun setTags(deckId: Long, tags: Collection<String>) {
        val clean = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        dao.setTags(deckId, clean)
    }

    suspend fun entriesOnce(deckId: Long) = dao.entries(deckId)
    suspend fun deckOnce(id: Long) = dao.deck(id)

    suspend fun createDeck(name: String? = null): Long {
        val now = System.currentTimeMillis()
        val title = name ?: "Deck " + SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(now))
        return dao.insertDeck(DeckEntity(name = title, createdAt = now, updatedAt = now))
    }

    suspend fun rename(id: Long, name: String) {
        val d = dao.deck(id) ?: return
        dao.updateDeck(d.copy(name = name.trim().ifEmpty { d.name }, updatedAt = System.currentTimeMillis()))
    }

    suspend fun delete(id: Long) = dao.deleteDeck(id)

    /** Deletes the deck if it has no cards (e.g. a scan session that was abandoned). */
    suspend fun deleteIfEmpty(id: Long) {
        if (dao.entries(id).isEmpty()) dao.deleteDeck(id)
    }

    suspend fun addCard(deckId: Long, card: CardEntity, board: Board, quantity: Int = 1): Long {
        val now = System.currentTimeMillis()
        return dao.addCopies(deckId, DeckEntryEntity.from(deckId, card, board, quantity, now), quantity, now)
    }

    suspend fun adjust(entryId: Long, delta: Int) = dao.adjust(entryId, delta, System.currentTimeMillis())

    suspend fun remove(entryId: Long) {
        val e = dao.entry(entryId) ?: return
        dao.adjust(entryId, -e.quantity, System.currentTimeMillis())
    }

    suspend fun moveToBoard(entry: DeckEntryEntity, board: Board) {
        if (entry.board == board) return
        dao.move(entry.id, entry.copy(board = board), entry.quantity, System.currentTimeMillis())
    }

    suspend fun changePrinting(entry: DeckEntryEntity, card: CardEntity) {
        if (entry.cardId == card.id) return
        val now = System.currentTimeMillis()
        dao.move(entry.id, DeckEntryEntity.from(entry.deckId, card, entry.board, entry.quantity, now), entry.quantity, now)
    }
}
