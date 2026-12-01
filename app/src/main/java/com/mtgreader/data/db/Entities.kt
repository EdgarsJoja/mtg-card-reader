package com.mtgreader.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One card printing. Rows come either from the offline bulk import ([SOURCE_BULK]) or from
 * on-demand Scryfall lookups that are cached ([SOURCE_CACHE]).
 */
@Entity(
    tableName = "cards",
    indices = [
        Index("name"),
        Index(value = ["setCode", "collectorNumber"]),
        Index(value = ["source", "generation"]),
    ],
)
data class CardEntity(
    @PrimaryKey val id: String,
    val oracleId: String?,
    val name: String,
    val setCode: String,
    val setName: String,
    val collectorNumber: String,
    val rarity: String,
    val typeLine: String,
    val manaCost: String,
    val cmc: Double,
    /** Comma separated WUBRG letters. */
    val colors: String,
    val imageSmall: String?,
    val imageNormal: String?,
    val priceUsd: String?,
    val priceEur: String?,
    val releasedAt: String,
    val source: Int = SOURCE_CACHE,
    val generation: Int = 0,
) {
    companion object {
        const val SOURCE_CACHE = 0
        const val SOURCE_BULK = 1
    }
}

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

enum class Board { MAIN, SIDE }

/** A card in a deck. Card data is denormalized so decks survive deleting offline data. */
@Entity(
    tableName = "deck_entries",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["deckId", "cardId", "board"], unique = true)],
)
data class DeckEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val cardId: String,
    val board: Board,
    val quantity: Int,
    val name: String,
    val setCode: String,
    val setName: String,
    val collectorNumber: String,
    val rarity: String,
    val typeLine: String,
    val manaCost: String,
    val cmc: Double,
    val colors: String,
    val imageSmall: String?,
    val imageNormal: String?,
    val priceUsd: String?,
    val addedAt: Long,
) {
    companion object {
        fun from(deckId: Long, card: CardEntity, board: Board, quantity: Int, now: Long) = DeckEntryEntity(
            deckId = deckId,
            cardId = card.id,
            board = board,
            quantity = quantity,
            name = card.name,
            setCode = card.setCode,
            setName = card.setName,
            collectorNumber = card.collectorNumber,
            rarity = card.rarity,
            typeLine = card.typeLine,
            manaCost = card.manaCost,
            cmc = card.cmc,
            colors = card.colors,
            imageSmall = card.imageSmall,
            imageNormal = card.imageNormal,
            priceUsd = card.priceUsd,
            addedAt = now,
        )
    }
}

data class DeckSummary(
    val id: Long,
    val name: String,
    val updatedAt: Long,
    @ColumnInfo(name = "cardCount") val cardCount: Int,
    @ColumnInfo(name = "allColors") val allColors: String?,
)
