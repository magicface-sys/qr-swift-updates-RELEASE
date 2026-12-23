package com.example

import com.example.data.push.AdminPushKind
import com.example.data.push.PushPayloadParser
import com.example.data.push.displayMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PushPayloadParserTest {
    private val url = "https://github.com/magicface-sys/qr-swift-updates-release/releases/tag/v1"
    private fun valid() = mapOf(
        "title" to "Hello", "body" to "World", "kind" to "ANNOUNCEMENT", "url" to url, "sentAt" to "1700000000000"
    )

    @Test fun validPayload() {
        val p = PushPayloadParser.parse(valid())!!
        assertEquals("Hello", p.title)
        assertEquals(AdminPushKind.ANNOUNCEMENT, p.kind)
        assertEquals(url, p.url)
        assertEquals(1700000000000L, p.sentAt)
        assertEquals("World\n$url", p.displayMessage())
    }

    @Test fun emptyUrlAllowed() {
        assertEquals("", PushPayloadParser.parse(valid() + ("url" to ""))!!.url)
    }

    @Test fun tooLongRejected() {
        assertNull(PushPayloadParser.parse(valid() + ("title" to "t".repeat(66))))
        assertNull(PushPayloadParser.parse(valid() + ("body" to "b".repeat(241))))
        assertNotNull(PushPayloadParser.parse(valid() + ("title" to "t".repeat(65)) + ("body" to "b".repeat(240))))
    }

    @Test fun badKindRejected() {
        assertNull(PushPayloadParser.parse(valid() + ("kind" to "SPAM")))
        assertNull(PushPayloadParser.parse(valid() + ("kind" to "announcement")))
    }

    @Test fun badUrlBecomesBlank() {
        assertEquals("", PushPayloadParser.parse(valid() + ("url" to "https://evil.example/x"))!!.url)
        assertEquals("", PushPayloadParser.parse(valid() + ("url" to "$url evil"))!!.url)
    }

    @Test fun controlCharsStripped() {
        val p = PushPayloadParser.parse(valid() + ("title" to "He\u0000l\nlo") + ("body" to "Wo\u0007rld"))!!
        assertEquals("Hello", p.title)
        assertEquals("World", p.body)
    }

    @Test fun missingOrBlankFieldsRejected() {
        assertNull(PushPayloadParser.parse(valid() - "title"))
        assertNull(PushPayloadParser.parse(valid() - "body"))
        assertNull(PushPayloadParser.parse(valid() - "kind"))
        assertNull(PushPayloadParser.parse(valid() + ("title" to " \u0000 ")))
        assertNull(PushPayloadParser.parse(emptyMap()))
    }
}
