package com.example.lumora.editor

import com.example.lumora.model.WatermarkStyle

enum class LookPreset(val label: String) {
    ORIGINAL("Original"),
    CINEMATIC("Cinematic"),
    HONEY("Honey"),
    SIENA("Siena"),
    ARCTIC("Arctic"),
    VINTAGE("Vintage"),
    NATURAL("Natural"),
    PORTRAIT("Portrait")
}

enum class FrameStyle(val label: String) {
    NONE("None"),
    MINIMAL_WHITE("Clean White"),
    GALLERY_MAT("Gallery Mat"),
    CLASSIC_FILM("Classic Film"),
    CINEMA_LETTERBOX("Cinema 2.39:1")
}

enum class EditorTab(val label: String) {
    LOOKS("Looks"),
    ADJUST("Adjust"),
    EFFECTS("Effects"),
    FRAMES("Frames")
}

enum class AdjustParam(val label: String, val min: Float = -1f, val max: Float = 1f) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    EXPOSURE("Exposure"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows"),
    SHARPNESS("Sharpness", 0f, 1f),
    TEMPERATURE("Temperature"),
    TINT("Tint")
}

enum class EffectParam(val label: String) {
    BLUR("Blur"),
    VIGNETTE("Vignette"),
    GRAIN("Grain"),
    FILM("Film"),
    GLOW("Glow")
}

data class EditParameters(
    val lookPreset: LookPreset = LookPreset.ORIGINAL,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val exposure: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val sharpness: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val blur: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val film: Float = 0f,
    val glow: Float = 0f,
    val frameStyle: FrameStyle = FrameStyle.NONE,
    val watermarkStyle: WatermarkStyle = WatermarkStyle.NONE
) {
    fun getAdjustValue(param: AdjustParam): Float = when (param) {
        AdjustParam.BRIGHTNESS -> brightness
        AdjustParam.CONTRAST -> contrast
        AdjustParam.SATURATION -> saturation
        AdjustParam.EXPOSURE -> exposure
        AdjustParam.HIGHLIGHTS -> highlights
        AdjustParam.SHADOWS -> shadows
        AdjustParam.SHARPNESS -> sharpness
        AdjustParam.TEMPERATURE -> temperature
        AdjustParam.TINT -> tint
    }

    fun withAdjustValue(param: AdjustParam, value: Float): EditParameters {
        val clamped = value.coerceIn(param.min, param.max)
        return when (param) {
            AdjustParam.BRIGHTNESS -> copy(brightness = clamped)
            AdjustParam.CONTRAST -> copy(contrast = clamped)
            AdjustParam.SATURATION -> copy(saturation = clamped)
            AdjustParam.EXPOSURE -> copy(exposure = clamped)
            AdjustParam.HIGHLIGHTS -> copy(highlights = clamped)
            AdjustParam.SHADOWS -> copy(shadows = clamped)
            AdjustParam.SHARPNESS -> copy(sharpness = clamped)
            AdjustParam.TEMPERATURE -> copy(temperature = clamped)
            AdjustParam.TINT -> copy(tint = clamped)
        }
    }

    fun getEffectValue(param: EffectParam): Float = when (param) {
        EffectParam.BLUR -> blur
        EffectParam.VIGNETTE -> vignette
        EffectParam.GRAIN -> grain
        EffectParam.FILM -> film
        EffectParam.GLOW -> glow
    }

    fun withEffectValue(param: EffectParam, value: Float): EditParameters {
        val clamped = value.coerceIn(0f, 1f)
        return when (param) {
            EffectParam.BLUR -> copy(blur = clamped)
            EffectParam.VIGNETTE -> copy(vignette = clamped)
            EffectParam.GRAIN -> copy(grain = clamped)
            EffectParam.FILM -> copy(film = clamped)
            EffectParam.GLOW -> copy(glow = clamped)
        }
    }

    fun isDefault(): Boolean = this == EditParameters()
}
