package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RecognizedSign
import com.example.data.RoadSignType
import com.example.data.SignSeverity
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.SignBlack
import com.example.ui.theme.SignBlue
import com.example.ui.theme.SignWhite
import com.example.ui.theme.SignYellow
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RoadSignBadge(
    type: RoadSignType,
    speedLimitKmh: Int? = null,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.45f

            when (type) {
                RoadSignType.SPEED_LIMIT -> {
                    drawCircle(color = SignWhite, radius = r)
                    drawCircle(
                        color = TrafficHeavyRed,
                        radius = r * 0.90f,
                        style = Stroke(width = w * 0.14f),
                    )
                }
                RoadSignType.STOP -> {
                    val oct = Path().apply {
                        for (i in 0 until 8) {
                            val angle = (i * 45.0 - 22.5) * PI / 180.0
                            val px = cx + r * cos(angle).toFloat()
                            val py = cy + r * sin(angle).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(oct, color = SignWhite)
                    val inner = Path().apply {
                        val ir = r * 0.88f
                        for (i in 0 until 8) {
                            val angle = (i * 45.0 - 22.5) * PI / 180.0
                            val px = cx + ir * cos(angle).toFloat()
                            val py = cy + ir * sin(angle).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(inner, color = TrafficHeavyRed)
                }
                RoadSignType.YIELD -> {
                    val tri = Path().apply {
                        moveTo(cx - r * 0.96f, cy - r * 0.68f)
                        lineTo(cx + r * 0.96f, cy - r * 0.68f)
                        lineTo(cx, cy + r * 0.90f)
                        close()
                    }
                    drawPath(tri, color = SignWhite)
                    drawPath(tri, color = TrafficHeavyRed, style = Stroke(width = w * 0.13f))
                }
                RoadSignType.NO_ENTRY -> {
                    drawCircle(color = TrafficHeavyRed, radius = r)
                    drawRoundRect(
                        color = SignWhite,
                        topLeft = Offset(cx - r * 0.66f, cy - r * 0.19f),
                        size = Size(r * 1.32f, r * 0.38f),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                }
                RoadSignType.MAIN_ROAD -> {
                    rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                        drawRoundRect(
                            color = SignWhite,
                            topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
                            size = Size(r * 1.44f, r * 1.44f),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                        drawRoundRect(
                            color = SignYellow,
                            topLeft = Offset(cx - r * 0.54f, cy - r * 0.54f),
                            size = Size(r * 1.08f, r * 1.08f),
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                        drawRoundRect(
                            color = SignBlack,
                            topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
                            size = Size(r * 1.44f, r * 1.44f),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(width = 2.5f),
                        )
                    }
                }
                RoadSignType.NO_PARKING -> {
                    drawCircle(color = SignBlue, radius = r)
                    drawCircle(color = TrafficHeavyRed, radius = r * 0.88f, style = Stroke(width = w * 0.13f))
                    drawLine(
                        color = TrafficHeavyRed,
                        start = Offset(cx - r * 0.56f, cy - r * 0.56f),
                        end = Offset(cx + r * 0.56f, cy + r * 0.56f),
                        strokeWidth = w * 0.11f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = TrafficHeavyRed,
                        start = Offset(cx + r * 0.56f, cy - r * 0.56f),
                        end = Offset(cx - r * 0.56f, cy + r * 0.56f),
                        strokeWidth = w * 0.11f,
                        cap = StrokeCap.Round,
                    )
                }
                RoadSignType.NO_OVERTAKING -> {
                    drawCircle(color = SignWhite, radius = r)
                    drawCircle(color = TrafficHeavyRed, radius = r * 0.88f, style = Stroke(width = w * 0.13f))
                    // Left red car silhouette
                    drawRoundRect(
                        color = TrafficHeavyRed,
                        topLeft = Offset(cx - r * 0.52f, cy - r * 0.15f),
                        size = Size(r * 0.42f, r * 0.34f),
                        cornerRadius = CornerRadius(5f, 5f),
                    )
                    // Right black car silhouette
                    drawRoundRect(
                        color = SignBlack,
                        topLeft = Offset(cx + r * 0.10f, cy - r * 0.15f),
                        size = Size(r * 0.42f, r * 0.34f),
                        cornerRadius = CornerRadius(5f, 5f),
                    )
                }
                RoadSignType.TURN_RESTRICTION -> {
                    drawCircle(color = SignWhite, radius = r)
                    drawCircle(color = TrafficHeavyRed, radius = r * 0.88f, style = Stroke(width = w * 0.13f))
                    drawLine(
                        color = SignBlack,
                        start = Offset(cx - r * 0.18f, cy + r * 0.42f),
                        end = Offset(cx - r * 0.18f, cy - r * 0.18f),
                        strokeWidth = w * 0.08f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = SignBlack,
                        start = Offset(cx - r * 0.18f, cy - r * 0.18f),
                        end = Offset(cx + r * 0.32f, cy - r * 0.18f),
                        strokeWidth = w * 0.08f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = TrafficHeavyRed,
                        start = Offset(cx - r * 0.55f, cy + r * 0.55f),
                        end = Offset(cx + r * 0.55f, cy - r * 0.55f),
                        strokeWidth = w * 0.10f,
                        cap = StrokeCap.Round,
                    )
                }
                RoadSignType.PEDESTRIAN -> {
                    drawRoundRect(
                        color = SignWhite,
                        topLeft = Offset(cx - r * 0.86f, cy - r * 0.86f),
                        size = Size(r * 1.72f, r * 1.72f),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                    drawRoundRect(
                        color = SignBlue,
                        topLeft = Offset(cx - r * 0.78f, cy - r * 0.78f),
                        size = Size(r * 1.56f, r * 1.56f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    val tri = Path().apply {
                        moveTo(cx, cy - r * 0.55f)
                        lineTo(cx + r * 0.56f, cy + r * 0.50f)
                        lineTo(cx - r * 0.56f, cy + r * 0.50f)
                        close()
                    }
                    drawPath(tri, color = SignWhite)
                    // Crosswalk stripes
                    for (i in -1..1) {
                        drawRect(
                            color = SignBlack,
                            topLeft = Offset(cx + i * r * 0.22f - r * 0.06f, cy + r * 0.24f),
                            size = Size(r * 0.12f, r * 0.16f),
                        )
                    }
                    drawCircle(color = SignBlack, radius = r * 0.09f, center = Offset(cx, cy - r * 0.15f))
                }
                RoadSignType.CHILDREN,
                RoadSignType.SLIPPERY,
                RoadSignType.ROAD_WORKS,
                RoadSignType.OTHER -> {
                    val tri = Path().apply {
                        moveTo(cx, cy - r * 0.88f)
                        lineTo(cx + r * 0.94f, cy + r * 0.72f)
                        lineTo(cx - r * 0.94f, cy + r * 0.72f)
                        close()
                    }
                    val fill = if (type == RoadSignType.ROAD_WORKS) SignYellow else SignWhite
                    drawPath(tri, color = fill)
                    drawPath(tri, color = TrafficHeavyRed, style = Stroke(width = w * 0.12f))
                }
            }
        }

        // Overlay crisp label for text-based GOST signs
        when (type) {
            RoadSignType.SPEED_LIMIT -> {
                Text(
                    text = (speedLimitKmh ?: 60).toString(),
                    color = SignBlack,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.34f).sp,
                )
            }
            RoadSignType.STOP -> {
                Text(
                    text = "STOP",
                    color = SignWhite,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.23f).sp,
                    letterSpacing = 0.5.sp,
                )
            }
            RoadSignType.CHILDREN,
            RoadSignType.SLIPPERY,
            RoadSignType.ROAD_WORKS,
            RoadSignType.OTHER -> {
                Text(
                    text = "!",
                    color = SignBlack,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.42f).sp,
                    modifier = Modifier.padding(top = size * 0.16f),
                )
            }
            else -> Unit
        }
    }
}

@Composable
fun SignWarningBanner(
    sign: RecognizedSign,
    isOverspeeding: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        isOverspeeding || sign.severity == SignSeverity.CRITICAL -> TrafficHeavyRed
        sign.severity == SignSeverity.WARNING -> TrafficModerateAmber
        else -> SignBlue
    }
    val pulse by rememberInfiniteTransition(label = "sign_pulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sign_warning_banner"),
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = if (isOverspeeding || sign.severity == SignSeverity.CRITICAL) 2.dp else 1.5.dp,
            color = accent.copy(alpha = if (isOverspeeding || sign.severity == SignSeverity.CRITICAL) pulse else 0.9f),
        ),
        tonalElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoadSignBadge(
                type = sign.type,
                speedLimitKmh = sign.speedLimitKmh,
                size = 54.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isOverspeeding) "ПРЕВЫШЕНИЕ СКОРОСТИ" else sign.severity.labelRu.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
                Text(
                    text = sign.titleRu,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sign.warningMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_sign_warning_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_alert),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
