package com.switz.admin.data

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.switz.admin.R
import com.switz.admin.domain.AppConfig
import com.switz.admin.domain.AuditEntry
import com.switz.admin.domain.FeatureFlags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AdminFirestoreRepository(private val appContext: Context) {

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))

    suspend fun isAdmin(uid: String): Result<Boolean> = try {
        Result.success(db.collection("admins").document(uid).get().await().exists())
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            Result.success(false)
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeConfig(): Flow<Result<AppConfig>> = callbackFlow {
        val registration = db.collection("appConfig").document("global")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(Result.failure(err))
                } else {
                    trySend(Result.success(runCatching { snap.toAppConfig() }.getOrDefault(AppConfig())))
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun getConfig(): Result<AppConfig> = try {
        val snap = db.collection("appConfig").document("global").get().await()
        Result.success(snap.toAppConfig())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Merge-write into appConfig/global, stamping updatedAt/updatedBy. */
    suspend fun mergeConfig(uid: String, fields: Map<String, Any>): Result<Unit> = try {
        val data = HashMap<String, Any>(fields)
        data["updatedAt"] = FieldValue.serverTimestamp()
        data["updatedBy"] = uid
        db.collection("appConfig").document("global").set(data, SetOptions.merge()).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun writeAudit(uid: String, action: String, summary: String): Result<Unit> = try {
        val safeSummary = summary.take(240).ifBlank { action }
        val data = hashMapOf<String, Any>(
            "action" to action.take(40),
            "summary" to safeSummary,
            "uid" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("adminAudit").add(data).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun loadAudit(limit: Long = 50L): Result<List<AuditEntry>> = try {
        val snap = db.collection("adminAudit")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
        val entries = snap.documents.map { d ->
            AuditEntry(
                id = d.id,
                action = d.getString("action").orEmpty(),
                summary = d.getString("summary").orEmpty(),
                createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time
            )
        }
        Result.success(entries)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun DocumentSnapshot?.toAppConfig(): AppConfig {
        if (this == null || !exists()) return AppConfig()
        val rawFeatures = get("features") as? Map<*, *>
        val features = FeatureFlags.KEYS.associateWith { key ->
            (rawFeatures?.get(key) as? Boolean) ?: true
        }
        return AppConfig(
            maintenanceEnabled = getBoolean("maintenanceEnabled") ?: false,
            maintenanceMessage = getString("maintenanceMessage").orEmpty(),
            minVersionCode = (getLong("minVersionCode") ?: 0L).toInt(),
            forceUpdateMessage = getString("forceUpdateMessage").orEmpty(),
            updateUrl = getString("updateUrl").orEmpty(),
            latestVersionName = getString("latestVersionName").orEmpty(),
            features = features
        )
    }
}
