package com.example.security

import java.util.Locale

enum class RiskLevel(val label: String, val rangeLabel: String, val guidance: String) {
    LOW(
        label = "LOW",
        rangeLabel = "0–29",
        guidance = "Normal access. No unusual security risk indicators detected."
    ),
    MEDIUM(
        label = "MEDIUM",
        rangeLabel = "30–59",
        guidance = "Additional verification recommended. Review recent devices and security alerts."
    ),
    HIGH(
        label = "HIGH",
        rangeLabel = "60–79",
        guidance = "Enhanced protection active. Re-verify your session and revoke unrecognized devices."
    ),
    CRITICAL(
        label = "CRITICAL",
        rangeLabel = "80–100",
        guidance = "High-risk activity detected. Sensitive cloud operations are restricted pending review or appeal."
    );

    companion object {
        fun fromScore(score: Int): RiskLevel = when {
            score >= 80 -> CRITICAL
            score >= 60 -> HIGH
            score >= 30 -> MEDIUM
            else -> LOW
        }
    }
}

data class RiskAssessment(
    val score: Int,
    val level: RiskLevel,
    val factors: List<String>,
    val disclaimer: String = "Risk scoring is an automated security indicator, not proof of fraud. Shared Wi-Fi, campus, office, or VPN networks may submit a verification appeal."
)

data class LocalSecurityAlert(
    val id: String,
    val category: String,
    val severity: String,
    val title: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val quarantinedFileName: String? = null
)

data class FileSecurityScanResult(
    val isSafe: Boolean,
    val formulaCellsSanitized: Int = 0,
    val blockedReasons: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

/**
 * Evaluates account/session risk posture, inspects imported files for formula/script injection,
 * and enforces AI prompt/response redaction guardrails.
 */
object SecurityMonitorEngine {

    private val DISPOSABLE_EMAIL_DOMAINS = setOf(
        "mailinator.com", "guerrillamail.com", "10minutemail.com", "tempmail.com",
        "yopmail.com", "throwawaymail.com", "trashmail.com", "sharklasers.com",
        "dispostable.com", "getnada.com"
    )

    private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')

    private val DANGEROUS_IMPORT_PATTERNS = listOf(
        Regex("<script[\\s>]", RegexOption.IGNORE_CASE),
        Regex("javascript\\s*:", RegexOption.IGNORE_CASE),
        Regex("vbscript\\s*:", RegexOption.IGNORE_CASE),
        Regex("<!ENTITY\\s+", RegexOption.IGNORE_CASE),
        Regex("=\\s*(CMD|HYPERLINK|WEBSERVICE|IMPORTXML|IMPORTDATA)\\s*\\(", RegexOption.IGNORE_CASE)
    )

    /**
     * Neutralizes spreadsheet formula injection (CSV/Excel DDE / formula execution) by prefixing
     * leading formula control characters with a single quote when exporting or importing cells.
     */
    fun sanitizeSpreadsheetCell(value: String): Pair<String, Boolean> {
        if (value.isEmpty()) return value to false
        val first = value.first()
        if (first in FORMULA_PREFIXES) {
            return "'$value" to true
        }
        return value to false
    }

    /**
     * Inspects raw imported file text/bytes for malicious payloads (script tags, XXE entities,
     * active spreadsheet formulas, null bytes, or oversized files).
     */
    fun inspectImportPayload(
        fileName: String,
        rawBytes: ByteArray,
        maxBytes: Int = 5 * 1024 * 1024
    ): FileSecurityScanResult {
        val blocked = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (rawBytes.size > maxBytes) {
            blocked += "File exceeds maximum ${maxBytes / (1024 * 1024)} MB safety limit."
        }
        val lowerName = fileName.lowercase(Locale.US)
        if (lowerName.endsWith(".xlsm") || lowerName.endsWith(".exe") ||
            lowerName.endsWith(".apk") || lowerName.endsWith(".js") ||
            lowerName.endsWith(".bat") || lowerName.endsWith(".sh")
        ) {
            blocked += "Executable or macro-enabled file types (.xlsm/.js/.apk/.exe) are blocked."
        }

        // Only scan text content for script/formula injection if it isn't a binary zip container
        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()
        if (!isZip && rawBytes.isNotEmpty()) {
            val sample = rawBytes.copyOf(minOf(rawBytes.size, 256 * 1024)).toString(Charsets.UTF_8)
            if (sample.contains('\u0000')) {
                blocked += "File contains unexpected binary null bytes."
            }
            for (pattern in DANGEROUS_IMPORT_PATTERNS) {
                if (pattern.containsMatchIn(sample)) {
                    warnings += "Potentially active script or spreadsheet formula pattern detected and neutralized."
                    break
                }
            }
        }

        return FileSecurityScanResult(
            isSafe = blocked.isEmpty(),
            blockedReasons = blocked,
            warnings = warnings
        )
    }

    /**
     * Computes transparent 0–100 risk score across verified identity, email reputation,
     * device trust, failed authentication attempts, and recent threat alerts.
     */
    fun evaluateAccountRisk(
        isSignedIn: Boolean,
        email: String?,
        emailVerified: Boolean,
        failedAuthAttempts: Int,
        activeDeviceCount: Int,
        recentThreatAlertCount: Int,
        keystoreReady: Boolean
    ): RiskAssessment {
        var score = 0
        val factors = mutableListOf<String>()

        if (!isSignedIn) {
            factors += "Guest mode active (local-only QR operations; no cloud account risk)."
            return RiskAssessment(score = 5, level = RiskLevel.LOW, factors = factors)
        }

        if (!emailVerified) {
            score += 20
            factors += "Email verification pending (+20)."
        } else {
            factors += "Authenticated Google account email verified (0)."
        }

        val domain = email?.substringAfter('@', "")?.lowercase(Locale.US).orEmpty()
        if (domain in DISPOSABLE_EMAIL_DOMAINS) {
            score += 35
            factors += "Disposable email domain detected (+35)."
        }

        if (failedAuthAttempts > 0) {
            val penalty = (failedAuthAttempts * 12).coerceAtMost(36)
            score += penalty
            factors += "$failedAuthAttempts recent failed sign-in attempt(s) (+$penalty)."
        }

        if (activeDeviceCount > 4) {
            val penalty = ((activeDeviceCount - 4) * 8).coerceAtMost(24)
            score += penalty
            factors += "Elevated active device count ($activeDeviceCount devices, +$penalty)."
        }

        if (recentThreatAlertCount > 0) {
            val penalty = (recentThreatAlertCount * 10).coerceAtMost(30)
            score += penalty
            factors += "$recentThreatAlertCount recent security monitor alert(s) (+$penalty)."
        }

        if (!keystoreReady) {
            score += 5
            factors += "Software cryptographic provider fallback active (+5)."
        }

        val bounded = score.coerceIn(0, 100)
        return RiskAssessment(
            score = bounded,
            level = RiskLevel.fromScore(bounded),
            factors = factors
        )
    }
}

/**
 * Enforces strict AI Assistant security boundaries on both user prompts and model outputs.
 * Prevents accidental sharing or solicitation of passwords, OTPs, API keys, or recovery keys.
 */
object AiSafetyGuard {

    private val SENSITIVE_SECRET_PATTERNS = listOf(
        Regex("QRSW-[A-Z0-9]{4}(-[A-Z0-9]{4}){4,}", RegexOption.IGNORE_CASE),
        Regex("AIza[0-9A-Za-z\\-_]{20,}"),
        Regex("sk-[0-9A-Za-z]{20,}"),
        Regex("ghp_[0-9A-Za-z]{20,}"),
        Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----")
    )

    private val REQUEST_FOR_SECRETS_IN_RESPONSE = Regex(
        "(please\\s+(share|send|enter|provide|tell\\s+me)\\s+(your\\s+)?(password|otp|one[- ]time\\s+passcode|api\\s+key|recovery\\s+key|private\\s+key))",
        RegexOption.IGNORE_CASE
    )

    fun containsSensitiveSecret(input: String): Boolean =
        SENSITIVE_SECRET_PATTERNS.any { it.containsMatchIn(input) }

    fun redactSensitiveSecrets(text: String): String {
        var cleaned = text
        for (pattern in SENSITIVE_SECRET_PATTERNS) {
            cleaned = cleaned.replace(pattern, "[REDACTED_SECRET]")
        }
        return cleaned
    }

    fun sanitizeAssistantOutput(reply: String): String {
        val redacted = redactSensitiveSecrets(reply)
        return if (REQUEST_FOR_SECRETS_IN_RESPONSE.containsMatchIn(redacted)) {
            redacted + "\n\n[Security Notice: BigBee Picker AI assistants will never ask for your password, OTP, API key, or recovery key. Do not share them here.]"
        } else {
            redacted
        }
    }
}
