package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Intent
import com.example.R
import com.example.data.RoadSignType
import com.example.data.SignSeverity
import com.example.data.TrafficSeverity
import com.example.sensors.TtsStatus
import com.example.ui.NavigatorUiState
import com.example.ui.NavigatorViewModel
import com.example.ui.components.AddRoadEventSheet
import com.example.ui.components.GitHubUpdateCard
import com.example.ui.components.RoadSignBadge
import com.example.ui.components.TrafficLightBadge
import com.example.ui.components.roadEventColor
import com.example.ui.components.roadEventIcon
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceHigh
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SignFilter(val labelRu: String) {
    ALL("Все"),
    CRITICAL("Опасные"),
    SPEED("Скорость"),
    WARNING("Внимание"),
}

@Composable
fun SignsJournalScreen(
    state: NavigatorUiState,
    viewModel: NavigatorViewModel,
    onOpenArCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(SignFilter.ALL) }
    var showAddEventSheet by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale("ru", "RU")) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.scanPhotoUri(uri)
        }
    }

    val filteredSigns = remember(state.signHistory, selectedFilter) {
        when (selectedFilter) {
            SignFilter.ALL -> state.signHistory
            SignFilter.CRITICAL -> state.signHistory.filter { it.severity == SignSeverity.CRITICAL }
            SignFilter.SPEED -> state.signHistory.filter { it.type == RoadSignType.SPEED_LIMIT }
            SignFilter.WARNING -> state.signHistory.filter { it.severity == SignSeverity.WARNING }
        }
    }

    val congestedSegments = remember(state.route) {
        state.route?.trafficSegments?.filter { it.severity != TrafficSeverity.FREE }.orEmpty()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CockpitVoid),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Знаки и пробки",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Знаков: ${state.signHistory.size} · светофоров: ${state.trafficLightHistory.size} · меток: ${state.allRoadEvents.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.signHistory.isNotEmpty() || state.trafficLightHistory.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::clearSignHistory,
                            modifier = Modifier.testTag("clear_signs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_clear_signs),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Russian TextToSpeech Voice Alerts Control Card
            item {
                val voiceEnabled = state.settings.voiceAlertsEnabled
                val ttsReady = state.ttsStatus == TtsStatus.READY
                val statusLabel = when {
                    !voiceEnabled -> "Озвучка выключена"
                    state.ttsStatus == TtsStatus.INITIALIZING -> "Подключение русского голоса..."
                    state.ttsStatus == TtsStatus.UNAVAILABLE -> "Русский пакет голоса не найден"
                    else -> "Русский голос готов (камеры, знаки, повороты)"
                }
                val accentColor = when {
                    !voiceEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    state.ttsStatus == TtsStatus.UNAVAILABLE -> TrafficModerateAmber
                    else -> RouteCyan
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_alerts_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(accentColor.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    contentDescription = stringResource(R.string.cd_voice_toggle),
                                    tint = accentColor,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Голосовые подсказки",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accentColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = voiceEnabled,
                                onCheckedChange = { viewModel.toggleVoiceAlerts() },
                                modifier = Modifier.testTag("voice_alerts_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OnRouteCyan,
                                    checkedTrackColor = RouteCyan,
                                ),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = viewModel::testVoiceAlerts,
                                enabled = ttsReady,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_voice_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RouteCyan.copy(alpha = 0.6f)),
                            ) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Проверить звук", maxLines = 1)
                            }
                            if (state.ttsStatus == TtsStatus.UNAVAILABLE) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_tts_settings_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, TrafficModerateAmber.copy(alpha = 0.7f)),
                                ) {
                                    Text("Настройки TTS", color = TrafficModerateAmber, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Traffic Jam Segments on Current Route
            item {
                Text(
                    text = "Заторы на маршруте",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (congestedSegments.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, TrafficFreeGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Traffic,
                                contentDescription = null,
                                tint = TrafficFreeGreen,
                            )
                            Text(
                                text = "На текущем маршруте пробок нет",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            } else {
                items(congestedSegments, key = { it.id }) { seg ->
                    val segCars = state.jamCars.count { it.segmentId == seg.id }
                    val accent = when (seg.severity) {
                        TrafficSeverity.STANDSTILL, TrafficSeverity.HEAVY -> TrafficHeavyRed
                        TrafficSeverity.MODERATE -> TrafficModerateAmber
                        TrafficSeverity.FREE -> TrafficFreeGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = seg.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${seg.severity.labelRu} · $segCars машин · ~${seg.severity.avgSpeedKmh.toInt()} км/ч",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "+${seg.delayMinutes} мин",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                )
                            }
                        }
                    }
                }
            }

            // Speed Cameras & User-Reported Road Events Section
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Камеры и события на карте",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { showAddEventSheet = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("journal_add_road_event_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan.copy(alpha = 0.2f),
                            contentColor = RouteCyan,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Icon(Icons.Rounded.AddAlert, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Добавить", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(roadEventColor(com.example.data.RoadEventType.CAMERA).copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = roadEventColor(com.example.data.RoadEventType.CAMERA),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Камер по маршруту (OSM): ${state.osmCameras.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Ваших отметок на карте: ${state.userRoadEvents.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (state.userRoadEvents.isNotEmpty()) {
                items(state.userRoadEvents, key = { "ev_${it.id}" }) { ev ->
                    val evColor = roadEventColor(ev.type)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, evColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(evColor.copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = roadEventIcon(ev.type),
                                    contentDescription = ev.type.titleRu,
                                    tint = evColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (ev.speedLimitKmh != null) {
                                        "${ev.type.titleRu} · ${ev.speedLimitKmh} км/ч"
                                    } else {
                                        ev.type.titleRu
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        if (ev.note.isNotBlank()) {
                                            append(ev.note)
                                            append(" · ")
                                        }
                                        append(timeFormat.format(Date(ev.createdAtMs)))
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeRoadEvent(ev.id) },
                                modifier = Modifier.testTag("delete_road_event_${ev.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить отметку",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Recent Traffic Lights Section
            if (state.trafficLightHistory.isNotEmpty()) {
                item {
                    Text(
                        text = "Распознанные светофоры",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.trafficLightHistory.take(8), key = { it.id }) { tl ->
                            val tlColor = when (tl.color) {
                                com.example.data.TrafficLightColor.RED -> TrafficHeavyRed
                                com.example.data.TrafficLightColor.YELLOW -> TrafficModerateAmber
                                com.example.data.TrafficLightColor.GREEN -> TrafficFreeGreen
                                com.example.data.TrafficLightColor.NONE -> CockpitOutline
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CockpitSurface,
                                border = BorderStroke(1.dp, tlColor.copy(alpha = 0.55f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TrafficLightBadge(activeColor = tl.color, height = 42.dp)
                                    Column {
                                        Text(
                                            text = when (tl.color) {
                                                com.example.data.TrafficLightColor.RED -> "Красный"
                                                com.example.data.TrafficLightColor.YELLOW -> "Жёлтый"
                                                com.example.data.TrafficLightColor.GREEN -> "Зелёный"
                                                com.example.data.TrafficLightColor.NONE -> "Нет"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tlColor,
                                        )
                                        Text(
                                            text = timeFormat.format(Date(tl.timestampMs)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recognized Road Signs Section
            item {
                Text(
                    text = "Журнал дорожных знаков",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SignFilter.entries) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.labelRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RouteCyan.copy(alpha = 0.22f),
                                selectedLabelColor = RouteCyan,
                            ),
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredSigns.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(CockpitSurfaceHigh, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    tint = RouteCyan,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.label_empty_signs_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.label_empty_signs_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onOpenArCamera,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("journal_open_ar_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RouteCyan,
                                        contentColor = OnRouteCyan,
                                    ),
                                ) {
                                    Text("AR-камера", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("journal_pick_photo_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CockpitOutline),
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Фото", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredSigns, key = { it.id }) { sign ->
                    val accent = when (sign.severity) {
                        SignSeverity.CRITICAL -> TrafficHeavyRed
                        SignSeverity.WARNING -> TrafficModerateAmber
                        SignSeverity.INFO -> RouteCyan
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RoadSignBadge(
                                type = sign.type,
                                speedLimitKmh = sign.speedLimitKmh,
                                size = 50.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sign.titleRu,
                                    style = MaterialTheme.typography.titleMedium,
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
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${(sign.confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                    Text(
                                        text = "· ${sign.source} · ${timeFormat.format(Date(sign.timestampMs))}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // GitHub App Update Card
            item {
                Spacer(modifier = Modifier.height(6.dp))
                GitHubUpdateCard(
                    isAutoUpdateConfigured = state.isAutoUpdateConfigured,
                    configuredRepoSlug = state.configuredRepoSlug,
                    updateState = state.updateCheckState,
                    downloadState = state.updateDownloadState,
                    onCheckUpdate = { viewModel.checkGitHubUpdate(silent = false) },
                    onStartDownload = viewModel::startUpdateDownload,
                    onInstallUpdate = viewModel::installDownloadedUpdate,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAddEventSheet) {
        AddRoadEventSheet(
            onDismiss = { showAddEventSheet = false },
            onAddEvent = { type, speedLimitKmh, note, useMapCenter ->
                viewModel.addRoadEvent(type, speedLimitKmh, note, useMapCenter)
            },
        )
    }
}
