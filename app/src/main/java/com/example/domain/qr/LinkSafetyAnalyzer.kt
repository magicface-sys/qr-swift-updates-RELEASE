package com.example.domain.qr

import java.net.URI

/** Severity of a link-safety finding, ordered from least to most serious. */
enum class LinkRiskLevel { LOW, MEDIUM, HIGH }

/** One human-readable reason why a link looks risky. */
enum class LinkRiskReason(val message: String) {
    INSECURE_HTTP("Uses plain HTTP, so traffic is not encrypted."),
    URL_SHORTENER("Shortened link: the real destination is hidden until you open it."),
    IP_ADDRESS_HOST("Points to a raw IP address instead of a normal website name."),
    PUNYCODE_HOST("Contains look-alike (internationalised) characters that can imitate another site."),
    CREDENTIALS_IN_URL("Contains a username or password before the @ sign, a common phishing trick."),
    SUSPICIOUS_TLD("Uses a domain ending often abused for scams."),
    EXCESSIVE_SUBDOMAINS("Has unusually many subdomains, which can hide the real domain."),
    NON_STANDARD_PORT("Uses an unusual network port."),
    VERY_LONG_URL("Unusually long link."),
    BRAND_LOOKALIKE("Mentions a well-known brand in a domain that does not belong to it.")
}

data class LinkSafetyReport(
    val level: LinkRiskLevel,
    val reasons: List<LinkRiskReason>,
    val host: String?
) {
    val isClean: Boolean get() = reasons.isEmpty()
}

/**
 * Offline, heuristic link checker. It never touches the network, so scanned content
 * stays on the device. Heuristics can miss threats or flag harmless links, so the UI
 * should present results as warnings, not guarantees.
 */
object LinkSafetyAnalyzer {

    private val SHORTENER_HOSTS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly",
        "cutt.ly", "rb.gy", "shorturl.at", "tiny.cc", "rebrand.ly", "lnkd.in", "t.ly"
    )

    private val SUSPICIOUS_TLDS = setOf(
        "zip", "mov", "tk", "ml", "ga", "cf", "gq", "xyz", "top", "click", "country", "work", "support"
    )

    /** brand keyword -> registrable domains that legitimately own it. */
    private val BRANDS: Map<String, Set<String>> = mapOf(
        "paypal" to setOf("paypal.com"),
        "google" to setOf("google.com", "google.co.in", "goo.gl", "gstatic.com", "googleapis.com"),
        "amazon" to setOf("amazon.com", "amazon.in", "amzn.to"),
        "apple" to setOf("apple.com", "icloud.com"),
        "microsoft" to setOf("microsoft.com", "live.com", "office.com"),
        "facebook" to setOf("facebook.com", "fb.com"),
        "instagram" to setOf("instagram.com"),
        "whatsapp" to setOf("whatsapp.com", "wa.me"),
        "netflix" to setOf("netflix.com"),
        "paytm" to setOf("paytm.com"),
        "phonepe" to setOf("phonepe.com"),
        "sbi" to setOf("sbi.co.in", "onlinesbi.sbi")
    )

    private val IPV4_REGEX = Regex("^(?:\\d{1,3}\\.){3}\\d{1,3}$")

    fun analyze(rawUrl: String): LinkSafetyReport {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
        val host = uri?.host?.lowercase()
        if (uri == null || host.isNullOrBlank()) {
            return LinkSafetyReport(LinkRiskLevel.LOW, emptyList(), host = null)
        }

        val reasons = linkedSetOf<LinkRiskReason>()

        if (uri.scheme.equals("http", ignoreCase = true)) reasons += LinkRiskReason.INSECURE_HTTP
        if (host in SHORTENER_HOSTS) reasons += LinkRiskReason.URL_SHORTENER
        if (IPV4_REGEX.matches(host) || host.startsWith("[")) reasons += LinkRiskReason.IP_ADDRESS_HOST
        if (host.split('.').any { it.startsWith("xn--") }) reasons += LinkRiskReason.PUNYCODE_HOST
        if (!uri.userInfo.isNullOrEmpty()) reasons += LinkRiskReason.CREDENTIALS_IN_URL

        val labels = host.split('.')
        val tld = labels.last()
        if (tld in SUSPICIOUS_TLDS) reasons += LinkRiskReason.SUSPICIOUS_TLD
        if (labels.size > 5) reasons += LinkRiskReason.EXCESSIVE_SUBDOMAINS

        val port = uri.port
        if (port != -1 && port != 80 && port != 443) reasons += LinkRiskReason.NON_STANDARD_PORT
        if (trimmed.length > 300) reasons += LinkRiskReason.VERY_LONG_URL
        if (looksLikeBrandImpersonation(host)) reasons += LinkRiskReason.BRAND_LOOKALIKE

        return LinkSafetyReport(levelFor(reasons), reasons.toList(), host)
    }

    private fun looksLikeBrandImpersonation(host: String): Boolean {
        for ((brand, owners) in BRANDS) {
            if (!host.contains(brand)) continue
            val ownedByBrand = owners.any { host == it || host.endsWith(".$it") }
            if (!ownedByBrand) return true
        }
        return false
    }

    private fun levelFor(reasons: Set<LinkRiskReason>): LinkRiskLevel {
        if (reasons.isEmpty()) return LinkRiskLevel.LOW
        val high = setOf(
            LinkRiskReason.CREDENTIALS_IN_URL,
            LinkRiskReason.BRAND_LOOKALIKE,
            LinkRiskReason.PUNYCODE_HOST,
            LinkRiskReason.IP_ADDRESS_HOST
        )
        if (reasons.any { it in high } || reasons.size >= 3) return LinkRiskLevel.HIGH
        return LinkRiskLevel.MEDIUM
    }
}
