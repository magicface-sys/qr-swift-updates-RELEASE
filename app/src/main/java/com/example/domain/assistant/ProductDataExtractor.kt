package com.example.domain.assistant

/** Facts read from a product photo (all on-device OCR / barcode results). */
data class ProductFacts(
    val name: String = "",
    val barcodes: List<String> = emptyList(),
    val skuOrModel: List<String> = emptyList(),
    val prices: List<String> = emptyList(),
    val weights: List<String> = emptyList(),
    val mfgDate: String? = null,
    val expiry: String? = null,
    val batch: String? = null,
    val fssai: String? = null,
    val rawText: String = ""
) {
    val isEmpty: Boolean
        get() = name.isBlank() && barcodes.isEmpty() && skuOrModel.isEmpty() && prices.isEmpty() &&
            weights.isEmpty() && mfgDate == null && expiry == null && batch == null && fssai == null
}

/** Pulls structured product data out of OCR text and answers questions about it. */
object ProductDataExtractor {

    private val price = Regex(
        "(?:MRP|M\\.R\\.P\\.?|PRICE|RS\\.?|\u20B9|INR)\\s*[:.\\-]?\\s*(?:INCL[^0-9]{0,25})?(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d{1,6}(?:[.,]\\d{1,2})?)",
        RegexOption.IGNORE_CASE
    )
    private val weight = Regex(
        "(?<![0-9.])(\\d{1,4}(?:[.,]\\d{1,2})?)\\s*(kg|gms?|g|ml|ltr|litres?|l|oz|lb)\\b",
        RegexOption.IGNORE_CASE
    )
    private val dateValue = "(\\d{1,2}[ .\\-][A-Z]{3,9}[ .\\-]?\\d{2,4}|\\d{1,2}[/.\\-]\\d{1,2}[/.\\-]\\d{2,4}|\\d{1,2}[/.\\-]\\d{2,4}|[A-Z]{3,9}[ .\\-]?\\d{2,4})"
    private val mfg = Regex("(?:MFG|MFD|PKD|MANUFACTURED|PACKED(?: ON)?)[^0-9A-Z]{0,8}$dateValue", RegexOption.IGNORE_CASE)
    private val exp = Regex("(?:EXP(?:IRY)?|USE BY|BEST BEFORE|BB)[^0-9A-Z]{0,8}$dateValue", RegexOption.IGNORE_CASE)
    private val batchRe = Regex("(?:BATCH(?: NO\\.?)?|B\\.?NO\\.?|LOT(?: NO\\.?)?)\\s*[:.\\-]?\\s*([A-Z0-9\\-]{3,15})", RegexOption.IGNORE_CASE)
    private val fssaiRe = Regex("FSSAI[^0-9]{0,20}(\\d{14})", RegexOption.IGNORE_CASE)
    private val skuRe = Regex(
        "(?:SKU|MODEL(?: NO\\.?)?|ITEM(?: NO\\.?| CODE)|MPN|PART(?: NO\\.?)?)\\s*[:.#\\-]?\\s*([A-Z0-9][A-Z0-9._\\-/]{2,24})",
        RegexOption.IGNORE_CASE
    )

    /** "1,299.00" -> "1299.00", "45,5" -> "45.5". */
    private fun normalizePrice(raw: String): String =
        if (Regex("^\\d{1,3}(,\\d{3})+(\\.\\d+)?$").matches(raw)) raw.replace(",", "") else raw.replace(',', '.')

    private val relativeExpiry = Regex("(?:BEST BEFORE|USE WITHIN|CONSUME WITHIN)\\s+(\\d{1,2}\\s*(?:MONTHS?|DAYS?|YEARS?)(?:\\s+FROM\\s+\\w+)?)", RegexOption.IGNORE_CASE)

    fun extract(ocrText: String, barcodes: List<String>, inferredName: String = ""): ProductFacts {
        val text = ocrText.replace(Regex("[ \\t]+"), " ")
        fun first(r: Regex) = r.find(text)?.groupValues?.get(1)?.trim()
        return ProductFacts(
            name = inferredName.trim(),
            barcodes = barcodes.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            skuOrModel = skuRe.findAll(text).map { it.groupValues[1].trim() }
                .filter { it.any(Char::isDigit) }.distinct().take(5).toList(),
            prices = price.findAll(text).map { "\u20B9" + normalizePrice(it.groupValues[1]) }.distinct().take(4).toList(),
            weights = weight.findAll(text).map { it.groupValues[1].replace(',', '.') + " " + it.groupValues[2].lowercase() }
                .distinct().take(4).toList(),
            mfgDate = first(mfg),
            expiry = first(exp) ?: first(relativeExpiry)?.lowercase(),
            batch = first(batchRe),
            fssai = first(fssaiRe),
            rawText = ocrText.trim()
        )
    }

    private fun has(q: String, vararg words: String) = words.any { w ->
        if (w.length <= 3) Regex("(?<![a-z])" + Regex.escape(w) + "(?![a-z])").containsMatchIn(q) else q.contains(w)
    }

    /** Answers a product question from the facts. Returns null when the question is not about a specific field. */
    fun answer(question: String, facts: ProductFacts): String? {
        val q = question.lowercase()
        if (facts.isEmpty) return "Photo mein product ka koi data (text ya barcode) nahi mila. Seedhi aur saaf photo try karein."
        val parts = ArrayList<String>()
        if (has(q, "price", "mrp", "rate", "kitne", "kitna", "cost", "daam")) {
            parts += if (facts.prices.isNotEmpty()) "Price/MRP: ${facts.prices.joinToString(", ")}" else "Price photo mein nahi dikha."
        }
        if (has(q, "expiry", "exp", "best before", "use by", "kab tak")) {
            parts += facts.expiry?.let { "Expiry: $it" } ?: "Expiry date nahi mili."
        }
        if (has(q, "mfg", "manufactur", "pack", "bana")) {
            parts += facts.mfgDate?.let { "Mfg/Packed: $it" } ?: "Manufacturing date nahi mili."
        }
        if (has(q, "weight", "wazan", "quantity", "net", "size", "ml", "gram")) {
            parts += if (facts.weights.isNotEmpty()) "Weight/Quantity: ${facts.weights.joinToString(", ")}" else "Weight nahi mila."
        }
        if (has(q, "barcode", "ean", "upc", "gtin")) {
            parts += if (facts.barcodes.isNotEmpty()) "Barcode: ${facts.barcodes.joinToString(", ")}" else "Barcode nahi mila."
        }
        if (has(q, "sku", "model", "part", "mpn", "item code")) {
            parts += if (facts.skuOrModel.isNotEmpty()) "SKU/Model: ${facts.skuOrModel.joinToString(", ")}" else "SKU/Model nahi mila."
        }
        if (has(q, "batch", "lot")) parts += facts.batch?.let { "Batch: $it" } ?: "Batch number nahi mila."
        if (has(q, "fssai", "licen")) parts += facts.fssai?.let { "FSSAI: $it" } ?: "FSSAI number nahi mila."
        if (parts.isEmpty()) return null
        return parts.joinToString("\n")
    }

    /** Everything that was found, as a readable summary. */
    fun summary(facts: ProductFacts): String {
        if (facts.isEmpty) return "Photo mein product ka koi data (text ya barcode) nahi mila. Seedhi aur saaf photo try karein."
        val lines = ArrayList<String>()
        if (facts.name.isNotBlank()) lines += "Product: ${facts.name}"
        if (facts.barcodes.isNotEmpty()) lines += "Barcode: ${facts.barcodes.joinToString(", ")}"
        if (facts.skuOrModel.isNotEmpty()) lines += "SKU/Model: ${facts.skuOrModel.joinToString(", ")}"
        if (facts.prices.isNotEmpty()) lines += "Price/MRP: ${facts.prices.joinToString(", ")}"
        if (facts.weights.isNotEmpty()) lines += "Weight/Quantity: ${facts.weights.joinToString(", ")}"
        facts.mfgDate?.let { lines += "Mfg/Packed: $it" }
        facts.expiry?.let { lines += "Expiry: $it" }
        facts.batch?.let { lines += "Batch: $it" }
        facts.fssai?.let { lines += "FSSAI: $it" }
        return lines.joinToString("\n")
    }
}
