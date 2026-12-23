package com.example.data.remote

/**
 * Remote app status read from the public Firestore document `appConfig/global`.
 * Every default means "no restriction" so a missing document / field fails open.
 */
data class RemoteAppConfig(
    val maintenanceEnabled: Boolean = false,
    val maintenanceMessage: String = "",
    /** Installed versionCode below this must update. 0 = off. */
    val minVersionCode: Int = 0,
    val forceUpdateMessage: String = "",
    /** Blank, or a URL under [com.example.data.updates.UpdateConfig.TRUSTED_RELEASE_URL_PREFIX]. */
    val updateUrl: String = "",
    val latestVersionName: String = "",
    /** Keys are [RemoteFeature.key]. A missing key means the feature is enabled. */
    val features: Map<String, Boolean> = emptyMap()
)

enum class RemoteFeature(val key: String) {
    PRODUCT_FINDER("productFinder"),
    WEBSITE_STUDIO("websiteStudio"),
    GOOGLE_SHEETS("googleSheets"),
    BULK_STUDIO("bulkStudio"),
    CONTAINER_GENERATOR("containerGenerator")
}

/** Limits from the shared admin contract. */
object RemoteConfigLimits {
    const val MAX_MESSAGE_LEN = 300
    const val MAX_URL_LEN = 300
    const val MAX_VERSION_NAME_LEN = 32
}
