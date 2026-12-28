package com.example.domain.website

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiWebsiteEditOutcome(
    val updatedProject: WebsiteProject,
    val assistantReply: String,
    val changesSummary: String
)

interface WebsiteAiGateway {
    suspend fun generateWebsiteFromPrompt(
        userPrompt: String,
        preferredCategory: WebsiteCategory? = null,
        isGuestDraft: Boolean = true
    ): Result<WebsiteProject>

    suspend fun applyAiAssistantCommand(
        currentProject: WebsiteProject,
        command: String
    ): Result<AiWebsiteEditOutcome>
}

/**
 * Production Gemini AI Website Engine powered by Firebase AI Logic (App Check attested; no client API key).
 * Uses structured JSON schemas (Schema.obj), streaming accumulation, and split-timeout failover
 * from gemini-4-hydrogen (ThinkingLevel.LOW) to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class FirebaseWebsiteAiEngine : WebsiteAiGateway {

    companion object {
        private const val TAG = "AiWebsiteEngine"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val sectionItemSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short item title"),
            "subtitle" to Schema.string("Concise item description"),
            "priceOrMeta" to Schema.string("Price, badge, rating, or metadata")
        ),
        optionalProperties = listOf("priceOrMeta")
    )

    private val sectionSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(SectionType.entries.map { it.name }, "Section type"),
            "heading" to Schema.string("Section heading"),
            "subheading" to Schema.string("Section subheading"),
            "body" to Schema.string("Section body paragraph"),
            "ctaLabel" to Schema.string("Primary button text"),
            "whatsappNumber" to Schema.string("Optional WhatsApp digits"),
            "items" to Schema.array(sectionItemSchema, "Structured cards or FAQ items")
        ),
        optionalProperties = listOf("subheading", "body", "ctaLabel", "whatsappNumber", "items")
    )

    private val fullSiteSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string("Brand or website name"),
            "category" to Schema.enumeration(WebsiteCategory.entries.map { it.name }, "Best matching category"),
            "primaryHex" to Schema.string("Primary brand color #RRGGBB"),
            "accentHex" to Schema.string("Accent color #RRGGBB"),
            "backgroundHex" to Schema.string("Page background color #RRGGBB"),
            "fontPairing" to Schema.enumeration(FontPairing.entries.map { it.name }, "Typography pairing"),
            "metaTitle" to Schema.string("SEO meta title (30-60 chars)"),
            "metaDescription" to Schema.string("SEO meta description (80-155 chars)"),
            "keywords" to Schema.array(Schema.string(), "3 to 6 SEO keywords"),
            "languageCode" to Schema.string("ISO language code such as en or hi"),
            "homeSections" to Schema.array(sectionSchema, "4 to 7 rich sections for the home page"),
            "aboutHeading" to Schema.string("Heading for secondary About page"),
            "aboutBody" to Schema.string("Body copy for About page")
        ),
        optionalProperties = listOf("aboutHeading", "aboutBody")
    )

    private val incrementalEditSchema = Schema.obj(
        properties = mapOf(
            "assistantReply" to Schema.string("Helpful explanation of what was improved"),
            "changesSummary" to Schema.string("Short 1-line summary of changes applied"),
            "updatedPrimaryHex" to Schema.string("Optional new #RRGGBB primary color"),
            "updatedAccentHex" to Schema.string("Optional new #RRGGBB accent color"),
            "updatedBackgroundHex" to Schema.string("Optional new #RRGGBB background color"),
            "updatedMetaTitle" to Schema.string("Optional updated SEO title"),
            "updatedMetaDescription" to Schema.string("Optional updated SEO description"),
            "updatedSections" to Schema.array(sectionSchema, "Full updated list of home page sections preserving untouched sections")
        ),
        optionalProperties = listOf(
            "updatedPrimaryHex",
            "updatedAccentHex",
            "updatedBackgroundHex",
            "updatedMetaTitle",
            "updatedMetaDescription",
            "updatedSections"
        )
    )

    private fun buildConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primarySiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(fullSiteSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackSiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(fullSiteSchema, ThinkingLevel.MINIMAL)
        )
    }

    private val primaryEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(incrementalEditSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(incrementalEditSchema, ThinkingLevel.MINIMAL)
        )
    }

    override suspend fun generateWebsiteFromPrompt(
        userPrompt: String,
        preferredCategory: WebsiteCategory?,
        isGuestDraft: Boolean
    ): Result<WebsiteProject> {
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.length < 4) {
            return Result.failure(IllegalArgumentException("Please describe the website you want to build."))
        }
        return try {
            val categoryHint = preferredCategory?.let { "Preferred category: ${it.name}." }.orEmpty()
            val fullPrompt = """
                You are BigBee Picker AI Website Studio, an expert web designer and copywriter.
                Build a complete, high-converting, mobile-first website matching this request:
                "$cleanPrompt"
                $categoryHint
                Rules:
                - Understand English, Hindi, Hinglish, or any language used in the prompt and write natural copy in that same language.
                - Always start homeSections with a HERO section and end with CONTACT_FORM and FOOTER.
                - Include WhatsApp CTA (WHATSAPP_CTA) or product catalog (PRODUCTS) when relevant to business/commerce/restaurant requests.
                - Use clean, accessible high-contrast #RRGGBB hex colors.
                - Generate real, specific copy tailored to the user's business (no Lorem Ipsum).
            """.trimIndent()

            val rawJson = runWithFallback(primarySiteModel, fallbackSiteModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty website response."))
            }
            Result.success(parseGeneratedWebsite(rawJson, isGuestDraft))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI website generation timed out", e)
            Result.failure(IllegalStateException("Website generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI website generation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun applyAiAssistantCommand(
        currentProject: WebsiteProject,
        command: String
    ): Result<AiWebsiteEditOutcome> {
        val cleanCommand = command.trim()
        if (cleanCommand.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter an edit instruction for the AI assistant."))
        }
        return try {
            val homePage = currentProject.pages.firstOrNull() ?: WebsitePage(slug = "index", title = "Home")
            val compactContext = JSONObject().apply {
                put("name", currentProject.name)
                put("category", currentProject.category.name)
                put("primaryHex", currentProject.theme.primaryHex)
                put("accentHex", currentProject.theme.accentHex)
                put("backgroundHex", currentProject.theme.backgroundHex)
                put("metaTitle", currentProject.seo.metaTitle)
                put("metaDescription", currentProject.seo.metaDescription)
                put("sectionCount", homePage.sections.size)
                put(
                    "sections",
                    org.json.JSONArray().apply {
                        homePage.sections.forEach { sec ->
                            put(
                                JSONObject().apply {
                                    put("type", sec.type.name)
                                    put("heading", sec.heading)
                                    put("subheading", sec.subheading)
                                    put("body", sec.body.take(260))
                                    put("ctaLabel", sec.ctaLabel)
                                    put("itemCount", sec.items.size)
                                }
                            )
                        }
                    }
                )
            }.toString()

            val prompt = """
                You are the BigBee Picker AI Website Editor Assistant.
                Modify ONLY the relevant parts of the existing website requested by the user while preserving untouched sections and brand identity.
                Existing website JSON:
                $compactContext

                User instruction:
                "$cleanCommand"

                Return structured JSON with assistantReply, changesSummary, any updated colors/SEO fields, and updatedSections if content/layout changed.
            """.trimIndent()

            val rawJson = runWithFallback(primaryEditModel, fallbackEditModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI assistant returned an empty response."))
            }
            Result.success(applyIncrementalPatch(currentProject, rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI assistant timed out", e)
            Result.failure(IllegalStateException("AI assistant timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI assistant failed", e)
            Result.failure(e)
        }
    }

    private fun parseGeneratedWebsite(rawJson: String, isGuestDraft: Boolean): WebsiteProject {
        val obj = JSONObject(rawJson)
        val name = obj.optString("name", "AI Website").ifBlank { "AI Website" }.take(80)
        val category = WebsiteCategory.entries.firstOrNull {
            it.name == obj.optString("category")
        } ?: WebsiteCategory.BUSINESS
        val fontPairing = FontPairing.entries.firstOrNull {
            it.name == obj.optString("fontPairing")
        } ?: FontPairing.MODERN_SANS

        val sections = parseSectionsArray(obj.optJSONArray("homeSections"))
            .ifEmpty { WebsiteTemplateCatalog.createFromTemplate(category, name).pages.first().sections }

        val kwArray = obj.optJSONArray("keywords")
        val keywords = buildList {
            if (kwArray != null) {
                for (i in 0 until kwArray.length()) {
                    kwArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.ifEmpty { listOf(name, category.displayName) }

        val aboutHeading = obj.optString("aboutHeading", "About $name").ifBlank { "About $name" }
        val aboutBody = obj.optString(
            "aboutBody",
            "$name is crafted for clarity, speed, and mobile engagement."
        )

        val pages = listOf(
            WebsitePage(slug = "index", title = "Home", sections = sections),
            WebsitePage(
                slug = "about",
                title = "About",
                sections = listOf(
                    WebsiteSection(
                        type = SectionType.HERO,
                        heading = aboutHeading,
                        subheading = category.tagline,
                        body = aboutBody,
                        ctaLabel = "Back Home",
                        ctaUrl = "index.html"
                    ),
                    WebsiteSection(
                        type = SectionType.CONTACT_FORM,
                        heading = "Contact $name",
                        subheading = "Send us a direct message.",
                        ctaLabel = "Send Message"
                    )
                )
            )
        )

        return WebsiteProject(
            name = name,
            slug = WebsiteProject.sanitizeSlug(name),
            category = category,
            theme = WebsiteTheme(
                primaryHex = validHexOr(obj.optString("primaryHex"), category.defaultPrimaryHex),
                accentHex = validHexOr(obj.optString("accentHex"), category.defaultAccentHex),
                backgroundHex = validHexOr(obj.optString("backgroundHex"), "#F8FAFC"),
                fontPairing = fontPairing
            ),
            seo = SeoMetadata(
                metaTitle = obj.optString("metaTitle", "$name — ${category.displayName}").take(70),
                metaDescription = obj.optString("metaDescription", category.tagline).take(165),
                keywords = keywords.take(8),
                languageCode = obj.optString("languageCode", "en").take(5).ifBlank { "en" }
            ),
            pages = pages,
            isGuestDraft = isGuestDraft
        )
    }

    private fun applyIncrementalPatch(
        current: WebsiteProject,
        rawJson: String
    ): AiWebsiteEditOutcome {
        val obj = JSONObject(rawJson)
        val reply = obj.optString("assistantReply", "Updated your website.").ifBlank { "Updated your website." }
        val summary = obj.optString("changesSummary", "Applied AI enhancements").ifBlank { "Applied AI enhancements" }

        val updatedTheme = current.theme.copy(
            primaryHex = validHexOr(obj.optString("updatedPrimaryHex"), current.theme.primaryHex),
            accentHex = validHexOr(obj.optString("updatedAccentHex"), current.theme.accentHex),
            backgroundHex = validHexOr(obj.optString("updatedBackgroundHex"), current.theme.backgroundHex)
        )
        val updatedSeo = current.seo.copy(
            metaTitle = obj.optString("updatedMetaTitle").takeIf { it.isNotBlank() }?.take(70) ?: current.seo.metaTitle,
            metaDescription = obj.optString("updatedMetaDescription").takeIf { it.isNotBlank() }?.take(165) ?: current.seo.metaDescription
        )

        val parsedNewSections = parseSectionsArray(obj.optJSONArray("updatedSections"))
        val updatedPages = if (parsedNewSections.isNotEmpty()) {
            val first = current.pages.firstOrNull() ?: WebsitePage(slug = "index", title = "Home")
            listOf(first.copy(sections = parsedNewSections)) + current.pages.drop(1)
        } else {
            current.pages
        }

        val updatedProject = current.copy(
            theme = updatedTheme,
            seo = updatedSeo,
            pages = updatedPages,
            updatedAtMs = System.currentTimeMillis()
        )
        return AiWebsiteEditOutcome(
            updatedProject = updatedProject,
            assistantReply = reply,
            changesSummary = summary
        )
    }

    private fun parseSectionsArray(arr: org.json.JSONArray?): List<WebsiteSection> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val type = SectionType.entries.firstOrNull { it.name == s.optString("type") }
                    ?: SectionType.FEATURES
                val itemsArr = s.optJSONArray("items")
                val items = buildList {
                    if (itemsArr != null) {
                        for (j in 0 until itemsArr.length()) {
                            val itObj = itemsArr.optJSONObject(j) ?: continue
                            add(
                                SectionItem(
                                    title = itObj.optString("title", ""),
                                    subtitle = itObj.optString("subtitle", ""),
                                    priceOrMeta = itObj.optString("priceOrMeta", "")
                                )
                            )
                        }
                    }
                }
                add(
                    WebsiteSection(
                        type = type,
                        heading = s.optString("heading", type.displayName),
                        subheading = s.optString("subheading", ""),
                        body = s.optString("body", ""),
                        ctaLabel = s.optString("ctaLabel", ""),
                        whatsappNumber = s.optString("whatsappNumber", ""),
                        items = items
                    )
                )
            }
        }
    }

    private fun validHexOr(candidate: String?, fallback: String): String {
        val trimmed = candidate?.trim().orEmpty()
        return if (Regex("^#[0-9a-fA-F]{6}$").matches(trimmed)) trimmed else fallback
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
