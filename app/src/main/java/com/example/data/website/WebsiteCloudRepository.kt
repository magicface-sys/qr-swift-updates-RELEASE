package com.example.data.website

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.WebsiteDraftDao
import com.example.data.local.WebsiteDraftEntity
import com.example.domain.website.WebsiteProject
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudWebsiteDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val siteId: String = "",
    val name: String = "",
    val slug: String = "",
    val category: String = "",
    val deploymentStatus: String = "DRAFT",
    val hostingProvider: String = "CLOUDFLARE_PAGES",
    val publishedUrl: String = "",
    val payloadJson: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class GuestMigrationSummary(
    val migratedCount: Int,
    val skippedDuplicates: Int
)

interface WebsiteCloudSyncGateway {
    suspend fun syncProjectToCloud(userId: String, project: WebsiteProject): Result<Unit>
    suspend fun fetchCloudProjects(userId: String): Result<List<WebsiteProject>>
    suspend fun deleteCloudProject(userId: String, siteId: String): Result<Unit>
}

class FirestoreWebsiteCloudGateway(
    private val appContext: Context,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth },
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
) : WebsiteCloudSyncGateway {

    companion object {
        private const val USERS_COLLECTION = "users"
        private const val WEBSITES_SUBCOLLECTION = "websites"
        private const val MAX_PAYLOAD_BYTES = 700_000
    }

    private fun requireSignedInOwner(expectedUserId: String): String {
        val currentUid = authProvider().currentUser?.uid
            ?: error("Sign in with Google to synchronize websites to the cloud.")
        check(currentUid == expectedUserId && currentUid.isNotBlank()) {
            "Signed-in user mismatch; refusing cross-user website write."
        }
        return currentUid
    }

    override suspend fun syncProjectToCloud(userId: String, project: WebsiteProject): Result<Unit> {
        val path = "$USERS_COLLECTION/$userId/$WEBSITES_SUBCOLLECTION/${project.id}"
        return try {
            val uid = requireSignedInOwner(userId)
            val json = project.copy(isGuestDraft = false, cloudSyncedAtMs = System.currentTimeMillis()).toJsonString()
            require(json.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES) {
                "Website project exceeds cloud document limit. Trim embedded images before cloud sync."
            }
            val safePublishedUrl = project.publishedUrl.trim().take(300).let { url ->
                if (url.startsWith("https://")) url else ""
            }
            val docRef = firestoreProvider()
                .collection(USERS_COLLECTION)
                .document(uid)
                .collection(WEBSITES_SUBCOLLECTION)
                .document(project.id)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "siteId" to project.id,
                    "name" to project.name.take(80),
                    "slug" to project.slug.take(64),
                    "category" to project.category.name,
                    "deploymentStatus" to project.deploymentStatus.name,
                    "hostingProvider" to project.hostingProvider.name,
                    "publishedUrl" to safePublishedUrl,
                    "payloadJson" to json,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updateMap = mapOf(
                    "name" to project.name.take(80),
                    "slug" to project.slug.take(64),
                    "category" to project.category.name,
                    "deploymentStatus" to project.deploymentStatus.name,
                    "hostingProvider" to project.hostingProvider.name,
                    "publishedUrl" to safePublishedUrl,
                    "payloadJson" to json,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun fetchCloudProjects(userId: String): Result<List<WebsiteProject>> {
        val path = "$USERS_COLLECTION/$userId/$WEBSITES_SUBCOLLECTION"
        return try {
            val uid = requireSignedInOwner(userId)
            val snap = firestoreProvider()
                .collection(USERS_COLLECTION)
                .document(uid)
                .collection(WEBSITES_SUBCOLLECTION)
                .get()
                .await()
            val sites = snap.documents.mapNotNull { doc ->
                val raw = doc.getString("payloadJson") ?: return@mapNotNull null
                WebsiteProject.fromJsonString(raw).getOrNull()?.copy(
                    isGuestDraft = false,
                    cloudSyncedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
            Result.success(sites)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteCloudProject(userId: String, siteId: String): Result<Unit> {
        val path = "$USERS_COLLECTION/$userId/$WEBSITES_SUBCOLLECTION/$siteId"
        return try {
            val uid = requireSignedInOwner(userId)
            firestoreProvider()
                .collection(USERS_COLLECTION)
                .document(uid)
                .collection(WEBSITES_SUBCOLLECTION)
                .document(siteId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

/**
 * Unified offline-first Website Studio repository combining local Room drafts (Guest & Offline)
 * with Firestore cloud sync and explicit Guest-to-Account migration.
 */
class WebsiteRepository(
    private val draftDao: WebsiteDraftDao,
    private val cloudGateway: WebsiteCloudSyncGateway
) {
    fun observeProjects(): Flow<List<WebsiteProject>> =
        draftDao.observeAllDrafts().map { entities ->
            entities.mapNotNull { entity ->
                WebsiteProject.fromJsonString(entity.payloadJson).getOrNull()
            }
        }

    suspend fun saveLocalProject(project: WebsiteProject, ownerUid: String = ""): WebsiteProject {
        val stamped = project.copy(updatedAtMs = System.currentTimeMillis())
        draftDao.upsert(stamped.toEntity(ownerUid))
        return stamped
    }

    suspend fun saveAndOptionallySync(
        project: WebsiteProject,
        signedInUserId: String?
    ): Result<WebsiteProject> {
        val savedLocal = saveLocalProject(
            project = project.copy(isGuestDraft = signedInUserId == null),
            ownerUid = signedInUserId.orEmpty()
        )
        if (signedInUserId.isNullOrBlank()) {
            return Result.success(savedLocal)
        }
        return cloudGateway.syncProjectToCloud(signedInUserId, savedLocal).map {
            val synced = savedLocal.copy(
                isGuestDraft = false,
                cloudSyncedAtMs = System.currentTimeMillis()
            )
            draftDao.upsert(synced.toEntity(signedInUserId))
            synced
        }
    }

    suspend fun deleteProject(siteId: String, signedInUserId: String?): Result<Unit> {
        draftDao.deleteById(siteId)
        return if (!signedInUserId.isNullOrBlank()) {
            cloudGateway.deleteCloudProject(signedInUserId, siteId)
        } else {
            Result.success(Unit)
        }
    }

    suspend fun countPendingGuestDrafts(): Int = draftDao.countGuestDrafts()

    /**
     * Imports local guest drafts into the newly signed-in user's Firestore account without
     * ever silently deleting local copies and while deduplicating against existing cloud sites.
     */
    suspend fun migrateGuestDraftsToAccount(userId: String): Result<GuestMigrationSummary> {
        return try {
            val guestDrafts = draftDao.getPendingGuestDrafts()
            if (guestDrafts.isEmpty()) {
                return Result.success(GuestMigrationSummary(0, 0))
            }
            val existingCloudIds = cloudGateway.fetchCloudProjects(userId)
                .getOrDefault(emptyList())
                .map { it.id }
                .toHashSet()

            var migrated = 0
            var skipped = 0
            guestDrafts.forEach { entity ->
                val project = WebsiteProject.fromJsonString(entity.payloadJson).getOrNull() ?: return@forEach
                if (project.id in existingCloudIds) {
                    skipped++
                } else {
                    val migratedProject = project.copy(
                        isGuestDraft = false,
                        cloudSyncedAtMs = System.currentTimeMillis()
                    )
                    cloudGateway.syncProjectToCloud(userId, migratedProject).getOrThrow()
                    draftDao.upsert(migratedProject.toEntity(userId))
                    migrated++
                }
            }
            Result.success(GuestMigrationSummary(migratedCount = migrated, skippedDuplicates = skipped))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullCloudProjectsToLocalCache(userId: String): Result<Int> {
        return cloudGateway.fetchCloudProjects(userId).map { cloudSites ->
            var merged = 0
            cloudSites.forEach { site ->
                val existing = draftDao.getById(site.id)
                if (existing == null || site.updatedAtMs >= existing.updatedAtMs) {
                    draftDao.upsert(site.toEntity(userId))
                    merged++
                }
            }
            merged
        }
    }

    private fun WebsiteProject.toEntity(ownerUid: String): WebsiteDraftEntity = WebsiteDraftEntity(
        id = id,
        name = name,
        slug = slug,
        category = category.name,
        deploymentStatus = deploymentStatus.name,
        hostingProvider = hostingProvider.name,
        publishedUrl = publishedUrl,
        payloadJson = toJsonString(),
        isGuestDraft = isGuestDraft,
        ownerUid = ownerUid,
        cloudSyncedAtMs = cloudSyncedAtMs,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )
}
