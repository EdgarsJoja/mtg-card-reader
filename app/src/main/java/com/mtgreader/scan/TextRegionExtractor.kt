package com.mtgreader.scan

/** A recognized text line with its position in the (upright) analysis image. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
}

/** What the analyzer believes is on the card currently in view. */
data class Detection(
    val name: String,
    val score: Double,
    val setCode: String? = null,
    val collectorNumber: String? = null,
    /** The OCR text the name was matched from (for "Did you mean…?" suggestions). */
    val raw: String = name,
)

/**
 * Turns raw OCR lines of one frame into a [Detection].
 *
 * The card title is the top-most line that fuzzy-matches a known card name. The set code and
 * collector number are read from the small print at the bottom-left when present:
 *  - older frames: "117/249 C"  …  "M20 • EN"
 *  - 2023+ frames: "C 0117"     …  "MOM • EN"
 */
class TextRegionExtractor(private val index: NameIndex, var threshold: Double = NameIndex.DEFAULT_THRESHOLD) {

    fun extract(lines: List<OcrLine>, imageWidth: Int, imageHeight: Int): Detection? {
        if (lines.isEmpty()) return null
        // Ignore text hugging the image edges (neighbouring cards, table clutter).
        val marginX = imageWidth * 0.04
        val candidates = lines
            .asSequence()
            .filter { it.centerX > marginX && it.centerX < imageWidth - marginX }
            .filter { isTitleLike(it.text) }
            .sortedBy { it.top }
            .take(MAX_TITLE_TRIES)
            .toList()

        var titleLine: OcrLine? = null
        var match: NameMatch? = null
        for (line in candidates) {
            val m = index.match(line.text, threshold) ?: continue
            titleLine = line
            match = m
            break
        }
        if (match == null || titleLine == null) return null

        val below = lines.filter { it.top > titleLine.bottom }
        val (set, number) = readSetAndNumber(below)
        return Detection(match.name, match.score, set, number, titleLine.text)
    }

    private fun isTitleLike(text: String): Boolean {
        val t = text.trim()
        if (t.length < 3 || t.length > 48) return false
        val letters = t.count { it.isLetter() }
        if (letters < 3 || letters.toDouble() / t.length < 0.6) return false
        return t.split(' ').size <= 9
    }

    companion object {
        private const val MAX_TITLE_TRIES = 6
        private val SLASH_NUMBER = Regex("""\b(\d{1,4})\s*/\s*\d{1,4}\b""")
        private val NEW_NUMBER = Regex("""^\s*[CURMLSTP]?\s*(\d{3,4}[a-z]?)\s*$""")
        private val SET_LANG = Regex("""\b([A-Z0-9]{3,5})\s*[•·*.\-]?\s*EN\b""")

        fun readSetAndNumber(lines: List<OcrLine>): Pair<String?, String?> {
            var set: String? = null
            var number: String? = null
            // Bottom-most first: the info line is the last text on the card.
            for (line in lines.sortedByDescending { it.top }) {
                val text = line.text
                if (set == null) SET_LANG.find(text)?.let { set = it.groupValues[1] }
                if (number == null) {
                    number = SLASH_NUMBER.find(text)?.groupValues?.get(1)
                        ?: NEW_NUMBER.find(text)?.groupValues?.get(1)
                }
                if (set != null && number != null) break
            }
            return set?.lowercase() to number?.trimStart('0')?.ifEmpty { "0" }
        }
    }
}
