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

    @Test
    fun priceWithThousandsSeparatorIsNotCutOff() {
        val f = ProductDataExtractor.extract("Price: INR 1,299.00", emptyList())
        assertTrue(f.prices.any { it.contains("1299.00") })
    }

    @Test
    fun expiryWithDayMonthNameAndRelativeFormsAreRead() {
        assertEquals("15 JAN 2027", ProductDataExtractor.extract("Use by: 15 JAN 2027", emptyList()).expiry)
        assertTrue(ProductDataExtractor.extract("BEST BEFORE 6 MONTHS FROM PKG", emptyList()).expiry!!.startsWith("6 months"))
    }

    @Test
    fun explainIsNotTreatedAsExpiryQuestion() {
        val f = ProductDataExtractor.extract("MRP Rs 10 EXP 01/2027", emptyList())
        assertEquals(null, ProductDataExtractor.answer("explain karo", f)?.takeIf { it.contains("Expiry") })
    }

    @Test
    fun singleContainerIdWithQrMakesOneQr() {
        assertEquals(
            AssistantIntent.CreateQr("TMP-2185598608-FMCG-A-093406-10"),
            IntentRouter.route("TMP-2185598608-FMCG-A-093406-10 qr", hasImage = false)
        )
    }

    @Test
    fun binLocationKeepsItsDigitsAndGenericNamesAskForContent() {
        assertEquals(AssistantIntent.CreateQr("Z-16-A-15"), IntentRouter.route("Z-16-A-15 ka qr banao", hasImage = false))
        assertEquals(AssistantIntent.CreateQr(""), IntentRouter.route("upi qr banao", hasImage = false))
    }

    @Test
    fun photoTextAndHinglishFindVerbs() {
        assertEquals(AssistantIntent.ReadText, IntentRouter.route("sab text nikalo", hasImage = true))
        assertEquals(AssistantIntent.FindInPhoto("Amul"), IntentRouter.route("Amul dhundo", hasImage = true))
    }

    @Test
    fun loginAndGreetingFaqsPickTheRightAnswer() {
        val login = com.example.domain.assistant.AssistantKnowledge.faqAnswer("login nahi ho raha")!!
        assertTrue(login.startsWith("Sign in"))
        assertTrue(com.example.domain.assistant.AssistantKnowledge.faqAnswer("namaste")!!.startsWith("Namaste"))
    }

    @Test
    fun aiSafetyGuardRedactsSecretsAndPreservesNormalText() {
        val recoveryKey = listOf("QRSW", "AB12", "CD34", "EF56", "GH78", "IJ90").joinToString("-")
        val googleKey = "AI" + "za" + "0123456789abcdefghijkl"
        val openAiKey = "s" + "k-" + "0123456789abcdefghij12"
        val ghToken = "gh" + "p_" + "0123456789abcdefghij12"
        val pemHeader = "-----BEGIN " + "RSA PRIVATE KEY-----"

        val input = "Safe info | $recoveryKey | $googleKey | $openAiKey | $ghToken | $pemHeader"
        val sanitized = com.example.security.AiSafetyGuard.sanitizeAssistantOutput(input)

        assertTrue(sanitized.startsWith("Safe info | "))
        assertFalse(sanitized.contains(recoveryKey))
        assertFalse(sanitized.contains(googleKey))
        assertFalse(sanitized.contains(openAiKey))
        assertFalse(sanitized.contains(ghToken))
        assertFalse(sanitized.contains(pemHeader))
        assertEquals(5, sanitized.split("[REDACTED_SECRET]").size - 1)
        assertFalse(sanitized.contains("[Security Notice:"))
    }

    @Test
    fun aiSafetyGuardAppendsNoticeForSecretSolicitation() {
        val reply = "Please share your OTP to continue verification."
        val sanitized = com.example.security.AiSafetyGuard.sanitizeAssistantOutput(reply)
        assertTrue(sanitized.contains(reply))
        assertTrue(sanitized.contains("[Security Notice:"))

        val passwordReply = "Please enter your password now."
        assertTrue(com.example.security.AiSafetyGuard.sanitizeAssistantOutput(passwordReply).contains("[Security Notice:"))

        val benignReply = "You can generate a QR code by tapping Create."
        assertEquals(benignReply, com.example.security.AiSafetyGuard.sanitizeAssistantOutput(benignReply))
    }
}
