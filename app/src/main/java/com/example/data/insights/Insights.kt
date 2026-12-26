package com.example.data.insights

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.BuildConfig
import com.example.R
import com.example.data.sku.ConsentState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Event types the admin dashboard understands. Anything else is rejected by the Firestore rules. */
object InsightType {
    const val APP_OPEN = "app_open"
    const val LOOKUP = "lookup"
    const val PHOTO_SCAN = "photo_scan"
    const val SHARE_IN = "share_in"
    const val LEARNED_HIT = "learned_hit"
    const val ERROR = "error"
    const val CONSENT_ON = "consent_on"
}

/**
 * One log line. Deliberately contains NO search text, NO photo and NO barcode: only what kind of thing happened.
 * [mode] is FRUIT_VEG, FMCG or BIN; [outcome] is found, candidates, not_found, unavailable, invalid, bin or error;
 * [source] is text, photo or share.
 */
data class InsightEvent(
    val type: String,
    val mode: String = "",
    val outcome: String = "",
    val source: String = ""
)

data class InsightProfile(
    val deviceName: String,
    val deviceModel: String,
    val osVersion: String,
    val appVersion: String,
    val appVersionCode: Int
) {
    companion object {
        fun current(context: Context): InsightProfile {
            val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80)
            // The name the owner gave the phone (for example "Asha's phone"), shown to the admin as asked.
            val given = runCatching { Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
            return InsightProfile(
                deviceName = (given?.takeIf { it.isNotBlank() } ?: model).take(80),
                deviceModel = model,
                osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})".take(40),
                appVersion = BuildConfig.VERSION_NAME.take(20),
                appVersionCode = BuildConfig.VERSION_CODE
            )
        }
    }
}

interface InsightSink {
    suspend fun upsertProfile(profile: InsightProfile)
    suspend fun logEvent(event: InsightEvent, appVersion: String)
    /** Deletes this person's profile and logs. Used when they switch sharing off and when the account is deleted. */
    suspend fun purgeMine()
}

class FirestoreInsightSink(
    private val appContext: Context,
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
) : InsightSink {

    override suspend fun upsertProfile(profile: InsightProfile) {
        val user = authProvider().currentUser ?: return
        val ref = firestoreProvider().collection(PROFILES).document(user.uid)
        val common = mapOf(
            "deviceName" to profile.deviceName,
            "deviceModel" to profile.deviceModel,
            "osVersion" to profile.osVersion,
            "appVersion" to profile.appVersion,
            "appVersionCode" to profile.appVersionCode.toLong(),
            "email" to (user.email ?: "").take(160),
            "displayName" to (user.displayName ?: "").take(80),
            "lastSeen" to FieldValue.serverTimestamp()
        )
        if (ref.get().await().exists()) {
            ref.update(common).await()
        } else {
            ref.set(common + mapOf("uid" to user.uid, "firstSeen" to FieldValue.serverTimestamp(),
                "consentAt" to FieldValue.serverTimestamp())).await()
        }
    }

    override suspend fun logEvent(event: InsightEvent, appVersion: String) {
        val user = authProvider().currentUser ?: return
        firestoreProvider().collection(EVENTS).add(
            mapOf(
                "uid" to user.uid, "type" to event.type, "mode" to event.mode, "outcome" to event.outcome,
                "source" to event.source, "appVersion" to appVersion.take(20), "ts" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun purgeMine() {
        val uid = authProvider().currentUser?.uid ?: return
        purgeFor(firestoreProvider(), uid)
    }

    companion object {
        const val PROFILES = "insightProfiles"
        const val EVENTS = "insightEvents"
        const val SUBMISSIONS = "mappingSubmissions"
        private const val PAGE = 400L
        private const val MAX_PAGES = 100

        /** Removes everything this app stored about [uid] for the admin dashboard. Safe to call twice. */
        suspend fun purgeFor(db: FirebaseFirestore, uid: String) {
            for (collection in listOf(EVENTS, SUBMISSIONS, "platformReports")) {
                var pages = 0
                while (pages < MAX_PAGES) {
                    val snap = db.collection(collection).whereEqualTo("uid", uid).limit(PAGE).get().await()
                    if (snap.isEmpty) break
                    snap.documents.forEach { it.reference.delete().await() }
                    pages++
                }
            }
            db.collection(PROFILES).document(uid).delete().await()
        }
    }
}

/** Fire-and-forget logging that does nothing unless the person opted in. */
class InsightReporter(
    private val sink: InsightSink,
    private val consent: ConsentState,
    private val scope: CoroutineScope,
    private val profileProvider: () -> InsightProfile
) {
    fun log(event: InsightEvent) {
        if (!consent.insights) return
        scope.launch {
            try {
                sink.logEvent(event, profileProvider().appVersion)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Logging must never disturb the app. A lost log line is acceptable.
            }
        }
    }

    /** Refreshes the profile (name, device, last seen). Call when the app or the hub opens. */
    fun touchProfile() {
        if (!consent.insights) return
        scope.launch {
            try {
                sink.upsertProfile(profileProvider())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** Called right after the person switches sharing on or off. */
    suspend fun applyConsentChange(enabled: Boolean) {
        try {
            if (enabled) {
                sink.upsertProfile(profileProvider())
                sink.logEvent(InsightEvent(InsightType.CONSENT_ON), profileProvider().appVersion)
            } else {
                sink.purgeMine()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
