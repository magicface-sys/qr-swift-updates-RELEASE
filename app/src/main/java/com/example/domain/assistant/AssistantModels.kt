package com.example.domain.assistant

/** A button shown under an assistant reply. */
sealed interface AssistantAction {
    val label: String

    data class OpenGenerator(val content: String) : AssistantAction {
        override val label: String get() = "Open in QR Generator"
    }

    data class OpenBulk(val items: List<String>) : AssistantAction {
        override val label: String get() = "Make ${items.size} QR codes in Bulk"
    }
}

data class AssistantReply(
    val text: String,
    val actions: List<AssistantAction> = emptyList(),
    /** When set, the chat shows a small preview of this QR code. */
    val qrContent: String? = null
)

/** Lets the app shell (which owns navigation) receive requests from the floating assistant. */
class AssistantBridge {
    @Volatile var openGenerator: (String) -> Unit = {}
    @Volatile var openBulk: (List<String>) -> Unit = {}
}
