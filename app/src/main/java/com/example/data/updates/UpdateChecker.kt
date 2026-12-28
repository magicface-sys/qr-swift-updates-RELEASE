package com.example.data.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Where BigBee Picker looks for official releases. Publish a GitHub Release (tag like `v2.2.0`) to alert users. */
object UpdateConfig {
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/magicface-sys/qr-swift-updates-release/releases/latest"

    /** Only links under this prefix are ever opened from an update notification. */
    const val TRUSTED_RELEASE_URL_PREFIX = "https://github.com/magicface-sys/"
}

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val title: String,
    val notes: String,
    val url: String
)

/** Compares dotted version strings such as `2.1.0` and `v2.10.3`; ignores suffixes like `-beta`. */
object VersionComparator {

    fun parts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val numeric = cleaned.takeWhile { it.isDigit() || it == '.' }
        return numeric.split('.')
            .filter { it.isNotEmpty() }
            .map { it.toIntOrNull() ?: 0 }
    }

    /** True only when [candidate] is a strictly higher version than [installed]. */
    fun isNewer(candidate: String, installed: String): Boolean {
        val a = parts(candidate)
        val b = parts(installed)
        if (a.isEmpty() || b.isEmpty()) return false
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}

object GithubReleaseParser {

    /** Returns null for drafts, pre-releases, malformed JSON or links outside the trusted repo owner. */
    fun parse(json: String): ReleaseInfo? {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) return null

        val tag = obj.optString("tag_name").trim()
        val url = obj.optString("html_url").trim()
        if (tag.isEmpty() || VersionComparator.parts(tag).isEmpty()) return null
        if (!url.startsWith(UpdateConfig.TRUSTED_RELEASE_URL_PREFIX)) return null

        val title = obj.optString("name").trim().ifEmpty { tag }
        val notes = obj.optString("body").trim()
        return ReleaseInfo(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            title = title,
            notes = notes,
            url = url
        )
    }
}

class UpdateChecker(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val apiUrl: String = UpdateConfig.LATEST_RELEASE_API_URL
) {

    /**
     * Asks GitHub for the latest published release. Sends no personal data or identifiers.
     * Success(null) means there is no usable release (none yet, draft or pre-release).
     */
    suspend fun fetchLatestRelease(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "QRSwift-UpdateCheck")
                .build()
            httpClient.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> null // repository has no published release yet
                    !response.isSuccessful -> throw IOException("GitHub returned HTTP ${response.code}")
                    else -> GithubReleaseParser.parse(response.body?.string().orEmpty())
                }
            }
        }
    }
}
