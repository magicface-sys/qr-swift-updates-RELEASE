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
