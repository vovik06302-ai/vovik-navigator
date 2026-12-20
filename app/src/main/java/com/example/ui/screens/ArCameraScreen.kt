package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.SignScanUiState
import com.example.ui.NavigatorUiState
import com.example.ui.NavigatorViewModel
import com.example.ui.components.AddRoadEventSheet
import com.example.ui.components.ArRoadOverlay
import com.example.ui.components.ManeuverTopBanner
import com.example.ui.components.RoadEventAlertBanner
import com.example.ui.components.SignWarningBanner
import com.example.ui.components.SpeedometerBadge
import com.example.ui.components.TrafficLightAlertBanner
import com.example.ui.components.TrafficMapView
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val TAG = "ArCameraScreen"

@Composable
fun ArCameraScreen(
    state: NavigatorUiState,
    viewModel: NavigatorViewModel,
    onBackToMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }
    var showAddEventSheet by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setCameraPermission(granted)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.scanPhotoUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.setCameraPermission(granted)
    }

    // Periodic auto-scan when enabled and camera is active
    LaunchedEffect(state.hasCameraPermission, state.settings.autoSignScanEnabled, previewViewRef) {
        if (!state.hasCameraPermission || !state.settings.autoSignScanEnabled) return@LaunchedEffect
        while (isActive) {
            delay(7500L)
            val bmp = previewViewRef?.bitmap
            if (bmp != null) {
                viewModel.scanCameraBitmap(bmp, sourceLabel = "Авто AR")
            }
        }
    }

    val isScanning = state.signScanState is SignScanUiState.Scanning
    val arHeadingDeg = if (state.deviceOrientation.hasSensorData) {
        state.deviceOrientation.azimuthDeg
    } else {
        state.userBearingDeg
    }
    val routePoints = state.route?.polyline.orEmpty()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CockpitVoid),
    ) {
        val isLandscape = maxWidth > maxHeight
        if (state.hasCameraPermission) {
            // Live CameraX Preview
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ar_camera_preview"),
            )

            DisposableEffect(lifecycleOwner, previewViewRef) {
                val pv = previewViewRef
                var providerRef: ProcessCameraProvider? = null
                if (pv != null) {
                    val future = ProcessCameraProvider.getInstance(context)
                    future.addListener(
                        {
                            try {
                                val provider = future.get()
                                providerRef = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = pv.surfaceProvider
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                )
                                cameraBindError = null
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to bind CameraX preview", e)
                                cameraBindError = "Камера недоступна на этом устройстве."
                            }
                        },
                        ContextCompat.getMainExecutor(context),
                    )
                }
                onDispose {
                    try {
                        providerRef?.unbindAll()
                    } catch (_: Exception) {
                    }
                }
            }

            // Live 3D AR Road Route Corridor projected along real street waypoints
            ArRoadOverlay(
                routePolyline = routePoints,
                userPosition = state.userPosition,
                headingDeg = arHeadingDeg,
                pitchDeg = state.deviceOrientation.pitchDeg,
                trafficSeverity = state.currentTrafficSeverity,
                isScanning = isScanning,
                modifier = Modifier.fillMaxSize(),
            )

            // Subtle dark vignette at top/bottom for crisp HUD legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.58f), Color.Transparent)
                        )
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    ),
            )
        } else {
            // Permission Request Screen with atmospheric dusk windshield backdrop
            Image(
                painter = painterResource(id = R.drawable.img_ar_permission_bg_1797704153577),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CockpitVoid.copy(alpha = 0.58f)),
            )
            // Subtle preview of the AR route corridor behind the prompt
            ArRoadOverlay(
                routePolyline = routePoints,
                userPosition = state.userPosition,
                headingDeg = arHeadingDeg,
                pitchDeg = 0f,
                trafficSeverity = state.currentTrafficSeverity,
                isScanning = isScanning,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 380.dp)
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(24.dp),
                color = CockpitSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, CockpitOutline),
                tonalElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .background(RouteCyan.copy(alpha = 0.16f), CircleShape),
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
                        text = stringResource(R.string.label_camera_permission_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.label_camera_permission_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("grant_camera_permission_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan,
                            contentColor = OnRouteCyan,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.label_enable_camera),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_photo_permission_screen_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CockpitOutline),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Распознать знак по фото")
                    }
                }
            }
        }

        // Top HUD: Maneuver + Live Sign Warning Banner + Scan Status
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isLandscape) 460.dp else 600.dp)
                .align(if (isLandscape) Alignment.TopStart else Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = if (isLandscape) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp),
        ) {
            if (state.route != null) {
                ManeuverTopBanner(
                    maneuver = state.nextManeuver,
                    distanceMeters = state.distanceToManeuverMeters,
                )
            }

            // Active Road Event / Speed Camera Alert Banner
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

            // Active Traffic Light Alert Banner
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

            // Active Warning Sign Banner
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

            // Camera bind error OR AI Scan status feedback
            val bindErr = cameraBindError
            val statusMessage: Pair<String, Color>? = when {
                bindErr != null -> bindErr to TrafficHeavyRed
                state.signScanState is SignScanUiState.Error ->
                    state.signScanState.message to TrafficHeavyRed
                state.signScanState is SignScanUiState.NoSignFound ->
                    "В кадре не найдено знаков и светофоров" to MaterialTheme.colorScheme.onSurfaceVariant
                state.signScanState is SignScanUiState.Scanning ->
                    "Распознаём знаки и светофоры..." to RouteCyan
                else -> null
            }

            statusMessage?.let { (msg, color) ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CockpitSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.signScanState is SignScanUiState.Scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = RouteCyan,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (color == TrafficHeavyRed) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                            maxLines = 2,
                        )
                    }
                }
            }
        }

        // Corner PIP Mini-Map with live jam car icons (adapts cleanly for landscape)
        val pipBottom = if (isLandscape) 86.dp else 104.dp
        val pipWidth = if (isLandscape) 108.dp else 112.dp
        val pipHeight = if (isLandscape) 84.dp else 118.dp
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = pipBottom)
                .size(width = pipWidth, height = pipHeight)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onBackToMap)
                .testTag("ar_pip_minimap"),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, RouteCyan.copy(alpha = 0.7f)),
            color = CockpitSurface,
            shadowElevation = 8.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                TrafficMapView(
                    route = state.route,
                    showAlternatives = false,
                    jamCars = state.jamCars,
                    showTrafficCars = true,
                    userPosition = state.userPosition,
                    userBearingDeg = state.userBearingDeg,
                    darkMap = true,
                    followUser = true,
                    recenterTrigger = state.recenterTrigger,
                    isCompactPip = true,
                    roadEvents = state.allRoadEvents,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.route != null) "${state.totalJamCarsCount} авто" else "Карта",
                        style = MaterialTheme.typography.labelSmall,
                        color = RouteCyan,
                    )
                }
            }
        }

        // Quick-add camera / police / hazard / road works / accident button above PIP mini-map
        Surface(
            shape = CircleShape,
            color = CockpitSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.5.dp, RouteCyan.copy(alpha = 0.7f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = pipBottom + pipHeight + 10.dp),
        ) {
            IconButton(
                onClick = { showAddEventSheet = true },
                modifier = Modifier.testTag("ar_add_road_event_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddAlert,
                    contentDescription = stringResource(R.string.cd_add_road_event),
                    tint = RouteCyan,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Bottom AR Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpeedometerBadge(
                speedKmh = state.speedKmh,
                speedLimitKmh = state.activeSpeedLimitKmh,
                isOverspeeding = state.isOverspeeding,
            )

            // Center control pill: Auto-scan, Scan Now, Photo Scan, Voice
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CockpitSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, CockpitOutline),
                tonalElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Auto-scan toggle
                    Surface(
                        onClick = viewModel::toggleAutoSignScan,
                        shape = RoundedCornerShape(16.dp),
                        color = if (state.settings.autoSignScanEnabled) {
                            TrafficFreeGreen.copy(alpha = 0.22f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.testTag("toggle_auto_scan_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (state.settings.autoSignScanEnabled) "АВТО" else "РУЧН.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.settings.autoSignScanEnabled) {
                                    TrafficFreeGreen
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    // Manual Scan Shutter
                    Button(
                        onClick = {
                            val bmp = previewViewRef?.bitmap
                            if (bmp != null) {
                                viewModel.scanCameraBitmap(bmp, sourceLabel = "Камера AR")
                            } else {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        enabled = !isScanning,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scan_sign_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan,
                            contentColor = OnRouteCyan,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = stringResource(R.string.cd_scan_sign),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.label_scan_now),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Pick photo (zero storage permissions!)
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("pick_photo_sign_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = stringResource(R.string.cd_pick_photo),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Voice alert toggle
                    IconButton(
                        onClick = viewModel::toggleVoiceAlerts,
                        modifier = Modifier.testTag("ar_voice_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (state.settings.voiceAlertsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = stringResource(R.string.cd_voice_toggle),
                            tint = if (state.settings.voiceAlertsEnabled) RouteCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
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
