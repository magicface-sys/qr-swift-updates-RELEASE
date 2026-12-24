package com.example.domain.sku

import com.example.data.sku.SkuItemEntity

enum class MatchKind { EXACT, ALL_WORDS, PARTIAL, FUZZY }

data class ScoredSku(val item: SkuItemEntity, val score: Int, val kind: MatchKind)

/**
 * Ranks catalogue rows against a typed or OCR'd product name. Case and punctuation never matter, "500g" equals
 * "500 g", and a word with one or two typos still matches when it is long enough to be unambiguous.
 */
object SkuSearchRanker {

    fun rank(query: String, items: List<SkuItemEntity>, limit: Int = 30): List<ScoredSku> {
        val normalizedQuery = SkuText.normalize(query)
        val words = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return items.mapNotNull { score(normalizedQuery, words, it) }
            .sortedWith(compareByDescending<ScoredSku> { it.score }.thenBy { it.item.productName.length })
            .take(limit)
    }

    private fun score(normalizedQuery: String, words: List<String>, item: SkuItemEntity): ScoredSku? {
        val name = item.normalizedName
        if (name == normalizedQuery) return ScoredSku(item, 1000, MatchKind.EXACT)
        val nameWords = name.split(' ').filter { it.isNotEmpty() }

        var matched = 0
        var fuzzy = 0
        var points = 0
        for (w in words) {
            when {
                nameWords.any { it == w } -> { matched++; points += 12 }
                nameWords.any { it.startsWith(w) } && w.length >= 2 -> { matched++; points += 8 }
                w.length >= 3 && name.contains(w) -> { matched++; points += 5 }
                w.length >= 5 && nameWords.any { withinTypos(w, it) } -> { matched++; fuzzy++; points += 3 }
            }
        }
        if (matched == 0) return null

        val kind = when {
            matched == words.size && fuzzy == 0 -> MatchKind.ALL_WORDS
            matched == words.size -> MatchKind.FUZZY
            else -> MatchKind.PARTIAL
        }
        // A partial match must cover at least half the words, otherwise one common word floods the list.
        if (kind == MatchKind.PARTIAL && matched * 2 < words.size) return null

        var total = points * 10 / words.size.coerceAtLeast(1) * matched.coerceAtLeast(1)
        if (kind == MatchKind.ALL_WORDS) total += 200
        if (name.startsWith(normalizedQuery)) total += 60
        // Fewer extra words in the name means a tighter match.
        total -= (nameWords.size - matched).coerceAtLeast(0)
        return ScoredSku(item, total, kind)
    }

    /** True when [a] and [b] differ by at most one typo (up to two for words of 8+ letters). */
    internal fun withinTypos(a: String, b: String): Boolean {
        val allowed = if (maxOf(a.length, b.length) >= 8) 2 else 1
        if (kotlin.math.abs(a.length - b.length) > allowed) return false
        return editDistance(a, b, allowed) <= allowed
    }

    private fun editDistance(a: String, b: String, cap: Int): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > cap) return cap + 1
            prev = cur
        }
        return prev[b.length]
    }
}
