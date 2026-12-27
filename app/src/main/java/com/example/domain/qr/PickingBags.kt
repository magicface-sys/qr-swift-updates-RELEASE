package com.example.domain.qr

import kotlin.random.Random

/**
 * Picking bag IDs: a fixed prefix, a dash and exactly nine digits (CBM-987456431). The letters never change;
 * only the number does, each time the ID is refreshed.
 */
enum class PickingBag(val label: String, val prefix: String, val sampleNumber: String) {
    SMALL("Small", "CBM", "987456431"),
    MEDIUM("Medium", "CBS", "982568415"),
    LARGE("Large", "CBS", "845678523");

    val sampleId: String get() = "$prefix-$sampleNumber"
}

object PickingBags {
    private val shape = Regex("^[A-Z]{3}-[1-9][0-9]{8}$")

    /** A fresh ID for [bag]: same letters, nine random digits (never starting with 0, so it is always 9 long). */
    fun newId(bag: PickingBag, random: Random = Random.Default): String =
        "${bag.prefix}-${random.nextInt(100_000_000, 1_000_000_000)}"

    /** A fresh ID that differs from [current]. */
    fun refresh(bag: PickingBag, current: String, random: Random = Random.Default): String {
        var next = newId(bag, random)
        while (next == current) next = newId(bag, random)
        return next
    }

    fun isValid(bag: PickingBag, id: String): Boolean = shape.matches(id) && id.startsWith(bag.prefix + "-")
}
