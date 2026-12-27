package com.example.domain.sku

import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuItemEntity
import com.example.data.sku.SkuSource
import com.example.data.sku.SkuSyncStatus
import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeValidator

data class CatalogParseResult(val items: List<SkuItemEntity>, val rejectedLines: List<String>, val invalidEanCount: Int)

/**
 * Reads the bundled `bigbasket_catalog.tsv` (from the user's BigBasket Master Catalog sheet). One product per
 * line, tab separated: sku, name, brand, company, zone, category, packType, units, packSize, diet, ean, mrp,
 * price, url. The EAN column is only trusted when it is 12-14 digits and passes the GS1 check digit; anything else is left out
 * rather than guessed.
 */
object BigBasketCatalogParser {

    private const val COLUMNS = 14

    fun parse(text: String, now: Long): CatalogParseResult {
        val items = LinkedHashMap<String, SkuItemEntity>()
        val rejected = ArrayList<String>()
        var invalidEans = 0
        for (raw in text.lineSequence()) {
            if (raw.isBlank() || raw.startsWith("#")) continue
            val f = raw.split('\t').map { it.trim() }
            val sku = f.getOrNull(0).orEmpty()
            val name = f.getOrNull(1).orEmpty()
            if (f.size < COLUMNS - 1 || !sku.all { it in '0'..'9' } || sku.length !in 4..14 || name.isEmpty() ||
                items.containsKey(sku)
            ) {
                rejected += raw
                continue
            }
            fun col(i: Int) = f.getOrNull(i)?.takeIf { it.isNotEmpty() }
            val zone = col(4)
            val eanRaw = col(10)
            val ean = eanRaw?.let {
                val check = BarcodeValidator.check(it)
                // 12-14 digits only: shorter values in that column are BigBasket SKU numbers, not barcodes.
                if (it.length in 12..14 && check is BarcodeCheck.Valid) check.canonical else { invalidEans++; null }
            }
            val packText = col(8)
            val pack = SkuNameParser.parsePack(packText.orEmpty())
            val mrp = col(11)?.let { m -> m.toDoubleOrNull()?.let { v -> if (v % 1.0 == 0.0) "Rs ${v.toLong()}" else "Rs $v" } }
            items[sku] = SkuItemEntity(
                sku = sku,
                productName = name,
                normalizedName = SkuText.normalize(name),
                brand = col(2),
                category = if (zone == "Fresh F&V") SkuCategory.FRUIT_VEG else SkuCategory.FMCG,
                stackingGroup = null,
                packSize = packText,
                packValue = pack.value,
                packUnit = pack.unit,
                organic = SkuNameParser.parse(name).organic,
                relatedEans = SkuItemEntity.joinEans(listOfNotNull(ean)),
                mrp = mrp,
                source = SkuSource.CATALOG,
                syncStatus = SkuSyncStatus.SEED,
                sourceUrl = col(13)?.takeIf { it.startsWith("https://") },
                createdAt = now,
                updatedAt = now,
                company = col(3),
                zone = zone,
                catalogCategory = col(5),
                packType = col(6)
            )
        }
        return CatalogParseResult(items.values.toList(), rejected, invalidEans)
    }
}
