package com.example.domain.qr

import java.net.URLEncoder

/**
 * Builders for common structured QR payloads. They run fully offline and produce
 * strings that standard scanners (Google Lens, iOS camera, UPI apps) understand.
 */
object QrTemplates {

    enum class Kind(val label: String, val skeleton: String) {
        WIFI("Wi-Fi", "WIFI:T:WPA;S:NetworkName;P:Password;;"),
        UPI("UPI Pay", "upi://pay?pa=name@bank&pn=Payee%20Name&cu=INR"),
        VCARD(
            "Contact",
            "BEGIN:VCARD\nVERSION:3.0\nFN:Full Name\nTEL:+910000000000\nEMAIL:name@example.com\nEND:VCARD"
        ),
        SMS("SMS", "SMSTO:+910000000000:Your message"),
        LOCATION("Location", "geo:28.6139,77.2090"),
        EMAIL("Email", "mailto:name@example.com?subject=Hello")
    }

    enum class WifiSecurity(val code: String) { WPA("WPA"), WEP("WEP"), NONE("nopass") }

    /** Escapes the characters that are special in the WIFI: payload format. */
    private fun escapeWifi(value: String): String =
        buildString {
            for (ch in value) {
                if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') append('\\')
                append(ch)
            }
        }

    fun wifi(
        ssid: String,
        password: String = "",
        security: WifiSecurity = WifiSecurity.WPA,
        hidden: Boolean = false
    ): String {
        require(ssid.isNotBlank()) { "Wi-Fi name (SSID) is required." }
        return buildString {
            append("WIFI:T:").append(security.code).append(";S:").append(escapeWifi(ssid)).append(';')
            if (security != WifiSecurity.NONE) {
                append("P:").append(escapeWifi(password)).append(';')
            }
            if (hidden) append("H:true;")
            append(';')
        }
    }

    private val UPI_ID_REGEX = Regex("^[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9]{1,63}$")
    private val AMOUNT_REGEX = Regex("^\\d{1,9}(\\.\\d{1,2})?$")

    fun upi(
        payeeId: String,
        payeeName: String,
        amount: String? = null,
        note: String? = null
    ): String {
        require(UPI_ID_REGEX.matches(payeeId)) { "Invalid UPI ID." }
        require(payeeName.isNotBlank()) { "Payee name is required." }
        if (!amount.isNullOrBlank()) require(AMOUNT_REGEX.matches(amount)) { "Invalid amount." }
        return buildString {
            append("upi://pay?pa=").append(encode(payeeId))
            append("&pn=").append(encode(payeeName.trim()))
            if (!amount.isNullOrBlank()) append("&am=").append(amount)
            append("&cu=INR")
            if (!note.isNullOrBlank()) append("&tn=").append(encode(note.trim()))
        }
    }

    private fun escapeVCard(value: String): String =
        value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    fun vCard(
        fullName: String,
        phone: String? = null,
        email: String? = null,
        organization: String? = null,
        website: String? = null
    ): String {
        require(fullName.isNotBlank()) { "Name is required." }
        return buildString {
            append("BEGIN:VCARD\nVERSION:3.0\n")
            append("FN:").append(escapeVCard(fullName.trim())).append('\n')
            if (!organization.isNullOrBlank()) append("ORG:").append(escapeVCard(organization.trim())).append('\n')
            if (!phone.isNullOrBlank()) append("TEL:").append(phone.trim()).append('\n')
            if (!email.isNullOrBlank()) append("EMAIL:").append(email.trim()).append('\n')
            if (!website.isNullOrBlank()) append("URL:").append(website.trim()).append('\n')
            append("END:VCARD")
        }
    }

    fun sms(phone: String, message: String = ""): String {
        require(phone.isNotBlank()) { "Phone number is required." }
        return "SMSTO:${phone.trim()}:$message"
    }

    fun location(latitude: Double, longitude: Double): String {
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
        return "geo:$latitude,$longitude"
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
