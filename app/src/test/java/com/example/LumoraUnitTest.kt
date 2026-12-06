package com.example

import com.example.lumora.ai.FramingHeuristics
import com.example.lumora.data.GoogleAccountHelper
import com.example.lumora.editor.AdjustParam
import com.example.lumora.editor.EditParameters
import com.example.lumora.editor.EffectParam
import com.example.lumora.editor.LookPreset
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import com.example.lumora.model.WatermarkStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LumoraUnitTest {

    @Test
    fun `scene classification identifies architecture artwork portrait and night`() {
        val (portraitCat, _) = FramingHeuristics.classifyScene(
            labels = listOf("Sky", "Building"),
            hasFace = true,
            avgLuminance = 0.6f
        )
        assertEquals(SceneCategory.PORTRAIT, portraitCat)

        val (archCat, _) = FramingHeuristics.classifyScene(
            labels = listOf("Building", "Skyscraper"),
            hasFace = false,
            avgLuminance = 0.6f
        )
        assertEquals(SceneCategory.ARCHITECTURE, archCat)

        val (artCat, atmo) = FramingHeuristics.classifyScene(
            labels = listOf("Mural", "Painting"),
            hasFace = false,
            avgLuminance = 0.55f
        )
        assertEquals(SceneCategory.ARTWORK, artCat)
        assertEquals(SceneAtmosphere.VIBRANT_ART, atmo)

        val (nightCat, nightAtmo) = FramingHeuristics.classifyScene(
            labels = listOf("Street"),
            hasFace = false,
            avgLuminance = 0.12f
        )
        assertEquals(SceneCategory.NIGHT, nightCat)
        assertEquals(SceneAtmosphere.LOW_LIGHT, nightAtmo)
    }

    @Test
    fun `default settings enable auto enhancement and disable watermark and auto shutter`() {
        val defaults = CameraSettings()
        assertFalse(defaults.hasSeenDeveloperCredit)
        assertTrue(defaults.autoEnhancement)
        assertFalse(defaults.aiAutoCaptureWhenSteady)
        assertFalse(defaults.autoWatermarkOnCapture)
        assertTrue(defaults.shutterSound)
        assertTrue(defaults.gridLines)
        assertTrue(defaults.levelIndicator)
    }

    @Test
    fun `edit parameters clamp adjustments and effects cleanly`() {
        val edited = EditParameters()
            .copy(lookPreset = LookPreset.CINEMATIC, watermarkStyle = WatermarkStyle.NONE)
            .withAdjustValue(AdjustParam.SHARPNESS, 1.8f)
            .withAdjustValue(AdjustParam.BRIGHTNESS, -2.5f)
            .withEffectValue(EffectParam.VIGNETTE, 0.7f)

        assertEquals(1.0f, edited.sharpness, 0.001f)
        assertEquals(-1.0f, edited.brightness, 0.001f)
        assertEquals(0.7f, edited.vignette, 0.001f)
        assertEquals(LookPreset.CINEMATIC, edited.lookPreset)
        assertEquals(WatermarkStyle.NONE, edited.watermarkStyle)
    }

    @Test
    fun `google account and gemini key format validation works`() {
        assertTrue(GoogleAccountHelper.isValidGoogleEmail("raj@gmail.com"))
        assertFalse(GoogleAccountHelper.isValidGoogleEmail("notanemail"))
        assertTrue(GoogleAccountHelper.isValidGeminiApiKeyFormat("AIzaSyD1234567890abcdef123456"))
        assertFalse(GoogleAccountHelper.isValidGeminiApiKeyFormat("short key"))
    }
}
