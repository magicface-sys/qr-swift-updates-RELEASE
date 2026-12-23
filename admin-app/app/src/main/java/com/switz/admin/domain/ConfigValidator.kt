package com.switz.admin.domain

data class AnnounceConfig(
    val latestVersionName: String,
    val updateUrl: String,
    val minVersionCode: Int,
    val forceUpdateMessage: String
)

data class AnnounceValidation(
    val config: AnnounceConfig?,
    val versionNameError: String? = null,
    val urlError: String? = null,
    val minVersionError: String? = null,
    val messageError: String? = null
) {
    val isValid: Boolean get() = config != null
}

data class TextCheck(val value: String, val error: String?)

object ConfigValidator {
    const val MAX_VERSION_NAME = 32
    const val MAX_MESSAGE = 300

    fun validateAnnounce(
        latestVersionName: String,
        updateUrl: String,
        minVersionCode: String,
        forceUpdateMessage: String
    ): AnnounceValidation {
        val name = TextSanitizer.clean(latestVersionName)
        val url = TextSanitizer.clean(updateUrl)
        val message = TextSanitizer.clean(forceUpdateMessage)
        val minText = minVersionCode.trim()

        val nameError =
            if (name.length > MAX_VERSION_NAME) "Version name must be at most $MAX_VERSION_NAME characters" else null
        val urlError = LinkRules.error(url)
        val messageError =
            if (message.length > MAX_MESSAGE) "Message must be at most $MAX_MESSAGE characters" else null

        var min = 0
        var minError: String? = null
        if (minText.isNotEmpty()) {
            val parsed = minText.toIntOrNull()
            if (parsed == null) {
                minError = "Enter a whole number"
            } else if (parsed < 0) {
                minError = "Must be 0 or more"
            } else {
                min = parsed
            }
        }

        if (nameError != null || urlError != null || messageError != null || minError != null) {
            return AnnounceValidation(null, nameError, urlError, minError, messageError)
        }
        return AnnounceValidation(AnnounceConfig(name, url, min, message))
    }

    fun validateMaintenanceMessage(raw: String): TextCheck {
        val value = TextSanitizer.clean(raw)
        val error =
            if (value.length > MAX_MESSAGE) "Message must be at most $MAX_MESSAGE characters" else null
        return TextCheck(value, error)
    }

    fun isAllowedFeature(key: String): Boolean = key in FeatureFlags.KEYS
}
