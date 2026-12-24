package com.example.data.sku

import android.content.Context
import com.example.R
import com.example.domain.sku.SkuNameParser
import com.example.domain.sku.SkuText
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/** The two opt-in switches, readable from any thread. Both default to off. */
class ConsentState {
    @Volatile var insights: Boolean = false
    @Volatile var contribute: Boolean = false
}

/** Turns what a person typed or a photo read into a stable key for "this text meant that item". */
object QueryKey {
    private const val MAX_LENGTH = 60
    private const val MAX_WORDS = 8
    private val indianMobile = Regex("^[6-9][0-9]{9}$")

    /** Null when the text is too short, too long or looks personal, so it is never learned or shared. */
    fun of(raw: String): String? {
        if (raw.contains('@') || raw.contains("http", ignoreCase = true)) return null
        val key = SkuText.normalize(raw)
        if (key.length < 3 || key.length > MAX_LENGTH) return null
        if (key.split(' ').size > MAX_WORDS) return null
        if (indianMobile.matches(key.replace(" ", ""))) return null
        return key
    }

    fun sanitize(text: String?, max: Int): String? =
        text?.filter { !it.isISOControl() }?.trim()?.take(max)?.takeIf { it.isNotEmpty() }
}

/** One approved "text meant that item" link sent down to every phone. */
data class ApprovedMapping(
    val queryKey: String,
    val itemKey: String,
    val itemKind: String,
    val itemName: String,
    val packSize: String?,
    val brand: String?,
    val ean: String?,
    val approvedAtMs: Long
)

interface SharedLearningGateway {
    /** Offers links to the admin review queue. Throws on failure so the caller keeps them pending. */
    suspend fun submit(entries: List<LearnedQueryEntity>)
    suspend fun fetchApproved(sinceMs: Long): List<ApprovedMapping>
}

data class SyncReport(val pushed: Int, val pulled: Int)

/**
 * Keeps the phone's learned links and the shared, admin-approved list in step.
 * Pushing only happens when the person opted in to contribute; pulling is always allowed.
 */
class SharedLearningSync(
    private val store: SkuStore,
    private val gateway: SharedLearningGateway,
    private val readLastPull: suspend () -> Long,
    private val writeLastPull: suspend (Long) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun sync(contribute: Boolean): SyncReport {
        var pushed = 0
        if (contribute) {
            val pending = store.pendingLearned(BATCH)
            if (pending.isNotEmpty()) {
                gateway.submit(pending)
                store.markLearnedSubmitted(pending.map { it.queryKey })
                pushed = pending.size
            }
        }
        val since = readLastPull()
        val approved = gateway.fetchApproved(since)
        var newest = since
        var pulled = 0
        for (a in approved) {
            newest = maxOf(newest, a.approvedAtMs)
            if (importApproved(a)) pulled++
        }
        if (newest > since) writeLastPull(newest)
        return SyncReport(pushed, pulled)
    }

    private suspend fun importApproved(a: ApprovedMapping): Boolean {
        val key = QueryKey.of(a.queryKey) ?: return false
        if (a.itemKind != BinItemKind.SKU && a.itemKind != BinItemKind.EAN) return false
        val name = QueryKey.sanitize(a.itemName, 120) ?: return false
        val itemKey = QueryKey.sanitize(a.itemKey, 20) ?: return false
        // The person's own choice on this phone always wins over the shared list.
        val existing = store.findLearned(key)
        if (existing != null && existing.origin == LearnedOrigin.LOCAL) return false

        val t = now()
        if (a.itemKind == BinItemKind.SKU && store.findBySku(itemKey) == null) {
            val parsed = SkuNameParser.parse(name)
            store.upsert(
                SkuItemEntity(
                    sku = itemKey, productName = name, normalizedName = SkuText.normalize(name),
                    brand = QueryKey.sanitize(a.brand, 60) ?: parsed.brand, category = SkuCategory.FRUIT_VEG,
                    stackingGroup = null, packSize = parsed.pack.packSize ?: QueryKey.sanitize(a.packSize, 30),
                    packValue = parsed.pack.value, packUnit = parsed.pack.unit, organic = parsed.organic,
                    relatedEans = SkuItemEntity.joinEans(listOfNotNull(QueryKey.sanitize(a.ean, 14))),
                    mrp = null, source = SkuSource.ONLINE, syncStatus = SkuSyncStatus.ONLINE_FETCHED,
                    sourceUrl = null, createdAt = t, updatedAt = t
                )
            )
        }
        store.upsertLearned(
            LearnedQueryEntity(
                queryKey = key, itemKey = itemKey, itemKind = a.itemKind, itemName = name,
                packSize = QueryKey.sanitize(a.packSize, 30), brand = QueryKey.sanitize(a.brand, 60),
                ean = QueryKey.sanitize(a.ean, 14), origin = LearnedOrigin.SHARED, shareState = ShareState.SUBMITTED,
                hits = existing?.hits ?: 0, lastUsedAt = existing?.lastUsedAt ?: 0L, updatedAt = t
            )
        )
        return true
    }

    private companion object {
        const val BATCH = 200
    }
}

class FirestoreSharedLearningGateway(
    private val appContext: Context,
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
) : SharedLearningGateway {

    override suspend fun submit(entries: List<LearnedQueryEntity>) {
        val uid = authProvider().currentUser?.uid ?: error("Sign in to contribute.")
        val db = firestoreProvider()
        for (e in entries) {
            val doc = mapOf(
                "uid" to uid,
                "queryKey" to e.queryKey,
                "itemKey" to e.itemKey,
                "itemKind" to e.itemKind,
                "itemName" to e.itemName.take(120),
                "packSize" to (e.packSize ?: ""),
                "brand" to (e.brand ?: ""),
                "ean" to (e.ean ?: ""),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("mappingSubmissions").document(submissionId(uid, e)).set(doc).await()
        }
    }

    override suspend fun fetchApproved(sinceMs: Long): List<ApprovedMapping> {
        if (authProvider().currentUser == null) return emptyList()
        val snap = firestoreProvider().collection("approvedMappings")
            .whereGreaterThan("approvedAt", Timestamp(sinceMs / 1000, ((sinceMs % 1000) * 1_000_000).toInt()))
            .orderBy("approvedAt", Query.Direction.ASCENDING)
            .limit(500)
            .get().await()
        return snap.documents.mapNotNull { d ->
            try {
                ApprovedMapping(
                    queryKey = d.getString("queryKey") ?: return@mapNotNull null,
                    itemKey = d.getString("itemKey") ?: return@mapNotNull null,
                    itemKind = d.getString("itemKind") ?: return@mapNotNull null,
                    itemName = d.getString("itemName") ?: return@mapNotNull null,
                    packSize = d.getString("packSize"),
                    brand = d.getString("brand"),
                    ean = d.getString("ean"),
                    approvedAtMs = d.getTimestamp("approvedAt")?.toDate()?.time ?: return@mapNotNull null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    companion object {
        /** Same person + same link always maps to the same document, so a retry never creates a duplicate. */
        fun submissionId(uid: String, e: LearnedQueryEntity): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("${e.queryKey}|${e.itemKind}|${e.itemKey}".toByteArray(Charsets.UTF_8))
            return uid + "_" + digest.joinToString("") { "%02x".format(it) }.take(24)
        }
    }
}
