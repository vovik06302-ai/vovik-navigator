package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "RoutingRepository"

class RoutingRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val presets: List<RoutePreset> = listOf(
        RoutePreset(
            id = "moscow_city",
            title = "Москва-Сити",
            subtitle = "Тверская ул. → Садовое кольцо → Пресненская наб.",
            start = LatLngPoint(55.7578, 37.6156),
            end = LatLngPoint(55.7495, 37.5371),
            expectedTrafficScore = 7,
        ),
        RoutePreset(
            id = "park_gorkogo",
            title = "Парк Горького",
            subtitle = "Красная пл. → Моховая → Крымский вал",
            start = LatLngPoint(55.7539, 37.6208),
            end = LatLngPoint(55.7299, 37.6012),
            expectedTrafficScore = 6,
        ),
        RoutePreset(
            id = "vdnh",
            title = "ВДНХ",
            subtitle = "Тверская → Садовое → Проспект Мира",
            start = LatLngPoint(55.7558, 37.6173),
            end = LatLngPoint(55.8294, 37.6327),
            expectedTrafficScore = 8,
        ),
        RoutePreset(
            id = "arbat",
            title = "Новый Арбат",
            subtitle = "Лубянка → Охотный Ряд → Новый Арбат",
            start = LatLngPoint(55.7595, 37.6275),
            end = LatLngPoint(55.7524, 37.5835),
            expectedTrafficScore = 5,
        ),
    )

    suspend fun buildRouteToQuery(origin: LatLngPoint, query: String): Result<NavRoute> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Введите адрес назначения"))
            }
            val destination = geocodeNominatim(trimmed)
                ?: return@withContext Result.failure(IllegalStateException("Адрес «$trimmed» не найден"))
            Result.success(buildRoute(origin, destination, trimmed))
        }

    suspend fun buildRoute(
        start: LatLngPoint,
        end: LatLngPoint,
        destinationName: String,
    ): NavRoute = withContext(Dispatchers.IO) {
        val osrmRoute = fetchOsrmRoute(start, end, destinationName)
        if (osrmRoute != null) {
            return@withContext osrmRoute
        }
        buildUrbanFallbackRoute(start, end, destinationName)
    }

    private fun geocodeNominatim(query: String): LatLngPoint? {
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
                val arr = org.json.JSONArray(body)
                if (arr.length() == 0) return null
                val first = arr.getJSONObject(0)
                LatLngPoint(
                    latitude = first.getString("lat").toDouble(),
                    longitude = first.getString("lon").toDouble(),
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Geocoding failed for '$query'", e)
            null
        }
    }

    private fun fetchOsrmRoute(
        start: LatLngPoint,
        end: LatLngPoint,
        destinationName: String,
    ): NavRoute? {
        return try {
            val coords = "${start.longitude},${start.latitude};${end.longitude},${end.latitude}"
            val url = "https://router.project-osrm.org/route/v1/driving/$coords?overview=full&geometries=geojson&steps=true"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PutARNavigator/1.0 (Android)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val json = JSONObject(response.body?.string().orEmpty())
                if (json.optString("code") != "Ok") return null
                val route = json.getJSONArray("routes").getJSONObject(0)
                val geometry = route.getJSONObject("geometry").getJSONArray("coordinates")
                val rawPoints = ArrayList<LatLngPoint>(geometry.length())
                for (i in 0 until geometry.length()) {
                    val coord = geometry.getJSONArray(i)
                    rawPoints.add(LatLngPoint(coord.getDouble(1), coord.getDouble(0)))
                }
                if (rawPoints.size < 2) return null
                val polyline = GeoUtils.densifyPolyline(rawPoints, stepMeters = 40.0)
                val distance = route.getDouble("distance")
                val durationMin = max(2, (route.getDouble("duration") / 60.0).roundToInt())
                val maneuvers = parseOsrmManeuvers(route, polyline)
                val traffic = buildTrafficSegments(polyline)
                val trafficDelay = traffic.sumOf { it.delayMinutes }
                val score = computeTrafficScore(traffic)
                NavRoute(
                    id = "osrm_${System.currentTimeMillis()}",
                    title = destinationName,
                    destinationName = destinationName,
                    polyline = polyline,
                    maneuvers = maneuvers,
                    trafficSegments = traffic,
                    totalDistanceMeters = distance,
                    estimatedMinutes = durationMin + trafficDelay,
                    trafficScore = score,
                    isFromNetwork = true,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "OSRM route fetch failed; using local road geometry fallback", e)
            null
        }
    }

    private fun parseOsrmManeuvers(route: JSONObject, polyline: List<LatLngPoint>): List<RouteManeuver> {
        val result = mutableListOf<RouteManeuver>()
        val legs = route.optJSONArray("legs") ?: return buildDerivedManeuvers(polyline)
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
                val street = step.optString("name").ifBlank { "Центральная улица" }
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
        return if (result.isEmpty()) buildDerivedManeuvers(polyline) else result.sortedBy { it.pointIndex }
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

    private fun buildUrbanFallbackRoute(
        start: LatLngPoint,
        end: LatLngPoint,
        destinationName: String,
    ): NavRoute {
        val mid1 = LatLngPoint(
            latitude = start.latitude + (end.latitude - start.latitude) * 0.28 + 0.0045,
            longitude = start.longitude + (end.longitude - start.longitude) * 0.22,
        )
        val mid2 = LatLngPoint(
            latitude = start.latitude + (end.latitude - start.latitude) * 0.56 + 0.0020,
            longitude = start.longitude + (end.longitude - start.longitude) * 0.54 - 0.0055,
        )
        val mid3 = LatLngPoint(
            latitude = start.latitude + (end.latitude - start.latitude) * 0.80 - 0.0018,
            longitude = start.longitude + (end.longitude - start.longitude) * 0.82 - 0.0022,
        )
        val raw = listOf(start, mid1, mid2, mid3, end)
        val polyline = GeoUtils.densifyPolyline(raw, stepMeters = 35.0)
        val cumDist = GeoUtils.cumulativeDistances(polyline)
        val totalDist = cumDist.lastOrNull() ?: 0.0
        val maneuvers = buildDerivedManeuvers(polyline)
        val traffic = buildTrafficSegments(polyline)
        val baseMin = max(3, (totalDist / 520.0).roundToInt())
        val delayMin = traffic.sumOf { it.delayMinutes }
        return NavRoute(
            id = "local_${System.currentTimeMillis()}",
            title = destinationName,
            destinationName = destinationName,
            polyline = polyline,
            maneuvers = maneuvers,
            trafficSegments = traffic,
            totalDistanceMeters = totalDist,
            estimatedMinutes = baseMin + delayMin,
            trafficScore = computeTrafficScore(traffic),
            isFromNetwork = false,
        )
    }

    private fun buildDerivedManeuvers(polyline: List<LatLngPoint>): List<RouteManeuver> {
        val streetNames = listOf(
            "Тверская улица",
            "Садовое кольцо",
            "Новый Арбат",
            "Пресненская набережная",
            "Кутузовский проспект",
            "Крымский вал",
        )
        val list = mutableListOf<RouteManeuver>()
        if (polyline.isEmpty()) return list
        list.add(
            RouteManeuver(0, polyline.first(), ManeuverType.STRAIGHT, "Двигайтесь прямо", streetNames.first())
        )
        val step = max(6, polyline.size / 6)
        var i = step
        var nameIdx = 1
        while (i < polyline.lastIndex - 3) {
            val b1 = GeoUtils.bearingDegrees(polyline[(i - 2).coerceAtLeast(0)], polyline[i])
            val b2 = GeoUtils.bearingDegrees(polyline[i], polyline[(i + 3).coerceAtMost(polyline.lastIndex)])
            val type = GeoUtils.angleTurnType(b1, b2)
            if (type != ManeuverType.STRAIGHT) {
                val street = streetNames[nameIdx % streetNames.size]
                nameIdx++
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
                        streetName = street,
                    )
                )
            }
            i += step
        }
        list.add(
            RouteManeuver(
                polyline.lastIndex,
                polyline.last(),
                ManeuverType.ARRIVE,
                "Пункт назначения",
                "Прибытие",
            )
        )
        return list
    }

    /**
     * Partition route into realistic traffic congestion zones so jammed stretches
     * visibly populate with dynamically moving car icons.
     */
    fun buildTrafficSegments(polyline: List<LatLngPoint>): List<TrafficSegment> {
        val n = polyline.size
        if (n < 10) return emptyList()

        val templates = listOf(
            Triple(0.08, 0.23, TrafficSeverity.MODERATE),
            Triple(0.26, 0.44, TrafficSeverity.HEAVY),
            Triple(0.44, 0.56, TrafficSeverity.FREE),
            Triple(0.57, 0.72, TrafficSeverity.STANDSTILL),
            Triple(0.72, 0.84, TrafficSeverity.FREE),
            Triple(0.84, 0.96, TrafficSeverity.MODERATE),
        )

        val jamLabels = listOf(
            "Затор перед перекрёстком",
            "Плотный поток · ремонт полосы",
            "Пробка · ДТП в правом ряду",
            "Замедление перед светофором",
        )

        return templates.mapIndexedNotNull { idx, (startFrac, endFrac, severity) ->
            val s = (startFrac * (n - 1)).roundToInt().coerceIn(0, n - 2)
            val e = (endFrac * (n - 1)).roundToInt().coerceIn(s + 1, n - 1)
            val pts = polyline.subList(s, e + 1)
            if (pts.size < 2) return@mapIndexedNotNull null
            val delay = when (severity) {
                TrafficSeverity.FREE -> 0
                TrafficSeverity.MODERATE -> 3
                TrafficSeverity.HEAVY -> 7
                TrafficSeverity.STANDSTILL -> 11
            }
            TrafficSegment(
                id = "seg_$idx",
                startIndex = s,
                endIndex = e,
                severity = severity,
                label = if (severity == TrafficSeverity.FREE) "Дорога свободна" else jamLabels[idx % jamLabels.size],
                delayMinutes = delay,
                points = pts,
            )
        }
    }

    /**
     * Spawn stylized cars strictly along congested segments (MODERATE / HEAVY / STANDSTILL).
     */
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

    /**
     * Advance cars smoothly inside their congested road segment lanes.
     */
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

            // Stop-and-go pulse for heavy/standstill jams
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
        if (segments.isEmpty()) return 3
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
