package com.example.sensors

import android.annotation.SuppressLint
import android.content.Context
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
    fun locationUpdates(intervalMs: Long = 1500L): Flow<GpsReading> = callbackFlow {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(800L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(
                    GpsReading(
                        point = LatLngPoint(loc.latitude, loc.longitude),
                        speedKmh = (loc.speed * 3.6f).coerceAtLeast(0f),
                        bearingDeg = if (loc.hasBearing()) loc.bearing else 0f,
                        accuracyMeters = loc.accuracy,
                    )
                )
            }
        }

        try {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    trySend(
                        GpsReading(
                            point = LatLngPoint(loc.latitude, loc.longitude),
                            speedKmh = (loc.speed * 3.6f).coerceAtLeast(0f),
                            bearingDeg = if (loc.hasBearing()) loc.bearing else 0f,
                            accuracyMeters = loc.accuracy,
                        )
                    )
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
