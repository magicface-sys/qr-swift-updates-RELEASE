package com.example.domain.assistant

import com.example.domain.container.ContainerIdParser

/** What the user is asking the BigBee Picker assistant to do. */
sealed interface AssistantIntent {
    /** Make one QR code. Empty [content] means the assistant must ask what it should contain. */
    data class CreateQr(val content: String) : AssistantIntent
    data class BulkQr(val items: List<String>) : AssistantIntent
    data object ExtractContainers : AssistantIntent
    data class ProductInfo(val question: String) : AssistantIntent
    data class FindInPhoto(val query: String) : AssistantIntent
    data class BarcodeLookup(val code: String) : AssistantIntent
    data object ReadText : AssistantIntent
    data object DescribePhoto : AssistantIntent
    data object Help : AssistantIntent
    data class Chat(val text: String) : AssistantIntent
}

/** Understands English and Hinglish requests without needing a language model. */
object IntentRouter {

    private val createVerb = Regex(
        "\\b(banao|bana\\s*do|bana\\s*de|banado|bnao|bana|banwa|create|generate|make)\\b",
        RegexOption.IGNORE_CASE
    )
    private val findVerb = Regex(
        "\\b(dhund\\w*|dhoond\\w*|find|search|locate|highlight|dikha\\w*|show)\\b",
        RegexOption.IGNORE_CASE
    )
    private val productWords = Regex(
        "\\b(product|price|mrp|rate|expiry|exp|mfg|batch|weight|ean|barcode|sku|brand|ingredient\\w*|naam|name|detail\\w*|data|info|jaankari|kitne|kitna)\\b",
        RegexOption.IGNORE_CASE
    )
    private val describeWords = Regex(
        "(kya hai|what is|what's in|describe|photo mein kya|image mein kya|objects?|dikh raha|batao kya)",
        RegexOption.IGNORE_CASE
    )
    private val readTextWords = Regex(
        "(\\b(extract|read|ocr|copy)\\b.*\\btext\\b|\\btext\\b.*\\b(nikalo|nikal|padho|padh|copy|extract)\\b|sab text|poora text|saara text)",
        RegexOption.IGNORE_CASE
    )
    private val genericQrNames = setOf("wifi", "wi-fi", "upi", "whatsapp", "contact", "location", "vcard", "sms", "email")
    private val helpWords = Regex("\\b(help|madad|features?|kya kar sakte|kya kya|how to use)\\b", RegexOption.IGNORE_CASE)
    private val bulkWords = Regex("\\b(bulk|multiple|sabhi|saare|all|list)\\b", RegexOption.IGNORE_CASE)
    private val questionWords = Regex(
        "(\\?|\\b(kaise|kaisa|kyun|kyu|kya|how|why|what|when|where|can|does|nahi|problem|error|issue)\\b)",
        RegexOption.IGNORE_CASE
    )
    /** 8 to 14 digits standing alone, so digits inside container IDs or longer words are never taken. */
    private val standaloneBarcode = Regex("(?<![\\w-])\\d{8,14}(?![\\w-])")
    private val url = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    private val quoted = Regex("[\"'\u201C\u2018]([^\"'\u201D\u2019]{1,500})[\"'\u201D\u2019]")
    private val marker = Regex("(?:\\bfor\\b|\\bke\\s+liye\\b|:)", RegexOption.IGNORE_CASE)
    private val containerWord = Regex("\\bcontainers?\\b|\\bkontainer\\w*", RegexOption.IGNORE_CASE)

    fun route(text: String, hasImage: Boolean): AssistantIntent {
        val t = text.trim()
        val lower = t.lowercase()

        if (hasImage) {
            if (containerWord.containsMatchIn(lower)) return AssistantIntent.ExtractContainers
            if (findVerb.containsMatchIn(lower)) {
                val query = findQuery(t)
                if (query.isNotBlank()) return AssistantIntent.FindInPhoto(query)
            }
            if (readTextWords.containsMatchIn(lower)) return AssistantIntent.ReadText
            if (productWords.containsMatchIn(lower)) return AssistantIntent.ProductInfo(t)
            if (describeWords.containsMatchIn(lower)) return AssistantIntent.DescribePhoto
            return AssistantIntent.ProductInfo(t)
        }

        val ids = ContainerIdParser.parse(t).ids
        val wantsQr = lower.contains("qr") || createVerb.containsMatchIn(lower)
        if (ids.size >= 2 || (ids.isNotEmpty() && containerWord.containsMatchIn(lower) && wantsQr)) {
            return AssistantIntent.BulkQr(ids)
        }

        if (ids.size == 1 && lower.contains("qr") && !questionWords.containsMatchIn(lower)) {
            return AssistantIntent.CreateQr(ids.first())
        }
        val isQuestion = questionWords.containsMatchIn(lower) &&
            !url.containsMatchIn(t) && !quoted.containsMatchIn(t) && !marker.containsMatchIn(t)
        if (lower.contains("qr") && !isQuestion && (createVerb.containsMatchIn(lower) || marker.containsMatchIn(lower) || bulkWords.containsMatchIn(lower))) {
            val urls = url.findAll(t).map { it.value.trimEnd('.', ',', ')') }.toList()
            if (urls.size >= 2) return AssistantIntent.BulkQr(urls.distinct())
            val content = extractContent(t).let { if (it.lowercase() in genericQrNames) "" else it }
            val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
            return if (lines.size >= 2) AssistantIntent.BulkQr(lines.distinct()) else AssistantIntent.CreateQr(content)
        }

        standaloneBarcode.find(t)?.value?.let { code ->
            if (com.example.domain.product.barcode.BarcodeValidator.check(code) is com.example.domain.product.barcode.BarcodeCheck.Valid) {
                return AssistantIntent.BarcodeLookup(code)
            }
        }

        if (helpWords.containsMatchIn(lower) && t.length < 60) return AssistantIntent.Help
        return AssistantIntent.Chat(t)
    }

    /** The text that should go inside the QR code. */
    fun extractContent(text: String): String {
        quoted.find(text)?.let { return it.groupValues[1].trim() }
        url.find(text)?.let { return it.value.trimEnd('.', ',', ')') }
        val m = marker.find(text)
        if (m != null) {
            val after = text.substring(m.range.last + 1).trim().trim('-', ':', ' ')
            if (after.isNotBlank()) return after
        }
        // "qr banao ABC123" style: drop the instruction words and keep what is left.
        return text
            .replace(Regex("\\b[0-9]{1,4}(?=\\s+(?:qr|codes?)\\b)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(please|pls|kripya|mere|mujhe|liye|ke|ka|ki|ek|new|naya|codes?|bulk|multiple)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(qr|code)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(createVerb, " ")
            .replace(Regex("\\b(karo|kardo|do|de)\\b", RegexOption.IGNORE_CASE), " ")
            .lines().joinToString("\n") { it.trim() }
            .trim().trim('-', ':', ' ')
    }

    /** What to look for in a photo: "photo mein Maggi dhundho" -> "Maggi". */
    fun findQuery(text: String): String {
        quoted.find(text)?.let { return it.groupValues[1].trim() }
        return text
            .replace(findVerb, " ")
            .replace(Regex("\\b(photo|image|picture|pic|isme|isme se|mein|me|in|the|ko|ke|ka|ki|is|this|andar|batao|bata|do|de|karo|kar|a|an)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim().trim('-', ':', '?', '.', ' ')
    }
}
