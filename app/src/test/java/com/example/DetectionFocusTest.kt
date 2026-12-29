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
