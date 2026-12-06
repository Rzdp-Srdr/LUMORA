package com.example.lumora.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.lumora.model.FramingDirection
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class GeminiSceneAnalysis(
    val sceneCategory: SceneCategory,
    val atmosphere: SceneAtmosphere,
    val sceneTitle: String,
    val instruction: String,
    val direction: FramingDirection,
    val recommendedZoom: Float?,
    val isCompositionOptimal: Boolean
)

sealed interface GeminiResult {
    data class Success(val analysis: GeminiSceneAnalysis) : GeminiResult
    data class Error(val message: String, val isAuthOrKeyError: Boolean = false) : GeminiResult
}

class GeminiVisionAdvisor {

    companion object {
        private const val TAG = "GeminiVisionAdvisor"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 14_000L
        private const val FALLBACK_TIMEOUT_MS = 18_000L
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun analyzeKeyframe(
        bitmap: Bitmap,
        apiKey: String,
        currentZoom: Float,
        supportedZooms: List<Float>,
        rollDegrees: Float
    ): GeminiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext GeminiResult.Error("No Gemini key linked to Google account", isAuthOrKeyError = true)
        }

        val jpegBase64 = encodeBitmap(bitmap)
        val payload = buildRequestPayload(jpegBase64, currentZoom, supportedZooms, rollDegrees)

        val primaryAttempt = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeRestCall(PRIMARY_MODEL, "low", payload, apiKey)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary model call interrupted; trying fallback", e)
            null
        }

        if (primaryAttempt is GeminiResult.Success) {
            return@withContext primaryAttempt
        }
        if (primaryAttempt is GeminiResult.Error && primaryAttempt.isAuthOrKeyError) {
            return@withContext primaryAttempt
        }

        try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val fallbackPayload = buildRequestPayload(jpegBase64, currentZoom, supportedZooms, rollDegrees, minimalThinking = true)
                executeRestCall(FALLBACK_MODEL, "minimal", fallbackPayload, apiKey)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fallback Gemini call failed", e)
            GeminiResult.Error(e.localizedMessage ?: "Gemini connection timed out")
        }
    }

    private fun encodeBitmap(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 72, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildRequestPayload(
        jpegBase64: String,
        currentZoom: Float,
        supportedZooms: List<Float>,
        rollDegrees: Float,
        minimalThinking: Boolean = false
    ): String {
        val zoomListText = supportedZooms.joinToString(", ") { "${it}x" }
        val promptText = """
            You are LUMORA's expert photography director analyzing a single live viewfinder frame.
            Current zoom: ${currentZoom}x. Device supported zoom presets: $zoomListText. Tilt: ${rollDegrees.toInt()} deg.
            Identify the scene (portrait, architecture, mural/artwork, landscape, night, food, macro, or general),
            its lighting atmosphere, and give ONE concise live camera coaching cue (maximum 7 words) to improve framing,
            angle, distance, or zoom. If framing is already balanced and ready, say "Perfect framing. Capture now!"
            and set isCompositionOptimal=true.
        """.trimIndent()

        val responseSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("sceneCategory", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(listOf("GENERAL", "PORTRAIT", "ARCHITECTURE", "ARTWORK", "LANDSCAPE", "NIGHT", "FOOD", "MACRO")))
                })
                put("atmosphere", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(listOf("NATURAL", "WARM_GOLDEN", "CRISP_DAYLIGHT", "MOODY_URBAN", "LOW_LIGHT", "PORTRAIT_NATURAL", "VIBRANT_ART")))
                })
                put("sceneTitle", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Short 1-3 word scene label like Street Mural or Portrait")
                })
                put("instruction", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Concise 2-7 word camera movement or framing instruction")
                })
                put("direction", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(listOf("NONE", "LEFT", "RIGHT", "UP", "DOWN", "CLOSER", "BACK", "STEADY", "OPTIMAL")))
                })
                put("recommendedZoom", JSONObject().apply {
                    put("type", "NUMBER")
                    put("nullable", true)
                })
                put("isCompositionOptimal", JSONObject().apply {
                    put("type", "BOOLEAN")
                })
            })
            put("required", JSONArray(listOf("sceneCategory", "atmosphere", "sceneTitle", "instruction", "direction", "isCompositionOptimal")))
        }

        val thinkingLevel = if (minimalThinking) "minimal" else "low"
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", promptText) })
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", jpegBase64)
                            })
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
                put("maxOutputTokens", 1024)
                put("thinkingConfig", JSONObject().apply {
                    put("thinkingLevel", thinkingLevel)
                })
            })
        }
        return body.toString()
    }

    private fun executeRestCall(
        model: String,
        thinkingLevel: String,
        payload: String,
        apiKey: String
    ): GeminiResult {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val isKeyIssue = response.code == 400 || response.code == 401 || response.code == 403
                    val parsedMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    Log.w(TAG, "Gemini REST HTTP ${response.code} on $model ($thinkingLevel): $parsedMsg")
                    return GeminiResult.Error(
                        message = parsedMsg.ifBlank { "Gemini HTTP ${response.code}" },
                        isAuthOrKeyError = isKeyIssue && response.code != 400
                    )
                }

                val root = JSONObject(rawBody)
                val text = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()

                if (text.isBlank()) {
                    return GeminiResult.Error("Empty Gemini response")
                }

                val json = JSONObject(text)
                val cat = runCatching { SceneCategory.valueOf(json.getString("sceneCategory")) }
                    .getOrDefault(SceneCategory.GENERAL)
                val atmo = runCatching { SceneAtmosphere.valueOf(json.getString("atmosphere")) }
                    .getOrDefault(SceneAtmosphere.NATURAL)
                val dir = runCatching { FramingDirection.valueOf(json.getString("direction")) }
                    .getOrDefault(FramingDirection.NONE)
                val zoomVal = if (json.isNull("recommendedZoom")) null else json.optDouble("recommendedZoom").toFloat()
                    .takeIf { !it.isNaN() && it > 0.4f }

                GeminiResult.Success(
                    GeminiSceneAnalysis(
                        sceneCategory = cat,
                        atmosphere = atmo,
                        sceneTitle = json.optString("sceneTitle", cat.displayName),
                        instruction = json.optString("instruction", "Hold steady..."),
                        direction = dir,
                        recommendedZoom = zoomVal,
                        isCompositionOptimal = json.optBoolean("isCompositionOptimal", false)
                    )
                )
            }
        } catch (e: IOException) {
            Log.w(TAG, "Network error calling Gemini", e)
            GeminiResult.Error("Offline — using on-device AI")
        } catch (e: Exception) {
            Log.e(TAG, "Failed parsing Gemini response", e)
            GeminiResult.Error("Scene analysis interrupted")
        }
    }
}
