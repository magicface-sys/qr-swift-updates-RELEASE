package com.example.data.sku

import android.content.Context
import android.util.Log
import com.example.domain.sku.SkuSeedParser
import kotlinx.coroutines.CancellationException

/**
 * Loads the bundled SKU list (`assets/sku_seed.txt`) into the database. Safe to run on every start: rows that
 * already exist, including ones the user edited, are left alone, and nothing runs once every seed row is present.
 */
class SkuSeedLoader(
    private val store: SkuStore,
    private val readSeedText: () -> String,
    private val now: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context, store: SkuStore) : this(
        store = store,
        readSeedText = { context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() } }
    )

    /** Returns how many rows were added. Never throws: a broken seed must not stop the app from starting. */
    suspend fun ensureSeeded(): Int = try {
        val parsed = SkuSeedParser.parse(readSeedText(), now())
        if (parsed.rejectedLines.isNotEmpty()) {
            warn("Ignored ${parsed.rejectedLines.size} unreadable seed lines", null)
        }
        if (store.countBySource(SkuSource.SEED) >= parsed.items.size) {
            0
        } else {
            val before = store.countBySource(SkuSource.SEED)
            store.insertSeed(parsed.items)
            store.countBySource(SkuSource.SEED) - before
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn("SKU seed could not be loaded", e)
        0
    }

    // Logging must never be the reason the seed fails (it is unavailable in plain JVM tests).
    private fun warn(message: String, error: Throwable?) {
        runCatching { if (error != null) Log.w(TAG, message, error) else Log.w(TAG, message) }
    }

    companion object {
        const val ASSET_NAME = "sku_seed.txt"
        private const val TAG = "SkuSeedLoader"
    }
}
