package com.switz.admin.domain

data class AdminUser(val uid: String, val email: String?, val displayName: String?)

enum class PushKind {
    ANNOUNCEMENT,
    UPDATE,
    TIP;

    companion object {
        fun fromName(name: String): PushKind? = entries.firstOrNull { it.name == name }
    }
}

object FeatureFlags {
    val KEYS: List<String> = listOf(
        "productFinder",
        "websiteStudio",
        "googleSheets",
        "bulkStudio",
        "containerGenerator"
    )

    fun label(key: String): String = when (key) {
        "productFinder" -> "Product Finder"
        "websiteStudio" -> "Website Studio"
        "googleSheets" -> "Google Sheets"
        "bulkStudio" -> "Bulk Studio"
        "containerGenerator" -> "Container Generator"
        else -> key
    }

    fun defaults(): Map<String, Boolean> = KEYS.associateWith { true }
}

data class AppConfig(
    val maintenanceEnabled: Boolean = false,
    val maintenanceMessage: String = "",
    val minVersionCode: Int = 0,
    val forceUpdateMessage: String = "",
    val updateUrl: String = "",
    val latestVersionName: String = "",
    val features: Map<String, Boolean> = FeatureFlags.defaults()
)

enum class ReleaseStatus(val label: String) {
    DRAFT("DRAFT"),
    PRERELEASE("PRE-RELEASE"),
    LIVE("LIVE")
}

data class ReleaseItem(
    val id: Long,
    val tag: String,
    val name: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val htmlUrl: String,
    val publishedAt: String?,
    val assetCount: Int
) {
    val status: ReleaseStatus
        get() = when {
            draft -> ReleaseStatus.DRAFT
            prerelease -> ReleaseStatus.PRERELEASE
            else -> ReleaseStatus.LIVE
        }

    val canPublish: Boolean
        get() = draft && !prerelease
}

data class AuditEntry(
    val id: String,
    val action: String,
    val summary: String,
    val createdAtMillis: Long?
)
