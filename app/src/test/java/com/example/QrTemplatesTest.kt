package com.example

import com.example.domain.qr.QrContentClassifier
import com.example.domain.qr.QrContentType
import com.example.domain.qr.QrTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrTemplatesTest {

    @Test
    fun wifi_wpa_isFormattedAndClassified() {
        val payload = QrTemplates.wifi("Home", "secret123")
        assertEquals("WIFI:T:WPA;S:Home;P:secret123;;", payload)
        assertEquals(QrContentType.WIFI, QrContentClassifier.classify(payload).type)
    }

    @Test
    fun wifi_escapesSpecialCharacters() {
        val payload = QrTemplates.wifi("My;Net", "pa:ss\\word")
        assertEquals("WIFI:T:WPA;S:My\\;Net;P:pa\\:ss\\\\word;;", payload)
    }

    @Test
    fun wifi_openNetwork_hasNoPassword() {
        val payload = QrTemplates.wifi("Cafe", security = QrTemplates.WifiSecurity.NONE)
        assertEquals("WIFI:T:nopass;S:Cafe;;", payload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wifi_blankSsid_isRejected() {
        QrTemplates.wifi("  ")
    }

    @Test
    fun upi_buildsEncodedLink() {
        val payload = QrTemplates.upi("shop@okbank", "Raj Store", amount = "120.50", note = "Order 5")
        assertEquals("upi://pay?pa=shop%40okbank&pn=Raj%20Store&am=120.50&cu=INR&tn=Order%205", payload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun upi_invalidId_isRejected() {
        QrTemplates.upi("not an id", "Raj")
    }

    @Test(expected = IllegalArgumentException::class)
    fun upi_invalidAmount_isRejected() {
        QrTemplates.upi("shop@okbank", "Raj", amount = "12.345")
    }

    @Test
    fun vcard_containsRequiredFieldsAndEscapes() {
        val payload = QrTemplates.vCard("Doe; John", phone = "+911234567890", email = "j@x.com")
        assertTrue(payload.startsWith("BEGIN:VCARD\nVERSION:3.0\n"))
        assertTrue(payload.contains("FN:Doe\\; John"))
        assertTrue(payload.endsWith("END:VCARD"))
    }

    @Test
    fun location_validatesRange() {
        assertEquals("geo:28.6139,77.209", QrTemplates.location(28.6139, 77.209))
    }

    @Test(expected = IllegalArgumentException::class)
    fun location_outOfRange_isRejected() {
        QrTemplates.location(120.0, 0.0)
    }

    @Test
    fun skeletons_fitInsideQrLimit() {
        QrTemplates.Kind.entries.forEach {
            assertTrue(QrContentClassifier.utf8ByteLength(it.skeleton) < QrContentClassifier.MAX_QR_UTF8_BYTES)
        }
    }
}
