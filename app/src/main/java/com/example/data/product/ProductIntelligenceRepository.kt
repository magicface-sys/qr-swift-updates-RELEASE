package com.example.data.product

import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeSymbology
import com.example.domain.product.barcode.BarcodeValidator
import kotlinx.coroutines.CancellationException

sealed interface ProductLookupOutcome {
    /**
     * @property fromCache true when the answer came from the phone (offline or still fresh).
     * @property stale true when the saved copy is older than the cache lifetime and could not be refreshed.
     */
    data class Found(
        val product: ProductEntity,
        val sources: List<ProductSourceEntity>,
        val fromCache: Boolean,
        val stale: Boolean = false
    ) : ProductLookupOutcome

    /** The barcode is valid but none of the Open Facts databases has it. This is not an invalid barcode. */
    data class NotFound(val barcode: String, val symbology: BarcodeSymbology) : ProductLookupOutcome

    data class InvalidBarcode(val reason: String) : ProductLookupOutcome

    /** Lookup could not finish (offline, rate limited, server trouble) and nothing is saved for this barcode. */
    data class Unavailable(val message: String) : ProductLookupOutcome
}

/** Fields a person can type in for a product that no database knows. */
data class UserProductInput(
    val name: String,
    val brand: String = "",
    val manufacturer: String = "",
    val quantity: String = "",
    val category: String = "",
    val countryOfOrigin: String = "",
    val mrp: String = "",
    val imageUrl: String = ""
)

/**
 * Local-first product lookup:
 * 1. validate the barcode, 2. use the saved copy if it is fresh, 3. otherwise ask the Open Facts sites one at a time
 * (food, beauty, products, pet food) and stop at the first hit, 4. save the result on the phone.
 * An old saved copy is still returned when the network fails, so cached products work offline.
 */
class ProductIntelligenceRepository(
    private val store: ProductLocalStore,
    private val client: OpenFactsClient = OpenFactsClient(),
    private val now: () -> Long = System::currentTimeMillis,
    private val cacheLifetimeMs: Long = DEFAULT_CACHE_LIFETIME_MS,
    private val searchOrder: List<FactsSource> = DEFAULT_ORDER,
    /** Overrides [cacheLifetimeMs] when set (the Smart Refresh setting). Long.MAX_VALUE means never refresh by itself. */
    private val cacheLifetimeProvider: (suspend () -> Long)? = null
) {

    suspend fun lookup(
        rawInput: String,
        formatHint: BarcodeSymbology? = null,
        forceRefresh: Boolean = false
    ): ProductLookupOutcome {
        val check = BarcodeValidator.check(rawInput, formatHint)
        if (check is BarcodeCheck.Invalid) return ProductLookupOutcome.InvalidBarcode(check.reason)
        check as BarcodeCheck.Valid
        val key = check.canonical

        val saved = store.find(key)
        val lifetime = cacheLifetimeProvider?.invoke() ?: cacheLifetimeMs
        if (saved != null && !forceRefresh && now() - saved.lastFetchedAt < lifetime) {
            return foundFromCache(saved, check, stale = false)
        }

        var failureMessage: String? = null
        var failures = 0
        var found: FactsProduct? = null
        for (source in searchOrder) {
            when (val result = client.fetch(key, source)) {
                is FactsFetchResult.Found -> {
                    found = result.product
                    break
                }
                FactsFetchResult.NotFound -> Unit
                is FactsFetchResult.RateLimited -> {
                    failureMessage = "Product databases are busy right now. Please try again in a minute."
                    break
                }
                is FactsFetchResult.Failure -> {
                    failureMessage = result.message
                    failures++
                    // Offline or a broken server: stop early instead of retrying every database.
                    if (failures >= MAX_FAILURES) break
                }
            }
        }

        if (found != null) {
            val saved2 = saveFacts(found, check, saved)
            store.recordScan(scan(key, check, found = true, source = saved2.source))
            return ProductLookupOutcome.Found(saved2, store.sources(key), fromCache = false)
        }

        if (saved != null) {
            // Could not refresh: an older copy is better than nothing, and it is labelled as such.
            return foundFromCache(saved, check, stale = true)
        }
        if (failureMessage != null) return ProductLookupOutcome.Unavailable(failureMessage)

        store.recordScan(scan(key, check, found = false, source = null))
        return ProductLookupOutcome.NotFound(key, check.symbology)
    }

    /** Saves a product the user typed in. It is never overwritten by community data later. */
    suspend fun saveUserProduct(rawBarcode: String, input: UserProductInput): Result<ProductEntity> {
        val check = BarcodeValidator.check(rawBarcode)
        if (check is BarcodeCheck.Invalid) return Result.failure(IllegalArgumentException(check.reason))
        check as BarcodeCheck.Valid
        val name = sanitizeText(input.name, MAX_NAME)
            ?: return Result.failure(IllegalArgumentException("Enter a product name."))
        val image = input.imageUrl.trim().takeIf { it.isNotEmpty() }
        if (image != null && !OpenFactsParser.isSafeImageUrl(image)) {
            return Result.failure(IllegalArgumentException("Image link must start with https:// and contain no spaces."))
        }
        return try {
            val stamp = now()
            val existing = store.find(check.canonical)
            val incoming = ProductEntity(
                barcode = check.canonical,
                barcodeFormat = check.symbology.label,
                productName = name,
                brand = sanitizeText(input.brand, MAX_FIELD),
                manufacturer = sanitizeText(input.manufacturer, MAX_FIELD),
                imageUrl = image,
                category = sanitizeText(input.category, MAX_FIELD),
                quantity = sanitizeText(input.quantity, MAX_FIELD),
                countryOfOrigin = sanitizeText(input.countryOfOrigin, MAX_FIELD),
                mrp = sanitizeText(input.mrp, 32),
                source = SOURCE_USER,
                sourceUrl = null,
                license = null,
                lastFetchedAt = stamp,
                lastUpdatedAt = stamp,
                syncStatus = SyncState.LOCAL_ONLY,
                verification = Verification.USER_ENTERED,
                userEdited = true
            )
            val merged = ProductMerger.merge(existing, incoming)
            store.save(merged, null)
            store.recordScan(scan(check.canonical, check, found = true, source = SOURCE_USER))
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun foundFromCache(
        saved: ProductEntity,
        check: BarcodeCheck.Valid,
        stale: Boolean
    ): ProductLookupOutcome.Found {
        store.recordScan(scan(saved.barcode, check, found = true, source = saved.source))
        return ProductLookupOutcome.Found(saved, store.sources(saved.barcode), fromCache = true, stale = stale)
    }

    private suspend fun saveFacts(
        facts: FactsProduct,
        check: BarcodeCheck.Valid,
        existing: ProductEntity?
    ): ProductEntity {
        val stamp = now()
        val incoming = ProductEntity(
            barcode = check.canonical,
            barcodeFormat = check.symbology.label,
            productName = facts.name,
            brand = facts.brand,
            // Open Facts has no manufacturer field. It is never guessed from the brand.
            manufacturer = null,
            imageUrl = facts.imageUrl,
            category = facts.category,
            quantity = facts.quantity,
            countryOfOrigin = facts.countryOfOrigin,
            mrp = null,
            source = facts.source.code,
            sourceUrl = facts.sourceUrl,
            license = facts.source.license,
            lastFetchedAt = stamp,
            lastUpdatedAt = facts.remoteUpdatedAtMs ?: stamp,
            syncStatus = SyncState.LOCAL_ONLY,
            verification = Verification.COMMUNITY,
            userEdited = false
        )
        val merged = ProductMerger.merge(existing, incoming)
        val sourceRow = ProductSourceEntity(
            barcode = check.canonical,
            source = facts.source.code,
            productName = facts.name,
            brand = facts.brand,
            imageUrl = facts.imageUrl,
            category = facts.category,
            quantity = facts.quantity,
            countryOfOrigin = facts.countryOfOrigin,
            sourceUrl = facts.sourceUrl,
            license = facts.source.license,
            fetchedAt = stamp,
            remoteUpdatedAt = facts.remoteUpdatedAtMs
        )
        store.save(merged, sourceRow)
        return merged
    }

    private fun scan(key: String, check: BarcodeCheck.Valid, found: Boolean, source: String?) =
        ProductScanHistoryEntity(
            barcode = key,
            barcodeFormat = check.symbology.label,
            scannedAt = now(),
            found = found,
            source = source
        )

    companion object {
        const val DEFAULT_CACHE_LIFETIME_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_NAME = 160
        const val MAX_FIELD = 120
        private const val MAX_FAILURES = 2
        val DEFAULT_ORDER = listOf(
            FactsSource.FOOD, FactsSource.BEAUTY, FactsSource.PRODUCTS, FactsSource.PET_FOOD
        )

        /** Trims, drops control characters and any leading spreadsheet formula character, and limits the length. */
        fun sanitizeText(raw: String, maxLength: Int): String? {
            val cleaned = raw.filter { !it.isISOControl() || it == ' ' }.trim()
                .trimStart('=', '+', '-', '@')
                .trim()
                .take(maxLength)
            return cleaned.ifEmpty { null }
        }
    }
}
