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
 * Finds container IDs in free text (typed, pasted or read from a photo by OCR) and ignores everything else:
 * names, dates, times, phone/UID numbers and warehouse bin locations are never picked up.
 *
 * An ID is accepted only when it has the shape of a real container reference:
 *  - 4 or more hyphen-separated parts, starting with a letter, e.g. `GP25-GU-BC-E4758`,
 *    `TMP-2185598608-FMCG-A-093406-13`, `TMP-2185596900-FMCG-N C-093647-5` (a short part may contain one space);
 *  - or an ISO 6346 equipment number with a valid check digit, e.g. `CSQU3054383`.
 *
 * Wrapped IDs are rejoined: when the second line starts with a hyphen, or the first ends with one,
 *
 *     TMP-2185598608-FMCG-A
 *     -093406-13            ->  TMP-2185598608-FMCG-A-093406-13
 */
object ContainerIdParser {

    /** Well above the 500-ID working size; keeps memory and export time bounded. */
    const val MAX_IDS = 2000

    private const val MIN_SEGMENTS = 4
    private const val MAX_LENGTH = 48

    private val unicodeDashes = Regex("[\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D]")
    private val joinLeadingHyphenNextLine = Regex("(?<=[A-Za-z0-9])[ \\t]*\\r?\\n\\s*-(?=[A-Za-z0-9])")
    private val joinTrailingHyphen = Regex("(?<=[A-Za-z0-9]-)\\s*\\r?\\n\\s*(?=[A-Za-z0-9])")
    private val spaces = Regex("[ \\t\u00A0]+")

    // A part is letters/digits; a short part (1-2 chars) directly before a hyphen may follow one space ("N C-").
    private const val SEGMENT = "[A-Z0-9]+(?: [A-Z0-9]{1,2}(?=-))?"
    private val candidate = Regex("(?<![A-Z0-9-])$SEGMENT(?:-$SEGMENT)+(?![A-Z0-9])")
    private val isoCandidate = Regex("(?<![A-Z0-9])[A-Z]{3}[UJZR][0-9]{7}(?![A-Z0-9])")

    /** Warehouse bin/rack addresses such as Z-16-A-15, I-01-A-1, F-19-C-1: never containers. */
    private val binLocation = Regex("^[A-Z]-[0-9]{1,3}-[A-Z]-[0-9]{1,3}$")
    private val dateLike = Regex(
        "(?<![0-9])(?:[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}|[0-9]{1,2}-[0-9]{1,2}-[0-9]{2,4})(?![0-9])" +
            "|(?<![0-9])[0-9]{1,2}-(?:JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)[A-Z]*-[0-9]{2,4}"
    )

    /** A finished TMP reference ends in a long number part and a short counter, e.g. `...-115023-4`. */
    private val tmpComplete = Regex("^TMP-\\d{6,}-[A-Z0-9]+(?:-[A-Z0-9 ]+)*-\\d{4,}-\\d{1,3}$")
    private val tmpStart = Regex("^TMP-\\d{6,}-[A-Z0-9]", RegexOption.IGNORE_CASE)
    private val continuationLine = Regex("^-?[A-Z0-9]{1,8}(?:-[A-Z0-9]{1,8}){0,3}$", RegexOption.IGNORE_CASE)

    /**
     * Handheld screens wrap long TMP IDs in the middle of a part (`...-FMCG-N` / `C-115023-4`,
     * `...-SSL-M-2` / `15857-1`). The two lines are joined directly, with no space; only when that
     * does not give a finished ID is a hyphen put between them.
     */
    private fun joinWrappedTmpLines(text: String): String {
        val lines = text.lines()
        val out = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            val first = lines[i].trim()
            val next = lines.getOrNull(i + 1)?.trim().orEmpty()
            if (tmpStart.containsMatchIn(first) && !tmpComplete.matches(first.uppercase()) &&
                next.isNotEmpty() && continuationLine.matches(next) && next.any { it.isDigit() }
            ) {
                val direct = first + next
                val hyphened = first + "-" + next.removePrefix("-")
                val pick = when {
                    tmpComplete.matches(direct.uppercase()) -> direct
                    tmpComplete.matches(hyphened.uppercase()) -> hyphened
                    else -> null
                }
                if (pick != null) {
                    out.add(pick)
                    i += 2
                    continue
                }
            }
            out.add(lines[i])
            i++
        }
        return out.joinToString("\n")
    }

    /** Rejoins IDs that were split across lines. */
    fun joinWrappedLines(text: String): String {
        var out = joinWrappedTmpLines(text.replace(unicodeDashes, "-"))
        out = joinLeadingHyphenNextLine.replace(out, "-")
        out = joinTrailingHyphen.replace(out, "")
        return out
    }

    const val MAX_CUSTOM_PREFIXES = 30

    @Volatile
    private var customRegex: Regex? = null

    /** A usable prefix: upper case letters, digits and hyphens, 2 to 20 characters, e.g. BNO1-PO. Null if not. */
    fun normalizePrefix(raw: String): String? {
        val p = raw.uppercase().replace(unicodeDashes, "-").trim().trim('-')
        return p.takeIf { it.length in 2..20 && it.all { c -> c in 'A'..'Z' || c in '0'..'9' || c == '-' } && it.any(Char::isLetter) }
    }

    /**
     * IDs starting with one of the person's own prefixes are also container IDs (they may have fewer parts than
     * the built-in formats, for example BNO1-PO01). Empty list restores the built-in behaviour exactly.
     */
    fun setCustomPrefixes(prefixes: List<String>) {
        val clean = prefixes.mapNotNull(::normalizePrefix).distinct().sortedByDescending { it.length }
        customRegex = if (clean.isEmpty()) null else Regex(
            "(?<![A-Z0-9-])(?:" + clean.joinToString("|") { Regex.escape(it) } + ")[A-Z0-9-]*[0-9](?![A-Z0-9-])"
        )
    }

    private fun isCustomContainer(token: String): Boolean =
        token.length <= MAX_LENGTH && customRegex?.matches(token) == true &&
            !binLocation.matches(token) && !dateLike.containsMatchIn(token)

    fun parse(text: String, maxIds: Int = MAX_IDS): ContainerParseResult {
        val joined = spaces.replace(joinWrappedLines(text), " ").uppercase()
        val seen = LinkedHashSet<String>()
        val rejected = LinkedHashSet<String>()
        var duplicates = 0
        var truncated = false

        // (position, token) for both formats, kept in reading order.
        val found = ArrayList<Pair<Int, String>>()
        candidate.findAll(joined).forEach { found.add(it.range.first to it.value.trim()) }
        isoCandidate.findAll(joined).forEach { found.add(it.range.first to it.value) }
        customRegex?.findAll(joined)?.forEach { found.add(it.range.first to it.value) }
        found.sortBy { it.first }
        val ordered = found.distinct()

        for ((_, token) in ordered) {
            if (isContainerId(token) || isCustomContainer(token)) {
                if (seen.contains(token)) {
                    duplicates++
                } else if (seen.size >= maxIds) {
                    truncated = true
                } else {
                    seen.add(token)
                }
            } else if (isNearMiss(token)) {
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
        if (token.length > MAX_LENGTH) return false
        if (isCustomContainer(token)) return true
        if (isoCandidate.matches(token)) return hasValidIsoCheckDigit(token)
        if (!candidate.matches(token)) return false
        if (binLocation.matches(token) || dateLike.containsMatchIn(token)) return false
        val parts = token.split('-')
        if (parts.size < MIN_SEGMENTS) return false
        // Real references start with a letter (GP25, GM26, TMP); dates, phone numbers and UIDs start with digits.
        if (!parts.first().first().isLetter()) return false
        // Needs real reference-like content, not just words: a letters+digits part, or a long number part.
        return parts.any { part -> part.any { it.isLetter() } && part.any { it.isDigit() } } ||
            parts.any { part -> part.length >= 4 && part.all { it.isDigit() } }
    }

    /** Looks almost like an ID (so worth telling the user about) but failed a check, e.g. a bad ISO check digit. */
    private fun isNearMiss(token: String): Boolean {
        if (binLocation.matches(token) || dateLike.containsMatchIn(token)) return false
        if (isoCandidate.matches(token)) return true // wrong check digit: likely an OCR misread
        return false
    }

    /** True for a well-formed ISO 6346 number whose check digit matches. */
    fun hasValidIsoCheckDigit(id: String): Boolean {
        if (!isoCandidate.matches(id)) return false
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
