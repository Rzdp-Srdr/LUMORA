package com.example.lumora.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.YuvImage
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.lumora.model.FramingDirection
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import com.example.lumora.model.SubjectTarget
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class OnDeviceFrameInsight(
    val sceneCategory: SceneCategory,
    val atmosphere: SceneAtmosphere,
    val sceneLabel: String,
    val labelsSignature: String,
    val avgLuminance: Float,
    val primaryTarget: SubjectTarget?,
    val instruction: String,
    val direction: FramingDirection,
    val suggestedZoom: Float?
)

object FramingHeuristics {

    fun classifyScene(labels: List<String>, hasFace: Boolean, avgLuminance: Float): Pair<SceneCategory, SceneAtmosphere> {
        val lower = labels.map { it.lowercase() }
        if (hasFace) {
            return SceneCategory.PORTRAIT to
                if (avgLuminance < 0.25f) SceneAtmosphere.LOW_LIGHT else SceneAtmosphere.PORTRAIT_NATURAL
        }
        if (avgLuminance < 0.20f || lower.any { it.contains("night") || it.contains("dark") || it.contains("neon") }) {
            return SceneCategory.NIGHT to SceneAtmosphere.LOW_LIGHT
        }
        if (lower.any {
                it.contains("art") || it.contains("painting") || it.contains("mural") ||
                    it.contains("poster") || it.contains("illustration") || it.contains("graffiti")
            }
        ) {
            return SceneCategory.ARTWORK to SceneAtmosphere.VIBRANT_ART
        }
        if (lower.any {
                it.contains("building") || it.contains("architecture") || it.contains("house") ||
                    it.contains("bridge") || it.contains("tower") || it.contains("city") ||
                    it.contains("skyscraper") || it.contains("monument")
            }
        ) {
            return SceneCategory.ARCHITECTURE to SceneAtmosphere.MOODY_URBAN
        }
        if (lower.any {
                it.contains("food") || it.contains("dish") || it.contains("meal") ||
                    it.contains("drink") || it.contains("coffee") || it.contains("fruit")
            }
        ) {
            return SceneCategory.FOOD to SceneAtmosphere.WARM_GOLDEN
        }
        if (lower.any {
                it.contains("landscape") || it.contains("mountain") || it.contains("sky") ||
                    it.contains("tree") || it.contains("forest") || it.contains("beach") ||
                    it.contains("nature") || it.contains("sunset")
            }
        ) {
            val atmosphere = if (lower.any { it.contains("sunset") || it.contains("sunrise") }) {
                SceneAtmosphere.WARM_GOLDEN
            } else {
                SceneAtmosphere.CRISP_DAYLIGHT
            }
            return SceneCategory.LANDSCAPE to atmosphere
        }
        if (lower.any { it.contains("flower") || it.contains("plant") || it.contains("insect") }) {
            return SceneCategory.MACRO to SceneAtmosphere.NATURAL
        }
        return SceneCategory.GENERAL to SceneAtmosphere.NATURAL
    }

    fun evaluateComposition(
        target: SubjectTarget?,
        sceneCategory: SceneCategory,
        avgLuminance: Float,
        isLevel: Boolean,
        rollDegrees: Float,
        steadinessScore: Float,
        currentZoom: Float
    ): Triple<String, FramingDirection, Float?> {
        if (avgLuminance < 0.14f) {
            return Triple("Low light detected — hold very steady", FramingDirection.STEADY, null)
        }
        if (target == null) {
            val prompt = when (sceneCategory) {
                SceneCategory.LANDSCAPE -> if (!isLevel) {
                    "Level horizon (${rollDegrees.toInt()}°)"
                } else {
                    "Pan slowly to frame the landscape"
                }
                SceneCategory.ARCHITECTURE -> if (!isLevel) {
                    "Align vertical lines (${rollDegrees.toInt()}°)"
                } else {
                    "Pan over to center the structure"
                }
                else -> "Find the shot..."
            }
            return Triple(prompt, if (!isLevel) FramingDirection.STEADY else FramingDirection.NONE, null)
        }

        val box = target.normalizedBox
        val area = (box.width() * box.height()).coerceIn(0f, 1f)
        val cx = box.centerX()
        val cy = box.centerY()

        // Distance / zoom checks
        if (area > 0.58f) {
            val zoomRec = if (currentZoom > 0.9f) 0.5f else null
            val msg = if (zoomRec != null) {
                "Too close — step back or use 0.5x"
            } else {
                "Move slightly back from subject"
            }
            return Triple(msg, FramingDirection.BACK, zoomRec)
        }
        if (area < 0.055f && currentZoom < 1.8f) {
            return Triple("Move closer or zoom to 2x", FramingDirection.CLOSER, 2.0f)
        }

        // Horizontal alignment (allows rule-of-thirds sweet spots 0.30..0.70)
        if (cx < 0.28f) {
            return Triple("Move slightly to the left", FramingDirection.LEFT, null)
        }
        if (cx > 0.72f) {
            return Triple("Move slightly to the right", FramingDirection.RIGHT, null)
        }
        if (cy < 0.24f) {
            return Triple("Tilt camera slightly up", FramingDirection.UP, null)
        }
        if (cy > 0.76f) {
            return Triple("Tilt camera slightly down", FramingDirection.DOWN, null)
        }

        if (!isLevel && abs(rollDegrees) > 2.8f) {
            return Triple("Level camera (${rollDegrees.toInt()}°)", FramingDirection.STEADY, null)
        }

        if (steadinessScore < 0.65f) {
            val subjectHint = when (sceneCategory) {
                SceneCategory.ARTWORK -> "Focus on the artwork detail, hold steady"
                SceneCategory.PORTRAIT -> "Hold steady for crisp portrait focus"
                else -> "Hold steady..."
            }
            return Triple(subjectHint, FramingDirection.STEADY, null)
        }

        return Triple("Perfect framing. Capture now!", FramingDirection.OPTIMAL, null)
    }
}

class OnDeviceSceneAnalyzer(
    private val isFrontCameraProvider: () -> Boolean,
    private val currentZoomProvider: () -> Float,
    private val isLevelProvider: () -> Boolean,
    private val rollDegreesProvider: () -> Float,
    private val steadinessProvider: () -> Float,
    private val onInsight: (OnDeviceFrameInsight) -> Unit
) : ImageAnalysis.Analyzer {

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .build()
    )

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    )

    private val imageLabeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
    )

    @Volatile
    private var isBusy = false
    private var lastAnalyzedTimestamp = 0L

    @Volatile
    private var latestBitmapLock = Any()

    @Volatile
    private var latestDownscaledBitmap: Bitmap? = null

    fun snapshotForGemini(): Bitmap? {
        synchronized(latestBitmapLock) {
            return latestDownscaledBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.copy(Bitmap.Config.ARGB_8888, false) else null
            }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        if (isBusy || now - lastAnalyzedTimestamp < 120L) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        isBusy = true
        lastAnalyzedTimestamp = now

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotationDegrees == 90 || rotationDegrees == 270) imageProxy.height else imageProxy.width
        val uprightHeight = if (rotationDegrees == 90 || rotationDegrees == 270) imageProxy.width else imageProxy.height
        val avgLuma = estimateLuminance(imageProxy)
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

        // Periodically capture a compressed 640px bitmap snapshot in memory for on-demand/throttled Gemini calls
        val previewBmp = convertToDownscaledBitmap(imageProxy, rotationDegrees, isFrontCameraProvider())
        if (previewBmp != null) {
            synchronized(latestBitmapLock) {
                latestDownscaledBitmap?.recycle()
                latestDownscaledBitmap = previewBmp
            }
        }

        val faceTask = faceDetector.process(inputImage)
        val objTask = objectDetector.process(inputImage)
        val labelTask = imageLabeler.process(inputImage)

        com.google.android.gms.tasks.Tasks.whenAllComplete(faceTask, objTask, labelTask)
            .addOnCompleteListener {
                try {
                    val faces = if (faceTask.isSuccessful) faceTask.result.orEmpty() else emptyList()
                    val objects = if (objTask.isSuccessful) objTask.result.orEmpty() else emptyList()
                    val labels = if (labelTask.isSuccessful) labelTask.result.orEmpty() else emptyList()

                    val isMirrored = isFrontCameraProvider()
                    val target = pickPrimaryTarget(
                        faces = faces.map { it.boundingBox },
                        objects = objects.map { obj ->
                            Triple(
                                obj.boundingBox,
                                obj.labels.firstOrNull()?.text ?: "Subject",
                                obj.labels.firstOrNull()?.confidence ?: 0.8f
                            )
                        },
                        frameWidth = uprightWidth.toFloat(),
                        frameHeight = uprightHeight.toFloat(),
                        mirrorX = isMirrored
                    )

                    val labelTexts = labels.map { it.text }
                    val (category, atmosphere) = FramingHeuristics.classifyScene(
                        labels = labelTexts,
                        hasFace = faces.isNotEmpty(),
                        avgLuminance = avgLuma
                    )
                    val sceneLabel = when {
                        faces.isNotEmpty() -> "Portrait"
                        labelTexts.isNotEmpty() -> "${category.displayName} • ${labelTexts.first()}"
                        else -> category.displayName
                    }

                    val (instruction, direction, suggestedZoom) = FramingHeuristics.evaluateComposition(
                        target = target,
                        sceneCategory = category,
                        avgLuminance = avgLuma,
                        isLevel = isLevelProvider(),
                        rollDegrees = rollDegreesProvider(),
                        steadinessScore = steadinessProvider(),
                        currentZoom = currentZoomProvider()
                    )

                    onInsight(
                        OnDeviceFrameInsight(
                            sceneCategory = category,
                            atmosphere = atmosphere,
                            sceneLabel = sceneLabel,
                            labelsSignature = labelTexts.take(3).joinToString(","),
                            avgLuminance = avgLuma,
                            primaryTarget = target,
                            instruction = instruction,
                            direction = direction,
                            suggestedZoom = suggestedZoom
                        )
                    )
                } catch (e: Exception) {
                    Log.w("OnDeviceSceneAnalyzer", "Analysis frame skipped", e)
                } finally {
                    isBusy = false
                    imageProxy.close()
                }
            }
    }

    private fun pickPrimaryTarget(
        faces: List<Rect>,
        objects: List<Triple<Rect, String, Float>>,
        frameWidth: Float,
        frameHeight: Float,
        mirrorX: Boolean
    ): SubjectTarget? {
        if (frameWidth <= 0f || frameHeight <= 0f) return null
        val largestFace = faces.maxByOrNull { it.width() * it.height() }
        if (largestFace != null) {
            return SubjectTarget(
                normalizedBox = normalizeRect(largestFace, frameWidth, frameHeight, mirrorX),
                label = "Face",
                confidence = 0.95f,
                isFace = true
            )
        }
        val bestObj = objects.maxByOrNull { it.first.width() * it.first.height() } ?: return null
        return SubjectTarget(
            normalizedBox = normalizeRect(bestObj.first, frameWidth, frameHeight, mirrorX),
            label = bestObj.second,
            confidence = bestObj.third,
            isFace = false
        )
    }

    private fun normalizeRect(rect: Rect, width: Float, height: Float, mirrorX: Boolean): RectF {
        val left = (rect.left / width).coerceIn(0f, 1f)
        val right = (rect.right / width).coerceIn(0f, 1f)
        val top = (rect.top / height).coerceIn(0f, 1f)
        val bottom = (rect.bottom / height).coerceIn(0f, 1f)
        return if (mirrorX) {
            RectF(1f - right, top, 1f - left, bottom)
        } else {
            RectF(left, top, right, bottom)
        }
    }

    private fun estimateLuminance(image: ImageProxy): Float {
        return try {
            val yBuffer = image.planes[0].buffer
            val remaining = yBuffer.remaining()
            if (remaining <= 0) return 0.5f
            var sum = 0L
            var count = 0
            val step = max(16, remaining / 256)
            var idx = 0
            while (idx < remaining) {
                sum += (yBuffer.get(idx).toInt() and 0xFF)
                count++
                idx += step
            }
            if (count == 0) 0.5f else (sum.toFloat() / (count * 255f)).coerceIn(0f, 1f)
        } catch (_: Exception) {
            0.5f
        }
    }

    private fun convertToDownscaledBitmap(
        imageProxy: ImageProxy,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean
    ): Bitmap? {
        return try {
            val yPlane = imageProxy.planes[0]
            val uPlane = imageProxy.planes[1]
            val vPlane = imageProxy.planes[2]

            val yBuffer = yPlane.buffer.duplicate()
            val uBuffer = uPlane.buffer.duplicate()
            val vBuffer = vPlane.buffer.duplicate()
            yBuffer.rewind()
            uBuffer.rewind()
            vBuffer.rewind()

            val ySize = yBuffer.remaining()
            val uSize = uBuffer.remaining()
            val vSize = vBuffer.remaining()

            val nv21 = ByteArray(ySize + uSize + vSize)
            yBuffer.get(nv21, 0, ySize)
            vBuffer.get(nv21, ySize, vSize)
            uBuffer.get(nv21, ySize + vSize, uSize)

            val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 65, out)
            val bytes = out.toByteArray()

            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

            val maxDim = 512f
            val scale = min(maxDim / raw.width, maxDim / raw.height).coerceAtMost(1f)
            val matrix = Matrix().apply {
                if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
                if (mirrorHorizontal) postScale(-1f, 1f)
                postScale(scale, scale)
            }
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed != raw) raw.recycle()
            transformed
        } catch (_: Exception) {
            null
        }
    }

    fun close() {
        objectDetector.close()
        faceDetector.close()
        imageLabeler.close()
        synchronized(latestBitmapLock) {
            latestDownscaledBitmap?.recycle()
            latestDownscaledBitmap = null
        }
    }
}
