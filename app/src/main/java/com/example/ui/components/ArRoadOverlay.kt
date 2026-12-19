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
import com.example.data.TrafficSeverity
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber

/**
 * Sensor-reactive 3D perspective AR road route ribbon and stepping chevron arrows
 * projected over the live CameraX road preview.
 */
@Composable
fun ArRoadOverlay(
    turnDeltaDeg: Float,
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

        // Horizon responds gently to phone pitch angle (-25..+25 deg clamped)
        val pitchOffset = (pitchDeg.coerceIn(-25f, 25f) / 25f) * (h * 0.08f)
        val horizonY = (h * 0.44f + pitchOffset).coerceIn(h * 0.30f, h * 0.56f)
        val bottomY = h * 0.94f
        val laneCenterBottom = w * 0.50f
        // Curve target shifts horizontally based on turn angle to next maneuver
        val curveShift = (turnDeltaDeg.coerceIn(-75f, 75f) / 75f) * (w * 0.36f)
        val horizonCenterX = laneCenterBottom + curveShift

        // Subtle curved road carpet polygon with depth gradient
        val bottomHalfW = w * 0.28f
        val topHalfW = w * 0.045f

        val carpetPath = Path().apply {
            moveTo(laneCenterBottom - bottomHalfW, bottomY)
            quadraticTo(
                laneCenterBottom - bottomHalfW * 0.42f + curveShift * 0.35f,
                (bottomY + horizonY) * 0.52f,
                horizonCenterX - topHalfW,
                horizonY,
            )
            lineTo(horizonCenterX + topHalfW, horizonY)
            quadraticTo(
                laneCenterBottom + bottomHalfW * 0.42f + curveShift * 0.35f,
                (bottomY + horizonY) * 0.52f,
                laneCenterBottom + bottomHalfW,
                bottomY,
            )
            close()
        }

        drawPath(
            path = carpetPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    ribbonColor.copy(alpha = 0.04f),
                    ribbonColor.copy(alpha = 0.24f),
                    ribbonColor.copy(alpha = 0.42f),
                ),
                startY = horizonY,
                endY = bottomY,
            ),
        )

        // Glowing lane guide edges
        val leftEdge = Path().apply {
            moveTo(laneCenterBottom - bottomHalfW, bottomY)
            quadraticTo(
                laneCenterBottom - bottomHalfW * 0.42f + curveShift * 0.35f,
                (bottomY + horizonY) * 0.52f,
                horizonCenterX - topHalfW,
                horizonY,
            )
        }
        val rightEdge = Path().apply {
            moveTo(laneCenterBottom + bottomHalfW, bottomY)
            quadraticTo(
                laneCenterBottom + bottomHalfW * 0.42f + curveShift * 0.35f,
                (bottomY + horizonY) * 0.52f,
                horizonCenterX + topHalfW,
                horizonY,
            )
        }
        drawPath(leftEdge, color = ribbonColor.copy(alpha = 0.78f), style = Stroke(width = 5f, cap = StrokeCap.Round))
        drawPath(rightEdge, color = ribbonColor.copy(alpha = 0.78f), style = Stroke(width = 5f, cap = StrokeCap.Round))

        // 5 perspective stepping chevron arrows flowing toward the horizon
        val chevronCount = 5
        for (i in 0 until chevronCount) {
            val tRaw = (i.toFloat() / chevronCount + flowPhase / chevronCount) % 1f
            // Perspective foreshortening: quadratic interpolation concentrates arrows closer to horizon
            val p = tRaw * tRaw
            val y = horizonY + (bottomY - horizonY) * p
            val cx = horizonCenterX + (laneCenterBottom - horizonCenterX) * p
            val halfSpan = (w * 0.042f) + (w * 0.165f) * p
            val height = (h * 0.014f) + (h * 0.052f) * p
            val strokeW = 3f + 9f * p
            val alpha = (0.18f + 0.82f * p) * if (tRaw < 0.08f) tRaw / 0.08f else 1f

            // Direction tilt along the road turn curve
            val tiltX = (curveShift * 0.18f) * (1f - p * 0.5f)
            val chevron = Path().apply {
                moveTo(cx - halfSpan, y + height)
                lineTo(cx + tiltX, y)
                lineTo(cx + halfSpan, y + height)
            }
            // Outer glow
            drawPath(
                path = chevron,
                color = ribbonColor.copy(alpha = alpha * 0.35f),
                style = Stroke(width = strokeW * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            // Crisp white-cyan core chevron
            drawPath(
                path = chevron,
                color = Color.White.copy(alpha = alpha * 0.92f),
                style = Stroke(width = strokeW * 0.82f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // Subtle floating target marker at the far end of the route arrow
        val targetAlpha = if (trafficSeverity == TrafficSeverity.FREE) 0.9f else 0.95f
        drawCircle(
            color = (if (trafficSeverity == TrafficSeverity.FREE) TrafficFreeGreen else ribbonColor).copy(alpha = 0.25f),
            radius = w * 0.065f,
            center = Offset(horizonCenterX, horizonY),
        )
        drawCircle(
            color = Color.White.copy(alpha = targetAlpha),
            radius = w * 0.016f,
            center = Offset(horizonCenterX, horizonY),
        )

        // Subtle road-sign scanner viewfinder brackets in upper-right / upper zone
        if (isScanning) {
            val scanTop = h * 0.16f
            val scanBottom = h * 0.50f
            val scanLeft = w * 0.12f
            val scanRight = w * 0.88f
            val len = w * 0.07f
            val c = RouteCyan.copy(alpha = 0.88f)
            val sw = 5f
            // TL
            drawLine(c, Offset(scanLeft, scanTop), Offset(scanLeft + len, scanTop), sw, StrokeCap.Round)
            drawLine(c, Offset(scanLeft, scanTop), Offset(scanLeft, scanTop + len), sw, StrokeCap.Round)
            // TR
            drawLine(c, Offset(scanRight, scanTop), Offset(scanRight - len, scanTop), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanTop), Offset(scanRight, scanTop + len), sw, StrokeCap.Round)
            // BL
            drawLine(c, Offset(scanLeft, scanBottom), Offset(scanLeft + len, scanBottom), sw, StrokeCap.Round)
            drawLine(c, Offset(scanLeft, scanBottom), Offset(scanLeft, scanBottom - len), sw, StrokeCap.Round)
            // BR
            drawLine(c, Offset(scanRight, scanBottom), Offset(scanRight - len, scanBottom), sw, StrokeCap.Round)
            drawLine(c, Offset(scanRight, scanBottom), Offset(scanRight, scanBottom - len), sw, StrokeCap.Round)
            // Animated scan line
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
