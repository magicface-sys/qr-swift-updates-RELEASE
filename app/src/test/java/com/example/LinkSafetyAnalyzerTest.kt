package com.example

import com.example.domain.qr.LinkRiskLevel
import com.example.domain.qr.LinkRiskReason
import com.example.domain.qr.LinkSafetyAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSafetyAnalyzerTest {

    @Test
    fun cleanHttpsLink_hasNoFindings() {
        val report = LinkSafetyAnalyzer.analyze("https://www.google.com/search?q=qr")
        assertTrue(report.isClean)
        assertEquals(LinkRiskLevel.LOW, report.level)
        assertEquals("www.google.com", report.host)
    }

    @Test
    fun plainHttp_isMediumRisk() {
        val report = LinkSafetyAnalyzer.analyze("http://example.com/page")
        assertTrue(LinkRiskReason.INSECURE_HTTP in report.reasons)
        assertEquals(LinkRiskLevel.MEDIUM, report.level)
    }

    @Test
    fun shortener_isFlagged() {
        val report = LinkSafetyAnalyzer.analyze("https://bit.ly/abc123")
        assertTrue(LinkRiskReason.URL_SHORTENER in report.reasons)
    }

    @Test
    fun ipHost_isHighRisk() {
        val report = LinkSafetyAnalyzer.analyze("http://192.168.0.10/login")
        assertTrue(LinkRiskReason.IP_ADDRESS_HOST in report.reasons)
        assertEquals(LinkRiskLevel.HIGH, report.level)
    }

    @Test
    fun credentialsInUrl_isHighRisk() {
        val report = LinkSafetyAnalyzer.analyze("https://google.com@evil.example/login")
        assertTrue(LinkRiskReason.CREDENTIALS_IN_URL in report.reasons)
        assertEquals(LinkRiskLevel.HIGH, report.level)
    }

    @Test
    fun brandLookalike_isFlagged_butRealBrandIsNot() {
        val fake = LinkSafetyAnalyzer.analyze("https://paypal-secure-login.example.com")
        assertTrue(LinkRiskReason.BRAND_LOOKALIKE in fake.reasons)

        val real = LinkSafetyAnalyzer.analyze("https://www.paypal.com/signin")
        assertFalse(LinkRiskReason.BRAND_LOOKALIKE in real.reasons)
    }

    @Test
    fun punycodeHost_isFlagged() {
        val report = LinkSafetyAnalyzer.analyze("https://xn--pple-43d.com")
        assertTrue(LinkRiskReason.PUNYCODE_HOST in report.reasons)
    }

    @Test
    fun nonStandardPort_isFlagged() {
        val report = LinkSafetyAnalyzer.analyze("https://example.com:8443/")
        assertTrue(LinkRiskReason.NON_STANDARD_PORT in report.reasons)
    }

    @Test
    fun garbageInput_isTreatedAsClean() {
        val report = LinkSafetyAnalyzer.analyze("not a url at all")
        assertTrue(report.isClean)
        assertEquals(null, report.host)
    }
}
