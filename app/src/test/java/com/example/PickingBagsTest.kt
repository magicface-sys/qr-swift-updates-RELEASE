package com.example

import com.example.domain.qr.PickingBag
import com.example.domain.qr.PickingBags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PickingBagsTest {
    @Test
    fun sampleIdsMatchTheSpec() {
        assertEquals("CBS-654764456", PickingBag.SMALL.sampleId)
        assertEquals("CBM-654764456", PickingBag.MEDIUM.sampleId)
        assertEquals("CBL-654764456", PickingBag.LARGE.sampleId)
        PickingBag.entries.forEach { assertTrue(PickingBags.isValid(it, it.sampleId)) }
    }

    @Test
    fun refreshKeepsLettersAndAlwaysHasNineDigits() {
        val rnd = Random(7)
        repeat(2000) {
            PickingBag.entries.forEach { bag ->
                val id = PickingBags.newId(bag, rnd)
                assertTrue(id, PickingBags.isValid(bag, id))
                assertTrue(id.startsWith(bag.prefix + "-"))
                assertEquals(9, id.substringAfter('-').length)
            }
        }
    }

    @Test
    fun refreshChangesTheNumber() {
        val rnd = Random(1)
        var id = PickingBag.SMALL.sampleId
        repeat(100) {
            val next = PickingBags.refresh(PickingBag.SMALL, id, rnd)
            assertNotEquals(id, next)
            assertTrue(next.startsWith("CBS-"))
            id = next
        }
    }

    @Test
    fun rejectsWrongShapes() {
        assertTrue(!PickingBags.isValid(PickingBag.SMALL, "CBS-12345678"))
        assertTrue(!PickingBags.isValid(PickingBag.SMALL, "CBM-987456431"))
        assertTrue(!PickingBags.isValid(PickingBag.SMALL, "CBS-0123456789"))
        assertTrue(!PickingBags.isValid(PickingBag.SMALL, "CBS-087456431"))
    }
}
