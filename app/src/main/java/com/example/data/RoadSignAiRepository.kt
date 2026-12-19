package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "RoadSignAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val ROAD_SIGN_SYSTEM_PROMPT = """
Ты — система компьютерного зрения автомобильного навигатора для России и СНГ.
Проанализируй кадр с дороги и определи:
1) ВСЕ реально видимые дорожные знаки (ПДД РФ / международные) в массиве signs.
2) АКТИВНЫЙ СИГНАЛ СВЕТОФОРА (если в кадре есть автомобильный светофор, относящийся к направлению движения водителя) в объекте trafficLight.

Не выдумывай знаки или светофоры, если их нет на фото:
- если знаков нет, верни пустой массив signs.
- если светофора нет или сигнал неразличим, верни trafficLight.color = "NONE".

Для каждого знака:
- signType: одно из SPEED_LIMIT, STOP, YIELD, NO_ENTRY, PEDESTRIAN, CHILDREN, NO_OVERTAKING, NO_PARKING, SLIPPERY, ROAD_WORKS, MAIN_ROAD, TURN_RESTRICTION, OTHER.
- titleRu: краткое название знака по-русски.
- warningMessage: короткое водительское предупреждение по-русски (до 9 слов).
- speedLimitKmh: число ограничения скорости, если это знак ограничения скорости, иначе 0.
- severity: CRITICAL, WARNING или INFO.
- confidence: число от 0.0 до 1.0.

Для trafficLight:
- color: "RED" (горит красный сигнал), "YELLOW" (горит жёлтый/мигающий жёлтый), "GREEN" (горит зелёный сигнал) или "NONE".
- confidence: число от 0.0 до 1.0.
- noteRu: краткое пояснение по-русски (например: "Светофор на перекрёстке", "Красный сигнал впереди").
""".trimIndent()

class RoadSignAiRepository(private val appContext: Context) {

    private val signSchema = Schema.obj(
        properties = mapOf(
            "signs" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "signType" to Schema.enumeration(
                            values = RoadSignType.entries.map { it.name },
                            description = "Normalized road sign category",
                        ),
                        "titleRu" to Schema.string(description = "Russian title of the sign"),
                        "warningMessage" to Schema.string(description = "Short Russian driver warning"),
                        "speedLimitKmh" to Schema.integer(description = "Speed limit number or 0 if not applicable"),
                        "severity" to Schema.enumeration(
                            values = SignSeverity.entries.map { it.name },
                            description = "Alert urgency level",
                        ),
                        "confidence" to Schema.double(description = "Detection confidence from 0.0 to 1.0"),
                    )
                ),
                description = "All real road signs visible in the camera frame",
            ),
            "trafficLight" to Schema.obj(
                properties = mapOf(
                    "color" to Schema.enumeration(
                        values = TrafficLightColor.entries.map { it.name },
                        description = "Active traffic light signal color",
                    ),
                    "confidence" to Schema.double(description = "Confidence from 0.0 to 1.0"),
                    "noteRu" to Schema.string(description = "Brief Russian description of the traffic light position"),
                ),
                description = "Primary traffic light controlling driver's lane if visible",
            ),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = signSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(ROAD_SIGN_SYSTEM_PROMPT) },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH thinking and rejects MINIMAL with HTTP 400.
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun detectRoadAndSignals(frame: Bitmap, sourceLabel: String): Result<RoadVisionResult> {
        val firebaseApp = ensureFirebaseInitialized(appContext)
            ?: return Result.failure(
                IllegalStateException(
                    "Firebase не инициализирован. При сборке из GitHub добавьте файл app/google-services.json (или секрет GOOGLE_SERVICES_JSON)."
                )
            )
        Log.d(TAG, "Using FirebaseApp '${firebaseApp.name}' for road vision detection.")

        return try {
            val scaled = scaleDownForVision(frame, maxDimension = 1024)
            val prompt = content {
                image(scaled)
                text("Найди все дорожные знаки и определи сигнал светофора (красный, жёлтый или зелёный), если он виден на кадре.")
            }

            val jsonText = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("Сервис распознавания вернул пустой ответ."))
            }

            Result.success(parseVisionJson(jsonText, sourceLabel))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Road vision detection timed out", e)
            Result.failure(Exception("Превышено время ожидания распознавания. Попробуйте ещё раз."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Road vision detection failed", e)
            Result.failure(e)
        }
    }

    private fun parseVisionJson(rawJson: String, sourceLabel: String): RoadVisionResult {
        val root = JSONObject(rawJson)
        val now = System.currentTimeMillis()
        val signs = mutableListOf<RecognizedSign>()

        val arr = root.optJSONArray("signs")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val typeStr = obj.optString("signType", "OTHER")
                val signType = runCatching { RoadSignType.valueOf(typeStr) }.getOrDefault(RoadSignType.OTHER)
                val severityStr = obj.optString("severity", "WARNING")
                val severity = runCatching { SignSeverity.valueOf(severityStr) }.getOrDefault(SignSeverity.WARNING)
                val rawSpeed = obj.optInt("speedLimitKmh", 0)
                val speed = if (signType == RoadSignType.SPEED_LIMIT && rawSpeed in 5..150) rawSpeed else null
                val confidence = obj.optDouble("confidence", 0.75).toFloat().coerceIn(0f, 1f)
                if (confidence < 0.3f) continue
                val title = obj.optString("titleRu").ifBlank { signType.defaultTitleRu }
                val warning = obj.optString("warningMessage").ifBlank { title }
                signs.add(
                    RecognizedSign(
                        id = UUID.randomUUID().toString(),
                        type = signType,
                        titleRu = title,
                        warningMessage = warning,
                        speedLimitKmh = speed,
                        severity = severity,
                        confidence = confidence,
                        timestampMs = now,
                        source = sourceLabel,
                    )
                )
            }
        }

        val tlObj = root.optJSONObject("trafficLight")
        val trafficLight = if (tlObj != null) {
            val colorStr = tlObj.optString("color", "NONE")
            val color = runCatching { TrafficLightColor.valueOf(colorStr) }.getOrDefault(TrafficLightColor.NONE)
            val confidence = tlObj.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f)
            if (color != TrafficLightColor.NONE && confidence >= 0.35f) {
                DetectedTrafficLight(
                    id = UUID.randomUUID().toString(),
                    color = color,
                    confidence = confidence,
                    noteRu = tlObj.optString("noteRu").ifBlank { color.adviceRu },
                    timestampMs = now,
                    source = sourceLabel,
                )
            } else {
                null
            }
        } else {
            null
        }

        return RoadVisionResult(signs = signs, trafficLight = trafficLight)
    }

    private fun scaleDownForVision(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
