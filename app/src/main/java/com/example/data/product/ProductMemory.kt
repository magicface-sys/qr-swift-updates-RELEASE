package com.example.data.product

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.domain.product.MatchConfidence
import com.example.domain.product.ProductMatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

/**
 * How long a saved product is trusted before Product Finder asks the online catalogs again.
 * Manual refresh is always available whatever the mode.
 */
enum class ProductRefreshMode(val label: String, val maxAgeMs: Long) {
    PERMANENT("Permanent cache", Long.MAX_VALUE),
    HOURS_24("Refresh after 24 hours", 24L * 60 * 60 * 1000),
    DAYS_7("Refresh after 7 days", 7L * 24 * 60 * 60 * 1000);

    companion object {
        fun fromName(name: String?): ProductRefreshMode = entries.firstOrNull { it.name == name } ?: PERMANENT
    }
}

/**
 * A product the person searched for, kept on the phone until they delete it. One row per product:
 * [dedupeKey] is the EAN/barcode when known, otherwise the normalized brand + name.
 */
@Entity(
    tableName = "product_memory",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["ean"]),
        Index(value = ["sku"]),
        Index(value = ["normalizedName"]),
        Index(value = ["lastAccessedAt"])
    ]
)
data class CachedProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Id the search result carried (for example "off_world.openfoodfacts.org_8901234567890"). */
    val productId: String,
    val dedupeKey: String,
    val productName: String,
    val normalizedName: String,
    val sku: String?,
    val ean: String?,
    val brand: String?,
    val model: String?,
    val category: String?,
    val imageUrl: String?,
    /** Absolute path of the image copy saved on the phone, when it has been downloaded. */
    val localImagePath: String?,
    val price: String?,
    val currency: String?,
    val description: String?,
    val source: String,
    val sourceUrl: String,
    val firstSearchedAt: Long,
    val lastUpdatedAt: Long,
    val lastAccessedAt: Long
)

@Dao
abstract class CachedProductDao {

    @Query("SELECT * FROM product_memory WHERE dedupeKey = :key LIMIT 1")
    abstract suspend fun findByKey(key: String): CachedProductEntity?

    @Query("SELECT * FROM product_memory WHERE ean = :code OR sku = :code ORDER BY lastAccessedAt DESC LIMIT :limit")
    abstract suspend fun findByCode(code: String, limit: Int): List<CachedProductEntity>

    /** Up to three tokens, all of which must appear in the normalized brand + name. Blank tokens match everything. */
    @Query(
        "SELECT * FROM product_memory WHERE normalizedName LIKE '%' || :t1 || '%' " +
            "AND (:t2 = '' OR normalizedName LIKE '%' || :t2 || '%') " +
            "AND (:t3 = '' OR normalizedName LIKE '%' || :t3 || '%') " +
            "ORDER BY lastAccessedAt DESC LIMIT :limit"
    )
    abstract suspend fun searchByTokens(t1: String, t2: String, t3: String, limit: Int): List<CachedProductEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(item: CachedProductEntity): Long

    @Update
    abstract suspend fun update(item: CachedProductEntity)

    @Query("UPDATE product_memory SET lastAccessedAt = :now WHERE id IN (:ids)")
    abstract suspend fun touch(ids: List<Long>, now: Long)

    @Query("UPDATE product_memory SET localImagePath = :path WHERE id = :id")
    abstract suspend fun setLocalImage(id: Long, path: String?)

    @Query("SELECT * FROM product_memory ORDER BY lastAccessedAt DESC LIMIT :limit")
    abstract fun observeRecent(limit: Int): Flow<List<CachedProductEntity>>

    @Query("SELECT * FROM product_memory ORDER BY productName COLLATE NOCASE ASC LIMIT :limit")
    abstract fun observeSaved(limit: Int): Flow<List<CachedProductEntity>>

    @Query("SELECT COUNT(*) FROM product_memory")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT localImagePath FROM product_memory WHERE localImagePath IS NOT NULL")
    abstract suspend fun allLocalImagePaths(): List<String>

    @Query("DELETE FROM product_memory WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM product_memory")
    abstract suspend fun clearAll()

    /** Insert, or merge into the existing row for the same product so nothing is duplicated. */
    @Transaction
    open suspend fun upsert(incoming: CachedProductEntity): CachedProductEntity {
        val existing = findByKey(incoming.dedupeKey)
        if (existing == null) {
            val id = insert(incoming)
            return incoming.copy(id = id)
        }
        val merged = ProductMemoryMerger.merge(existing, incoming)
        update(merged)
        return merged
    }
}

/** An empty incoming value never replaces a real one; saved timestamps and the first-searched time are kept. */
object ProductMemoryMerger {
    fun merge(old: CachedProductEntity, new: CachedProductEntity): CachedProductEntity {
        fun pick(a: String?, b: String?): String? =
            b?.trim()?.takeIf { it.isNotEmpty() } ?: a
        return old.copy(
            productId = new.productId.ifBlank { old.productId },
            productName = pick(old.productName, new.productName) ?: old.productName,
            normalizedName = if (new.productName.isNotBlank()) new.normalizedName else old.normalizedName,
            sku = pick(old.sku, new.sku),
            ean = pick(old.ean, new.ean),
            brand = pick(old.brand, new.brand),
            model = pick(old.model, new.model),
            category = pick(old.category, new.category),
            imageUrl = pick(old.imageUrl, new.imageUrl),
            localImagePath = if (new.imageUrl != null && new.imageUrl != old.imageUrl) null else old.localImagePath,
            price = pick(old.price, new.price),
            currency = pick(old.currency, new.currency),
            description = pick(old.description, new.description),
            source = new.source.ifBlank { old.source },
            sourceUrl = new.sourceUrl.ifBlank { old.sourceUrl },
            lastUpdatedAt = new.lastUpdatedAt,
            lastAccessedAt = new.lastAccessedAt
        )
    }
}

/** What the saved list shows, whichever table the product came from. */
data class SavedProductItem(
    val key: String,
    val name: String,
    val brand: String?,
    val code: String?,
    val imageModel: String?,
    val source: String,
    val savedAt: Long,
    /** Row id in product_memory, or null for barcode-database products (which are removed with Clear). */
    val memoryId: Long?
)

/** A local answer for a search, with how old it is. */
data class CacheHit(val matches: List<ProductMatch>, val updatedAt: Long, val fresh: Boolean)

/**
 * Smart Persistent Product Memory: every product a search returns is saved here and answered from the phone next time.
 * Nothing is deleted automatically.
 */
class ProductMemoryRepository(
    private val dao: CachedProductDao,
    private val productDao: ProductDao? = null,
    private val refreshMode: suspend () -> ProductRefreshMode = { ProductRefreshMode.PERMANENT },
    private val now: () -> Long = System::currentTimeMillis,
    private val images: ProductImageCache? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    fun observeSaved(limit: Int = 500): Flow<List<CachedProductEntity>> = dao.observeSaved(limit)
    fun observeRecent(limit: Int = 10): Flow<List<CachedProductEntity>> = dao.observeRecent(limit)
    fun observeCount(): Flow<Int> = dao.observeCount()

    /** Answers from the phone first: an exact EAN/SKU, otherwise saved products whose name contains every word. */
    suspend fun lookup(query: String, code: String? = null): CacheHit? {
        val rows = findRows(query, code)
        if (rows.isEmpty()) return null
        val stamp = now()
        dao.touch(rows.map { it.id }, stamp)
        val updated = rows.maxOf { it.lastUpdatedAt }
        val mode = refreshMode()
        val fresh = mode.maxAgeMs == Long.MAX_VALUE || stamp - updated < mode.maxAgeMs
        return CacheHit(rows.map(::toMatch), updated, fresh)
    }

    private suspend fun findRows(query: String, code: String?): List<CachedProductEntity> {
        val digits = code?.filter { it.isLetterOrDigit() }?.takeIf { it.length >= 4 }
            ?: normalizeCode(query)
        if (digits != null) {
            val byCode = dao.findByCode(digits, LOOKUP_LIMIT)
            if (byCode.isNotEmpty()) return byCode
            if (code != null && query.isBlank()) return emptyList()
        }
        val tokens = tokensOf(query)
        if (tokens.isEmpty()) return emptyList()
        return dao.searchByTokens(tokens[0], tokens.getOrElse(1) { "" }, tokens.getOrElse(2) { "" }, LOOKUP_LIMIT)
    }

    /** Saves search results (never throws): new products are added, known ones are updated in place. */
    suspend fun remember(matches: List<ProductMatch>) {
        val stamp = now()
        for (m in matches) {
            val entity = toEntity(m, stamp) ?: continue
            val saved = runCatching { dao.upsert(entity) }.getOrNull() ?: continue
            val url = saved.imageUrl
            val cache = images
            if (cache != null && !url.isNullOrBlank() && saved.localImagePath.isNullOrBlank()) {
                scope.launch {
                    val file = runCatching { cache.ensure(url) }.getOrNull() ?: return@launch
                    runCatching { dao.setLocalImage(saved.id, file.absolutePath) }
                }
            }
        }
    }

    suspend fun delete(memoryId: Long) = dao.delete(memoryId)

    /** Removes every saved search result and the downloaded images. Products the person typed in are kept. */
    suspend fun clearCache() {
        val paths = dao.allLocalImagePaths()
        dao.clearAll()
        productDao?.clearCachedProducts()
        images?.deleteAll(paths)
    }

    private fun toMatch(row: CachedProductEntity): ProductMatch {
        val image = row.localImagePath
        return ProductMatch(
            id = row.productId,
            name = row.productName,
            brand = row.brand ?: "",
            model = row.model,
            code = row.ean ?: row.sku,
            category = row.category,
            description = row.description.orEmpty(),
            imageUrl = row.imageUrl,
            sourceWebsiteName = row.source,
            sourceUrl = row.sourceUrl,
            priceHint = listOfNotNull(row.currency, row.price).joinToString(" ").ifBlank { null },
            confidence = MatchConfidence.HIGH,
            matchStatusLabel = "Saved on this phone",
            highlights = emptyList(),
            localImagePath = image
        )
    }

    private fun toEntity(m: ProductMatch, stamp: Long): CachedProductEntity? {
        val name = m.name.trim()
        if (name.isEmpty()) return null
        val code = m.code?.filter { it.isLetterOrDigit() }?.takeIf { it.isNotEmpty() }
        val isEan = code != null && code.all { it.isDigit() } && code.length in 8..14
        val ean = code.takeIf { isEan }
        val sku = code.takeIf { !isEan }
        val brand = m.brand.trim().takeIf { it.isNotEmpty() && it.lowercase() !in PLACEHOLDER_BRANDS }
        val normalized = normalize(listOfNotNull(brand, name).joinToString(" "))
        val key = ean ?: sku?.let { "sku:$it" } ?: "name:$normalized"
        val (currency, price) = splitPrice(m.priceHint)
        return CachedProductEntity(
            productId = m.id,
            dedupeKey = key,
            productName = name,
            normalizedName = normalized,
            sku = sku,
            ean = ean,
            brand = brand,
            model = m.model?.trim()?.takeIf { it.isNotEmpty() },
            category = m.category?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = m.imageUrl?.takeIf { it.startsWith("https://") },
            localImagePath = null,
            price = price,
            currency = currency,
            description = m.description.trim().takeIf { it.isNotEmpty() },
            source = m.sourceWebsiteName,
            sourceUrl = m.sourceUrl,
            firstSearchedAt = stamp,
            lastUpdatedAt = stamp,
            lastAccessedAt = stamp
        )
    }

    companion object {
        const val LOOKUP_LIMIT = 25
        private val PLACEHOLDER_BRANDS = setOf("verified product", "retail product", "brand not listed")

        /** Lower case, accents removed, punctuation turned into spaces, single spaces. */
        fun normalize(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
                .trim()

        /** Words of the query, longest first, at most three (enough to narrow a result, cheap to search). */
        fun tokensOf(query: String): List<String> =
            normalize(query).split(' ').filter { it.isNotEmpty() }.distinct()
                .sortedByDescending { it.length }.take(3)

        /** A query that is only a code (letters/digits, at least one digit, 6 to 14 characters). */
        fun normalizeCode(query: String): String? {
            val c = query.filter { it.isLetterOrDigit() }
            return c.takeIf { it.length in 6..14 && it.any(Char::isDigit) && !query.trim().contains(' ') }
        }

        /** "₹ 45", "INR 45", "$3.99" -> currency and amount; anything else is kept as the amount. */
        fun splitPrice(hint: String?): Pair<String?, String?> {
            val t = hint?.trim().orEmpty()
            if (t.isEmpty()) return null to null
            val m = Regex("^([^\\d\\s]{1,3}|[A-Za-z]{3})\\s*(\\d.*)$").find(t) ?: return null to t
            return m.groupValues[1] to m.groupValues[2]
        }
    }
}
