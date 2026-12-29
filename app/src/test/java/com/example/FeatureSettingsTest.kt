package com.example

import com.example.domain.qr.ScanMode
import com.example.domain.sku.BinLocations
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureSettingsTest {
    @After
    fun restore() = BinLocations.setRules(emptyList())

    @Test
    fun defaultBinRulesRoundTripThroughText() {
        val text = BinLocations.encodeRules(BinLocations.DEFAULT_RULES)
        assertEquals(BinLocations.DEFAULT_RULES, BinLocations.decodeRules(text))
    }

    @Test
    fun badLineSavesNothing() {
        assertNull(BinLocations.decodeRules("F 1-20 H\nnonsense"))
        assertNull(BinLocations.decodeRules("F 5-2 H"))
        assertNull(BinLocations.decodeRules("F 1-500 H"))
    }

    @Test
    fun ownLayoutChangesWhichBinsExist() {
        BinLocations.setRules(BinLocations.decodeRules("Z 1-3 B")!!)
        assertNotNull(BinLocations.parse("Z-02-B-3"))
        assertNull(BinLocations.parse("Z-02-C-3"))
        assertNull(BinLocations.parse("F-01-A-1"))
        assertEquals(3 * 2 * BinLocations.POSITIONS, BinLocations.totalBins)
        assertTrue(BinLocations.describe().contains("Z 01-03"))
        BinLocations.setRules(emptyList())
        assertNotNull(BinLocations.parse("F-01-A-1"))
    }

    @Test
    fun scanDefaultsToBarcodesOnly() {
        assertEquals(ScanMode.BARCODES, ScanMode.DEFAULT)
        assertEquals(ScanMode.BARCODES, ScanMode.fromName(null))
        assertEquals(ScanMode.QR, ScanMode.fromName("QR"))
        assertTrue(ScanMode.BARCODES.formats.none { it == com.google.zxing.BarcodeFormat.QR_CODE })
        assertTrue(ScanMode.ALL.formats.contains(com.google.zxing.BarcodeFormat.QR_CODE))
    }
}
