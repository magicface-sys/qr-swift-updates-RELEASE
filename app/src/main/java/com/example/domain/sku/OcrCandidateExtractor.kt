package com.example.domain.sku

import com.example.domain.container.ContainerIdParser
import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeValidator

/** The three kinds of lookup in the hub. The screen detects the kind itself; this stays for insight logging. */
enum class DetectorMode(val label: String) {
    FRUIT_VEG("F/V SKU"),
    FMCG("FMCG / CF SKU"),
    BIN("Bin")
}

/** A run of digits found in text. [validGtin] says whether it passes the GS1 check digit. */
data class NumericCode(val digits: String, val validGtin: Boolean, val canonicalEan: String?)

data class ExtractedCandidates(
    /** Digit runs of 6 to 14 digits, in reading order. 8 digit codes may be an internal SKU or an EAN-8. */
    val numericCodes: List<NumericCode>,
    /** Warehouse bin or rack addresses such as F-01-A-1 (only bins that exist in the bin map). */
    val binCodes: List<String>,
    /** Container IDs found in the text. */
    val containerIds: List<String>,
    /** Cleaned lines that look like product names, best first. */
    val nameLines: List<String>,
    val mrp: String?,
    val batch: String?,
    val pack: ParsedPack
) {
    val isEmpty: Boolean
        get() = numericCodes.isEmpty() && binCodes.isEmpty() && containerIds.isEmpty() && nameLines.isEmpty()
}

/** What to look up first for the active detector. [reason] is shown to the user so the routing is never a mystery. */
data class RoutedQuery(val query: String, val reason: String)

/**
 * Turns noisy OCR text, barcode values and shared links into lookup candidates. Everything here is pure Kotlin and
 * deterministic; no network, no ML.
 */
object OcrCandidateExtractor {

    private const val MAX_NAME_LINES = 6

    private val digitRun = Regex("(?<![0-9])[0-9]{6,14}(?![0-9])")

    // Tokens made of digits plus look-alike letters (O for 0, I/l for 1, S for 5, B for 8) that OCR mixes up.
    private val digitLike = Regex("(?<![A-Za-z0-9])[0-9OoIlSB]{8,14}(?![A-Za-z0-9])")

    private val mrpRegex = Regex(
        "(?i)(?:\\bMRP\\b|\\bM\\.R\\.P\\.?|Rs\\.?|INR|\u20B9)\\s*[:.]?\\s*(?:incl[^0-9]{0,25})?([0-9]{1,6}(?:\\.[0-9]{1,2})?)"
    )
    private val batchRegex = Regex("(?i)\\bbatch\\s*(?:no\\.?|number)?\\s*[:#.-]?\\s*([A-Z0-9][A-Z0-9-]{2,19})")
    private val priceOnlyLine = Regex("^[\\s\u20B9Rs.INR:0-9,/-]+$", RegexOption.IGNORE_CASE)
    private val noiseWords = listOf(
        "ingredients", "nutrition", "manufactured", "marketed", "best before", "use by", "fssai", "customer care",
        "net qty", "net wt", "net weight", "batch", "mfg", "exp", "mrp", "price", "scan", "www.", "http", "email",
        "veg", "non veg", "pack of"
    )

    fun extract(text: String, scannedBarcodes: List<String> = emptyList()): ExtractedCandidates {
        val cleaned = ContainerIdParser.joinWrappedLines(text)
            .replace('\u00A0', ' ')
            .replace(Regex("[\\t\\u200B]+"), " ")

        // 1. Digit runs: barcodes the camera read come first, then anything printed in the text.
        val codes = LinkedHashMap<String, NumericCode>()
        fun addCode(raw: String) {
            val digits = BarcodeValidator.clean(raw)
            if (digits.length !in 6..14 || digits.any { it !in '0'..'9' } || codes.containsKey(digits)) return
            val check = BarcodeValidator.check(digits)
            codes[digits] = if (check is BarcodeCheck.Valid) NumericCode(digits, true, check.canonical)
            else NumericCode(digits, false, null)
        }
        scannedBarcodes.forEach(::addCode)
        digitRun.findAll(cleaned).forEach { addCode(it.value) }
        digitLike.findAll(cleaned).forEach { m ->
            val fixed = fixDigitLookalikes(m.value)
            // Only trust a repaired token when most of it was already digits, so words are never turned into codes.
            if (m.value.count { it.isDigit() } >= m.value.length - 2) addCode(fixed)
        }

        // 2. Bin locations and container IDs.
        val upper = cleaned.uppercase()
        val bins = LinkedHashSet<String>(BinLocations.findIn(upper))
        val containers = ContainerIdParser.parse(cleaned).ids

        // 3. Commercial details.
        val mrp = mrpRegex.find(cleaned)?.groupValues?.get(1)
        val batch = batchRegex.find(upper)?.groupValues?.get(1)
        val pack = SkuNameParser.parsePack(cleaned)

        // 4. Product name lines.
        val binSet = bins
        val nameLines = cleaned.lines()
            .map { it.trim().trim('|', '*', '~', '_', '"') }
            .filter { line -> isNameLine(line, binSet, containers) }
            .map { it.replace(Regex("\\s{2,}"), " ") }
            .distinct()
            .sortedByDescending { nameScore(it) }
            .take(MAX_NAME_LINES)

        return ExtractedCandidates(
            numericCodes = codes.values.toList(),
            binCodes = bins.toList(),
            containerIds = containers,
            nameLines = nameLines,
            mrp = mrp,
            batch = batch,
            pack = pack
        )
    }

    /** Picks the first thing to look up for the active detector. Returns null when nothing usable was found. */
    fun route(mode: DetectorMode, c: ExtractedCandidates): RoutedQuery? {
        val sku = c.numericCodes.firstOrNull { it.digits.length == 8 && !it.validGtin }
            ?: c.numericCodes.firstOrNull { it.digits.length == 8 }
        val ean = c.numericCodes.firstOrNull { it.validGtin && it.digits.length >= 12 }
            ?: c.numericCodes.firstOrNull { it.validGtin }
        val name = c.nameLines.firstOrNull()
        return when (mode) {
            DetectorMode.FRUIT_VEG -> when {
                sku != null -> RoutedQuery(sku.digits, "SKU code found in the image")
                name != null -> RoutedQuery(name, "Product name found in the image")
                ean != null -> RoutedQuery(ean.digits, "Barcode found in the image")
                else -> null
            }
            DetectorMode.FMCG -> when {
                ean != null -> RoutedQuery(ean.digits, "Barcode found in the image")
                sku != null -> RoutedQuery(sku.digits, "SKU code found in the image")
                name != null -> RoutedQuery(name, "Product name found in the image")
                else -> null
            }
            DetectorMode.BIN -> when {
                c.binCodes.isNotEmpty() -> RoutedQuery(c.binCodes.first(), "Bin location found in the image")
                sku != null -> RoutedQuery(sku.digits, "SKU code found in the image")
                ean != null -> RoutedQuery(ean.digits, "Barcode found in the image")
                else -> null
            }
        }
    }

    /**
     * One screen for container, bin and SKU: decides from what was found. Container IDs are handled by the
     * caller (they are not looked up), so this returns null for them. Otherwise bin, then barcode, then an
     * 8-digit SKU, then a product name.
     */
    fun routeAuto(c: ExtractedCandidates): RoutedQuery? {
        if (c.containerIds.isNotEmpty()) return null
        c.binCodes.firstOrNull()?.let { return RoutedQuery(it, "Bin location found in the image") }
        val ean = c.numericCodes.firstOrNull { it.validGtin && it.digits.length >= 12 }
        val sku = c.numericCodes.firstOrNull { it.digits.length == 8 && !it.validGtin }
        val anyValid = c.numericCodes.firstOrNull { it.validGtin }
        val any8 = c.numericCodes.firstOrNull { it.digits.length == 8 }
        return when {
            ean != null -> RoutedQuery(ean.digits, "Barcode found in the image")
            sku != null -> RoutedQuery(sku.digits, "SKU code found in the image")
            anyValid != null -> RoutedQuery(anyValid.digits, "Barcode found in the image")
            any8 != null -> RoutedQuery(any8.digits, "SKU code found in the image")
            c.nameLines.isNotEmpty() -> RoutedQuery(c.nameLines.first(), "Product name found in the image")
            else -> null
        }
    }

    /**
     * Understands text shared into the app (ACTION_SEND): a bare code, a product name, or a product link. For a
     * link, the search words come from the address itself; the page is never fetched.
     */
    fun queryFromSharedText(shared: String): String {
        val text = shared.trim()
        val url = Regex("https?://[^\\s]+").find(text)?.value ?: return text.take(200)
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return text.take(200)

        val params = (uri.rawQuery ?: "").split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i) to runCatching {
                java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
            }.getOrDefault("")
        }.toMap()
        params["q"]?.takeIf { it.isNotBlank() }?.let { return it.take(200) }
        params["query"]?.takeIf { it.isNotBlank() }?.let { return it.take(200) }

        // Slug such as /pd/10000047/fresho-beetroot-300-g or /product/nutella-hazelnut-spread/p/123.
        val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
        val code = segments.firstOrNull { seg -> seg.all { it.isDigit() } && seg.length in 8..14 }
        if (code != null) return code
        val slug = segments
            .filter { seg -> seg.any { it.isLetter() } && seg.contains('-') }
            .maxByOrNull { it.length }
        return slug?.replace('-', ' ')?.replace('_', ' ')?.trim()?.take(200).orEmpty()
    }

    internal fun fixDigitLookalikes(token: String): String = buildString {
        for (c in token) {
            append(
                when (c) {
                    'O', 'o' -> '0'
                    'I', 'l' -> '1'
                    'S' -> '5'
                    'B' -> '8'
                    else -> c
                }
            )
        }
    }

    private fun isNameLine(line: String, bins: Set<String>, containers: List<String>): Boolean {
        if (line.length !in 3..80) return false
        val letters = line.count { it.isLetter() }
        if (letters < 3 || letters * 2 < line.length - line.count { it == ' ' }) return false
        if (priceOnlyLine.matches(line)) return false
        val lower = line.lowercase()
        if (noiseWords.any { lower.startsWith(it) }) return false
        val upper = line.uppercase()
        if (bins.any { upper.contains(it) } || containers.any { upper.contains(it) }) return false
        return true
    }

    /** Longer, mixed-case lines with a weight on them are most likely the product title. */
    private fun nameScore(line: String): Int {
        var s = minOf(line.length, 40)
        if (SkuNameParser.parsePack(line).packSize != null) s += 15
        if (line.lowercase().contains("fresho")) s += 25
        if (line.any { it.isLowerCase() } && line.any { it.isUpperCase() }) s += 5
        return s
    }
}
