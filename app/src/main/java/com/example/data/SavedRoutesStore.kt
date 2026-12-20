package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.savedRoutesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "saved_routes_store"
)

data class SavedDestination(
    val id: String,
    val query: String,
    val displayName: String,
    val point: LatLngPoint,
    val savedAtMs: Long,
)

/**
 * Persists ONLY destinations/routes explicitly entered by the user.
 * No hardcoded or built-in sample routes are ever seeded.
 */
class SavedRoutesStore(private val context: Context) {
    private val keyJson = stringPreferencesKey("saved_destinations_json")

    val savedDestinationsFlow: Flow<List<SavedDestination>> =
        context.savedRoutesDataStore.data.map { prefs ->
            decodeList(prefs[keyJson].orEmpty())
        }

    suspend fun saveDestination(
        query: String,
        displayName: String,
        point: LatLngPoint,
    ): SavedDestination {
        val cleanName = displayName.trim().ifBlank { query.trim() }
        val item = SavedDestination(
            id = "dst_${System.currentTimeMillis()}",
            query = query.trim(),
            displayName = cleanName,
            point = point,
            savedAtMs = System.currentTimeMillis(),
        )
        context.savedRoutesDataStore.edit { prefs ->
            val existing = decodeList(prefs[keyJson].orEmpty())
                .filterNot {
                    it.displayName.equals(cleanName, ignoreCase = true) ||
                        it.query.equals(query.trim(), ignoreCase = true)
                }
            val updated = (listOf(item) + existing).take(25)
            prefs[keyJson] = encodeList(updated)
        }
        return item
    }

    suspend fun removeDestination(id: String) {
        context.savedRoutesDataStore.edit { prefs ->
            val updated = decodeList(prefs[keyJson].orEmpty()).filterNot { it.id == id }
            prefs[keyJson] = encodeList(updated)
        }
    }

    suspend fun clearAll() {
        context.savedRoutesDataStore.edit { prefs ->
            prefs[keyJson] = "[]"
        }
    }

    private fun encodeList(list: List<SavedDestination>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("query", item.query)
                    put("displayName", item.displayName)
                    put("lat", item.point.latitude)
                    put("lon", item.point.longitude)
                    put("savedAtMs", item.savedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeList(raw: String): List<SavedDestination> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        SavedDestination(
                            id = obj.optString("id"),
                            query = obj.optString("query"),
                            displayName = obj.optString("displayName"),
                            point = LatLngPoint(obj.optDouble("lat"), obj.optDouble("lon")),
                            savedAtMs = obj.optLong("savedAtMs"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
