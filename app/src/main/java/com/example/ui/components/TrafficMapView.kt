package com.example.ui.components

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CarBodyStyle
import com.example.data.JamCar
import com.example.data.LatLngPoint
import com.example.data.NavRoute
import com.example.data.RoadEvent
import com.example.data.RoadEventType
import com.example.data.TrafficSeverity
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.io.File

private class RouteAndTrafficCarsOverlay : Overlay() {
    var route: NavRoute? = null
    var alternativeRoutes: List<NavRoute> = emptyList()
    var showAlternatives: Boolean = true
    var jamCars: List<JamCar> = emptyList()
    var roadEvents: List<RoadEvent> = emptyList()
    var showTrafficCars: Boolean = true
    var userPosition: LatLngPoint = LatLngPoint(55.7578, 37.6156)
    var userBearingDeg: Float = 0f
    var isCompactPip: Boolean = false

    private val altRouteOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 14, 24, 38)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val altRouteCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 118, 152, 188)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 0, 229, 255)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 229, 255)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trafficPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val carShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val carBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val carStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 10, 15, 21)
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
    }
    private val windshieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 34, 48)
        style = Paint.Style.FILL
    }
    private val brakeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 255, 45, 55)
        style = Paint.Style.FILL
    }
    private val brakeLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 68, 72)
        style = Paint.Style.FILL
    }
    private val headLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 245, 200)
        style = Paint.Style.FILL
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(228, 18, 26, 36)
        style = Paint.Style.FILL
    }
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 59, 63)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        isFakeBoldText = true
    }
    private val userHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 0, 229, 255)
        style = Paint.Style.FILL
    }
    private val userPuckBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(10, 15, 21)
        style = Paint.Style.FILL
    }
    private val userPuckArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 229, 255)
        style = Paint.Style.FILL
    }
    private val destOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 59, 63)
        style = Paint.Style.FILL
    }
    private val destInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val eventHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val eventFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val eventStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
    }
    private val eventLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val tmpPoint = Point()
    private val tmpRect = RectF()
    private val path = Path()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val proj = mapView.projection ?: return
        val currentRoute = route
        val density = mapView.context.resources.displayMetrics.density
        val baseStroke = if (isCompactPip) 6f * density else 9.5f * density

        // 0. Unselected alternative routes drawn underneath ONLY while comparing routes
        if (!isCompactPip && showAlternatives) {
            altRouteOutlinePaint.strokeWidth = baseStroke * 1.15f
            altRouteCorePaint.strokeWidth = baseStroke * 0.7f
            for (alt in alternativeRoutes) {
                if (alt.id == currentRoute?.id || alt.polyline.size < 2) continue
                path.reset()
                alt.polyline.forEachIndexed { idx, pt ->
                    proj.toPixels(GeoPoint(pt.latitude, pt.longitude), tmpPoint)
                    if (idx == 0) path.moveTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                    else path.lineTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                }
                canvas.drawPath(path, altRouteOutlinePaint)
                canvas.drawPath(path, altRouteCorePaint)

                // Small time label pill at midpoint of alternative route
                val mid = alt.polyline[alt.polyline.size / 2]
                proj.toPixels(GeoPoint(mid.latitude, mid.longitude), tmpPoint)
                badgeTextPaint.textSize = 11f * density
                val label = "${alt.estimatedMinutes} мин"
                val textW = badgeTextPaint.measureText(label)
                val padH = 8f * density
                val bx = tmpPoint.x.toFloat() - textW / 2f - padH
                val by = tmpPoint.y.toFloat() - 12f * density
                tmpRect.set(bx, by, bx + textW + padH * 2, by + 22f * density)
                badgeStrokePaint.color = Color.rgb(118, 152, 188)
                canvas.drawRoundRect(tmpRect, 12f * density, 12f * density, badgeBgPaint)
                canvas.drawRoundRect(tmpRect, 12f * density, 12f * density, badgeStrokePaint)
                canvas.drawText(label, bx + padH, by + 15f * density, badgeTextPaint)
            }
        }

        if (currentRoute != null) {
            // 1. Selected route glow + cyan core
            if (currentRoute.polyline.size >= 2) {
                path.reset()
                currentRoute.polyline.forEachIndexed { idx, pt ->
                    proj.toPixels(GeoPoint(pt.latitude, pt.longitude), tmpPoint)
                    if (idx == 0) path.moveTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                    else path.lineTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                }
                routeGlowPaint.strokeWidth = baseStroke * 2.0f
                routeCorePaint.strokeWidth = baseStroke * 0.9f
                canvas.drawPath(path, routeGlowPaint)
                canvas.drawPath(path, routeCorePaint)
            }

            // 2. Traffic jam severity ribbons over the selected route
            for (seg in currentRoute.trafficSegments) {
                if (seg.points.size < 2) continue
                path.reset()
                seg.points.forEachIndexed { idx, pt ->
                    proj.toPixels(GeoPoint(pt.latitude, pt.longitude), tmpPoint)
                    if (idx == 0) path.moveTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                    else path.lineTo(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
                }
                trafficPaint.color = when (seg.severity) {
                    TrafficSeverity.FREE -> Color.rgb(47, 209, 107)
                    TrafficSeverity.MODERATE -> Color.rgb(255, 170, 34)
                    TrafficSeverity.HEAVY -> Color.rgb(255, 59, 63)
                    TrafficSeverity.STANDSTILL -> Color.rgb(200, 29, 37)
                }
                trafficPaint.strokeWidth = if (seg.severity == TrafficSeverity.FREE) baseStroke * 0.85f else baseStroke * 1.15f
                canvas.drawPath(path, trafficPaint)
            }

            // 3. Dynamic stylized car icons strictly inside traffic jams
            if (showTrafficCars) {
                val zoomScale = ((mapView.zoomLevelDouble - 11.5) / 4.5).coerceIn(0.65, 1.35).toFloat()
                val carScale = (if (isCompactPip) 0.72f else 1.0f) * density * zoomScale

                for (car in jamCars) {
                    proj.toPixels(GeoPoint(car.position.latitude, car.position.longitude), tmpPoint)
                    val cx = tmpPoint.x.toFloat()
                    val cy = tmpPoint.y.toFloat()
                    if (cx < -60 || cy < -60 || cx > canvas.width + 60 || cy > canvas.height + 60) continue

                    val bodyW = when (car.bodyStyle) {
                        CarBodyStyle.COMPACT -> 9.0f * carScale
                        CarBodyStyle.SEDAN -> 9.5f * carScale
                        CarBodyStyle.SUV -> 10.6f * carScale
                        CarBodyStyle.VAN -> 11.0f * carScale
                    }
                    val bodyL = when (car.bodyStyle) {
                        CarBodyStyle.COMPACT -> 15.5f * carScale
                        CarBodyStyle.SEDAN -> 18.5f * carScale
                        CarBodyStyle.SUV -> 20.0f * carScale
                        CarBodyStyle.VAN -> 22.0f * carScale
                    }
                    val r = 3.2f * carScale

                    carBodyPaint.color = when (car.severity) {
                        TrafficSeverity.STANDSTILL -> Color.rgb(255, 86, 86)
                        TrafficSeverity.HEAVY -> Color.rgb(255, 128, 92)
                        TrafficSeverity.MODERATE -> Color.rgb(255, 206, 86)
                        TrafficSeverity.FREE -> Color.rgb(230, 240, 250)
                    }

                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(car.bearingDeg - mapView.mapOrientation)

                    tmpRect.set(-bodyW / 2f + 1.5f, -bodyL / 2f + 2f, bodyW / 2f + 1.5f, bodyL / 2f + 2f)
                    canvas.drawRoundRect(tmpRect, r, r, carShadowPaint)

                    tmpRect.set(-bodyW / 2f, -bodyL / 2f, bodyW / 2f, bodyL / 2f)
                    canvas.drawRoundRect(tmpRect, r, r, carBodyPaint)
                    canvas.drawRoundRect(tmpRect, r, r, carStrokePaint)

                    tmpRect.set(-bodyW * 0.36f, -bodyL * 0.24f, bodyW * 0.36f, bodyL * 0.02f)
                    canvas.drawRoundRect(tmpRect, r * 0.5f, r * 0.5f, windshieldPaint)
                    tmpRect.set(-bodyW * 0.33f, bodyL * 0.16f, bodyW * 0.33f, bodyL * 0.32f)
                    canvas.drawRoundRect(tmpRect, r * 0.4f, r * 0.4f, windshieldPaint)

                    val hl = 1.6f * carScale
                    canvas.drawCircle(-bodyW * 0.28f, -bodyL * 0.46f, hl, headLightPaint)
                    canvas.drawCircle(bodyW * 0.28f, -bodyL * 0.46f, hl, headLightPaint)

                    if (car.isBraking) {
                        canvas.drawCircle(-bodyW * 0.28f, bodyL * 0.47f, hl * 1.9f, brakeGlowPaint)
                        canvas.drawCircle(bodyW * 0.28f, bodyL * 0.47f, hl * 1.9f, brakeGlowPaint)
                    }
                    canvas.drawCircle(-bodyW * 0.28f, bodyL * 0.47f, hl * 1.05f, brakeLightPaint)
                    canvas.drawCircle(bodyW * 0.28f, bodyL * 0.47f, hl * 1.05f, brakeLightPaint)

                    canvas.restore()
                }
            }

            // 4. Jam severity pill labels on main map
            if (!isCompactPip && mapView.zoomLevelDouble >= 11.8) {
                badgeTextPaint.textSize = 11.5f * density
                for (seg in currentRoute.trafficSegments) {
                    if (seg.severity == TrafficSeverity.FREE || seg.severity == TrafficSeverity.MODERATE) continue
                    val midPt = seg.points[seg.points.size / 2]
                    proj.toPixels(GeoPoint(midPt.latitude, midPt.longitude), tmpPoint)
                    val label = "Пробка · +${seg.delayMinutes} мин"
                    val textW = badgeTextPaint.measureText(label)
                    val padH = 9f * density
                    val padV = 5f * density
                    val bx = tmpPoint.x.toFloat() - textW / 2f - padH
                    val by = tmpPoint.y.toFloat() - 34f * density
                    tmpRect.set(bx, by, bx + textW + padH * 2, by + 22f * density + padV * 0.5f)
                    badgeStrokePaint.color = if (seg.severity == TrafficSeverity.STANDSTILL) {
                        Color.rgb(255, 59, 63)
                    } else {
                        Color.rgb(255, 130, 60)
                    }
                    canvas.drawRoundRect(tmpRect, 14f * density, 14f * density, badgeBgPaint)
                    canvas.drawRoundRect(tmpRect, 14f * density, 14f * density, badgeStrokePaint)
                    canvas.drawText(label, bx + padH, by + 16f * density, badgeTextPaint)
                }
            }

            // 5. Destination pin
            val dest = currentRoute.polyline.lastOrNull()
            if (dest != null) {
                proj.toPixels(GeoPoint(dest.latitude, dest.longitude), tmpPoint)
                val r = (if (isCompactPip) 6f else 10f) * density
                canvas.drawCircle(tmpPoint.x.toFloat(), tmpPoint.y.toFloat(), r, destOuterPaint)
                canvas.drawCircle(tmpPoint.x.toFloat(), tmpPoint.y.toFloat(), r * 0.45f, destInnerPaint)
            }
        }

        // 5b. Speed cameras, ДПС posts, dangerous areas, road works, and accident markers
        val markerR = (if (isCompactPip) 8.5f else 13.5f) * density
        eventLabelPaint.textSize = (if (isCompactPip) 7.5f else 10.5f) * density
        eventStrokePaint.strokeWidth = (if (isCompactPip) 1.5f else 2.4f) * density
        for (ev in roadEvents) {
            proj.toPixels(GeoPoint(ev.position.latitude, ev.position.longitude), tmpPoint)
            val ex = tmpPoint.x.toFloat()
            val ey = tmpPoint.y.toFloat()
            if (ex < -40 || ey < -40 || ex > canvas.width + 40 || ey > canvas.height + 40) continue

            val markerColor = when (ev.type) {
                RoadEventType.CAMERA -> Color.rgb(179, 136, 255)
                RoadEventType.POLICE -> Color.rgb(26, 115, 232)
                RoadEventType.DANGER -> Color.rgb(255, 170, 34)
                RoadEventType.ROAD_WORKS -> Color.rgb(255, 143, 0)
                RoadEventType.ACCIDENT -> Color.rgb(255, 59, 63)
            }
            eventHaloPaint.color = Color.argb(
                if (ev.isUserReported) 95 else 65,
                Color.red(markerColor),
                Color.green(markerColor),
                Color.blue(markerColor),
            )
            eventFillPaint.color = markerColor
            canvas.drawCircle(ex, ey, markerR * 1.42f, eventHaloPaint)
            canvas.drawCircle(ex, ey, markerR, eventFillPaint)
            canvas.drawCircle(ex, ey, markerR, eventStrokePaint)

            val glyph = when (ev.type) {
                RoadEventType.CAMERA -> ev.speedLimitKmh?.toString() ?: "К"
                RoadEventType.POLICE -> "ДПС"
                RoadEventType.DANGER -> "!"
                RoadEventType.ROAD_WORKS -> "Р"
                RoadEventType.ACCIDENT -> "ДТП"
            }
            eventLabelPaint.textSize = when {
                glyph.length >= 3 -> markerR * 0.56f
                glyph.length == 2 -> markerR * 0.72f
                else -> markerR * 0.92f
            }
            val textY = ey - (eventLabelPaint.descent() + eventLabelPaint.ascent()) / 2f
            canvas.drawText(glyph, ex, textY, eventLabelPaint)
        }

        // 6. User navigation arrow puck
        proj.toPixels(GeoPoint(userPosition.latitude, userPosition.longitude), tmpPoint)
        val puckR = (if (isCompactPip) 11f else 19f) * density
        canvas.save()
        canvas.translate(tmpPoint.x.toFloat(), tmpPoint.y.toFloat())
        canvas.rotate(userBearingDeg - mapView.mapOrientation)
        canvas.drawCircle(0f, 0f, puckR * 1.45f, userHaloPaint)
        canvas.drawCircle(0f, 0f, puckR * 0.92f, userPuckBgPaint)
        path.reset()
        path.moveTo(0f, -puckR * 0.72f)
        path.lineTo(puckR * 0.52f, puckR * 0.56f)
        path.lineTo(0f, puckR * 0.28f)
        path.lineTo(-puckR * 0.52f, puckR * 0.56f)
        path.close()
        canvas.drawPath(path, userPuckArrowPaint)
        canvas.restore()
    }

    override fun onSingleTapConfirmed(e: MotionEvent?, mapView: MapView?): Boolean = false
}

@Composable
fun TrafficMapView(
    route: NavRoute?,
    alternativeRoutes: List<NavRoute> = emptyList(),
    showAlternatives: Boolean = true,
    jamCars: List<JamCar>,
    roadEvents: List<RoadEvent> = emptyList(),
    showTrafficCars: Boolean,
    userPosition: LatLngPoint,
    userBearingDeg: Float,
    darkMap: Boolean,
    followUser: Boolean,
    recenterTrigger: Int,
    fitRouteTrigger: Int = 0,
    onUserPannedMap: () -> Unit = {},
    onMapCenterChanged: (LatLngPoint) -> Unit = {},
    isCompactPip: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnUserPanned by rememberUpdatedState(onUserPannedMap)
    val latestOnCenterChanged by rememberUpdatedState(onMapCenterChanged)

    remember {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = context.packageName
        cfg.osmdroidBasePath = File(context.cacheDir, "osmdroid")
        cfg.osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        true
    }

    val overlay = remember { RouteAndTrafficCarsOverlay() }
    val darkMatrixFilter = remember {
        val invert = floatArrayOf(
            -0.88f, 0f, 0f, 0f, 232f,
            0f, -0.84f, 0f, 0f, 238f,
            0f, 0f, -0.78f, 0f, 248f,
            0f, 0f, 0f, 1f, 0f,
        )
        ColorMatrixColorFilter(ColorMatrix(invert))
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(!isCompactPip)
            isTilesScaledToDpi = true
            minZoomLevel = 4.0
            maxZoomLevel = 19.5
            controller.setZoom(if (isCompactPip) 15.2 else 13.4)
            controller.setCenter(GeoPoint(userPosition.latitude, userPosition.longitude))
            setBuiltInZoomControls(false)
            overlays.add(overlay)
            if (isCompactPip) {
                setOnTouchListener { _, _ -> true }
            } else {
                var downX = 0f
                var downY = 0f
                setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.x
                            downY = event.y
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = event.x - downX
                            val dy = event.y - downY
                            if (dx * dx + dy * dy > 144f) {
                                latestOnUserPanned()
                            }
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            latestOnUserPanned()
                        }
                    }
                    // Return false so MapView still processes pan/pinch-zoom gestures normally
                    false
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Recenter smoothly only when explicitly requested
    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0 && !isCompactPip) {
            mapView.controller.animateTo(
                GeoPoint(userPosition.latitude, userPosition.longitude),
                15.0,
                550L,
            )
        }
    }

    // Frame all alternative routes in view so the driver can visually inspect & compare them
    LaunchedEffect(fitRouteTrigger) {
        if (isCompactPip) return@LaunchedEffect
        val allPoints = buildList {
            if (showAlternatives) {
                alternativeRoutes.forEach { addAll(it.polyline) }
            }
            if (isEmpty() && route != null) addAll(route.polyline)
        }
        if (allPoints.size >= 2) {
            val minLat = allPoints.minOf { it.latitude }
            val maxLat = allPoints.maxOf { it.latitude }
            val minLon = allPoints.minOf { it.longitude }
            val maxLon = allPoints.maxOf { it.longitude }
            val padLat = ((maxLat - minLat) * 0.34).coerceAtLeast(0.004)
            val padLon = ((maxLon - minLon) * 0.22).coerceAtLeast(0.004)
            val bbox = BoundingBox(
                maxLat + padLat,
                maxLon + padLon,
                minLat - padLat,
                minLon - padLon,
            )
            mapView.post {
                runCatching { mapView.zoomToBoundingBox(bbox, true) }
            }
        }
    }

    // Follow user ONLY when actively following (free panning never snaps back!)
    LaunchedEffect(userPosition, followUser) {
        if ((followUser || isCompactPip) && !mapView.isAnimating) {
            mapView.controller.setCenter(GeoPoint(userPosition.latitude, userPosition.longitude))
        }
    }

    AndroidView(
        factory = { mapView },
        update = { mv ->
            overlay.route = route
            overlay.alternativeRoutes = alternativeRoutes
            overlay.showAlternatives = showAlternatives
            overlay.jamCars = jamCars
            overlay.roadEvents = roadEvents
            overlay.showTrafficCars = showTrafficCars
            overlay.userPosition = userPosition
            overlay.userBearingDeg = userBearingDeg
            overlay.isCompactPip = isCompactPip

            val center = mv.mapCenter
            if (!isCompactPip && center != null) {
                latestOnCenterChanged(LatLngPoint(center.latitude, center.longitude))
            }

            mv.overlayManager.tilesOverlay.setColorFilter(if (darkMap) darkMatrixFilter else null)
            mv.invalidate()
        },
        modifier = modifier,
    )
}
