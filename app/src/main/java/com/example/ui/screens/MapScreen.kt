package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.GeoUtils
import com.example.data.NavRoute
import com.example.ui.NavigatorUiState
import com.example.ui.NavigatorViewModel
import com.example.ui.components.AddRoadEventSheet
import com.example.ui.components.ManeuverTopBanner
import com.example.ui.components.RoadEventAlertBanner
import com.example.ui.components.SignWarningBanner
import com.example.ui.components.SpeedometerBadge
import com.example.ui.components.TrafficJamChip
import com.example.ui.components.TrafficLightAlertBanner
import com.example.ui.components.TrafficMapView
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceHigh
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import com.example.ui.theme.TrafficModerateAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    state: NavigatorUiState,
    viewModel: NavigatorViewModel,
    onOpenArCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSearchSheet by remember { mutableStateOf(false) }
    var showAddEventSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.setLocationPermission(granted)
    }

    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.setLocationPermission(true)
        } else {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed free-pannable interactive traffic map with alternatives & moving jam car icons
        TrafficMapView(
            route = state.route,
            alternativeRoutes = state.alternativeRoutes,
            jamCars = state.jamCars,
            showTrafficCars = state.settings.showTrafficCars,
            userPosition = state.userPosition,
            userBearingDeg = state.userBearingDeg,
            darkMap = state.settings.darkMapEnabled,
            followUser = state.isFollowingUser,
            recenterTrigger = state.recenterTrigger,
            roadEvents = state.allRoadEvents,
            fitRouteTrigger = state.fitRouteTrigger,
            onUserPannedMap = viewModel::onUserPannedMap,
            onMapCenterChanged = viewModel::updateMapCenter,
            modifier = Modifier
                .fillMaxSize()
                .testTag("traffic_map_view"),
        )

        // Top HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.isNavigating) {
                ManeuverTopBanner(
                    maneuver = state.nextManeuver,
                    distanceMeters = state.distanceToManeuverMeters,
                )
            } else {
                // Quick address search pill when planning/comparing routes
                Surface(
                    onClick = { showSearchSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("top_search_bar_button"),
                    shape = RoundedCornerShape(20.dp),
                    color = CockpitSurface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.9f)),
                    tonalElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search_route),
                            tint = RouteCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = state.route?.destinationName ?: stringResource(R.string.label_route_search_hint),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Изменить",
                            style = MaterialTheme.typography.labelLarge,
                            color = RouteCyan,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrafficJamChip(
                    trafficScore = state.route?.trafficScore ?: 5,
                    nextJam = state.nextJamAhead,
                    totalJamCars = if (state.settings.showTrafficCars) state.totalJamCarsCount else 0,
                )

                val badgeColor = when {
                    state.isNavigating -> RouteCyan
                    state.hasGpsFix -> TrafficFreeGreen
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CockpitSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (state.isNavigating) Icons.Rounded.Navigation else Icons.Rounded.GpsFixed,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = when {
                                state.isNavigating -> stringResource(R.string.label_nav_active)
                                state.hasGpsFix -> stringResource(R.string.label_gps_live)
                                else -> "ОБЗОР КАРТЫ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                        )
                    }
                }
            }

            // Road Event / Speed Camera Alert Banner
            AnimatedVisibility(
                visible = state.activeRoadEventAlert != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                state.activeRoadEventAlert?.let { alert ->
                    RoadEventAlertBanner(
                        alert = alert,
                        currentSpeedKmh = state.speedKmh,
                        onDismiss = viewModel::dismissRoadEventAlert,
                    )
                }
            }

            // Traffic Light Alert Banner if recently recognized
            AnimatedVisibility(
                visible = state.activeTrafficLight != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                state.activeTrafficLight?.let { tl ->
                    TrafficLightAlertBanner(
                        trafficLight = tl,
                        onDismiss = viewModel::dismissActiveTrafficLight,
                    )
                }
            }

            // Road Sign Alert Banner if recently recognized
            AnimatedVisibility(
                visible = state.activeWarningSign != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                state.activeWarningSign?.let { sign ->
                    SignWarningBanner(
                        sign = sign,
                        isOverspeeding = state.isOverspeeding,
                        onDismiss = viewModel::dismissActiveWarning,
                    )
                }
            }
        }

        // Right-side floating control rail (strictly 48dp+ touch targets)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MapControlButton(
                onClick = { showAddEventSheet = true },
                icon = Icons.Rounded.AddAlert,
                contentDescription = stringResource(R.string.cd_add_road_event),
                active = false,
                testTag = "add_road_event_button",
            )
            MapControlButton(
                onClick = viewModel::toggleTrafficCars,
                icon = Icons.Rounded.DirectionsCar,
                contentDescription = stringResource(R.string.cd_toggle_traffic_cars),
                active = state.settings.showTrafficCars,
                testTag = "toggle_traffic_cars_button",
            )
            MapControlButton(
                onClick = viewModel::fitWholeRoute,
                icon = Icons.Rounded.ZoomOutMap,
                contentDescription = stringResource(R.string.cd_fit_route),
                active = false,
                testTag = "fit_route_button",
            )
            MapControlButton(
                onClick = viewModel::triggerRecenter,
                icon = Icons.Rounded.MyLocation,
                contentDescription = stringResource(R.string.cd_recenter_map),
                active = state.isFollowingUser,
                testTag = "recenter_map_button",
            )
            MapControlButton(
                onClick = viewModel::toggleDarkMap,
                icon = if (state.settings.darkMapEnabled) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(R.string.cd_map_style),
                active = false,
                testTag = "toggle_map_style_button",
            )
            MapControlButton(
                onClick = viewModel::toggleVoiceAlerts,
                icon = if (state.settings.voiceAlertsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                contentDescription = stringResource(R.string.cd_voice_toggle),
                active = state.settings.voiceAlertsEnabled,
                testTag = "toggle_voice_button",
            )
        }

        // Bottom HUD Dock: Speedometer + AR Launch Pill + Alternative Route Cards + "Поехали" Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                SpeedometerBadge(
                    speedKmh = state.speedKmh,
                    speedLimitKmh = state.activeSpeedLimitKmh,
                    isOverspeeding = state.isOverspeeding,
                )

                Surface(
                    onClick = onOpenArCamera,
                    modifier = Modifier.testTag("open_ar_camera_button"),
                    shape = RoundedCornerShape(24.dp),
                    color = CockpitSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.5.dp, RouteCyan.copy(alpha = 0.85f)),
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = stringResource(R.string.cd_switch_to_ar),
                            tint = RouteCyan,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "AR-камера",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = RouteCyan,
                        )
                    }
                }
            }

            // Multiple Route Options Selector (suggest fastest & avoid-jams routes before tapping "Поехали")
            AnimatedVisibility(visible = !state.isNavigating && state.alternativeRoutes.size > 1) {
                val fastestMinutes = state.alternativeRoutes.minOfOrNull { it.estimatedMinutes } ?: 0
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route_alternatives_row"),
                ) {
                    items(state.alternativeRoutes, key = { it.id }) { option ->
                        val isSelected = option.id == state.route?.id
                        val deltaMin = option.estimatedMinutes - fastestMinutes
                        RouteAlternativeCard(
                            route = option,
                            selected = isSelected,
                            deltaMinutes = deltaMin,
                            onClick = { viewModel.selectRoute(option) },
                        )
                    }
                }
            }

            // Route ETA & "Поехали" / "Завершить" Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = CockpitSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.85f)),
                tonalElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showSearchSheet = true },
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "${state.remainingMinutes} мин",
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp,
                                color = if (state.route?.isFastest == true) TrafficFreeGreen else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.alignByBaseline(),
                            )
                            Text(
                                text = GeoUtils.formatDistanceRu(state.remainingDistanceMeters),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                        Text(
                            text = state.route?.let { "${it.routeTag} · ${it.destinationName}" } ?: "Выберите маршрут",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    if (state.isLoadingRoute) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = RouteCyan,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Button(
                            onClick = {
                                if (state.isNavigating) {
                                    viewModel.stopNavigation()
                                } else {
                                    viewModel.startNavigation()
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("go_navigation_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isNavigating) TrafficHeavyRed else RouteCyan,
                                contentColor = if (state.isNavigating) MaterialTheme.colorScheme.onError else OnRouteCyan,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isNavigating) Icons.Rounded.Close else Icons.Rounded.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isNavigating) {
                                    stringResource(R.string.label_stop_nav)
                                } else {
                                    stringResource(R.string.label_go)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSearchSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showSearchSheet = false
                viewModel.clearRouteError()
            },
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
                    text = stringResource(R.string.label_route_search_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("route_search_input"),
                        placeholder = {
                            Text(stringResource(R.string.label_route_search_hint))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Button(
                        onClick = {
                            if (searchQuery.isNotBlank()) {
                                viewModel.buildRouteToQuery(searchQuery)
                                showSearchSheet = false
                            }
                        },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("build_route_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan,
                            contentColor = OnRouteCyan,
                        ),
                    ) {
                        Text(stringResource(R.string.label_build_route), fontWeight = FontWeight.Bold)
                    }
                }

                state.routeError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TrafficHeavyRed,
                    )
                }

                Text(
                    text = "Популярные направления",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.presets, key = { it.id }) { preset ->
                        Surface(
                            onClick = {
                                viewModel.loadPresetRoute(preset)
                                showSearchSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = CockpitSurfaceHigh,
                            border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preset_${preset.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                val scoreColor = if (preset.expectedTrafficScore >= 7) {
                                    TrafficHeavyRed
                                } else {
                                    TrafficModerateAmber
                                }
                                Box(
                                    modifier = Modifier
                                        .background(scoreColor.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = "${preset.expectedTrafficScore} б.",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = scoreColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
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

@Composable
private fun RouteAlternativeCard(
    route: NavRoute,
    selected: Boolean,
    deltaMinutes: Int,
    onClick: () -> Unit,
) {
    val accent = when {
        route.isFastest -> TrafficFreeGreen
        route.trafficScore <= 4 -> RouteCyan
        route.trafficScore >= 7 -> TrafficHeavyRed
        else -> TrafficModerateAmber
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) CockpitSurfaceHigh.copy(alpha = 0.97f) else CockpitSurface.copy(alpha = 0.90f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent else CockpitOutline.copy(alpha = 0.7f),
        ),
        tonalElevation = if (selected) 8.dp else 3.dp,
        modifier = Modifier.testTag("route_option_${route.id}"),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 132.dp)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (route.isFastest) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = TrafficFreeGreen,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = route.routeTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${route.estimatedMinutes} мин",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (deltaMinutes > 0) {
                    Text(
                        text = "+$deltaMinutes",
                        style = MaterialTheme.typography.labelSmall,
                        color = TrafficModerateAmber,
                    )
                }
            }
            Text(
                text = "${GeoUtils.formatDistanceRu(route.totalDistanceMeters)} · ${route.trafficScore} б.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MapControlButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
) {
    Surface(
        shape = CircleShape,
        color = if (active) RouteCyan.copy(alpha = 0.22f) else CockpitSurface.copy(alpha = 0.92f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) RouteCyan else CockpitOutline,
        ),
        tonalElevation = 6.dp,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) RouteCyan else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
