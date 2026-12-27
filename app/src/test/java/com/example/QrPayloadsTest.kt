package com.example

import com.example.domain.qr.PayloadResult
import com.example.domain.qr.QrPayloads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPayloadsTest {
    private fun text(r: PayloadResult) = (r as PayloadResult.Ok).text
    private fun isErr(r: PayloadResult) = r is PayloadResult.Error

    @Test
    fun wifi() {
        assertEquals("WIFI:T:WPA;S:Home;P:pass;;", text(QrPayloads.wifi("Home", "pass")))
        assertEquals("WIFI:T:WPA;S:A\\;B;P:p\\:q;H:true;;", text(QrPayloads.wifi("A;B", "p:q", hidden = true)))
        assertEquals("WIFI:T:nopass;S:Cafe;;", text(QrPayloads.wifi("Cafe", "", "none")))
        assertTrue(isErr(QrPayloads.wifi("", "x")))
        assertTrue(isErr(QrPayloads.wifi("Home", "")))
        assertTrue(isErr(QrPayloads.wifi("Home", "x", "WPA3")))
    }

    @Test
    fun upi() {
        assertEquals("upi://pay?pa=shop%40okbank&pn=Ram%20Store&am=25.50&cu=INR&tn=Rent", text(QrPayloads.upi("shop@okbank", "Ram Store", "25.50", "Rent")))
        assertEquals("upi://pay?pa=a.b%40ybl&pn=X&cu=INR", text(QrPayloads.upi("a.b@ybl", "X")))
        assertTrue(isErr(QrPayloads.upi("nobank", "X")))
        assertTrue(isErr(QrPayloads.upi("a@b", "")))
        assertTrue(isErr(QrPayloads.upi("ab@ybl", "X", "0")))
        assertTrue(isErr(QrPayloads.upi("ab@ybl", "X", "1.234")))
        assertTrue(isErr(QrPayloads.upi("ab@ybl", "X", "abc")))
    }

    @Test
    fun contactSmsLocationEmail() {
        val c = text(QrPayloads.contact("Asha Rao", "+91 98765 43210", "asha@x.in", "Acme"))
        assertTrue(c.startsWith("BEGIN:VCARD\nVERSION:3.0\nFN:Asha Rao"))
        assertTrue(c.contains("TEL:+919876543210") && c.contains("EMAIL:asha@x.in") && c.endsWith("END:VCARD"))
        assertTrue(isErr(QrPayloads.contact("", "12345")))
        assertTrue(isErr(QrPayloads.contact("A", "")))
        assertEquals("SMSTO:+919876543210:Hello", text(QrPayloads.sms("+91 98765 43210", "Hello")))
        assertTrue(isErr(QrPayloads.sms("12", "x")))
        assertEquals("geo:28.61,77.23", text(QrPayloads.location("28.61", "77.23")))
        assertTrue(isErr(QrPayloads.location("91", "0")))
        assertTrue(isErr(QrPayloads.location("x", "0")))
        assertEquals("mailto:a@b.com?subject=Hi%20there&body=Line", text(QrPayloads.email("a@b.com", "Hi there", "Line")))
        assertEquals("mailto:a@b.com", text(QrPayloads.email("a@b.com")))
        assertTrue(isErr(QrPayloads.email("nope")))
    }
}
