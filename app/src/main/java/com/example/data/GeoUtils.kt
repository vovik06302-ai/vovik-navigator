package com.example.data

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(a: LatLngPoint, b: LatLngPoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h).coerceIn(0.0, 1.0))
    }

    fun bearingDegrees(from: LatLngPoint, to: LatLngPoint): Float {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    fun offsetPoint(origin: LatLngPoint, bearingDeg: Double, distanceMeters: Double): LatLngPoint {
        val angDist = distanceMeters / EARTH_RADIUS_METERS
        val brng = Math.toRadians(bearingDeg)
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)

        val lat2 = asin(
            (sin(lat1) * cos(angDist) + cos(lat1) * sin(angDist) * cos(brng)).coerceIn(-1.0, 1.0)
        )
        val lon2 = lon1 + atan2(
            sin(brng) * sin(angDist) * cos(lat1),
            cos(angDist) - sin(lat1) * sin(lat2)
        )
        return LatLngPoint(Math.toDegrees(lat2), Math.toDegrees(lon2))
    }

    fun interpolate(a: LatLngPoint, b: LatLngPoint, fraction: Double): LatLngPoint {
        val t = fraction.coerceIn(0.0, 1.0)
        return LatLngPoint(
            latitude = a.latitude + (b.latitude - a.latitude) * t,
            longitude = a.longitude + (b.longitude - a.longitude) * t,
        )
    }

    fun cumulativeDistances(polyline: List<LatLngPoint>): DoubleArray {
        val dists = DoubleArray(polyline.size)
        for (i in 1 until polyline.size) {
            dists[i] = dists[i - 1] + distanceMeters(polyline[i - 1], polyline[i])
        }
        return dists
    }

    data class SampledPosition(
        val point: LatLngPoint,
        val bearingDeg: Float,
        val segmentIndex: Int,
    )

    fun sampleAtDistance(
        polyline: List<LatLngPoint>,
        cumDist: DoubleArray,
        targetMeters: Double,
    ): SampledPosition {
        if (polyline.isEmpty()) {
            return SampledPosition(LatLngPoint(55.7558, 37.6173), 0f, 0)
        }
        if (polyline.size == 1) {
            return SampledPosition(polyline.first(), 0f, 0)
        }
        val total = cumDist.last()
        val clamped = targetMeters.coerceIn(0.0, total)
        for (i in 1 until polyline.size) {
            if (cumDist[i] >= clamped || i == polyline.lastIndex) {
                val segLen = (cumDist[i] - cumDist[i - 1]).coerceAtLeast(0.001)
                val frac = ((clamped - cumDist[i - 1]) / segLen).coerceIn(0.0, 1.0)
                val p = interpolate(polyline[i - 1], polyline[i], frac)
                val bearing = bearingDegrees(polyline[i - 1], polyline[i])
                return SampledPosition(p, bearing, i - 1)
            }
        }
        return SampledPosition(polyline.last(), 0f, polyline.lastIndex - 1)
    }

    fun normalizeAngleDelta(targetDeg: Float, currentDeg: Float): Float {
        var delta = (targetDeg - currentDeg + 540f) % 360f - 180f
        if (delta < -180f) delta += 360f
        return delta
    }

    fun formatDistanceRu(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return when {
            m >= 1000.0 -> String.format("%.1f км", m / 1000.0).replace('.', ',')
            m >= 100.0 -> "${(m / 10.0).toInt() * 10} м"
            else -> "${m.toInt()} м"
        }
    }

    fun densifyPolyline(points: List<LatLngPoint>, stepMeters: Double = 35.0): List<LatLngPoint> {
        if (points.size < 2) return points
        val out = mutableListOf<LatLngPoint>()
        out.add(points.first())
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val d = distanceMeters(a, b)
            val steps = (d / stepMeters).toInt().coerceIn(1, 30)
            for (s in 1..steps) {
                out.add(interpolate(a, b, s.toDouble() / steps))
            }
        }
        return out
    }

    fun angleTurnType(prevBearing: Float, nextBearing: Float): ManeuverType {
        val delta = normalizeAngleDelta(nextBearing, prevBearing)
        val absD = abs(delta)
        return when {
            absD < 20f -> ManeuverType.STRAIGHT
            delta in -50f..-20f -> ManeuverType.SLIGHT_LEFT
            delta in -120f..-50f -> ManeuverType.TURN_LEFT
            delta < -120f -> ManeuverType.SHARP_LEFT
            delta in 20f..50f -> ManeuverType.SLIGHT_RIGHT
            delta in 50f..120f -> ManeuverType.TURN_RIGHT
            else -> ManeuverType.SHARP_RIGHT
        }
    }
}
