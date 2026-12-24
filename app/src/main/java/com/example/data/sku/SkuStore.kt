package com.example.data.sku

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** Where a catalogue row came from. Seed rows are the built-in list; user rows are never overwritten. */
object SkuSource {
    const val SEED = "SEED"
    const val USER = "USER"
    const val ONLINE = "ONLINE"
}

/** Cache state of a catalogue row. [ONLINE_FETCHED] rows were saved from an online lookup for offline reuse. */
object SkuSyncStatus {
    const val SEED = "Seed"
    const val LOCAL = "Local"
    const val ONLINE_FETCHED = "OnlineFetched"
}

object SkuCategory {
    const val FRUIT_VEG = "FV"
    const val FMCG = "FMCG"
}

/** What a bin holds. */
object BinItemKind {
    const val SKU = "SKU"
    const val EAN = "EAN"
    const val CONTAINER = "CONTAINER"
}

/**
 * One internal SKU (a Fruit and Veg or FMCG item). Seed SKUs carry no EAN, so [relatedEans] starts empty and is
 * filled when the user links one or an online lookup finds one. Stored as ",ean1,ean2," so a LIKE query can match
 * a whole code.
 */
@Entity(
    tableName = "sku_items",
    indices = [Index("normalizedName"), Index("stackingGroup")]
)
data class SkuItemEntity(
    @PrimaryKey val sku: String,
    val productName: String,
    val normalizedName: String,
    val brand: String?,
    val category: String,
    val stackingGroup: String?,
    val packSize: String?,
    val packValue: Double?,
    val packUnit: String?,
    val organic: Boolean,
    val relatedEans: String,
    val mrp: String?,
    val source: String,
    val syncStatus: String,
    val sourceUrl: String?,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun eanList(): List<String> = relatedEans.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        fun joinEans(eans: Collection<String>): String {
            val clean = eans.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return if (clean.isEmpty()) "" else clean.joinToString(",", prefix = ",", postfix = ",")
        }
    }
}

/** Puts an item (SKU, EAN or container ID) into a bin location. One item can sit in several bins. */
@Entity(
    tableName = "bin_assignments",
    indices = [Index(value = ["binCode", "itemKind", "itemKey"], unique = true), Index("itemKey")]
)
data class BinAssignmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val binCode: String,
    val itemKind: String,
    val itemKey: String,
    val label: String?,
    val assignedAt: Long
)

/** What the SKU engine needs from storage. Room backs it in the app; tests use an in-memory fake. */
interface SkuStore {
    suspend fun findBySku(sku: String): SkuItemEntity?
    suspend fun findByEan(ean: String): List<SkuItemEntity>
    suspend fun candidatesForTokens(tokens: List<String>, limit: Int): List<SkuItemEntity>
    suspend fun all(limit: Int): List<SkuItemEntity>
    suspend fun insertSeed(items: List<SkuItemEntity>)
    suspend fun countBySource(source: String): Int
    suspend fun upsert(item: SkuItemEntity)
    suspend fun assignBin(assignment: BinAssignmentEntity)
    suspend fun removeBinAssignment(binCode: String, kind: String, key: String)
    suspend fun itemsInBin(binCode: String): List<BinAssignmentEntity>
    suspend fun binsForItem(key: String): List<BinAssignmentEntity>
}

@Dao
abstract class SkuDao {

    @Query("SELECT * FROM sku_items WHERE sku = :sku LIMIT 1")
    abstract suspend fun findBySku(sku: String): SkuItemEntity?

    @Query("SELECT * FROM sku_items WHERE relatedEans LIKE '%,' || :ean || ',%'")
    abstract suspend fun findByEan(ean: String): List<SkuItemEntity>

    @Query("SELECT * FROM sku_items ORDER BY productName COLLATE NOCASE LIMIT :limit")
    abstract suspend fun all(limit: Int): List<SkuItemEntity>

    @Query("SELECT * FROM sku_items WHERE normalizedName LIKE '%' || :token || '%' LIMIT :limit")
    abstract suspend fun byToken(token: String, limit: Int): List<SkuItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertIgnore(items: List<SkuItemEntity>)

    @Query("SELECT COUNT(*) FROM sku_items WHERE source = :source")
    abstract suspend fun countBySource(source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(item: SkuItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAssignment(assignment: BinAssignmentEntity)

    @Query("DELETE FROM bin_assignments WHERE binCode = :binCode AND itemKind = :kind AND itemKey = :key")
    abstract suspend fun deleteAssignment(binCode: String, kind: String, key: String)

    @Query("SELECT * FROM bin_assignments WHERE binCode = :binCode ORDER BY assignedAt DESC, id DESC")
    abstract suspend fun assignmentsInBin(binCode: String): List<BinAssignmentEntity>

    @Query("SELECT * FROM bin_assignments WHERE itemKey = :key ORDER BY assignedAt DESC, id DESC")
    abstract suspend fun assignmentsForItem(key: String): List<BinAssignmentEntity>

    @Transaction
    open suspend fun candidates(tokens: List<String>, limit: Int): List<SkuItemEntity> {
        val seen = LinkedHashMap<String, SkuItemEntity>()
        for (token in tokens) {
            for (row in byToken(token, limit)) seen.putIfAbsent(row.sku, row)
            if (seen.size >= limit) break
        }
        return seen.values.toList()
    }
}

class RoomSkuStore(private val dao: SkuDao) : SkuStore {
    override suspend fun findBySku(sku: String) = dao.findBySku(sku)
    override suspend fun findByEan(ean: String) = dao.findByEan(ean)
    override suspend fun candidatesForTokens(tokens: List<String>, limit: Int) = dao.candidates(tokens, limit)
    override suspend fun all(limit: Int) = dao.all(limit)
    override suspend fun insertSeed(items: List<SkuItemEntity>) = dao.insertIgnore(items)
    override suspend fun countBySource(source: String) = dao.countBySource(source)
    override suspend fun upsert(item: SkuItemEntity) = dao.upsert(item)
    override suspend fun assignBin(assignment: BinAssignmentEntity) = dao.insertAssignment(assignment)
    override suspend fun removeBinAssignment(binCode: String, kind: String, key: String) =
        dao.deleteAssignment(binCode, kind, key)
    override suspend fun itemsInBin(binCode: String) = dao.assignmentsInBin(binCode)
    override suspend fun binsForItem(key: String) = dao.assignmentsForItem(key)
}
