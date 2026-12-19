package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Traffic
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DetectedTrafficLight
import com.example.data.TrafficLightColor
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber

@Composable
fun TrafficLightBadge(
    activeColor: TrafficLightColor,
    height: Dp = 64.dp,
    modifier: Modifier = Modifier,
) {
    val width = height * 0.44f
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val w = size.width
        val h = size.height
        val corner = w * 0.34f

        // Obsidian traffic light housing
        drawRoundRect(
            color = Color(0xFF0E141B),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner),
        )
        drawRoundRect(
            color = CockpitOutline,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 2.5f),
        )

        val lampRadius = w * 0.27f
        val positionsY = listOf(h * 0.20f, h * 0.50f, h * 0.80f)
        val lampConfigs = listOf(
            Triple(TrafficLightColor.RED, TrafficHeavyRed, Color(0xFF3A1215)),
            Triple(TrafficLightColor.YELLOW, TrafficModerateAmber, Color(0xFF3A2B12)),
            Triple(TrafficLightColor.GREEN, TrafficFreeGreen, Color(0xFF10321E)),
        )

        lampConfigs.forEachIndexed { idx, (lampType, bright, dim) ->
            val center = Offset(w / 2f, positionsY[idx])
            val isOn = activeColor == lampType
            if (isOn) {
                drawCircle(color = bright.copy(alpha = 0.36f), radius = lampRadius * 1.48f, center = center)
                drawCircle(color = bright, radius = lampRadius, center = center)
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = lampRadius * 0.36f,
                    center = Offset(center.x - lampRadius * 0.22f, center.y - lampRadius * 0.22f),
                )
            } else {
                drawCircle(color = dim, radius = lampRadius, center = center)
            }
        }
    }
}

@Composable
fun TrafficLightAlertBanner(
    trafficLight: DetectedTrafficLight,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when (trafficLight.color) {
        TrafficLightColor.RED -> TrafficHeavyRed
        TrafficLightColor.YELLOW -> TrafficModerateAmber
        TrafficLightColor.GREEN -> TrafficFreeGreen
        TrafficLightColor.NONE -> CockpitOutline
    }

    val pulse by rememberInfiniteTransition(label = "tl_pulse").animateFloat(
        initialValue = 0.48f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (trafficLight.color == TrafficLightColor.RED) 480 else 750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tl_pulse_alpha",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("traffic_light_alert_banner"),
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface.copy(alpha = 0.96f),
        border = BorderStroke(
            width = if (trafficLight.color == TrafficLightColor.RED) 2.5.dp else 1.8.dp,
            color = accent.copy(alpha = if (trafficLight.color == TrafficLightColor.RED) pulse else 0.9f),
        ),
        tonalElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrafficLightBadge(
                activeColor = trafficLight.color,
                height = 60.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Traffic,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "СВЕТОФОР · ${(trafficLight.confidence * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
                Text(
                    text = trafficLight.color.headlineRu,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = trafficLight.noteRu.ifBlank { trafficLight.color.adviceRu },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_traffic_light_button"),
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
