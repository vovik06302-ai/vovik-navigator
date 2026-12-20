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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val topMaxWidth = if (isLandscape) 460.dp else 600.dp
        val topAlign = if (isLandscape) Alignment.TopStart else Alignment.TopCenter

        // Full-bleed free-pannable interactive traffic map (only selected route when others are hidden)
        TrafficMapView(
            route = state.route,
            alternativeRoutes = state.alternativeRoutes,
            showAlternatives = state.showAlternativesOnMap,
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
                .widthIn(max = topMaxWidth)
                .align(topAlign)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = if (isLandscape) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp),
        ) {
            if (state.isNavigating && state.route != null) {
                ManeuverTopBanner(
                    maneuver = state.nextManeuver,
                    distanceMeters = state.distanceToManeuverMeters,
                )
            } else {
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
                            .padding(horizontal = 14.dp, vertical = if (isLandscape) 10.dp else 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        if (state.route != null) {
                            IconButton(
                                onClick = viewModel::clearActiveRoute,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("clear_active_route_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Сбросить маршрут",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            Text(
                                text = "Поиск",
                                style = MaterialTheme.typography.labelLarge,
                                color = RouteCyan,
                            )
                        }
                    }
                }
            }

            // Route error feedback banner (e.g., offline / address not found)
            AnimatedVisibility(visible = state.routeError != null && !showSearchSheet) {
                state.routeError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CockpitSurface.copy(alpha = 0.96f),
                        border = BorderStroke(1.2.dp, TrafficHeavyRed.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = TrafficHeavyRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TrafficHeavyRed,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = viewModel::clearRouteError) {
                                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = TrafficHeavyRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.route != null) {
                    TrafficJamChip(
                        trafficScore = state.route.trafficScore,
                        nextJam = state.nextJamAhead,
                        totalJamCars = if (state.settings.showTrafficCars) state.totalJamCarsCount else 0,
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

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
                                else -> "ОЖИДАНИЕ GPS"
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

            // Traffic Light Alert Banner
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

            // Road Sign Alert Banner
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
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(end = 12.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                if (state.route != null) {
                    MapControlButton(
                        onClick = viewModel::fitWholeRoute,
                        icon = Icons.Rounded.ZoomOutMap,
                        contentDescription = stringResource(R.string.cd_fit_route),
                        active = false,
                        testTag = "fit_route_button",
                    )
                }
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
        } else {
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
                if (state.route != null) {
                    MapControlButton(
                        onClick = viewModel::fitWholeRoute,
                        icon = Icons.Rounded.ZoomOutMap,
                        contentDescription = stringResource(R.string.cd_fit_route),
                        active = false,
                        testTag = "fit_route_button",
                    )
                }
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
        }

        // Bottom HUD Dock (responsive for both portrait and landscape)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isLandscape) 860.dp else 600.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = if (isLandscape) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 10.dp),
        ) {
            // Multiple Route Options Selector (visible while comparing; choosing a route hides others!)
            AnimatedVisibility(
                visible = !state.isNavigating && state.alternativeRoutes.size > 1 && state.showAlternativesOnMap,
            ) {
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
                            onClick = { viewModel.selectRoute(option, hideOthers = true) },
                        )
                    }
                }
            }

            if (isLandscape) {
                // Horizontal cockpit bottom bar: Speedometer + Route Dock + AR button side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SpeedometerBadge(
                        speedKmh = state.speedKmh,
                        speedLimitKmh = state.activeSpeedLimitKmh,
                        isOverspeeding = state.isOverspeeding,
                        modifier = Modifier.testTag("speedometer_badge"),
                    )

                    RouteActionDock(
                        state = state,
                        viewModel = viewModel,
                        onOpenSearch = { showSearchSheet = true },
                        modifier = Modifier.weight(1f),
                    )

                    Surface(
                        onClick = onOpenArCamera,
                        modifier = Modifier.testTag("open_ar_camera_button"),
                        shape = RoundedCornerShape(20.dp),
                        color = CockpitSurface.copy(alpha = 0.94f),
                        border = BorderStroke(1.5.dp, RouteCyan.copy(alpha = 0.85f)),
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.cd_switch_to_ar),
                                tint = RouteCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "AR",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = RouteCyan,
                            )
                        }
                    }
                }
            } else {
                // Portrait cockpit bottom dock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    SpeedometerBadge(
                        speedKmh = state.speedKmh,
                        speedLimitKmh = state.activeSpeedLimitKmh,
                        isOverspeeding = state.isOverspeeding,
                        modifier = Modifier.testTag("speedometer_badge"),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!state.isNavigating && state.alternativeRoutes.size > 1 && !state.showAlternativesOnMap) {
                            Surface(
                                onClick = viewModel::toggleShowAlternativesOnMap,
                                shape = RoundedCornerShape(20.dp),
                                color = CockpitSurface.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, CockpitOutline),
                                modifier = Modifier.testTag("show_alternatives_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.AltRoute, contentDescription = null, tint = RouteCyan, modifier = Modifier.size(18.dp))
                                    Text("Варианты", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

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
                }

                RouteActionDock(
                    state = state,
                    viewModel = viewModel,
                    onOpenSearch = { showSearchSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                )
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
                    text = "Сохранённые маршруты",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )

                if (state.savedDestinations.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurfaceHigh,
                        border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Здесь будут сохраняться только маршруты, которые вы введёте сами.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.savedDestinations, key = { it.id }) { saved ->
                            Surface(
                                onClick = {
                                    viewModel.buildRouteToSaved(saved)
                                    showSearchSheet = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = CockpitSurfaceHigh,
                                border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_dest_${saved.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = RouteCyan,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = saved.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (saved.query.isNotBlank() && !saved.query.equals(saved.displayName, ignoreCase = true)) {
                                            Text(
                                                text = saved.query,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeSavedDestination(saved.id) },
                                        modifier = Modifier.testTag("delete_saved_dest_${saved.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Удалить маршрут",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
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
private fun RouteActionDock(
    state: NavigatorUiState,
    viewModel: NavigatorViewModel,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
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
            if (state.route != null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSearch),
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
                            color = if (state.route.isFastest) TrafficFreeGreen else MaterialTheme.colorScheme.onSurface,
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
                        text = "${state.route.routeTag} · ${state.route.destinationName}",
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
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSearch),
                ) {
                    Text(
                        text = "Свободная поездка",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (state.isLoadingRoute) "Строим маршрут по дорогам..." else "Введите адрес назначения",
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
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_search_route_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan,
                            contentColor = OnRouteCyan,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Маршрут", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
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
