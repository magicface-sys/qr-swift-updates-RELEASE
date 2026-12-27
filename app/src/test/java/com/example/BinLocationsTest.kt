package com.example

import com.example.data.sku.PlatformMarkDao
import com.example.data.sku.PlatformMarkEntity
import com.example.data.sku.PlatformMarkRepository
import com.example.data.sku.PlatformReport
import com.example.data.sku.PlatformReportSink
import com.example.data.sku.Platforms
import com.example.domain.sku.BinLocations
import com.example.domain.sku.ExtractedCandidates
import com.example.domain.sku.NumericCode
import com.example.domain.sku.OcrCandidateExtractor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BinLocationsTest {

    @Test
    fun normalizesToTwoDigitAisles() {
        assertEquals("F-01-A-1", BinLocations.normalize("F-1-A-1"))
        assertEquals("F-01-A-1", BinLocations.normalize(" f - 01 - a - 1 "))
        assertEquals("G-38-H-3", BinLocations.normalize("G-38-H-3"))
        assertEquals("I-01-A-1", BinLocations.normalize("I-01-A-1"))
    }

    @Test
    fun fAisleRule() {
        assertNotNull(BinLocations.parse("F-20-H-3"))
        assertNull(BinLocations.parse("F-21-A-1"))
        assertNull(BinLocations.parse("F-01-I-1"))
        assertNull(BinLocations.parse("F-01-A-4"))
        assertNull(BinLocations.parse("F-00-A-1"))
        assertNull(BinLocations.parse("F-01-A-0"))
    }

    @Test
    fun gHiRuleGoesTo38() {
        for (l in listOf("G", "H", "I")) {
            assertNotNull(BinLocations.parse("$l-38-H-3"))
            assertNull(BinLocations.parse("$l-39-A-1"))
            assertNull(BinLocations.parse("$l-01-I-1"))
        }
    }

    @Test
    fun jAndKRules() {
        assertNotNull(BinLocations.parse("J-27-H-3"))
        assertNull(BinLocations.parse("J-28-A-1"))
        assertNull(BinLocations.parse("J-01-I-1"))
        assertNotNull(BinLocations.parse("K-27-J-3"))
        assertNull(BinLocations.parse("K-27-K-1"))
        assertNull(BinLocations.parse("K-28-A-1"))
    }

    @Test
    fun xHasTwoSections() {
        assertNotNull(BinLocations.parse("X-09-J-1"))
        assertNotNull(BinLocations.parse("X-11-J-3"))
        assertNull(BinLocations.parse("X-12-A-1"))
        assertNull(BinLocations.parse("X-14-A-1"))
        assertNotNull(BinLocations.parse("X-15-H-1"))
        assertNull(BinLocations.parse("X-15-I-1"))
        assertNotNull(BinLocations.parse("X-24-A-3"))
        assertNull(BinLocations.parse("X-25-A-1"))
        assertNull(BinLocations.parse("X-08-A-1"))
    }

    @Test
    fun yRule() {
        assertNotNull(BinLocations.parse("Y-09-A-1"))
        assertNotNull(BinLocations.parse("Y-16-H-3"))
        assertNull(BinLocations.parse("Y-08-A-1"))
        assertNull(BinLocations.parse("Y-17-A-1"))
        assertNull(BinLocations.parse("Y-09-I-1"))
    }

    @Test
    fun otherLettersDoNotExist() {
        assertNull(BinLocations.parse("Z-16-A-15"))
        assertNull(BinLocations.parse("A-01-A-1"))
        assertTrue(BinLocations.looksLikeBin("Z-16-A-15"))
        assertFalse(BinLocations.looksLikeBin("hello"))
    }

    @Test
    fun totalBinCountMatchesTheRules() {
        // aisles x levels x 3 positions
        val expected = (20 * 8 + 38 * 8 * 3 + 27 * 8 + 27 * 10 + 3 * 10 + 10 * 8 + 8 * 8) * 3
        assertEquals(expected, BinLocations.totalBins)
        val all = BinLocations.all().map { it.code }.toList()
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { BinLocations.normalize(it) == it })
    }

    @Test
    fun suggestsAndFindsInText() {
        assertEquals(listOf("F-01-A-1", "F-01-A-2"), BinLocations.suggest("F-01-A-", 2))
        assertTrue(BinLocations.suggest("Z").isEmpty())
        assertEquals(listOf("F-01-A-1", "Y-16-H-3"), BinLocations.findIn("go to F-1-A-1 then Y - 16 - H - 3 and Z-16-A-15"))
    }

    @Test
    fun routeAutoPicksTheKind() {
        val bin = OcrCandidateExtractor.extract("F-02-B-1")
        assertEquals("F-02-B-1", OcrCandidateExtractor.routeAuto(bin)?.query)
        val sku = ExtractedCandidates(
            listOf(NumericCode("10000047", false, null)), emptyList(), emptyList(), emptyList(), null, null,
            com.example.domain.sku.SkuNameParser.parsePack("")
        )
        assertEquals("10000047", OcrCandidateExtractor.routeAuto(sku)?.query)
        val containers = sku.copy(containerIds = listOf("GP25-GU-BC-E4758"))
        assertNull(OcrCandidateExtractor.routeAuto(containers))
    }
}

class PlatformMarksTest {
    private class MemDao : PlatformMarkDao {
        val rows = mutableMapOf<String, PlatformMarkEntity>()
        override suspend fun find(key: String) = rows[key]
        override suspend fun upsert(mark: PlatformMarkEntity) { rows[mark.itemKey] = mark }
        override suspend fun count() = rows.size
    }

    private class Sink(var fail: Boolean = false) : PlatformReportSink {
        val sent = mutableListOf<PlatformReport>()
        override suspend fun send(report: PlatformReport) {
            if (fail) error("offline")
            sent += report
        }
    }

    @Test
    fun otherNeedsACompanyAndOthersDoNot() = runBlocking {
        val dao = MemDao()
        val sink = Sink()
        val repo = PlatformMarkRepository(dao, sink, { true }, { 5L })
        assertNotNull(repo.choose("10000047", "Beetroot", Platforms.OTHER, " "))
        assertEquals(0, dao.count())
        assertNull(repo.choose("10000047", "Beetroot", Platforms.OTHER, "  Acme   Foods "))
        assertEquals("Acme Foods", repo.get("10000047")?.company)
        assertNull(repo.choose("10000047", "Beetroot", Platforms.ZEPTO, "ignored"))
        assertNull(repo.get("10000047")?.company)
        assertEquals(listOf("OTHER", "ZEPTO"), sink.sent.map { it.platform })
        assertEquals("Acme Foods", sink.sent.first().company)
        assertNotNull(repo.choose("10000047", "Beetroot", "AMAZON", null))
    }

    @Test
    fun nothingIsSentWithoutConsentAndOfflineKeepsTheChoice() = runBlocking {
        val dao = MemDao()
        val sink = Sink()
        PlatformMarkRepository(dao, sink, { false }).choose("1", "x", Platforms.BLINKIT, null)
        assertTrue(sink.sent.isEmpty())
        assertEquals("BLINKIT", dao.rows["1"]?.platform)
        val failing = Sink(fail = true)
        assertNull(PlatformMarkRepository(dao, failing, { true }).choose("2", "y", Platforms.FLIPKART, null))
        assertEquals("FLIPKART", dao.rows["2"]?.platform)
    }
}

class DetectorTilesTest {
    @Test
    fun orderIsNormalisedAndMoved() {
        assertEquals(listOf("SKU", "BIN", "CONTAINER"), com.example.domain.sku.DetectorTiles.normalize("sku, BIN,x,SKU"))
        assertEquals(com.example.domain.sku.DetectorTiles.default, com.example.domain.sku.DetectorTiles.normalize(null))
        val moved = com.example.domain.sku.DetectorTiles.move(listOf("CONTAINER", "SKU", "BIN"), 0, 2)
        assertEquals(listOf("SKU", "BIN", "CONTAINER"), moved)
        assertEquals(moved, com.example.domain.sku.DetectorTiles.move(moved, 5, 0))
        assertEquals("SKU,BIN,CONTAINER", com.example.domain.sku.DetectorTiles.serialize(moved))
    }
}
