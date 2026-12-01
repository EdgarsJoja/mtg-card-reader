package com.mtgreader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class NameLegalities(val name: String, val legalities: String?)

@Dao
interface CardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<CardEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(card: CardEntity)

    @Query("SELECT COUNT(*) FROM cards WHERE source = 1")
    suspend fun bulkCount(): Int

    @Query("SELECT DISTINCT name FROM cards WHERE source = 1")
    suspend fun bulkNames(): List<String>

    @Query("SELECT * FROM cards WHERE setCode = :set AND collectorNumber = :number LIMIT 1")
    suspend fun bySetAndNumber(set: String, number: String): CardEntity?

    /** Default printing for a name: prefers regular sets over promo / The List sets (codes starting with "p"). */
    @Query("SELECT * FROM cards WHERE name = :name COLLATE NOCASE ORDER BY source DESC, (setCode LIKE 'p%') ASC, releasedAt DESC LIMIT 1")
    suspend fun latestByName(name: String): CardEntity?

    @Query("SELECT * FROM cards WHERE name = :name COLLATE NOCASE AND source = 1 ORDER BY releasedAt DESC")
    suspend fun bulkPrintings(name: String): List<CardEntity>

    @Query("DELETE FROM cards WHERE source = 1 AND generation != :keep")
    suspend fun deleteBulkExcept(keep: Int)

    @Query("DELETE FROM cards WHERE source = 1")
    suspend fun deleteAllBulk()

    /** Legalities per card name; empty string where unknown. */
    @Query("SELECT name, MAX(legalities) AS legalities FROM cards WHERE name IN (:names) GROUP BY name")
    suspend fun legalities(names: List<String>): List<NameLegalities>

    @Query("UPDATE cards SET legalities = :legalities WHERE name = :name")
    suspend fun updateLegalities(name: String, legalities: String)
}

@Dao
abstract class DeckDao {
    @Query(
        """
        SELECT d.id, d.name, d.updatedAt,
               COALESCE(SUM(e.quantity), 0) AS cardCount,
               GROUP_CONCAT(e.colors) AS allColors,
               COALESCE(SUM(CAST(e.priceUsd AS REAL) * e.quantity), 0) AS valueUsd,
               (SELECT GROUP_CONCAT(t.tag, char(31)) FROM deck_tags t WHERE t.deckId = d.id) AS tags
        FROM decks d LEFT JOIN deck_entries e ON e.deckId = d.id
        GROUP BY d.id ORDER BY d.updatedAt DESC
        """,
    )
    abstract fun observeSummaries(): Flow<List<DeckSummary>>

    @Query("SELECT DISTINCT tag FROM deck_tags ORDER BY tag COLLATE NOCASE")
    abstract fun observeAllTags(): Flow<List<String>>

    @Query("SELECT tag FROM deck_tags WHERE deckId = :deckId ORDER BY tag COLLATE NOCASE")
    abstract fun observeTags(deckId: Long): Flow<List<String>>

    @Query("DELETE FROM deck_tags WHERE deckId = :deckId")
    abstract suspend fun clearTags(deckId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTags(tags: List<DeckTagEntity>)

    @Transaction
    open suspend fun setTags(deckId: Long, tags: List<String>) {
        clearTags(deckId)
        insertTags(tags.map { DeckTagEntity(deckId, it) })
    }

    @Query(
        """
        SELECT d.id AS deckId, d.name AS deckName, e.name AS cardName, SUM(e.quantity) AS quantity
        FROM deck_entries e JOIN decks d ON d.id = e.deckId
        WHERE e.name LIKE '%' || :query || '%'
        GROUP BY d.id, e.name ORDER BY d.updatedAt DESC, e.name LIMIT 50
        """,
    )
    abstract fun observeCardHits(query: String): Flow<List<DeckCardHit>>

    @Query("SELECT * FROM decks WHERE id = :id")
    abstract fun observeDeck(id: Long): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :id")
    abstract suspend fun deck(id: Long): DeckEntity?

    @Insert
    abstract suspend fun insertDeck(deck: DeckEntity): Long

    @Update
    abstract suspend fun updateDeck(deck: DeckEntity)

    @Query("UPDATE decks SET updatedAt = :now WHERE id = :id")
    abstract suspend fun touch(id: Long, now: Long)

    @Query("DELETE FROM decks WHERE id = :id")
    abstract suspend fun deleteDeck(id: Long)

    @Query("SELECT * FROM deck_entries WHERE deckId = :deckId ORDER BY name")
    abstract fun observeEntries(deckId: Long): Flow<List<DeckEntryEntity>>

    @Query("SELECT * FROM deck_entries WHERE deckId = :deckId ORDER BY name")
    abstract suspend fun entries(deckId: Long): List<DeckEntryEntity>

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM deck_entries WHERE deckId = :deckId")
    abstract fun observeCount(deckId: Long): Flow<Int>

    @Query("SELECT * FROM deck_entries WHERE id = :id")
    abstract suspend fun entry(id: Long): DeckEntryEntity?

    @Query("SELECT * FROM deck_entries WHERE deckId = :deckId AND cardId = :cardId AND board = :board")
    abstract suspend fun findEntry(deckId: Long, cardId: String, board: Board): DeckEntryEntity?

    @Insert
    abstract suspend fun insertEntry(entry: DeckEntryEntity): Long

    @Update
    abstract suspend fun updateEntry(entry: DeckEntryEntity)

    @Query("DELETE FROM deck_entries WHERE id = :id")
    abstract suspend fun deleteEntry(id: Long)

    /** Adds [quantity] copies, merging with an existing row. Returns the entry id. */
    @Transaction
    open suspend fun addCopies(deckId: Long, template: DeckEntryEntity, quantity: Int, now: Long): Long {
        val existing = findEntry(deckId, template.cardId, template.board)
        val id = if (existing != null) {
            updateEntry(existing.copy(quantity = existing.quantity + quantity))
            existing.id
        } else {
            insertEntry(template.copy(id = 0, deckId = deckId, quantity = quantity, addedAt = now))
        }
        touch(deckId, now)
        return id
    }

    /** Changes quantity by [delta]; deletes the row when it reaches zero. */
    @Transaction
    open suspend fun adjust(entryId: Long, delta: Int, now: Long) {
        val e = entry(entryId) ?: return
        val q = e.quantity + delta
        if (q <= 0) deleteEntry(entryId) else updateEntry(e.copy(quantity = q))
        touch(e.deckId, now)
    }

    /** Re-files [quantity] copies of an entry under another printing and/or board. */
    @Transaction
    open suspend fun move(entryId: Long, replacement: DeckEntryEntity, quantity: Int, now: Long) {
        val e = entry(entryId) ?: return
        val moved = quantity.coerceIn(1, e.quantity)
        if (moved == e.quantity) deleteEntry(entryId) else updateEntry(e.copy(quantity = e.quantity - moved))
        addCopies(e.deckId, replacement, moved, now)
    }
}
