package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.GeoUtils
import com.example.data.LatLngPoint
import com.example.data.TrafficSeverity
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

private data class ProjectedSample(
    val x: Float,
    val y: Float,
    val halfWidthPx: Float,
    val depthMeters: Double,
)

/**
 * Projects the ACTUAL upcoming road route polyline points onto the live CameraX
 * road preview using device heading and pitch, creating a realistic AR road ribbon
 * that follows real street turns and curves instead of a generic static arrow.
 */
@Composable
fun ArRoadOverlay(
    routePolyline: List<LatLngPoint>,
    userPosition: LatLngPoint,
    headingDeg: Float,
    pitchDeg: Float,
    trafficSeverity: TrafficSeverity,
    isScanning: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "ar_flow")
    val flowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
        ),
        label = "chevron_flow",
    )

    val ribbonColor = when (trafficSeverity) {
        TrafficSeverity.FREE -> RouteCyan
        TrafficSeverity.MODERATE -> TrafficModerateAmber
        TrafficSeverity.HEAVY, TrafficSeverity.STANDSTILL -> TrafficHeavyRed
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Horizon responds smoothly to phone pitch angle (-25..+25 deg)
        val pitchOffset = (pitchDeg.coerceIn(-25f, 25f) / 25f) * (h * 0.10f)
        val horizonY = (h * 0.44f + pitchOffset).coerceIn(h * 0.28f, h * 0.58f)

        if (routePolyline.size >= 2) {
            // Find nearest point on the real road route to the driver
            var startIdx = 0
            var bestDist = Double.MAX_VALUE
            for (i in routePolyline.indices) {
                val d = GeoUtils.distanceMeters(userPosition, routePolyline[i])
                if (d < bestDist) {
                    bestDist = d
                    startIdx = i
                }
            }

            // Collect upcoming road points up to 240 m ahead
            val upcoming = mutableListOf<LatLngPoint>()
            upcoming.add(routePolyline[startIdx])
            var accumDist = 0.0
            for (i in (startIdx + 1) until routePolyline.size) {
                val prev = routePolyline[i - 1]
                val next = routePolyline[i]
                accumDist += GeoUtils.distanceMeters(prev, next)
                upcoming.add(next)
                if (accumDist >= 240.0) break
            }

            // Project road waypoints into camera-space (forward/right meters relative to heading)
            val isLandscape = w > h
            val hFovDeg = if (isLandscape) 66.0 else 48.0
            val focalPx = (w * 0.5) / tan(Math.toRadians(hFovDeg / 2.0))
            val camHeightM = 1.65
            val headingRad = Math.toRadians(headingDeg.toDouble())
            val sinH = sin(headingRad)
            val cosH = cos(headingRad)
            val latRad = Math.toRadians(userPosition.latitude)
            val metersPerDegLat = 111_132.0
            val metersPerDegLon = 111_320.0 * cos(latRad)
            val roadHalfWidthM = 2.1

            val samples = mutableListOf<ProjectedSample>()
            for (pt in upcoming) {
                val northM = (pt.latitude - userPosition.latitude) * metersPerDegLat
                val eastM = (pt.longitude - userPosition.longitude) * metersPerDegLon
                val forwardM = northM * cosH + eastM * sinH
                val rightM = -northM * sinH + eastM * cosH

                // If user is stationary far from start or heading differs widely, clamp min forward depth gently
                if (forwardM < 4.0) continue

                val screenX = (w * 0.5 + (rightM / forwardM) * focalPx).toFloat()
                val screenY = (horizonY + (camHeightM / forwardM) * focalPx * 2.2).toFloat()
                val halfW = ((roadHalfWidthM / forwardM) * focalPx).toFloat().coerceIn(5f, w * 0.34f)
                samples.add(
                    ProjectedSample(
                        x = screenX.coerceIn(-w * 0.45f, w * 1.45f),
                        y = screenY.coerceIn(horizonY - 2f, h * 1.05f),
                        halfWidthPx = halfW,
                        depthMeters = forwardM,
                    )
                )
            }

            // If user is currently facing completely away from the route (e.g., indoors/testing),
            // project a gentle directional guide toward the real next road bearing so screen isn't empty
            val pathSamples = if (samples.size >= 2) {
                samples.sortedByDescending { it.depthMeters } // far -> near
            } else {
                val targetPt = upcoming.getOrNull(1.coerceAtMost(upcoming.lastIndex)) ?: routePolyline.last()
                val targetBearing = GeoUtils.bearingDegrees(userPosition, targetPt)
                val deltaDeg = GeoUtils.normalizeAngleDelta(targetBearing, headingDeg).coerceIn(-68f, 68f)
                val turnShift = (deltaDeg / 68f) * (w * 0.34f)
                val nearY = h * 0.94f
                buildList {
                    for (step in 8 downTo 0) {
                        val t = step / 8f // 1 far, 0 near
                        val y = nearY + (horizonY - nearY) * t
                        val x = w * 0.5f + turnShift * t * t
                        val hw = (w * 0.22f) * (1f - 0.78f * t)
                        add(ProjectedSample(x, y, hw, 8.0 + t * 140.0))
                    }
                }
            }

            if (pathSamples.size >= 2) {
                val leftEdge = Path()
                val rightEdge = Path()
                val corridor = Path()

                pathSamples.forEachIndexed { idx, s ->
                    val lx = s.x - s.halfWidthPx
                    val rx = s.x + s.halfWidthPx
                    if (idx == 0) {
                        leftEdge.moveTo(lx, s.y)
                        rightEdge.moveTo(rx, s.y)
                        corridor.moveTo(lx, s.y)
                    } else {
                        leftEdge.lineTo(lx, s.y)
                        rightEdge.lineTo(rx, s.y)
                        corridor.lineTo(lx, s.y)
                    }
                }
                for (idx in pathSamples.lastIndex downTo 0) {
                    val s = pathSamples[idx]
                    corridor.lineTo(s.x + s.halfWidthPx, s.y)
                }
                corridor.close()

                val minY = pathSamples.minOf { it.y }
                val maxY = pathSamples.maxOf { it.y }
                drawPath(
                    path = corridor,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ribbonColor.copy(alpha = 0.08f),
                            ribbonColor.copy(alpha = 0.28f),
                            ribbonColor.copy(alpha = 0.48f),
                        ),
                        startY = minY,
                        endY = maxY.coerceAtLeast(minY + 10f),
                    ),
                )

                // Crisp road ribbon borders curving along actual streets
                drawPath(leftEdge, color = ribbonColor.copy(alpha = 0.85f), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(rightEdge, color = ribbonColor.copy(alpha = 0.85f), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                // Flowing directional chevrons oriented tangent to the real road path
                val chevronCount = 6
                val lastIdx = pathSamples.lastIndex
                for (c in 0 until chevronCount) {
                    val fracFromNear = ((c.toFloat() / chevronCount) + (flowPhase / chevronCount)) % 1f
                    val posF = (1f - fracFromNear) * lastIdx
                    val i0 = posF.toInt().coerceIn(0, lastIdx - 1)
                    val i1 = (i0 + 1).coerceAtMost(lastIdx)
                    val t = posF - i0
                    val pFar = pathSamples[i0]
                    val pNear = pathSamples[i1]
                    val cx = pFar.x + (pNear.x - pFar.x) * t
                    val cy = pFar.y + (pNear.y - pFar.y) * t
                    val hw = (pFar.halfWidthPx + (pNear.halfWidthPx - pFar.halfWidthPx) * t) * 0.65f

                    val dx = pFar.x - pNear.x
                    val dy = pFar.y - pNear.y
                    val len = hypot(dx, dy).coerceAtLeast(1f)
                    val ux = dx / len
                    val uy = dy / len
                    val px = -uy
                    val py = ux

                    val tipLen = (hw * 0.62f).coerceIn(8f, 36f)
                    val tipX = cx + ux * tipLen * 0.6f
                    val tipY = cy + uy * tipLen * 0.6f
                    val tailX = cx - ux * tipLen * 0.45f
                    val tailY = cy - uy * tipLen * 0.45f

                    val chevron = Path().apply {
                        moveTo(tailX - px * hw, tailY - py * hw)
                        lineTo(tipX, tipY)
                        lineTo(tailX + px * hw, tailY + py * hw)
                    }
                    val alpha = (1f - fracFromNear * 0.72f).coerceIn(0.22f, 1f)
                    val sw = (10f - fracFromNear * 6.5f).coerceIn(3f, 10f)
                    drawPath(
                        path = chevron,
                        color = ribbonColor.copy(alpha = alpha * 0.38f),
                        style = Stroke(width = sw * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = chevron,
                        color = Color.White.copy(alpha = alpha * 0.94f),
                        style = Stroke(width = sw * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // Glowing waypoint beacon at the far end of the projected street segment
                val farEnd = pathSamples.first()
                drawCircle(
                    color = (if (trafficSeverity == TrafficSeverity.FREE) TrafficFreeGreen else ribbonColor).copy(alpha = 0.28f),
                    radius = (w * 0.045f).coerceIn(14f, 34f),
                    center = Offset(farEnd.x, farEnd.y),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = (w * 0.012f).coerceIn(5f, 10f),
                    center = Offset(farEnd.x, farEnd.y),
                )
            }
        } else {
            // No route active: minimal subtle horizon crosshair instead of fake arrow
            val cx = w * 0.5f
            val cy = horizonY + h * 0.06f
            val r = 18f
            drawCircle(
                color = RouteCyan.copy(alpha = 0.45f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f),
            )
            drawLine(RouteCyan.copy(alpha = 0.45f), Offset(cx - r * 1.5f, cy), Offset(cx - r * 0.6f, cy), 2.5f, StrokeCap.Round)
            drawLine(RouteCyan.copy(alpha = 0.45f), Offset(cx + r * 0.6f, cy), Offset(cx + r * 1.5f, cy), 2.5f, StrokeCap.Round)
        }

        // Scanner brackets when analyzing a frame for road signs / traffic lights
        if (isScanning) {
            val scanTop = h * 0.16f
            val scanBottom = h * 0.52f
            val scanLeft = w * 0.12f
            val scanRight = w * 0.88f
            val len = minOf(w, h) * 0.07f
            val c = RouteCyan.copy(alpha = 0.88f)
            val sw = 5f
            drawLine(c, Offset(scanLeft, scanTop), Offset(scanLeft + len, scanTop), sw, StrokeCap.Round)
            drawLine(c, Offset(scanLeft, scanTop), Offset(scanLeft, scanTop + len), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanTop), Offset(scanRight - len, scanTop), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanTop), Offset(scanRight, scanTop + len), sw, StrokeCap.Round)
            drawLine(c, Offset(scanLeft, scanBottom), Offset(scanLeft + len, scanBottom), sw, StrokeCap.Round)
            drawLine(c, Offset(scanLeft, scanBottom), Offset(scanLeft, scanBottom - len), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanBottom), Offset(scanRight - len, scanBottom), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanBottom), Offset(scanRight, scanBottom - len), sw, StrokeCap.Round)
            val scanY = scanTop + (scanBottom - scanTop) * flowPhase
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, RouteCyan.copy(alpha = 0.85f), Color.Transparent),
                    startX = scanLeft,
                    endX = scanRight,
                ),
                start = Offset(scanLeft, scanY),
                end = Offset(scanRight, scanY),
                strokeWidth = 4f,
            )
        }
    }
}
