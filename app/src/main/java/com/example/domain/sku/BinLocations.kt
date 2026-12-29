package com.example.domain.sku

/**
 * The warehouse bin map. A bin address is `AISLE_LETTER-AISLE_NUMBER-LEVEL-POSITION`, always written with a
 * two-digit aisle number, e.g. `F-01-A-1`. Every position runs 1 to 3.
 *
 * Which aisles and levels exist is a table (see [rules]), so a layout change is one line here.
 */
object BinLocations {

    /** Aisles [first]..[last] of one letter, with levels A up to [topLevel]. */
    data class Rule(val letter: Char, val first: Int, val last: Int, val topLevel: Char)

    /** The app's own warehouse layout. Used until the person edits it on the Smart Detectors screen. */
    val DEFAULT_RULES: List<Rule> = listOf(
        Rule('F', 1, 20, 'H'),
        Rule('G', 1, 38, 'H'),
        Rule('H', 1, 38, 'H'),
        Rule('I', 1, 38, 'H'),
        Rule('J', 1, 27, 'H'),
        Rule('K', 1, 27, 'J'),
        Rule('X', 9, 11, 'J'),
        Rule('X', 15, 24, 'H'),
        Rule('Y', 9, 16, 'H'),
    )

    @Volatile
    var rules: List<Rule> = DEFAULT_RULES
        private set

    const val MAX_RULES = 60
    const val MAX_AISLE = 200

    /** Uses the person's own layout; an empty list brings back the default. */
    fun setRules(list: List<Rule>) {
        rules = if (list.isEmpty()) DEFAULT_RULES else list.take(MAX_RULES)
    }

    /** One rule per line: `F 1-20 H` means letter F, aisles 1 to 20, levels A up to H. */
    fun encodeRules(list: List<Rule>): String = list.joinToString("\n") { "${it.letter} ${it.first}-${it.last} ${it.topLevel}" }

    /** Reads the text form. Returns null when any line is not understood, so nothing half-valid is saved. */
    fun decodeRules(text: String): List<Rule>? {
        val out = mutableListOf<Rule>()
        for (raw in text.lines()) {
            val line = raw.trim().uppercase()
            if (line.isEmpty()) continue
            val m = Regex("^([A-Z])\\s+([0-9]{1,3})\\s*-\\s*([0-9]{1,3})\\s+([A-Z])$").matchEntire(line) ?: return null
            val first = m.groupValues[2].toInt()
            val last = m.groupValues[3].toInt()
            val top = m.groupValues[4][0]
            if (first < 1 || last < first || last > MAX_AISLE) return null
            out += Rule(m.groupValues[1][0], first, last, top)
        }
        return if (out.size > MAX_RULES) null else out
    }

    const val POSITIONS = 3

    data class Bin(val letter: Char, val aisle: Int, val level: Char, val position: Int) {
        val code: String get() = "$letter-${aisle.toString().padStart(2, '0')}-$level-$position"
    }

    private val shape = Regex("^([A-Z])-([0-9]{1,3})-([A-Z])-([0-9]{1,3})$")
    private val spacedInText = Regex(
        "(?<![A-Z0-9-])([A-Z])\\s?-\\s?([0-9]{1,3})\\s?-\\s?([A-Z])\\s?-\\s?([0-9]{1,3})(?![A-Z0-9-])"
    )

    private fun ruleFor(letter: Char, aisle: Int): Rule? =
        rules.firstOrNull { it.letter == letter && aisle in it.first..it.last }

    fun isValid(bin: Bin): Boolean {
        val rule = ruleFor(bin.letter, bin.aisle) ?: return false
        return bin.level in 'A'..rule.topLevel && bin.position in 1..POSITIONS
    }

    /** True when the text is written like a bin (letter-number-letter-number), whether or not that bin exists. */
    fun looksLikeBin(text: String): Boolean = shape.matches(tidy(text))

    /** Reads a bin such as `f-1-a-2` or `F - 01 - A - 2`; null if it is not a real bin. */
    fun parse(text: String): Bin? {
        val m = shape.matchEntire(tidy(text)) ?: return null
        val bin = Bin(
            letter = m.groupValues[1][0],
            aisle = m.groupValues[2].toIntOrNull() ?: return null,
            level = m.groupValues[3][0],
            position = m.groupValues[4].toIntOrNull() ?: return null
        )
        return bin.takeIf(::isValid)
    }

    /** The canonical two-digit form (`F-01-A-1`), or null when the bin does not exist. */
    fun normalize(text: String): String? = parse(text)?.code

    /** Real bins found in free text (OCR), in reading order, without repeats. */
    fun findIn(text: String): List<String> {
        val found = LinkedHashSet<String>()
        spacedInText.findAll(text.uppercase()).forEach { m ->
            normalize("${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}-${m.groupValues[4]}")
                ?.let(found::add)
        }
        return found.toList()
    }

    fun all(): Sequence<Bin> = sequence {
        for (rule in rules) for (aisle in rule.first..rule.last) {
            for (level in 'A'..rule.topLevel) for (position in 1..POSITIONS) {
                yield(Bin(rule.letter, aisle, level, position))
            }
        }
    }

    val totalBins: Int get() = all().count()

    /** Bins whose code starts with what has been typed so far, for suggestions. */
    fun suggest(prefix: String, limit: Int = 8): List<String> {
        val p = prefix.uppercase().replace(Regex("\\s+"), "")
        if (p.isEmpty()) return emptyList()
        return all().map { it.code }.filter { it.startsWith(p) }.take(limit).toList()
    }

    /** A short human description of what exists, for hints and help text. */
    fun describe(): String {
        val layout = rules.joinToString("; ") { "${it.letter} ${it.first.toString().padStart(2, '0')}-${it.last.toString().padStart(2, '0')} (levels A-${it.topLevel})" }
        val example = all().firstOrNull()?.code ?: "F-01-A-1"
        return "$layout; positions 1-$POSITIONS. Example: $example."
    }

    private fun tidy(text: String): String =
        text.trim().uppercase().replace(Regex("\\s*-\\s*"), "-").replace(Regex("\\s+"), "")
}
