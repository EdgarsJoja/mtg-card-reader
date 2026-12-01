package com.mtgreader.data

import android.util.Log
import com.mtgreader.data.db.CardDao
import com.mtgreader.data.db.CardEntity
import com.mtgreader.data.scryfall.ScryfallCard
import com.mtgreader.data.scryfall.ScryfallClient
import com.mtgreader.decks.LegalityChecker
import com.mtgreader.data.scryfall.ScryfallJson
import com.mtgreader.scan.Detection
import com.mtgreader.scan.NameIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

/**
 * Card lookup that works offline when bulk data has been imported and falls back to the
 * Scryfall API (with a local cache) otherwise.
 */
class CardRepository(
    private val cardDao: CardDao,
    private val scryfall: ScryfallClient,
    private val filesDir: File,
) {
    private val indexMutex = Mutex()
    @Volatile private var index: NameIndex? = null

    private val namesFile get() = File(filesDir, "card-names.json")

    suspend fun hasOfflineData(): Boolean = cardDao.bulkCount() > 0

    /** True once the card-name index is in memory (searches are then instant). */
    val isIndexReady: Boolean get() = index != null

    fun invalidateIndex() {
        index = null
    }

    /**
     * Name index used for OCR matching. Built from offline data when available, otherwise from
     * Scryfall's card-name catalog (cached on disk, refreshed weekly). Null when neither exists.
     */
    suspend fun nameIndex(): NameIndex? = indexMutex.withLock {
        index?.let { return@withLock it }
        val names = withContext(Dispatchers.IO) {
            cardDao.bulkNames().takeIf { it.isNotEmpty() } ?: catalogNames()
        }
        names?.takeIf { it.isNotEmpty() }?.let { n ->
            withContext(Dispatchers.Default) { NameIndex(n) }.also { index = it }
        }
    }

    private suspend fun catalogNames(): List<String>? {
        val file = namesFile
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < CATALOG_MAX_AGE_MS
        if (!fresh) {
            try {
                val names = scryfall.cardNames()
                if (names.isNotEmpty()) {
                    file.writeText(ScryfallJson.encodeToString(ListSerializer(String.serializer()), names))
                    return names
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fetching card-name catalog failed", e)
            }
        }
        return if (file.exists()) {
            runCatching { ScryfallJson.decodeFromString(ListSerializer(String.serializer()), file.readText()) }.getOrNull()
        } else {
            null
        }
    }

    /** Resolves a detection to a concrete printing. */
    suspend fun resolve(detection: Detection): CardEntity? {
        val set = detection.setCode
        val number = detection.collectorNumber
        if (set != null && number != null) {
            cardDao.bySetAndNumber(set, number)?.takeIf { sameName(it.name, detection.name) }?.let { return it }
            if (!hasOfflineData()) {
                fetch { scryfall.cardBySetAndNumber(set, number) }
                    ?.takeIf { sameName(it.name, detection.name) }
                    ?.let { return it }
            }
        }
        cardDao.latestByName(detection.name)?.let { return it }
        return fetch { scryfall.cardNamed(detection.name) }
    }

    /**
     * Type-ahead for manually adding a card. The local name index answers instantly (and offline);
     * Scryfall autocomplete is only consulted when the index has nothing.
     */
    suspend fun searchNames(query: String): List<String> {
        if (query.isBlank()) return emptyList()
        val local = nameIndex()?.let { idx -> withContext(Dispatchers.Default) { idx.search(query) } }.orEmpty()
        if (local.isNotEmpty() || hasOfflineData()) return local
        return try {
            scryfall.autocomplete(query)
        } catch (e: Exception) {
            Log.w(TAG, "Autocomplete failed", e)
            emptyList()
        }
    }

    /** Alternative names for an uncertain OCR read, excluding the name that was saved. */
    suspend fun alternatives(raw: String, saved: String, limit: Int = 2): List<String> {
        val idx = nameIndex() ?: return emptyList()
        return withContext(Dispatchers.Default) {
            idx.candidates(raw, limit + 1).map { it.name }.filter { !it.equals(saved, ignoreCase = true) }.take(limit)
        }
    }

    /**
     * Format legalities per card name. Read from the local cards table; names without data (cards
     * cached before legalities were stored) are fetched from Scryfall in batches of 75 when online.
     * Names still unknown are simply missing from the result.
     */
    suspend fun legalities(names: Collection<String>): Map<String, Map<String, String>> {
        if (names.isEmpty()) return emptyMap()
        val result = HashMap<String, Map<String, String>>()
        cardDao.legalities(names.toList()).forEach { row ->
            val parsed = LegalityChecker.parse(row.legalities)
            if (parsed.isNotEmpty()) result[row.name] = parsed
        }
        val missing = names.filter { it !in result }
        for (chunk in missing.chunked(75)) {
            try {
                for (card in scryfall.collection(chunk)) {
                    val encoded = ScryfallCard.encodeLegalities(card.legalities)
                    if (encoded.isEmpty()) continue
                    cardDao.updateLegalities(card.name, encoded)
                    result[card.name] = LegalityChecker.parse(encoded)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Legality lookup failed", e)
                break
            }
        }
        return result
    }

    /** All printings of a card for the "change printing" picker. */
    suspend fun printings(name: String): List<CardEntity> {
        val local = cardDao.bulkPrintings(name)
        if (local.isNotEmpty()) return local
        return try {
            scryfall.printings(name).filter { it.isScannable }.map { it.toEntity() }
        } catch (e: Exception) {
            Log.w(TAG, "Printings lookup failed", e)
            emptyList()
        }
    }

    suspend fun cache(card: CardEntity) = cardDao.insertIfAbsent(card.copy(source = CardEntity.SOURCE_CACHE))

    private suspend fun fetch(block: suspend () -> com.mtgreader.data.scryfall.ScryfallCard?): CardEntity? = try {
        block()?.toEntity()?.also { cardDao.insertIfAbsent(it) }
    } catch (e: Exception) {
        Log.w(TAG, "Scryfall lookup failed", e)
        null
    }

    private fun sameName(cardName: String, detected: String) = cardName.equals(detected, ignoreCase = true)

    companion object {
        private const val TAG = "CardRepository"
        private const val CATALOG_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    }
}
