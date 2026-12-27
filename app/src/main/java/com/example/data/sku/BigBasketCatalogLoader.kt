package com.example.data.sku

import android.content.Context
import android.util.Log
import com.example.domain.sku.BigBasketCatalogParser
import kotlinx.coroutines.CancellationException

/**
 * Puts the bundled BigBasket catalogue into the SKU table. Rows already there (the 100 seed SKUs, or anything the
 * person edited) are never overwritten. [isLoaded]/[markLoaded] keep it from re-reading the file on every start.
 */
class BigBasketCatalogLoader(
    private val store: SkuStore,
    private val readText: () -> String,
    private val isLoaded: suspend () -> Boolean,
    private val markLoaded: suspend () -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context, store: SkuStore, isLoaded: suspend () -> Boolean, markLoaded: suspend () -> Unit) : this(
        store = store,
        readText = { context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() } },
        isLoaded = isLoaded,
        markLoaded = markLoaded
    )

    /** Returns how many products were added. Never throws: a broken file must not stop the app from starting. */
    suspend fun ensureLoaded(): Int = try {
        if (isLoaded()) {
            0
        } else {
            val parsed = BigBasketCatalogParser.parse(readText(), now())
            if (parsed.rejectedLines.isNotEmpty()) warn("Ignored ${parsed.rejectedLines.size} unreadable catalogue lines")
            val before = store.countBySource(SkuSource.CATALOG)
            store.insertSeed(parsed.items)
            val added = store.countBySource(SkuSource.CATALOG) - before
            if (parsed.items.isNotEmpty()) markLoaded()
            added
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn("BigBasket catalogue could not be loaded")
        0
    }

    private fun warn(message: String) {
        runCatching { Log.w(TAG, message) }
    }

    companion object {
        const val ASSET_NAME = "bigbasket_catalog.tsv"
        private const val TAG = "BigBasketCatalog"
    }
}
