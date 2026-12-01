package com.mtgreader.data.scryfall

import com.mtgreader.data.db.CardEntity
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val ScryfallJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}

@Serializable
data class ImageUris(
    val small: String? = null,
    val normal: String? = null,
    /** Border-cropped WebP of the whole card (no corner background). */
    val crop: String? = null,
    /** Artwork-only WebP. */
    val art: String? = null,
)

@Serializable
data class Prices(val usd: String? = null, val eur: String? = null)

@Serializable
data class CardFace(
    val name: String = "",
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    val colors: List<String>? = null,
    @SerialName("image_uris") val imageUris: ImageUris? = null,
)

@Serializable
data class ScryfallCard(
    val id: String,
    @SerialName("oracle_id") val oracleId: String? = null,
    val name: String,
    val lang: String = "en",
    val layout: String = "normal",
    val set: String = "",
    @SerialName("set_name") val setName: String = "",
    @SerialName("collector_number") val collectorNumber: String = "",
    val rarity: String = "",
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("mana_cost") val manaCost: String? = null,
    val cmc: Double = 0.0,
    val colors: List<String>? = null,
    @SerialName("color_identity") val colorIdentity: List<String> = emptyList(),
    @SerialName("image_uris") val imageUris: ImageUris? = null,
    @SerialName("card_faces") val cardFaces: List<CardFace>? = null,
    val prices: Prices = Prices(),
    @SerialName("released_at") val releasedAt: String = "",
    val digital: Boolean = false,
    val games: List<String> = emptyList(),
    val legalities: Map<String, String> = emptyMap(),
) {
    /** Paper, English, real (non-token, non-art-card) printings. */
    val isScannable: Boolean
        get() = lang == "en" && !digital &&
            (games.isEmpty() || "paper" in games) &&
            layout !in EXCLUDED_LAYOUTS

    fun toEntity(source: Int = CardEntity.SOURCE_CACHE, generation: Int = 0): CardEntity {
        val faces = cardFaces.orEmpty()
        val images = imageUris ?: faces.firstOrNull()?.imageUris
        val mana = manaCost?.takeIf { it.isNotEmpty() }
            ?: faces.mapNotNull { it.manaCost?.takeIf(String::isNotEmpty) }.joinToString(" // ")
        val type = typeLine ?: faces.mapNotNull { it.typeLine }.joinToString(" // ")
        val cols = colors ?: faces.flatMap { it.colors.orEmpty() }.distinct().ifEmpty { colorIdentity }
        return CardEntity(
            id = id,
            oracleId = oracleId,
            name = name,
            setCode = set.lowercase(),
            setName = setName,
            collectorNumber = collectorNumber,
            rarity = rarity,
            typeLine = type,
            manaCost = mana,
            cmc = cmc,
            colors = WUBRG.filter { it in cols }.joinToString(","),
            imageSmall = images?.crop ?: images?.small,
            imageNormal = images?.crop ?: images?.normal,
            priceUsd = prices.usd,
            priceEur = prices.eur,
            releasedAt = releasedAt,
            source = source,
            generation = generation,
            legalities = encodeLegalities(legalities),
        )
    }

    companion object {
        /** Formats the app checks; others are dropped to keep the offline database small. */
        val TRACKED_FORMATS = listOf("standard", "pioneer", "modern", "legacy", "vintage", "pauper", "commander")

        fun encodeLegalities(map: Map<String, String>): String =
            TRACKED_FORMATS.mapNotNull { f -> map[f]?.let { "$f:$it" } }.joinToString(",")

        private val WUBRG = listOf("W", "U", "B", "R", "G")
        private val EXCLUDED_LAYOUTS = setOf(
            "token", "double_faced_token", "emblem", "art_series", "vanguard", "scheme", "planar",
        )
    }
}

@Serializable
data class CardList(val data: List<ScryfallCard> = emptyList(), @SerialName("has_more") val hasMore: Boolean = false)

@Serializable
data class CardIdentifier(val name: String)

@Serializable
data class CollectionRequest(val identifiers: List<CardIdentifier>)

@Serializable
data class CollectionResponse(val data: List<ScryfallCard> = emptyList())

@Serializable
data class Catalog(val data: List<String> = emptyList())

@Serializable
data class BulkDataItem(
    val type: String,
    @SerialName("download_uri") val downloadUri: String,
    @SerialName("updated_at") val updatedAt: String = "",
    val size: Long = 0,
)

@Serializable
data class BulkDataList(val data: List<BulkDataItem> = emptyList())
