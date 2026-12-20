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
import com.example.data.RecognizedSign
import com.example.data.RoadEvent
import com.example.data.RoadEventAlert
import com.example.data.RoadEventType
import com.example.data.RoadEventsRepository
import com.example.data.RoadSignAiRepository
import com.example.data.RouteManeuver
import com.example.data.RoutingRepository
import com.example.data.SavedDestination
import com.example.data.SavedRoutesStore
import com.example.data.SettingsStore
import com.example.data.SignScanUiState
import com.example.data.TrafficLightColor
import com.example.data.TrafficSegment
import com.example.data.TrafficSeverity
import com.example.data.UpdateCheckState
import com.example.data.UpdateDownloadState
import com.example.sensors.DeviceOrientation
import com.example.sensors.DeviceOrientationTracker
import com.example.sensors.LocationTracker
import com.example.sensors.RussianVoiceFormatter
import com.example.sensors.TtsStatus
import com.example.sensors.VoiceAlertManager
import com.example.sensors.VoiceAlertPriority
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
    val alternativeRoutes: List<NavRoute> = emptyList(),
    val showAlternativesOnMap: Boolean = true,
    val isLoadingRoute: Boolean = false,
    val routeError: String? = null,
    val savedDestinations: List<SavedDestination> = emptyList(),
    val userPosition: LatLngPoint = LatLngPoint(55.7578, 37.6156),
    val userBearingDeg: Float = 0f,
    val speedKmh: Float = 0f,
    val isNavigating: Boolean = false,
    val isFollowingUser: Boolean = true,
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
    val userRoadEvents: List<RoadEvent> = emptyList(),
    val osmCameras: List<RoadEvent> = emptyList(),
    val activeRoadEventAlert: RoadEventAlert? = null,
    val mapCenterPosition: LatLngPoint = LatLngPoint(55.7578, 37.6156),
    val updateCheckState: UpdateCheckState = UpdateCheckState.Idle,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val isUpdateBannerDismissed: Boolean = false,
    val isAutoUpdateConfigured: Boolean = false,
    val configuredRepoSlug: String = "",
    val ttsStatus: TtsStatus = TtsStatus.INITIALIZING,
    val recenterTrigger: Int = 0,
    val fitRouteTrigger: Int = 0,
) {
    val allRoadEvents: List<RoadEvent>
        get() = userRoadEvents + osmCameras

    val isOverspeeding: Boolean
        get() = activeSpeedLimitKmh != null && speedKmh > (activeSpeedLimitKmh + 5f)
}

class NavigatorViewModel(application: Application) : AndroidViewModel(application) {
    private val routingRepo = RoutingRepository()
    private val savedRoutesStore = SavedRoutesStore(application)
    private val roadEventsRepo = RoadEventsRepository(application)
    private val signAiRepo = RoadSignAiRepository(application)
    private val updateRepo = GitHubUpdateRepository()
    private val settingsStore = SettingsStore(application)
    private val orientationTracker = DeviceOrientationTracker(application)
    private val locationTracker = LocationTracker(application)
    private val voiceAlerts = VoiceAlertManager(application)

    private val _uiState = MutableStateFlow(
        NavigatorUiState(
            isAutoUpdateConfigured = updateRepo.isAutoCheckConfigured,
            configuredRepoSlug = updateRepo.configuredRepoSlug,
        )
    )
    val uiState: StateFlow<NavigatorUiState> = _uiState.asStateFlow()

    private var cumDistances = DoubleArray(0)
    private var segmentsById: Map<String, TrafficSegment> = emptyMap()
    private var segmentCumDists: Map<String, DoubleArray> = emptyMap()

    private var carAnimJob: Job? = null
    private var gpsJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var alertDismissJob: Job? = null
    private var trafficLightDismissJob: Job? = null
    private var lastJamAnnouncementSegId: String? = null
    private var lastAnnouncedEventId: String? = null
    private var lastAnnouncedEventAtMs: Long = 0L
    private val announcedEventStages: MutableSet<String> = mutableSetOf()
    private val announcedManeuverStages: MutableSet<String> = mutableSetOf()
    private var lastOverspeedSpokenAtMs: Long = 0L
    private var lastSpokenSignKey: String? = null
    private var lastSpokenSignAtMs: Long = 0L
    private var dismissedEventIds: MutableSet<String> = mutableSetOf()
    private var lastSpokenLightColor: TrafficLightColor = TrafficLightColor.NONE
    private var lastSpokenLightAtMs: Long = 0L
    private var tickCount = 0

    init {
        observeSettings()
        observeSavedDestinations()
        observeTtsStatus()
        observeUserRoadEvents()
        observeOrientation()
        startTrafficCarAnimation()
        if (updateRepo.isAutoCheckConfigured) {
            checkGitHubUpdate(silent = true)
        }
    }

    private fun observeSavedDestinations() {
        viewModelScope.launch {
            savedRoutesStore.savedDestinationsFlow.collect { saved ->
                _uiState.update { it.copy(savedDestinations = saved) }
            }
        }
    }

    private fun observeTtsStatus() {
        viewModelScope.launch {
            voiceAlerts.ttsStatus.collect { status ->
                _uiState.update { it.copy(ttsStatus = status) }
            }
        }
    }

    private fun observeUserRoadEvents() {
        viewModelScope.launch {
            roadEventsRepo.userEventsFlow.collect { events ->
                _uiState.update { state ->
                    val updated = state.copy(userRoadEvents = events)
                    updated.copy(activeRoadEventAlert = computeNearestRoadEventAlert(updated))
                }
            }
        }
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
                    _uiState.update { state ->
                        val moved = state.copy(
                            hasGpsFix = true,
                            userPosition = reading.point,
                            speedKmh = reading.speedKmh,
                            userBearingDeg = if (reading.speedKmh > 3f) reading.bearingDeg else state.userBearingDeg,
                        )
                        if (!moved.isNavigating) {
                            moved.copy(activeRoadEventAlert = computeNearestRoadEventAlert(moved))
                        } else {
                            moved
                        }
                    }
                    if (_uiState.value.isNavigating) {
                        updateRouteProgressFromPosition(reading.point)
                        maybeSpeakTrafficAlert(_uiState.value.nextJamAhead)
                    } else if (reading.speedKmh > 5f) {
                        val current = _uiState.value
                        maybeSpeakRoadEventAlert(current.activeRoadEventAlert)
                        maybeSpeakOverspeedAlert(current)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "GPS updates stopped", e)
            }
        }
    }

    fun buildRouteToQuery(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRoute = true, routeError = null, isNavigating = false) }
            val origin = _uiState.value.userPosition
            val result = routingRepo.buildAlternativeRoutesToQuery(origin, query)
            result.fold(
                onSuccess = { search ->
                    savedRoutesStore.saveDestination(
                        query = query,
                        displayName = search.destinationName,
                        point = search.destinationPoint,
                    )
                    applyAlternativeRoutes(search.routes)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoute = false,
                            routeError = err.localizedMessage ?: "Не удалось построить маршрут по дорогам",
                        )
                    }
                },
            )
        }
    }

    fun buildRouteToSaved(saved: SavedDestination) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRoute = true, routeError = null, isNavigating = false) }
            val origin = _uiState.value.userPosition
            val result = routingRepo.buildAlternativeRoutesToPoint(origin, saved.point, saved.displayName)
            result.fold(
                onSuccess = { routes ->
                    savedRoutesStore.saveDestination(saved.query, saved.displayName, saved.point)
                    applyAlternativeRoutes(routes)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoute = false,
                            routeError = err.localizedMessage ?: "Не удалось построить маршрут по дорогам",
                        )
                    }
                },
            )
        }
    }

    fun removeSavedDestination(id: String) {
        viewModelScope.launch {
            savedRoutesStore.removeDestination(id)
        }
    }

    fun clearActiveRoute() {
        _uiState.update {
            it.copy(
                route = null,
                alternativeRoutes = emptyList(),
                showAlternativesOnMap = false,
                isNavigating = false,
                isFollowingUser = true,
                jamCars = emptyList(),
                totalJamCarsCount = 0,
                nextManeuver = null,
                nextJamAhead = null,
                remainingDistanceMeters = 0.0,
                remainingMinutes = 0,
                recenterTrigger = it.recenterTrigger + 1,
            )
        }
    }

    fun toggleShowAlternativesOnMap() {
        _uiState.update { state ->
            val next = !state.showAlternativesOnMap
            state.copy(
                showAlternativesOnMap = next,
                fitRouteTrigger = if (next) state.fitRouteTrigger + 1 else state.fitRouteTrigger,
            )
        }
    }

    fun clearRouteError() {
        _uiState.update { it.copy(routeError = null) }
    }

    private fun applyAlternativeRoutes(routes: List<NavRoute>) {
        if (routes.isEmpty()) {
            _uiState.update { it.copy(isLoadingRoute = false, routeError = "Маршруты не найдены") }
            return
        }
        val primary = routes.first()
        _uiState.update {
            it.copy(
                alternativeRoutes = routes,
                showAlternativesOnMap = routes.size > 1,
                isFollowingUser = false,
            )
        }
        selectRoute(primary, fitAllRoutes = true, hideOthers = false)
    }

    fun selectRoute(route: NavRoute, fitAllRoutes: Boolean = false, hideOthers: Boolean = true) {
        cumDistances = GeoUtils.cumulativeDistances(route.polyline)
        segmentsById = route.trafficSegments.associateBy { it.id }
        segmentCumDists = route.trafficSegments.associate { it.id to GeoUtils.cumulativeDistances(it.points) }
        val cars = routingRepo.spawnCarsForTraffic(route.trafficSegments)
        val initial = GeoUtils.sampleAtDistance(route.polyline, cumDistances, 0.0)
        lastJamAnnouncementSegId = null
        announcedEventStages.clear()
        announcedManeuverStages.clear()
        lastOverspeedSpokenAtMs = 0L

        _uiState.update { state ->
            val updated = state.copy(
                route = route,
                showAlternativesOnMap = if (hideOthers) false else state.showAlternativesOnMap,
                isLoadingRoute = false,
                routeError = null,
                userPosition = if (state.hasGpsFix) state.userPosition else initial.point,
                userBearingDeg = if (state.hasGpsFix && state.speedKmh > 3f) state.userBearingDeg else initial.bearingDeg,
                progressMeters = 0.0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingMinutes = route.estimatedMinutes,
                jamCars = cars,
                totalJamCarsCount = cars.size,
                fitRouteTrigger = if (fitAllRoutes || hideOthers) state.fitRouteTrigger + 1 else state.fitRouteTrigger,
            )
            enrichTelemetry(updated, 0.0, 0)
        }

        // Load real OpenStreetMap speed cameras around this route (non-blocking)
        viewModelScope.launch {
            val cameras = roadEventsRepo.fetchOsmSpeedCameras(route.polyline)
            if (cameras.isNotEmpty()) {
                _uiState.update { prev ->
                    val withCams = prev.copy(osmCameras = cameras)
                    withCams.copy(activeRoadEventAlert = computeNearestRoadEventAlert(withCams))
                }
            }
        }
    }

    fun startNavigation() {
        val route = _uiState.value.route ?: return
        lastJamAnnouncementSegId = null
        lastAnnouncedEventId = null
        lastAnnouncedEventAtMs = 0L
        announcedEventStages.clear()
        announcedManeuverStages.clear()
        lastOverspeedSpokenAtMs = 0L
        _uiState.update { state ->
            val started = state.copy(
                isNavigating = true,
                showAlternativesOnMap = false,
                isFollowingUser = true,
                recenterTrigger = state.recenterTrigger + 1,
            )
            started.copy(activeRoadEventAlert = computeNearestRoadEventAlert(started))
        }
        if (_uiState.value.settings.voiceAlertsEnabled) {
            val eta = RussianVoiceFormatter.formatMinutesRu(route.estimatedMinutes)
            val dist = RussianVoiceFormatter.formatDistanceRu(route.totalDistanceMeters)
            voiceAlerts.speakAlert(
                text = "Поехали. Маршрут до ${route.destinationName}, расстояние $dist, время в пути $eta.",
                priority = VoiceAlertPriority.HIGH,
                minCooldownMs = 0L,
            )
        }
    }

    fun stopNavigation() {
        _uiState.update {
            it.copy(
                isNavigating = false,
                isFollowingUser = false,
                fitRouteTrigger = it.fitRouteTrigger + 1,
            )
        }
    }

    fun onUserPannedMap() {
        if (_uiState.value.isFollowingUser) {
            _uiState.update { it.copy(isFollowingUser = false) }
        }
    }

    fun updateMapCenter(center: LatLngPoint) {
        _uiState.update { it.copy(mapCenterPosition = center) }
    }

    fun addRoadEvent(
        type: RoadEventType,
        speedLimitKmh: Int?,
        note: String,
        useMapCenter: Boolean,
    ) {
        val state = _uiState.value
        val pos = if (useMapCenter) state.mapCenterPosition else state.userPosition
        viewModelScope.launch {
            val added = roadEventsRepo.addUserEvent(type, pos, speedLimitKmh, note)
            dismissedEventIds.remove(added.id)
            if (_uiState.value.settings.voiceAlertsEnabled) {
                voiceAlerts.speakAlert(type.voiceConfirmRu, minCooldownMs = 0L)
            }
        }
    }

    fun removeRoadEvent(eventId: String) {
        viewModelScope.launch {
            roadEventsRepo.removeUserEvent(eventId)
            dismissedEventIds.remove(eventId)
        }
    }

    fun dismissRoadEventAlert() {
        val current = _uiState.value.activeRoadEventAlert ?: return
        dismissedEventIds.add(current.event.id)
        _uiState.update { it.copy(activeRoadEventAlert = null) }
    }

    private fun computeNearestRoadEventAlert(state: NavigatorUiState): RoadEventAlert? {
        val candidates = state.allRoadEvents
            .filter { it.id !in dismissedEventIds }
            .map { ev -> RoadEventAlert(ev, GeoUtils.distanceMeters(state.userPosition, ev.position)) }
            .filter { it.distanceMeters <= it.event.type.alertRadiusMeters }
            .sortedBy { it.distanceMeters }
        return candidates.firstOrNull()
    }

    fun triggerRecenter() {
        _uiState.update {
            it.copy(
                isFollowingUser = true,
                recenterTrigger = it.recenterTrigger + 1,
            )
        }
    }

    fun fitWholeRoute() {
        _uiState.update {
            it.copy(
                isFollowingUser = false,
                fitRouteTrigger = it.fitRouteTrigger + 1,
            )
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

        val nextAlert = computeNearestRoadEventAlert(state)
        if (state.isNavigating || state.speedKmh > 5f) {
            maybeSpeakRoadEventAlert(nextAlert)
            maybeSpeakOverspeedAlert(state)
        }
        if (state.isNavigating) {
            maybeSpeakManeuverPrompt(nextManeuver, distToManeuver)
        }

        return state.copy(
            remainingDistanceMeters = remDist,
            remainingMinutes = remMin,
            nextManeuver = nextManeuver,
            distanceToManeuverMeters = distToManeuver,
            currentTrafficSeverity = currentSeverity,
            nextJamAhead = nextJam,
            activeRoadEventAlert = nextAlert,
        )
    }

    private fun maybeSpeakManeuverPrompt(maneuver: RouteManeuver?, distanceMeters: Double) {
        if (!_uiState.value.settings.voiceAlertsEnabled || maneuver == null) return
        val keyBase = "m_${maneuver.pointIndex}"
        if (maneuver.type == ManeuverType.ARRIVE) {
            if (distanceMeters <= 45.0 && announcedManeuverStages.add("${keyBase}_arrive")) {
                val phrase = RussianVoiceFormatter.formatManeuverPhrase(maneuver, distanceMeters, isImmediate = true)
                voiceAlerts.speakAlert(phrase, priority = VoiceAlertPriority.HIGH, minCooldownMs = 0L)
            }
            return
        }
        if (maneuver.type == ManeuverType.STRAIGHT) return

        when {
            distanceMeters <= 75.0 -> {
                if (announcedManeuverStages.add("${keyBase}_near")) {
                    val phrase = RussianVoiceFormatter.formatManeuverPhrase(maneuver, distanceMeters, isImmediate = true)
                    voiceAlerts.speakAlert(phrase, priority = VoiceAlertPriority.HIGH, minCooldownMs = 4000L)
                }
            }
            distanceMeters in 200.0..420.0 -> {
                if (announcedManeuverStages.add("${keyBase}_far")) {
                    val phrase = RussianVoiceFormatter.formatManeuverPhrase(maneuver, distanceMeters, isImmediate = false)
                    voiceAlerts.speakAlert(phrase, priority = VoiceAlertPriority.NORMAL, minCooldownMs = 5000L)
                }
            }
        }
    }

    private fun maybeSpeakOverspeedAlert(state: NavigatorUiState) {
        if (!state.settings.voiceAlertsEnabled) return
        val limit = state.activeSpeedLimitKmh ?: return
        if (state.speedKmh <= limit + 5f) return
        val now = System.currentTimeMillis()
        if (now - lastOverspeedSpokenAtMs < 18_000L) return
        lastOverspeedSpokenAtMs = now
        voiceAlerts.speakAlert(
            text = "Внимание, превышение скорости! Ограничение ${RussianVoiceFormatter.formatSpeedRu(limit)}.",
            priority = VoiceAlertPriority.CRITICAL,
            minCooldownMs = 8000L,
        )
    }

    private fun maybeSpeakRoadEventAlert(alert: RoadEventAlert?) {
        if (!_uiState.value.settings.voiceAlertsEnabled || alert == null) return
        val ev = alert.event
        val isOverspeedAtCamera = ev.type == RoadEventType.CAMERA &&
            ev.speedLimitKmh != null &&
            _uiState.value.speedKmh > ev.speedLimitKmh + 5f
        val isClose = alert.distanceMeters <= 180.0
        val stage = when {
            isOverspeedAtCamera -> "overspeed"
            isClose -> "close"
            else -> "far"
        }
        val stageKey = "${ev.id}_$stage"
        val now = System.currentTimeMillis()
        if (stage == "far" && stageKey in announcedEventStages) return
        if (stage == "close" && stageKey in announcedEventStages) return
        if (stage == "overspeed" && ev.id == lastAnnouncedEventId && now - lastAnnouncedEventAtMs < 12_000L) return

        announcedEventStages.add(stageKey)
        lastAnnouncedEventId = ev.id
        lastAnnouncedEventAtMs = now

        val phrase = RussianVoiceFormatter.formatRoadEventPhrase(
            event = ev,
            distanceMeters = alert.distanceMeters,
            isCloseOrOverspeed = isClose || isOverspeedAtCamera,
            isOverspeed = isOverspeedAtCamera,
        )
        val priority = if (isOverspeedAtCamera || ev.type == RoadEventType.ACCIDENT) {
            VoiceAlertPriority.CRITICAL
        } else {
            VoiceAlertPriority.HIGH
        }
        voiceAlerts.speakAlert(phrase, priority = priority, minCooldownMs = 4000L)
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
            val dist = RussianVoiceFormatter.formatDistanceRu(jam.distanceMeters)
            voiceAlerts.speakAlert(
                text = "Внимание! Через $dist пробка.",
                priority = VoiceAlertPriority.NORMAL,
                minCooldownMs = 6000L,
            )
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
                            announceRoadSignIfNeeded(topSign)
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

    private fun announceRoadSignIfNeeded(sign: RecognizedSign) {
        if (!_uiState.value.settings.voiceAlertsEnabled) return
        val signKey = "${sign.type.name}_${sign.speedLimitKmh ?: ""}"
        val now = System.currentTimeMillis()
        if (signKey == lastSpokenSignKey && now - lastSpokenSignAtMs < 10_000L) return
        lastSpokenSignKey = signKey
        lastSpokenSignAtMs = now
        val phrase = RussianVoiceFormatter.formatSignPhrase(sign)
        val priority = when (sign.severity) {
            com.example.data.SignSeverity.CRITICAL -> VoiceAlertPriority.CRITICAL
            com.example.data.SignSeverity.WARNING -> VoiceAlertPriority.HIGH
            com.example.data.SignSeverity.INFO -> VoiceAlertPriority.NORMAL
        }
        voiceAlerts.speakAlert(phrase, priority = priority, minCooldownMs = 4000L)
    }

    private fun announceTrafficLightIfNeeded(color: TrafficLightColor) {
        if (!_uiState.value.settings.voiceAlertsEnabled) return
        val phrase = color.voicePhraseRu
        if (phrase.isBlank()) return
        val now = System.currentTimeMillis()
        val colorChanged = color != lastSpokenLightColor
        if (colorChanged || now - lastSpokenLightAtMs > 5500L) {
            lastSpokenLightColor = color
            lastSpokenLightAtMs = now
            val priority = if (color == TrafficLightColor.RED) {
                VoiceAlertPriority.CRITICAL
            } else {
                VoiceAlertPriority.HIGH
            }
            voiceAlerts.speakAlert(
                text = phrase,
                priority = priority,
                minCooldownMs = if (colorChanged) 0L else 5000L,
            )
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

    fun checkGitHubUpdate(silent: Boolean = false) {
        if (!updateRepo.isAutoCheckConfigured) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(updateCheckState = UpdateCheckState.Checking) }
            }
            val result = updateRepo.checkLatestRelease()
            _uiState.update { state ->
                val prevVersion = (state.updateCheckState as? UpdateCheckState.UpdateAvailable)?.latestVersion
                val isNewAlert = result is UpdateCheckState.UpdateAvailable
                val isDifferentVersion = result is UpdateCheckState.UpdateAvailable && result.latestVersion != prevVersion
                // On silent startup check, ignore transient network errors so user isn't bothered
                val nextCheckState = if (silent && result is UpdateCheckState.Error) {
                    state.updateCheckState
                } else {
                    result
                }
                state.copy(
                    updateCheckState = nextCheckState,
                    isUpdateBannerDismissed = if (isNewAlert && (!silent || isDifferentVersion)) false else state.isUpdateBannerDismissed,
                )
            }
        }
    }

    fun startUpdateDownload() {
        val available = _uiState.value.updateCheckState as? UpdateCheckState.UpdateAvailable ?: return
        if (_uiState.value.updateDownloadState is UpdateDownloadState.Downloading) return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            updateRepo.downloadApkWithProgress(getApplication(), available).collect { dlState ->
                _uiState.update { it.copy(updateDownloadState = dlState) }
                if (dlState is UpdateDownloadState.Completed) {
                    val app = getApplication<Application>()
                    if (updateRepo.canRequestPackageInstalls(app)) {
                        updateRepo.launchApkInstaller(app, dlState.apkFilePath)
                    }
                }
            }
        }
    }

    fun installDownloadedUpdate() {
        val completed = _uiState.value.updateDownloadState as? UpdateDownloadState.Completed ?: return
        updateRepo.launchApkInstaller(getApplication(), completed.apkFilePath)
    }

    fun dismissUpdateBanner() {
        _uiState.update { it.copy(isUpdateBannerDismissed = true) }
    }

    fun toggleVoiceAlerts() {
        val nextEnabled = !_uiState.value.settings.voiceAlertsEnabled
        viewModelScope.launch {
            settingsStore.setVoiceAlerts(nextEnabled)
        }
        if (nextEnabled) {
            voiceAlerts.speakAlert(
                text = "Голосовые подсказки включены.",
                priority = VoiceAlertPriority.HIGH,
                minCooldownMs = 0L,
            )
        } else {
            voiceAlerts.stop()
        }
    }

    fun testVoiceAlerts() {
        voiceAlerts.speakAlert(
            text = "Голосовые подсказки готовы. Внимание, впереди камера контроля скорости, ограничение 60 километров в час.",
            priority = VoiceAlertPriority.CRITICAL,
            minCooldownMs = 0L,
        )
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
        gpsJob?.cancel()
        updateDownloadJob?.cancel()
        alertDismissJob?.cancel()
        trafficLightDismissJob?.cancel()
        orientationTracker.stop()
        voiceAlerts.shutdown()
    }
}
