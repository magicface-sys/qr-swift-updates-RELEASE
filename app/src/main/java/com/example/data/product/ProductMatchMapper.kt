package com.example.data.product

import com.example.domain.product.MatchConfidence
import com.example.domain.product.ProductMatch
import com.example.domain.product.ProductSearchResult
import com.example.domain.product.VisualIdentificationSummary

/** Turns a saved product into the card the Product Finder screens already know how to show. */
object ProductMatchMapper {

    const val STATUS_COMMUNITY = "Community database result"
    const val STATUS_USER = "User-entered"
    const val STATUS_OFFLINE = "Offline cached"

    fun statusLabel(product: ProductEntity, fromCache: Boolean): String = when {
        product.verification == Verification.USER_ENTERED -> STATUS_USER
        fromCache -> "$STATUS_OFFLINE (community database)"
        else -> STATUS_COMMUNITY
    }

    fun sourceLabel(sourceCode: String): String =
        if (sourceCode == SOURCE_USER) "Your entry" else FactsSource.fromCode(sourceCode)?.label ?: "Product database"

    fun toMatch(product: ProductEntity, fromCache: Boolean, stale: Boolean): ProductMatch {
        val status = statusLabel(product, fromCache) + if (stale) ", may be out of date" else ""
        val highlights = buildList {
            add("Barcode: ${product.barcode} (${product.barcodeFormat})")
            add("Manufacturer: ${product.manufacturer ?: "Not listed"}")
            product.quantity?.let { add("Quantity: $it") }
            product.countryOfOrigin?.let { add("Country of origin: $it") }
            add("MRP: ${product.mrp ?: "Not listed"}")
            add("Status: $status")
            product.license?.let { add("License: $it") }
        }
        return ProductMatch(
            id = "barcode_${product.barcode}",
            name = product.productName,
            brand = product.brand ?: "Brand not listed",
            code = product.barcode,
            category = product.category,
            description = buildList {
                product.brand?.let { add(it) }
                product.quantity?.let { add(it) }
                product.category?.let { add(it) }
            }.joinToString(" • "),
            imageUrl = product.imageUrl,
            sourceWebsiteName = sourceLabel(product.source),
            sourceUrl = product.sourceUrl ?: "https://world.openfoodfacts.org/product/${product.barcode}",
            priceHint = product.mrp,
            confidence = MatchConfidence.HIGH,
            matchStatusLabel = status,
            highlights = highlights
        )
    }

    fun toSearchResult(found: ProductLookupOutcome.Found): ProductSearchResult {
        val product = found.product
        val match = toMatch(product, found.fromCache, found.stale)
        val note = when {
            product.verification == Verification.USER_ENTERED -> "Saved on this phone from your own entry."
            found.fromCache && found.stale -> "Showing the copy saved on this phone. It could not be refreshed, so it may be out of date."
            found.fromCache -> "Loaded from this phone (works offline). Source: ${sourceLabel(product.source)}, a community database. Not verified by GS1."
            else -> "Source: ${sourceLabel(product.source)}, a community database. Not verified by GS1. Data licensed under ODbL."
        }
        return ProductSearchResult(
            summary = VisualIdentificationSummary(
                detectedName = product.productName,
                brand = product.brand ?: "",
                category = product.category,
                extractedCode = product.barcode,
                confidenceLabel = match.matchStatusLabel,
                recommendedQuery = listOfNotNull(product.brand, product.productName).joinToString(" "),
                usedVisualCloud = false,
                usedLocalOcr = false
            ),
            matches = listOf(match),
            sourceNote = note
        )
    }
}
