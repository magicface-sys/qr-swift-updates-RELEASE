package com.switz.admin

import com.switz.admin.domain.PushKind
import com.switz.admin.domain.PushValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushValidatorTest {
    private val ok = "ANNOUNCEMENT"

    @Test
    fun titleBoundary65Ok66Rejected() {
        assertTrue(PushValidator.validate("a".repeat(65), "body", ok, "").isValid)
        val v = PushValidator.validate("a".repeat(66), "body", ok, "")
        assertFalse(v.isValid)
        assertNotNull(v.titleError)
    }

    @Test
    fun bodyBoundary240Ok241Rejected() {
        assertTrue(PushValidator.validate("t", "b".repeat(240), ok, "").isValid)
        val v = PushValidator.validate("t", "b".repeat(241), ok, "")
        assertFalse(v.isValid)
        assertNotNull(v.bodyError)
    }

    @Test
    fun blankTitleAndBodyRejectedAfterTrim() {
        val v = PushValidator.validate("   ", "\n\t ", ok, "")
        assertFalse(v.isValid)
        assertNotNull(v.titleError)
        assertNotNull(v.bodyError)
    }

    @Test
    fun trimmingHappensBeforeLengthCheck() {
        val v = PushValidator.validate("  " + "a".repeat(65) + "  ", "body", ok, "")
        assertTrue(v.isValid)
        assertEquals(65, v.push!!.title.length)
    }

    @Test
    fun badKindRejected() {
        assertNotNull(PushValidator.validate("t", "b", "SPAM", "").kindError)
        assertFalse(PushValidator.validate("t", "b", "", "").isValid)
        assertFalse(PushValidator.validate("t", "b", "announcement", "").isValid)
    }

    @Test
    fun allKindsAccepted() {
        for (k in PushKind.entries) {
            assertEquals(k, PushValidator.validate("t", "b", k.name, "").push!!.kind)
        }
    }

    @Test
    fun badUrlsRejected() {
        val bad = listOf(
            "http://github.com/magicface-sys/x",
            "https://github.com/other/x",
            "https://evil.com/https://github.com/magicface-sys/",
            "https://github.com/magicface-sys/a b",
            "https://github.com/magicface-sys/" + "x".repeat(300)
        )
        for (u in bad) {
            val v = PushValidator.validate("t", "b", ok, u)
            assertFalse(u, v.isValid)
            assertNotNull(u, v.urlError)
        }
    }

    @Test
    fun goodAndEmptyUrl() {
        val good = PushValidator.validate("t", "b", ok, " https://github.com/magicface-sys/repo/releases ")
        assertEquals("https://github.com/magicface-sys/repo/releases", good.push!!.url)
        assertNull(PushValidator.validate("t", "b", ok, "   ").push!!.url)
    }

    @Test
    fun controlCharactersStripped() {
        val v = PushValidator.validate("He\u0000llo\u0007", "line1\nline2\u001B", ok, "")
        assertEquals("Hello", v.push!!.title)
        assertEquals("line1 line2", v.push!!.body)
    }
}
