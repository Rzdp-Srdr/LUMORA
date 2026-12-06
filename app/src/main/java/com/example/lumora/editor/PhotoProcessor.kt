package com.example.lumora.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import com.example.lumora.model.WatermarkStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object PhotoProcessor {

    fun decodeOrientedBitmap(file: File, maxDimension: Int, mirrorHorizontally: Boolean = false): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL
        return applyExifTransform(decoded, orientation, maxDimension, mirrorHorizontally)
    }

    fun decodeOrientedBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientation = context.contentResolver.openInputStream(uri)?.use {
            runCatching {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        return applyExifTransform(decoded, orientation, maxDimension, mirrorHorizontally = false)
    }

    private fun calculateSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        while (largest / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifTransform(
        bitmap: Bitmap,
        orientation: Int,
        maxDimension: Int,
        mirrorHorizontally: Boolean
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }
        val postWidth = if (orientation == ExifInterface.ORIENTATION_ROTATE_90 || orientation == ExifInterface.ORIENTATION_ROTATE_270) {
            bitmap.height
        } else {
            bitmap.width
        }
        val postHeight = if (orientation == ExifInterface.ORIENTATION_ROTATE_90 || orientation == ExifInterface.ORIENTATION_ROTATE_270) {
            bitmap.width
        } else {
            bitmap.height
        }
        val scale = min(maxDimension.toFloat() / postWidth, maxDimension.toFloat() / postHeight)
            .coerceAtMost(1f)
        if (scale < 0.999f) {
            matrix.postScale(scale, scale)
        }

        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed != bitmap) {
            bitmap.recycle()
        }
        return transformed
    }

    fun computeAtmosphereEnhancement(
        bitmap: Bitmap,
        sceneCategory: SceneCategory,
        atmosphere: SceneAtmosphere,
        autoWhiteBalance: Boolean
    ): EditParameters {
        val sample = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val pixels = IntArray(48 * 48)
        sample.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        if (sample != bitmap) sample.recycle()

        var sumLuma = 0f
        var shadowCount = 0
        var highlightCount = 0
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f

        for (px in pixels) {
            val r = Color.red(px) / 255f
            val g = Color.green(px) / 255f
            val b = Color.blue(px) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            sumLuma += luma
            if (luma < 0.22f) shadowCount++
            if (luma > 0.88f) highlightCount++
            sumR += r
            sumG += g
            sumB += b
        }

        val total = pixels.size.toFloat().coerceAtLeast(1f)
        val meanLuma = sumLuma / total
        val shadowRatio = shadowCount / total
        val highlightRatio = highlightCount / total
        val avgR = sumR / total
        val avgG = sumG / total
        val avgB = sumB / total

        // Restrained exposure & dynamic range recovery
        val exposureAdj = ((0.50f - meanLuma) * 0.42f).coerceIn(-0.18f, 0.26f)
        val shadowsAdj = if (shadowRatio > 0.28f) (shadowRatio * 0.48f).coerceIn(0.08f, 0.30f) else 0.06f
        val highlightsAdj = if (highlightRatio > 0.10f) -(highlightRatio * 0.55f).coerceIn(0.08f, 0.28f) else -0.04f

        // Subtle white balance neutrality when cast is pronounced
        var tempAdj = 0f
        var tintAdj = 0f
        if (autoWhiteBalance && atmosphere != SceneAtmosphere.WARM_GOLDEN) {
            val rbCast = avgB - avgR
            tempAdj = (rbCast * 0.28f).coerceIn(-0.14f, 0.14f)
            val greenCast = ((avgR + avgB) * 0.5f - avgG)
            tintAdj = (greenCast * 0.18f).coerceIn(-0.08f, 0.08f)
        }

        // Atmosphere & scene-specific polish
        return when (sceneCategory) {
            SceneCategory.PORTRAIT -> EditParameters(
                lookPreset = LookPreset.NATURAL,
                exposure = exposureAdj,
                contrast = 0.08f,
                saturation = 0.05f,
                highlights = highlightsAdj,
                shadows = shadowsAdj.coerceAtLeast(0.10f),
                sharpness = 0.14f,
                temperature = (tempAdj + 0.04f).coerceIn(-0.15f, 0.15f),
                tint = tintAdj
            )
            SceneCategory.ARCHITECTURE -> EditParameters(
                exposure = exposureAdj,
                contrast = 0.16f,
                saturation = 0.06f,
                highlights = highlightsAdj,
                shadows = shadowsAdj,
                sharpness = 0.28f,
                temperature = tempAdj - 0.02f,
                tint = tintAdj
            )
            SceneCategory.ARTWORK -> EditParameters(
                exposure = exposureAdj,
                contrast = 0.14f,
                saturation = 0.18f,
                highlights = highlightsAdj,
                shadows = shadowsAdj,
                sharpness = 0.24f,
                temperature = tempAdj,
                tint = tintAdj
            )
            SceneCategory.LANDSCAPE -> EditParameters(
                exposure = exposureAdj,
                contrast = 0.14f,
                saturation = 0.14f,
                highlights = highlightsAdj - 0.05f,
                shadows = shadowsAdj,
                sharpness = 0.22f,
                temperature = if (atmosphere == SceneAtmosphere.WARM_GOLDEN) 0.10f else tempAdj,
                tint = tintAdj
            )
            SceneCategory.NIGHT -> EditParameters(
                exposure = exposureAdj.coerceAtLeast(0.08f),
                contrast = 0.12f,
                saturation = 0.08f,
                highlights = -0.14f,
                shadows = (shadowsAdj + 0.14f).coerceAtMost(0.38f),
                sharpness = 0.12f,
                temperature = tempAdj,
                tint = tintAdj
            )
            SceneCategory.FOOD -> EditParameters(
                exposure = exposureAdj + 0.04f,
                contrast = 0.12f,
                saturation = 0.16f,
                highlights = highlightsAdj,
                shadows = shadowsAdj,
                sharpness = 0.22f,
                temperature = 0.08f,
                tint = tintAdj
            )
            else -> EditParameters(
                exposure = exposureAdj,
                contrast = 0.11f,
                saturation = 0.09f,
                highlights = highlightsAdj,
                shadows = shadowsAdj,
                sharpness = 0.18f,
                temperature = tempAdj,
                tint = tintAdj
            )
        }
    }

    fun renderEditedBitmap(
        source: Bitmap,
        params: EditParameters,
        watermarkSignature: String = "Shot on LUMORA",
        metadataLabel: String = ""
    ): Bitmap {
        val workingWidth = source.width
        val workingHeight = source.height

        var current = source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Optional Blur (before sharpen/grain)
        if (params.blur > 0.01f) {
            val blurred = applyFastBoxBlur(current, (params.blur * 10f).roundToInt().coerceIn(1, 10))
            if (blurred != current) {
                current.recycle()
                current = blurred
            }
        }

        // 2. ColorMatrix pass: Look + Brightness/Exposure/Contrast/Saturation/Temp/Tint + Film fade
        val cm = buildCombinedColorMatrix(params)
        val colorBitmap = Bitmap.createBitmap(workingWidth, workingHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(colorBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(current, 0f, 0f, paint)
        current.recycle()
        current = colorBitmap

        // 3. Shadows / Highlights / Film lifted blacks LUT pass
        if (kotlin.math.abs(params.highlights) > 0.01f ||
            kotlin.math.abs(params.shadows) > 0.01f ||
            params.film > 0.01f
        ) {
            applyToneLutInPlace(current, params.shadows, params.highlights, params.film)
        }

        // 4. Sharpness unsharp pass
        if (params.sharpness > 0.02f) {
            val sharpened = applySharpen(current, params.sharpness * 0.85f)
            current.recycle()
            current = sharpened
        }

        // 5. Glow pass
        if (params.glow > 0.02f) {
            applyGlowOverlay(current, params.glow)
        }

        // 6. Grain / Film grain pass
        val grainStrength = max(params.grain, params.film * 0.45f)
        if (grainStrength > 0.02f) {
            applyFilmGrainInPlace(current, grainStrength)
        }

        // 7. Vignette pass
        val vignetteStrength = max(params.vignette, if (params.lookPreset == LookPreset.CINEMATIC) 0.25f else 0f)
        if (vignetteStrength > 0.02f) {
            applyVignette(current, vignetteStrength)
        }

        // 8. Frames & Optional Watermark
        if (params.frameStyle != FrameStyle.NONE || params.watermarkStyle != WatermarkStyle.NONE) {
            val framed = applyFrameAndWatermark(
                bitmap = current,
                frameStyle = params.frameStyle,
                watermarkStyle = params.watermarkStyle,
                signature = watermarkSignature,
                metadataLabel = metadataLabel
            )
            if (framed != current) {
                current.recycle()
                current = framed
            }
        }

        return current
    }

    private fun buildCombinedColorMatrix(params: EditParameters): ColorMatrix {
        val result = ColorMatrix()

        // Apply Look Preset base
        when (params.lookPreset) {
            LookPreset.ORIGINAL -> Unit
            LookPreset.CINEMATIC -> {
                result.postConcat(saturationMatrix(0.88f))
                result.postConcat(contrastMatrix(1.16f))
                result.postConcat(tintTempMatrix(-0.08f, -0.04f))
            }
            LookPreset.HONEY -> {
                result.postConcat(saturationMatrix(1.14f))
                result.postConcat(contrastMatrix(1.06f))
                result.postConcat(tintTempMatrix(0.24f, 0.05f))
            }
            LookPreset.SIENA -> {
                result.postConcat(saturationMatrix(0.86f))
                result.postConcat(contrastMatrix(1.12f))
                result.postConcat(tintTempMatrix(0.20f, 0.10f))
            }
            LookPreset.ARCTIC -> {
                result.postConcat(saturationMatrix(0.92f))
                result.postConcat(contrastMatrix(1.10f))
                result.postConcat(tintTempMatrix(-0.24f, -0.04f))
            }
            LookPreset.VINTAGE -> {
                val sepia = ColorMatrix(
                    floatArrayOf(
                        0.92f, 0.16f, 0.04f, 0f, 10f,
                        0.08f, 0.88f, 0.04f, 0f, 6f,
                        0.04f, 0.10f, 0.72f, 0f, 2f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(sepia)
                result.postConcat(contrastMatrix(0.94f))
            }
            LookPreset.NATURAL -> {
                result.postConcat(saturationMatrix(1.08f))
                result.postConcat(contrastMatrix(1.05f))
            }
            LookPreset.PORTRAIT -> {
                result.postConcat(saturationMatrix(0.96f))
                result.postConcat(contrastMatrix(1.04f))
                result.postConcat(tintTempMatrix(0.06f, 0.03f))
            }
        }

        // Brightness + Exposure
        val expFactor = 2f.pow(params.exposure * 0.9f)
        val brightOffset = params.brightness * 55f
        val expMatrix = ColorMatrix(
            floatArrayOf(
                expFactor, 0f, 0f, 0f, brightOffset,
                0f, expFactor, 0f, 0f, brightOffset,
                0f, 0f, expFactor, 0f, brightOffset,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(expMatrix)

        // Contrast
        if (kotlin.math.abs(params.contrast) > 0.005f) {
            result.postConcat(contrastMatrix(1f + params.contrast * 0.55f))
        }

        // Saturation
        if (kotlin.math.abs(params.saturation) > 0.005f) {
            result.postConcat(saturationMatrix((1f + params.saturation).coerceAtLeast(0f)))
        }

        // Temperature & Tint
        if (kotlin.math.abs(params.temperature) > 0.005f || kotlin.math.abs(params.tint) > 0.005f) {
            result.postConcat(tintTempMatrix(params.temperature, params.tint))
        }

        // Film fade warmth
        if (params.film > 0.01f) {
            result.postConcat(contrastMatrix(1f - params.film * 0.14f))
            result.postConcat(saturationMatrix(1f - params.film * 0.15f))
        }

        return result
    }

    private fun contrastMatrix(scale: Float): ColorMatrix {
        val translate = (-0.5f * scale + 0.5f) * 255f
        return ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun saturationMatrix(sat: Float): ColorMatrix {
        return ColorMatrix().apply { setSaturation(sat) }
    }

    private fun tintTempMatrix(temp: Float, tint: Float): ColorMatrix {
        val rShift = temp * 26f + tint * 8f
        val gShift = -tint * 20f
        val bShift = -temp * 26f + tint * 8f
        return ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, rShift,
                0f, 1f, 0f, 0f, gShift,
                0f, 0f, 1f, 0f, bShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun applyToneLutInPlace(bitmap: Bitmap, shadows: Float, highlights: Float, film: Float) {
        val lut = IntArray(256)
        val blackLift = (film * 18f).roundToInt()
        for (i in 0..255) {
            val x = i / 255f
            val shadowWeight = (1f - x) * (1f - x)
            val highlightWeight = x * x
            var y = x + shadows * 0.35f * shadowWeight + highlights * 0.35f * highlightWeight
            y = y.coerceIn(0f, 1f)
            val mapped = (blackLift + y * (255 - blackLift)).roundToInt().coerceIn(0, 255)
            lut[i] = mapped
        }

        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (idx in pixels.indices) {
            val c = pixels[idx]
            val a = c ushr 24
            val r = lut[(c shr 16) and 0xFF]
            val g = lut[(c shr 8) and 0xFF]
            val b = lut[c and 0xFF]
            pixels[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applySharpen(bitmap: Bitmap, amount: Float): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return bitmap.copy(Bitmap.Config.ARGB_8888, true)

        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)

        val k = amount.coerceIn(0f, 1.2f)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = src[i]
                val up = src[i - w]
                val dn = src[i + w]
                val lf = src[i - 1]
                val rt = src[i + 1]

                val r = ((c shr 16) and 0xFF)
                val g = ((c shr 8) and 0xFF)
                val b = (c and 0xFF)

                val avgR = (((up shr 16) and 0xFF) + ((dn shr 16) and 0xFF) + ((lf shr 16) and 0xFF) + ((rt shr 16) and 0xFF)) * 0.25f
                val avgG = (((up shr 8) and 0xFF) + ((dn shr 8) and 0xFF) + ((lf shr 8) and 0xFF) + ((rt shr 8) and 0xFF)) * 0.25f
                val avgB = ((up and 0xFF) + (dn and 0xFF) + (lf and 0xFF) + (rt and 0xFF)) * 0.25f

                val nr = (r + k * (r - avgR)).roundToInt().coerceIn(0, 255)
                val ng = (g + k * (g - avgG)).roundToInt().coerceIn(0, 255)
                val nb = (b + k * (b - avgB)).roundToInt().coerceIn(0, 255)
                dst[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applyFastBoxBlur(bitmap: Bitmap, radius: Int): Bitmap {
        val scaleDown = 0.25f
        val sw = max(2, (bitmap.width * scaleDown).roundToInt())
        val sh = max(2, (bitmap.height * scaleDown).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, sw, sh, true)
        val pixels = IntArray(sw * sh)
        val tmp = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        val r = radius.coerceIn(1, 6)

        // Horizontal blur pass
        for (y in 0 until sh) {
            val row = y * sw
            for (x in 0 until sw) {
                var sr = 0
                var sg = 0
                var sb = 0
                var count = 0
                for (dx in -r..r) {
                    val nx = (x + dx).coerceIn(0, sw - 1)
                    val px = pixels[row + nx]
                    sr += (px shr 16) and 0xFF
                    sg += (px shr 8) and 0xFF
                    sb += px and 0xFF
                    count++
                }
                tmp[row + x] = (0xFF shl 24) or ((sr / count) shl 16) or ((sg / count) shl 8) or (sb / count)
            }
        }
        // Vertical blur pass
        for (x in 0 until sw) {
            for (y in 0 until sh) {
                var sr = 0
                var sg = 0
                var sb = 0
                var count = 0
                for (dy in -r..r) {
                    val ny = (y + dy).coerceIn(0, sh - 1)
                    val px = tmp[ny * sw + x]
                    sr += (px shr 16) and 0xFF
                    sg += (px shr 8) and 0xFF
                    sb += px and 0xFF
                    count++
                }
                pixels[y * sw + x] = (0xFF shl 24) or ((sr / count) shl 16) or ((sg / count) shl 8) or (sb / count)
            }
        }
        small.setPixels(pixels, 0, sw, 0, 0, sw, sh)
        val out = Bitmap.createScaledBitmap(small, bitmap.width, bitmap.height, true)
        small.recycle()
        return out
    }

    private fun applyGlowOverlay(bitmap: Bitmap, glow: Float) {
        val blurred = applyFastBoxBlur(bitmap, 4)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (glow * 95f).roundToInt().coerceIn(0, 120)
        }
        canvas.drawBitmap(blurred, 0f, 0f, paint)
        blurred.recycle()
    }

    private fun applyFilmGrainInPlace(bitmap: Bitmap, strength: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val maxDelta = (strength * 28f).roundToInt().coerceAtLeast(1)
        var seed = 0x5F3759DF
        for (i in pixels.indices) {
            seed = seed * 1664525 + 1013904223
            val noise = (((seed ushr 16) and 0xFF) - 128) * maxDelta / 128
            val c = pixels[i]
            val a = c ushr 24
            val r = (((c shr 16) and 0xFF) + noise).coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) + noise).coerceIn(0, 255)
            val b = ((c and 0xFF) + noise).coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applyVignette(bitmap: Bitmap, strength: Float) {
        val canvas = Canvas(bitmap)
        val cx = bitmap.width / 2f
        val cy = bitmap.height / 2f
        val radius = max(cx, cy) * 1.15f
        val edgeAlpha = (strength * 185f).roundToInt().coerceIn(0, 210)
        val gradient = RadialGradient(
            cx,
            cy,
            radius,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
        canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
    }

    private fun applyFrameAndWatermark(
        bitmap: Bitmap,
        frameStyle: FrameStyle,
        watermarkStyle: WatermarkStyle,
        signature: String,
        metadataLabel: String
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pad = when (frameStyle) {
            FrameStyle.NONE -> 0
            FrameStyle.MINIMAL_WHITE -> (min(w, h) * 0.035f).roundToInt()
            FrameStyle.GALLERY_MAT -> (min(w, h) * 0.075f).roundToInt()
            FrameStyle.CLASSIC_FILM -> (min(w, h) * 0.045f).roundToInt()
            FrameStyle.CINEMA_LETTERBOX -> 0
        }
        val extraBottom = when {
            watermarkStyle == WatermarkStyle.EXIF_BAR -> (min(w, h) * 0.11f).roundToInt().coerceAtLeast(48)
            frameStyle == FrameStyle.CLASSIC_FILM -> (min(w, h) * 0.09f).roundToInt()
            else -> pad
        }

        val outW = w + pad * 2
        val outH = h + pad + extraBottom
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val bgColor = when (frameStyle) {
            FrameStyle.MINIMAL_WHITE, FrameStyle.GALLERY_MAT, FrameStyle.CLASSIC_FILM -> Color.WHITE
            FrameStyle.NONE, FrameStyle.CINEMA_LETTERBOX -> if (watermarkStyle == WatermarkStyle.EXIF_BAR) Color.parseColor("#0E0F12") else Color.BLACK
        }
        canvas.drawColor(bgColor)
        canvas.drawBitmap(bitmap, pad.toFloat(), pad.toFloat(), null)

        if (frameStyle == FrameStyle.CINEMA_LETTERBOX) {
            val barH = (h * 0.11f)
            val barPaint = Paint().apply { color = Color.BLACK }
            canvas.drawRect(0f, 0f, outW.toFloat(), barH, barPaint)
            canvas.drawRect(0f, outH - barH, outW.toFloat(), outH.toFloat(), barPaint)
        }

        val dateText = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
        val infoLine = metadataLabel.ifBlank { dateText }

        when (watermarkStyle) {
            WatermarkStyle.NONE -> Unit
            WatermarkStyle.EXIF_BAR -> {
                val isLightBar = frameStyle == FrameStyle.MINIMAL_WHITE ||
                    frameStyle == FrameStyle.GALLERY_MAT ||
                    frameStyle == FrameStyle.CLASSIC_FILM
                val titleColor = if (isLightBar) Color.parseColor("#111215") else Color.WHITE
                val subColor = if (isLightBar) Color.parseColor("#5C626E") else Color.parseColor("#9CA3AF")
                val accentColor = Color.parseColor("#EAB308")
                val barCenterY = outH - extraBottom * 0.48f

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = titleColor
                    textSize = (extraBottom * 0.29f).coerceIn(14f, 44f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    letterSpacing = 0.16f
                }
                canvas.drawText("LUMORA", (pad + min(w, h) * 0.03f), barCenterY + titlePaint.textSize * 0.32f, titlePaint)

                val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = subColor
                    textSize = (extraBottom * 0.22f).coerceIn(11f, 32f)
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                }
                val rightX = outW - pad - min(w, h) * 0.03f
                canvas.drawText(
                    "$signature • $infoLine",
                    rightX,
                    barCenterY + sigPaint.textSize * 0.32f,
                    sigPaint
                )

                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                canvas.drawCircle(
                    pad + min(w, h) * 0.03f + titlePaint.measureText("LUMORA") + titlePaint.textSize * 0.5f,
                    barCenterY,
                    titlePaint.textSize * 0.16f,
                    dotPaint
                )
            }
            WatermarkStyle.MINIMAL_GOLD -> {
                val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FACC15")
                    textSize = (min(w, h) * 0.032f).coerceIn(14f, 46f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    letterSpacing = 0.18f
                    setShadowLayer(4f, 0f, 1f, Color.argb(170, 0, 0, 0))
                }
                val x = pad + w * 0.04f
                val y = pad + h - h * 0.04f
                canvas.drawText("LUMORA", x, y, goldPaint)
            }
            WatermarkStyle.SIGNATURE_CORNER -> {
                val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(235, 255, 255, 255)
                    textSize = (min(w, h) * 0.026f).coerceIn(12f, 38f)
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                    setShadowLayer(4f, 0f, 1f, Color.argb(180, 0, 0, 0))
                }
                canvas.drawText(
                    "$signature • $infoLine",
                    pad + w - w * 0.04f,
                    pad + h - h * 0.04f,
                    sigPaint
                )
            }
        }
        return out
    }
}
