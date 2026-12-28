package com.example.domain.qr

import kotlin.random.Random

/**
 * Picking accessories whose IDs are generated fresh on every refresh. The prefix never changes; only the
 * number after it does. The app shows only the QR codes, not the IDs.
 *
 *  - Container:     BNO1-PO01, BNO1-PO02 ...      (2 digits, 01-99)
 *  - Insulated bag: GP25-IN-IBG-E6083 ...         (4 digits)
 *  - Basket:        BKT-0000024676, BKT-0000024677 ...  (10 digits, zero padded, consecutive run)
 *  - Gel pad:       PCM-BLU-SM-D5970 ...          (4 digits)
 */
enum class PickingAccessory(val label: String, val prefix: String, val digits: Int, val consecutive: Boolean = false) {
    CONTAINER("Container", "BNO1-PO", 2),
    INSULATED_BAG("Insulated bag", "GP25-IN-IBG-E", 4),
    BASKET("Basket", "BKT-", 10, consecutive = true),
    GEL_PAD("Gel pad", "PCM-BLU-SM-D", 4);

    /** Smallest and largest number the generator uses. */
    val minNumber: Long get() = when (this) { CONTAINER -> 1L; BASKET -> 1L; else -> 1000L }
    val maxNumber: Long get() = when (this) { CONTAINER -> 99L; BASKET -> 99_999L; else -> 9999L }

    fun format(number: Long): String = prefix + number.toString().padStart(digits, '0')
}

object PickingAcc {
    const val BATCH_SIZE = 6

    fun newId(acc: PickingAccessory, random: Random = Random.Default): String =
        acc.format(random.nextLong(acc.minNumber, acc.maxNumber + 1))

    /** [count] distinct new IDs for [acc]; baskets come as a consecutive run like BKT-0000024676, BKT-0000024677. */
    fun newBatch(acc: PickingAccessory, count: Int = BATCH_SIZE, random: Random = Random.Default): List<String> {
        if (acc.consecutive) {
            val start = random.nextLong(acc.minNumber, acc.maxNumber - count + 2)
            return (0 until count).map { acc.format(start + it) }
        }
        val out = LinkedHashSet<String>()
        while (out.size < count) out.add(newId(acc, random))
        return out.toList()
    }

    fun isValid(acc: PickingAccessory, id: String): Boolean {
        if (!id.startsWith(acc.prefix) || id.length != acc.prefix.length + acc.digits) return false
        val num = id.substring(acc.prefix.length)
        return num.all { it.isDigit() } && num.toLong() in acc.minNumber..acc.maxNumber
    }
}
