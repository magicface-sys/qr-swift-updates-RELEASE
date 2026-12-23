package com.switz.admin.domain

data class ValidPush(val title: String, val body: String, val kind: PushKind, val url: String?)

data class PushValidation(
    val push: ValidPush?,
    val titleError: String? = null,
    val bodyError: String? = null,
    val kindError: String? = null,
    val urlError: String? = null
) {
    val isValid: Boolean get() = push != null
}

object PushValidator {
    const val MAX_TITLE = 65
    const val MAX_BODY = 240
    const val URL_PREFIX = LinkRules.PREFIX

    fun validate(title: String, body: String, kind: String, url: String): PushValidation {
        val t = TextSanitizer.clean(title)
        val b = TextSanitizer.clean(body)
        val u = TextSanitizer.clean(url)
        val k = PushKind.fromName(kind)

        val titleError = when {
            t.isEmpty() -> "Title is required"
            t.length > MAX_TITLE -> "Title must be at most $MAX_TITLE characters"
            else -> null
        }
        val bodyError = when {
            b.isEmpty() -> "Message is required"
            b.length > MAX_BODY -> "Message must be at most $MAX_BODY characters"
            else -> null
        }
        val kindError = if (k == null) "Choose a kind" else null
        val urlError = LinkRules.error(u)

        if (titleError != null || bodyError != null || kindError != null || urlError != null || k == null) {
            return PushValidation(null, titleError, bodyError, kindError, urlError)
        }
        return PushValidation(
            push = ValidPush(t, b, k, if (u.isEmpty()) null else u)
        )
    }
}
