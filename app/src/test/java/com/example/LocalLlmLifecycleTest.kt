package com.example

import com.example.domain.assistant.LocalLlm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LocalLlmLifecycleTest {

    @Test
    fun requestReleaseWhileInFlightDefersCloseUntilReleaseUse() {
        val creates = AtomicInteger(0)
        val closes = AtomicInteger(0)
        val closedIds = mutableListOf<Int>()

        val managed = LocalLlm.ManagedEngine(
            create = { creates.incrementAndGet() },
            close = { id ->
                closes.incrementAndGet()
                synchronized(closedIds) { closedIds.add(id) }
            }
        )

        val id1 = managed.acquire()
        assertEquals(1, id1)
        assertEquals(0, closes.get())

        // Calling requestRelease() from another thread (e.g. main-thread onCleared) must return
        // immediately without closing the active handle.
        val releaseFinished = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.execute {
                managed.requestRelease()
                releaseFinished.countDown()
            }
            assertTrue("requestRelease must not block on in-flight work", releaseFinished.await(1, TimeUnit.SECONDS))
            assertEquals("Engine must stay open while in flight", 0, closes.get())

            // Finishing the active call triggers the deferred close exactly once.
            managed.releaseUse()
            assertEquals(1, closes.get())
            assertEquals(listOf(1), closedIds)

            // Subsequent acquire creates a fresh engine cleanly.
            val id2 = managed.acquire()
            assertEquals(2, id2)
            managed.releaseUse()
            assertEquals(1, closes.get())

            // Releasing when idle closes immediately and idempotently.
            managed.requestRelease()
            managed.requestRelease()
            assertEquals(2, closes.get())
            assertEquals(listOf(1, 2), closedIds)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun acquireAfterDeferredReleaseCancelsPendingCloseOnSameInstance() {
        val closes = AtomicInteger(0)
        val managed = LocalLlm.ManagedEngine(
            create = { "engine" },
            close = { closes.incrementAndGet() }
        )

        managed.acquire()
        managed.requestRelease()
        // If another call acquires before the first completes, engine stays alive.
        managed.acquire()
        managed.releaseUse()
        assertEquals(0, closes.get())

        managed.releaseUse()
        assertEquals(0, closes.get())

        managed.requestRelease()
        assertEquals(1, closes.get())
        assertFalse(closes.get() > 1)
    }

    @Test
    fun requestReleaseOnUnusedEngineIsSafeNoOp() {
        val creates = AtomicInteger(0)
        val closes = AtomicInteger(0)
        val managed = LocalLlm.ManagedEngine(
            create = { creates.incrementAndGet() },
            close = { closes.incrementAndGet() }
        )

        managed.requestRelease()
        assertEquals(0, creates.get())
        assertEquals(0, closes.get())
    }
}
