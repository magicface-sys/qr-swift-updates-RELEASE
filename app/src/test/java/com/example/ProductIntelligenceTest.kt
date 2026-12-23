package com.example

import com.example.data.product.FactsSource
import com.example.data.product.OpenFactsClient
import com.example.data.product.OpenFactsParser
import com.example.data.product.ProductEntity
import com.example.data.product.ProductIntelligenceRepository
import com.example.data.product.ProductLocalStore
import com.example.data.product.ProductLookupOutcome
import com.example.data.product.ProductMatchMapper
import com.example.data.product.ProductMerger
import com.example.data.product.ProductScanHistoryEntity
import com.example.data.product.ProductSourceEntity
import com.example.data.product.SOURCE_USER
import com.example.data.product.SyncState
import com.example.data.product.UserProductInput
import com.example.data.product.Verification
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

private const val NUTELLA = "3017620422003"

private const val FOOD_JSON = """
{"code":"3017620422003","status":"success","product":{
 "code":"3017620422003","product_name":"Nutella","brands":"Ferrero","quantity":"400 g",
 "categories":"Spreads,Sweet spreads","origins":"","image_front_url":"https://images.openfoodfacts.org/front.jpg",
 "last_modified_t":1700000000}}
"""

private class FakeStore : ProductLocalStore {
    val products = mutableMapOf<String, ProductEntity>()
    val sourceRows = mutableListOf<ProductSourceEntity>()
    val scans = mutableListOf<ProductScanHistoryEntity>()
    override suspend fun find(barcode: String) = products[barcode]
    override suspend fun sources(barcode: String) = sourceRows.filter { it.barcode == barcode }
    override suspend fun save(product: ProductEntity, source: ProductSourceEntity?) {
        products[product.barcode] = product
        if (source != null) {
            sourceRows.removeAll { it.barcode == source.barcode && it.source == source.source }
            sourceRows.add(source)
        }
    }
    override suspend fun recordScan(scan: ProductScanHistoryEntity) { scans.add(scan) }
}

private class FakeWeb(private val handler: (host: String) -> Reply) {
    sealed interface Reply {
        data class Http(val code: Int, val body: String = "{}", val retryAfter: String? = null) : Reply
        data object Offline : Reply
    }

    val calls = AtomicInteger(0)
    val hosts = mutableListOf<String>()

    fun client(): OpenFactsClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            calls.incrementAndGet()
            val host = chain.request().url.host
            synchronized(hosts) { hosts.add(host) }
            when (val r = handler(host)) {
                is Reply.Offline -> throw IOException("offline")
                is Reply.Http -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(r.code)
                    .message("test")
                    .apply { if (r.retryAfter != null) header("Retry-After", r.retryAfter) }
                    .body(r.body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }.build()
        return OpenFactsClient(http = http, pause = {}, minSpacingMs = 0L)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductIntelligenceTest {

    private var clock = 1_000_000L

    private fun repo(store: ProductLocalStore, web: FakeWeb) =
        ProductIntelligenceRepository(store = store, client = web.client(), now = { clock })

    @Test
    fun foundProductIsSavedAndNextLookupWorksOffline() = runBlocking {
        val store = FakeStore()
        val web = FakeWeb { FakeWeb.Reply.Http(200, FOOD_JSON) }
        val r = repo(store, web)

        val first = r.lookup(NUTELLA) as ProductLookupOutcome.Found
        assertEquals("Nutella", first.product.productName)
        assertEquals("Ferrero", first.product.brand)
        assertEquals(FactsSource.FOOD.code, first.product.source)
        assertEquals(Verification.COMMUNITY, first.product.verification)
        assertFalse(first.fromCache)
        assertEquals(1, web.calls.get())
        assertEquals(1, store.sourceRows.size)
        assertEquals(1, store.products.size)

        val offline = FakeWeb { FakeWeb.Reply.Offline }
        val second = repo(store, offline).lookup(NUTELLA) as ProductLookupOutcome.Found
        assertTrue(second.fromCache)
        assertFalse(second.stale)
        assertEquals(0, offline.calls.get())
        assertEquals(1, store.products.size)
    }

    @Test
    fun missingManufacturerImageAndMrpStayUnavailable() = runBlocking {
        val body = """{"status":"success","product":{"code":"$NUTELLA","product_name":"Plain Rice","brands":""}}"""
        val store = FakeStore()
        val r = repo(store, FakeWeb { FakeWeb.Reply.Http(200, body) })
        val found = r.lookup(NUTELLA) as ProductLookupOutcome.Found
        assertNull(found.product.imageUrl)
        assertNull(found.product.manufacturer)
        assertNull(found.product.brand)
        assertNull(found.product.mrp)
        val match = ProductMatchMapper.toMatch(found.product, fromCache = false, stale = false)
        assertEquals("Brand not listed", match.brand)
        assertTrue(match.highlights.contains("Manufacturer: Not listed"))
        assertTrue(match.highlights.contains("MRP: Not listed"))
        assertEquals(ProductMatchMapper.STATUS_COMMUNITY, match.matchStatusLabel)
    }

    @Test
    fun validButUnknownBarcodeIsNotFoundNotInvalid() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Http(404, """{"status":"failure"}""") }
        val store = FakeStore()
        val out = repo(store, web).lookup(NUTELLA)
        assertTrue(out is ProductLookupOutcome.NotFound)
        assertEquals(4, web.calls.get())
        assertEquals(
            listOf(
                "world.openfoodfacts.org", "world.openbeautyfacts.org",
                "world.openproductsfacts.org", "world.openpetfoodfacts.org"
            ),
            web.hosts
        )
        assertTrue(store.products.isEmpty())
        assertFalse(store.scans.single().found)
    }

    @Test
    fun laterDatabaseIsOnlyAskedWhenEarlierOnesDoNotHaveIt() = runBlocking {
        val web = FakeWeb { host ->
            if (host == "world.openbeautyfacts.org") FakeWeb.Reply.Http(200, FOOD_JSON)
            else FakeWeb.Reply.Http(404)
        }
        val found = repo(FakeStore(), web).lookup(NUTELLA) as ProductLookupOutcome.Found
        assertEquals(FactsSource.BEAUTY.code, found.product.source)
        assertEquals(2, web.calls.get())
    }

    @Test
    fun rateLimitStopsTheChainAndSaysUnavailable() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Http(429, "{}", retryAfter = "30") }
        val out = repo(FakeStore(), web).lookup(NUTELLA)
        assertTrue(out is ProductLookupOutcome.Unavailable)
        assertEquals(1, web.calls.get())
    }

    @Test
    fun offlineWithNothingSavedIsUnavailableNotNotFound() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Offline }
        val out = repo(FakeStore(), web).lookup(NUTELLA)
        assertTrue(out is ProductLookupOutcome.Unavailable)
        // 2 databases tried, 3 attempts each, then it stops instead of trying all four.
        assertEquals(6, web.calls.get())
    }

    @Test
    fun serverErrorRetriesThenFails() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Http(500) }
        val out = repo(FakeStore(), web).lookup(NUTELLA)
        assertTrue(out is ProductLookupOutcome.Unavailable)
    }

    @Test
    fun unreadableResponseIsAFailureNotNotFound() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Http(200, "<html>oops</html>") }
        val out = repo(FakeStore(), web).lookup(NUTELLA)
        assertTrue(out is ProductLookupOutcome.Unavailable)
    }

    @Test
    fun invalidChecksumNeverHitsTheNetwork() = runBlocking {
        val web = FakeWeb { FakeWeb.Reply.Http(200, FOOD_JSON) }
        val out = repo(FakeStore(), web).lookup("3017620422004")
        assertTrue(out is ProductLookupOutcome.InvalidBarcode)
        assertEquals(0, web.calls.get())
    }

    @Test
    fun expiredCacheIsRefreshedAndOldCopyServedWhenOffline() = runBlocking {
        val store = FakeStore()
        repo(store, FakeWeb { FakeWeb.Reply.Http(200, FOOD_JSON) }).lookup(NUTELLA)

        clock += ProductIntelligenceRepository.DEFAULT_CACHE_LIFETIME_MS + 1
        val offline = FakeWeb { FakeWeb.Reply.Offline }
        val stale = repo(store, offline).lookup(NUTELLA) as ProductLookupOutcome.Found
        assertTrue(stale.fromCache)
        assertTrue(stale.stale)
        assertTrue(offline.calls.get() > 0)

        val online = FakeWeb { FakeWeb.Reply.Http(200, FOOD_JSON) }
        val fresh = repo(store, online).lookup(NUTELLA) as ProductLookupOutcome.Found
        assertFalse(fresh.fromCache)
        assertEquals(clock, store.products.getValue(NUTELLA).lastFetchedAt)
        assertEquals(1, store.products.size)
    }

    @Test
    fun userEnteredProductIsNeverOverwrittenByCommunityData() = runBlocking {
        val store = FakeStore()
        val web = FakeWeb { FakeWeb.Reply.Http(200, FOOD_JSON) }
        val r = repo(store, web)
        val saved = r.saveUserProduct(
            NUTELLA,
            UserProductInput(name = "My Hazelnut Spread", manufacturer = "Home Foods", mrp = "₹350")
        ).getOrThrow()
        assertEquals(Verification.USER_ENTERED, saved.verification)
        assertEquals(SOURCE_USER, saved.source)

        val refreshed = (r.lookup(NUTELLA, forceRefresh = true) as ProductLookupOutcome.Found).product
        assertEquals("My Hazelnut Spread", refreshed.productName)
        assertEquals("Home Foods", refreshed.manufacturer)
        assertEquals("₹350", refreshed.mrp)
        // Blank fields may still be filled from the community record.
        assertEquals("Ferrero", refreshed.brand)
        assertEquals(Verification.USER_ENTERED, refreshed.verification)
        // The community record is still kept separately.
        assertEquals("Nutella", store.sourceRows.single().productName)
    }

    @Test
    fun saveUserProductValidatesInput() = runBlocking {
        val r = repo(FakeStore(), FakeWeb { FakeWeb.Reply.Offline })
        assertTrue(r.saveUserProduct(NUTELLA, UserProductInput(name = "  ")).isFailure)
        assertTrue(r.saveUserProduct("123", UserProductInput(name = "Milk")).isFailure)
        assertTrue(
            r.saveUserProduct(NUTELLA, UserProductInput(name = "Milk", imageUrl = "http://x.com/a.jpg")).isFailure
        )
        assertTrue(
            r.saveUserProduct(NUTELLA, UserProductInput(name = "Milk", imageUrl = "https://x.com/a.jpg")).isSuccess
        )
    }

    @Test
    fun mergeNeverReplacesRealValuesWithEmptyOnes() {
        val old = entity(name = "Nutella", brand = "Ferrero", image = "https://a/1.jpg", syncStatus = SyncState.SYNCED)
        val incoming = entity(name = "Nutella 400g", brand = null, image = null)
        val merged = ProductMerger.merge(old, incoming)
        assertEquals("Nutella 400g", merged.productName)
        assertEquals("Ferrero", merged.brand)
        assertEquals("https://a/1.jpg", merged.imageUrl)
        assertEquals(SyncState.PENDING, merged.syncStatus)
        assertEquals(SyncState.SYNCED, ProductMerger.merge(old, old.copy(lastFetchedAt = 5)).syncStatus)
    }

    @Test
    fun parserReadsV3AndV2ShapesAndPicksSafeImages() {
        val v3 = OpenFactsParser.parse(FOOD_JSON, FactsSource.FOOD, NUTELLA)!!
        assertEquals("Nutella", v3.name)
        assertEquals("Spreads", v3.category)
        assertNull(v3.countryOfOrigin)
        assertEquals("https://world.openfoodfacts.org/product/$NUTELLA", v3.sourceUrl)
        assertEquals(1_700_000_000_000L, v3.remoteUpdatedAtMs)

        val v2 = """{"status":1,"product":{"code":"$NUTELLA","generic_name":"Spread","image_url":"https://x/y.jpg"}}"""
        assertEquals("Spread", OpenFactsParser.parse(v2, FactsSource.PRODUCTS, NUTELLA)!!.name)

        val unsafe = """{"status":"success","product":{"product_name":"A","image_front_url":"http://x/y.jpg","image_url":"javascript:alert(1)"}}"""
        assertNull(OpenFactsParser.parse(unsafe, FactsSource.FOOD, NUTELLA)!!.imageUrl)

        val selected = """{"status":"success","product":{"product_name":"A","selected_images":{"front":{"display":{"en":"https://x/front.jpg"}}}}}"""
        assertEquals("https://x/front.jpg", OpenFactsParser.parse(selected, FactsSource.FOOD, NUTELLA)!!.imageUrl)

        assertNull(OpenFactsParser.parse("""{"status":"failure"}""", FactsSource.FOOD, NUTELLA))
        assertNull(OpenFactsParser.parse("""{"status":"success","product":{"code":"1"}}""", FactsSource.FOOD, NUTELLA))
        assertNull(OpenFactsParser.parse("not json", FactsSource.FOOD, NUTELLA))
        assertNotNull(OpenFactsParser.parse(FOOD_JSON, FactsSource.FOOD, NUTELLA))
    }

    private fun entity(
        name: String,
        brand: String?,
        image: String?,
        syncStatus: String = SyncState.LOCAL_ONLY
    ) = ProductEntity(
        barcode = NUTELLA, barcodeFormat = "EAN-13", productName = name, brand = brand, manufacturer = null,
        imageUrl = image, category = null, quantity = null, countryOfOrigin = null, mrp = null,
        source = FactsSource.FOOD.code, sourceUrl = null, license = null, lastFetchedAt = 1, lastUpdatedAt = 1,
        syncStatus = syncStatus, verification = Verification.COMMUNITY, userEdited = false
    )
}
