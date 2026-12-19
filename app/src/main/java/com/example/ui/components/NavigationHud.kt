package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GeoUtils
import com.example.data.ManeuverType
import com.example.data.RouteManeuver
import com.example.data.TrafficSeverity
import com.example.ui.NextJamInfo
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TelemetryFontFamily
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber

fun maneuverIcon(type: ManeuverType): ImageVector = when (type) {
    ManeuverType.STRAIGHT -> Icons.Rounded.Straight
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.UTURN -> Icons.Rounded.UTurnLeft
    ManeuverType.ARRIVE -> Icons.Rounded.Flag
}

@Composable
fun ManeuverTopBanner(
    maneuver: RouteManeuver?,
    distanceMeters: Double,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = CockpitSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.85f)),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(RouteCyan.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = maneuverIcon(maneuver?.type ?: ManeuverType.STRAIGHT),
                    contentDescription = maneuver?.instruction,
                    tint = RouteCyan,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = GeoUtils.formatDistanceRu(distanceMeters),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = maneuver?.streetName ?: "Поиск маршрута...",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun SpeedometerBadge(
    speedKmh: Float,
    speedLimitKmh: Int?,
    isOverspeeding: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isOverspeeding) TrafficHeavyRed else CockpitOutline
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (isOverspeeding) TrafficHeavyRed.copy(alpha = 0.25f) else CockpitSurface.copy(alpha = 0.92f),
        border = BorderStroke(if (isOverspeeding) 2.5.dp else 1.dp, borderColor),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.size(68.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = speedKmh.toInt().toString(),
                fontFamily = TelemetryFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = if (isOverspeeding) TrafficHeavyRed else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (speedLimitKmh != null) "до $speedLimitKmh" else "км/ч",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun TrafficJamChip(
    trafficScore: Int,
    nextJam: NextJamInfo?,
    totalJamCars: Int,
    modifier: Modifier = Modifier,
) {
    val severity = nextJam?.segment?.severity ?: TrafficSeverity.FREE
    val accent = when (severity) {
        TrafficSeverity.FREE -> TrafficFreeGreen
        TrafficSeverity.MODERATE -> TrafficModerateAmber
        TrafficSeverity.HEAVY, TrafficSeverity.STANDSTILL -> TrafficHeavyRed
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column {
                Text(
                    text = "$trafficScore баллов · $totalJamCars авто",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = if (nextJam != null) {
                        "${nextJam.segment.severity.labelRu} через ${GeoUtils.formatDistanceRu(nextJam.distanceMeters)}"
                    } else {
                        "Дорога свободна"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    maxLines = 1,
                )
            }
        }
    }
}
