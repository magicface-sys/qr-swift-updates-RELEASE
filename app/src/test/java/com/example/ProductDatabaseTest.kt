package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.product.ProductEntity
import com.example.data.product.ProductScanHistoryEntity
import com.example.data.product.ProductSourceEntity
import com.example.data.product.SyncState
import com.example.data.product.Verification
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun product(name: String, barcode: String = "3017620422003") = ProductEntity(
        barcode = barcode, barcodeFormat = "EAN-13", productName = name, brand = "Ferrero", manufacturer = null,
        imageUrl = null, category = null, quantity = null, countryOfOrigin = null, mrp = null,
        source = "OPEN_FOOD_FACTS", sourceUrl = null, license = null, lastFetchedAt = 1, lastUpdatedAt = 1,
        syncStatus = SyncState.LOCAL_ONLY, verification = Verification.COMMUNITY, userEdited = false
    )

    private fun source(name: String, fetchedAt: Long = 1) = ProductSourceEntity(
        barcode = "3017620422003", source = "OPEN_FOOD_FACTS", productName = name, brand = null, imageUrl = null,
        category = null, quantity = null, countryOfOrigin = null, sourceUrl = null, license = null,
        fetchedAt = fetchedAt, remoteUpdatedAt = null
    )

    @Test
    fun insertUpdateAndReadBack() = runBlocking {
        val dao = db.productDao()
        assertNull(dao.findProduct("3017620422003"))
        dao.saveProductAndSource(product("Nutella"), source("Nutella"))
        assertEquals("Nutella", dao.findProduct("3017620422003")?.productName)
        assertEquals(1, dao.findSources("3017620422003").size)
    }

    @Test
    fun sameBarcodeNeverCreatesADuplicateRow() = runBlocking {
        val dao = db.productDao()
        dao.saveProductAndSource(product("Nutella"), source("Nutella", fetchedAt = 1))
        dao.saveProductAndSource(product("Nutella 400g"), source("Nutella 400g", fetchedAt = 2))
        assertEquals("Nutella 400g", dao.findProduct("3017620422003")?.productName)
        val rows = dao.findSources("3017620422003")
        assertEquals(1, rows.size)
        assertEquals("Nutella 400g", rows.single().productName)
    }

    @Test
    fun leadingZerosAreKept() = runBlocking {
        val dao = db.productDao()
        dao.saveProductAndSource(product("Cola", barcode = "0036000291452"), null)
        assertNotNull(dao.findProduct("0036000291452"))
        assertNull(dao.findProduct("36000291452"))
    }

    @Test
    fun scanHistoryIsTrimmed() = runBlocking {
        val dao = db.productDao()
        repeat(5) { i ->
            dao.insertScan(
                ProductScanHistoryEntity(
                    barcode = "3017620422003", barcodeFormat = "EAN-13", scannedAt = i.toLong(),
                    found = true, source = null
                )
            )
        }
        dao.trimScans(2)
        val remaining = db.openHelper.writableDatabase
            .query("SELECT scannedAt FROM product_scan_history ORDER BY scannedAt")
            .use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        assertEquals(listOf(3L, 4L), remaining)
    }

    /** The hand-written 4 to 5 migration must produce exactly the tables and indices Room expects. */
    @Test
    fun migration4To5CreatesTheSameSchemaAsRoom() {
        val sql = db.openHelper.writableDatabase
        val tables = listOf("products", "product_sources", "product_scan_history")
        val expected = tables.associateWith { schemaOf(sql, it) }
        assertTrue(expected.values.all { it.isNotEmpty() })

        tables.forEach { sql.execSQL("DROP TABLE `$it`") }
        AppDatabase.MIGRATION_4_5.migrate(sql)

        tables.forEach { assertEquals("Schema of $it", expected.getValue(it), schemaOf(sql, it)) }
    }

    private fun schemaOf(sql: SupportSQLiteDatabase, table: String): List<String> {
        val out = mutableListOf<String>()
        sql.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) {
                // name, type, notnull, default, pk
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
