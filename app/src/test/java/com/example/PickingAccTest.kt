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
    }

    @Test
    fun batchIsDistinct() {
        PickingAccessory.entries.forEach {
            val b = PickingAcc.newBatch(it)
            assertEquals(PickingAcc.BATCH_SIZE, b.toSet().size)
        }
    }
}
