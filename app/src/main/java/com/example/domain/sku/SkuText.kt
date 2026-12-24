package com.example.domain.sku

import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuItemEntity
import com.example.data.sku.SkuSource
import com.example.data.sku.SkuSyncStatus

/** Text helpers shared by the seed loader, the search and the OCR cleaner. */
object SkuText {

    private val nonAlnum = Regex("[^a-z0-9]+")
    private val digitThenLetter = Regex("(?<=[0-9])(?=[a-z])")

    /** Lower case, no punctuation, "500g" and "500 g" the same, single spaces. */
    fun normalize(text: String): String {
        val lower = text.lowercase()
        val split = digitThenLetter.replace(lower, " ")
        return nonAlnum.replace(split, " ").trim()
    }

    /** Words worth searching on: at least two characters, no repeats, order kept. */
    fun tokens(text: String): List<String> =
        normalize(text).split(' ').filter { it.length >= 2 }.distinct()

    /** Keeps only digits. */
    fun digitsOnly(text: String): String = text.filter { it.isDigit() }
}

data class ParsedPack(
    val packSize: String?,
    val value: Double?,
    val unit: String?
)

data class ParsedSkuName(
    val brand: String?,
    val organic: Boolean,
    val pack: ParsedPack
)

/** Reads brand, organic flag and pack size out of a catalogue name such as "fresho! Beetroot 300 g". */
object SkuNameParser {

    private val knownBrands = listOf("fresho!", "Hoovu Fresh")

    // First "number unit" pair wins: "1 pc (approx. 400 to 600 g)" is 1 pc, "500 g (Approx. 3-4 pcs)" is 500 g.
    private val packRegex = Regex(
        "(?<![\\w.])(\\d+(?:\\.\\d+)?)\\s*(kg|g|ml|l|pcs|pc|pack|ft)(?![A-Za-z])",
        RegexOption.IGNORE_CASE
    )
    private val organicRegex = Regex("\\borganic(?:ally)?\\b", RegexOption.IGNORE_CASE)

    fun parse(name: String): ParsedSkuName {
        val trimmed = name.trim()
        val brand = knownBrands.firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
        return ParsedSkuName(brand, organicRegex.containsMatchIn(trimmed), parsePack(trimmed))
    }

    fun parsePack(text: String): ParsedPack {
        val m = packRegex.find(text) ?: return ParsedPack(null, null, null)
        val value = m.groupValues[1].toDoubleOrNull()
        val unit = when (m.groupValues[2].lowercase()) {
            "pcs", "pc" -> "pc"
            else -> m.groupValues[2].lowercase()
        }
        val shownValue = value?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
        return ParsedPack(packSize = shownValue?.let { "$it $unit" }, value = value, unit = unit)
    }
}

data class SeedParseResult(val items: List<SkuItemEntity>, val rejectedLines: List<String>)

/** Reads the bundled `sku_seed.txt`: one `SKU | Product name | Stacking group` row per line, `#` for comments. */
object SkuSeedParser {

    private val row = Regex("^(\\d{6,14})\\s*\\|\\s*(.+?)\\s*\\|\\s*([A-Za-z_]+)\\s*$")

    fun parse(text: String, now: Long): SeedParseResult {
        val items = LinkedHashMap<String, SkuItemEntity>()
        val rejected = ArrayList<String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val m = row.matchEntire(line)
            if (m == null) {
                rejected += line
                continue
            }
            val sku = m.groupValues[1]
            if (items.containsKey(sku)) {
                rejected += line
                continue
            }
            val name = m.groupValues[2]
            val parsed = SkuNameParser.parse(name)
            items[sku] = SkuItemEntity(
                sku = sku,
                productName = name,
                normalizedName = SkuText.normalize(name),
                brand = parsed.brand,
                category = SkuCategory.FRUIT_VEG,
                stackingGroup = m.groupValues[3],
                packSize = parsed.pack.packSize,
                packValue = parsed.pack.value,
                packUnit = parsed.pack.unit,
                organic = parsed.organic,
                relatedEans = "",
                mrp = null,
                source = SkuSource.SEED,
                syncStatus = SkuSyncStatus.SEED,
                sourceUrl = null,
                createdAt = now,
                updatedAt = now
            )
        }
        return SeedParseResult(items.values.toList(), rejected)
    }
}
