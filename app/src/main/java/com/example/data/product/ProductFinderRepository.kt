package com.example.data.product

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.domain.product.LocalScanExtraction
import com.example.domain.product.MatchConfidence
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.product.ProductMatch
import com.example.domain.product.ProductSearchResult
import com.example.domain.product.VisualIdentificationSummary
import com.example.domain.product.barcode.BarcodeSymbology
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "ProductFinderRepo"
private val USER_AGENT = "QRSwift/${BuildConfig.VERSION_NAME} (Android; support: muviz@hotmail.com)"
private const val AI_TIMEOUT_MS = 60_000L

/**
 * Production Product Finder repository combining:
 * 1. Live retail barcode & product catalogs via OkHttp (Open Food Facts v2, Open Products Facts, UPCitemdb).
 * 2. Official Google Firebase AI Logic (`gemini-3.8-flash` with strict JSON `responseSchema`) for
 *    visual product recognition (packaging, brand, model, visually similar product matching) and
 *    cross-category product identification.
 */
class ProductFinderRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val intelligence: ProductIntelligenceRepository? = null,
    /** Saved products (Smart Persistent Product Memory). Null keeps the old online-only behaviour. */
    val memory: ProductMemoryRepository? = null
) {

    // Lazily initialized Firebase AI Logic model (never evaluated at class construction time)
    private val visualProductModel by lazy {
        val matchSchema = Schema.obj(
            properties = mapOf(
                "name" to Schema.string(description = "Full product name"),
                "brand" to Schema.string(description = "Brand or manufacturer name"),
                "model" to Schema.string(description = "Model number or variant", nullable = true),
                "code" to Schema.string(description = "EAN, UPC, GTIN, or SKU if known", nullable = true),
                "category" to Schema.string(description = "Product category", nullable = true),
                "description" to Schema.string(description = "Concise 1-2 sentence product summary"),
                "sourceWebsiteName" to Schema.string(description = "Official manufacturer or major retailer site name"),
                "sourceUrl" to Schema.string(description = "Valid https:// manufacturer or product search URL"),
                "priceHint" to Schema.string(description = "Typical retail price range if known", nullable = true),
                "confidence" to Schema.enumeration(
                    values = listOf("HIGH", "MEDIUM", "LOW"),
                    description = "Visual or textual match confidence"
                ),
                "highlights" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 4 key product attributes or identifying details"
                )
            ),
            optionalProperties = listOf("model", "code", "category", "priceHint")
        )

        val responseSchema = Schema.obj(
            properties = mapOf(
                "detectedName" to Schema.string(description = "Best identified product name"),
                "brand" to Schema.string(description = "Detected brand name or Unknown"),
                "model" to Schema.string(description = "Detected model or SKU number", nullable = true),
                "category" to Schema.string(description = "Product category", nullable = true),
                "extractedCode" to Schema.string(description = "EAN, UPC, GTIN, or SKU visible or known", nullable = true),
                "packagingDetails" to Schema.string(description = "Visible packaging, size, color, or label details", nullable = true),
                "confidence" to Schema.enumeration(
                    values = listOf("HIGH", "MEDIUM", "LOW"),
                    description = "Overall identification confidence"
                ),
                "recommendedQuery" to Schema.string(description = "Clean product search query for online lookup"),
                "matches" to Schema.array(
                    items = matchSchema,
                    description = "3 to 5 closest matching and visually similar products"
                )
            ),
            optionalProperties = listOf("model", "category", "extractedCode", "packagingDetails")
        )

        val config = generationConfig {
            responseMimeType = "application/json"
            this.responseSchema = responseSchema
            temperature = 0.2f
        }

        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config
        )
    }

    /**
     * Mode 1: Direct lookup by barcode (EAN-8/13, UPC-A/E, GTIN-14).
     * Uses the local-first engine: saved copy on the phone, then the free Open Food / Beauty / Products / Pet Food
     * Facts databases one at a time. No paid or AI service is involved.
     */
    suspend fun lookupBarcode(
        rawCode: String,
        hint: BarcodeSymbology? = null,
        forceRefresh: Boolean = false
    ): ProductLookupOutcome {
        val engine = intelligence
            ?: return ProductLookupOutcome.Unavailable("The product database is not available on this device.")
        return engine.lookup(rawCode, hint, forceRefresh)
    }

    /** Saves a product the user typed in for a barcode that no database knows. */
    suspend fun saveManualProduct(rawBarcode: String, input: UserProductInput): Result<ProductEntity> {
        val engine = intelligence
            ?: return Result.failure(IllegalStateException("The product database is not available on this device."))
        return engine.saveUserProduct(rawBarcode, input)
    }

    /**
     * Mode 2: Search by Product Name (or user-corrected query from Scan to Select).
     * Combines live online product catalog search (for real product images & EANs) with
     * Gemini structured product matching for broad cross-category coverage.
     */
    /**
     * Local first: products already saved on this phone are shown without any online request (unless the refresh
     * setting says the copy is old, or [forceRefresh] is true). Otherwise the online catalogs are asked and every
     * catalog result is saved. If the online request fails, the saved copy is shown instead of an error.
     */
    suspend fun searchByProductName(
        query: String,
        extractedCode: String? = null,
        forceRefresh: Boolean = false
    ): ProductSearchResult {
        val clean = query.trim()
        require(clean.isNotEmpty()) { "Please enter a product name to search." }
        val saved = memory?.let { runCatching { it.lookup(clean, extractedCode) }.getOrNull() }
        if (saved != null && saved.fresh && !forceRefresh) return cachedResult(saved, stale = false)

        val online = try {
            searchByProductNameOnline(clean, extractedCode)
        } catch (e: TimeoutCancellationException) {
            if (saved != null) return cachedResult(saved, stale = true)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep the saved copy when the network fails; it is never overwritten by a failed request.
            if (saved != null) return cachedResult(saved, stale = true)
            throw e
        }
        // AI guesses ("ai_" ids) are not saved as facts; only results from the product catalogs are.
        memory?.remember(online.matches.filter { !it.id.startsWith("ai_") })
        return online
    }

    private fun cachedResult(hit: CacheHit, stale: Boolean): ProductSearchResult {
        val top = hit.matches.first()
        return ProductSearchResult(
            summary = VisualIdentificationSummary(
                detectedName = top.name,
                brand = top.brand,
                model = top.model,
                category = top.category,
                extractedCode = top.code,
                confidenceLabel = "Saved on this phone",
                recommendedQuery = top.name,
                usedVisualCloud = false,
                usedLocalOcr = false
            ),
            matches = hit.matches,
            sourceNote = if (stale) {
                "Showing products saved on this phone. They could not be refreshed, so they may be out of date."
            } else {
                "Loaded from this phone (works offline). Tap Refresh to look for newer or more products online."
            },
            fromCache = true,
            cachedAt = hit.updatedAt,
            stale = stale
        )
    }

    private suspend fun searchByProductNameOnline(
        query: String,
        extractedCode: String? = null
    ): ProductSearchResult = coroutineScope {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Please enter a product name to search." }

        val catalogDeferred = async {
            val byCode = if (!extractedCode.isNullOrBlank()) {
                lookupBarcodeCatalogs(extractedCode)
            } else emptyList()
            val byName = searchOnlineCatalogsByName(cleanQuery)
            mergeMatches(byCode, byName)
        }

        val aiDeferred = async {
            runCatching {
                queryGeminiByText(
                    prompt = buildString {
                        appendLine("Find the closest matching commercial products for search query: \"$cleanQuery\".")
                        if (!extractedCode.isNullOrBlank()) {
                            appendLine("Associated barcode/SKU hint: \"$extractedCode\".")
                        }
                        appendLine("Return the primary match and 3-5 visually or functionally similar product alternatives.")
                        appendLine("Provide brand, model, EAN/UPC/SKU if widely known, concise description, key highlights, and valid https:// manufacturer or retailer search URLs.")
                    },
                    fallbackCode = extractedCode
                )
            }
        }

        val catalogMatches = catalogDeferred.await()
        val aiOutcome = aiDeferred.await()

        val aiResult = aiOutcome.getOrNull()
        val aiError = aiOutcome.exceptionOrNull()
        if (aiError is CancellationException && aiError !is TimeoutCancellationException) {
            throw aiError
        }

        if (catalogMatches.isEmpty() && aiResult == null) {
            throw aiError ?: IllegalStateException("Unable to search products right now. Check your internet connection and try again.")
        }

        val merged = mergeMatches(catalogMatches, aiResult?.matches.orEmpty())
        val enrichedMatches = attachCatalogImagesIfMissing(merged, catalogMatches)

        val summary = aiResult?.summary ?: enrichedMatches.firstOrNull()?.let { top ->
            VisualIdentificationSummary(
                detectedName = top.name,
                brand = top.brand,
                model = top.model,
                category = top.category,
                extractedCode = top.code ?: extractedCode,
                confidenceLabel = top.matchStatusLabel,
                recommendedQuery = cleanQuery,
                usedVisualCloud = false,
                usedLocalOcr = false
            )
        }

        ProductSearchResult(
            summary = summary,
            matches = enrichedMatches,
            sourceNote = when {
                catalogMatches.isNotEmpty() && aiResult != null ->
                    "Combined live product catalogs and Google AI product matching."
                catalogMatches.isNotEmpty() ->
                    "Results from live online product catalogs."
                else ->
                    "Results powered by Google AI product matching."
            }
        )
    }

    /**
     * Mode 3: Visual Product Search (Scan to Select — Camera capture or Gallery photo).
     * Sends a compressed temporary preview bitmap ONLY after explicit user consent.
     * Combines Firebase AI Logic multimodal analysis (`gemini-3.8-flash`) with ML Kit OCR/barcode
     * findings and live online catalog lookups to attach product imagery and source websites.
     */
    suspend fun analyzeProductImage(
        bitmap: Bitmap,
        localExtraction: LocalScanExtraction,
        userEditedQuery: String? = null
    ): ProductSearchResult = coroutineScope {
        // Compress/downscale copy to <= 1024px (well under 20MB inline media limit)
        val uploadBitmap = createScaledCopy(bitmap, maxDimension = 1024)

        val ocrText = localExtraction.combinedOcrText.take(1200)
        val barcodeSummary = localExtraction.barcodes.joinToString("; ") {
            "${it.formatLabel}: ${it.rawValue}"
        }
        val codeHint = localExtraction.extractedCodeHint

        // Run live barcode lookup in parallel if ML Kit already read an EAN/UPC/GTIN
        val barcodeCatalogDeferred = async {
            if (!codeHint.isNullOrBlank()) lookupBarcodeCatalogs(codeHint) else emptyList()
        }

        val promptText = buildString {
            appendLine("You are a visual product recognition engine similar to Google Lens.")
            appendLine("Analyze this product photo carefully: inspect visible text, logos, packaging, shape, color, model numbers, and labels.")
            if (!userEditedQuery.isNullOrBlank()) {
                appendLine("User-confirmed product name/hint: \"$userEditedQuery\".")
            }
            if (barcodeSummary.isNotBlank()) {
                appendLine("On-device ML Kit detected barcodes: $barcodeSummary")
            }
            if (ocrText.isNotBlank()) {
                appendLine("On-device ML Kit extracted packaging text:\n$ocrText")
            }
            appendLine("Identify the exact product name, brand, model/SKU, category, packaging details, and any visible EAN/UPC/GTIN.")
            appendLine("Return 3 to 5 closely matching and visually similar products with accurate descriptions and valid https:// manufacturer or product search URLs.")
        }

        val aiResult = try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                visualProductModel.generateContent(
                    content {
                        image(uploadBitmap)
                        text(promptText)
                    }
                )
            }
            val jsonText = response.text
                ?: throw IllegalStateException("Visual product search returned an empty response.")
            parseStructuredGeminiResponse(
                jsonString = jsonText,
                fallbackCode = codeHint,
                usedVisualCloud = true,
                usedLocalOcr = localExtraction.hasAnyDetection
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Visual product recognition timed out", e)
            throw IllegalStateException("Visual product search timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI visual product recognition failed", e)
            throw e
        } finally {
            if (uploadBitmap !== bitmap && !uploadBitmap.isRecycled) {
                uploadBitmap.recycle()
            }
        }

        val barcodeMatches = barcodeCatalogDeferred.await()
        val effectiveCode = aiResult.summary?.extractedCode?.takeIf { it.isNotBlank() } ?: codeHint
        val effectiveQuery = userEditedQuery?.takeIf { it.isNotBlank() }
            ?: aiResult.summary?.recommendedQuery?.takeIf { it.isNotBlank() }
            ?: aiResult.summary?.detectedName.orEmpty()

        // Enrich AI visual identification with live online catalog images & verified product listings
        val extraBarcodeMatches = if (!effectiveCode.isNullOrBlank() && effectiveCode != codeHint) {
            lookupBarcodeCatalogs(effectiveCode)
        } else emptyList()

        val catalogByName = if (effectiveQuery.isNotBlank()) {
            searchOnlineCatalogsByName(effectiveQuery)
        } else emptyList()

        val allCatalog = mergeMatches(barcodeMatches, extraBarcodeMatches, catalogByName)
        val merged = mergeMatches(barcodeMatches, extraBarcodeMatches, aiResult.matches, catalogByName)
        val enriched = attachCatalogImagesIfMissing(merged, allCatalog)

        val finalSummary = aiResult.summary?.copy(
            extractedCode = effectiveCode,
            usedVisualCloud = true,
            usedLocalOcr = localExtraction.hasAnyDetection
        )

        memory?.remember(enriched.filter { !it.id.startsWith("ai_") })

        ProductSearchResult(
            summary = finalSummary,
            matches = enriched,
            sourceNote = if (allCatalog.isNotEmpty()) {
                "Identified with Google AI Visual Search + ML Kit and enriched with live online product catalogs."
            } else {
                "Identified with Google AI Visual Search + on-device ML Kit OCR & Barcode detection."
            }
        )
    }

    private suspend fun queryGeminiByText(
        prompt: String,
        fallbackCode: String?
    ): ProductSearchResult {
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                visualProductModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("Product search returned an empty response.")
            parseStructuredGeminiResponse(
                jsonString = jsonText,
                fallbackCode = fallbackCode,
                usedVisualCloud = false,
                usedLocalOcr = false
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Product text search timed out", e)
            throw IllegalStateException("Product search timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI text product search failed", e)
            throw e
        }
    }

    private fun parseStructuredGeminiResponse(
        jsonString: String,
        fallbackCode: String?,
        usedVisualCloud: Boolean,
        usedLocalOcr: Boolean
    ): ProductSearchResult {
        val root = JSONObject(jsonString)
        val detectedName = root.optString("detectedName").trim().ifEmpty { "Identified Product" }
        val brand = root.optString("brand").trim().ifEmpty { "Unknown Brand" }
        val model = root.optNullableString("model")
        val category = root.optNullableString("category")
        val extractedCode = root.optNullableString("extractedCode") ?: fallbackCode
        val packaging = root.optNullableString("packagingDetails")
        val overallConf = parseConfidence(root.optString("confidence"))
        val recommendedQuery = root.optString("recommendedQuery").trim().ifEmpty {
            listOfNotNull(brand.takeIf { !it.equals("Unknown", true) && !it.equals("Unknown Brand", true) }, detectedName)
                .joinToString(" ")
        }

        val matchesJson = root.optJSONArray("matches") ?: JSONArray()
        val parsedMatches = buildList {
            for (i in 0 until matchesJson.length()) {
                val obj = matchesJson.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val mBrand = obj.optString("brand").trim().ifEmpty { brand }
                val mModel = obj.optNullableString("model")
                val mCode = obj.optNullableString("code")
                val mCategory = obj.optNullableString("category") ?: category
                val desc = obj.optString("description").trim()
                val rawUrl = obj.optString("sourceUrl").trim()
                val safeUrl = sanitizeHttpsUrl(rawUrl, "$mBrand $name")
                val siteName = obj.optString("sourceWebsiteName").trim().ifEmpty {
                    extractHostLabel(safeUrl)
                }
                val conf = parseConfidence(obj.optString("confidence"))
                val highlightsArray = obj.optJSONArray("highlights") ?: JSONArray()
                val highlights = (0 until highlightsArray.length())
                    .mapNotNull { highlightsArray.optString(it).trim().takeIf { s -> s.isNotEmpty() } }

                add(
                    ProductMatch(
                        id = "ai_${i}_${name.hashCode()}",
                        name = name,
                        brand = mBrand,
                        model = mModel,
                        code = mCode,
                        category = mCategory,
                        description = desc,
                        imageUrl = null,
                        sourceWebsiteName = siteName,
                        sourceUrl = safeUrl,
                        priceHint = obj.optNullableString("priceHint"),
                        confidence = conf,
                        matchStatusLabel = conf.label,
                        highlights = highlights
                    )
                )
            }
        }

        return ProductSearchResult(
            summary = VisualIdentificationSummary(
                detectedName = detectedName,
                brand = brand,
                model = model,
                category = category,
                extractedCode = extractedCode,
                packagingDetails = packaging,
                confidenceLabel = overallConf.label,
                recommendedQuery = recommendedQuery,
                usedVisualCloud = usedVisualCloud,
                usedLocalOcr = usedLocalOcr
            ),
            matches = parsedMatches
        )
    }

    /**
     * Live online barcode lookup across Open Food Facts v2, Open Products Facts v2, and UPCitemdb Trial API.
     */
    private suspend fun lookupBarcodeCatalogs(code: String): List<ProductMatch> = coroutineScope {
        val digitsOnly = code.filter { it.isDigit() }
        if (digitsOnly.length < 6) return@coroutineScope emptyList()

        val offDeferred = async { fetchOpenFactsProduct("world.openfoodfacts.org", "Open Food Facts", digitsOnly) }
        val opfDeferred = async { fetchOpenFactsProduct("world.openproductsfacts.org", "Open Products Facts", digitsOnly) }
        val upcDeferred = async { fetchUpcItemDbLookup(digitsOnly) }

        mergeMatches(
            listOfNotNull(offDeferred.await()),
            listOfNotNull(opfDeferred.await()),
            upcDeferred.await()
        )
    }

    /**
     * Live online product name search across Open Food Facts Search and UPCitemdb Trial Search.
     */
    private suspend fun searchOnlineCatalogsByName(query: String): List<ProductMatch> = coroutineScope {
        val offDeferred = async { searchOpenFoodFactsByName(query) }
        val upcDeferred = async { searchUpcItemDbByName(query) }
        mergeMatches(upcDeferred.await(), offDeferred.await())
    }

    private suspend fun fetchOpenFactsProduct(
        host: String,
        siteLabel: String,
        barcode: String
    ): ProductMatch? = withContext(Dispatchers.IO) {
        val url = "https://$host/api/v2/product/$barcode.json?fields=code,product_name,generic_name,brands,quantity,categories,image_front_url,image_url,url"
        val body = executeGet(url) ?: return@withContext null
        runCatching {
            val root = JSONObject(body)
            if (root.optInt("status", 0) != 1) return@runCatching null
            val prod = root.optJSONObject("product") ?: return@runCatching null
            val name = prod.optString("product_name").trim()
                .ifEmpty { prod.optString("generic_name").trim() }
            if (name.isEmpty()) return@runCatching null

            val brand = prod.optString("brands").trim().ifEmpty { "Verified Product" }
            val qty = prod.optString("quantity").trim()
            val cats = prod.optString("categories").trim()
            val imageUrl = prod.optString("image_front_url").trim()
                .ifEmpty { prod.optString("image_url").trim() }
                .takeIf { it.startsWith("https://") }
            val productUrl = prod.optString("url").trim()
                .takeIf { it.startsWith("https://") }
                ?: "https://$host/product/$barcode"

            val highlights = buildList {
                if (qty.isNotEmpty()) add("Quantity: $qty")
                if (cats.isNotEmpty()) add(cats.split(",").first().trim())
                add("Barcode: $barcode")
            }

            ProductMatch(
                id = "off_${host}_$barcode",
                name = name,
                brand = brand,
                code = barcode,
                category = cats.split(",").firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                description = buildString {
                    append(brand)
                    if (qty.isNotEmpty()) append(" • $qty")
                    if (cats.isNotEmpty()) append(" • ${cats.take(120)}")
                },
                imageUrl = imageUrl,
                sourceWebsiteName = siteLabel,
                sourceUrl = productUrl,
                confidence = MatchConfidence.VERIFIED_BARCODE,
                matchStatusLabel = MatchConfidence.VERIFIED_BARCODE.label,
                highlights = highlights
            )
        }.getOrNull()
    }

    private suspend fun searchOpenFoodFactsByName(query: String): List<ProductMatch> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://world.openfoodfacts.org/cgi/search.pl?search_terms=$encoded&search_simple=1&action=process&json=1&page_size=6&fields=code,product_name,brands,quantity,categories,image_front_url,image_url,url"
        val body = executeGet(url) ?: return@withContext emptyList()
        runCatching {
            val root = JSONObject(body)
            val products = root.optJSONArray("products") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until products.length()) {
                    val prod = products.optJSONObject(i) ?: continue
                    val name = prod.optString("product_name").trim()
                    if (name.isEmpty()) continue
                    val code = prod.optString("code").trim().takeIf { it.isNotEmpty() }
                    val brand = prod.optString("brands").trim().ifEmpty { "Open Catalog" }
                    val qty = prod.optString("quantity").trim()
                    val imageUrl = prod.optString("image_front_url").trim()
                        .ifEmpty { prod.optString("image_url").trim() }
                        .takeIf { it.startsWith("https://") }
                    val prodUrl = prod.optString("url").trim()
                        .takeIf { it.startsWith("https://") }
                        ?: if (code != null) "https://world.openfoodfacts.org/product/$code"
                        else "https://world.openfoodfacts.org/cgi/search.pl?search_terms=$encoded"

                    add(
                        ProductMatch(
                            id = "off_search_${code ?: i}_${name.hashCode()}",
                            name = name,
                            brand = brand,
                            code = code,
                            category = prod.optString("categories").split(",").firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                            description = listOf(brand, qty).filter { it.isNotEmpty() }.joinToString(" • "),
                            imageUrl = imageUrl,
                            sourceWebsiteName = "Open Food Facts",
                            sourceUrl = prodUrl,
                            confidence = MatchConfidence.MEDIUM,
                            matchStatusLabel = "Catalog Match",
                            highlights = listOfNotNull(
                                qty.takeIf { it.isNotEmpty() }?.let { "Size: $it" },
                                code?.let { "EAN/UPC: $it" }
                            )
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchUpcItemDbLookup(barcode: String): List<ProductMatch> = withContext(Dispatchers.IO) {
        val url = "https://api.upcitemdb.com/prod/trial/lookup?upc=$barcode"
        parseUpcItemDbResponse(executeGet(url), fallbackConfidence = MatchConfidence.VERIFIED_BARCODE)
    }

    private suspend fun searchUpcItemDbByName(query: String): List<ProductMatch> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.upcitemdb.com/prod/trial/search?s=$encoded&match_mode=0&type=product"
        parseUpcItemDbResponse(executeGet(url), fallbackConfidence = MatchConfidence.HIGH)
    }

    private fun parseUpcItemDbResponse(
        body: String?,
        fallbackConfidence: MatchConfidence
    ): List<ProductMatch> {
        if (body.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until minOf(items.length(), 6)) {
                    val item = items.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    if (title.isEmpty()) continue
                    val brand = item.optString("brand").trim().ifEmpty { "Retail Product" }
                    val model = item.optString("model").trim().takeIf { it.isNotEmpty() }
                    val code = item.optString("ean").trim()
                        .ifEmpty { item.optString("upc").trim() }
                        .ifEmpty { item.optString("isbn").trim() }
                        .takeIf { it.isNotEmpty() }
                    val category = item.optString("category").trim().takeIf { it.isNotEmpty() }
                    val description = item.optString("description").trim()
                        .ifEmpty { listOfNotNull(brand, model, category).joinToString(" • ") }
                    val images = item.optJSONArray("images")
                    val imageUrl = (0 until (images?.length() ?: 0))
                        .mapNotNull { images?.optString(it)?.trim() }
                        .firstOrNull { it.startsWith("https://") }

                    val offers = item.optJSONArray("offers")
                    val firstOffer = offers?.optJSONObject(0)
                    val offerLink = firstOffer?.optString("link")?.trim().orEmpty()
                    val merchant = firstOffer?.optString("merchant")?.trim().orEmpty()
                    val lowestPrice = item.optDouble("lowest_recorded_price", Double.NaN)
                    val currency = item.optString("currency").trim().ifEmpty { "USD" }
                    val priceHint = if (!lowestPrice.isNaN() && lowestPrice > 0.0) {
                        "$currency ${"%.2f".format(lowestPrice)}"
                    } else null

                    val safeUrl = sanitizeHttpsUrl(offerLink, "$brand $title")
                    val siteName = merchant.ifEmpty { extractHostLabel(safeUrl) }

                    val highlights = buildList {
                        if (!model.isNullOrEmpty()) add("Model: $model")
                        if (!code.isNullOrEmpty()) add("EAN/UPC: $code")
                        item.optString("color").trim().takeIf { it.isNotEmpty() }?.let { add("Color: $it") }
                        item.optString("size").trim().takeIf { it.isNotEmpty() }?.let { add("Size: $it") }
                    }

                    add(
                        ProductMatch(
                            id = "upc_${code ?: i}_${title.hashCode()}",
                            name = title,
                            brand = brand,
                            model = model,
                            code = code,
                            category = category,
                            description = description.take(260),
                            imageUrl = imageUrl,
                            sourceWebsiteName = siteName,
                            sourceUrl = safeUrl,
                            priceHint = priceHint,
                            confidence = fallbackConfidence,
                            matchStatusLabel = fallbackConfidence.label,
                            highlights = highlights
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun executeGet(url: String): String? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        }.onFailure { e ->
            Log.d(TAG, "Catalog request skipped/failed for $url: ${e.message}")
        }.getOrNull()
    }

    companion object {
        private fun createScaledCopy(source: Bitmap, maxDimension: Int): Bitmap {
            val maxSide = maxOf(source.width, source.height)
            if (maxSide <= maxDimension) return source
            val scale = maxDimension.toFloat() / maxSide.toFloat()
            val targetW = (source.width * scale).toInt().coerceAtLeast(1)
            val targetH = (source.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("unknown", ignoreCase = true)
            }
        }

        private fun parseConfidence(raw: String): MatchConfidence = when (raw.trim().uppercase()) {
            "HIGH" -> MatchConfidence.HIGH
            "LOW" -> MatchConfidence.LOW
            else -> MatchConfidence.MEDIUM
        }

        fun sanitizeHttpsUrl(rawUrl: String, fallbackQuery: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.startsWith("https://") && !trimmed.contains(" ") && trimmed.length <= 512) {
                return trimmed
            }
            val encoded = URLEncoder.encode(fallbackQuery.trim().ifEmpty { "product" }, "UTF-8")
            return "https://www.google.com/search?tbm=shop&q=$encoded"
        }

        fun extractHostLabel(url: String): String {
            return runCatching {
                val host = java.net.URI(url).host.orEmpty().removePrefix("www.")
                host.ifEmpty { "Web Search" }
            }.getOrDefault("Web Search")
        }

        fun mergeMatches(vararg lists: List<ProductMatch>): List<ProductMatch> {
            val seen = LinkedHashMap<String, ProductMatch>()
            lists.forEach { group ->
                group.forEach { item ->
                    val normKey = "${item.brand.lowercase().trim()}|${item.name.lowercase().trim().take(42)}"
                    val existing = seen[normKey]
                    if (existing == null) {
                        seen[normKey] = item
                    } else if (existing.imageUrl == null && item.imageUrl != null) {
                        seen[normKey] = existing.copy(
                            imageUrl = item.imageUrl,
                            code = existing.code ?: item.code,
                            priceHint = existing.priceHint ?: item.priceHint
                        )
                    }
                }
            }
            return seen.values.take(10)
        }

        private fun attachCatalogImagesIfMissing(
            merged: List<ProductMatch>,
            catalogMatches: List<ProductMatch>
        ): List<ProductMatch> {
            val catalogWithImages = catalogMatches.filter { !it.imageUrl.isNullOrBlank() }
            if (catalogWithImages.isEmpty()) return merged
            return merged.map { match ->
                if (!match.imageUrl.isNullOrBlank()) return@map match
                val similar = catalogWithImages.firstOrNull { cat ->
                    (!match.code.isNullOrBlank() && cat.code == match.code) ||
                        cat.name.contains(match.brand, ignoreCase = true) ||
                        match.name.contains(cat.brand, ignoreCase = true)
                }
                if (similar != null) match.copy(imageUrl = similar.imageUrl) else match
            }
        }
    }
}
