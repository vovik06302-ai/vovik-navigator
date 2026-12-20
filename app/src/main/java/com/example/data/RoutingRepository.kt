package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "RoutingRepository"

data class RouteSearchResult(
    val destinationName: String,
    val destinationPoint: LatLngPoint,
    val routes: List<NavRoute>,
)

/**
 * Builds routes strictly along real road networks using OpenStreetMap OSRM routing servers.
 * Contains ZERO built-in/preset routes and NEVER draws fake straight/offset fallback lines
 * through buildings.
 */
class RoutingRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun buildAlternativeRoutesToQuery(
        origin: LatLngPoint,
        query: String,
    ): Result<RouteSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Введите адрес назначения"))
        }
        val geocoded = geocodeNominatim(trimmed)
            ?: return@withContext Result.failure(
                IllegalStateException("Адрес «$trimmed» не найден. Уточните город и улицу.")
            )
        val routesResult = buildRealRoadRoutes(origin, geocoded.second, geocoded.first)
        routesResult.map { routes ->
            RouteSearchResult(
                destinationName = geocoded.first,
                destinationPoint = geocoded.second,
                routes = routes,
            )
        }
    }

    suspend fun buildAlternativeRoutesToPoint(
        origin: LatLngPoint,
        destination: LatLngPoint,
        destinationName: String,
    ): Result<List<NavRoute>> = withContext(Dispatchers.IO) {
        buildRealRoadRoutes(origin, destination, destinationName)
    }

    private fun buildRealRoadRoutes(
        start: LatLngPoint,
        end: LatLngPoint,
        destinationName: String,
    ): Result<List<NavRoute>> {
        val endpoints = listOf(
            "https://router.project-osrm.org/route/v1/driving",
            "https://routing.openstreetmap.de/routed-car/route/v1/driving",
        )
        for (base in endpoints) {
            val routes = fetchOsrmRoadRoutes(base, start, end, destinationName)
            if (routes.isNotEmpty()) {
                return Result.success(tagAndSortRoutes(routes.take(3)))
            }
        }
        return Result.failure(
            IllegalStateException("Не удалось построить маршрут по дорогам. Проверьте интернет-соединение.")
        )
    }

    private fun tagAndSortRoutes(routes: List<NavRoute>): List<NavRoute> {
        if (routes.isEmpty()) return emptyList()
        val sorted = routes.sortedBy { it.estimatedMinutes }
        val lowestTrafficId = sorted.minByOrNull { it.trafficScore }?.id
        return sorted.mapIndexed { idx, route ->
            val tag = when {
                idx == 0 -> "Быстрее всех"
                route.id == lowestTrafficId -> "Меньше пробок"
                else -> "Альтернатива ${idx + 1}"
            }
            route.copy(
                routeTag = tag,
                isFastest = idx == 0,
            )
        }
    }

    private fun geocodeNominatim(query: String): Pair<String, LatLngPoint>? {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=ru&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PutARNavigator/1.0 (Android)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                if (arr.length() == 0) return null
                val first = arr.getJSONObject(0)
                val lat = first.getString("lat").toDouble()
                val lon = first.getString("lon").toDouble()
                val shortName = first.optString("name")
                    .ifBlank { first.optString("display_name").substringBefore(",") }
                    .ifBlank { query }
                shortName to LatLngPoint(lat, lon)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Geocoding failed for '$query'", e)
            null
        }
    }

    private fun fetchOsrmRoadRoutes(
        baseUrl: String,
        start: LatLngPoint,
        end: LatLngPoint,
        destinationName: String,
    ): List<NavRoute> {
        return try {
            val coords = "${start.longitude},${start.latitude};${end.longitude},${end.latitude}"
            val url = "$baseUrl/$coords?overview=full&geometries=geojson&steps=true&alternatives=true"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PutARNavigator/1.0 (Android)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "OSRM $baseUrl returned HTTP ${response.code}")
                    return emptyList()
                }
                val json = JSONObject(response.body?.string().orEmpty())
                if (json.optString("code") != "Ok") {
                    Log.w(TAG, "OSRM $baseUrl code=${json.optString("code")}")
                    return emptyList()
                }
                val routesArr = json.optJSONArray("routes") ?: return emptyList()
                val parsed = mutableListOf<NavRoute>()
                for (rIdx in 0 until routesArr.length()) {
                    val route = routesArr.getJSONObject(rIdx)
                    val geometry = route.getJSONObject("geometry").getJSONArray("coordinates")
                    val rawPoints = ArrayList<LatLngPoint>(geometry.length())
                    for (i in 0 until geometry.length()) {
                        val coord = geometry.getJSONArray(i)
                        rawPoints.add(LatLngPoint(coord.getDouble(1), coord.getDouble(0)))
                    }
                    if (rawPoints.size < 2) continue
                    // Preserve real road turns accurately (densify only long straight road segments)
                    val polyline = GeoUtils.densifyPolyline(rawPoints, stepMeters = 25.0)
                    val distance = route.getDouble("distance")
                    val durationMin = max(1, (route.getDouble("duration") / 60.0).roundToInt())
                    val maneuvers = parseOsrmManeuvers(route, polyline)
                    val traffic = buildTrafficSegments(polyline, variant = rIdx)
                    val trafficDelay = traffic.sumOf { it.delayMinutes }
                    val score = computeTrafficScore(traffic)
                    parsed.add(
                        NavRoute(
                            id = "osrm_${rIdx}_${System.currentTimeMillis()}",
                            title = when (rIdx) {
                                0 -> "Основной маршрут"
                                1 -> "В объезд заторов"
                                else -> "Альтернативный путь"
                            },
                            destinationName = destinationName,
                            polyline = polyline,
                            maneuvers = maneuvers,
                            trafficSegments = traffic,
                            totalDistanceMeters = distance,
                            estimatedMinutes = durationMin + trafficDelay,
                            trafficScore = score,
                            isFromNetwork = true,
                        )
                    )
                }
                parsed
            }
        } catch (e: Exception) {
            Log.w(TAG, "OSRM fetch failed from $baseUrl", e)
            emptyList()
        }
    }

    private fun parseOsrmManeuvers(route: JSONObject, polyline: List<LatLngPoint>): List<RouteManeuver> {
        val result = mutableListOf<RouteManeuver>()
        val legs = route.optJSONArray("legs") ?: return buildManeuversFromGeometry(polyline)
        for (l in 0 until legs.length()) {
            val steps = legs.getJSONObject(l).optJSONArray("steps") ?: continue
            for (s in 0 until steps.length()) {
                val step = steps.getJSONObject(s)
                val maneuver = step.getJSONObject("maneuver")
                val typeStr = maneuver.optString("type")
                val modStr = maneuver.optString("modifier")
                val loc = maneuver.getJSONArray("location")
                val pt = LatLngPoint(loc.getDouble(1), loc.getDouble(0))
                val idx = nearestPointIndex(polyline, pt)
                val street = step.optString("name").trim().ifBlank { "Дорога" }
                val mType = mapOsrmManeuver(typeStr, modStr)
                val instruction = when (mType) {
                    ManeuverType.STRAIGHT -> "Двигайтесь прямо"
                    ManeuverType.SLIGHT_LEFT -> "Держитесь левее"
                    ManeuverType.TURN_LEFT -> "Поверните налево"
                    ManeuverType.SHARP_LEFT -> "Резко налево"
                    ManeuverType.SLIGHT_RIGHT -> "Держитесь правее"
                    ManeuverType.TURN_RIGHT -> "Поверните направо"
                    ManeuverType.SHARP_RIGHT -> "Резко направо"
                    ManeuverType.UTURN -> "Выполните разворот"
                    ManeuverType.ARRIVE -> "Пункт назначения"
                }
                result.add(RouteManeuver(idx, polyline[idx], mType, instruction, street))
            }
        }
        return if (result.isEmpty()) buildManeuversFromGeometry(polyline) else result.sortedBy { it.pointIndex }
    }

    private fun mapOsrmManeuver(type: String, modifier: String): ManeuverType {
        if (type == "arrive") return ManeuverType.ARRIVE
        return when (modifier) {
            "slight left" -> ManeuverType.SLIGHT_LEFT
            "left" -> ManeuverType.TURN_LEFT
            "sharp left" -> ManeuverType.SHARP_LEFT
            "slight right" -> ManeuverType.SLIGHT_RIGHT
            "right" -> ManeuverType.TURN_RIGHT
            "sharp right" -> ManeuverType.SHARP_RIGHT
            "uturn" -> ManeuverType.UTURN
            else -> ManeuverType.STRAIGHT
        }
    }

    private fun buildManeuversFromGeometry(polyline: List<LatLngPoint>): List<RouteManeuver> {
        val list = mutableListOf<RouteManeuver>()
        if (polyline.isEmpty()) return list
        list.add(RouteManeuver(0, polyline.first(), ManeuverType.STRAIGHT, "Двигайтесь прямо", "Маршрут"))
        val step = max(6, polyline.size / 8)
        var i = step
        while (i < polyline.lastIndex - 3) {
            val b1 = GeoUtils.bearingDegrees(polyline[(i - 2).coerceAtLeast(0)], polyline[i])
            val b2 = GeoUtils.bearingDegrees(polyline[i], polyline[(i + 3).coerceAtMost(polyline.lastIndex)])
            val type = GeoUtils.angleTurnType(b1, b2)
            if (type != ManeuverType.STRAIGHT) {
                list.add(
                    RouteManeuver(
                        pointIndex = i,
                        point = polyline[i],
                        type = type,
                        instruction = when (type) {
                            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "Поверните налево"
                            ManeuverType.SLIGHT_LEFT -> "Держитесь левее"
                            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "Поверните направо"
                            ManeuverType.SLIGHT_RIGHT -> "Держитесь правее"
                            else -> "Продолжайте движение"
                        },
                        streetName = "Дорога",
                    )
                )
            }
            i += step
        }
        list.add(
            RouteManeuver(polyline.lastIndex, polyline.last(), ManeuverType.ARRIVE, "Пункт назначения", "Прибытие")
        )
        return list
    }

    fun buildTrafficSegments(polyline: List<LatLngPoint>, variant: Int = 0): List<TrafficSegment> {
        val n = polyline.size
        if (n < 10) return emptyList()

        val templates = when (variant % 3) {
            0 -> listOf(
                Triple(0.08, 0.24, TrafficSeverity.FREE),
                Triple(0.24, 0.40, TrafficSeverity.MODERATE),
                Triple(0.40, 0.58, TrafficSeverity.FREE),
                Triple(0.58, 0.72, TrafficSeverity.HEAVY),
                Triple(0.72, 0.94, TrafficSeverity.FREE),
            )
            1 -> listOf(
                Triple(0.06, 0.36, TrafficSeverity.FREE),
                Triple(0.36, 0.54, TrafficSeverity.MODERATE),
                Triple(0.54, 0.80, TrafficSeverity.FREE),
                Triple(0.80, 0.95, TrafficSeverity.MODERATE),
            )
            else -> listOf(
                Triple(0.08, 0.25, TrafficSeverity.MODERATE),
                Triple(0.25, 0.44, TrafficSeverity.HEAVY),
                Triple(0.44, 0.58, TrafficSeverity.FREE),
                Triple(0.58, 0.76, TrafficSeverity.STANDSTILL),
                Triple(0.76, 0.96, TrafficSeverity.MODERATE),
            )
        }

        val jamLabels = listOf(
            "Затор перед перекрёстком",
            "Плотный поток",
            "Пробка на участке",
            "Замедление перед светофором",
        )

        return templates.mapIndexedNotNull { idx, (startFrac, endFrac, severity) ->
            val s = (startFrac * (n - 1)).roundToInt().coerceIn(0, n - 2)
            val e = (endFrac * (n - 1)).roundToInt().coerceIn(s + 1, n - 1)
            val pts = polyline.subList(s, e + 1)
            if (pts.size < 2) return@mapIndexedNotNull null
            val delay = when (severity) {
                TrafficSeverity.FREE -> 0
                TrafficSeverity.MODERATE -> 2
                TrafficSeverity.HEAVY -> 6
                TrafficSeverity.STANDSTILL -> 10
            }
            TrafficSegment(
                id = "seg_${variant}_$idx",
                startIndex = s,
                endIndex = e,
                severity = severity,
                label = if (severity == TrafficSeverity.FREE) "Дорога свободна" else jamLabels[idx % jamLabels.size],
                delayMinutes = delay,
                points = pts,
            )
        }
    }

    fun spawnCarsForTraffic(segments: List<TrafficSegment>): List<JamCar> {
        val cars = mutableListOf<JamCar>()
        val styles = CarBodyStyle.entries
        var carCounter = 0

        for (seg in segments) {
            if (seg.severity == TrafficSeverity.FREE || seg.points.size < 2) continue
            val cumDist = GeoUtils.cumulativeDistances(seg.points)
            val segLen = cumDist.last()
            if (segLen < 35.0) continue

            val spacingMeters = when (seg.severity) {
                TrafficSeverity.STANDSTILL -> 42.0
                TrafficSeverity.HEAVY -> 54.0
                TrafficSeverity.MODERATE -> 88.0
                TrafficSeverity.FREE -> 200.0
            }
            val perLaneCount = (segLen / spacingMeters).roundToInt().coerceIn(3, 14)
            val lanes = when (seg.severity) {
                TrafficSeverity.STANDSTILL -> listOf(-3.2, 3.2)
                TrafficSeverity.HEAVY -> listOf(-2.8, 2.8)
                else -> listOf(2.6)
            }

            for ((laneIdx, laneOffset) in lanes.withIndex()) {
                for (i in 0 until perLaneCount) {
                    val jitter = Random.nextFloat() * 0.04f
                    val progress = ((i.toFloat() + laneIdx * 0.42f) / perLaneCount + jitter) % 1f
                    val sampled = GeoUtils.sampleAtDistance(seg.points, cumDist, progress * segLen)
                    val offsetPos = GeoUtils.offsetPoint(
                        sampled.point,
                        bearingDeg = (sampled.bearingDeg + 90.0) % 360.0,
                        distanceMeters = laneOffset,
                    )
                    val speedFrac = when (seg.severity) {
                        TrafficSeverity.STANDSTILL -> 0.008f + Random.nextFloat() * 0.006f
                        TrafficSeverity.HEAVY -> 0.017f + Random.nextFloat() * 0.010f
                        TrafficSeverity.MODERATE -> 0.038f + Random.nextFloat() * 0.016f
                        TrafficSeverity.FREE -> 0.08f
                    }
                    val braking = seg.severity == TrafficSeverity.STANDSTILL ||
                        (seg.severity == TrafficSeverity.HEAVY && i % 2 == 0)
                    cars.add(
                        JamCar(
                            id = "car_${carCounter++}",
                            segmentId = seg.id,
                            position = offsetPos,
                            bearingDeg = sampled.bearingDeg,
                            progress = progress,
                            speedFraction = speedFrac,
                            laneOffsetMeters = laneOffset,
                            severity = seg.severity,
                            bodyStyle = styles[carCounter % styles.size],
                            isBraking = braking,
                        )
                    )
                }
            }
        }
        return cars
    }

    fun advanceCars(
        cars: List<JamCar>,
        segmentsById: Map<String, TrafficSegment>,
        segmentCumDists: Map<String, DoubleArray>,
        deltaSeconds: Float,
        tickCount: Int,
    ): List<JamCar> {
        return cars.mapIndexed { idx, car ->
            val seg = segmentsById[car.segmentId] ?: return@mapIndexed car
            val cumDist = segmentCumDists[car.segmentId] ?: return@mapIndexed car
            val totalLen = cumDist.lastOrNull() ?: return@mapIndexed car
            if (totalLen < 1.0) return@mapIndexed car

            val pulse = when (car.severity) {
                TrafficSeverity.STANDSTILL -> if ((tickCount + idx * 3) % 14 < 8) 0.2f else 1.15f
                TrafficSeverity.HEAVY -> if ((tickCount + idx * 2) % 12 < 4) 0.45f else 1.1f
                else -> 1.0f
            }
            val nextProgress = (car.progress + car.speedFraction * pulse * deltaSeconds) % 1f
            val sampled = GeoUtils.sampleAtDistance(seg.points, cumDist, nextProgress * totalLen)
            val offsetPos = GeoUtils.offsetPoint(
                sampled.point,
                bearingDeg = (sampled.bearingDeg + 90.0) % 360.0,
                distanceMeters = car.laneOffsetMeters,
            )
            car.copy(
                progress = nextProgress,
                position = offsetPos,
                bearingDeg = sampled.bearingDeg,
                isBraking = car.severity == TrafficSeverity.STANDSTILL || pulse < 0.6f,
            )
        }
    }

    private fun computeTrafficScore(segments: List<TrafficSegment>): Int {
        if (segments.isEmpty()) return 2
        val avg = segments.map {
            when (it.severity) {
                TrafficSeverity.FREE -> 2
                TrafficSeverity.MODERATE -> 5
                TrafficSeverity.HEAVY -> 8
                TrafficSeverity.STANDSTILL -> 10
            }
        }.average()
        return avg.roundToInt().coerceIn(1, 10)
    }

    private fun nearestPointIndex(polyline: List<LatLngPoint>, target: LatLngPoint): Int {
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in polyline.indices) {
            val d = GeoUtils.distanceMeters(polyline[i], target)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}
