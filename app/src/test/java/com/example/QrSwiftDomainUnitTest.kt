package com.example

import com.example.domain.qr.BulkInputParser
import com.example.domain.qr.QrContentClassifier
import com.example.domain.qr.QrContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class QrSwiftDomainUnitTest {

    @Test
    fun `classifier identifies safe urls and blocks dangerous schemes`() {
        val https = QrContentClassifier.classify("https://example.com/path?a=1")
        assertEquals(QrContentType.URL, https.type)
        assertTrue(https.isSafeOpenableUrl)
        assertFalse(https.isSuspiciousScheme)
        assertEquals("example.com", https.hostPreview)

        val unsafeSchemes = listOf(
            "javascript:alert(1)",
            "file:///data/data/com.example/databases/qr_swift_local.db",
            "intent://scan/#Intent;scheme=zxing;end",
            "data:text/html,<script>alert(1)</script>",
            "content://com.android.contacts/contacts"
        )
        unsafeSchemes.forEach { payload ->
            val result = QrContentClassifier.classify(payload)
            assertFalse("Must never mark unsafe scheme as openable: $payload", result.isSafeOpenableUrl)
            assertTrue("Must flag suspicious scheme: $payload", result.isSuspiciousScheme)
        }
    }

    @Test
    fun `filename sanitizer eliminates path traversal and special chars`() {
        val evil = "../../etc/passwd\u0000\\evil:name*?.png"
        val safe = QrContentClassifier.sanitizeFileSlug(evil)
        assertFalse(safe.contains(".."))
        assertFalse(safe.contains("/"))
        assertFalse(safe.contains("\\"))
        assertFalse(safe.contains("\u0000"))
        assertTrue(safe.matches(Regex("^[A-Za-z0-9_-]+$")))
    }

    @Test
    fun `bulk parser handles 500 multilingual entries with duplicate detection`() {
        val lines = buildString {
            for (i in 1..498) {
                appendLine("https://example.org/ticket/$i")
            }
            appendLine("नमस्ते दुनिया 🇮🇳")
            appendLine("خوش آمدید 🚀")
            // Add 3 duplicates
            appendLine("https://example.org/ticket/1")
            appendLine("https://example.org/ticket/2")
            appendLine("नमस्ते दुनिया 🇮🇳")
        }

        val skipped = BulkInputParser.parseLines(lines, skipDuplicates = true)
        assertEquals(500, skipped.entries.size)
        assertEquals(3, skipped.duplicateCount)
        assertTrue(skipped.errors.isEmpty())

        val included = BulkInputParser.parseLines(lines, skipDuplicates = false)
        assertEquals(503, included.entries.size)
        assertEquals(3, included.duplicateCount)
    }

    @Test
    fun `bulk parser validates csv quotes headers and reports errors`() {
        val csv = listOf(
            "content,label",
            "\"https://example.com/a,1\",\"Item \"\"Alpha\"\"\"",
            "\"Line 1\nLine 2\",\"Multiline Note\"",
            "\"Unclosed quote"
        ).joinToString("\n")

        val result = BulkInputParser.parseCsv(csv, skipDuplicates = true)
        assertEquals(2, result.entries.size)
        assertEquals("https://example.com/a,1", result.entries[0].content)
        assertEquals("Item \"Alpha\"", result.entries[0].label)
        assertTrue(result.entries[1].content.contains("\n"))
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().reason.contains("Unclosed quotation"))
    }

    @Test
    fun `bulk parser rejects oversized entries and oversized files safely`() {
        val oversizedEntry = "A".repeat(QrContentClassifier.MAX_QR_UTF8_BYTES + 100)
        val parsed = BulkInputParser.parseLines("valid-entry\n$oversizedEntry\nnull\u0000byte")
        assertEquals(1, parsed.entries.size)
        assertEquals(2, parsed.errors.size)

        val hugeStream = ByteArrayInputStream(ByteArray(1024))
        val readSmallCap = BulkInputParser.readBoundedUtf8(hugeStream, maxBytes = 256)
        assertTrue(readSmallCap.isFailure)
    }
}
