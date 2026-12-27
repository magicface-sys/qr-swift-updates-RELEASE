package com.example.data.sku

import com.example.data.product.ProductEntity
import com.example.data.product.ProductIntelligenceRepository
import com.example.data.product.ProductDao
import com.example.data.product.ProductLookupOutcome
import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeValidator
import com.example.domain.sku.BinLocations
import com.example.domain.sku.DetectorMode
import com.example.domain.sku.MatchKind
import com.example.domain.sku.SkuNameParser
import com.example.domain.sku.SkuSearchRanker
import com.example.domain.sku.SkuText
import kotlinx.coroutines.CancellationException

/** Where a result came from, shown on the card so nobody mistakes community data for the internal catalogue. */
enum class ResultOrigin(val label: String) {
    BUILT_IN("Built-in catalogue"),
    USER("Added by you"),
    CACHED_ONLINE("Saved from an earlier online lookup"),
    ONLINE("Open Facts (community database)")
}

/** One product as the Smart Detectors screens show it, whether it came from a SKU row or an EAN record. */
data class SkuItemView(
    val key: String,
    val keyKind: String,
    val name: String,
    val brand: String?,
    val packSize: String?,
    val category: String?,
    val stackingGroup: String?,
    val relatedEans: List<String>,
    val mrp: String?,
    val organic: Boolean,
    val origin: ResultOrigin,
    val sourceUrl: String?,
    val imageUrl: String?,
    val bins: List<String>,
    val company: String? = null,
    val zone: String? = null,
    val packType: String? = null
)

data class SkuMatch(val item: SkuItemView, val kind: MatchKind)

sealed interface SkuLookupResult {
    data class Found(val item: SkuItemView) : SkuLookupResult
    data class Candidates(val query: String, val matches: List<SkuMatch>) : SkuLookupResult
    data class BinContents(val binCode: String, val items: List<BinAssignmentEntity>) : SkuLookupResult
    data class NotFound(val query: String, val browserSearchUrl: String, val note: String? = null) : SkuLookupResult
    data class Invalid(val message: String) : SkuLookupResult
    data class Unavailable(val message: String, val browserSearchUrl: String) : SkuLookupResult
}

/** The retail-barcode side of the lookup: saved Open Facts records and (when online) fresh ones. */
interface EanSource {
    suspend fun lookup(raw: String): ProductLookupOutcome
    suspend fun searchByName(query: String, limit: Int): List<ProductEntity>
}

class IntelligenceEanSource(
    private val intelligence: ProductIntelligenceRepository,
    private val productDao: ProductDao
) : EanSource {
    override suspend fun lookup(raw: String) = intelligence.lookup(raw)
    override suspend fun searchByName(query: String, limit: Int): List<ProductEntity> {
        val tokens = SkuText.tokens(query).take(3)
        if (tokens.isEmpty()) return emptyList()
        return productDao.searchByName(tokens.first(), limit).filter { p ->
            val n = SkuText.normalize("${p.productName} ${p.brand.orEmpty()}")
            tokens.all { n.contains(it) }
        }
    }
}

/**
 * Local-first, two-way lookup.
 *  - A code (SKU or EAN) returns the product name, pack size, brand, stacking group and related EANs.
 *  - A name returns every matching SKU/EAN, best first, with typo tolerance.
 *  - A bin code returns what is stored in that bin.
 * The phone is always asked first. Only a valid EAN that the phone does not know goes online, and that goes to the
 * free Open Facts databases through [EanSource]; the answer is saved so it works offline next time.
 */
class SkuLookupRepository(
    private val store: SkuStore,
    private val eans: EanSource,
    private val now: () -> Long = System::currentTimeMillis,
    private val contributeConsent: () -> Boolean = { false }
) {

    /**
     * Remembers that [rawQuery] meant [item] so the same text finds it first next time. Text only. It is queued for
     * the shared list only when the person opted in to contribute.
     */
    suspend fun learn(rawQuery: String, item: SkuItemView) {
        val key = QueryKey.of(rawQuery) ?: return
        // A code that already finds its item directly, or the item's own name, teaches nothing.
        if (key.all { it.isDigit() || it == ' ' } || key == SkuText.normalize(item.name) || key == item.key) return
        val t = now()
        val existing = store.findLearned(key)
        val sameItem = existing != null && existing.itemKey == item.key && existing.itemKind == item.keyKind
        val share = when {
            sameItem && existing!!.shareState != ShareState.LOCAL_ONLY -> existing.shareState
            contributeConsent() -> ShareState.PENDING
            else -> ShareState.LOCAL_ONLY
        }
        store.upsertLearned(
            LearnedQueryEntity(
                queryKey = key, itemKey = item.key, itemKind = item.keyKind, itemName = item.name,
                packSize = item.packSize, brand = item.brand, ean = item.relatedEans.firstOrNull(),
                origin = LearnedOrigin.LOCAL, shareState = share,
                hits = (if (sameItem) existing!!.hits else 0) + 1, lastUsedAt = t, updatedAt = t
            )
        )
    }

    private suspend fun learnedView(e: LearnedQueryEntity): SkuItemView? {
        if (e.itemKind == BinItemKind.SKU) return store.findBySku(e.itemKey)?.let { toView(it) }
        val bins = store.binsForItem(e.itemKey).map { it.binCode }.distinct()
        return SkuItemView(
            key = e.itemKey, keyKind = BinItemKind.EAN, name = e.itemName, brand = e.brand, packSize = e.packSize,
            category = null, stackingGroup = null, relatedEans = listOfNotNull(e.ean ?: e.itemKey), mrp = null,
            organic = false, origin = ResultOrigin.CACHED_ONLINE, sourceUrl = null, imageUrl = null, bins = bins
        )
    }

    suspend fun lookup(rawQuery: String, mode: DetectorMode? = null): SkuLookupResult {
        val query = rawQuery.trim().replace(Regex("\\s+"), " ")
        if (query.isEmpty()) return SkuLookupResult.Invalid("Type or scan a SKU, EAN, product name or bin code.")
        if (query.length > MAX_QUERY) return SkuLookupResult.Invalid("That is too long to search for.")

        BinLocations.normalize(query)?.let { return lookupBin(it) }
        if (BinLocations.looksLikeBin(query)) {
            return SkuLookupResult.Invalid("${query.uppercase()} is not a bin in this warehouse. ${BinLocations.describe()}")
        }

        val compact = BarcodeValidator.clean(query)
        if (compact.isNotEmpty() && compact.all { it in '0'..'9' } && compact.length >= 6) {
            return lookupCode(compact, query, mode)
        }
        return lookupName(query)
    }

    private suspend fun lookupCode(code: String, query: String, mode: DetectorMode?): SkuLookupResult {
        store.findBySku(code)?.let { return SkuLookupResult.Found(toView(it)) }

        val check = BarcodeValidator.check(code)
        if (check is BarcodeCheck.Valid) {
            val linked = store.findByEan(check.canonical).ifEmpty { store.findByEan(code) }
            if (linked.size == 1) return SkuLookupResult.Found(toView(linked.single()))
            if (linked.size > 1) {
                return SkuLookupResult.Candidates(query, linked.map { SkuMatch(toView(it), MatchKind.EXACT) })
            }
            return when (val outcome = eans.lookup(code)) {
                is ProductLookupOutcome.Found -> SkuLookupResult.Found(viewOf(outcome.product, outcome.fromCache))
                is ProductLookupOutcome.NotFound -> SkuLookupResult.NotFound(query, browserSearchUrl(code))
                is ProductLookupOutcome.InvalidBarcode -> SkuLookupResult.Invalid(outcome.reason)
                is ProductLookupOutcome.Unavailable ->
                    SkuLookupResult.Unavailable(outcome.message, browserSearchUrl(code))
            }
        }
        // Not a known SKU and not a valid barcode: most likely a SKU that is missing from the catalogue or a misread.
        val hint = if (mode == DetectorMode.FMCG || (mode == null && code.length != 8)) {
            "Not a valid barcode (check digit fails) and not in the catalogue. Re-scan, or add it yourself."
        } else {
            "No SKU $code in the catalogue. Check the digits, or add it yourself."
        }
        return SkuLookupResult.NotFound(query, browserSearchUrl(code), hint)
    }

    private suspend fun lookupName(query: String): SkuLookupResult {
        val tokens = SkuText.tokens(query)
        if (tokens.isEmpty()) return SkuLookupResult.Invalid("Type at least two letters of a product name.")

        var rows = store.candidatesForTokens(tokens, CANDIDATE_LIMIT)
        var ranked = SkuSearchRanker.rank(query, rows)
        if (ranked.isEmpty()) {
            // Nothing contained any word as typed; compare against the whole catalogue to catch typos.
            rows = store.all(FULL_SCAN_LIMIT)
            ranked = SkuSearchRanker.rank(query, rows)
        }
        val skuMatches = ranked.map { SkuMatch(toView(it.item), it.kind) }

        val eanMatches = try {
            eans.searchByName(query, EAN_NAME_LIMIT).map { SkuMatch(viewOf(it, fromCache = true), MatchKind.PARTIAL) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        // A link the person (or an admin-approved shared link) taught the app goes first, even when the typed
        // or OCR'd text matches nothing by itself.
        val learnedEntry = QueryKey.of(query)?.let { store.findLearned(it) }
        val learnedMatch = learnedEntry?.let { e ->
            learnedView(e)?.also {
                store.upsertLearned(e.copy(hits = e.hits + 1, lastUsedAt = now()))
            }?.let { SkuMatch(it, MatchKind.EXACT) }
        }
        val all = if (learnedMatch == null) skuMatches + eanMatches
        else listOf(learnedMatch) + (skuMatches + eanMatches).filter { it.item.key != learnedMatch.item.key }
        if (all.isEmpty()) return SkuLookupResult.NotFound(query, browserSearchUrl(query))
        val single = all.singleOrNull()
        if (single != null && single.kind == MatchKind.EXACT) return SkuLookupResult.Found(single.item)
        return SkuLookupResult.Candidates(query, all)
    }

    suspend fun lookupBin(binCode: String): SkuLookupResult =
        SkuLookupResult.BinContents(binCode, store.itemsInBin(binCode))

    suspend fun assignToBin(binCode: String, kind: String, key: String, label: String?) {
        val code = BinLocations.normalize(binCode) ?: return
        store.assignBin(BinAssignmentEntity(binCode = code, itemKind = kind, itemKey = key, label = label, assignedAt = now()))
    }

    suspend fun removeFromBin(binCode: String, kind: String, key: String) =
        store.removeBinAssignment(binCode, kind, key)

    /**
     * Adds or edits a catalogue item the user typed. Returns an error message, or null when saved.
     * A seed row that the user edits becomes theirs and is never overwritten by the built-in list again.
     */
    suspend fun saveItem(
        sku: String,
        name: String,
        category: String,
        stackingGroup: String?,
        brand: String?,
        relatedEans: List<String>,
        mrp: String?
    ): String? {
        val cleanSku = BarcodeValidator.clean(sku)
        if (cleanSku.length !in 4..20 || cleanSku.any { !it.isLetterOrDigit() }) {
            return "SKU must be 4 to 20 letters or digits."
        }
        val cleanName = name.trim().replace(Regex("\\s+"), " ")
        if (cleanName.length < 2) return "Enter a product name."
        val canonicalEans = LinkedHashSet<String>()
        for (raw in relatedEans.map { it.trim() }.filter { it.isNotEmpty() }) {
            val check = BarcodeValidator.check(raw)
            if (check !is BarcodeCheck.Valid) return "$raw is not a valid EAN/UPC barcode."
            canonicalEans += check.canonical
        }
        val existing = store.findBySku(cleanSku)
        val parsed = SkuNameParser.parse(cleanName)
        val t = now()
        store.upsert(
            SkuItemEntity(
                sku = cleanSku,
                productName = cleanName,
                normalizedName = SkuText.normalize(cleanName),
                brand = brand?.trim()?.takeIf { it.isNotEmpty() } ?: parsed.brand,
                category = category,
                stackingGroup = stackingGroup?.trim()?.takeIf { it.isNotEmpty() },
                packSize = parsed.pack.packSize,
                packValue = parsed.pack.value,
                packUnit = parsed.pack.unit,
                organic = parsed.organic,
                relatedEans = SkuItemEntity.joinEans(canonicalEans),
                mrp = mrp?.trim()?.takeIf { it.isNotEmpty() },
                source = SkuSource.USER,
                syncStatus = SkuSyncStatus.LOCAL,
                sourceUrl = existing?.sourceUrl,
                createdAt = existing?.createdAt ?: t,
                updatedAt = t
            )
        )
        return null
    }

    /** Links one more EAN to an existing SKU. Returns an error message, or null when saved. */
    suspend fun linkEan(sku: String, rawEan: String): String? {
        val item = store.findBySku(sku) ?: return "SKU $sku is not in the catalogue."
        val check = BarcodeValidator.check(rawEan)
        if (check !is BarcodeCheck.Valid) return "That is not a valid EAN/UPC barcode."
        val merged = item.eanList() + check.canonical
        store.upsert(
            item.copy(
                relatedEans = SkuItemEntity.joinEans(merged),
                // Linking an EAN is the user's own edit, so the built-in list must not overwrite this row later.
                source = if (item.source == SkuSource.SEED) SkuSource.USER else item.source,
                syncStatus = if (item.source == SkuSource.SEED) SkuSyncStatus.LOCAL else item.syncStatus,
                updatedAt = now()
            )
        )
        return null
    }

    private suspend fun toView(e: SkuItemEntity): SkuItemView {
        val bins = store.binsForItem(e.sku).map { it.binCode }.distinct()
        val origin = when (e.source) {
            SkuSource.SEED -> ResultOrigin.BUILT_IN
            SkuSource.ONLINE -> ResultOrigin.CACHED_ONLINE
            SkuSource.CATALOG -> ResultOrigin.BUILT_IN
            else -> ResultOrigin.USER
        }
        return SkuItemView(
            key = e.sku, keyKind = BinItemKind.SKU, name = e.productName, brand = e.brand, packSize = e.packSize,
            category = e.category, stackingGroup = e.stackingGroup, relatedEans = e.eanList(), mrp = e.mrp,
            organic = e.organic, origin = origin, sourceUrl = e.sourceUrl, imageUrl = null, bins = bins,
            company = e.company, zone = e.zone, packType = e.packType
        )
    }

    private suspend fun viewOf(p: ProductEntity, fromCache: Boolean): SkuItemView {
        val bins = store.binsForItem(p.barcode).map { it.binCode }.distinct()
        val origin = when {
            p.userEdited -> ResultOrigin.USER
            fromCache -> ResultOrigin.CACHED_ONLINE
            else -> ResultOrigin.ONLINE
        }
        return SkuItemView(
            key = p.barcode, keyKind = BinItemKind.EAN, name = p.productName, brand = p.brand,
            packSize = p.quantity, category = p.category, stackingGroup = null, relatedEans = listOf(p.barcode),
            mrp = p.mrp, organic = SkuNameParser.parse(p.productName).organic, origin = origin,
            sourceUrl = p.sourceUrl, imageUrl = p.imageUrl, bins = bins
        )
    }

    companion object {
        const val MAX_QUERY = 200
        private const val CANDIDATE_LIMIT = 200
        private const val FULL_SCAN_LIMIT = 5000
        private const val EAN_NAME_LIMIT = 20


        /**
         * A normal web search the user opens themselves ("View in browser"). Nothing is scraped from it.
         */
        fun browserSearchUrl(query: String): String {
            val q = java.net.URLEncoder.encode("$query product", "UTF-8")
            return "https://www.google.com/search?q=$q"
        }
    }
}
