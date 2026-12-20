package com.example.sensors

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.ManeuverType
import com.example.data.RecognizedSign
import com.example.data.RoadEvent
import com.example.data.RoadEventType
import com.example.data.RoadSignType
import com.example.data.RouteManeuver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "VoiceAlertManager"

enum class VoiceAlertPriority {
    NORMAL,
    HIGH,
    CRITICAL,
}

enum class TtsStatus {
    INITIALIZING,
    READY,
    UNAVAILABLE,
}

class VoiceAlertManager(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null
    private val _ttsStatus = MutableStateFlow(TtsStatus.INITIALIZING)
    val ttsStatus: StateFlow<TtsStatus> = _ttsStatus.asStateFlow()

    private var lastSpokenText = ""
    private var lastSpokenAt = 0L

    private val navAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                engine.setAudioAttributes(navAudioAttributes)
                engine.setSpeechRate(1.04f)
                engine.setPitch(1.0f)

                val ruRuResult = engine.setLanguage(Locale("ru", "RU"))
                var available = isLanguageResultOk(ruRuResult)
                if (!available) {
                    val ruFallback = engine.setLanguage(Locale("ru"))
                    available = isLanguageResultOk(ruFallback)
                }

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        abandonDuckingFocus()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonDuckingFocus()
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        abandonDuckingFocus()
                    }
                })

                _ttsStatus.value = if (available) TtsStatus.READY else TtsStatus.UNAVAILABLE
                if (!available) {
                    Log.w(TAG, "Russian TTS voice pack not available on device")
                }
            } else {
                Log.w(TAG, "TTS initialization failed: $status")
                _ttsStatus.value = TtsStatus.UNAVAILABLE
            }
        }
    }

    private fun isLanguageResultOk(result: Int): Boolean {
        return result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
    }

    fun speakAlert(
        text: String,
        priority: VoiceAlertPriority = VoiceAlertPriority.HIGH,
        minCooldownMs: Long = 5000L,
    ) {
        val engine = tts ?: return
        if (_ttsStatus.value != TtsStatus.READY || text.isBlank()) return

        val now = System.currentTimeMillis()
        if (text == lastSpokenText && now - lastSpokenAt < minCooldownMs) return

        lastSpokenText = text
        lastSpokenAt = now

        requestDuckingFocus()
        val queueMode = when (priority) {
            VoiceAlertPriority.CRITICAL -> TextToSpeech.QUEUE_FLUSH
            VoiceAlertPriority.HIGH -> if (engine.isSpeaking) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
            VoiceAlertPriority.NORMAL -> TextToSpeech.QUEUE_ADD
        }

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        engine.speak(text, queueMode, params, "nav_alert_${priority.name}_$now")
    }

    fun stop() {
        tts?.stop()
        abandonDuckingFocus()
    }

    fun shutdown() {
        tts?.stop()
        abandonDuckingFocus()
        tts?.shutdown()
        tts = null
        _ttsStatus.value = TtsStatus.UNAVAILABLE
    }

    private fun requestDuckingFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(navAudioAttributes)
                .setWillPauseWhenDucked(false)
                .build()
                .also { audioFocusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            )
        }
    }

    private fun abandonDuckingFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }
}

object RussianVoiceFormatter {
    fun formatDistanceRu(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return if (m < 950.0) {
            val rounded = ((m / 50.0).roundToInt() * 50).coerceAtLeast(50)
            "$rounded ${pluralRu(rounded, "метр", "метра", "метров")}"
        } else {
            val km = (m / 100.0).roundToInt() / 10.0
            val whole = km.toInt()
            if (km % 1.0 == 0.0) {
                "$whole ${pluralRu(whole, "километр", "километра", "километров")}"
            } else {
                val formatted = String.format(Locale("ru", "RU"), "%.1f", km).replace('.', ',')
                "$formatted километра"
            }
        }
    }

    fun formatMinutesRu(minutes: Int): String {
        val m = minutes.coerceAtLeast(1)
        return "$m ${pluralRu(m, "минуту", "минуты", "минут")}"
    }

    fun formatSpeedRu(speedKmh: Int): String {
        return "$speedKmh ${pluralRu(speedKmh, "километр", "километра", "километров")} в час"
    }

    fun formatManeuverPhrase(
        maneuver: RouteManeuver,
        distanceMeters: Double,
        isImmediate: Boolean,
    ): String {
        if (maneuver.type == ManeuverType.ARRIVE) {
            return if (isImmediate) {
                "Вы прибыли в пункт назначения."
            } else {
                "Через ${formatDistanceRu(distanceMeters)} вы прибудете в пункт назначения."
            }
        }

        val action = when (maneuver.type) {
            ManeuverType.STRAIGHT -> "двигайтесь прямо"
            ManeuverType.SLIGHT_LEFT -> "держитесь левее"
            ManeuverType.TURN_LEFT -> "поверните налево"
            ManeuverType.SHARP_LEFT -> "резко поверните налево"
            ManeuverType.SLIGHT_RIGHT -> "держитесь правее"
            ManeuverType.TURN_RIGHT -> "поверните направо"
            ManeuverType.SHARP_RIGHT -> "резко поверните направо"
            ManeuverType.UTURN -> "выполните разворот"
            ManeuverType.ARRIVE -> "вы на месте"
        }

        val streetSuffix = maneuver.streetName
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("Дорога", ignoreCase = true) }
            ?.let { ", на $it" }
            .orEmpty()

        return if (isImmediate) {
            action.replaceFirstChar { it.uppercase() } + streetSuffix + "."
        } else {
            "Через ${formatDistanceRu(distanceMeters)} $action$streetSuffix."
        }
    }

    fun formatRoadEventPhrase(
        event: RoadEvent,
        distanceMeters: Double,
        isCloseOrOverspeed: Boolean,
        isOverspeed: Boolean,
    ): String {
        val dist = formatDistanceRu(distanceMeters)
        return when (event.type) {
            RoadEventType.CAMERA -> {
                val limitPart = event.speedLimitKmh?.let { ", ограничение ${formatSpeedRu(it)}" }.orEmpty()
                when {
                    isOverspeed -> "Снизьте скорость! Через $dist камера контроля скорости$limitPart."
                    isCloseOrOverspeed -> "Внимание, камера через $dist$limitPart."
                    else -> "Впереди камера контроля скорости через $dist$limitPart."
                }
            }
            RoadEventType.POLICE -> "Внимание! Через $dist пост ДПС."
            RoadEventType.DANGER -> "Осторожно! Через $dist опасный участок дороги."
            RoadEventType.ROAD_WORKS -> "Внимание! Через $dist дорожные работы."
            RoadEventType.ACCIDENT -> "Внимание, впереди авария через $dist! Снизьте скорость."
        }
    }

    fun formatSignPhrase(sign: RecognizedSign): String {
        return when (sign.type) {
            RoadSignType.SPEED_LIMIT -> {
                val limit = sign.speedLimitKmh
                if (limit != null) {
                    "Знак: ограничение скорости ${formatSpeedRu(limit)}."
                } else {
                    "Знак ограничения скорости."
                }
            }
            RoadSignType.STOP -> "Внимание, знак Стоп! Полная остановка."
            RoadSignType.YIELD -> "Уступите дорогу."
            RoadSignType.NO_ENTRY -> "Осторожно! Въезд запрещён."
            RoadSignType.PEDESTRIAN -> "Внимание, пешеходный переход!"
            RoadSignType.CHILDREN -> "Осторожно, дети!"
            RoadSignType.NO_OVERTAKING -> "Обгон запрещён."
            RoadSignType.NO_PARKING -> "Остановка запрещена."
            RoadSignType.SLIPPERY -> "Осторожно, скользкая дорога!"
            RoadSignType.ROAD_WORKS -> "Впереди дорожные работы."
            RoadSignType.MAIN_ROAD -> "Главная дорога."
            RoadSignType.TURN_RESTRICTION -> "Поворот запрещён."
            RoadSignType.OTHER -> {
                val msg = sign.warningMessage.trim().takeIf { it.isNotBlank() }
                if (msg != null) "${sign.titleRu}. $msg" else sign.titleRu
            }
        }
    }

    private fun pluralRu(number: Int, one: String, few: String, many: String): String {
        val absMod100 = kotlin.math.abs(number) % 100
        val absMod10 = absMod100 % 10
        return when {
            absMod100 in 11..19 -> many
            absMod10 == 1 -> one
            absMod10 in 2..4 -> few
            else -> many
        }
    }
}
