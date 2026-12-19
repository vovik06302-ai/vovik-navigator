package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DetectedTrafficLight
import com.example.data.GeoUtils
import com.example.data.GitHubUpdateRepository
import com.example.data.JamCar
import com.example.data.LatLngPoint
import com.example.data.ManeuverType
import com.example.data.NavRoute
import com.example.data.NavigatorSettings
import com.example.data.RoadSignAiRepository
import com.example.data.RecognizedSign
import com.example.data.RouteManeuver
import com.example.data.RoutePreset
import com.example.data.RoutingRepository
import com.example.data.SettingsStore
import com.example.data.SignScanUiState
import com.example.data.TrafficLightColor
import com.example.data.TrafficSegment
import com.example.data.TrafficSeverity
import com.example.data.UpdateCheckState
import com.example.sensors.DeviceOrientation
import com.example.sensors.DeviceOrientationTracker
import com.example.sensors.LocationTracker
import com.example.sensors.VoiceAlertManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "NavigatorViewModel"

data class NextJamInfo(
    val segment: TrafficSegment,
    val distanceMeters: Double,
    val carsCount: Int,
)

data class NavigatorUiState(
    val route: NavRoute? = null,
    val isLoadingRoute: Boolean = false,
    val routeError: String? = null,
    val presets: List<RoutePreset> = emptyList(),
    val userPosition: LatLngPoint = LatLngPoint(55.7578, 37.6156),
    val userBearingDeg: Float = 240f,
    val speedKmh: Float = 0f,
    val isDemoDriving: Boolean = false,
    val hasGpsPermission: Boolean = false,
    val hasGpsFix: Boolean = false,
    val hasCameraPermission: Boolean = false,
    val progressMeters: Double = 0.0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingMinutes: Int = 0,
    val nextManeuver: RouteManeuver? = null,
    val distanceToManeuverMeters: Double = 0.0,
    val currentTrafficSeverity: TrafficSeverity = TrafficSeverity.FREE,
    val nextJamAhead: NextJamInfo? = null,
    val jamCars: List<JamCar> = emptyList(),
    val totalJamCarsCount: Int = 0,
    val deviceOrientation: DeviceOrientation = DeviceOrientation(),
    val arTurnDeltaDeg: Float = 0f,
    val settings: NavigatorSettings = NavigatorSettings(),
    val signScanState: SignScanUiState = SignScanUiState.Idle,
    val activeWarningSign: RecognizedSign? = null,
    val activeSpeedLimitKmh: Int? = null,
    val signHistory: List<RecognizedSign> = emptyList(),
    val activeTrafficLight: DetectedTrafficLight? = null,
    val trafficLightHistory: List<DetectedTrafficLight> = emptyList(),
    val updateCheckState: UpdateCheckState = UpdateCheckState.Idle,
    val recenterTrigger: Int = 0,
) {
    val isOverspeeding: Boolean
        get() = activeSpeedLimitKmh != null && speedKmh > (activeSpeedLimitKmh + 5f)
}

class NavigatorViewModel(application: Application) : AndroidViewModel(application) {
    private val routingRepo = RoutingRepository()
    private val signAiRepo = RoadSignAiRepository()
    private val updateRepo = GitHubUpdateRepository()
    private val settingsStore = SettingsStore(application)
    private val orientationTracker = DeviceOrientationTracker(application)
    private val locationTracker = LocationTracker(application)
    private val voiceAlerts = VoiceAlertManager(application)

    private val _uiState = MutableStateFlow(
        NavigatorUiState(presets = routingRepo.presets)
    )
    val uiState: StateFlow<NavigatorUiState> = _uiState.asStateFlow()

    private var cumDistances = DoubleArray(0)
    private var segmentsById: Map<String, TrafficSegment> = emptyMap()
    private var segmentCumDists: Map<String, DoubleArray> = emptyMap()

    private var carAnimJob: Job? = null
    private var demoDriveJob: Job? = null
    private var gpsJob: Job? = null
    private var alertDismissJob: Job? = null
    private var trafficLightDismissJob: Job? = null
    private var lastJamAnnouncementSegId: String? = null
    private var lastSpokenLightColor: TrafficLightColor = TrafficLightColor.NONE
    private var lastSpokenLightAtMs: Long = 0L
    private var tickCount = 0

    init {
        observeSettings()
        observeOrientation()
        startTrafficCarAnimation()
        loadPresetRoute(routingRepo.presets.first())
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    private fun observeOrientation() {
        viewModelScope.launch {
            orientationTracker.orientation.collect { ori ->
                _uiState.update { state ->
                    val targetBearing = computeManeuverTargetBearing(state)
                    val turnDelta = if (ori.hasSensorData) {
                        GeoUtils.normalizeAngleDelta(targetBearing, ori.azimuthDeg)
                    } else {
                        GeoUtils.normalizeAngleDelta(targetBearing, state.userBearingDeg)
                    }
                    state.copy(
                        deviceOrientation = ori,
                        arTurnDeltaDeg = turnDelta.coerceIn(-75f, 75f),
                    )
                }
            }
        }
    }

    fun startSensors() {
        orientationTracker.start()
    }

    fun stopSensors() {
        orientationTracker.stop()
    }

    fun setCameraPermission(granted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = granted) }
    }

    fun setLocationPermission(granted: Boolean) {
        val wasGranted = _uiState.value.hasGpsPermission
        _uiState.update { it.copy(hasGpsPermission = granted) }
        if (granted && !wasGranted) {
            startGpsUpdates()
        } else if (!granted) {
            gpsJob?.cancel()
            gpsJob = null
            _uiState.update { it.copy(hasGpsFix = false) }
        }
    }

    private fun startGpsUpdates() {
        gpsJob?.cancel()
        gpsJob = viewModelScope.launch {
            try {
                locationTracker.locationUpdates().collect { reading ->
                    val state = _uiState.value
                    if (state.isDemoDriving) {
                        _uiState.update { it.copy(hasGpsFix = true) }
                        return@collect
                    }
                    _uiState.update {
                        it.copy(
                            hasGpsFix = true,
                            userPosition = reading.point,
                            speedKmh = reading.speedKmh,
                            userBearingDeg = if (reading.speedKmh > 3f) reading.bearingDeg else it.userBearingDeg,
                        )
                    }
                    updateRouteProgressFromPosition(reading.point)
                }
            } catch (e: Exception) {
                Log.w(TAG, "GPS updates stopped", e)
            }
        }
    }

    fun loadPresetRoute(preset: RoutePreset) {
        viewModelScope.launch {
            stopDemoDriving()
            _uiState.update { it.copy(isLoadingRoute = true, routeError = null) }
            val route = routingRepo.buildRoute(preset.start, preset.end, preset.title)
            applyNewRoute(route)
        }
    }

    fun buildRouteToQuery(query: String) {
        viewModelScope.launch {
            stopDemoDriving()
            _uiState.update { it.copy(isLoadingRoute = true, routeError = null) }
            val origin = _uiState.value.userPosition
            val result = routingRepo.buildRouteToQuery(origin, query)
            result.fold(
                onSuccess = { route -> applyNewRoute(route) },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoute = false,
                            routeError = err.localizedMessage ?: "Не удалось построить маршрут",
                        )
                    }
                },
            )
        }
    }

    fun clearRouteError() {
        _uiState.update { it.copy(routeError = null) }
    }

    private fun applyNewRoute(route: NavRoute) {
        cumDistances = GeoUtils.cumulativeDistances(route.polyline)
        segmentsById = route.trafficSegments.associateBy { it.id }
        segmentCumDists = route.trafficSegments.associate { it.id to GeoUtils.cumulativeDistances(it.points) }
        val cars = routingRepo.spawnCarsForTraffic(route.trafficSegments)
        val initial = GeoUtils.sampleAtDistance(route.polyline, cumDistances, 0.0)
        lastJamAnnouncementSegId = null

        _uiState.update { state ->
            val updated = state.copy(
                route = route,
                isLoadingRoute = false,
                routeError = null,
                userPosition = initial.point,
                userBearingDeg = initial.bearingDeg,
                speedKmh = 0f,
                progressMeters = 0.0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingMinutes = route.estimatedMinutes,
                jamCars = cars,
                totalJamCarsCount = cars.size,
                recenterTrigger = state.recenterTrigger + 1,
            )
            enrichTelemetry(updated, 0.0, 0)
        }
    }

    private fun startTrafficCarAnimation() {
        carAnimJob?.cancel()
        carAnimJob = viewModelScope.launch {
            while (isActive) {
                delay(280L)
                val state = _uiState.value
                if (state.jamCars.isEmpty() || segmentsById.isEmpty()) continue
                tickCount++
                val updatedCars = routingRepo.advanceCars(
                    cars = state.jamCars,
                    segmentsById = segmentsById,
                    segmentCumDists = segmentCumDists,
                    deltaSeconds = 0.28f,
                    tickCount = tickCount,
                )
                _uiState.update { it.copy(jamCars = updatedCars) }
            }
        }
    }

    fun toggleDemoDriving() {
        if (_uiState.value.isDemoDriving) {
            stopDemoDriving()
        } else {
            startDemoDriving()
        }
    }

    private fun startDemoDriving() {
        val route = _uiState.value.route ?: return
        if (cumDistances.isEmpty()) return
        demoDriveJob?.cancel()
        _uiState.update { it.copy(isDemoDriving = true, recenterTrigger = it.recenterTrigger + 1) }

        demoDriveJob = viewModelScope.launch {
            var currentDist = _uiState.value.progressMeters
            val totalDist = cumDistances.lastOrNull() ?: return@launch
            if (currentDist >= totalDist - 20.0) {
                currentDist = 0.0
                lastJamAnnouncementSegId = null
            }

            while (isActive) {
                delay(180L)
                val state = _uiState.value
                val sampled = GeoUtils.sampleAtDistance(route.polyline, cumDistances, currentDist)
                val currentSeg = route.trafficSegments.firstOrNull {
                    sampled.segmentIndex in it.startIndex..it.endIndex
                }
                val severity = currentSeg?.severity ?: TrafficSeverity.FREE
                val targetSpeedKmh = when (severity) {
                    TrafficSeverity.FREE -> 56f
                    TrafficSeverity.MODERATE -> 28f
                    TrafficSeverity.HEAVY -> 12f
                    TrafficSeverity.STANDSTILL -> 6f
                }
                val smoothedSpeed = state.speedKmh + (targetSpeedKmh - state.speedKmh) * 0.22f
                // Speed up demo progression gently so the driver reaches traffic jams quickly
                val metersPerTick = (smoothedSpeed / 3.6) * 0.18 * 3.8
                currentDist += metersPerTick

                if (currentDist >= totalDist) {
                    val endSample = GeoUtils.sampleAtDistance(route.polyline, cumDistances, totalDist)
                    _uiState.update {
                        enrichTelemetry(
                            it.copy(
                                isDemoDriving = false,
                                userPosition = endSample.point,
                                userBearingDeg = endSample.bearingDeg,
                                speedKmh = 0f,
                                progressMeters = totalDist,
                            ),
                            totalDist,
                            endSample.segmentIndex,
                        )
                    }
                    break
                }

                val nextSample = GeoUtils.sampleAtDistance(route.polyline, cumDistances, currentDist)
                _uiState.update { prev ->
                    val updated = prev.copy(
                        userPosition = nextSample.point,
                        userBearingDeg = nextSample.bearingDeg,
                        speedKmh = smoothedSpeed,
                        progressMeters = currentDist,
                    )
                    val enriched = enrichTelemetry(updated, currentDist, nextSample.segmentIndex)
                    val targetBearing = computeManeuverTargetBearing(enriched)
                    val delta = if (enriched.deviceOrientation.hasSensorData) {
                        GeoUtils.normalizeAngleDelta(targetBearing, enriched.deviceOrientation.azimuthDeg)
                    } else {
                        GeoUtils.normalizeAngleDelta(targetBearing, nextSample.bearingDeg)
                    }
                    enriched.copy(arTurnDeltaDeg = delta.coerceIn(-75f, 75f))
                }

                maybeSpeakTrafficAlert(_uiState.value.nextJamAhead)
            }
        }
    }

    private fun stopDemoDriving() {
        demoDriveJob?.cancel()
        demoDriveJob = null
        _uiState.update { it.copy(isDemoDriving = false, speedKmh = if (it.hasGpsFix) it.speedKmh else 0f) }
    }

    private fun updateRouteProgressFromPosition(pos: LatLngPoint) {
        val route = _uiState.value.route ?: return
        if (cumDistances.isEmpty()) return
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in route.polyline.indices) {
            val d = GeoUtils.distanceMeters(route.polyline[i], pos)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        val prog = cumDistances[bestIdx]
        _uiState.update { enrichTelemetry(it.copy(progressMeters = prog), prog, bestIdx) }
    }

    private fun enrichTelemetry(
        state: NavigatorUiState,
        progressMeters: Double,
        segmentIdx: Int,
    ): NavigatorUiState {
        val route = state.route ?: return state
        val total = cumDistances.lastOrNull() ?: route.totalDistanceMeters
        val remDist = (total - progressMeters).coerceAtLeast(0.0)
        val fractionLeft = if (total > 1.0) (remDist / total).coerceIn(0.0, 1.0) else 0.0
        val remMin = (route.estimatedMinutes * fractionLeft).toInt().coerceAtLeast(if (remDist > 50) 1 else 0)

        val currentSeg = route.trafficSegments.firstOrNull { segmentIdx in it.startIndex..it.endIndex }
        val currentSeverity = currentSeg?.severity ?: TrafficSeverity.FREE

        val nextManeuver = route.maneuvers.firstOrNull { it.pointIndex > segmentIdx }
            ?: route.maneuvers.lastOrNull()
        val distToManeuver = if (nextManeuver != null && nextManeuver.pointIndex < cumDistances.size) {
            (cumDistances[nextManeuver.pointIndex] - progressMeters).coerceAtLeast(0.0)
        } else {
            remDist
        }

        val nextJamSeg = route.trafficSegments.firstOrNull {
            it.severity != TrafficSeverity.FREE && it.endIndex > segmentIdx
        }
        val nextJam = nextJamSeg?.let { seg ->
            val jamStartDist = if (seg.startIndex < cumDistances.size) cumDistances[seg.startIndex] else progressMeters
            val distAhead = (jamStartDist - progressMeters).coerceAtLeast(0.0)
            val carsInSeg = state.jamCars.count { it.segmentId == seg.id }
            NextJamInfo(seg, distAhead, carsInSeg)
        }

        return state.copy(
            remainingDistanceMeters = remDist,
            remainingMinutes = remMin,
            nextManeuver = nextManeuver,
            distanceToManeuverMeters = distToManeuver,
            currentTrafficSeverity = currentSeverity,
            nextJamAhead = nextJam,
        )
    }

    private fun computeManeuverTargetBearing(state: NavigatorUiState): Float {
        val maneuver = state.nextManeuver ?: return state.userBearingDeg
        if (maneuver.type == ManeuverType.ARRIVE) return state.userBearingDeg
        val dist = GeoUtils.distanceMeters(state.userPosition, maneuver.point)
        if (dist < 15.0) return state.userBearingDeg
        return GeoUtils.bearingDegrees(state.userPosition, maneuver.point)
    }

    private fun maybeSpeakTrafficAlert(jam: NextJamInfo?) {
        if (!_uiState.value.settings.voiceAlertsEnabled || jam == null) return
        if (jam.segment.id == lastJamAnnouncementSegId) return
        if (jam.distanceMeters in 50.0..480.0 && jam.segment.severity != TrafficSeverity.MODERATE) {
            lastJamAnnouncementSegId = jam.segment.id
            val roundedDist = ((jam.distanceMeters / 50.0).toInt() * 50).coerceAtLeast(50)
            voiceAlerts.speakAlert("Внимание! Через $roundedDist метров пробка.")
        }
    }

    fun scanCameraBitmap(bitmap: Bitmap, sourceLabel: String = "Камера AR") {
        if (_uiState.value.signScanState is SignScanUiState.Scanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(signScanState = SignScanUiState.Scanning) }
            val result = signAiRepo.detectRoadAndSignals(bitmap, sourceLabel)
            result.fold(
                onSuccess = { vision ->
                    val detectedSigns = vision.signs
                    val trafficLight = vision.trafficLight
                    if (detectedSigns.isEmpty() && trafficLight == null) {
                        _uiState.update { it.copy(signScanState = SignScanUiState.NoSignFound) }
                    } else {
                        val topSign = detectedSigns.maxByOrNull { it.confidence }
                        val newSpeedLimit = detectedSigns.firstNotNullOfOrNull { it.speedLimitKmh }
                        _uiState.update { prev ->
                            val combinedSigns = (detectedSigns + prev.signHistory).take(40)
                            val combinedLights = if (trafficLight != null) {
                                (listOf(trafficLight) + prev.trafficLightHistory).take(30)
                            } else {
                                prev.trafficLightHistory
                            }
                            prev.copy(
                                signScanState = SignScanUiState.Detected(detectedSigns, trafficLight),
                                activeWarningSign = topSign ?: prev.activeWarningSign,
                                activeSpeedLimitKmh = newSpeedLimit ?: prev.activeSpeedLimitKmh,
                                signHistory = combinedSigns,
                                activeTrafficLight = trafficLight ?: prev.activeTrafficLight,
                                trafficLightHistory = combinedLights,
                            )
                        }
                        if (trafficLight != null) {
                            announceTrafficLightIfNeeded(trafficLight.color)
                            scheduleTrafficLightAutoDismiss(trafficLight.id)
                        }
                        if (topSign != null) {
                            if (trafficLight == null && _uiState.value.settings.voiceAlertsEnabled) {
                                voiceAlerts.speakAlert("${topSign.titleRu}. ${topSign.warningMessage}")
                            }
                            scheduleAlertAutoDismiss(topSign.id)
                        }
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            signScanState = SignScanUiState.Error(
                                error.localizedMessage ?: "Не удалось распознать знаки и светофор"
                            )
                        )
                    }
                },
            )
        }
    }

    private fun announceTrafficLightIfNeeded(color: TrafficLightColor) {
        if (!_uiState.value.settings.voiceAlertsEnabled) return
        val phrase = color.voicePhraseRu
        if (phrase.isBlank()) return
        val now = System.currentTimeMillis()
        // Immediately announce whenever the light changes color (e.g. RED -> GREEN)
        val colorChanged = color != lastSpokenLightColor
        if (colorChanged || now - lastSpokenLightAtMs > 5500L) {
            lastSpokenLightColor = color
            lastSpokenLightAtMs = now
            voiceAlerts.speakAlert(phrase, minCooldownMs = if (colorChanged) 0L else 5000L)
        }
    }

    fun scanPhotoUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
            if (bitmap == null) {
                _uiState.update {
                    it.copy(signScanState = SignScanUiState.Error("Не удалось прочитать выбранное изображение."))
                }
                return@launch
            }
            scanCameraBitmap(bitmap, sourceLabel = "Фото")
        }
    }

    private fun scheduleAlertAutoDismiss(signId: String) {
        alertDismissJob?.cancel()
        alertDismissJob = viewModelScope.launch {
            delay(9000L)
            _uiState.update {
                if (it.activeWarningSign?.id == signId) it.copy(activeWarningSign = null) else it
            }
        }
    }

    private fun scheduleTrafficLightAutoDismiss(lightId: String) {
        trafficLightDismissJob?.cancel()
        trafficLightDismissJob = viewModelScope.launch {
            delay(8500L)
            _uiState.update {
                if (it.activeTrafficLight?.id == lightId) it.copy(activeTrafficLight = null) else it
            }
        }
    }

    fun dismissActiveWarning() {
        alertDismissJob?.cancel()
        _uiState.update { it.copy(activeWarningSign = null) }
    }

    fun dismissActiveTrafficLight() {
        trafficLightDismissJob?.cancel()
        _uiState.update { it.copy(activeTrafficLight = null) }
    }

    fun clearSignHistory() {
        _uiState.update {
            it.copy(
                signHistory = emptyList(),
                trafficLightHistory = emptyList(),
                activeWarningSign = null,
                activeTrafficLight = null,
                activeSpeedLimitKmh = null,
                signScanState = SignScanUiState.Idle,
            )
        }
    }

    fun checkGitHubUpdate(rawRepoInput: String) {
        viewModelScope.launch {
            val normalized = updateRepo.normalizeRepoSlug(rawRepoInput)
            if (normalized != null) {
                settingsStore.setGitHubRepoSlug(normalized)
            }
            _uiState.update { it.copy(updateCheckState = UpdateCheckState.Checking) }
            val result = updateRepo.checkLatestRelease(rawRepoInput)
            _uiState.update { it.copy(updateCheckState = result) }
        }
    }

    fun triggerRecenter() {
        _uiState.update { it.copy(recenterTrigger = it.recenterTrigger + 1) }
    }

    fun toggleVoiceAlerts() {
        viewModelScope.launch {
            settingsStore.setVoiceAlerts(!_uiState.value.settings.voiceAlertsEnabled)
        }
    }

    fun toggleDarkMap() {
        viewModelScope.launch {
            settingsStore.setDarkMap(!_uiState.value.settings.darkMapEnabled)
        }
    }

    fun toggleTrafficCars() {
        viewModelScope.launch {
            settingsStore.setShowTrafficCars(!_uiState.value.settings.showTrafficCars)
        }
    }

    fun toggleAutoSignScan() {
        viewModelScope.launch {
            settingsStore.setAutoSignScan(!_uiState.value.settings.autoSignScanEnabled)
        }
    }

    override fun onCleared() {
        super.onCleared()
        carAnimJob?.cancel()
        demoDriveJob?.cancel()
        gpsJob?.cancel()
        alertDismissJob?.cancel()
        trafficLightDismissJob?.cancel()
        orientationTracker.stop()
        voiceAlerts.shutdown()
    }
}
