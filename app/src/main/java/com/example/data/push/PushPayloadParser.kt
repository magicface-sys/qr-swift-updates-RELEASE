package com.example.data.push

import com.example.data.updates.UpdateConfig

/** Notification topic every BigBee Picker install subscribes to (single source of truth). */
const val SWITZ_ALL_TOPIC = "switz-all"

enum class AdminPushKind { ANNOUNCEMENT, UPDATE, TIP }

data class AdminPushPayload(
    val title: String,
    val body: String,
    val kind: AdminPushKind,
    /** Blank, or under the trusted release URL prefix. */
    val url: String,
    val sentAt: Long
)

/**
 * Notification entries cannot carry a tap-through URL (the Room entity has no URL column), so a
 * trusted link is appended to the message text when it fits the repository's 320 char limit.
 */
fun AdminPushPayload.displayMessage(maxLen: Int = 320): String {
    if (url.isBlank()) return body
    val combined = body + "\n" + url
    return if (combined.length <= maxLen) combined else body
}

/** Pure validation of an FCM data payload. Treats all input as untrusted. */
object PushPayloadParser {
    const val MAX_TITLE = 65
    const val MAX_BODY = 240
    const val MAX_URL = 300

    fun parse(data: Map<String, String>): AdminPushPayload? {
        val title = clean(data["title"], MAX_TITLE) ?: return null
        val body = clean(data["body"], MAX_BODY) ?: return null
        val kind = AdminPushKind.entries.firstOrNull { it.name == data["kind"]?.trim() } ?: return null

        val rawUrl = data["url"].orEmpty().trim()
        val url = if (
            rawUrl.length <= MAX_URL &&
            rawUrl.none { it.isISOControl() || it.isWhitespace() } &&
            rawUrl.startsWith(UpdateConfig.TRUSTED_RELEASE_URL_PREFIX)
        ) rawUrl else ""

        val sentAt = data["sentAt"]?.trim()?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
        return AdminPushPayload(title = title, body = body, kind = kind, url = url, sentAt = sentAt)
    }

    /** Strips control characters and trims. Returns null when empty or longer than [maxLen] (tampered). */
    private fun clean(raw: String?, maxLen: Int): String? {
        if (raw == null) return null
        val cleaned = raw.filterNot { it.isISOControl() }.trim()
        if (cleaned.isEmpty() || cleaned.length > maxLen) return null
        return cleaned
    }
}
