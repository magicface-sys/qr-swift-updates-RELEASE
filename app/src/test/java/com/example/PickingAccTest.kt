package com.example

import com.example.domain.qr.PickingAcc
import com.example.domain.qr.PickingAccessory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PickingAccTest {
    @Test
    fun idsKeepPrefixAndHaveFourDigits() {
        val rnd = Random(3)
        repeat(500) {
            PickingAccessory.entries.forEach { acc ->
                val id = PickingAcc.newId(acc, rnd)
                assertTrue(id, PickingAcc.isValid(acc, id))
            }
        }
        assertTrue(PickingAcc.isValid(PickingAccessory.INSULATED_BAG, "GP25-IN-IBG-E6083"))
        assertTrue(PickingAcc.isValid(PickingAccessory.GEL_PAD, "PCM-BLU-SM-D5970"))
        assertTrue(PickingAcc.isValid(PickingAccessory.CONTAINER, "BNO1-PO01"))
        assertTrue(PickingAcc.isValid(PickingAccessory.CONTAINER, "BNO1-PO03"))
        assertTrue(PickingAcc.isValid(PickingAccessory.BASKET, "BKT-0000024676"))
    }

    @Test
    fun basketsAreConsecutiveAndTenDigits() {
        val b = PickingAcc.newBatch(PickingAccessory.BASKET, random = Random(9))
        b.forEach { assertEquals(14, it.length) }
        val nums = b.map { it.removePrefix("BKT-").toLong() }
        nums.zipWithNext().forEach { (x, y) -> assertEquals(x + 1, y) }
        assertEquals("BKT-0000024677", PickingAccessory.BASKET.format(24677))
    }

    @Test
    fun batchIsDistinct() {
        PickingAccessory.entries.forEach {
            val b = PickingAcc.newBatch(it)
            assertEquals(PickingAcc.BATCH_SIZE, b.toSet().size)
        }
    }
}
