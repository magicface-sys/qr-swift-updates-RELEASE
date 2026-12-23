package com.example.domain.product.barcode

/** Retail barcode families this app can look up. */
enum class BarcodeSymbology(val label: String) {
    EAN_8("EAN-8"),
    EAN_13("EAN-13"),
    UPC_A("UPC-A"),
    UPC_E("UPC-E"),
    GTIN_14("GTIN-14")
}

/** Outcome of checking a scanned or typed barcode. A valid but unknown product is never "invalid". */
sealed interface BarcodeCheck {
    /**
     * @property digits the digits exactly as entered (leading zeros kept).
     * @property canonical the key used for lookups and storage: EAN-13 for EAN-13/UPC-A/UPC-E/zero-padded GTIN-14,
     * the EAN-8 itself, or a GTIN-14 that does not start with 0. Always a String so leading zeros survive.
     */
    data class Valid(
        val digits: String,
        val symbology: BarcodeSymbology,
        val canonical: String
    ) : BarcodeCheck

    data class Invalid(val reason: String) : BarcodeCheck
}

/** Pure Kotlin validation and normalisation of GS1 style retail barcodes. Never converts codes to numbers. */
object BarcodeValidator {

    /** Removes spaces and hyphens that people type or OCR adds. Does not touch leading zeros. */
    fun clean(raw: String): String = raw.filterNot { it == ' ' || it == '-' || it == '\u00A0' }

    /**
     * @param hint the symbology reported by the scanner, used only to tell an 8 digit UPC-E from an EAN-8.
     */
    fun check(raw: String, hint: BarcodeSymbology? = null): BarcodeCheck {
        val digits = clean(raw)
        if (digits.isEmpty()) return BarcodeCheck.Invalid("Enter or scan a barcode.")
        if (digits.any { it !in '0'..'9' }) {
            return BarcodeCheck.Invalid("A retail barcode contains digits only.")
        }
        return when (digits.length) {
            6 -> upcEFromSixDigits(digits)
            8 -> eightDigits(digits, hint)
            12 -> checked(digits, BarcodeSymbology.UPC_A) { "0$digits" }
            13 -> checked(digits, BarcodeSymbology.EAN_13) { digits }
            14 -> checked(digits, BarcodeSymbology.GTIN_14) { if (digits.startsWith("0")) digits.substring(1) else digits }
            else -> BarcodeCheck.Invalid(
                "Unsupported length (${digits.length} digits). Use 8 (EAN-8/UPC-E), 12 (UPC-A), 13 (EAN-13) or 14 (GTIN-14) digits."
            )
        }
    }

    private inline fun checked(
        digits: String,
        symbology: BarcodeSymbology,
        canonical: () -> String
    ): BarcodeCheck =
        if (hasValidCheckDigit(digits)) BarcodeCheck.Valid(digits, symbology, canonical())
        else BarcodeCheck.Invalid("Check digit does not match. Re-scan or re-type the barcode.")

    private fun eightDigits(digits: String, hint: BarcodeSymbology?): BarcodeCheck {
        val asEan8 = hasValidCheckDigit(digits)
        val upcA = expandUpcE(digits)
        val asUpcE = upcA != null && hasValidCheckDigit(upcA)
        return when {
            hint == BarcodeSymbology.UPC_E && asUpcE ->
                BarcodeCheck.Valid(digits, BarcodeSymbology.UPC_E, "0$upcA")
            asEan8 -> BarcodeCheck.Valid(digits, BarcodeSymbology.EAN_8, digits)
            asUpcE -> BarcodeCheck.Valid(digits, BarcodeSymbology.UPC_E, "0$upcA")
            else -> BarcodeCheck.Invalid("Check digit does not match. Re-scan or re-type the barcode.")
        }
    }

    /** A bare 6 digit UPC-E carries no number system or check digit, so it is read as number system 0. */
    private fun upcEFromSixDigits(six: String): BarcodeCheck {
        val body11 = expandBody("0", six)
        val upcA = body11 + checkDigit(body11)
        return BarcodeCheck.Valid(six, BarcodeSymbology.UPC_E, "0$upcA")
    }

    /** Expands an 8 digit UPC-E (number system, 6 digits, check digit) to its 12 digit UPC-A form. */
    fun expandUpcE(eight: String): String? {
        if (eight.length != 8 || eight.any { it !in '0'..'9' }) return null
        val numberSystem = eight.substring(0, 1)
        if (numberSystem != "0" && numberSystem != "1") return null
        val body11 = expandBody(numberSystem, eight.substring(1, 7))
        return body11 + eight.last()
    }

    private fun expandBody(numberSystem: String, six: String): String {
        val d = six
        val tail = d[5]
        val middle = when (tail) {
            '0', '1', '2' -> "${d[0]}${d[1]}$tail" + "0000" + "${d[2]}${d[3]}${d[4]}"
            '3' -> "${d[0]}${d[1]}${d[2]}" + "00000" + "${d[3]}${d[4]}"
            '4' -> "${d[0]}${d[1]}${d[2]}${d[3]}" + "00000" + "${d[4]}"
            else -> "${d[0]}${d[1]}${d[2]}${d[3]}${d[4]}" + "0000" + "$tail"
        }
        return numberSystem + middle
    }

    /** GS1 mod 10 check over the full code (last digit is the check digit). */
    fun hasValidCheckDigit(digits: String): Boolean {
        if (digits.length < 2 || digits.any { it !in '0'..'9' }) return false
        val body = digits.substring(0, digits.length - 1)
        return checkDigit(body) == digits.last() - '0'
    }

    /** Check digit for a body without its check digit: weights 3,1,3,... starting at the rightmost body digit. */
    fun checkDigit(body: String): Int {
        var sum = 0
        var weight = 3
        for (i in body.indices.reversed()) {
            sum += (body[i] - '0') * weight
            weight = if (weight == 3) 1 else 3
        }
        return (10 - sum % 10) % 10
    }
}

/** Drops repeated detections of the same barcode inside [windowMs]. The clock is passed in so it is easy to test. */
class ScanDeduplicator(private val windowMs: Long = 2_500L) {
    private var lastKey: String? = null
    private var lastAtMs: Long = Long.MIN_VALUE

    /** True when this detection should be processed; false when it repeats the previous one too quickly. */
    @Synchronized
    fun accept(canonical: String, nowMs: Long): Boolean {
        val repeat = canonical == lastKey && nowMs - lastAtMs in 0 until windowMs
        if (repeat) return false
        lastKey = canonical
        lastAtMs = nowMs
        return true
    }

    @Synchronized
    fun reset() {
        lastKey = null
        lastAtMs = Long.MIN_VALUE
    }
}
