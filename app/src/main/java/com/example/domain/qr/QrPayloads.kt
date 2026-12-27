package com.example.domain.qr

import java.net.URLEncoder

/** The ready-made QR types on the Create QR screen: Wi-Fi, UPI, contact, SMS, location, email. */
sealed interface PayloadResult {
    data class Ok(val text: String) : PayloadResult
    data class Error(val message: String) : PayloadResult
}

object QrPayloads {

    private fun ok(t: String) = PayloadResult.Ok(t)
    private fun err(m: String) = PayloadResult.Error(m)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Wi-Fi join code. [security] is WPA, WEP or NONE. */
    fun wifi(ssid: String, password: String, security: String = "WPA", hidden: Boolean = false): PayloadResult {
        if (ssid.isBlank()) return err("Enter the network name.")
        val sec = security.uppercase()
        if (sec !in listOf("WPA", "WEP", "NONE")) return err("Security must be WPA, WEP or none.")
        if (sec != "NONE" && password.isEmpty()) return err("Enter the Wi-Fi password, or choose no password.")
        fun esc(v: String) = v.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")
        val t = if (sec == "NONE") "nopass" else sec
        val p = if (sec == "NONE") "" else "P:${esc(password)};"
        return ok("WIFI:T:$t;S:${esc(ssid.trim())};$p${if (hidden) "H:true;" else ""};")
    }

    private val vpa = Regex("^[A-Za-z0-9._-]{2,64}@[A-Za-z][A-Za-z0-9]{1,31}$")

    /** UPI payment request (upi://pay). Amount is optional; when given it must be a positive rupee amount. */
    fun upi(vpaId: String, payeeName: String, amount: String = "", note: String = ""): PayloadResult {
        val id = vpaId.trim()
        if (!vpa.matches(id)) return err("UPI ID looks like name@bank.")
        if (payeeName.isBlank()) return err("Enter the payee name.")
        val sb = StringBuilder("upi://pay?pa=").append(enc(id)).append("&pn=").append(enc(payeeName.trim()))
        val a = amount.trim()
        if (a.isNotEmpty()) {
            val v = a.toBigDecimalOrNull() ?: return err("Amount must be a number.")
            if (v.signum() <= 0 || v.scale() > 2 || v > "1000000".toBigDecimal()) return err("Amount must be above 0, with at most 2 decimals.")
            sb.append("&am=").append(v.toPlainString())
        }
        sb.append("&cu=INR")
        if (note.isNotBlank()) sb.append("&tn=").append(enc(note.trim().take(50)))
        return ok(sb.toString())
    }

    private fun vEsc(v: String) = v.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    /** Contact card (vCard 3.0). */
    fun contact(name: String, phone: String, email: String = "", organization: String = ""): PayloadResult {
        if (name.isBlank()) return err("Enter the name.")
        if (phone.isBlank() && email.isBlank()) return err("Enter a phone number or an email.")
        if (phone.isNotBlank() && phone.count { it.isDigit() } < 5) return err("That phone number is too short.")
        if (email.isNotBlank() && !emailRegex.matches(email.trim())) return err("That email does not look right.")
        val sb = StringBuilder("BEGIN:VCARD\nVERSION:3.0\nFN:${vEsc(name.trim())}\nN:${vEsc(name.trim())};;;;\n")
        if (phone.isNotBlank()) sb.append("TEL:${phone.trim().filter { it.isDigit() || it == '+' }}\n")
        if (email.isNotBlank()) sb.append("EMAIL:${email.trim()}\n")
        if (organization.isNotBlank()) sb.append("ORG:${vEsc(organization.trim())}\n")
        return ok(sb.append("END:VCARD").toString())
    }

    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

    fun sms(number: String, message: String = ""): PayloadResult {
        val n = number.trim().filter { it.isDigit() || it == '+' }
        if (n.count { it.isDigit() } < 5) return err("Enter the phone number.")
        return ok("SMSTO:$n:${message.trim()}")
    }

    fun location(latitude: String, longitude: String): PayloadResult {
        val lat = latitude.trim().toDoubleOrNull() ?: return err("Latitude must be a number.")
        val lng = longitude.trim().toDoubleOrNull() ?: return err("Longitude must be a number.")
        if (lat !in -90.0..90.0) return err("Latitude is between -90 and 90.")
        if (lng !in -180.0..180.0) return err("Longitude is between -180 and 180.")
        return ok("geo:${latitude.trim()},${longitude.trim()}")
    }

    fun email(to: String, subject: String = "", body: String = ""): PayloadResult {
        if (!emailRegex.matches(to.trim())) return err("Enter a valid email address.")
        val q = buildList {
            if (subject.isNotBlank()) add("subject=${enc(subject.trim())}")
            if (body.isNotBlank()) add("body=${enc(body.trim())}")
        }
        return ok("mailto:${to.trim()}" + if (q.isEmpty()) "" else "?" + q.joinToString("&"))
    }
}
