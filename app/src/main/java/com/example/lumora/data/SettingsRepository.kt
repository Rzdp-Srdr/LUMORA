package com.example.lumora.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.HdrOption
import com.example.lumora.model.ImageQualityOption
import com.example.lumora.model.VideoResolutionOption
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lumoraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumora_preferences"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val HAS_SEEN_DEV_CREDIT = booleanPreferencesKey("has_seen_developer_credit")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val GRID_LINES = booleanPreferencesKey("grid_lines")
        val LEVEL_INDICATOR = booleanPreferencesKey("level_indicator")
        val TIMER_SECONDS = intPreferencesKey("timer_seconds")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front")
        val SAVE_ORIGINAL = booleanPreferencesKey("save_original")
        val QUICK_CAPTURE = booleanPreferencesKey("quick_capture")

        val IMAGE_QUALITY = stringPreferencesKey("image_quality")
        val HDR_MODE = stringPreferencesKey("hdr_mode")
        val AUTO_ENHANCEMENT = booleanPreferencesKey("auto_enhancement")
        val AI_SCENE_DETECTION = booleanPreferencesKey("ai_scene_detection")
        val AI_COMPOSITION_GUIDANCE = booleanPreferencesKey("ai_composition_guidance")
        val AUTO_WHITE_BALANCE = booleanPreferencesKey("auto_white_balance")
        val LOW_LIGHT_ENHANCEMENT = booleanPreferencesKey("low_light_enhancement")

        val VIDEO_RESOLUTION = stringPreferencesKey("video_resolution")
        val VIDEO_FPS = intPreferencesKey("video_fps")
        val VIDEO_STABILISATION = booleanPreferencesKey("video_stabilisation")
        val RECORDING_SOUND = booleanPreferencesKey("recording_sound")

        val AI_VOICE_GUIDANCE = booleanPreferencesKey("ai_voice_guidance")
        val AI_INSTRUCTION_TEXT = booleanPreferencesKey("ai_instruction_text")
        val REALTIME_TRACKING = booleanPreferencesKey("realtime_tracking")
        val AUTO_SCENE_RECOGNITION = booleanPreferencesKey("auto_scene_recognition")
        val AI_AUTO_CAPTURE_STEADY = booleanPreferencesKey("ai_auto_capture_steady")
        val CLOUD_GEMINI_ENABLED = booleanPreferencesKey("cloud_gemini_enabled")

        val AUTO_WATERMARK = booleanPreferencesKey("auto_watermark")
        val WATERMARK_SIGNATURE = stringPreferencesKey("watermark_signature")

        val ACTIVE_GOOGLE_EMAIL = stringPreferencesKey("active_google_email")
        val ACTIVE_GOOGLE_NAME = stringPreferencesKey("active_google_name")
        val SAVED_ACCOUNTS_LIST = stringPreferencesKey("saved_accounts_list")
    }

    val settingsFlow: Flow<CameraSettings> = context.lumoraDataStore.data.map { prefs ->
        CameraSettings(
            hasSeenDeveloperCredit = prefs[Keys.HAS_SEEN_DEV_CREDIT] ?: false,
            shutterSound = prefs[Keys.SHUTTER_SOUND] ?: true,
            gridLines = prefs[Keys.GRID_LINES] ?: true,
            levelIndicator = prefs[Keys.LEVEL_INDICATOR] ?: true,
            timerSeconds = prefs[Keys.TIMER_SECONDS] ?: 0,
            mirrorFrontCamera = prefs[Keys.MIRROR_FRONT] ?: true,
            saveOriginalPhotos = prefs[Keys.SAVE_ORIGINAL] ?: false,
            quickCapture = prefs[Keys.QUICK_CAPTURE] ?: false,
            imageQuality = prefs[Keys.IMAGE_QUALITY]?.let {
                runCatching { ImageQualityOption.valueOf(it) }.getOrNull()
            } ?: ImageQualityOption.HIGH,
            hdrMode = prefs[Keys.HDR_MODE]?.let {
                runCatching { HdrOption.valueOf(it) }.getOrNull()
            } ?: HdrOption.AUTO,
            autoEnhancement = prefs[Keys.AUTO_ENHANCEMENT] ?: true,
            aiSceneDetection = prefs[Keys.AI_SCENE_DETECTION] ?: true,
            aiCompositionGuidance = prefs[Keys.AI_COMPOSITION_GUIDANCE] ?: true,
            autoWhiteBalance = prefs[Keys.AUTO_WHITE_BALANCE] ?: true,
            lowLightEnhancement = prefs[Keys.LOW_LIGHT_ENHANCEMENT] ?: true,
            videoResolution = prefs[Keys.VIDEO_RESOLUTION]?.let {
                runCatching { VideoResolutionOption.valueOf(it) }.getOrNull()
            } ?: VideoResolutionOption.FHD,
            videoFps = prefs[Keys.VIDEO_FPS] ?: 30,
            videoStabilisation = prefs[Keys.VIDEO_STABILISATION] ?: true,
            recordingSound = prefs[Keys.RECORDING_SOUND] ?: true,
            aiVoiceGuidance = prefs[Keys.AI_VOICE_GUIDANCE] ?: false,
            aiInstructionText = prefs[Keys.AI_INSTRUCTION_TEXT] ?: true,
            realTimeSubjectTracking = prefs[Keys.REALTIME_TRACKING] ?: true,
            autoSceneRecognition = prefs[Keys.AUTO_SCENE_RECOGNITION] ?: true,
            aiAutoCaptureWhenSteady = prefs[Keys.AI_AUTO_CAPTURE_STEADY] ?: false,
            cloudGeminiEnabled = prefs[Keys.CLOUD_GEMINI_ENABLED] ?: true,
            autoWatermarkOnCapture = prefs[Keys.AUTO_WATERMARK] ?: false,
            watermarkSignature = prefs[Keys.WATERMARK_SIGNATURE] ?: "Shot on LUMORA",
            activeGoogleEmail = prefs[Keys.ACTIVE_GOOGLE_EMAIL],
            activeGoogleDisplayName = prefs[Keys.ACTIVE_GOOGLE_NAME]
        )
    }

    val savedGoogleAccountsFlow: Flow<List<String>> = context.lumoraDataStore.data.map { prefs ->
        prefs[Keys.SAVED_ACCOUNTS_LIST]
            ?.split("|")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    suspend fun markDeveloperCreditSeen() {
        context.lumoraDataStore.edit { it[Keys.HAS_SEEN_DEV_CREDIT] = true }
    }

    suspend fun updateSettings(transform: (CameraSettings) -> CameraSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.lumoraDataStore.edit { prefs ->
            prefs[Keys.SHUTTER_SOUND] = updated.shutterSound
            prefs[Keys.GRID_LINES] = updated.gridLines
            prefs[Keys.LEVEL_INDICATOR] = updated.levelIndicator
            prefs[Keys.TIMER_SECONDS] = updated.timerSeconds
            prefs[Keys.MIRROR_FRONT] = updated.mirrorFrontCamera
            prefs[Keys.SAVE_ORIGINAL] = updated.saveOriginalPhotos
            prefs[Keys.QUICK_CAPTURE] = updated.quickCapture
            prefs[Keys.IMAGE_QUALITY] = updated.imageQuality.name
            prefs[Keys.HDR_MODE] = updated.hdrMode.name
            prefs[Keys.AUTO_ENHANCEMENT] = updated.autoEnhancement
            prefs[Keys.AI_SCENE_DETECTION] = updated.aiSceneDetection
            prefs[Keys.AI_COMPOSITION_GUIDANCE] = updated.aiCompositionGuidance
            prefs[Keys.AUTO_WHITE_BALANCE] = updated.autoWhiteBalance
            prefs[Keys.LOW_LIGHT_ENHANCEMENT] = updated.lowLightEnhancement
            prefs[Keys.VIDEO_RESOLUTION] = updated.videoResolution.name
            prefs[Keys.VIDEO_FPS] = updated.videoFps
            prefs[Keys.VIDEO_STABILISATION] = updated.videoStabilisation
            prefs[Keys.RECORDING_SOUND] = updated.recordingSound
            prefs[Keys.AI_VOICE_GUIDANCE] = updated.aiVoiceGuidance
            prefs[Keys.AI_INSTRUCTION_TEXT] = updated.aiInstructionText
            prefs[Keys.REALTIME_TRACKING] = updated.realTimeSubjectTracking
            prefs[Keys.AUTO_SCENE_RECOGNITION] = updated.autoSceneRecognition
            prefs[Keys.AI_AUTO_CAPTURE_STEADY] = updated.aiAutoCaptureWhenSteady
            prefs[Keys.CLOUD_GEMINI_ENABLED] = updated.cloudGeminiEnabled
            prefs[Keys.AUTO_WATERMARK] = updated.autoWatermarkOnCapture
            prefs[Keys.WATERMARK_SIGNATURE] = updated.watermarkSignature
        }
    }

    suspend fun setActiveGoogleAccount(email: String?, displayName: String?) {
        val normalizedEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        context.lumoraDataStore.edit { prefs ->
            if (normalizedEmail == null) {
                prefs.remove(Keys.ACTIVE_GOOGLE_EMAIL)
                prefs.remove(Keys.ACTIVE_GOOGLE_NAME)
            } else {
                prefs[Keys.ACTIVE_GOOGLE_EMAIL] = normalizedEmail
                prefs[Keys.ACTIVE_GOOGLE_NAME] = displayName?.takeIf { it.isNotBlank() }
                    ?: normalizedEmail.substringBefore("@")
                val existing = prefs[Keys.SAVED_ACCOUNTS_LIST]
                    ?.split("|")
                    ?.filter { it.isNotBlank() }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                existing.add(normalizedEmail)
                prefs[Keys.SAVED_ACCOUNTS_LIST] = existing.joinToString("|")
            }
        }
    }

    suspend fun saveGeminiKeyForAccount(email: String, apiKey: String) {
        val trimmed = apiKey.trim()
        val keyPref = accountGeminiPrefKey(email)
        context.lumoraDataStore.edit { prefs ->
            if (trimmed.isEmpty()) {
                prefs.remove(keyPref)
            } else {
                val encrypted = KeystoreCrypto.encrypt(trimmed)
                if (encrypted.isNotEmpty()) {
                    prefs[keyPref] = encrypted
                }
            }
        }
    }

    suspend fun getGeminiKeyForAccount(email: String?): String? {
        if (email.isNullOrBlank()) return null
        val prefs = context.lumoraDataStore.data.first()
        val encrypted = prefs[accountGeminiPrefKey(email)] ?: return null
        return KeystoreCrypto.decrypt(encrypted).takeIf { it.isNotBlank() }
    }

    fun observeActiveAccountHasGeminiKey(): Flow<Boolean> = context.lumoraDataStore.data.map { prefs ->
        val email = prefs[Keys.ACTIVE_GOOGLE_EMAIL]
        if (email.isNullOrBlank()) {
            false
        } else {
            !prefs[accountGeminiPrefKey(email)].isNullOrBlank()
        }
    }

    private fun accountGeminiPrefKey(email: String): Preferences.Key<String> {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(email.trim().lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return stringPreferencesKey("account_gemini_key_$digest")
    }
}
