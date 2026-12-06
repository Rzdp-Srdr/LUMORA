package com.example.lumora.model

import android.graphics.RectF

enum class AspectRatioOption(val label: String, val ratioValue: Float?) {
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    FULL("Full", null)
}

enum class FlashModeOption(val label: String) {
    AUTO("Auto"),
    ON("On"),
    OFF("Off")
}

enum class CaptureMode {
    PHOTO,
    VIDEO
}

enum class ImageQualityOption(val label: String, val jpegQuality: Int) {
    STANDARD("Standard", 82),
    HIGH("High", 94),
    MAXIMUM("Maximum", 100)
}

enum class HdrOption(val label: String) {
    AUTO("Auto"),
    ON("On"),
    OFF("Off")
}

enum class VideoResolutionOption(val label: String, val heightPx: Int) {
    UHD("4K UHD", 2160),
    FHD("1080p FHD", 1080),
    HD("720p HD", 720),
    SD("480p SD", 480)
}

enum class SceneCategory(val displayName: String) {
    GENERAL("Scene"),
    PORTRAIT("Portrait"),
    ARCHITECTURE("Architecture"),
    ARTWORK("Artwork / Mural"),
    LANDSCAPE("Landscape"),
    NIGHT("Low Light"),
    FOOD("Food"),
    MACRO("Detail")
}

enum class SceneAtmosphere {
    NATURAL,
    WARM_GOLDEN,
    CRISP_DAYLIGHT,
    MOODY_URBAN,
    LOW_LIGHT,
    PORTRAIT_NATURAL,
    VIBRANT_ART
}

enum class FramingDirection {
    NONE,
    LEFT,
    RIGHT,
    UP,
    DOWN,
    CLOSER,
    BACK,
    STEADY,
    OPTIMAL
}

enum class AiAssistantPhase {
    IDLE,
    SCANNING,
    GUIDING,
    WAITING_STEADY,
    COUNTING_DOWN,
    READY_MANUAL
}

enum class WatermarkStyle(val label: String) {
    NONE("None"),
    EXIF_BAR("EXIF Bar"),
    MINIMAL_GOLD("Gold Stamp"),
    SIGNATURE_CORNER("Signature")
}

data class CameraSettings(
    val hasSeenDeveloperCredit: Boolean = false,
    // Camera controls
    val shutterSound: Boolean = true,
    val gridLines: Boolean = true,
    val levelIndicator: Boolean = true,
    val timerSeconds: Int = 0,
    val mirrorFrontCamera: Boolean = true,
    val saveOriginalPhotos: Boolean = false,
    val quickCapture: Boolean = false,
    // Photo quality
    val imageQuality: ImageQualityOption = ImageQualityOption.HIGH,
    val hdrMode: HdrOption = HdrOption.AUTO,
    val autoEnhancement: Boolean = true,
    val aiSceneDetection: Boolean = true,
    val aiCompositionGuidance: Boolean = true,
    val autoWhiteBalance: Boolean = true,
    val lowLightEnhancement: Boolean = true,
    // Video settings
    val videoResolution: VideoResolutionOption = VideoResolutionOption.FHD,
    val videoFps: Int = 30,
    val videoStabilisation: Boolean = true,
    val recordingSound: Boolean = true,
    // AI assistant settings
    val aiVoiceGuidance: Boolean = false,
    val aiInstructionText: Boolean = true,
    val realTimeSubjectTracking: Boolean = true,
    val autoSceneRecognition: Boolean = true,
    val aiAutoCaptureWhenSteady: Boolean = false,
    val cloudGeminiEnabled: Boolean = true,
    // Optional Watermark (OFF by default)
    val autoWatermarkOnCapture: Boolean = false,
    val watermarkSignature: String = "Shot on LUMORA",
    // Google Account (per-account Gemini key)
    val activeGoogleEmail: String? = null,
    val activeGoogleDisplayName: String? = null
)

data class HardwareCapabilities(
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 4.0f,
    val supportedZoomPresets: List<Float> = listOf(1.0f, 2.0f),
    val hasFlash: Boolean = true,
    val isHdrSupported: Boolean = false,
    val isNightExtensionSupported: Boolean = false,
    val supportedVideoResolutions: List<VideoResolutionOption> = listOf(
        VideoResolutionOption.FHD,
        VideoResolutionOption.HD
    ),
    val supportedFps: List<Int> = listOf(30),
    val isVideoStabilisationSupported: Boolean = false,
    val isVideoSupported: Boolean = true
)

data class SubjectTarget(
    val normalizedBox: RectF,
    val label: String,
    val confidence: Float,
    val isFace: Boolean
)

data class AiGuidanceState(
    val sceneCategory: SceneCategory = SceneCategory.GENERAL,
    val atmosphere: SceneAtmosphere = SceneAtmosphere.NATURAL,
    val sceneLabel: String = "Ready",
    val instructionText: String = "Find the shot...",
    val direction: FramingDirection = FramingDirection.NONE,
    val suggestedZoom: Float? = null,
    val targetSubject: SubjectTarget? = null,
    val steadinessScore: Float = 0.0f,
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val isLevel: Boolean = true,
    val phase: AiAssistantPhase = AiAssistantPhase.IDLE,
    val isGeminiConnected: Boolean = false,
    val isGeminiAnalyzing: Boolean = false,
    val geminiStatusNote: String? = null
)

data class GalleryItem(
    val uriString: String,
    val displayName: String,
    val dateAddedSec: Long,
    val isVideo: Boolean,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)
