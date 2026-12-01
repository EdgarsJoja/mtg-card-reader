package com.mtgreader.data

/**
 * Scryfall image URLs differ only in the size folder and extension, e.g.
 * `https://cards.scryfall.io/normal/front/3/5/<id>.jpg?1794618311` and
 * `https://cards.scryfall.io/crop/front/3/5/<id>.webp?1794618311`, so any stored URL
 * (decks, cache, offline data) can be turned into another format without a database change.
 */
object ImageUrls {
    private val SIZE = Regex("""/(small|normal|large|png|border_crop|crop|art_crop|art|thumb|grid|display)/""")
    private val EXT = Regex("""\.(jpg|jpeg|png|webp)(?=\?|$)""")

    /**
     * Whole card, border-cropped WebP (480×680, ~45 KB). Used for every card face: unlike the
     * small/normal JPGs it has no baked-in corner background, which is white on some printings.
     */
    fun crop(url: String?): String? = convert(url, "crop", "webp")

    /** Artwork only (WebP), for the deck header. */
    fun artCrop(url: String?): String? = convert(url, "art", "webp")

    private fun convert(url: String?, folder: String, ext: String): String? {
        if (url.isNullOrBlank()) return null
        val m = SIZE.find(url) ?: return url // not a Scryfall card image URL: leave it alone
        val swapped = url.replaceRange(m.range, "/$folder/")
        return EXT.replace(swapped, ".$ext")
    }
}
