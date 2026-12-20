package com.example.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.example.data.LatLngPoint
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class GpsReading(
    val point: LatLngPoint,
    val speedKmh: Float,
    val bearingDeg: Float,
    val accuracyMeters: Float,
)

class LocationTracker(context: Context) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    fun locationUpdates(intervalMs: Long = 1200L): Flow<GpsReading> = callbackFlow {
        var previousLocation: Location? = null

        fun toReading(loc: Location): GpsReading {
            val prev = previousLocation
            val computedSpeedMps: Float = when {
                loc.hasSpeed() && loc.speed >= 0f -> loc.speed
                prev != null -> {
                    val dtSec = (loc.time - prev.time) / 1000f
                    if (dtSec in 0.4f..15f) {
                        val distM = prev.distanceTo(loc)
                        if (distM > loc.accuracy.coerceAtMost(12f) * 0.6f) {
                            (distM / dtSec).coerceIn(0f, 70f)
                        } else {
                            0f
                        }
                    } else {
                        0f
                    }
                }
                else -> 0f
            }
            val rawSpeedKmh = computedSpeedMps * 3.6f
            val speedKmh = if (rawSpeedKmh < 1.5f) 0f else rawSpeedKmh.coerceAtMost(240f)

            val bearing = when {
                loc.hasBearing() && loc.bearing != 0f -> loc.bearing
                prev != null && prev.distanceTo(loc) > 3f -> (prev.bearingTo(loc) + 360f) % 360f
                else -> 0f
            }

            previousLocation = loc
            return GpsReading(
                point = LatLngPoint(loc.latitude, loc.longitude),
                speedKmh = speedKmh,
                bearingDeg = bearing,
                accuracyMeters = loc.accuracy,
            )
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(600L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(toReading(loc))
            }
        }

        try {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    trySend(toReading(loc))
                }
            }
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            close(e)
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}
