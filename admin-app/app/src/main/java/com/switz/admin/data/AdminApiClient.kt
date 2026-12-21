package com.switz.admin.data

import com.switz.admin.domain.ApiErrors
import com.switz.admin.domain.ReleaseItem
import com.switz.admin.domain.ReleaseParser
import com.switz.admin.domain.RequestBodies
import com.switz.admin.domain.ValidPush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ApiException(message: String) : Exception(message)

class AdminApiClient(
    private val baseUrl: String,
    private val tokenProvider: suspend () -> Result<String>,
    private val http: OkHttpClient = defaultHttpClient()
) {
    /** Returns the FCM message id when the server reports one. */
    suspend fun sendPush(push: ValidPush): Result<String?> {
        val body = call("POST", "/push", RequestBodies.push(push))
            .getOrElse { return Result.failure(it) }
        return Result.success(ReleaseParser.parseMessageId(body))
    }

    suspend fun listReleases(): Result<List<ReleaseItem>> {
        val body = call("GET", "/releases", null).getOrElse { return Result.failure(it) }
        val list = ReleaseParser.parseReleases(body)
            ?: return Result.failure(ApiException("Unexpected response from the admin API."))
        return Result.success(list)
    }

    suspend fun publishRelease(releaseId: Long): Result<Unit> {
        call("POST", "/releases/publish", RequestBodies.publish(releaseId))
            .getOrElse { return Result.failure(it) }
        return Result.success(Unit)
    }

    private suspend fun call(method: String, path: String, jsonBody: String?): Result<String> {
        if (baseUrl.isBlank()) {
            return Result.failure(
                ApiException(
                    "Admin API URL is not configured. Set adminApiBaseUrl in " +
                        "admin-app/local.properties and rebuild."
                )
            )
        }
        val token = tokenProvider().getOrElse {
            return Result.failure(ApiException(ApiErrors.SESSION_EXPIRED))
        }
        return withContext(Dispatchers.IO) { execute(method, path, jsonBody, token) }
    }

    private fun execute(method: String, path: String, jsonBody: String?, token: String): Result<String> {
        return try {
            val builder = Request.Builder()
                .url(baseUrl + path)
                .header("Authorization", "Bearer $token")
            val request = if (method == "POST") {
                builder.post((jsonBody ?: "{}").toRequestBody(JSON_TYPE)).build()
            } else {
                builder.get().build()
            }
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    if (ApiErrors.reportsFailure(text)) {
                        Result.failure(ApiException(ApiErrors.message(400, text)))
                    } else {
                        Result.success(text)
                    }
                } else {
                    Result.failure(ApiException(ApiErrors.message(response.code, text)))
                }
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(ApiException("Request timed out. Try again."))
        } catch (e: IOException) {
            Result.failure(ApiException("Network error. Check your connection."))
        } catch (e: IllegalArgumentException) {
            Result.failure(ApiException("Admin API URL is invalid. Check adminApiBaseUrl."))
        }
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
