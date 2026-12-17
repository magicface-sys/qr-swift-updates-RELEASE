package com.example.domain.website

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class WebsiteCategory(
    val displayName: String,
    val tagline: String,
    val defaultPrimaryHex: String,
    val defaultAccentHex: String
) {
    BUSINESS("Business", "Corporate services, trust badges & lead capture", "#1D4ED8", "#0EA5E9"),
    PORTFOLIO("Portfolio", "Creative showcase, case studies & hire CTA", "#4F46E5", "#EC4899"),
    PERSONAL("Personal", "Bio, links, highlights & social hub", "#0F766E", "#14B8A6"),
    ECOMMERCE("E-Commerce Storefront", "Product storefront with enquiry & cart ordering", "#B45309", "#F59E0B"),
    PRODUCT_CATALOG("Product Catalog", "Organized SKU catalog with WhatsApp enquiry", "#2563EB", "#22C55E"),
    RESTAURANT("Restaurant & Cafe", "Menu highlights, table booking & WhatsApp order", "#DC2626", "#F97316"),
    SCHOOL_COLLEGE("School & College", "Admissions, campus programs & notices", "#1E3A8A", "#3B82F6"),
    EDUCATIONAL("Educational & Coaching", "Courses, batches, syllabus & enrollment", "#7C3AED", "#06B6D4"),
    BLOG("Blog", "Editorial articles, categories & newsletter", "#334155", "#6366F1"),
    NEWS("News & Magazine", "Breaking stories, headlines & reader alerts", "#991B1B", "#EF4444"),
    LANDING_PAGE("Landing Page", "High-converting hero, benefits & signup CTA", "#2563EB", "#8B5CF6"),
    EVENT("Event & Conference", "Schedule, speakers, venue map & RSVP", "#DB2777", "#7C3AED"),
    PHOTOGRAPHY("Photography", "Visual gallery, packages & booking enquiry", "#18181B", "#E11D48"),
    AGENCY("Creative Agency", "Services, client results & consultation form", "#0F172A", "#38BDF8"),
    REAL_ESTATE("Real Estate", "Property listings, specs, map & site visit", "#065F46", "#10B981"),
    RESUME("Resume & CV", "Experience timeline, skills & downloadable CV", "#1E293B", "#2563EB"),
    DOCUMENTATION("Documentation", "Guides, quickstarts, search & FAQ", "#0369A1", "#0EA5E9"),
    COMMUNITY("Community & Club", "Member updates, events & join links", "#6D28D9", "#EC4899"),
    TRAVEL("Travel & Tourism", "Destinations, itineraries & trip enquiry", "#0284C7", "#F59E0B"),
    DIGITAL_VISITING_CARD("Digital Visiting Card", "Instant vCard, tap-to-call & WhatsApp QR card", "#1D4ED8", "#10B981"),
    CUSTOM("Custom Website", "Clean starter canvas ready for any idea", "#2563EB", "#6366F1")
}

enum class SectionType(val displayName: String) {
    HERO("Hero Banner"),
    FEATURES("Features & Services"),
    PRODUCTS("Product Catalog"),
    GALLERY("Image Gallery"),
    TESTIMONIALS("Testimonials"),
    FAQ("FAQ Accordion"),
    CONTACT_FORM("Contact / Enquiry Form"),
    NEWSLETTER("Newsletter Signup"),
    WHATSAPP_CTA("WhatsApp Button"),
    VIDEO_EMBED("Video Embed"),
    MAP_EMBED("Google Map"),
    BLOG_POSTS("Articles / Blog"),
    PRICING("Pricing Plans"),
    CUSTOM_HTML("Sandboxed Custom HTML/CSS/JS"),
    FOOTER("Footer")
}

enum class FontPairing(val displayName: String, val headingFont: String, val bodyFont: String) {
    MODERN_SANS("Modern Sans", "'Inter', system-ui, -apple-system, sans-serif", "'Inter', system-ui, -apple-system, sans-serif"),
    EDITORIAL_SERIF("Editorial Serif", "'Georgia', 'Times New Roman', serif", "system-ui, -apple-system, sans-serif"),
    TECH_GEOMETRIC("Tech Geometric", "'Trebuchet MS', system-ui, sans-serif", "system-ui, -apple-system, sans-serif"),
    CLEAN_MINIMAL("Clean Minimal", "system-ui, -apple-system, 'Segoe UI', sans-serif", "system-ui, -apple-system, 'Segoe UI', sans-serif")
}

enum class HostingProviderType(
    val displayName: String,
    val freeTierSummary: String,
    val tokenHelpUrl: String
) {
    CLOUDFLARE_PAGES(
        displayName = "Cloudflare Pages",
        freeTierSummary = "Free tier: 500 builds/month, unlimited static bandwidth, automatic SSL & custom domains.",
        tokenHelpUrl = "https://dash.cloudflare.com/profile/api-tokens"
    ),
    GITHUB_PAGES(
        displayName = "GitHub Pages",
        freeTierSummary = "Free tier: Public repositories, 1 GB site limit, 100 GB/month soft bandwidth, automatic HTTPS.",
        tokenHelpUrl = "https://github.com/settings/tokens"
    ),
    NETLIFY(
        displayName = "Netlify",
        freeTierSummary = "Free Starter tier: 100 GB bandwidth/month, instant ZIP deploys & free HTTPS.",
        tokenHelpUrl = "https://app.netlify.com/user/applications"
    ),
    VERCEL(
        displayName = "Vercel",
        freeTierSummary = "Free Hobby tier: Non-commercial personal sites, 100 GB bandwidth/month & automatic SSL.",
        tokenHelpUrl = "https://vercel.com/account/tokens"
    )
}

enum class DeploymentStatus(val label: String) {
    DRAFT("Draft"),
    DEPLOYING("Publishing…"),
    PUBLISHED("Published"),
    FAILED("Deploy Failed"),
    UNPUBLISHED("Unpublished")
}

enum class PreviewDeviceMode(val label: String, val viewportWidthDp: Int) {
    MOBILE("Mobile", 375),
    TABLET("Tablet", 768),
    DESKTOP("Desktop", 1180)
}

enum class AiAssistantAction(val label: String, val promptPrefix: String) {
    REDESIGN("Redesign", "Redesign this website to look more premium, refined, and cohesive while preserving its core purpose."),
    COPYWRITER("Write Copy", "Improve all headlines, subheadings, and descriptions to be clear, persuasive, and professional."),
    SEO_BOOST("Boost SEO", "Optimize the SEO title, meta description, keywords, and section headings for search visibility."),
    COLOR_PALETTE("New Colors", "Generate a fresh, high-contrast, modern color palette tailored to this website's brand."),
    MOBILE_FIX("Fix Mobile", "Optimize copy length, CTA buttons, and layout pacing so it reads effortlessly on mobile screens."),
    TRANSLATE_HINDI("Hindi / Hinglish", "Translate the user-facing headings, body copy, and CTA labels cleanly into natural Hinglish/Hindi."),
    ACCESSIBILITY("Accessibility", "Audit and improve heading clarity, descriptive button text, image alt text, and color contrast."),
    SUGGESTIONS("Suggestions", "Suggest 3 high-impact improvements and apply the best structural upgrades to the website.")
}

data class WebsiteTheme(
    val primaryHex: String = "#2563EB",
    val accentHex: String = "#0EA5E9",
    val backgroundHex: String = "#F8FAFC",
    val surfaceHex: String = "#FFFFFF",
    val textHex: String = "#0F172A",
    val fontPairing: FontPairing = FontPairing.MODERN_SANS,
    val cornerRadiusPx: Int = 16,
    val sectionSpacingPx: Int = 56
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("primaryHex", primaryHex)
        put("accentHex", accentHex)
        put("backgroundHex", backgroundHex)
        put("surfaceHex", surfaceHex)
        put("textHex", textHex)
        put("fontPairing", fontPairing.name)
        put("cornerRadiusPx", cornerRadiusPx)
        put("sectionSpacingPx", sectionSpacingPx)
    }

    companion object {
        fun fromJson(obj: JSONObject?): WebsiteTheme {
            if (obj == null) return WebsiteTheme()
            return WebsiteTheme(
                primaryHex = obj.optString("primaryHex", "#2563EB").ifBlank { "#2563EB" },
                accentHex = obj.optString("accentHex", "#0EA5E9").ifBlank { "#0EA5E9" },
                backgroundHex = obj.optString("backgroundHex", "#F8FAFC").ifBlank { "#F8FAFC" },
                surfaceHex = obj.optString("surfaceHex", "#FFFFFF").ifBlank { "#FFFFFF" },
                textHex = obj.optString("textHex", "#0F172A").ifBlank { "#0F172A" },
                fontPairing = FontPairing.entries.firstOrNull {
                    it.name == obj.optString("fontPairing")
                } ?: FontPairing.MODERN_SANS,
                cornerRadiusPx = obj.optInt("cornerRadiusPx", 16).coerceIn(4, 32),
                sectionSpacingPx = obj.optInt("sectionSpacingPx", 56).coerceIn(24, 96)
            )
        }
    }
}

data class SeoMetadata(
    val metaTitle: String = "",
    val metaDescription: String = "",
    val keywords: List<String> = emptyList(),
    val canonicalUrl: String = "",
    val ogImageUrl: String = "",
    val languageCode: String = "en"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("metaTitle", metaTitle)
        put("metaDescription", metaDescription)
        put("keywords", JSONArray(keywords))
        put("canonicalUrl", canonicalUrl)
        put("ogImageUrl", ogImageUrl)
        put("languageCode", languageCode)
    }

    companion object {
        fun fromJson(obj: JSONObject?): SeoMetadata {
            if (obj == null) return SeoMetadata()
            val kwArray = obj.optJSONArray("keywords")
            val keywords = buildList {
                if (kwArray != null) {
                    for (i in 0 until kwArray.length()) {
                        kwArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            return SeoMetadata(
                metaTitle = obj.optString("metaTitle", ""),
                metaDescription = obj.optString("metaDescription", ""),
                keywords = keywords,
                canonicalUrl = obj.optString("canonicalUrl", ""),
                ogImageUrl = obj.optString("ogImageUrl", ""),
                languageCode = obj.optString("languageCode", "en").ifBlank { "en" }
            )
        }
    }
}

data class SectionItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String = "",
    val subtitle: String = "",
    val priceOrMeta: String = "",
    val imageUrl: String = "",
    val imageAlt: String = "",
    val actionUrl: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("subtitle", subtitle)
        put("priceOrMeta", priceOrMeta)
        put("imageUrl", imageUrl)
        put("imageAlt", imageAlt)
        put("actionUrl", actionUrl)
    }

    companion object {
        fun fromJson(obj: JSONObject): SectionItem = SectionItem(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
            title = obj.optString("title", ""),
            subtitle = obj.optString("subtitle", ""),
            priceOrMeta = obj.optString("priceOrMeta", ""),
            imageUrl = obj.optString("imageUrl", ""),
            imageAlt = obj.optString("imageAlt", ""),
            actionUrl = obj.optString("actionUrl", "")
        )
    }
}

data class WebsiteSection(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: SectionType,
    val heading: String = "",
    val subheading: String = "",
    val body: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val backgroundTintHex: String = "",
    val mediaUrl: String = "",
    val mediaAlt: String = "",
    val whatsappNumber: String = "",
    val customCodeSnippet: String = "",
    val items: List<SectionItem> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("heading", heading)
        put("subheading", subheading)
        put("body", body)
        put("ctaLabel", ctaLabel)
        put("ctaUrl", ctaUrl)
        put("backgroundTintHex", backgroundTintHex)
        put("mediaUrl", mediaUrl)
        put("mediaAlt", mediaAlt)
        put("whatsappNumber", whatsappNumber)
        put("customCodeSnippet", customCodeSnippet)
        put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): WebsiteSection {
            val type = SectionType.entries.firstOrNull { it.name == obj.optString("type") }
                ?: SectionType.FEATURES
            val itemsArr = obj.optJSONArray("items")
            val parsedItems = buildList {
                if (itemsArr != null) {
                    for (i in 0 until itemsArr.length()) {
                        itemsArr.optJSONObject(i)?.let { add(SectionItem.fromJson(it)) }
                    }
                }
            }
            return WebsiteSection(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                type = type,
                heading = obj.optString("heading", ""),
                subheading = obj.optString("subheading", ""),
                body = obj.optString("body", ""),
                ctaLabel = obj.optString("ctaLabel", ""),
                ctaUrl = obj.optString("ctaUrl", ""),
                backgroundTintHex = obj.optString("backgroundTintHex", ""),
                mediaUrl = obj.optString("mediaUrl", ""),
                mediaAlt = obj.optString("mediaAlt", ""),
                whatsappNumber = obj.optString("whatsappNumber", ""),
                customCodeSnippet = obj.optString("customCodeSnippet", ""),
                items = parsedItems
            )
        }
    }
}

data class WebsitePage(
    val id: String = UUID.randomUUID().toString().take(8),
    val slug: String = "index",
    val title: String = "Home",
    val sections: List<WebsiteSection> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("slug", slug)
        put("title", title)
        put("sections", JSONArray().apply { sections.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): WebsitePage {
            val secArr = obj.optJSONArray("sections")
            val sections = buildList {
                if (secArr != null) {
                    for (i in 0 until secArr.length()) {
                        secArr.optJSONObject(i)?.let { add(WebsiteSection.fromJson(it)) }
                    }
                }
            }
            return WebsitePage(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                slug = obj.optString("slug", "index").ifBlank { "index" },
                title = obj.optString("title", "Home").ifBlank { "Home" },
                sections = sections
            )
        }
    }
}

data class CustomDomainConfig(
    val domain: String = "",
    val verified: Boolean = false,
    val sslActive: Boolean = false,
    val dnsInstructions: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("domain", domain)
        put("verified", verified)
        put("sslActive", sslActive)
        put("dnsInstructions", dnsInstructions)
    }

    companion object {
        fun fromJson(obj: JSONObject?): CustomDomainConfig {
            if (obj == null) return CustomDomainConfig()
            return CustomDomainConfig(
                domain = obj.optString("domain", ""),
                verified = obj.optBoolean("verified", false),
                sslActive = obj.optBoolean("sslActive", false),
                dnsInstructions = obj.optString("dnsInstructions", "")
            )
        }
    }
}

data class DeploymentRecord(
    val id: String = UUID.randomUUID().toString().take(8),
    val provider: HostingProviderType = HostingProviderType.CLOUDFLARE_PAGES,
    val publishedUrl: String = "",
    val status: DeploymentStatus = DeploymentStatus.DRAFT,
    val deployedAtMs: Long = System.currentTimeMillis(),
    val summary: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("provider", provider.name)
        put("publishedUrl", publishedUrl)
        put("status", status.name)
        put("deployedAtMs", deployedAtMs)
        put("summary", summary)
    }

    companion object {
        fun fromJson(obj: JSONObject): DeploymentRecord = DeploymentRecord(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
            provider = HostingProviderType.entries.firstOrNull {
                it.name == obj.optString("provider")
            } ?: HostingProviderType.CLOUDFLARE_PAGES,
            publishedUrl = obj.optString("publishedUrl", ""),
            status = DeploymentStatus.entries.firstOrNull {
                it.name == obj.optString("status")
            } ?: DeploymentStatus.DRAFT,
            deployedAtMs = obj.optLong("deployedAtMs", 0L),
            summary = obj.optString("summary", "")
        )
    }
}

data class WebsiteVersionSnapshot(
    val versionId: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val savedAtMs: Long = System.currentTimeMillis(),
    val pagesJson: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("versionId", versionId)
        put("label", label)
        put("savedAtMs", savedAtMs)
        put("pagesJson", pagesJson)
    }

    companion object {
        fun fromJson(obj: JSONObject): WebsiteVersionSnapshot = WebsiteVersionSnapshot(
            versionId = obj.optString("versionId").ifBlank { UUID.randomUUID().toString().take(8) },
            label = obj.optString("label", "Saved Version"),
            savedAtMs = obj.optLong("savedAtMs", 0L),
            pagesJson = obj.optString("pagesJson", "[]")
        )
    }
}

data class WebsiteProject(
    val id: String = "site_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val name: String,
    val slug: String,
    val category: WebsiteCategory = WebsiteCategory.BUSINESS,
    val theme: WebsiteTheme = WebsiteTheme(),
    val seo: SeoMetadata = SeoMetadata(),
    val pages: List<WebsitePage> = emptyList(),
    val deploymentStatus: DeploymentStatus = DeploymentStatus.DRAFT,
    val hostingProvider: HostingProviderType = HostingProviderType.CLOUDFLARE_PAGES,
    val publishedUrl: String = "",
    val customDomain: CustomDomainConfig = CustomDomainConfig(),
    val analyticsEndpointUrl: String = "",
    val deploymentHistory: List<DeploymentRecord> = emptyList(),
    val versionHistory: List<WebsiteVersionSnapshot> = emptyList(),
    val isGuestDraft: Boolean = true,
    val cloudSyncedAtMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toJsonString(): String = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("slug", slug)
        put("category", category.name)
        put("theme", theme.toJson())
        put("seo", seo.toJson())
        put("pages", JSONArray().apply { pages.forEach { put(it.toJson()) } })
        put("deploymentStatus", deploymentStatus.name)
        put("hostingProvider", hostingProvider.name)
        put("publishedUrl", publishedUrl)
        put("customDomain", customDomain.toJson())
        put("analyticsEndpointUrl", analyticsEndpointUrl)
        put("deploymentHistory", JSONArray().apply { deploymentHistory.take(15).forEach { put(it.toJson()) } })
        put("versionHistory", JSONArray().apply { versionHistory.take(10).forEach { put(it.toJson()) } })
        put("isGuestDraft", isGuestDraft)
        put("cloudSyncedAtMs", cloudSyncedAtMs)
        put("createdAtMs", createdAtMs)
        put("updatedAtMs", updatedAtMs)
    }.toString()

    companion object {
        fun sanitizeSlug(raw: String): String {
            val cleaned = raw.lowercase()
                .replace(Regex("[^a-z0-9-]+"), "-")
                .replace(Regex("-{2,}"), "-")
                .trim('-')
                .take(48)
            return if (cleaned.length >= 3) cleaned else "qrswift-site"
        }

        fun fromJsonString(rawJson: String): Result<WebsiteProject> = runCatching {
            val obj = JSONObject(rawJson)
            val pagesArr = obj.optJSONArray("pages")
            val pages = buildList {
                if (pagesArr != null) {
                    for (i in 0 until pagesArr.length()) {
                        pagesArr.optJSONObject(i)?.let { add(WebsitePage.fromJson(it)) }
                    }
                }
            }
            val deployArr = obj.optJSONArray("deploymentHistory")
            val deployments = buildList {
                if (deployArr != null) {
                    for (i in 0 until deployArr.length()) {
                        deployArr.optJSONObject(i)?.let { add(DeploymentRecord.fromJson(it)) }
                    }
                }
            }
            val verArr = obj.optJSONArray("versionHistory")
            val versions = buildList {
                if (verArr != null) {
                    for (i in 0 until verArr.length()) {
                        verArr.optJSONObject(i)?.let { add(WebsiteVersionSnapshot.fromJson(it)) }
                    }
                }
            }
            val name = obj.optString("name", "Untitled Website").ifBlank { "Untitled Website" }
            WebsiteProject(
                id = obj.optString("id").ifBlank { "site_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                name = name,
                slug = sanitizeSlug(obj.optString("slug", name)),
                category = WebsiteCategory.entries.firstOrNull {
                    it.name == obj.optString("category")
                } ?: WebsiteCategory.BUSINESS,
                theme = WebsiteTheme.fromJson(obj.optJSONObject("theme")),
                seo = SeoMetadata.fromJson(obj.optJSONObject("seo")),
                pages = pages,
                deploymentStatus = DeploymentStatus.entries.firstOrNull {
                    it.name == obj.optString("deploymentStatus")
                } ?: DeploymentStatus.DRAFT,
                hostingProvider = HostingProviderType.entries.firstOrNull {
                    it.name == obj.optString("hostingProvider")
                } ?: HostingProviderType.CLOUDFLARE_PAGES,
                publishedUrl = obj.optString("publishedUrl", ""),
                customDomain = CustomDomainConfig.fromJson(obj.optJSONObject("customDomain")),
                analyticsEndpointUrl = obj.optString("analyticsEndpointUrl", ""),
                deploymentHistory = deployments,
                versionHistory = versions,
                isGuestDraft = obj.optBoolean("isGuestDraft", true),
                cloudSyncedAtMs = obj.optLong("cloudSyncedAtMs", 0L),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }
    }
}

data class SeoAuditCheck(
    val title: String,
    val passed: Boolean,
    val recommendation: String
)

data class SeoAuditReport(
    val overallScore: Int,
    val seoScore: Int,
    val accessibilityScore: Int,
    val performanceScore: Int,
    val checks: List<SeoAuditCheck>
)

data class WebsiteAnalyticsSnapshot(
    val configured: Boolean = false,
    val totalVisitors: Int = 0,
    val totalPageViews: Int = 0,
    val qrCodeVisits: Int = 0,
    val topPages: List<Pair<String, Int>> = emptyList(),
    val deviceBreakdown: List<Pair<String, Int>> = emptyList(),
    val statusNote: String = "Connect a Cloudflare Worker analytics endpoint after publishing to view real traffic metrics."
)

data class AiEditorMessage(
    val id: String = UUID.randomUUID().toString().take(8),
    val fromUser: Boolean,
    val text: String,
    val appliedChangesSummary: String? = null
)
