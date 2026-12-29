package com.example.domain.qr

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** A bag size such as Small (CBS). Its ID is the prefix, a dash and [digits] digits that change on every refresh. */
data class BagType(val label: String, val prefix: String, val digits: Int = 9)

/**
 * A picking list such as Container or Gel pad. IDs are [prefix] followed by a number of [digits] digits between
 * [from] and [to]. When [catalogue] has entries, the QR codes are made from that list instead of generated numbers.
 */
data class PickingGroup(
    val id: String,
    val label: String,
    val prefix: String,
    val digits: Int,
    val from: Long,
    val to: Long,
    val consecutive: Boolean = false,
    val catalogue: List<String> = emptyList()
)

/** Everything the person can change in Picking Acc. Saved on this phone only. */
data class PickingConfig(
    val bagsLabel: String = "BB NOW/Slot",
    val bags: List<BagType>,
    val groups: List<PickingGroup>
) {
    fun toJson(): String = JSONObject().apply {
        put("bagsLabel", bagsLabel)
        put("bags", JSONArray(bags.map { JSONObject().put("label", it.label).put("prefix", it.prefix).put("digits", it.digits) }))
        put("groups", JSONArray(groups.map {
            JSONObject().put("id", it.id).put("label", it.label).put("prefix", it.prefix).put("digits", it.digits)
                .put("from", it.from).put("to", it.to).put("consecutive", it.consecutive)
                .put("catalogue", JSONArray(it.catalogue))
        }))
    }.toString()

    companion object {
        const val MAX_BAGS = 8
        const val MAX_GROUPS = 10
        const val MAX_CATALOGUE = 200
        const val MAX_SHOWN = 60

        /** The app's own set, exactly what Picking Acc. showed before it could be changed. */
        val DEFAULT = PickingConfig(
            bags = listOf(BagType("Small", "CBS"), BagType("Medium", "CBM"), BagType("Large", "CBL")),
            groups = listOf(
                PickingGroup("container", "Container", "BNO1-PO", 2, 1, 99),
                PickingGroup("insulated", "Insulated bag", "GP25-IN-IBG-E", 4, 1000, 9999),
                PickingGroup("basket", "Basket", "BKT-", 10, 1, 99_999, consecutive = true),
                PickingGroup("gelpad", "Gel pad", "PCM-BLU-SM-D", 4, 1000, 9999)
            )
        )

        /** Reads saved text; anything unreadable falls back to the default so Picking Acc. never breaks. */
        fun fromJson(text: String?): PickingConfig {
            if (text.isNullOrBlank()) return DEFAULT
            return runCatching {
                val o = JSONObject(text)
                val bags = o.optJSONArray("bags")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { b -> cleanBag(BagType(b.optString("label"), b.optString("prefix"), b.optInt("digits", 9))) } }
                } ?: emptyList()
                val groups = o.optJSONArray("groups")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        a.optJSONObject(i)?.let { g ->
                            cleanGroup(
                                PickingGroup(
                                    g.optString("id"), g.optString("label"), g.optString("prefix"), g.optInt("digits", 4),
                                    g.optLong("from", 1), g.optLong("to", 9999), g.optBoolean("consecutive"),
                                    g.optJSONArray("catalogue")?.let { c -> (0 until c.length()).map { c.optString(it) } } ?: emptyList()
                                )
                            )
                        }
                    }
                } ?: emptyList()
                PickingConfig(cleanLabel(o.optString("bagsLabel")) ?: "BB NOW/Slot", bags.take(MAX_BAGS), groups.take(MAX_GROUPS))
            }.getOrDefault(DEFAULT)
        }

        fun cleanLabel(raw: String): String? = raw.trim().take(24).takeIf { it.isNotEmpty() }

        private fun cleanPrefix(raw: String, allowTrailingDash: Boolean): String? {
            val p = raw.trim().uppercase()
            val ok = p.length in 1..24 && p.all { it in 'A'..'Z' || it in '0'..'9' || it == '-' }
            if (!ok) return null
            return if (allowTrailingDash) p else p.trimEnd('-').takeIf { it.isNotEmpty() }
        }

        fun cleanBag(b: BagType): BagType? {
            val label = cleanLabel(b.label) ?: return null
            val prefix = cleanPrefix(b.prefix, false) ?: return null
            return BagType(label, prefix, b.digits.coerceIn(1, 12))
        }

        fun cleanGroup(g: PickingGroup): PickingGroup? {
            val label = cleanLabel(g.label) ?: return null
            val prefix = cleanPrefix(g.prefix, true) ?: return null
            val digits = g.digits.coerceIn(1, 12)
            var max = 1L
            repeat(digits) { max *= 10 }
            val to = g.to.coerceIn(0, max - 1)
            val from = g.from.coerceIn(0, to)
            val cat = g.catalogue.map { it.trim().uppercase().take(48) }.filter { it.isNotEmpty() }.distinct().take(MAX_CATALOGUE)
            return PickingGroup(g.id.ifBlank { label.lowercase().filter { it.isLetterOrDigit() } + "_" + Random.nextInt(1000, 9999) },
                label, prefix, digits, from, to, g.consecutive, cat)
        }
    }
}

object PickingGen {
    private const val SAMPLE_DIGITS = "6547644561234"

    fun bagSample(b: BagType): String = "${b.prefix}-${SAMPLE_DIGITS.take(b.digits)}"

    /** Same letters, new digits that never start with 0. */
    fun bagId(b: BagType, random: Random = Random.Default): String {
        val first = random.nextInt(1, 10)
        val rest = (1 until b.digits).joinToString("") { random.nextInt(0, 10).toString() }
        return "${b.prefix}-$first$rest"
    }

    fun bagRefresh(b: BagType, current: String, random: Random = Random.Default): String {
        if (b.digits == 1) return current
        var next = bagId(b, random)
        while (next == current) next = bagId(b, random)
        return next
    }

    fun format(g: PickingGroup, number: Long): String = g.prefix + number.toString().padStart(g.digits, '0')

    /** The IDs to show as QR codes: the person's own list when there is one, otherwise a new set of [count]. */
    fun batch(g: PickingGroup, count: Int = 6, random: Random = Random.Default): List<String> {
        if (g.catalogue.isNotEmpty()) return g.catalogue.take(PickingConfig.MAX_SHOWN)
        val span = g.to - g.from + 1
        val n = minOf(count.toLong(), span).toInt()
        if (g.consecutive) {
            val start = g.from + (if (span - n + 1 > 0) random.nextLong(span - n + 1) else 0L)
            return (0 until n).map { format(g, start + it) }
        }
        val out = LinkedHashSet<String>()
        while (out.size < n) out.add(format(g, g.from + random.nextLong(span)))
        return out.toList()
    }
}
