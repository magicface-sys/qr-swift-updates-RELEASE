package com.example.data.product

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The four free Open Facts databases. Each is a separate site with its own catalogue. */
enum class FactsSource(val code: String, val host: String, val label: String, val license: String) {
    FOOD(
        "OPEN_FOOD_FACTS", "world.openfoodfacts.org", "Open Food Facts",
        "Open Database License (ODbL 1.0); product images CC BY-SA"
    ),
    BEAUTY(
        "OPEN_BEAUTY_FACTS", "world.openbeautyfacts.org", "Open Beauty Facts",
        "Open Database License (ODbL 1.0); product images CC BY-SA"
    ),
    PRODUCTS(
        "OPEN_PRODUCTS_FACTS", "world.openproductsfacts.org", "Open Products Facts",
        "Open Database License (ODbL 1.0); product images CC BY-SA"
    ),
    PET_FOOD(
        "OPEN_PET_FOOD_FACTS", "world.openpetfoodfacts.org", "Open Pet Food Facts",
        "Open Database License (ODbL 1.0); product images CC BY-SA"
    );

    fun recordUrl(barcode: String): String = "https://$host/product/$barcode"

    companion object {
        fun fromCode(code: String): FactsSource? = entries.firstOrNull { it.code == code }
    }
}

/** What one Open Facts site knows about a barcode. Missing values stay null; nothing is guessed. */
data class FactsProduct(
    val source: FactsSource,
    val barcode: String,
    val name: String,
    val brand: String?,
    val quantity: String?,
    val category: String?,
    val packaging: String?,
    val countryOfOrigin: String?,
    val imageUrl: String?,
    val sourceUrl: String,
    val remoteUpdatedAtMs: Long?
)

sealed interface FactsFetchResult {
    data class Found(val product: FactsProduct) : FactsFetchResult
    /** The database answered and does not have this barcode (or has an entry with no name). */
    data object NotFound : FactsFetchResult
    data class RateLimited(val retryAfterSeconds: Int?) : FactsFetchResult
    /** Timeout, offline, HTTP 5xx or an unreadable response. Says nothing about whether the product exists. */
    data class Failure(val message: String) : FactsFetchResult
}

/** Turns an Open Facts product-by-barcode response into a [FactsProduct]. Pure, so it is easy to test. */
object OpenFactsParser {

    const val FIELDS =
        "code,product_name,generic_name,brands,quantity,categories,packaging,origins," +
            "image_front_url,image_url,selected_images,last_modified_t"

    /** Returns null for unreadable JSON, a missing product object or an entry with no usable name. */
    fun parse(body: String, source: FactsSource, requestedBarcode: String): FactsProduct? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val status = root.opt("status")
        // v3 answers with a string ("success", "success_with_warnings", "failure"); v2 with 1 or 0.
        val failed = when (status) {
            is String -> status.equals("failure", ignoreCase = true)
            is Number -> status.toInt() == 0
            else -> false
        }
        if (failed) return null
        val product = root.optJSONObject("product") ?: return null

        val name = product.clean("product_name") ?: product.clean("generic_name") ?: return null
        val code = product.clean("code") ?: requestedBarcode
        return FactsProduct(
            source = source,
            barcode = requestedBarcode,
            name = name,
            brand = product.clean("brands"),
            quantity = product.clean("quantity"),
            category = product.clean("categories")?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            packaging = product.clean("packaging"),
            // "origins" is where ingredients come from. "countries" is where it is sold and "manufacturing_places"
            // is a place, so neither is reported as the country of origin.
            countryOfOrigin = product.clean("origins"),
            imageUrl = pickImage(product),
            sourceUrl = source.recordUrl(code.ifBlank { requestedBarcode }),
            remoteUpdatedAtMs = product.optLong("last_modified_t", 0L).takeIf { it > 0 }?.times(1000)
        )
    }

    /** Prefers a front-of-pack photo. Only https URLs from a sane length are accepted. */
    private fun pickImage(product: JSONObject): String? {
        val candidates = buildList {
            add(product.clean("image_front_url"))
            val front = product.optJSONObject("selected_images")?.optJSONObject("front")?.optJSONObject("display")
            if (front != null) {
                val keys = front.keys()
                while (keys.hasNext()) add(front.optString(keys.next()).trim().ifEmpty { null })
            }
            add(product.clean("image_url"))
        }
        return candidates.firstOrNull { it != null && isSafeImageUrl(it) }
    }

    fun isSafeImageUrl(url: String): Boolean =
        url.length <= 512 && url.startsWith("https://") && url.none { it.isWhitespace() }

    private fun JSONObject.clean(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().ifEmpty { null }
    }
}

/**
 * Calls the Open Facts product-by-barcode API (v3), one site at a time.
 * - Custom User-Agent, short timeouts, only the fields the app needs.
 * - HTTP 404 means "not in this database". 429 is respected (no hammering). 5xx and network errors back off.
 * - Calls are spaced out so a burst of lookups stays far below the public rate limit.
 */
class OpenFactsClient(
    private val http: OkHttpClient = defaultClient(),
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val baseUrl: (FactsSource) -> String = { "https://${it.host}" },
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val now: () -> Long = System::currentTimeMillis,
    private val maxAttempts: Int = 3,
    private val minSpacingMs: Long = 600L
) {
    private val spacing = Mutex()
    private var lastCallAtMs = 0L

    suspend fun fetch(barcode: String, source: FactsSource): FactsFetchResult {
        val url = runCatching {
            baseUrl(source).toHttpUrl().newBuilder()
                .addPathSegments("api/v3/product/$barcode.json")
                .addQueryParameter("fields", OpenFactsParser.FIELDS)
                .build()
        }.getOrElse { return FactsFetchResult.Failure("Invalid lookup address.") }

        var attempt = 0
        var lastFailure = "No answer from ${source.label}."
        while (attempt < maxAttempts) {
            attempt++
            awaitTurn()
            val outcome = try {
                call(url.toString())
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                lastFailure = "Could not reach ${source.label}. Check your connection."
                null
            }
            if (outcome != null) {
                val (code, body, retryAfter) = outcome
                when {
                    code == 404 -> return FactsFetchResult.NotFound
                    code == 429 -> return FactsFetchResult.RateLimited(retryAfter)
                    code in 200..299 -> {
                        if (runCatching { JSONObject(body) }.isFailure) {
                            return FactsFetchResult.Failure("${source.label} sent an unreadable answer.")
                        }
                        val product = OpenFactsParser.parse(body, source, barcode)
                        return if (product != null) FactsFetchResult.Found(product) else FactsFetchResult.NotFound
                    }
                    code in 500..599 -> lastFailure = "${source.label} is having problems (HTTP $code)."
                    else -> return FactsFetchResult.Failure("${source.label} answered HTTP $code.")
                }
            }
            if (attempt < maxAttempts) pause(BACKOFF_BASE_MS shl (attempt - 1))
        }
        return FactsFetchResult.Failure(lastFailure)
    }

    private suspend fun awaitTurn() {
        spacing.withLock {
            val wait = lastCallAtMs + minSpacingMs - now()
            if (wait > 0) pause(wait)
            lastCallAtMs = now()
        }
    }

    private data class Raw(val code: Int, val body: String, val retryAfterSeconds: Int?)

    private suspend fun call(url: String): Raw = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        try {
                            val body = r.body?.string().orEmpty()
                            val retry = r.header("Retry-After")?.trim()?.toIntOrNull()
                            if (cont.isActive) cont.resume(Raw(r.code, body, retry))
                        } catch (e: IOException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                    }
                }
            })
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT = "QRSwift-Switz/2.4 (Android; support: muviz@hotmail.com)"
        private const val BACKOFF_BASE_MS = 600L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
