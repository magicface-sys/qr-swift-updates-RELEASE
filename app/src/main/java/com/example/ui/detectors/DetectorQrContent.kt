package com.example.ui.detectors

import com.example.data.sku.SkuItemView
import com.example.data.sku.SkuLookupResult

/** Turns what the user searched (and what was found) into the text that goes inside a QR code. */
object DetectorQrContent {

    fun forItem(item: SkuItemView): String = buildList {
        add(item.name)
        add("${item.keyKind}: ${item.key}")
        item.brand?.takeIf { it.isNotBlank() }?.let { add("Brand: $it") }
        item.packSize?.takeIf { it.isNotBlank() }?.let { add("Pack: $it") }
        item.mrp?.takeIf { it.isNotBlank() }?.let { add("MRP: $it") }
        if (item.relatedEans.isNotEmpty()) add("EAN: ${item.relatedEans.take(3).joinToString(", ")}")
        if (item.bins.isNotEmpty()) add("Bin: ${item.bins.take(3).joinToString(", ")}")
    }.joinToString("\n")

    /**
     * Best QR text for the current search. Uses the found information when there is some,
     * and otherwise the typed code itself. Returns null when there is nothing to encode.
     */
    fun build(query: String, result: SkuLookupResult?): String? {
        val q = query.trim()
        val fromResult = when (result) {
            is SkuLookupResult.Found -> forItem(result.item)
            is SkuLookupResult.Candidates -> result.matches.singleOrNull()?.let { forItem(it.item) }
            is SkuLookupResult.BinContents ->
                if (result.items.isEmpty()) null
                else "Bin ${result.binCode}\n" + result.items.joinToString("\n") { it.label?.takeIf { l -> l.isNotBlank() } ?: it.itemKey }
            else -> null
        }
        return fromResult ?: q.takeIf { it.isNotEmpty() }
    }
}
