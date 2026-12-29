package com.example

import com.example.domain.qr.BagType
import com.example.domain.qr.PickingAcc
import com.example.domain.qr.PickingAccessory
import com.example.domain.qr.PickingConfig
import com.example.domain.qr.PickingGen
import com.example.domain.qr.PickingGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PickingConfigTest {
    @Test
    fun defaultsMatchWhatTheAppAlwaysShowed() {
        val d = PickingConfig.DEFAULT
        assertEquals(listOf("Small", "Medium", "Large"), d.bags.map { it.label })
        assertEquals("CBS-654764456", PickingGen.bagSample(d.bags[0]))
        assertEquals(listOf("Container", "Insulated bag", "Basket", "Gel pad"), d.groups.map { it.label })
        // Same shapes as the original generators.
        val rnd = Random(5)
        repeat(200) {
            PickingAccessory.entries.forEach { acc ->
                val group = d.groups.first { it.label == acc.label }
                PickingGen.batch(group, random = rnd).forEach { assertTrue(it, PickingAcc.isValid(acc, it)) }
            }
        }
    }

    @Test
    fun jsonRoundTripAndBadTextFallsBack() {
        val c = PickingConfig.DEFAULT.copy(bagsLabel = "Slots")
        assertEquals(c, PickingConfig.fromJson(c.toJson()))
        assertEquals(PickingConfig.DEFAULT, PickingConfig.fromJson(null))
        assertEquals(PickingConfig.DEFAULT, PickingConfig.fromJson("not json"))
    }

    @Test
    fun catalogueReplacesGeneratedIds() {
        val g = PickingGroup("x", "Tote", "TOTE-", 3, 1, 999, catalogue = listOf("TOTE-1", "TOTE-2"))
        assertEquals(listOf("TOTE-1", "TOTE-2"), PickingGen.batch(g))
    }

    @Test
    fun consecutiveRunAndRange() {
        val g = PickingConfig.DEFAULT.groups.first { it.label == "Basket" }
        repeat(100) {
            val nums = PickingGen.batch(g, random = Random(it)).map { id -> id.removePrefix("BKT-").toLong() }
            assertEquals(nums.map { n -> n - nums.first() }, (0L..5L).toList())
        }
        val small = PickingGroup("s", "S", "S-", 2, 5, 6)
        assertEquals(2, PickingGen.batch(small).size)
    }

    @Test
    fun sanitizeClampsAndDrops() {
        assertNull(PickingConfig.cleanBag(BagType("", "CBS", 9)))
        assertNull(PickingConfig.cleanBag(BagType("A", "bad prefix!", 9)))
        assertEquals("ABC", PickingConfig.cleanBag(BagType(" A ", "abc", 99))!!.prefix)
        assertEquals(12, PickingConfig.cleanBag(BagType("A", "abc", 99))!!.digits)
        val g = PickingConfig.cleanGroup(PickingGroup("", "G", "bkt-", 2, 50, 5000, catalogue = listOf(" a ", "A", "")))!!
        assertEquals("BKT-", g.prefix)
        assertEquals(99, g.to)
        assertEquals(50, g.from)
        assertEquals(listOf("A"), g.catalogue)
        assertTrue(g.id.isNotBlank())
    }

    @Test
    fun bagIdsNeverStartWithZeroAndChangeOnRefresh() {
        val b = BagType("Small", "CBS", 9)
        val rnd = Random(1)
        repeat(300) {
            val id = PickingGen.bagId(b, rnd)
            assertTrue(id, Regex("CBS-[1-9]\\d{8}").matches(id))
        }
        assertTrue(PickingGen.bagRefresh(b, "CBS-654764456", rnd) != "CBS-654764456")
    }
}
