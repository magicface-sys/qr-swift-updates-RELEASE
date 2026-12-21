package com.switz.admin.domain

import org.json.JSONArray
import org.json.JSONObject

object RequestBodies {
    fun push(push: ValidPush): String {
        val o = JSONObject()
        o.put("title", push.title)
        o.put("body", push.body)
        o.put("kind", push.kind.name)
        val url = push.url
        if (!url.isNullOrEmpty()) {
            o.put("url", url)
        }
        return o.toString()
    }

    fun publish(releaseId: Long): String {
        val o = JSONObject()
        o.put("releaseId", releaseId)
        return o.toString()
    }
}

object ApiErrors {
    const val SESSION_EXPIRED = "Session expired, sign in again"
    const val NOT_ALLOWED = "Not allowed"

    fun errorCode(body: String): String? {
        return try {
            val o = JSONObject(body)
            if (o.isNull("error")) null else o.optString("error", "").takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    /** True when a 2xx body explicitly says {"ok": false}. */
    fun reportsFailure(body: String): Boolean {
        return try {
            val o = JSONObject(body)
            o.has("ok") && !o.optBoolean("ok", true)
        } catch (e: Exception) {
            false
        }
    }

    private fun humanize(code: String): String {
        return when (code) {
            "already_published" -> "This release is already published"
            else -> code.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    }

    fun message(status: Int, body: String): String {
        val code = errorCode(body)
        return when (status) {
            401 -> SESSION_EXPIRED
            403 -> NOT_ALLOWED
            413 -> if (code != null) humanize(code) else "Request too large"
            400 -> if (code != null) humanize(code) else "Request rejected (HTTP 400)"
            404 -> "Admin API route not found. Check adminApiBaseUrl."
            405 -> "Method not allowed"
            502 -> "Upstream service (FCM or GitHub) failed. Try again later."
            else -> if (code != null) humanize(code) else "Server error (HTTP $status)"
        }
    }
}

object ReleaseParser {
    private fun str(o: JSONObject, key: String): String =
        if (o.isNull(key)) "" else o.optString(key, "")

    /** Returns null when the body is not a valid releases response. */
    fun parseReleases(body: String): List<ReleaseItem>? {
        return try {
            val root = JSONObject(body)
            val arr: JSONArray = root.optJSONArray("releases") ?: return null
            val list = ArrayList<ReleaseItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", -1L)
                if (id < 0L) continue
                val published = if (o.isNull("publishedAt")) null else o.optString("publishedAt", "").ifBlank { null }
                list.add(
                    ReleaseItem(
                        id = id,
                        tag = str(o, "tag"),
                        name = str(o, "name"),
                        draft = o.optBoolean("draft", false),
                        prerelease = o.optBoolean("prerelease", false),
                        htmlUrl = str(o, "htmlUrl"),
                        publishedAt = published,
                        assetCount = o.optInt("assetCount", 0)
                    )
                )
            }
            list
        } catch (e: Exception) {
            null
        }
    }

    fun parseMessageId(body: String): String? {
        return try {
            val o = JSONObject(body)
            if (o.isNull("messageId")) null else o.optString("messageId", "").ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }
}
