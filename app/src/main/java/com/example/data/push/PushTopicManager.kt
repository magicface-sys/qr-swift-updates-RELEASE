package com.example.data.push

import android.util.Log
import com.example.data.notifications.NotificationPreferences
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Subscribes to [SWITZ_ALL_TOPIC] only while notifications are on AND the Tips & Updates
 * category is on; otherwise unsubscribes. Never throws (Firebase may be unconfigured).
 */
class PushTopicManager(
    private val subscribe: (String) -> Unit = { topic ->
        FirebaseMessaging.getInstance().subscribeToTopic(topic)
    },
    private val unsubscribe: (String) -> Unit = { topic ->
        FirebaseMessaging.getInstance().unsubscribeFromTopic(topic)
    }
) {
    companion object {
        fun shouldSubscribe(prefs: NotificationPreferences): Boolean =
            prefs.masterEnabled && prefs.tipsUpdatesEnabled
    }

    fun sync(wantsTopic: Boolean) {
        runCatching {
            if (wantsTopic) subscribe(SWITZ_ALL_TOPIC) else unsubscribe(SWITZ_ALL_TOPIC)
        }.onFailure {
            Log.w("PushTopic", "Topic sync skipped (Firebase not configured?)")
        }
    }
}
