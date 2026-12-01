package com.mtgreader.data

/**
 * Scryfall image URLs differ only in the size segment
 * (`https://cards.scryfall.io/normal/front/a/b/<id>.jpg?…`), so other sizes can be derived
 * without storing them.
 */
object ImageUrls {
    private val SIZE = Regex("""/(small|normal|large|png|border_crop)/""")

    fun artCrop(url: String?): String? = withSize(url, "art_crop")
    fun large(url: String?): String? = withSize(url, "large")

    private fun withSize(url: String?, size: String): String? {
        if (url.isNullOrBlank()) return null
        val m = SIZE.find(url) ?: return url
        val ext = if (size == "art_crop" || size == "large") ".jpg" else null
        var out = url.replaceRange(m.range, "/$size/")
        if (ext != null) out = out.replace(Regex("""\.png(\?|$)"""), "$ext$1")
        return out
    }
}
