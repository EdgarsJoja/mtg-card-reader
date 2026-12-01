package com.mtgreader.scan

import java.text.Normalizer

/** Result of matching OCR text against the card-name index. */
data class NameMatch(val name: String, val score: Double)

/**
 * In-memory fuzzy index over all known English card names.
 *
 * Lookup: exact normalized hit first, then trigram candidate retrieval followed by
 * Levenshtein scoring of the best candidates. Split / double-faced cards ("A // B")
 * are indexed under the full name and under each face, all resolving to the full name.
 */
class NameIndex(names: Collection<String>) {

    private val keys: Array<String>
    private val canonical: Array<String>
    private val exact: HashMap<String, Int>
    private val postings: HashMap<String, IntArray>

    init {
        val keyList = ArrayList<String>(names.size * 2)
        val canonList = ArrayList<String>(names.size * 2)
        val seen = HashSet<String>()
        fun add(key: String, name: String) {
            if (key.length < 2 || !seen.add(key)) return
            keyList += key
            canonList += name
        }
        // Full names first so a real card ("Lightning Bolt") always wins over a face of another
        // card with the same face name ("Emeritus of Conflict // Lightning Bolt").
        for (name in names) add(normalize(name), name)
        for (name in names) {
            if (name.contains("//")) name.split("//").forEach { add(normalize(it), name) }
        }
        keys = keyList.toTypedArray()
        canonical = canonList.toTypedArray()
        exact = HashMap<String, Int>(keys.size * 2).apply { keys.forEachIndexed { i, k -> put(k, i) } }

        val tmp = HashMap<String, MutableList<Int>>()
        keys.forEachIndexed { i, k -> trigrams(k).forEach { tmp.getOrPut(it) { ArrayList() }.add(i) } }
        postings = HashMap<String, IntArray>(tmp.size * 2).apply {
            tmp.forEach { (t, l) -> put(t, l.toIntArray()) }
        }
    }

    /**
     * Matches a single OCR line. Short trailing junk tokens are dropped progressively because
     * mana symbols to the right of the title are often read as stray characters ("Sol Ring @1").
     */
    fun match(raw: String, threshold: Double = DEFAULT_THRESHOLD): NameMatch? {
        val tokens = normalize(raw).split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (tokens.isEmpty()) return null
        var best: NameMatch? = null
        while (true) {
            val q = tokens.joinToString(" ")
            if (q.length < MIN_QUERY_LENGTH) break
            val m = matchNormalized(q)
            if (m != null && (best == null || m.score > best.score)) best = m
            if ((best?.score ?: 0.0) >= 1.0 || tokens.size < 2 || !isJunkToken(tokens.last())) break
            tokens.removeAt(tokens.lastIndex)
        }
        return best?.takeIf { it.score >= threshold }
    }

    private fun isJunkToken(t: String) = t.length <= 2 || t.any { it.isDigit() }

    /**
     * Top [limit] distinct card names for an OCR line, best first. Used for "Did you mean…?"
     * suggestions when a committed match was not confident.
     */
    fun candidates(raw: String, limit: Int = 3): List<NameMatch> {
        val tokens = normalize(raw).split(' ').filter { it.isNotEmpty() }.toMutableList()
        val best = HashMap<String, Double>()
        while (tokens.isNotEmpty()) {
            val q = tokens.joinToString(" ")
            if (q.length < MIN_QUERY_LENGTH) break
            for ((idx, score) in scored(q)) {
                val name = canonical[idx]
                if (score > (best[name] ?: 0.0)) best[name] = score
            }
            if (tokens.size < 2 || !isJunkToken(tokens.last())) break
            tokens.removeAt(tokens.lastIndex)
        }
        return best.entries.sortedByDescending { it.value }.take(limit).map { NameMatch(it.key, it.value) }
    }

    /**
     * Type-ahead search for manual adding: names starting with the query first, then names with a
     * word starting with it, then fuzzy matches. Shorter names rank first within a group.
     */
    fun search(query: String, limit: Int = 20): List<String> {
        val q = normalize(query)
        if (q.length < 2) return emptyList()
        val prefix = LinkedHashSet<String>()
        val word = LinkedHashSet<String>()
        val wordNeedle = " $q"
        for (i in keys.indices) {
            val k = keys[i]
            when {
                k.startsWith(q) -> prefix += canonical[i]
                k.contains(wordNeedle) -> word += canonical[i]
            }
        }
        val out = LinkedHashSet<String>()
        prefix.sortedWith(compareBy({ it.length }, { it })).forEach { if (out.size < limit) out += it }
        word.sortedWith(compareBy({ it.length }, { it })).forEach { if (out.size < limit) out += it }
        if (out.size < limit && q.length >= MIN_QUERY_LENGTH) {
            candidates(q, limit).filter { it.score >= 0.6 }.forEach { if (out.size < limit) out += it.name }
        }
        return out.toList()
    }

    private fun matchNormalized(q: String): NameMatch? {
        exact[q]?.let { return NameMatch(canonical[it], 1.0) }
        val (idx, score) = scored(q).maxByOrNull { it.second } ?: return null
        return NameMatch(canonical[idx], score)
    }

    /** Candidate key indices with their similarity to normalized query [q]. */
    private fun scored(q: String): List<Pair<Int, Double>> {
        exact[q]?.let { return listOf(it to 1.0) + fuzzy(q).filter { (i, _) -> i != it } }
        return fuzzy(q)
    }

    private fun fuzzy(q: String): List<Pair<Int, Double>> {
        val grams = trigrams(q)
        if (grams.isEmpty()) return emptyList()
        val counts = HashMap<Int, Int>()
        for (g in grams) {
            val list = postings[g] ?: continue
            for (idx in list) counts[idx] = (counts[idx] ?: 0) + 1
        }
        if (counts.isEmpty()) return emptyList()
        val minShared = maxOf(1, grams.size / 3)
        return counts.entries
            .filter { it.value >= minShared }
            .sortedByDescending { it.value }
            .take(MAX_CANDIDATES)
            .mapNotNull { (idx, _) ->
                val key = keys[idx]
                // Cheap length pre-filter: big length differences can't score well.
                if (kotlin.math.abs(key.length - q.length) > maxOf(key.length, q.length) / 2) null
                else idx to similarity(q, key)
            }
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.8
        private const val MIN_QUERY_LENGTH = 3
        private const val MAX_CANDIDATES = 25
        private val DIACRITICS = Regex("\\p{Mn}+")
        private val NON_ALNUM = Regex("[^a-z0-9 ]")
        private val SPACES = Regex("\\s+")

        fun normalize(s: String): String {
            val noAccents = DIACRITICS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")
            val lower = noAccents.lowercase().replace('-', ' ').replace("’", "").replace("'", "")
            return SPACES.replace(NON_ALNUM.replace(lower, ""), " ").trim()
        }

        fun trigrams(s: String): Set<String> {
            val padded = " $s "
            if (padded.length < 3) return emptySet()
            val out = HashSet<String>(padded.length)
            for (i in 0..padded.length - 3) out += padded.substring(i, i + 3)
            return out
        }

        /** 1 - normalized (OCR-weighted) Levenshtein distance. */
        fun similarity(a: String, b: String): Double {
            if (a == b) return 1.0
            val maxLen = maxOf(a.length, b.length)
            if (maxLen == 0) return 1.0
            return 1.0 - levenshtein(a, b) / maxLen
        }

        /** Character pairs OCR commonly confuses; substituting them is cheap. */
        private val CONFUSABLE = setOf(
            "1l", "1i", "li", "0o", "5s", "8b", "6g", "2z", "un", "ce", "co", "rn", "vy", "hb",
        ).flatMap { listOf(it, it.reversed()) }.toHashSet()

        private fun subCost(x: Char, y: Char): Double = when {
            x == y -> 0.0
            "$x$y" in CONFUSABLE -> 0.4
            else -> 1.0
        }

        fun levenshtein(a: String, b: String): Double {
            var prev = DoubleArray(b.length + 1) { it.toDouble() }
            var cur = DoubleArray(b.length + 1)
            for (i in 1..a.length) {
                cur[0] = i.toDouble()
                for (j in 1..b.length) {
                    cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + subCost(a[i - 1], b[j - 1]))
                }
                val t = prev; prev = cur; cur = t
            }
            return prev[b.length]
        }
    }
}
