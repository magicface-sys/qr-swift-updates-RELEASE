package com.example.data.remote

import com.example.data.updates.UpdateConfig

/** Defensive conversion of an untrusted Firestore document map into [RemoteAppConfig]. */
object RemoteConfigParser {

    fun parse(data: Map<String, Any?>?): RemoteAppConfig {
        if (data == null) return RemoteAppConfig()

        val maintenanceEnabled = (data["maintenanceEnabled"] as? Boolean) ?: false
        val maintenanceMessage = cleanText(data["maintenanceMessage"], RemoteConfigLimits.MAX_MESSAGE_LEN, allowNewlines = true)
        val minVersionCode = parseVersionCode(data["minVersionCode"])
        val forceUpdateMessage = cleanText(data["forceUpdateMessage"], RemoteConfigLimits.MAX_MESSAGE_LEN, allowNewlines = true)
        val rawUrl = (data["updateUrl"] as? String).orEmpty().trim()
        val updateUrl = if (
            rawUrl.length <= RemoteConfigLimits.MAX_URL_LEN &&
            rawUrl.none { it.isISOControl() || it.isWhitespace() } &&
            (rawUrl.isEmpty() || rawUrl.startsWith(UpdateConfig.TRUSTED_RELEASE_URL_PREFIX))
        ) rawUrl else ""
        val latestVersionName = cleanText(data["latestVersionName"], RemoteConfigLimits.MAX_VERSION_NAME_LEN, allowNewlines = false)

        val features = HashMap<String, Boolean>()
        val rawFeatures = data["features"] as? Map<*, *>
        if (rawFeatures != null) {
            for (feature in RemoteFeature.entries) {
                val value = rawFeatures[feature.key]
                if (value is Boolean) features[feature.key] = value
            }
        }

        return RemoteAppConfig(
            maintenanceEnabled = maintenanceEnabled,
            maintenanceMessage = maintenanceMessage,
            minVersionCode = minVersionCode,
            forceUpdateMessage = forceUpdateMessage,
            updateUrl = updateUrl,
            latestVersionName = latestVersionName,
            features = features
        )
    }

    private fun parseVersionCode(value: Any?): Int {
        val number = value as? Number ?: return 0
        val asDouble = number.toDouble()
        if (asDouble.isNaN() || asDouble < 0.0) return 0
        if (asDouble >= Int.MAX_VALUE.toDouble()) return Int.MAX_VALUE
        return number.toLong().toInt()
    }

    internal fun cleanText(value: Any?, maxLen: Int, allowNewlines: Boolean): String {
        val raw = value as? String ?: return ""
        val cleaned = buildString {
            for (ch in raw) {
                when {
                    ch == '\n' && allowNewlines -> append(ch)
                    ch.isISOControl() -> Unit
                    else -> append(ch)
                }
            }
        }.trim()
        return cleaned.take(maxLen)
    }
}
