package com.example

import com.example.domain.sku.DetectionFocus
import com.example.domain.sku.OcrCandidateExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionFocusTest {
    private val all = OcrCandidateExtractor.extract("GP25-GU-BC-E4758\nF-01-A-1\n10000047\nFresh Tomato Hybrid")

    @Test
    fun allKeepsEverything() = assertEquals(all, DetectionFocus.ALL.filter(all))

    @Test
    fun binKeepsOnlyBins() {
        val f = DetectionFocus.BIN.filter(all)
        assertTrue(f.containerIds.isEmpty() && f.numericCodes.isEmpty() && f.nameLines.isEmpty())
        assertEquals(all.binCodes, f.binCodes)
    }

    @Test
    fun containerKeepsOnlyContainers() {
        val f = DetectionFocus.CONTAINER.filter(all)
        assertTrue(f.binCodes.isEmpty() && f.numericCodes.isEmpty() && f.nameLines.isEmpty())
        assertEquals(all.containerIds, f.containerIds)
    }

    @Test
    fun skuDropsContainersAndBins() {
        val f = DetectionFocus.SKU.filter(all)
        assertTrue(f.containerIds.isEmpty() && f.binCodes.isEmpty())
        assertEquals(all.numericCodes, f.numericCodes)
        assertEquals(all.nameLines, f.nameLines)
    }
}

class CustomContainerPrefixTest {
    @org.junit.After
    fun reset() = com.example.domain.container.ContainerIdParser.setCustomPrefixes(emptyList())

    @Test
    fun customPrefixIdsAreContainersOnlyWhenAdded() {
        val p = com.example.domain.container.ContainerIdParser
        assertTrue(p.parse("BNO1-PO01 BNO1-PO02").ids.isEmpty())
        p.setCustomPrefixes(listOf("bno1-po"))
        assertEquals(listOf("BNO1-PO01", "BNO1-PO02"), p.parse("BNO1-PO01\nBNO1-PO02 BNO1-PO01").ids)
        assertEquals(1, p.parse("BNO1-PO01 BNO1-PO01").duplicateCount)
        // built-in formats are unaffected
        assertEquals(listOf("GP25-GU-BC-E4758"), p.parse("GP25-GU-BC-E4758").ids)
        p.setCustomPrefixes(emptyList())
        assertTrue(p.parse("BNO1-PO01").ids.isEmpty())
    }

    @Test
    fun prefixNormalizing() {
        val p = com.example.domain.container.ContainerIdParser
        assertEquals("BNO1-PO", p.normalizePrefix(" bno1-po- "))
        assertEquals(null, p.normalizePrefix("a"))
        assertEquals(null, p.normalizePrefix("123"))
        assertEquals(null, p.normalizePrefix("bad prefix!"))
    }
}
