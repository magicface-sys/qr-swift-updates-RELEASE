package com.example

import com.example.data.product.ProductLookupOutcome
import com.example.data.sku.ApprovedMapping
import com.example.data.sku.BinItemKind
import com.example.data.sku.FirestoreSharedLearningGateway
import com.example.data.sku.LearnedOrigin
import com.example.data.sku.LearnedQueryEntity
import com.example.data.sku.QueryKey
import com.example.data.sku.ShareState
import com.example.data.sku.SharedLearningGateway
import com.example.data.sku.SharedLearningSync
import com.example.data.sku.SkuLookupRepository
import com.example.data.sku.SkuLookupResult
import com.example.data.sku.SkuSeedLoader
import com.example.data.sku.SkuSource
import com.example.domain.product.barcode.BarcodeSymbology
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGateway : SharedLearningGateway {
    val submitted = ArrayList<LearnedQueryEntity>()
    var approved: List<ApprovedMapping> = emptyList()
    var failSubmit = false
    var lastSince = -1L
    override suspend fun submit(entries: List<LearnedQueryEntity>) {
        if (failSubmit) throw java.io.IOException("offline")
        submitted += entries
    }
    override suspend fun fetchApproved(sinceMs: Long): List<ApprovedMapping> {
        lastSince = sinceMs
        return approved.filter { it.approvedAtMs > sinceMs }
    }
}

private fun topOf(r: SkuLookupResult) = when (r) {
    is SkuLookupResult.Found -> r.item
    is SkuLookupResult.Candidates -> r.matches.first().item
    else -> null
}

class LearningTest {

    private suspend fun repo(contribute: Boolean = false): Pair<SkuLookupRepository, FakeSkuStore> {
        val store = FakeSkuStore()
        SkuSeedLoader(store, ::seedText).ensureSeeded()
        val ean = FakeEanSource(ProductLookupOutcome.NotFound("", BarcodeSymbology.EAN_13))
        return SkuLookupRepository(store, ean, contributeConsent = { contribute }) to store
    }

    @Test
    fun queryKeysRejectPersonalOrUselessText() {
        assertEquals("fresho beetroot 300 g", QueryKey.of("FRESHO! Beetroot 300g"))
        assertNull(QueryKey.of("ab"))
        assertNull(QueryKey.of("mail me at asha@example.com"))
        assertNull(QueryKey.of("https://example.com/x"))
        assertNull(QueryKey.of("9876543210"))
        assertNull(QueryKey.of("a ".repeat(30)))
        assertNull(QueryKey.of("one two three four five six seven eight nine"))
    }

    @Test
    fun aConfirmedChoiceIsFoundFirstNextTimeEvenForMessyText() = runBlocking {
        val (repo, store) = repo()
        val messy = "bectroot frsh 300g"
        val first = repo.lookup(messy)
        val item = (first as? SkuLookupResult.Found)?.item
            ?: (first as? SkuLookupResult.Candidates)?.matches?.firstOrNull { it.item.key == "10000047" }?.item
        // The typo-tolerant search may or may not find it; teach it explicitly as a person tapping the result would.
        val target = item ?: (repo.lookup("10000047") as SkuLookupResult.Found).item
        repo.learn(messy, target)
        assertEquals(1, store.learned.size)
        assertEquals(ShareState.LOCAL_ONLY, store.learned.values.single().shareState)

        val again = repo.lookup(messy)
        val top = when (again) {
            is SkuLookupResult.Found -> again.item
            is SkuLookupResult.Candidates -> again.matches.first().item
            else -> null
        }
        assertEquals("10000047", top?.key)
        assertEquals(2, store.learned.values.single().hits) // learn() counted 1, the lookup counted 1 more
    }

    @Test
    fun learningNeverStoresTrivialOrCodeQueries() = runBlocking {
        val (repo, store) = repo()
        val item = (repo.lookup("10000047") as SkuLookupResult.Found).item
        repo.learn("10000047", item)
        repo.learn("fresho! Beetroot 300 g", item)
        repo.learn("a@b.com", item)
        assertEquals(0, store.learned.size)
    }

    @Test
    fun contributingQueuesTheLinkOnlyWhenOptedIn() = runBlocking {
        val (off, storeOff) = repo(contribute = false)
        val (on, storeOn) = repo(contribute = true)
        val item = (off.lookup("10000047") as SkuLookupResult.Found).item
        off.learn("red root veg", item)
        on.learn("red root veg", item)
        assertEquals(ShareState.LOCAL_ONLY, storeOff.learned.getValue("red root veg").shareState)
        assertEquals(ShareState.PENDING, storeOn.learned.getValue("red root veg").shareState)
    }

    @Test
    fun syncPushesPendingOnlyWithConsentAndKeepsThemPendingWhenOffline() = runBlocking {
        val (repo, store) = repo(contribute = true)
        val item = (repo.lookup("10000047") as SkuLookupResult.Found).item
        repo.learn("red root veg", item)
        val gateway = FakeGateway()
        var last = 0L
        val sync = SharedLearningSync(store, gateway, { last }, { last = it })

        val noConsent = sync.sync(contribute = false)
        assertEquals(0, noConsent.pushed)
        assertTrue(gateway.submitted.isEmpty())

        gateway.failSubmit = true
        val failed = runCatching { sync.sync(contribute = true) }
        assertTrue(failed.isFailure)
        assertEquals(ShareState.PENDING, store.learned.getValue("red root veg").shareState)

        gateway.failSubmit = false
        assertEquals(1, sync.sync(contribute = true).pushed)
        assertEquals(ShareState.SUBMITTED, store.learned.getValue("red root veg").shareState)
        assertEquals(0, sync.sync(contribute = true).pushed)
    }

    @Test
    fun approvedLinksAreImportedAndSpeedUpLookups() = runBlocking {
        val (repo, store) = repo()
        val gateway = FakeGateway()
        gateway.approved = listOf(
            ApprovedMapping("kanda onion", "10000148", BinItemKind.SKU, "fresho! Onion 1 kg", "1 kg", "fresho!", null, 1_000),
            ApprovedMapping("stabilo boss", "4006381333931", BinItemKind.EAN, "Stabilo Boss Highlighter", "1 pc", "Stabilo", "4006381333931", 2_000),
            ApprovedMapping("new sku item", "70000009", BinItemKind.SKU, "Fresh Mango 1 kg", null, null, null, 3_000),
            ApprovedMapping("x", "1", BinItemKind.SKU, "bad key", null, null, null, 4_000),
            ApprovedMapping("weird kind", "1234", "OTHER", "Nope", null, null, null, 5_000)
        )
        var last = 0L
        val sync = SharedLearningSync(store, gateway, { last }, { last = it })
        assertEquals(3, sync.sync(contribute = false).pulled)
        assertEquals(5_000, last)

        assertEquals("10000148", topOf(repo.lookup("kanda onion"))?.key)
        val ean = topOf(repo.lookup("stabilo boss"))!!
        assertEquals("4006381333931", ean.key)
        assertEquals(BinItemKind.EAN, ean.keyKind)
        // An approved SKU the phone did not know becomes a catalogue row marked as fetched online.
        assertEquals(SkuSource.ONLINE, store.items.getValue("70000009").source)
        assertEquals("OnlineFetched", store.items.getValue("70000009").syncStatus)

        // Second sync asks only for newer links.
        sync.sync(contribute = false)
        assertEquals(5_000, gateway.lastSince)
    }

    @Test
    fun theUsersOwnChoiceBeatsTheSharedList() = runBlocking {
        val (repo, store) = repo()
        val mine = (repo.lookup("10000068") as SkuLookupResult.Found).item
        repo.learn("green pepper", mine)
        val gateway = FakeGateway()
        gateway.approved = listOf(
            ApprovedMapping("green pepper", "10000069", BinItemKind.SKU, "fresho! Capsicum - Green 500 g", "500 g", null, null, 1_000)
        )
        var last = 0L
        assertEquals(0, SharedLearningSync(store, gateway, { last }, { last = it }).sync(false).pulled)
        assertEquals("10000068", store.learned.getValue("green pepper").itemKey)
        assertEquals(LearnedOrigin.LOCAL, store.learned.getValue("green pepper").origin)
    }

    @Test
    fun submissionIdsAreStablePerPersonAndLink() {
        fun e(key: String, item: String) = LearnedQueryEntity(key, item, "SKU", "n", null, null, null,
            LearnedOrigin.LOCAL, ShareState.PENDING, 1, 0, 0)
        val a = FirestoreSharedLearningGateway.submissionId("alice", e("red veg", "1"))
        assertEquals(a, FirestoreSharedLearningGateway.submissionId("alice", e("red veg", "1")))
        assertNotEquals(a, FirestoreSharedLearningGateway.submissionId("alice", e("red veg", "2")))
        assertNotEquals(a, FirestoreSharedLearningGateway.submissionId("bob", e("red veg", "1")))
        assertTrue(a.startsWith("alice_"))
        assertNotNull(a)
    }
}
