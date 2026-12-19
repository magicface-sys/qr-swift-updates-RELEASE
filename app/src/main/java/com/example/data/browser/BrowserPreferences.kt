package com.example.data.browser

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.browser.BrowserEntry
import com.example.domain.browser.BrowserSettings
import com.example.domain.browser.SearchEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.browserDataStore: DataStore<Preferences> by preferencesDataStore(name = "switz_browser")

/** Browser settings, bookmarks and history. Everything stays on the device. */
class BrowserPreferences(private val context: Context) {

    private object Keys {
        val AD_BLOCK = booleanPreferencesKey("ad_block")
        val DESKTOP = booleanPreferencesKey("desktop_site")
        val ENGINE = stringPreferencesKey("search_engine")
        val BOOKMARKS = stringPreferencesKey("bookmarks_json")
        val HISTORY = stringPreferencesKey("history_json")
    }

    val settings: Flow<BrowserSettings> = context.browserDataStore.data.map { p ->
        BrowserSettings(
            adBlockEnabled = p[Keys.AD_BLOCK] ?: true,
            desktopSite = p[Keys.DESKTOP] ?: false,
            searchEngine = SearchEngine.fromNameOrDefault(p[Keys.ENGINE])
        )
    }

    val bookmarks: Flow<List<BrowserEntry>> = context.browserDataStore.data.map { decode(it[Keys.BOOKMARKS]) }
    val history: Flow<List<BrowserEntry>> = context.browserDataStore.data.map { decode(it[Keys.HISTORY]) }

    suspend fun saveSettings(settings: BrowserSettings) {
        context.browserDataStore.edit {
            it[Keys.AD_BLOCK] = settings.adBlockEnabled
            it[Keys.DESKTOP] = settings.desktopSite
            it[Keys.ENGINE] = settings.searchEngine.name
        }
    }

    /** Adds the bookmark, or removes it when it already exists. Returns true if now bookmarked. */
    suspend fun toggleBookmark(entry: BrowserEntry): Boolean {
        var added = false
        context.browserDataStore.edit { p ->
            val list = decode(p[Keys.BOOKMARKS]).toMutableList()
            val existing = list.indexOfFirst { it.url == entry.url }
            if (existing >= 0) list.removeAt(existing) else { list.add(0, entry); added = true }
            p[Keys.BOOKMARKS] = encode(list.take(MAX_BOOKMARKS))
        }
        return added
    }

    suspend fun addHistory(entry: BrowserEntry) {
        context.browserDataStore.edit { p ->
            val list = decode(p[Keys.HISTORY]).filterNot { it.url == entry.url }.toMutableList()
            list.add(0, entry)
            p[Keys.HISTORY] = encode(list.take(MAX_HISTORY))
        }
    }

    suspend fun removeHistory(url: String) {
        context.browserDataStore.edit { p ->
            p[Keys.HISTORY] = encode(decode(p[Keys.HISTORY]).filterNot { it.url == url })
        }
    }

    suspend fun clearHistory() {
        context.browserDataStore.edit { it.remove(Keys.HISTORY) }
    }

    private fun encode(list: List<BrowserEntry>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("u", it.url).put("t", it.title).put("d", it.time))
        }
    }.toString()

    private fun decode(raw: String?): List<BrowserEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("u")
                if (url.isBlank()) null else BrowserEntry(url, o.optString("t"), o.optLong("d"))
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val MAX_HISTORY = 200
        const val MAX_BOOKMARKS = 200
    }
}
