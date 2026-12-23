package com.example.data.push

import android.util.Log
import com.example.QrSwiftApplication
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking

/**
 * Receives admin announcements sent as data-only FCM messages to the `switz-all` topic.
 * The payload is untrusted: it is re-validated by [PushPayloadParser] before anything is shown.
 */
class SwitzMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val payload = PushPayloadParser.parse(message.data) ?: run {
            Log.w(TAG, "Dropped invalid push payload")
            return
        }
        val container = (application as? QrSwiftApplication)?.container ?: return
        // onMessageReceived runs on a background thread; block briefly so the work finishes
        // before the system may stop the service.
        runCatching {
            runBlocking { container.notificationEventHandler.onAdminPush(payload) }
        }.onFailure {
            Log.w(TAG, "Failed to record push notification")
        }
    }

    override fun onNewToken(token: String) {
        // No token is stored or sent anywhere: delivery uses the topic subscription only.
    }

    private companion object {
        const val TAG = "SwitzPush"
    }
}
