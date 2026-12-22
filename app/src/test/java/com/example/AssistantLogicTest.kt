package com.example

import com.example.domain.assistant.AssistantIntent
import com.example.domain.assistant.IntentRouter
import com.example.domain.assistant.ProductDataExtractor
import com.example.domain.assistant.ProductFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantLogicTest {

    @Test
    fun singleQrRequestInHinglishKeepsTheLink() {
        val r = IntentRouter.route("qr banao for https://example.com/menu", hasImage = false)
        assertTrue(r is AssistantIntent.CreateQr)
        assertEquals("https://example.com/menu", (r as AssistantIntent.CreateQr).content)
    }

    @Test
    fun quotedTextIsUsedAsQrContent() {
        val r = IntentRouter.route("Create a QR code for \"HELLO 123\"", hasImage = false)
        assertEquals(AssistantIntent.CreateQr("HELLO 123"), r)
    }

    @Test
    fun severalUrlsBecomeBulkQr() {
        val r = IntentRouter.route("bulk qr banao https://a.com https://b.com", hasImage = false)
        assertTrue(r is AssistantIntent.BulkQr)
        assertEquals(2, (r as AssistantIntent.BulkQr).items.size)
    }

    @Test
    fun containerIdsInTextBecomeBulkQr() {
        val r = IntentRouter.route("GP25-DL-BC-A0645 GP25-BL-BC-B780 ke qr banao", hasImage = false)
        assertTrue(r is AssistantIntent.BulkQr)
        assertTrue((r as AssistantIntent.BulkQr).items.contains("GP25-DL-BC-A0645"))
    }

    @Test
    fun photoWithContainerWordExtractsContainers() {
        assertEquals(
            AssistantIntent.ExtractContainers,
            IntentRouter.route("is photo se container IDs nikalo", hasImage = true)
        )
    }

    @Test
    fun photoFindRequestKeepsOnlyTheQuery() {
        val r = IntentRouter.route("photo mein Maggi dhundho", hasImage = true)
        assertTrue(r is AssistantIntent.FindInPhoto)
        assertEquals("Maggi", (r as AssistantIntent.FindInPhoto).query)
    }

    @Test
    fun photoPriceQuestionIsProductInfo() {
        assertTrue(IntentRouter.route("iska MRP kitna hai", hasImage = true) is AssistantIntent.ProductInfo)
    }

    @Test
    fun plainQuestionIsChatAndHelpIsHelp() {
        assertTrue(IntentRouter.route("mera scanner kaam nahi kar raha", hasImage = false) is AssistantIntent.Chat)
        assertEquals(AssistantIntent.Help, IntentRouter.route("help", hasImage = false))
    }

    @Test
    fun extractorReadsCommonProductFields() {
        val ocr = """
            MRP Rs. 120.50 Net Wt 250 g
            MFG 01/2025 EXP 12/2026
            Batch No: AB1234
            FSSAI Lic No 10019022004567
            SKU: ABC-123
        """.trimIndent()
        val f = ProductDataExtractor.extract(ocr, listOf("8901234567890"), "Test Biscuit")
        assertEquals("Test Biscuit", f.name)
        assertTrue(f.barcodes.contains("8901234567890"))
        assertTrue(f.prices.any { it.contains("120.50") })
        assertTrue(f.weights.contains("250 g"))
        assertEquals("AB1234", f.batch)
        assertEquals("10019022004567", f.fssai)
        assertTrue(f.skuOrModel.contains("ABC-123"))
        assertFalse(f.isEmpty)
    }

    @Test
    fun emptyOcrGivesEmptyFacts() {
        assertTrue(ProductDataExtractor.extract("", emptyList()).isEmpty)
        assertTrue(ProductFacts().isEmpty)
    }

    @Test
    fun countOnlyRequestAsksForContentInsteadOfMakingJunkQr() {
        assertEquals(
            AssistantIntent.CreateQr(""),
            IntentRouter.route("mere liye 100 QR codes generate karo", hasImage = false)
        )
    }

    @Test
    fun howToQuestionsGoToChatAndFaq() {
        val r = IntentRouter.route("bulk qr kaise banate hain", hasImage = false)
        assertTrue(r is AssistantIntent.Chat)
        assertTrue(com.example.domain.assistant.AssistantKnowledge.faqAnswer("bulk qr kaise banate hain") != null)
    }

    @Test
    fun faqDoesNotMatchInsideOtherWords() {
        assertEquals(null, com.example.domain.assistant.AssistantKnowledge.faqAnswer("idea do"))
    }
}
