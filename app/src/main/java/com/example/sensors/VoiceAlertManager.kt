package com.example.sensors

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

private const val TAG = "VoiceAlertManager"

class VoiceAlertManager(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var lastSpokenText = ""
    private var lastSpokenAt = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ruResult = tts?.setLanguage(Locale("ru", "RU"))
                ready = ruResult != TextToSpeech.LANG_MISSING_DATA &&
                    ruResult != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ready) {
                    Log.w(TAG, "Russian TTS voice not available on device")
                }
            } else {
                Log.w(TAG, "TTS initialization failed: $status")
            }
        }
    }

    fun speakAlert(text: String, minCooldownMs: Long = 6000L) {
        if (!ready || text.isBlank()) return
        val now = System.currentTimeMillis()
        if (text == lastSpokenText && now - lastSpokenAt < minCooldownMs) return
        lastSpokenText = text
        lastSpokenAt = now
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav_alert_$now")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
