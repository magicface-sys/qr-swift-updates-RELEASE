package com.example

import com.example.domain.container.ContainerIdParser
import com.example.domain.container.QrContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerIdParserTest {

    @Test
    fun parsesPlainIdsOnePerLine() {
        val r = ContainerIdParser.parse("GP25-GU-BC-E4758\nGP25-BL-BC-B780\n")
        assertEquals(listOf("GP25-GU-BC-E4758", "GP25-BL-BC-B780"), r.ids)
    }

    @Test
    fun joinsIdWrappedWithLeadingHyphenOnNextLine() {
        val r = ContainerIdParser.parse("TMP-2185598608-FMCG-A\n-093406-13")
        assertEquals(listOf("TMP-2185598608-FMCG-A-093406-13"), r.ids)
    }

    @Test
    fun joinsIdWhenFirstLineEndsWithHyphen() {
        val r = ContainerIdParser.parse("TMP-2185598608-FMCG-\nA-093406-13")
        assertEquals(listOf("TMP-2185598608-FMCG-A-093406-13"), r.ids)
    }

    @Test
    fun wrappedIdDoesNotSwallowNeighbours() {
        val text = "GP25-GU-BC-E4758\nTMP-2185598608-FMCG-A\n-093406-13\nGP25-BL-BC-B780"
        assertEquals(
            listOf("GP25-GU-BC-E4758", "TMP-2185598608-FMCG-A-093406-13", "GP25-BL-BC-B780"),
            ContainerIdParser.parse(text).ids
        )
    }

    @Test
    fun toleratesUnicodeDashesAndLowercase() {
        val r = ContainerIdParser.parse("gp25\u2013gu\u2014bc\u2013e4758")
        assertEquals(listOf("GP25-GU-BC-E4758"), r.ids)
    }

    @Test
    fun separatesSeveralIdsOnOneLineAndDropsDuplicates() {
        val r = ContainerIdParser.parse("GP25-GU-BC-E4758, GP25-BL-BC-B780; GP25-GU-BC-E4758")
        assertEquals(2, r.ids.size)
        assertEquals(1, r.duplicateCount)
    }

    @Test
    fun ignoresBulletedNonIdText() {
        val r = ContainerIdParser.parse("Container list:\n- GP25-GU-BC-E4758\n- GP25-BL-BC-B780")
        assertEquals(listOf("GP25-GU-BC-E4758", "GP25-BL-BC-B780"), r.ids)
    }

    @Test
    fun acceptsIso6346NumbersAndChecksDigit() {
        assertEquals(listOf("CSQU3054383"), ContainerIdParser.parse("csqu3054383").ids)
        assertTrue(ContainerIdParser.hasValidIsoCheckDigit("CSQU3054383"))
        assertFalse(ContainerIdParser.hasValidIsoCheckDigit("CSQU3054384"))
    }

    @Test
    fun handlesAtLeast500IdsAtOnce() {
        val text = (1..650).joinToString("\n") { "GP25-GU-BC-E%04d".format(it) }
        val r = ContainerIdParser.parse(text)
        assertEquals(650, r.ids.size)
        assertFalse(r.truncated)
    }

    @Test
    fun capsAtMaximum() {
        val text = (1..2100).joinToString("\n") { "GP25-GU-BC-%04d".format(it) }
        val r = ContainerIdParser.parse(text)
        assertEquals(ContainerIdParser.MAX_IDS, r.ids.size)
        assertTrue(r.truncated)
    }

    @Test
    fun plainWordsAndShortTokensAreIgnored() {
        assertTrue(ContainerIdParser.parse("hello world 12 ab-1").ids.isEmpty())
    }

    @Test
    fun readsHandheldScreenshotListWithNamesAndRackLabels() {
        // Text as OCR returns it for the "Unscanned Containers" screen: ID, then "NAME | rack" rows.
        val ocr = """
            9:51 PM
            UID 20071800 JID 13242921690
            Unscanned Containers
            GM26-BL-BC-G8371
            MANJU PRABHA |
            Z-16-A-15
            GP25-DL-BC-A0645
            SATYAM | Z-16-A-15
            GP25-DL-BC-B0270
            MUSKAN | Z-16-A-15
            GP25-ND-BC-A3681
            MUSKAN | Z-16-A-15
            TMP-2185598608-FMCG-A
            -093406-10
            Muneesh | Z-16-A-15
            TMP-2185598608-FMCG-A
            -093406-15
            REPORT
        """.trimIndent()
        val r = ContainerIdParser.parse(ocr)
        assertEquals(
            listOf(
                "GM26-BL-BC-G8371",
                "GP25-DL-BC-A0645",
                "GP25-DL-BC-B0270",
                "GP25-ND-BC-A3681",
                "TMP-2185598608-FMCG-A-093406-10",
                "TMP-2185598608-FMCG-A-093406-15"
            ),
            r.ids
        )
        assertTrue(r.rejected.isEmpty())
    }

    @Test
    fun binLocationAddressesAreNeverContainers() {
        val bins = listOf("Z-16-A-15", "I-01-A-1", "F-19-C-1", "H-01-A-1", "G-30-E-1", "J-23-D-2", "X-18-F-2", "Y-16-C-5")
        val r = ContainerIdParser.parse(bins.joinToString("\n") + "\nGP25-DL-BC-A0645")
        assertEquals(listOf("GP25-DL-BC-A0645"), r.ids)
        bins.forEach { assertFalse(ContainerIdParser.isContainerId(it)) }
    }

    @Test
    fun keepsTheSpaceInsideIdsLikeFmcgNC() {
        val r = ContainerIdParser.parse(
            "TMP-2185596900-FMCG-N C-093647-5\nTMP-2185596900-FMCG-N C-093647-10\nTMP-2181742012-FMCG-A-1-14602-20"
        )
        assertEquals(
            listOf(
                "TMP-2185596900-FMCG-N C-093647-5",
                "TMP-2185596900-FMCG-N C-093647-10",
                "TMP-2181742012-FMCG-A-1-14602-20"
            ),
            r.ids
        )
    }

    @Test
    fun neverPicksUpNamesDatesTimesOrNumbers() {
        val noise = """
            Date: 20-12-2026
            2026-12-20
            20-DEC-2026
            Time 10:18 AM 20-12-26
            UID 20071800 JID 13242921690
            RAMESH-KUMAR-SHARMA
            RAMESH-KUMAR-SHARMA-2
            TMP-2026-12-20
            MANJU PRABHA | Z-16-A-15
            Muneesh | I-01-A-1
            SATYAM - GP25-DL-BC-A0645
        """.trimIndent()
        val r = ContainerIdParser.parse(noise)
        assertEquals(listOf("GP25-DL-BC-A0645"), r.ids)
    }

    @Test
    fun namesOnTheSameLineAreNotPartOfTheId() {
        val r = ContainerIdParser.parse("GP25-DL-BC-A0645 SATYAM\nMUSKAN GP25-DL-BC-B0270")
        assertEquals(listOf("GP25-DL-BC-A0645", "GP25-DL-BC-B0270"), r.ids)
    }

    @Test
    fun badIsoCheckDigitIsNotAcceptedButReported() {
        val r = ContainerIdParser.parse("CSQU3054384")
        assertTrue(r.ids.isEmpty())
        assertEquals(listOf("CSQU3054384"), r.rejected)
    }

    @Test
    fun contrastWarnsForLowContrastAndInvertedColours() {
        assertTrue(QrContrast.isScannable(0xFF000000.toInt(), 0xFFFFFFFF.toInt()))
        assertFalse(QrContrast.isScannable(0xFFCCCCCC.toInt(), 0xFFFFFFFF.toInt()))
        assertFalse(QrContrast.isScannable(0xFFFFFFFF.toInt(), 0xFF000000.toInt()))
    }
}
