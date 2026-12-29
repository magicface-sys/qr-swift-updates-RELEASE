package com.example.data.product

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** How trustworthy a saved product is. Open Facts results are community data, never "GS1 verified". */
object Verification {
    const val COMMUNITY = "COMMUNITY"
    const val USER_ENTERED = "USER_ENTERED"
}

/** Whether a saved product still has to be copied to the user's own Google Sheet (used by the sync phase). */
object SyncState {
    const val LOCAL_ONLY = "LOCAL_ONLY"
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

/** Source code stored for products the user typed in. */
const val SOURCE_USER = "USER"

/** The best known record for one barcode. [barcode] is the canonical key (see BarcodeValidator). */
@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val barcode: String,
    val barcodeFormat: String,
    val productName: String,
    val brand: String?,
    val manufacturer: String?,
    val imageUrl: String?,
    val category: String?,
    val quantity: String?,
    val countryOfOrigin: String?,
    val mrp: String?,
    val source: String,
    val sourceUrl: String?,
    val license: String?,
    val lastFetchedAt: Long,
    val lastUpdatedAt: Long,
    val syncStatus: String,
    val verification: String,
    val userEdited: Boolean
)

/** What one database said about a barcode, kept as received so disagreeing sources are never lost. */
@Entity(
    tableName = "product_sources",
    indices = [Index(value = ["barcode", "source"], unique = true)]
)
data class ProductSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String,
    val source: String,
    val productName: String,
    val brand: String?,
    val imageUrl: String?,
    val category: String?,
    val quantity: String?,
    val countryOfOrigin: String?,
    val sourceUrl: String?,
    val license: String?,
    val fetchedAt: Long,
    val remoteUpdatedAt: Long?
)

@Entity(
    tableName = "product_scan_history",
    indices = [Index("scannedAt"), Index("barcode")]
)
data class ProductScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String,
    val barcodeFormat: String,
    val scannedAt: Long,
    val found: Boolean,
    val source: String?
)

/** The storage the product engine needs. Room backs it in the app; tests use an in-memory fake. */
interface ProductLocalStore {
    suspend fun find(barcode: String): ProductEntity?
    suspend fun sources(barcode: String): List<ProductSourceEntity>
    suspend fun save(product: ProductEntity, source: ProductSourceEntity?)
    suspend fun recordScan(scan: ProductScanHistoryEntity)
}

@Dao
abstract class ProductDao {

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    abstract suspend fun findProduct(barcode: String): ProductEntity?

    @Query("SELECT * FROM product_sources WHERE barcode = :barcode ORDER BY fetchedAt DESC")
    abstract suspend fun findSources(barcode: String): List<ProductSourceEntity>

    /** Name or brand contains [token] (letters and digits only, so no LIKE wildcards can sneak in). */
    @Query(
        "SELECT * FROM products WHERE productName LIKE '%' || :token || '%' " +
            "OR brand LIKE '%' || :token || '%' ORDER BY lastUpdatedAt DESC LIMIT :limit"
    )
    abstract suspend fun searchByName(token: String, limit: Int): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSource(source: ProductSourceEntity)

    /** Barcode-database products for the Saved Products list. */
    @Query("SELECT * FROM products ORDER BY lastFetchedAt DESC LIMIT :limit")
    abstract fun observeProducts(limit: Int): kotlinx.coroutines.flow.Flow<List<ProductEntity>>

    @Query("DELETE FROM product_sources WHERE barcode IN (SELECT barcode FROM products WHERE userEdited = 0)")
    abstract suspend fun deleteCachedSources()

    @Query("DELETE FROM products WHERE userEdited = 0")
    abstract suspend fun deleteCachedProducts()

    /** Clear Product Cache: removes downloaded database results but keeps products the person typed in. */
    @Transaction
    open suspend fun clearCachedProducts() {
        deleteCachedSources()
        deleteCachedProducts()
    }

    @Insert
    abstract suspend fun insertScan(scan: ProductScanHistoryEntity)

    @Query(
        "DELETE FROM product_scan_history WHERE id NOT IN " +
            "(SELECT id FROM product_scan_history ORDER BY scannedAt DESC, id DESC LIMIT :keep)"
    )
    abstract suspend fun trimScans(keep: Int)

    @Transaction
    open suspend fun saveProductAndSource(product: ProductEntity, source: ProductSourceEntity?) {
        upsertProduct(product)
        if (source != null) upsertSource(source)
    }

    @Transaction
    open suspend fun addScanAndTrim(scan: ProductScanHistoryEntity) {
        insertScan(scan)
        trimScans(MAX_SCAN_HISTORY)
    }

    companion object {
        const val MAX_SCAN_HISTORY = 500
    }
}

/** Room-backed [ProductLocalStore]. */
class RoomProductStore(private val dao: ProductDao) : ProductLocalStore {
    override suspend fun find(barcode: String): ProductEntity? = dao.findProduct(barcode)
    override suspend fun sources(barcode: String): List<ProductSourceEntity> = dao.findSources(barcode)
    override suspend fun save(product: ProductEntity, source: ProductSourceEntity?) =
        dao.saveProductAndSource(product, source)
    override suspend fun recordScan(scan: ProductScanHistoryEntity) = dao.addScanAndTrim(scan)
}

/**
 * Decides what a saved product looks like after new data arrives.
 * - An empty incoming value never replaces a real one.
 * - Data the user typed is never replaced by community data (blanks may still be filled in).
 * - Data the user types replaces community data.
 */
object ProductMerger {

    fun merge(existing: ProductEntity?, incoming: ProductEntity): ProductEntity {
        if (existing == null) return incoming
        val keepExisting = existing.userEdited && !incoming.userEdited

        fun pick(old: String?, new: String?): String? {
            val oldV = old?.trim()?.takeIf { it.isNotEmpty() }
            val newV = new?.trim()?.takeIf { it.isNotEmpty() }
            return when {
                newV == null -> oldV
                oldV == null -> newV
                keepExisting -> oldV
                else -> newV
            }
        }

        val name = pick(existing.productName, incoming.productName) ?: existing.productName
        val merged = existing.copy(
            barcodeFormat = incoming.barcodeFormat,
            productName = name,
            brand = pick(existing.brand, incoming.brand),
            manufacturer = pick(existing.manufacturer, incoming.manufacturer),
            imageUrl = pick(existing.imageUrl, incoming.imageUrl),
            category = pick(existing.category, incoming.category),
            quantity = pick(existing.quantity, incoming.quantity),
            countryOfOrigin = pick(existing.countryOfOrigin, incoming.countryOfOrigin),
            mrp = pick(existing.mrp, incoming.mrp),
            source = if (keepExisting) existing.source else incoming.source,
            sourceUrl = if (keepExisting) existing.sourceUrl else incoming.sourceUrl ?: existing.sourceUrl,
            license = if (keepExisting) existing.license else incoming.license ?: existing.license,
            lastFetchedAt = incoming.lastFetchedAt,
            lastUpdatedAt = incoming.lastUpdatedAt,
            userEdited = existing.userEdited || incoming.userEdited,
            verification = if (existing.userEdited || incoming.userEdited) Verification.USER_ENTERED else Verification.COMMUNITY
        )
        val changed = merged.copy(
            lastFetchedAt = existing.lastFetchedAt,
            lastUpdatedAt = existing.lastUpdatedAt,
            syncStatus = existing.syncStatus
        ) != existing
        val syncStatus = if (changed && existing.syncStatus == SyncState.SYNCED) SyncState.PENDING else existing.syncStatus
        return merged.copy(syncStatus = syncStatus)
    }
}
