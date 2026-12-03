package com.example.domain.qr

import java.net.URI

enum class QrContentType(val displayLabel: String) {
    URL("Web Link"),
    EMAIL("Email"),
    PHONE("Phone"),
    WIFI("Wi-Fi"),
    TEXT("Text")
}

data class QrContentClassification(
    val type: QrContentType,
    val isSafeOpenableUrl: Boolean,
    val isSuspiciousScheme: Boolean,
    val normalizedUrl: String? = null,
    val hostPreview: String? = null
)

object QrContentClassifier {

    /**
     * Maximum UTF-8 byte capacity of a standard Version 40-L QR code.
     */
    const val MAX_QR_UTF8_BYTES = 2953

    private val UNSAFE_SCHEMES = setOf(
        "javascript",
        "vbscript",
        "data",
        "file",
        "content",
        "intent",
        "android-app"
    )

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE_REGEX = Regex("^\\+?[0-9\\s().-]{7,20}$")

    fun utf8ByteLength(content: String): Int = content.toByteArray(Charsets.UTF_8).size

    fun classify(rawContent: String): QrContentClassification {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return QrContentClassification(
                type = QrContentType.TEXT,
                isSafeOpenableUrl = false,
                isSuspiciousScheme = false
            )
        }

        val lower = trimmed.lowercase()

        // Detect suspicious/dangerous URI schemes explicitly so they are flagged and never launched
        val colonIndex = lower.indexOf(':')
        if (colonIndex in 1..20 && !trimmed.contains('\n')) {
            val scheme = lower.substring(0, colonIndex).trim()
            if (scheme in UNSAFE_SCHEMES) {
                return QrContentClassification(
                    type = QrContentType.TEXT,
                    isSafeOpenableUrl = false,
                    isSuspiciousScheme = true
                )
            }
        }

        // Strict HTTP / HTTPS URL detection (single line only)
        if ((lower.startsWith("https://") || lower.startsWith("http://")) && !trimmed.contains('\n') && !trimmed.contains(' ')) {
            val parsedUri = runCatching { URI(trimmed) }.getOrNull()
            val scheme = parsedUri?.scheme?.lowercase()
            val host = parsedUri?.host
            if ((scheme == "https" || scheme == "http") && !host.isNullOrBlank()) {
                return QrContentClassification(
                    type = QrContentType.URL,
                    isSafeOpenableUrl = true,
                    isSuspiciousScheme = false,
                    normalizedUrl = trimmed,
                    hostPreview = host
                )
            }
        }

        if (lower.startsWith("wifi:")) {
            return QrContentClassification(
                type = QrContentType.WIFI,
                isSafeOpenableUrl = false,
                isSuspiciousScheme = false
            )
        }

        if (lower.startsWith("mailto:") || EMAIL_REGEX.matches(trimmed)) {
            return QrContentClassification(
                type = QrContentType.EMAIL,
                isSafeOpenableUrl = false,
                isSuspiciousScheme = false
            )
        }

        if (lower.startsWith("tel:") || PHONE_REGEX.matches(trimmed)) {
            return QrContentClassification(
                type = QrContentType.PHONE,
                isSafeOpenableUrl = false,
                isSuspiciousScheme = false
            )
        }

        return QrContentClassification(
            type = QrContentType.TEXT,
            isSafeOpenableUrl = false,
            isSuspiciousScheme = false
        )
    }

    /**
     * Produces a strict ASCII safe filename slug that prevents path traversal,
     * directory separators, null bytes, or OS-reserved characters.
     */
    fun sanitizeFileSlug(input: String, maxLength: Int = 32): String {
        val cleaned = input
            .replace("\u0000", "")
            .replace("..", "")
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(maxLength)

        return if (cleaned.isEmpty()) "item" else cleaned
    }
}
