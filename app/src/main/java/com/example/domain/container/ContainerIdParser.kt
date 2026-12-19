package com.example.domain.container

data class ContainerParseResult(
    /** Clean, de-duplicated container IDs in the order they were found. */
    val ids: List<String>,
    /** Tokens that looked like IDs (contain digits) but did not match a container format. */
    val rejected: List<String>,
    val duplicateCount: Int,
    /** True when more IDs were found than [ContainerIdParser.MAX_IDS]; the extras were dropped. */
    val truncated: Boolean
)

/**
 * Finds container IDs in free text (typed, pasted or read from a photo by OCR).
 *
 * Supported formats:
 *  - Hyphenated references such as `GP25-GU-BC-E4758` or `TMP-2185598608-FMCG-A-093406-13`.
 *  - ISO 6346 equipment numbers such as `MSKU1234565` (4 letters + 7 digits).
 *
 * Wrapped IDs are rejoined into a single line. An ID that was broken across two lines is
 * written back together when the second line starts with a hyphen, or the first ends with one:
 *
 *     TMP-2185598608-FMCG-A
 *     -093406-13            ->  TMP-2185598608-FMCG-A-093406-13
 */
object ContainerIdParser {

    /** Well above the 500-ID working size; keeps memory and export time bounded. */
    const val MAX_IDS = 2000

    private const val MIN_LENGTH = 5
    private const val MIN_HYPHENATED_LENGTH = 8
    private const val MAX_LENGTH = 40

    private val unicodeDashes = Regex("[\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D]")
    private val joinSameLine = Regex("(?<=[A-Za-z0-9])[ \\t]*-[ \\t]*(?=[A-Za-z0-9])")
    private val joinLeadingHyphenNextLine = Regex("(?<=[A-Za-z0-9])[ \\t]*\\r?\\n\\s*-(?=[A-Za-z0-9])")
    private val joinTrailingHyphen = Regex("(?<=[A-Za-z0-9]-)\\s*\\r?\\n\\s*(?=[A-Za-z0-9])")
    private val separators = Regex("[\\s,;|]+")
    private val edgeJunk = Regex("^[^A-Za-z0-9]+|[^A-Za-z0-9]+$")
    private val hyphenated = Regex("^[A-Z0-9]+(?:-[A-Z0-9]+)+$")
    /** Warehouse bin/rack addresses such as Z-16-A-15, I-01-A-1, F-19-C-1: never containers. */
    private val binLocation = Regex("^[A-Z]-[0-9]{1,3}-[A-Z]-[0-9]{1,3}$")
    private val iso6346 = Regex("^[A-Z]{3}[UJZR][0-9]{7}$")

    /** Rejoins IDs that were split across lines or spaced out around hyphens. */
    fun joinWrappedLines(text: String): String {
        var out = text.replace(unicodeDashes, "-")
        out = joinLeadingHyphenNextLine.replace(out, "-")
        out = joinTrailingHyphen.replace(out, "")
        out = joinSameLine.replace(out, "-")
        return out
    }

    fun parse(text: String, maxIds: Int = MAX_IDS): ContainerParseResult {
        val joined = joinWrappedLines(text)
        val seen = LinkedHashSet<String>()
        val rejected = LinkedHashSet<String>()
        var duplicates = 0
        var truncated = false

        for (raw in joined.split(separators)) {
            val token = raw.replace(edgeJunk, "").uppercase().replace(Regex("-{2,}"), "-")
            if (token.length < MIN_LENGTH || token.none { it.isDigit() }) continue
            if (isContainerId(token)) {
                if (seen.contains(token)) {
                    duplicates++
                } else if (seen.size >= maxIds) {
                    truncated = true
                } else {
                    seen.add(token)
                }
            } else if (token.all { it.isLetterOrDigit() || it == '-' } && token.length >= 10 &&
                (token.contains('-') || token.any { it.isLetter() })
            ) {
                rejected.add(token)
            }
        }
        return ContainerParseResult(
            ids = seen.toList(),
            rejected = rejected.take(50),
            duplicateCount = duplicates,
            truncated = truncated
        )
    }

    fun isContainerId(token: String): Boolean {
        if (token.length !in MIN_LENGTH..MAX_LENGTH) return false
        if (iso6346.matches(token)) return true
        if (!hyphenated.matches(token) || binLocation.matches(token)) return false
        // Rack/bin labels such as "Z-16-A-15" are made only of tiny segments; real IDs have at least one longer part.
        return token.length >= MIN_HYPHENATED_LENGTH && token.split('-').any { it.length >= 3 }
    }

    /** True for a well-formed ISO 6346 number whose check digit matches. */
    fun hasValidIsoCheckDigit(id: String): Boolean {
        if (!iso6346.matches(id)) return false
        var sum = 0L
        for (i in 0 until 10) {
            val c = id[i]
            val value = if (c.isDigit()) c - '0' else letterValue(c)
            sum += value.toLong() shl i
        }
        val check = ((sum % 11) % 10).toInt()
        return check == id[10] - '0'
    }

    /** A=10, B=12, C=13 ... (multiples of 11 are skipped) per ISO 6346. */
    private fun letterValue(c: Char): Int {
        var value = 10
        for (letter in 'A'..c) {
            if (value % 11 == 0) value++
            if (letter == c) return value
            value++
        }
        return value
    }
}

/** WCAG-style contrast helper so users are warned about QR colours that will not scan. */
object QrContrast {
    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    fun luminance(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Scanners need a dark module on a lighter background with solid contrast. */
    fun isScannable(foreground: Int, background: Int): Boolean =
        ratio(foreground, background) >= 4.0 && luminance(foreground) < luminance(background)
}
