package com.example.data.product

import com.example.domain.assistant.OnlineLookupResult
import com.example.domain.assistant.OnlineProductLookup
import com.example.domain.assistant.VerifiedProduct

/** Connects the assistant to the existing local-first Open Facts lookup (saved copy first, then the 4 free databases). */
class OpenFactsProductLookup(private val repository: ProductIntelligenceRepository) : OnlineProductLookup {

    override suspend fun lookup(barcode: String): OnlineLookupResult =
        when (val outcome = repository.lookup(barcode)) {
            is ProductLookupOutcome.Found -> {
                val p = outcome.product
                OnlineLookupResult.Found(
                    VerifiedProduct(
                        barcode = p.barcode,
                        name = p.productName,
                        brand = p.brand,
                        quantity = p.quantity,
                        category = p.category,
                        countryOfOrigin = p.countryOfOrigin,
                        sourceLabel = FactsSource.fromCode(p.source)?.label ?: p.source,
                        sourceUrl = p.sourceUrl,
                        fromCache = outcome.fromCache
                    )
                )
            }
            is ProductLookupOutcome.NotFound -> OnlineLookupResult.NotFound(outcome.barcode)
            is ProductLookupOutcome.InvalidBarcode -> OnlineLookupResult.InvalidBarcode(outcome.reason)
            is ProductLookupOutcome.Unavailable -> OnlineLookupResult.Unavailable(outcome.message)
        }
}
