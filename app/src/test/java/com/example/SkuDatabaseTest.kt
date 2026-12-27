package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.sku.BinAssignmentEntity
import com.example.data.sku.SkuSeedLoader
import com.example.data.sku.SkuSource
import com.example.data.sku.RoomSkuStore
import com.example.domain.sku.SkuSeedParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkuDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun seed(): String = File("src/main/assets/sku_seed.txt").readText(Charsets.UTF_8)

    @Test
    fun seedLoadsOnceAndKeepsUserEdits() = runBlocking {
        val store = RoomSkuStore(db.skuDao())
        val loader = SkuSeedLoader(store, ::seed)
        assertEquals(100, loader.ensureSeeded())
        assertEquals(0, loader.ensureSeeded())
        val row = db.skuDao().findBySku("10000047")!!
        db.skuDao().upsert(row.copy(productName = "Mine", source = SkuSource.USER))
        loader.ensureSeeded()
        assertEquals("Mine", db.skuDao().findBySku("10000047")?.productName)
        assertEquals(100, db.skuDao().all(1000).size)
    }

    @Test
    fun tokenAndEanQueriesWork() = runBlocking {
        val dao = db.skuDao()
        dao.insertIgnore(SkuSeedParser.parse(seed(), 0L).items)
        val tomatoes = dao.candidates(listOf("tomato"), 50)
        assertTrue(tomatoes.size >= 4 && tomatoes.all { it.normalizedName.contains("tomato") })

        val item = dao.findBySku("10000201")!!
        dao.upsert(item.copy(relatedEans = com.example.data.sku.SkuItemEntity.joinEans(listOf("4006381333931", "5000112637922"))))
        assertEquals("10000201", dao.findByEan("5000112637922").single().sku)
        assertTrue(dao.findByEan("500011263792").isEmpty()) // a partial code never matches
        assertNull(dao.findBySku("00000000"))
    }

    @Test
    fun binAssignmentsAreUniquePerItemAndBin() = runBlocking {
        val dao = db.skuDao()
        fun a(bin: String, key: String) = BinAssignmentEntity(binCode = bin, itemKind = "SKU", itemKey = key, label = null, assignedAt = 1)
        dao.insertAssignment(a("Z-16-A-15", "10000047"))
        dao.insertAssignment(a("Z-16-A-15", "10000047"))
        dao.insertAssignment(a("I-01-A-1", "10000047"))
        assertEquals(1, dao.assignmentsInBin("Z-16-A-15").size)
        assertEquals(2, dao.assignmentsForItem("10000047").size)
        dao.deleteAssignment("Z-16-A-15", "SKU", "10000047")
        assertNotNull(dao.assignmentsForItem("10000047").singleOrNull())
    }

    @Test
    fun learnedQueriesPersistAndPendingOnesAreFound() = runBlocking {
        val dao = db.skuDao()
        fun l(k: String, share: String) = com.example.data.sku.LearnedQueryEntity(k, "10000047", "SKU", "n", null, null, null,
            "LOCAL", share, 1, 1, 1)
        dao.upsertLearned(l("red veg", "PENDING"))
        dao.upsertLearned(l("beet", "LOCAL_ONLY"))
        assertEquals(listOf("red veg"), dao.pendingLearned(10).map { it.queryKey })
        dao.markSubmitted(listOf("red veg"))
        assertTrue(dao.pendingLearned(10).isEmpty())
        assertEquals("SUBMITTED", dao.findLearned("red veg")?.shareState)
        assertEquals(2, dao.learnedCount())
    }

    /** The hand-written 5 to 6 migration must produce exactly the tables and indices Room expects. */
    @Test
    fun migration5To6CreatesTheSameSchemaAsRoom() {
        val sql = db.openHelper.writableDatabase
        val tables = listOf("sku_items", "bin_assignments", "learned_queries")
        val expected = tables.associateWith { schemaOf(sql, it) }
        assertTrue(expected.values.all { it.isNotEmpty() })
        tables.forEach { sql.execSQL("DROP TABLE `$it`") }
        AppDatabase.MIGRATION_5_6.migrate(sql)
        AppDatabase.MIGRATION_7_8.migrate(sql) // sku_items gained four columns after version 6
        tables.forEach { assertEquals("Schema of $it", expected.getValue(it), schemaOf(sql, it)) }
    }

    @Test
    fun migration6To7CreatesTheSameSchemaAsRoom() {
        val sql = db.openHelper.writableDatabase
        val expected = schemaOf(sql, "platform_marks")
        assertTrue(expected.isNotEmpty())
        sql.execSQL("DROP TABLE `platform_marks`")
        AppDatabase.MIGRATION_6_7.migrate(sql)
        assertEquals(expected, schemaOf(sql, "platform_marks"))
    }

    @Test
    fun migration7To8AddsTheCatalogColumns() {
        val sql = db.openHelper.writableDatabase
        val expected = schemaOf(sql, "sku_items")
        assertTrue(expected.any { it.contains("company") })
        sql.execSQL("DROP TABLE `sku_items`")
        sql.execSQL(
            "CREATE TABLE `sku_items` (`sku` TEXT NOT NULL, `productName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, " +
                "`brand` TEXT, `category` TEXT NOT NULL, `stackingGroup` TEXT, `packSize` TEXT, `packValue` REAL, " +
                "`packUnit` TEXT, `organic` INTEGER NOT NULL, `relatedEans` TEXT NOT NULL, `mrp` TEXT, " +
                "`source` TEXT NOT NULL, `syncStatus` TEXT NOT NULL, `sourceUrl` TEXT, `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`sku`))"
        )
        sql.execSQL("CREATE INDEX IF NOT EXISTS `index_sku_items_normalizedName` ON `sku_items` (`normalizedName`)")
        sql.execSQL("CREATE INDEX IF NOT EXISTS `index_sku_items_stackingGroup` ON `sku_items` (`stackingGroup`)")
        AppDatabase.MIGRATION_7_8.migrate(sql)
        assertEquals(expected, schemaOf(sql, "sku_items"))
    }

    private fun schemaOf(sql: SupportSQLiteDatabase, table: String): List<String> {
        val out = mutableListOf<String>()
        sql.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) {
                out += "col ${c.getString(1)} ${c.getString(2)} nn=${c.getInt(3)} d=${c.getString(4)} pk=${c.getInt(5)}"
            }
        }
        sql.query("PRAGMA index_list(`$table`)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                val unique = c.getInt(2)
                val cols = mutableListOf<String>()
                sql.query("PRAGMA index_info(`$name`)").use { ic -> while (ic.moveToNext()) cols += ic.getString(2) }
                out += "idx $name unique=$unique cols=$cols"
            }
        }
        return out.sorted()
    }
}
