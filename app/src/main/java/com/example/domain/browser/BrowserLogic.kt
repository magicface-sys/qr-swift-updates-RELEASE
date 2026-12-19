package com.example.domain.browser

import java.net.URLEncoder

enum class SearchEngine(val displayName: String, private val template: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s");

    fun searchUrl(query: String): String =
        template.replace("%s", URLEncoder.encode(query, "UTF-8"))

    companion object {
        fun fromNameOrDefault(raw: String?): SearchEngine =
            entries.firstOrNull { it.name == raw } ?: DUCKDUCKGO
    }
}

data class BrowserSettings(
    val adBlockEnabled: Boolean = true,
    val desktopSite: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO
)

data class BrowserEntry(val url: String, val title: String, val time: Long = 0L)

/** Turns whatever the user typed into a navigable https URL or a web search. */
object UrlResolver {
    private val hostLike = Regex("""^(localhost|([a-z0-9-]+\.)+[a-z]{2,}|(\d{1,3}\.){3}\d{1,3})(:\d{1,5})?([/?#].*)?$""", RegexOption.IGNORE_CASE)
    private val hasScheme = Regex("""^[a-z][a-z0-9+.-]*:""", RegexOption.IGNORE_CASE)

    fun resolve(input: String, engine: SearchEngine): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (text.any { it.isWhitespace() }) return engine.searchUrl(text)
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        // javascript:, file:, intent:, data: and friends are never navigated to; treat as a search.
        if (hasScheme.containsMatchIn(text) && !hostLike.matches(text)) return engine.searchUrl(text)
        if (hostLike.matches(text)) return "https://$text"
        return engine.searchUrl(text)
    }
}

/** HTTP protection: plain http pages are upgraded to https. */
object HttpsUpgrader {
    fun hostOf(url: String): String? = runCatching {
        java.net.URI(url).host?.lowercase()
    }.getOrNull()

    private fun isLocal(host: String): Boolean =
        host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") ||
            Regex("""^(\d{1,3}\.){3}\d{1,3}$""").matches(host)

    fun isInsecure(url: String): Boolean = url.startsWith("http://", ignoreCase = true)

    /** Returns the https version of [url], or [url] unchanged when it is not upgradable. */
    fun upgrade(url: String): String {
        if (!isInsecure(url)) return url
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase() ?: return url
        if (isLocal(host)) return url
        if (uri.port != -1 && uri.port != 80) return url
        return "https://" + url.substring("http://".length)
    }
}

/** Lightweight, offline ad and tracker blocker (host list plus third-party path rules). */
object AdBlocker {
    private val blockedHosts: Set<String> = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "google-analytics.com", "googletagservices.com", "adnxs.com", "adsrvr.org", "criteo.com",
        "criteo.net", "taboola.com", "outbrain.com", "scorecardresearch.com", "quantserve.com",
        "quantcount.com", "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com",
        "amazon-adsystem.com", "moatads.com", "advertising.com", "adform.net", "smartadserver.com",
        "yieldmo.com", "mathtag.com", "bluekai.com", "krxd.net", "demdex.net", "exelator.com",
        "hotjar.com", "adcolony.com", "applovin.com", "unityads.unity3d.com", "ads.yahoo.com",
        "adtechus.com", "bidswitch.net", "contextweb.com", "lijit.com", "sharethrough.com",
        "teads.tv", "revcontent.com", "mgid.com", "zedo.com", "adroll.com", "tapad.com",
        "everesttech.net", "serving-sys.com", "2mdn.net", "facebook.net", "connect.facebook.net",
        "ads-twitter.com", "analytics.twitter.com", "ads.linkedin.com", "px.ads.linkedin.com",
        "snap.licdn.com", "adsafeprotected.com", "ad.doubleclick.net", "popads.net", "propellerads.com",
        "popcash.net", "exoclick.com", "juicyads.com", "trafficjunky.net", "adsterra.com",
        "clickadu.com", "hilltopads.net", "outbrainimg.com", "bat.bing.com", "clarity.ms",
        "mc.yandex.ru", "an.yandex.ru", "ads.mopub.com", "inmobi.com", "smaato.net", "chartboost.com",
        "vungle.com", "ironsrc.com", "supersonicads.com", "tiktok-analytics.com", "analytics.tiktok.com"
    )

    private val thirdPartyPathHints = listOf(
        "/pagead/", "/adserver", "/ads/banner", "/banner_ads", "/adframe", "/ad_frame",
        "/advert/", "/adview", "/doubleclick/", "/prebid", "/adsbygoogle"
    )

    private val twoPartTlds = setOf("co.uk", "com.au", "co.in", "co.jp", "com.br", "co.nz", "co.za", "com.mx", "org.uk")

    fun baseDomain(host: String): String {
        val parts = host.lowercase().trim('.').split('.')
        if (parts.size <= 2) return parts.joinToString(".")
        val lastTwo = parts.takeLast(2).joinToString(".")
        return if (lastTwo in twoPartTlds) parts.takeLast(3).joinToString(".") else lastTwo
    }

    fun isThirdParty(requestHost: String, pageHost: String?): Boolean {
        if (pageHost.isNullOrBlank()) return true
        return baseDomain(requestHost) != baseDomain(pageHost)
    }

    fun isBlockedHost(host: String): Boolean {
        val h = host.lowercase().trim('.')
        return blockedHosts.any { h == it || h.endsWith(".$it") }
    }

    /** Only for sub-resources: the page itself is never blocked. */
    fun shouldBlock(requestUrl: String, pageHost: String?): Boolean {
        val host = HttpsUpgrader.hostOf(requestUrl) ?: return false
        if (!isThirdParty(host, pageHost)) return false
        if (isBlockedHost(host)) return true
        val lower = requestUrl.lowercase()
        return thirdPartyPathHints.any { lower.contains(it) }
    }

    /** CSS injected after load to hide leftover ad containers. */
    const val COSMETIC_CSS =
        "ins.adsbygoogle,.adsbygoogle,[id^=\"google_ads_iframe\"],iframe[src*=\"doubleclick.net\"]," +
            "iframe[src*=\"googlesyndication.com\"],.ad-banner,.advert,.ad-slot,.sponsored-ad" +
            "{display:none !important;}"
}

enum class CodeKind(val label: String) {
    EAN_13("EAN-13"), EAN_8("EAN-8"), UPC_A("UPC-A"), GTIN_14("GTIN-14"), SKU("SKU"), MPN("Part / Model no.")
}

data class FoundCode(val kind: CodeKind, val value: String) {
    val isBarcode: Boolean get() = kind != CodeKind.SKU && kind != CodeKind.MPN
}

/** Raw data pulled out of a loaded page by the browser. */
data class PageData(
    val jsonLd: List<String> = emptyList(),
    val props: List<Pair<String, String>> = emptyList(),
    val text: String = ""
)

/** Finds product barcodes (EAN/UPC/GTIN) and SKU/part numbers in page markup and text. */
object ProductCodeExtractor {
    private const val MAX_RESULTS = 20

    fun isValidGtin(digits: String): Boolean {
        if (digits.length !in intArrayOf(8, 12, 13, 14) || digits.any { !it.isDigit() }) return false
        val body = digits.dropLast(1)
        var sum = 0
        body.reversed().forEachIndexed { i, c -> sum += (c - '0') * if (i % 2 == 0) 3 else 1 }
        return (10 - sum % 10) % 10 == digits.last() - '0'
    }

    private fun kindForGtin(digits: String): CodeKind? = when (digits.length) {
        13 -> CodeKind.EAN_13
        8 -> CodeKind.EAN_8
        12 -> CodeKind.UPC_A
        14 -> CodeKind.GTIN_14
        else -> null
    }

    private val ldGtin = Regex("\"(?:gtin|gtin8|gtin12|gtin13|gtin14|isbn)\"\\s*:\\s*\"?(\\d{8,14})\"?", RegexOption.IGNORE_CASE)
    private val ldSku = Regex("\"sku\"\\s*:\\s*\"?([A-Za-z0-9][A-Za-z0-9._\\-/]{1,63})\"?", RegexOption.IGNORE_CASE)
    private val ldMpn = Regex("\"mpn\"\\s*:\\s*\"?([A-Za-z0-9][A-Za-z0-9._\\-/]{1,63})\"?", RegexOption.IGNORE_CASE)
    private val textGtin = Regex("\\b(?:EAN|GTIN|UPC|barcode|ISBN)(?:-?1[0-9])?[\\s:#-]*([0-9][0-9\\- ]{6,18}[0-9])", RegexOption.IGNORE_CASE)
    private val textSku = Regex("\\b(?:SKU|Item\\s*(?:No|Number|#)|Product\\s*(?:Code|ID))\\b[\\s.:#-]*([A-Za-z0-9][A-Za-z0-9._\\-/]{2,31})", RegexOption.IGNORE_CASE)
    private val textMpn = Regex("\\b(?:MPN|Model\\s*(?:No|Number|#)?|Part\\s*(?:No|Number|#))\\b[\\s.:#-]*([A-Za-z0-9][A-Za-z0-9._\\-/]{2,31})", RegexOption.IGNORE_CASE)

    fun extract(data: PageData): List<FoundCode> {
        val found = LinkedHashMap<String, FoundCode>()
        fun add(kind: CodeKind, value: String) {
            val v = value.trim()
            if (v.isEmpty() || found.size >= MAX_RESULTS) return
            found.putIfAbsent("${kind.name}:$v", FoundCode(kind, v))
        }
        fun addGtin(raw: String) {
            val digits = raw.filter { it.isDigit() }
            if (isValidGtin(digits)) kindForGtin(digits)?.let { add(it, digits) }
        }
        fun addSku(raw: String) { if (raw.any { it.isDigit() }) add(CodeKind.SKU, raw) }
        fun addMpn(raw: String) { if (raw.any { it.isDigit() }) add(CodeKind.MPN, raw) }

        data.jsonLd.forEach { ld ->
            ldGtin.findAll(ld).forEach { addGtin(it.groupValues[1]) }
            ldSku.findAll(ld).forEach { addSku(it.groupValues[1]) }
            ldMpn.findAll(ld).forEach { addMpn(it.groupValues[1]) }
        }
        data.props.forEach { (name, value) ->
            val n = name.lowercase()
            when {
                n.startsWith("gtin") || n == "isbn" -> addGtin(value)
                n == "sku" -> addSku(value.trim())
                n == "mpn" -> addMpn(value.trim())
            }
        }
        textGtin.findAll(data.text).forEach { addGtin(it.groupValues[1]) }
        textSku.findAll(data.text).forEach { addSku(it.groupValues[1]) }
        textMpn.findAll(data.text).forEach { addMpn(it.groupValues[1]) }

        // Barcodes first, then SKUs, then part numbers.
        return found.values.sortedBy {
            when {
                it.isBarcode -> 0
                it.kind == CodeKind.SKU -> 1
                else -> 2
            }
        }
    }
}
