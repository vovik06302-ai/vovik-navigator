package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GeoUtils
import com.example.data.RoadEventAlert
import com.example.data.RoadEventType
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceHigh
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.SignBlue
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber

fun roadEventIcon(type: RoadEventType): ImageVector = when (type) {
    RoadEventType.CAMERA -> Icons.Rounded.Videocam
    RoadEventType.POLICE -> Icons.Rounded.LocalPolice
    RoadEventType.DANGER -> Icons.Rounded.Warning
    RoadEventType.ROAD_WORKS -> Icons.Rounded.Construction
    RoadEventType.ACCIDENT -> Icons.Rounded.CarCrash
}

fun roadEventColor(type: RoadEventType): Color = when (type) {
    RoadEventType.CAMERA -> Color(0xFFB388FF)
    RoadEventType.POLICE -> SignBlue
    RoadEventType.DANGER -> TrafficModerateAmber
    RoadEventType.ROAD_WORKS -> Color(0xFFFF8F00)
    RoadEventType.ACCIDENT -> TrafficHeavyRed
}

@Composable
fun RoadEventAlertBanner(
    alert: RoadEventAlert,
    currentSpeedKmh: Float,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ev = alert.event
    val accent = roadEventColor(ev.type)
    val isOverspeed = ev.type == RoadEventType.CAMERA &&
        ev.speedLimitKmh != null &&
        currentSpeedKmh > ev.speedLimitKmh + 5f

    val borderAccent = if (isOverspeed) TrafficHeavyRed else accent
    val pulse by rememberInfiniteTransition(label = "ev_pulse").animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isOverspeed || ev.type == RoadEventType.ACCIDENT) 520 else 800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ev_alpha",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("road_event_alert_banner"),
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface.copy(alpha = 0.96f),
        border = BorderStroke(
            width = if (isOverspeed) 2.5.dp else 1.6.dp,
            color = borderAccent.copy(alpha = pulse),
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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(borderAccent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = roadEventIcon(ev.type),
                    contentDescription = ev.type.titleRu,
                    tint = borderAccent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isOverspeed) {
                        "КАМЕРА · СНИЗЬТЕ СКОРОСТЬ!"
                    } else {
                        "${ev.type.titleRu.uppercase()} · ЧЕРЕЗ ${GeoUtils.formatDistanceRu(alert.distanceMeters)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = borderAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (ev.type == RoadEventType.CAMERA && ev.speedLimitKmh != null) {
                        "Ограничение ${ev.speedLimitKmh} км/ч"
                    } else {
                        ev.type.alertPrefixRu
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (ev.note.isNotBlank()) {
                    Text(
                        text = ev.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_road_event_button"),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRoadEventSheet(
    onDismiss: () -> Unit,
    onAddEvent: (type: RoadEventType, speedLimitKmh: Int?, note: String, useMapCenter: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(RoadEventType.CAMERA) }
    var selectedSpeed by remember { mutableStateOf<Int?>(60) }
    var noteText by remember { mutableStateOf("") }
    var useMapCenter by remember { mutableStateOf(false) }

    val speedOptions = listOf(40, 60, 80, 90, 110)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CockpitSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Добавить на карту",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // 5 event type tiles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = RoadEventType.entries.chunked(2)
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { type ->
                            val isSelected = selectedType == type
                            val color = roadEventColor(type)
                            Surface(
                                onClick = { selectedType = type },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) color.copy(alpha = 0.22f) else CockpitSurfaceHigh,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) color else CockpitOutline.copy(alpha = 0.6f),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_event_type_${type.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = roadEventIcon(type),
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = type.shortLabelRu,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) color else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Speed limit selector strictly for Cameras
            if (selectedType == RoadEventType.CAMERA) {
                Text(
                    text = "Ограничение скорости (км/ч)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(speedOptions) { speed ->
                        FilterChip(
                            selected = selectedSpeed == speed,
                            onClick = { selectedSpeed = speed },
                            label = { Text("$speed") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = roadEventColor(RoadEventType.CAMERA).copy(alpha = 0.24f),
                                selectedLabelColor = roadEventColor(RoadEventType.CAMERA),
                            ),
                            modifier = Modifier.testTag("camera_speed_chip_$speed"),
                        )
                    }
                }
            }

            // Placement selector: My position vs Map center
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !useMapCenter,
                    onClick = { useMapCenter = false },
                    leadingIcon = { Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Моя позиция") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = useMapCenter,
                    onClick = { useMapCenter = true },
                    leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Центр карты") },
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("road_event_note_input"),
                placeholder = { Text("Комментарий (необязательно)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )

            Button(
                onClick = {
                    onAddEvent(selectedType, selectedSpeed, noteText, useMapCenter)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_add_road_event_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RouteCyan,
                    contentColor = OnRouteCyan,
                ),
            ) {
                Icon(roadEventIcon(selectedType), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Отметить: ${selectedType.shortLabelRu}",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
