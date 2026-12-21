package com.switz.admin.domain

object TextSanitizer {
    /**
     * Newlines/tabs become a space, every other ISO control character is removed,
     * then the result is trimmed.
     */
    fun clean(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch == '\n' || ch == '\r' || ch == '\t') {
                sb.append(' ')
            } else if (!ch.isISOControl()) {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }
}

object LinkRules {
    const val PREFIX = "https://github.com/magicface-sys/"
    const val MAX_LENGTH = 300

    /** Returns an error message, or null when [url] (already cleaned) is empty or valid. */
    fun error(url: String): String? = when {
        url.isEmpty() -> null
        url.length > MAX_LENGTH -> "Link must be at most $MAX_LENGTH characters"
        url.any { it.isWhitespace() } -> "Link must not contain spaces"
        !url.startsWith(PREFIX) -> "Link must start with $PREFIX"
        else -> null
    }
}
