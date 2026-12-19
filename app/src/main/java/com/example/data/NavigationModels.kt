package com.example.data

import androidx.compose.runtime.Immutable

@Immutable
data class LatLngPoint(
    val latitude: Double,
    val longitude: Double,
)

enum class ManeuverType(val labelRu: String) {
    STRAIGHT("Прямо"),
    SLIGHT_LEFT("Левее"),
    TURN_LEFT("Налево"),
    SHARP_LEFT("Резко налево"),
    SLIGHT_RIGHT("Правее"),
    TURN_RIGHT("Направо"),
    SHARP_RIGHT("Резко направо"),
    UTURN("Разворот"),
    ARRIVE("Вы на месте"),
}

@Immutable
data class RouteManeuver(
    val pointIndex: Int,
    val point: LatLngPoint,
    val type: ManeuverType,
    val instruction: String,
    val streetName: String,
)

enum class TrafficSeverity(val labelRu: String, val avgSpeedKmh: Float, val carDensityMultiplier: Float) {
    FREE("Свободно", 58f, 0f),
    MODERATE("Плотный поток", 24f, 0.65f),
    HEAVY("Пробка", 8f, 1.0f),
    STANDSTILL("Затор", 3f, 1.35f),
}

@Immutable
data class TrafficSegment(
    val id: String,
    val startIndex: Int,
    val endIndex: Int,
    val severity: TrafficSeverity,
    val label: String,
    val delayMinutes: Int,
    val points: List<LatLngPoint>,
)

enum class CarBodyStyle {
    SEDAN,
    SUV,
    COMPACT,
    VAN,
}

@Immutable
data class JamCar(
    val id: String,
    val segmentId: String,
    val position: LatLngPoint,
    val bearingDeg: Float,
    val progress: Float,
    val speedFraction: Float,
    val laneOffsetMeters: Double,
    val severity: TrafficSeverity,
    val bodyStyle: CarBodyStyle,
    val isBraking: Boolean,
)

@Immutable
data class NavRoute(
    val id: String,
    val title: String,
    val destinationName: String,
    val routeTag: String = "Быстрый",
    val isFastest: Boolean = false,
    val polyline: List<LatLngPoint>,
    val maneuvers: List<RouteManeuver>,
    val trafficSegments: List<TrafficSegment>,
    val totalDistanceMeters: Double,
    val estimatedMinutes: Int,
    val trafficScore: Int,
    val isFromNetwork: Boolean,
)

@Immutable
data class RoutePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val start: LatLngPoint,
    val end: LatLngPoint,
    val expectedTrafficScore: Int,
)

enum class RoadSignType(val defaultTitleRu: String) {
    SPEED_LIMIT("Ограничение скорости"),
    STOP("Стоп"),
    YIELD("Уступите дорогу"),
    NO_ENTRY("Въезд запрещён"),
    PEDESTRIAN("Пешеходный переход"),
    CHILDREN("Осторожно, дети"),
    NO_OVERTAKING("Обгон запрещён"),
    NO_PARKING("Остановка запрещена"),
    SLIPPERY("Скользкая дорога"),
    ROAD_WORKS("Дорожные работы"),
    MAIN_ROAD("Главная дорога"),
    TURN_RESTRICTION("Поворот запрещён"),
    OTHER("Дорожный знак"),
}

enum class SignSeverity(val labelRu: String) {
    CRITICAL("Опасно"),
    WARNING("Внимание"),
    INFO("Информация"),
}

@Immutable
data class RecognizedSign(
    val id: String,
    val type: RoadSignType,
    val titleRu: String,
    val warningMessage: String,
    val speedLimitKmh: Int?,
    val severity: SignSeverity,
    val confidence: Float,
    val timestampMs: Long,
    val source: String,
)

enum class TrafficLightColor(
    val headlineRu: String,
    val voicePhraseRu: String,
    val adviceRu: String,
) {
    RED(
        headlineRu = "ГОРИТ КРАСНЫЙ — ОСТАНОВИТЕСЬ",
        voicePhraseRu = "Горит красный, остановитесь",
        adviceRu = "Остановитесь перед стоп-линией",
    ),
    YELLOW(
        headlineRu = "ГОРИТ ЖЁЛТЫЙ — ПРИГОТОВЬТЕСЬ",
        voicePhraseRu = "Горит жёлтый, приготовьтесь",
        adviceRu = "Снизьте скорость перед перекрёстком",
    ),
    GREEN(
        headlineRu = "ГОРИТ ЗЕЛЁНЫЙ — МОЖНО ЕХАТЬ",
        voicePhraseRu = "Горит зелёный, можно ехать",
        adviceRu = "Убедитесь в безопасности и продолжайте движение",
    ),
    NONE(
        headlineRu = "Светофор не обнаружен",
        voicePhraseRu = "",
        adviceRu = "",
    ),
}

@Immutable
data class DetectedTrafficLight(
    val id: String,
    val color: TrafficLightColor,
    val confidence: Float,
    val noteRu: String,
    val timestampMs: Long,
    val source: String,
)

@Immutable
data class RoadVisionResult(
    val signs: List<RecognizedSign>,
    val trafficLight: DetectedTrafficLight?,
)

sealed interface SignScanUiState {
    data object Idle : SignScanUiState
    data object Scanning : SignScanUiState
    data class Detected(
        val signs: List<RecognizedSign>,
        val trafficLight: DetectedTrafficLight?,
    ) : SignScanUiState
    data object NoSignFound : SignScanUiState
    data class Error(val message: String) : SignScanUiState
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val releaseUrl: String,
        val publishedAt: String,
        val apkDownloadUrl: String? = null,
        val apkFileName: String? = null,
        val apkSizeBytes: Long? = null,
    ) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val fileName: String,
        val downloadId: Long,
    ) : UpdateDownloadState
    data class Completed(
        val fileName: String,
        val apkFilePath: String,
        val releaseUrl: String,
    ) : UpdateDownloadState
    data class Failed(
        val message: String,
        val releaseUrl: String,
    ) : UpdateDownloadState
}

enum class RoadEventType(
    val titleRu: String,
    val shortLabelRu: String,
    val alertPrefixRu: String,
    val voiceConfirmRu: String,
    val alertRadiusMeters: Double,
) {
    CAMERA(
        titleRu = "Камера скорости",
        shortLabelRu = "Камера",
        alertPrefixRu = "Впереди камера",
        voiceConfirmRu = "Камера добавлена",
        alertRadiusMeters = 550.0,
    ),
    POLICE(
        titleRu = "Пост ДПС",
        shortLabelRu = "Пост ДПС",
        alertPrefixRu = "Впереди пост ДПС",
        voiceConfirmRu = "Пост ДПС добавлен",
        alertRadiusMeters = 600.0,
    ),
    DANGER(
        titleRu = "Опасный участок",
        shortLabelRu = "Опасно",
        alertPrefixRu = "Впереди опасный участок",
        voiceConfirmRu = "Опасный участок отмечен",
        alertRadiusMeters = 450.0,
    ),
    ROAD_WORKS(
        titleRu = "Дорожные работы",
        shortLabelRu = "Работы",
        alertPrefixRu = "Впереди дорожные работы",
        voiceConfirmRu = "Дорожные работы отмечены",
        alertRadiusMeters = 500.0,
    ),
    ACCIDENT(
        titleRu = "Авария",
        shortLabelRu = "Авария",
        alertPrefixRu = "Впереди авария, снизьте скорость",
        voiceConfirmRu = "Авария отмечена",
        alertRadiusMeters = 550.0,
    ),
}

@Immutable
data class RoadEvent(
    val id: String,
    val type: RoadEventType,
    val position: LatLngPoint,
    val speedLimitKmh: Int? = null,
    val note: String = "",
    val isUserReported: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Immutable
data class RoadEventAlert(
    val event: RoadEvent,
    val distanceMeters: Double,
)
