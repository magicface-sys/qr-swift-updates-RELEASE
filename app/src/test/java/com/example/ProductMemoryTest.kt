package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.product.ProductEntity
import com.example.data.product.ProductFinderRepository
import com.example.data.product.ProductImageCache
import com.example.data.product.ProductMemoryRepository
import com.example.data.product.ProductRefreshMode
import com.example.data.product.SyncState
import com.example.data.product.Verification
import com.example.domain.product.MatchConfidence
import com.example.domain.product.ProductMatch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductMemoryTest {

    private lateinit var db: AppDatabase
    private var clock = 1_000_000L
    private var mode = ProductRefreshMode.PERMANENT
    private lateinit var memory: ProductMemoryRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        memory = ProductMemoryRepository(db.cachedProductDao(), db.productDao(), { mode }, { clock })
    }

    @After
    fun tearDown() = db.close()

    private fun match(
        name: String, code: String? = "8901234567890", brand: String = "Amul", id: String = "off_$code",
        image: String? = null, price: String? = null
    ) = ProductMatch(
        id = id, name = name, brand = brand, code = code, description = "$brand $name",
        imageUrl = image, sourceWebsiteName = "Open Food Facts", sourceUrl = "https://example.org/p",
        priceHint = price, confidence = MatchConfidence.VERIFIED_BARCODE
    )

    @Test
    fun normalizeAndTokens() {
        assertEquals("amul taaza milk 1l", ProductMemoryRepository.normalize("  Amul-Taaza  MILK, 1L! "))
        assertEquals("creme", ProductMemoryRepository.normalize("Crème"))
        assertEquals(listOf("chocolate", "cadbury", "dairy"), ProductMemoryRepository.tokensOf("Cadbury Dairy Chocolate"))
        assertEquals("8901234567890", ProductMemoryRepository.normalizeCode("8901234567890"))
        assertNull(ProductMemoryRepository.normalizeCode("amul milk"))
        assertEquals("₹" to "45", ProductMemoryRepository.splitPrice("₹45"))
        assertEquals("INR" to "45.00", ProductMemoryRepository.splitPrice("INR 45.00"))
        assertEquals(null to "about 45", ProductMemoryRepository.splitPrice("about 45"))
    }

    @Test
    fun savedProductIsFoundByNameAndByEan() = runBlocking {
        memory.remember(listOf(match("Taaza Milk")))
        val byName = memory.lookup("amul milk")
        assertNotNull(byName)
        assertEquals("Taaza Milk", byName!!.matches.single().name)
        val byEan = memory.lookup("", "8901234567890")
        assertEquals("Taaza Milk", byEan!!.matches.single().name)
        assertEquals("Taaza Milk", memory.lookup("8901234567890")!!.matches.single().name)
        assertNull(memory.lookup("parle biscuits"))
    }

    @Test
    fun sameProductIsNeverSavedTwice() = runBlocking {
        memory.remember(listOf(match("Taaza Milk", id = "a")))
        clock += 5_000
        memory.remember(listOf(match("Taaza Milk 1L", id = "b"), match("Taaza Milk", id = "c")))
        assertEquals(1, memory.observeCount().first())
        val row = db.cachedProductDao().findByKey("8901234567890")!!
        assertEquals("Taaza Milk", row.productName.take(10))
        assertEquals(1_000_000L, row.firstSearchedAt)
        assertEquals(1_005_000L, row.lastUpdatedAt)
    }

    @Test
    fun nameOnlyProductsAreDeduplicatedByBrandAndName() = runBlocking {
        memory.remember(listOf(match("Blue Pen", code = null, id = "x1", brand = "Reynolds")))
        memory.remember(listOf(match("blue  pen", code = null, id = "x2", brand = "reynolds")))
        assertEquals(1, memory.observeCount().first())
    }

    @Test
    fun emptyNewDataNeverErasesSavedData() = runBlocking {
        memory.remember(listOf(match("Taaza Milk", image = "https://img.example/a.jpg", price = "₹30")))
        memory.remember(listOf(match("Taaza Milk", image = null, price = null).copy(description = "")))
        val row = db.cachedProductDao().findByKey("8901234567890")!!
        assertEquals("https://img.example/a.jpg", row.imageUrl)
        assertEquals("30", row.price)
        assertEquals("₹", row.currency)
        assertTrue(row.description!!.isNotBlank())
    }

    @Test
    fun refreshModesDecideWhenACopyIsOld() = runBlocking {
        memory.remember(listOf(match("Taaza Milk")))
        clock += 10L * 24 * 60 * 60 * 1000
        mode = ProductRefreshMode.PERMANENT
        assertTrue(memory.lookup("milk")!!.fresh)
        mode = ProductRefreshMode.DAYS_7
        assertFalse(memory.lookup("milk")!!.fresh)
        mode = ProductRefreshMode.HOURS_24
        assertFalse(memory.lookup("milk")!!.fresh)
    }

    @Test
    fun clearCacheKeepsOnlyProductsThePersonTypedIn() = runBlocking {
        memory.remember(listOf(match("Taaza Milk")))
        fun product(code: String, user: Boolean) = ProductEntity(
            barcode = code, barcodeFormat = "EAN-13", productName = "P$code", brand = null, manufacturer = null,
            imageUrl = null, category = null, quantity = null, countryOfOrigin = null, mrp = null,
            source = if (user) "USER" else "OFF", sourceUrl = null, license = null, lastFetchedAt = 1, lastUpdatedAt = 1,
            syncStatus = SyncState.LOCAL_ONLY,
            verification = if (user) Verification.USER_ENTERED else Verification.COMMUNITY, userEdited = user
        )
        db.productDao().upsertProduct(product("111", user = false))
        db.productDao().upsertProduct(product("222", user = true))
        memory.clearCache()
        assertEquals(0, memory.observeCount().first())
        assertNull(db.productDao().findProduct("111"))
        assertNotNull(db.productDao().findProduct("222"))
    }

    @Test
    fun migration8To9CreatesTheSameSchemaAsRoom() {
        val sql = db.openHelper.writableDatabase
        val expected = schemaOf(sql, "product_memory")
        assertTrue(expected.isNotEmpty())
        sql.execSQL("DROP TABLE `product_memory`")
        AppDatabase.MIGRATION_8_9.migrate(sql)
        assertEquals(expected, schemaOf(sql, "product_memory"))
    }

    private fun schemaOf(db: SupportSQLiteDatabase, table: String): List<String> {
        val out = mutableListOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) out += "col:${c.getString(1)}:${c.getString(2)}:${c.getInt(3)}:${c.getInt(5)}"
        }
        db.query("SELECT name, sql FROM sqlite_master WHERE type='index' AND tbl_name='$table' AND sql IS NOT NULL ORDER BY name").use { c ->
            while (c.moveToNext()) out += "idx:${c.getString(0)}:${c.getString(1).replace("IF NOT EXISTS ", "")}"
        }
        return out.sorted()
    }

    // --- Search flow through the Product Finder repository ---------------------------------------------------

    private fun offlineClient(counter: AtomicInteger) = OkHttpClient.Builder()
        .addInterceptor { counter.incrementAndGet(); throw IOException("offline") }
        .build()

    @Test
    fun savedSearchIsAnsweredWithoutAnyOnlineRequest() = runBlocking {
        memory.remember(listOf(match("Taaza Milk")))
        val calls = AtomicInteger()
        val repo = ProductFinderRepository(offlineClient(calls), memory = memory)
        val result = repo.searchByProductName("amul taaza")
        assertTrue(result.fromCache)
        assertFalse(result.stale)
        assertEquals("Taaza Milk", result.matches.single().name)
        assertNotNull(result.cachedAt)
        assertEquals(0, calls.get())
    }

    @Test
    fun failedRefreshKeepsTheSavedCopy() = runBlocking {
        memory.remember(listOf(match("Taaza Milk")))
        val calls = AtomicInteger()
        val repo = ProductFinderRepository(offlineClient(calls), memory = memory)
        val result = repo.searchByProductName("amul taaza", forceRefresh = true)
        assertTrue(calls.get() > 0)
        assertTrue(result.fromCache)
        assertTrue(result.stale)
        assertEquals("Taaza Milk", result.matches.single().name)
        assertEquals(1, memory.observeCount().first())
    }

    @Test
    fun nothingSavedAndOfflineIsAnError() {
        val repo = ProductFinderRepository(offlineClient(AtomicInteger()), memory = memory)
        val failed = runCatching { runBlocking { repo.searchByProductName("unknown gadget") } }
        assertTrue(failed.isFailure)
    }

    // --- Image cache --------------------------------------------------------------------------------------------

    @Test
    fun imageIsDownloadedOnceAndBadDataIsRejected() = runBlocking {
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "pm_images_test")
        dir.deleteRecursively()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0, 1, 2, 3)
        val calls = AtomicInteger()
        val cache = ProductImageCache(dir) { url -> calls.incrementAndGet(); if (url.endsWith("good.png")) png else "<html>".toByteArray() }
        val a = cache.ensure("https://img.example/good.png")
        val b = cache.ensure("https://img.example/good.png")
        assertNotNull(a)
        assertEquals(a, b)
        assertEquals(1, calls.get())
        assertNull(cache.ensure("https://img.example/broken.png"))
        assertNull(cache.ensure("http://img.example/insecure.png"))
        cache.deleteAll(listOfNotNull(a?.absolutePath))
        assertFalse(a!!.exists())
    }
}
