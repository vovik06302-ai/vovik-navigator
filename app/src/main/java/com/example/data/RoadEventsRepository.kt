package com.example.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "RoadEventsRepo"

private val Context.roadEventsStore: DataStore<Preferences> by preferencesDataStore(
    name = "road_events_store"
)

class RoadEventsRepository(private val context: Context) {
    private val keyUserEvents = stringPreferencesKey("user_road_events_json")

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    val userEventsFlow: Flow<List<RoadEvent>> = context.roadEventsStore.data.map { prefs ->
        decodeEvents(prefs[keyUserEvents].orEmpty())
    }

    suspend fun addUserEvent(
        type: RoadEventType,
        position: LatLngPoint,
        speedLimitKmh: Int?,
        note: String,
    ): RoadEvent {
        val event = RoadEvent(
            id = "usr_${UUID.randomUUID()}",
            type = type,
            position = position,
            speedLimitKmh = if (type == RoadEventType.CAMERA) speedLimitKmh else null,
            note = note.trim(),
            isUserReported = true,
            createdAtMs = System.currentTimeMillis(),
        )
        context.roadEventsStore.edit { prefs ->
            val existing = decodeEvents(prefs[keyUserEvents].orEmpty()).toMutableList()
            existing.add(0, event)
            prefs[keyUserEvents] = encodeEvents(existing.take(100))
        }
        return event
    }

    suspend fun removeUserEvent(eventId: String) {
        context.roadEventsStore.edit { prefs ->
            val filtered = decodeEvents(prefs[keyUserEvents].orEmpty()).filterNot { it.id == eventId }
            prefs[keyUserEvents] = encodeEvents(filtered)
        }
    }

    suspend fun clearAllUserEvents() {
        context.roadEventsStore.edit { prefs ->
            prefs[keyUserEvents] = "[]"
        }
    }

    /**
     * Fetch real speed cameras (highway=speed_camera) from OpenStreetMap Overpass API
     * around the given route points. Zero API keys required.
     */
    suspend fun fetchOsmSpeedCameras(polyline: List<LatLngPoint>): List<RoadEvent> =
        withContext(Dispatchers.IO) {
            if (polyline.isEmpty()) return@withContext emptyList()
            val pad = 0.035
            val minLat = polyline.minOf { it.latitude } - pad
            val maxLat = polyline.maxOf { it.latitude } + pad
            val minLon = polyline.minOf { it.longitude } - pad
            val maxLon = polyline.maxOf { it.longitude } + pad

            val query = "[out:json][timeout:10];node[\"highway\"=\"speed_camera\"]($minLat,$minLon,$maxLat,$maxLon);out 40;"
            return@withContext try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://overpass-api.de/api/interpreter?data=$encoded"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "PutARNavigator/1.0 (Android)")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Overpass API returned ${response.code}")
                        return@withContext emptyList()
                    }
                    val root = JSONObject(response.body?.string().orEmpty())
                    val elements = root.optJSONArray("elements") ?: return@withContext emptyList()
                    val result = ArrayList<RoadEvent>(elements.length())
                    for (i in 0 until elements.length()) {
                        val el = elements.optJSONObject(i) ?: continue
                        val lat = el.optDouble("lat", Double.NaN)
                        val lon = el.optDouble("lon", Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) continue
                        val tags = el.optJSONObject("tags")
                        val maxSpeed = tags?.optString("maxspeed")
                            ?.takeWhile(Char::isDigit)
                            ?.toIntOrNull()
                            ?.takeIf { it in 20..150 }
                        val refName = tags?.optString("name").orEmpty()
                        result.add(
                            RoadEvent(
                                id = "osm_${el.optLong("id", i.toLong())}",
                                type = RoadEventType.CAMERA,
                                position = LatLngPoint(lat, lon),
                                speedLimitKmh = maxSpeed,
                                note = refName.ifBlank { "Камера контроля скорости (OSM)" },
                                isUserReported = false,
                                createdAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                    result
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load OSM speed cameras", e)
                emptyList()
            }
        }

    private fun encodeEvents(events: List<RoadEvent>): String {
        val arr = JSONArray()
        for (ev in events) {
            val obj = JSONObject().apply {
                put("id", ev.id)
                put("type", ev.type.name)
                put("lat", ev.position.latitude)
                put("lon", ev.position.longitude)
                if (ev.speedLimitKmh != null) put("speed", ev.speedLimitKmh)
                put("note", ev.note)
                put("createdAt", ev.createdAtMs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeEvents(raw: String): List<RoadEvent> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<RoadEvent>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = runCatching { RoadEventType.valueOf(obj.optString("type")) }
                    .getOrDefault(RoadEventType.DANGER)
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val speed = if (obj.has("speed")) obj.optInt("speed").takeIf { it in 10..180 } else null
                out.add(
                    RoadEvent(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        type = type,
                        position = LatLngPoint(lat, lon),
                        speedLimitKmh = speed,
                        note = obj.optString("note"),
                        isUserReported = true,
                        createdAtMs = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
