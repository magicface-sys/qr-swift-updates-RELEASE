package com.example

import com.example.data.product.ProductIntelligenceRepository
import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeSymbology
import com.example.domain.product.barcode.BarcodeValidator
import com.example.domain.product.barcode.ScanDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeValidatorTest {

    private fun valid(raw: String, hint: BarcodeSymbology? = null): BarcodeCheck.Valid =
        BarcodeValidator.check(raw, hint) as BarcodeCheck.Valid

    @Test
    fun validEan13() {
        val v = valid("4006381333931")
        assertEquals(BarcodeSymbology.EAN_13, v.symbology)
        assertEquals("4006381333931", v.canonical)
        assertEquals(BarcodeSymbology.EAN_13, valid("3017620422003").symbology)
        assertEquals(BarcodeSymbology.EAN_13, valid("5901234123457").symbology)
    }

    @Test
    fun validEan8() {
        val v = valid("96385074")
        assertEquals(BarcodeSymbology.EAN_8, v.symbology)
        assertEquals("96385074", v.canonical)
    }

    @Test
    fun validUpcAIsStoredAsEan13WithLeadingZero() {
        val v = valid("036000291452")
        assertEquals(BarcodeSymbology.UPC_A, v.symbology)
        assertEquals("0036000291452", v.canonical)
        assertEquals("036000291452", v.digits)
    }

    @Test
    fun upcEWithHintExpandsToUpcA() {
        val v = valid("04252614", BarcodeSymbology.UPC_E)
        assertEquals(BarcodeSymbology.UPC_E, v.symbology)
        assertEquals("0042100005264", v.canonical)
        // Not a valid EAN-8, so it is still read as UPC-E without a hint.
        assertEquals(BarcodeSymbology.UPC_E, valid("04252614").symbology)
        // The bare 6 digit form maps to the same product.
        assertEquals("0042100005264", valid("425261").canonical)
    }

    @Test
    fun gtin14WithLeadingZeroMatchesUpcA() {
        assertEquals("0012345678905", valid("012345678905").canonical)
        assertEquals("0012345678905", valid("00012345678905").canonical)
        val g = valid("10012345678902")
        assertEquals(BarcodeSymbology.GTIN_14, g.symbology)
        assertEquals("10012345678902", g.canonical)
    }

    @Test
    fun invalidChecksumIsRejected() {
        assertTrue(BarcodeValidator.check("4006381333932") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("96385075") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("036000291453") is BarcodeCheck.Invalid)
    }

    @Test
    fun badInputIsRejected() {
        assertTrue(BarcodeValidator.check("") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("   ") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("ABC123") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("12345") is BarcodeCheck.Invalid)
        assertTrue(BarcodeValidator.check("123456789012345") is BarcodeCheck.Invalid)
    }

    @Test
    fun spacesAndHyphensAreIgnoredAndLeadingZerosKept() {
        val v = valid("4006-3813 33931")
        assertEquals("4006381333931", v.digits)
        val zero = valid("0036000291452")
        assertEquals("0036000291452", zero.digits)
        assertEquals("0036000291452", zero.canonical)
    }

    @Test
    fun checkDigitHelper() {
        assertEquals(1, BarcodeValidator.checkDigit("400638133393"))
        assertEquals(4, BarcodeValidator.checkDigit("9638507"))
        assertTrue(BarcodeValidator.hasValidCheckDigit("5901234123457"))
        assertFalse(BarcodeValidator.hasValidCheckDigit("5901234123458"))
        assertNull(BarcodeValidator.expandUpcE("24252614"))
    }

    @Test
    fun duplicateScansInsideTheWindowAreDropped() {
        val d = ScanDeduplicator(windowMs = 2_000)
        assertTrue(d.accept("4006381333931", 1_000))
        assertFalse(d.accept("4006381333931", 1_500))
        assertTrue(d.accept("96385074", 1_600))
        assertTrue(d.accept("4006381333931", 1_700))
        assertFalse(d.accept("4006381333931", 2_000))
        assertTrue(d.accept("4006381333931", 3_800))
        d.reset()
        assertTrue(d.accept("4006381333931", 3_900))
    }

    @Test
    fun userTextIsSanitised() {
        assertEquals("cmd|calc", ProductIntelligenceRepository.sanitizeText("=cmd|calc", 50))
        assertEquals("Milk", ProductIntelligenceRepository.sanitizeText("  Milk\u0000 ", 50))
        assertNull(ProductIntelligenceRepository.sanitizeText("   ", 50))
        assertEquals(5, ProductIntelligenceRepository.sanitizeText("abcdefghij", 5)?.length)
    }
}
