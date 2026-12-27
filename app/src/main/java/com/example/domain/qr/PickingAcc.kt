package com.example.domain.qr

import kotlin.random.Random

/**
 * Picking accessories whose IDs are generated fresh on every refresh. The letters never change; only the
 * four digits after the letter do (GP25-IN-IBG-E6083, PCM-BLU-SM-D5970). The app shows only the QR codes.
 */
enum class PickingAccessory(val label: String, val prefix: String) {
    CONTAINER("Container", "GP25-GU-BC-E"),
    INSULATED_BAG("Insulated bag", "GP25-IN-IBG-E"),
    GEL_PAD("Gel pad", "PCM-BLU-SM-D");
}

object PickingAcc {
    const val BATCH_SIZE = 6
    private val digits = 1000..9999

    fun newId(acc: PickingAccessory, random: Random = Random.Default): String =
        acc.prefix + random.nextInt(digits.first, digits.last + 1)

    /** [count] distinct new IDs for [acc]. */
    fun newBatch(acc: PickingAccessory, count: Int = BATCH_SIZE, random: Random = Random.Default): List<String> {
        val out = LinkedHashSet<String>()
        while (out.size < count) out.add(newId(acc, random))
        return out.toList()
    }

    fun isValid(acc: PickingAccessory, id: String): Boolean =
        id.startsWith(acc.prefix) && id.length == acc.prefix.length + 4 && id.takeLast(4).all { it.isDigit() } && id.takeLast(4)[0] != '0'
}
