package com.example.lumora.camera

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class VoiceGuidanceSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var lastSpokenText = ""
    private var lastSpokenMs = 0L

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val result = engine.setLanguage(Locale.getDefault())
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
            }
            engine.setSpeechRate(0.98f)
            engine.setPitch(1.0f)
            isReady = true
        } else {
            Log.w("VoiceGuidanceSpeaker", "TTS init failed with status=$status")
        }
    }

    fun speakCue(text: String, enabled: Boolean, urgent: Boolean = false) {
        if (!enabled || !isReady || text.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        val cooldown = if (urgent) 1800L else 3800L
        if (!urgent && text == lastSpokenText && now - lastSpokenMs < 7000L) return
        if (now - lastSpokenMs < cooldown) return

        lastSpokenText = text
        lastSpokenMs = now
        val queueMode = if (urgent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, queueMode, null, "lumora_cue_$now")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
