package com.example.data.assistant

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.assistantDataStore: DataStore<Preferences> by preferencesDataStore(name = "switz_assistant")

/** Remembers where the user left the floating assistant drop (as screen fractions 0..1). */
class AssistantPreferences(private val context: Context) {
    private object Keys {
        val X = floatPreferencesKey("orb_x")
        val Y = floatPreferencesKey("orb_y")
    }

    val orbPosition: Flow<Pair<Float, Float>> = context.assistantDataStore.data.map {
        (it[Keys.X] ?: DEFAULT_X).coerceIn(0f, 1f) to (it[Keys.Y] ?: DEFAULT_Y).coerceIn(0f, 1f)
    }

    suspend fun saveOrbPosition(x: Float, y: Float) {
        context.assistantDataStore.edit {
            it[Keys.X] = x.coerceIn(0f, 1f)
            it[Keys.Y] = y.coerceIn(0f, 1f)
        }
    }

    companion object {
        const val DEFAULT_X = 0.86f
        const val DEFAULT_Y = 0.62f
    }
}
