package com.example.domain.product

/**
 * Three first-class ways to find products in Product Finder:
 * 1. Scan to Select (Camera / Gallery visual search + OCR + barcode detection)
 * 2. Manual Barcode / EAN / UPC / GTIN / SKU lookup
 * 3. Search by Product Name
 */
enum class ProductSearchMode(val label: String) {
    SCAN_TO_SELECT("Scan to Select"),
    BARCODE_SKU("Barcode / SKU"),
    PRODUCT_NAME("Product Name")
}

/**
 * Normalized bounding box in [0f..1f] relative to the analyzed image dimensions
 * so Compose can draw crisp highlight overlays around detected text & barcodes.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class DetectedTextBlock(
    val text: String,
    val bounds: NormalizedRect?
)

data class DetectedProductBarcode(
    val rawValue: String,
    val formatLabel: String,
    val isProductCode: Boolean,
    val bounds: NormalizedRect?
)

/**
 * Result of strictly on-device ML Kit Text Recognition + ML Kit Barcode Scanning.
 */
data class LocalScanExtraction(
    val textBlocks: List<DetectedTextBlock> = emptyList(),
    val barcodes: List<DetectedProductBarcode> = emptyList(),
    val primaryBarcode: DetectedProductBarcode? = null,
    val extractedCodeHint: String? = null,
    val inferredProductName: String = ""
) {
    val combinedOcrText: String
        get() = textBlocks.joinToString("\n") { it.text }.trim()

    val hasAnyDetection: Boolean
        get() = textBlocks.isNotEmpty() || barcodes.isNotEmpty()
}

enum class MatchConfidence(val label: String) {
    VERIFIED_BARCODE("Exact Barcode Match"),
    HIGH("High Match"),
    MEDIUM("Likely Match"),
    LOW("Visual Candidate")
}

data class ProductMatch(
    val id: String,
    val name: String,
    val brand: String,
    val model: String? = null,
    val code: String? = null,
    val category: String? = null,
    val description: String = "",
    val imageUrl: String? = null,
    val sourceWebsiteName: String,
    val sourceUrl: String,
    val priceHint: String? = null,
    val confidence: MatchConfidence = MatchConfidence.MEDIUM,
    val matchStatusLabel: String = confidence.label,
    val highlights: List<String> = emptyList(),
    /** Image copy saved on the phone (set for products answered from the saved list). */
    val localImagePath: String? = null
)

data class VisualIdentificationSummary(
    val detectedName: String,
    val brand: String,
    val model: String? = null,
    val category: String? = null,
    val extractedCode: String? = null,
    val packagingDetails: String? = null,
    val confidenceLabel: String = "Likely Match",
    val recommendedQuery: String = detectedName,
    val usedVisualCloud: Boolean = false,
    val usedLocalOcr: Boolean = true
)

data class ProductSearchResult(
    val summary: VisualIdentificationSummary?,
    val matches: List<ProductMatch>,
    val sourceNote: String? = null,
    /** True when the answer came from this phone instead of an online request. */
    val fromCache: Boolean = false,
    /** When the saved copy was last updated (null for a fresh online answer). */
    val cachedAt: Long? = null,
    /** True when the saved copy is older than the refresh setting and could not be refreshed. */
    val stale: Boolean = false
)

enum class GoogleLensAvailability(val isAvailable: Boolean, val statusLabel: String) {
    STANDALONE_LENS(true, "Google Lens Ready"),
    GOOGLE_APP_LENS(true, "Google App Lens Ready"),
    UNAVAILABLE(false, "Built-in Visual Search Active")
}
