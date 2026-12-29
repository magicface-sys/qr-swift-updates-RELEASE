package com.example.domain.sku

/** The three detector tiles on the Smart Detectors screen, and the order the person arranged them in. */
object DetectorTiles {
    const val CONTAINER = "CONTAINER"
    const val SKU = "SKU"
    const val BIN = "BIN"

    val default: List<String> = listOf(CONTAINER, SKU, BIN)

    /** Reads a saved order ("SKU,BIN,CONTAINER"). Unknown or repeated entries are dropped; missing ones are added. */
    fun normalize(saved: String?): List<String> {
        val seen = LinkedHashSet<String>()
        saved.orEmpty().split(',').map { it.trim().uppercase() }.filter { it in default }.forEach(seen::add)
        default.forEach(seen::add)
        return seen.toList()
    }

    fun serialize(order: List<String>): String = normalize(order.joinToString(",")).joinToString(",")

    /** Moves the tile at [from] to [to] (clamped); the others keep their relative order. */
    fun move(order: List<String>, from: Int, to: Int): List<String> {
        if (from !in order.indices) return order
        val target = to.coerceIn(0, order.lastIndex)
        if (target == from) return order
        val m = order.toMutableList()
        m.add(target, m.removeAt(from))
        return m
    }
}


/**
 * Extra-accuracy setting of Smart Detectors: look for everything (the default) or only one kind of thing, so a
 * label with several codes on it is not mixed up.
 */
enum class DetectionFocus(val label: String, val detail: String) {
    ALL("All", "Container, SKU/EAN and bin"),
    CONTAINER("Container", "Only container IDs"),
    SKU("SKU/EAN", "Only SKU, barcode or product name"),
    BIN("BIN", "Only bin locations");

    /** Keeps only the kinds of candidates this focus asks for. */
    fun filter(c: com.example.domain.sku.ExtractedCandidates): com.example.domain.sku.ExtractedCandidates = when (this) {
        ALL -> c
        CONTAINER -> c.copy(numericCodes = emptyList(), binCodes = emptyList(), nameLines = emptyList())
        SKU -> c.copy(containerIds = emptyList(), binCodes = emptyList())
        BIN -> c.copy(containerIds = emptyList(), numericCodes = emptyList(), nameLines = emptyList())
    }

    /** What to tell the person when nothing of this kind was found. */
    val nothingFound: String get() = when (this) {
        ALL -> "No SKU, barcode, bin or product name found. Try a closer, sharper photo."
        CONTAINER -> "No container ID found. Try a closer, sharper photo, or switch the accuracy setting to All."
        SKU -> "No SKU, barcode or product name found. Try a closer, sharper photo, or switch the accuracy setting to All."
        BIN -> "No bin location found. Try a closer, sharper photo, or switch the accuracy setting to All."
    }
}
