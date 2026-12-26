package com.example

import com.example.data.product.ProductEntity
import com.example.data.product.ProductLookupOutcome
import com.example.data.product.SyncState
import com.example.data.product.Verification
import com.example.data.sku.BinAssignmentEntity
import com.example.data.sku.BinItemKind
import com.example.data.sku.EanSource
import com.example.data.sku.LearnedQueryEntity
import com.example.data.sku.ShareState
import com.example.data.sku.ResultOrigin
import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuItemEntity
import com.example.data.sku.SkuLookupRepository
import com.example.data.sku.SkuLookupResult
import com.example.data.sku.SkuSeedLoader
import com.example.data.sku.SkuSource
import com.example.data.sku.SkuStore
import com.example.domain.sku.DetectorMode
import com.example.domain.sku.OcrCandidateExtractor
import com.example.domain.sku.SkuNameParser
import com.example.domain.sku.SkuSearchRanker
import com.example.domain.sku.SkuSeedParser
import com.example.domain.sku.SkuText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

internal fun seedText(): String = File("src/main/assets/sku_seed.txt").readText(Charsets.UTF_8)

internal class FakeSkuStore : SkuStore {
    val items = LinkedHashMap<String, SkuItemEntity>()
    val bins = ArrayList<BinAssignmentEntity>()
    override suspend fun findBySku(sku: String) = items[sku]
    override suspend fun findByEan(ean: String) = items.values.filter { it.relatedEans.contains(",$ean,") }
    override suspend fun candidatesForTokens(tokens: List<String>, limit: Int) =
        items.values.filter { i -> tokens.any { i.normalizedName.contains(it) } }.take(limit)
    override suspend fun all(limit: Int) = items.values.take(limit)
    override suspend fun insertSeed(items: List<SkuItemEntity>) { items.forEach { this.items.putIfAbsent(it.sku, it) } }
    override suspend fun countBySource(source: String) = items.values.count { it.source == source }
    override suspend fun upsert(item: SkuItemEntity) { items[item.sku] = item }
    override suspend fun assignBin(assignment: BinAssignmentEntity) {
        if (bins.none { it.binCode == assignment.binCode && it.itemKind == assignment.itemKind && it.itemKey == assignment.itemKey })
            bins += assignment
    }
    override suspend fun removeBinAssignment(binCode: String, kind: String, key: String) {
        bins.removeAll { it.binCode == binCode && it.itemKind == kind && it.itemKey == key }
    }
    override suspend fun itemsInBin(binCode: String) = bins.filter { it.binCode == binCode }
    override suspend fun binsForItem(key: String) = bins.filter { it.itemKey == key }
    val learned = LinkedHashMap<String, LearnedQueryEntity>()
    override suspend fun findLearned(queryKey: String) = learned[queryKey]
    override suspend fun upsertLearned(entry: LearnedQueryEntity) { learned[entry.queryKey] = entry }
    override suspend fun pendingLearned(limit: Int) = learned.values.filter { it.shareState == ShareState.PENDING }.take(limit)
    override suspend fun markLearnedSubmitted(queryKeys: List<String>) {
        queryKeys.forEach { k -> learned[k]?.let { learned[k] = it.copy(shareState = ShareState.SUBMITTED) } }
    }
    override suspend fun learnedCount() = learned.size
}

internal class FakeEanSource(var outcome: ProductLookupOutcome) : EanSource {
    var calls = 0
    override suspend fun lookup(raw: String): ProductLookupOutcome { calls++; return outcome }
    override suspend fun searchByName(query: String, limit: Int): List<ProductEntity> = emptyList()
}

class SmartDetectorsLogicTest {

    private val eanBrand = "4006381333931"

    private fun product(barcode: String = eanBrand) = ProductEntity(
        barcode = barcode, barcodeFormat = "EAN-13", productName = "Highlighter", brand = "Stabilo", manufacturer = null,
        imageUrl = null, category = null, quantity = "1 pc", countryOfOrigin = null, mrp = null,
        source = "OPEN_PRODUCTS_FACTS", sourceUrl = null, license = null, lastFetchedAt = 1, lastUpdatedAt = 1,
        syncStatus = SyncState.LOCAL_ONLY, verification = Verification.COMMUNITY, userEdited = false
    )

    private suspend fun seededRepo(ean: FakeEanSource = FakeEanSource(ProductLookupOutcome.NotFound("", com.example.domain.product.barcode.BarcodeSymbology.EAN_13))):
        Triple<SkuLookupRepository, FakeSkuStore, FakeEanSource> {
        val store = FakeSkuStore()
        SkuSeedLoader(store, ::seedText).ensureSeeded()
        return Triple(SkuLookupRepository(store, ean), store, ean)
    }

    // ---- seed ----

    @Test
    fun seedFileHasAll100SkusAndNoRejectedLines() {
        val r = SkuSeedParser.parse(seedText(), 0L)
        assertEquals(emptyList<String>(), r.rejectedLines)
        assertEquals(100, r.items.size)
        val byGroup = r.items.groupingBy { it.stackingGroup }.eachCount()
        assertEquals(12, byGroup["FV_FM"])
        assertEquals(4, byGroup["FV_Bulk"])
        assertEquals(65, byGroup["FV_SM"])
        assertEquals(15, byGroup["Leafy_HV"])
        assertEquals(4, byGroup["CutVeg"])
        assertTrue(r.items.all { it.category == SkuCategory.FRUIT_VEG && it.source == SkuSource.SEED })
    }

    @Test
    fun namesAreParsedIntoBrandPackAndOrganic() {
        val items = SkuSeedParser.parse(seedText(), 0L).items.associateBy { it.sku }
        assertEquals("300 g", items.getValue("10000047").packSize)
        assertEquals("fresho!", items.getValue("10000047").brand)
        assertEquals("Hoovu Fresh", items.getValue("40196765").brand)
        assertEquals("1 pc", items.getValue("10000074").packSize)       // not the approx. 400 to 600 g
        assertEquals("500 g", items.getValue("10000027").packSize)      // not the approx. 3-4 pcs
        assertEquals("2 ft", items.getValue("40149663").packSize)
        assertEquals("1 kg", items.getValue("10000148").packSize)
        assertEquals("1 pack", items.getValue("40218332").packSize)
        assertTrue(items.getValue("40023472").organic)
        assertFalse(items.getValue("10000148").organic)
    }

    @Test
    fun seedLoaderIsIdempotentAndKeepsUserEdits() = runBlocking {
        val store = FakeSkuStore()
        val loader = SkuSeedLoader(store, ::seedText)
        assertEquals(100, loader.ensureSeeded())
        assertEquals(0, loader.ensureSeeded())
        store.upsert(store.items.getValue("10000047").copy(productName = "My beetroot", source = SkuSource.USER))
        loader.ensureSeeded()
        assertEquals("My beetroot", store.items.getValue("10000047").productName)
        assertEquals(100, store.items.size)
    }

    @Test
    fun brokenSeedNeverThrows() = runBlocking {
        val loader = SkuSeedLoader(FakeSkuStore(), { throw java.io.IOException("missing") })
        assertEquals(0, loader.ensureSeeded())
    }

    // ---- text and ranking ----

    @Test
    fun normalizeTreatsPackSizesAlike() {
        assertEquals("500 g tomato", SkuText.normalize("500g Tomato!"))
        assertEquals(SkuText.normalize("Tomato 500 g"), SkuText.normalize("TOMATO 500g"))
    }

    @Test
    fun rankerIsCaseInsensitivePartialAndTypoTolerant() {
        val items = SkuSeedParser.parse(seedText(), 0L).items
        assertEquals("10000201", SkuSearchRanker.rank("TOMATO 500g", items).first().item.sku)
        assertTrue(SkuSearchRanker.rank("tomato", items).all { it.item.normalizedName.contains("tomato") })
        assertTrue(SkuSearchRanker.rank("tomatto", items).any { it.item.sku == "10000201" })
        assertTrue(SkuSearchRanker.rank("bannana", items).any { it.item.sku == "10000025" })
        assertTrue(SkuSearchRanker.rank("zzzzqq", items).isEmpty())
        assertTrue(SkuSearchRanker.rank("   ", items).isEmpty())
    }

    // ---- OCR extraction ----

    @Test
    fun extractorFindsSkuBinMrpAndName() {
        val c = OcrCandidateExtractor.extract("fresho! Beetroot 300 g\n10000047\nMRP Rs. 25.00\nY - 16 - A - 3\nBatch No: AB123")
        assertEquals(listOf("10000047"), c.numericCodes.map { it.digits })
        assertEquals(listOf("Y-16-A-3"), c.binCodes)
        assertEquals("25.00", c.mrp)
        assertEquals("AB123", c.batch)
        assertEquals("fresho! Beetroot 300 g", c.nameLines.first())
        assertEquals("300 g", c.pack.packSize)
    }

    @Test
    fun extractorRepairsOcrLookalikeDigitsButNotWords() {
        val fixed = OcrCandidateExtractor.extract("SKU 10O00O47")
        assertTrue(fixed.numericCodes.any { it.digits == "10000047" })
        val words = OcrCandidateExtractor.extract("BOLISSOB SOBBIOIS")
        assertTrue(words.numericCodes.isEmpty())
    }

    @Test
    fun routingDependsOnTheActiveDetector() {
        val c = OcrCandidateExtractor.extract("Stabilo Boss Highlighter\n10000047\n$eanBrand\nY-16-A-3")
        assertEquals("10000047", OcrCandidateExtractor.route(DetectorMode.FRUIT_VEG, c)?.query)
        assertEquals(eanBrand, OcrCandidateExtractor.route(DetectorMode.FMCG, c)?.query)
        assertEquals("Y-16-A-3", OcrCandidateExtractor.route(DetectorMode.BIN, c)?.query)
        assertNull(OcrCandidateExtractor.route(DetectorMode.FMCG, OcrCandidateExtractor.extract("")))
    }

    @Test
    fun containerIdsAreNotMistakenForBinsOrNames() {
        val c = OcrCandidateExtractor.extract("TMP-2185598608-FMCG-A\n-093406-13\nI-01-A-1")
        assertEquals(listOf("TMP-2185598608-FMCG-A-093406-13"), c.containerIds)
        assertEquals(listOf("I-01-A-1"), c.binCodes)
        assertTrue(c.nameLines.isEmpty())
    }

    @Test
    fun sharedLinksAndTextBecomeSearchQueries() {
        assertEquals("10000047", OcrCandidateExtractor.queryFromSharedText("https://shop.example/pd/10000047/fresho-beetroot-300-g/"))
        assertEquals("nutella spread", OcrCandidateExtractor.queryFromSharedText("https://example.com/search?q=nutella+spread"))
        assertEquals("fresho beetroot 300 g", OcrCandidateExtractor.queryFromSharedText("Look https://shop.example/p/fresho-beetroot-300-g"))
        assertEquals("fresho tomato", OcrCandidateExtractor.queryFromSharedText("fresho tomato"))
    }

    // ---- lookup repository ----

    @Test
    fun skuLookupReturnsNameWeightAndStackingGroup() = runBlocking {
        val (repo) = seededRepo()
        val r = repo.lookup("10000047", DetectorMode.FRUIT_VEG) as SkuLookupResult.Found
        assertEquals("fresho! Beetroot 300 g", r.item.name)
        assertEquals("300 g", r.item.packSize)
        assertEquals("FV_FM", r.item.stackingGroup)
        assertEquals(ResultOrigin.BUILT_IN, r.item.origin)
        assertTrue(r.item.relatedEans.isEmpty())
    }

    @Test
    fun nameLookupReturnsEveryMatchingSku() = runBlocking {
        val (repo) = seededRepo()
        val r = repo.lookup("Tomato") as SkuLookupResult.Candidates
        val skus = r.matches.map { it.item.key }
        assertTrue(skus.containsAll(listOf("10000201", "10000203", "10000200", "40022638")))
        val typo = repo.lookup("tomatto 500g") as SkuLookupResult.Candidates
        assertTrue(typo.matches.any { it.item.key == "10000201" })
    }

    @Test
    fun unknownValidEanGoesOnlineOnceThenLinkedEansWorkOffline() = runBlocking {
        val ean = FakeEanSource(ProductLookupOutcome.Found(product(), emptyList(), fromCache = false))
        val (repo, store, source) = seededRepo(ean)
        val online = repo.lookup(eanBrand, DetectorMode.FMCG) as SkuLookupResult.Found
        assertEquals(ResultOrigin.ONLINE, online.item.origin)
        assertEquals(1, source.calls)

        assertNull(repo.linkEan("10000047", eanBrand))
        val offline = repo.lookup(eanBrand, DetectorMode.FMCG) as SkuLookupResult.Found
        assertEquals("10000047", offline.item.key)
        assertEquals(listOf(eanBrand), offline.item.relatedEans)
        assertEquals(1, source.calls)
        // A seed row that gains a linked EAN becomes the user's own, so the built-in list never resets it.
        assertEquals(SkuSource.USER, store.items.getValue("10000047").source)
    }

    @Test
    fun invalidCodeNeverTriggersAnOnlineCall() = runBlocking {
        val (repo, _, source) = seededRepo()
        val r = repo.lookup("99999999", DetectorMode.FRUIT_VEG) as SkuLookupResult.NotFound
        assertTrue(r.browserSearchUrl.startsWith("https://www.google.com/search?q="))
        assertEquals(0, source.calls)
        assertTrue(repo.lookup("12345678901234567890") is SkuLookupResult.NotFound ||
            repo.lookup("12345678901234567890") is SkuLookupResult.Invalid)
        assertEquals(0, source.calls)
    }

    @Test
    fun offlineOnlineLookupReportsUnavailableNotNotFound() = runBlocking {
        val ean = FakeEanSource(ProductLookupOutcome.Unavailable("No internet connection."))
        val (repo) = seededRepo(ean)
        assertTrue(repo.lookup(eanBrand) is SkuLookupResult.Unavailable)
    }

    @Test
    fun binsHoldSkusAndContainersAndRejectBadCodes() = runBlocking {
        val (repo) = seededRepo()
        repo.assignToBin("y-16-a-3", BinItemKind.SKU, "10000047", "fresho! Beetroot 300 g")
        repo.assignToBin("Y-16-A-3", BinItemKind.SKU, "10000047", null) // duplicate ignored
        repo.assignToBin("Y-16-A-3", BinItemKind.CONTAINER, "GP25-GU-BC-E4758", null)
        repo.assignToBin("nonsense", BinItemKind.SKU, "10000068", null)
        repo.assignToBin("Z-16-A-15", BinItemKind.SKU, "10000068", null) // no such aisle
        assertTrue(repo.lookup("Z-16-A-15") is SkuLookupResult.Invalid)
        val bin = repo.lookup(" y - 16 - a - 3 ") as SkuLookupResult.BinContents
        assertEquals("Y-16-A-3", bin.binCode)
        assertEquals(2, bin.items.size)
        assertEquals(listOf("Y-16-A-3"), (repo.lookup("10000047") as SkuLookupResult.Found).item.bins)
        repo.removeFromBin("Y-16-A-3", BinItemKind.CONTAINER, "GP25-GU-BC-E4758")
        assertEquals(1, (repo.lookup("Y-16-A-3") as SkuLookupResult.BinContents).items.size)
    }

    @Test
    fun savingItemsValidatesAndNormalisesEans() = runBlocking {
        val (repo, store) = seededRepo()
        assertNotNull(repo.saveItem("12", "x", SkuCategory.FMCG, null, null, emptyList(), null))
        assertNotNull(repo.saveItem("70000001", "Stabilo Boss 1 pc", SkuCategory.FMCG, "", null, listOf("1234567890123"), null))
        assertNull(repo.saveItem("70000001", "Stabilo Boss 1 pc", SkuCategory.FMCG, "", "Stabilo", listOf(eanBrand, eanBrand), "99"))
        val saved = store.items.getValue("70000001")
        assertEquals(",$eanBrand,", saved.relatedEans)
        assertEquals("Stabilo", saved.brand)
        assertEquals("1 pc", saved.packSize)
        assertEquals("70000001", (repo.lookup(eanBrand) as SkuLookupResult.Found).item.key)
    }
}
