package com.mtgreader.export

import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    CSV("CSV spreadsheet", "csv", "text/csv"),
    TXT("Decklist (Arena / Moxfield)", "txt", "text/plain"),
    JSON("JSON", "json", "application/json"),
}

object DeckExporter {

    fun export(format: ExportFormat, deckName: String, entries: List<DeckEntryEntity>, createdAt: Long = 0L): String =
        when (format) {
            ExportFormat.CSV -> csv(entries)
            ExportFormat.TXT -> decklist(entries)
            ExportFormat.JSON -> json(deckName, createdAt, entries)
        }

    fun fileName(deckName: String, format: ExportFormat): String {
        val safe = deckName.replace(Regex("[^A-Za-z0-9._ -]"), "").trim().replace(' ', '_').ifEmpty { "deck" }
        return "$safe.${format.extension}"
    }

    private val CSV_HEADER = listOf(
        "quantity", "name", "set_code", "set_name", "collector_number", "rarity", "board",
        "scryfall_id", "type_line", "mana_cost", "price_usd",
    )

    fun csv(entries: List<DeckEntryEntity>): String = buildString {
        append(CSV_HEADER.joinToString(",")).append("\r\n")
        for (e in sorted(entries)) {
            val row = listOf(
                e.quantity.toString(), e.name, e.setCode.uppercase(), e.setName, e.collectorNumber, e.rarity,
                e.board.name.lowercase(), e.cardId, e.typeLine, e.manaCost, e.priceUsd.orEmpty(),
            )
            append(row.joinToString(",") { csvField(it) }).append("\r\n")
        }
    }

    /** RFC 4180 quoting. */
    fun csvField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    /** "4 Lightning Bolt (2X2) 117" lines; sideboard after a blank line + "Sideboard" header. */
    fun decklist(entries: List<DeckEntryEntity>): String = buildString {
        val (main, side) = sorted(entries).partition { it.board == Board.MAIN }
        main.forEach { appendLine(line(it)) }
        if (side.isNotEmpty()) {
            if (main.isNotEmpty()) appendLine()
            appendLine("Sideboard")
            side.forEach { appendLine(line(it)) }
        }
    }

    private fun line(e: DeckEntryEntity) = "${e.quantity} ${e.name} (${e.setCode.uppercase()}) ${e.collectorNumber}"

    @Serializable
    private data class JsonDeck(val deck: JsonMeta, val cards: List<JsonCard>)

    @Serializable
    private data class JsonMeta(val name: String, val created: Long, val totalCards: Int, val mainboard: Int, val sideboard: Int)

    @Serializable
    private data class JsonCard(
        val quantity: Int,
        val board: String,
        val name: String,
        val set: String,
        val setName: String,
        val collectorNumber: String,
        val rarity: String,
        val scryfallId: String,
        val typeLine: String,
        val manaCost: String,
        val cmc: Double,
        val colors: List<String>,
        val priceUsd: String?,
        val imageUrl: String?,
    )

    private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }

    fun json(deckName: String, createdAt: Long, entries: List<DeckEntryEntity>): String {
        val s = sorted(entries)
        val deck = JsonDeck(
            deck = JsonMeta(
                name = deckName,
                created = createdAt,
                totalCards = s.sumOf { it.quantity },
                mainboard = s.filter { it.board == Board.MAIN }.sumOf { it.quantity },
                sideboard = s.filter { it.board == Board.SIDE }.sumOf { it.quantity },
            ),
            cards = s.map {
                JsonCard(
                    quantity = it.quantity, board = it.board.name.lowercase(), name = it.name,
                    set = it.setCode.uppercase(), setName = it.setName, collectorNumber = it.collectorNumber,
                    rarity = it.rarity, scryfallId = it.cardId, typeLine = it.typeLine, manaCost = it.manaCost,
                    cmc = it.cmc, colors = it.colors.split(',').filter(String::isNotEmpty),
                    priceUsd = it.priceUsd, imageUrl = it.imageNormal,
                )
            },
        )
        return prettyJson.encodeToString(JsonDeck.serializer(), deck)
    }

    private fun sorted(entries: List<DeckEntryEntity>) =
        entries.sortedWith(compareBy<DeckEntryEntity>({ it.board.ordinal }, { it.name.lowercase() }, { it.setCode }))
}
