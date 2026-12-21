package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Small seam so UI / tests can supply a fake remote config. */
interface RemoteConfigSource {
    val config: StateFlow<RemoteAppConfig>

    /** Idempotent. Must never throw. */
    fun start()
}

/**
 * Listens to Firestore `appConfig/global` and exposes the latest parsed config.
 *
 * Fail-open: nothing fetched / errors / offline with no cache => unrestricted.
 * The last good config is persisted in SharedPreferences (read synchronously so an offline
 * cold start still enforces the last known maintenance / force-update state).
 */
class RemoteConfigRepository(
    context: Context,
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    }
) : RemoteConfigSource {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(loadCached())
    override val config: StateFlow<RemoteAppConfig> = state

    private var registration: ListenerRegistration? = null
    private var started = false

    @Synchronized
    override fun start() {
        if (started) return
        started = true
        runCatching {
            registration = firestoreProvider()
                .collection(COLLECTION)
                .document(DOCUMENT)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        // Fail-open / keep last known state.
                        Log.w(TAG, "Remote config listener error; keeping last known config")
                        return@addSnapshotListener
                    }
                    if (!snapshot.exists()) {
                        // A cache-only miss (offline) must not erase a persisted restriction.
                        if (snapshot.metadata.isFromCache) return@addSnapshotListener
                        publish(RemoteAppConfig())
                        return@addSnapshotListener
                    }
                    publish(RemoteConfigParser.parse(snapshot.data))
                }
        }.onFailure {
            Log.w(TAG, "Remote config unavailable (Firebase not configured?)")
        }
    }

    private fun publish(newConfig: RemoteAppConfig) {
        state.value = newConfig
        persist(newConfig)
    }

    private fun persist(c: RemoteAppConfig) {
        runCatching {
            val editor = prefs.edit()
                .putBoolean("maintenanceEnabled", c.maintenanceEnabled)
                .putString("maintenanceMessage", c.maintenanceMessage)
                .putInt("minVersionCode", c.minVersionCode)
                .putString("forceUpdateMessage", c.forceUpdateMessage)
                .putString("updateUrl", c.updateUrl)
                .putString("latestVersionName", c.latestVersionName)
            for (feature in RemoteFeature.entries) {
                val v = c.features[feature.key]
                if (v == null) editor.remove(FEATURE_PREFIX + feature.key)
                else editor.putBoolean(FEATURE_PREFIX + feature.key, v)
            }
            editor.apply()
        }
    }

    private fun loadCached(): RemoteAppConfig = runCatching {
        val features = HashMap<String, Boolean>()
        for (feature in RemoteFeature.entries) {
            if (prefs.contains(FEATURE_PREFIX + feature.key)) {
                features[feature.key] = prefs.getBoolean(FEATURE_PREFIX + feature.key, true)
            }
        }
        // Re-run cached values through the parser so tampered / odd stored values are re-validated.
        RemoteConfigParser.parse(
            mapOf(
                "maintenanceEnabled" to prefs.getBoolean("maintenanceEnabled", false),
                "maintenanceMessage" to prefs.getString("maintenanceMessage", ""),
                "minVersionCode" to prefs.getInt("minVersionCode", 0),
                "forceUpdateMessage" to prefs.getString("forceUpdateMessage", ""),
                "updateUrl" to prefs.getString("updateUrl", ""),
                "latestVersionName" to prefs.getString("latestVersionName", ""),
                "features" to features
            )
        )
    }.getOrDefault(RemoteAppConfig())

    private companion object {
        const val TAG = "RemoteConfig"
        const val PREFS_NAME = "switz_remote_config"
        const val COLLECTION = "appConfig"
        const val DOCUMENT = "global"
        const val FEATURE_PREFIX = "feature_"
    }
}
