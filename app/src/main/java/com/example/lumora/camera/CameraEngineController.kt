package com.example.lumora.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.media.CamcorderProfile
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.lumora.ai.OnDeviceSceneAnalyzer
import com.example.lumora.model.AspectRatioOption
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.CaptureMode
import com.example.lumora.model.FlashModeOption
import com.example.lumora.model.HardwareCapabilities
import com.example.lumora.model.HdrOption
import com.example.lumora.model.ImageQualityOption
import com.example.lumora.model.VideoResolutionOption
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class CameraEngineController(private val context: Context) {

    companion object {
        private const val TAG = "CameraEngineController"
        private val CANDIDATE_ZOOMS = listOf(0.5f, 1.0f, 2.0f, 4.5f, 9.0f)
    }

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        captureMode: CaptureMode,
        aspectRatio: AspectRatioOption,
        flashMode: FlashModeOption,
        settings: CameraSettings,
        analyzer: OnDeviceSceneAnalyzer,
        onZoomChanged: (Float) -> Unit,
        onCapabilitiesProbed: (HardwareCapabilities) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val provider = cameraProvider ?: getCameraProvider().also { cameraProvider = it }
            val extManager = extensionsManager ?: getExtensionsManager(provider).also { extensionsManager = it }

            val baseSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val finalSelector = resolveExtensionSelector(
                extManager = extManager,
                baseSelector = baseSelector,
                captureMode = captureMode,
                settings = settings
            )

            provider.unbindAll()

            val targetAspect = when (aspectRatio) {
                AspectRatioOption.RATIO_3_4, AspectRatioOption.RATIO_1_1 -> AspectRatio.RATIO_4_3
                AspectRatioOption.RATIO_9_16, AspectRatioOption.FULL -> AspectRatio.RATIO_16_9
            }

            preview = Preview.Builder()
                .setTargetAspectRatio(targetAspect)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            val captureQualityMode = when (settings.imageQuality) {
                ImageQualityOption.STANDARD -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                ImageQualityOption.HIGH, ImageQualityOption.MAXIMUM -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            }

            val camFlash = when (flashMode) {
                FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
                FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
                FlashModeOption.OFF -> ImageCapture.FLASH_MODE_OFF
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(captureQualityMode)
                .setTargetAspectRatio(targetAspect)
                .setFlashMode(camFlash)
                .setJpegQuality(settings.imageQuality.jpegQuality)
                .build()

            imageAnalysis = ImageAnalysis.Builder()
                .setTargetAspectRatio(targetAspect)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor, analyzer) }

            val useCaseGroupBuilder = UseCaseGroup.Builder()
                .addUseCase(preview!!)
                .addUseCase(imageAnalysis!!)

            var videoEncoderUnavailableError: String? = null
            if (captureMode == CaptureMode.VIDEO) {
                val targetInfo = runCatching {
                    finalSelector.filter(provider.availableCameraInfos).firstOrNull()
                }.getOrNull()

                if (targetInfo != null && hasAnyVideoEncoderProfile(targetInfo)) {
                    val quality = when (settings.videoResolution) {
                        VideoResolutionOption.UHD -> Quality.UHD
                        VideoResolutionOption.FHD -> Quality.FHD
                        VideoResolutionOption.HD -> Quality.HD
                        VideoResolutionOption.SD -> Quality.SD
                    }
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                quality,
                                androidx.camera.video.FallbackStrategy.higherQualityOrLowerThan(Quality.FHD)
                            )
                        )
                        .build()

                    val videoBuilder = VideoCapture.Builder(recorder)
                    if (settings.videoStabilisation) {
                        videoBuilder.setVideoStabilizationEnabled(true)
                    }
                    if (settings.videoFps in listOf(24, 30, 60)) {
                        videoBuilder.setTargetFrameRate(Range(settings.videoFps, settings.videoFps))
                    }
                    videoCapture = videoBuilder.build()
                    useCaseGroupBuilder.addUseCase(videoCapture!!)
                } else {
                    videoCapture = null
                    videoEncoderUnavailableError = "Video recording is unavailable on this camera"
                }
            } else {
                videoCapture = null
                useCaseGroupBuilder.addUseCase(imageCapture!!)
            }

            previewView.viewPort?.let { vp: ViewPort ->
                useCaseGroupBuilder.setViewPort(vp)
            }

            val boundCamera = provider.bindToLifecycle(
                lifecycleOwner,
                finalSelector,
                useCaseGroupBuilder.build()
            )
            camera = boundCamera

            val capabilities = probeCapabilities(boundCamera, extManager, baseSelector)
            onCapabilitiesProbed(capabilities)

            if (videoEncoderUnavailableError != null) {
                onError(videoEncoderUnavailableError)
            }

            boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { zoomState ->
                zoomState?.let { onZoomChanged(it.zoomRatio) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind CameraX use cases", e)
            onError(e.localizedMessage ?: "Camera initialization failed")
        }
    }

    private fun resolveExtensionSelector(
        extManager: ExtensionsManager,
        baseSelector: CameraSelector,
        captureMode: CaptureMode,
        settings: CameraSettings
    ): CameraSelector {
        if (captureMode != CaptureMode.PHOTO) return baseSelector
        return try {
            when {
                settings.hdrMode == HdrOption.ON &&
                    extManager.isExtensionAvailable(baseSelector, ExtensionMode.HDR) ->
                    extManager.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.HDR)

                settings.lowLightEnhancement &&
                    extManager.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) ->
                    extManager.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.NIGHT)

                settings.hdrMode == HdrOption.AUTO &&
                    extManager.isExtensionAvailable(baseSelector, ExtensionMode.AUTO) ->
                    extManager.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.AUTO)

                else -> baseSelector
            }
        } catch (e: Exception) {
            Log.w(TAG, "Extension fallback to standard selector", e)
            baseSelector
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun hasEncoderProfileForQuality(
        camIdStr: String?,
        camIdInt: Int?,
        camcorderQuality: Int
    ): Boolean {
        if (camIdStr == null) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val allProfiles = CamcorderProfile.getAll(camIdStr, camcorderQuality)
                allProfiles != null && allProfiles.videoProfiles.isNotEmpty()
            } else {
                camIdInt != null &&
                    @Suppress("DEPRECATION")
                    CamcorderProfile.hasProfile(camIdInt, camcorderQuality)
            }
        }.getOrDefault(false)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun hasAnyVideoEncoderProfile(info: CameraInfo): Boolean {
        val camIdStr = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull() ?: return false
        val camIdInt = camIdStr.toIntOrNull()
        val standardQualities = intArrayOf(
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P
        )
        return standardQualities.any { q -> hasEncoderProfileForQuality(camIdStr, camIdInt, q) }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun probeCapabilities(
        boundCamera: Camera,
        extManager: ExtensionsManager,
        baseSelector: CameraSelector
    ): HardwareCapabilities {
        val info = boundCamera.cameraInfo
        val zoomState = info.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1.0f
        val maxZ = zoomState?.maxZoomRatio ?: 4.0f

        val presets = buildList {
            for (candidate in CANDIDATE_ZOOMS) {
                if (candidate == 1.0f) {
                    add(1.0f)
                } else if (candidate in (minZ - 0.05f)..(maxZ + 0.05f)) {
                    add(candidate.coerceIn(minZ, maxZ))
                }
            }
            if (!contains(1.0f)) add(1.0f)
        }.distinct().sorted()

        val hasVideoProfiles = hasAnyVideoEncoderProfile(info)
        val supportedQualities = if (hasVideoProfiles) {
            runCatching { QualitySelector.getSupportedQualities(info) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val resOptions = buildList {
            if (Quality.UHD in supportedQualities) add(VideoResolutionOption.UHD)
            if (Quality.FHD in supportedQualities) add(VideoResolutionOption.FHD)
            if (Quality.HD in supportedQualities) add(VideoResolutionOption.HD)
            if (Quality.SD in supportedQualities) add(VideoResolutionOption.SD)
        }.ifEmpty { listOf(VideoResolutionOption.FHD, VideoResolutionOption.HD) }

        val fpsRanges = runCatching {
            Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.toList()
                .orEmpty()
        }.getOrDefault(emptyList())

        val supportedFps = listOf(24, 30, 60).filter { target ->
            fpsRanges.any { range -> range.upper >= target && range.lower <= target }
        }.ifEmpty { listOf(30) }

        val isHdr = runCatching { extManager.isExtensionAvailable(baseSelector, ExtensionMode.HDR) }
            .getOrDefault(false)
        val isNight = runCatching { extManager.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) }
            .getOrDefault(false)
        val isStabSupported = runCatching {
            val modes = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            val oisModes = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            (modes?.any { it != 0 } == true) || (oisModes?.any { it != 0 } == true)
        }.getOrDefault(false)

        return HardwareCapabilities(
            minZoomRatio = minZ,
            maxZoomRatio = maxZ,
            supportedZoomPresets = presets,
            hasFlash = info.hasFlashUnit(),
            isHdrSupported = isHdr,
            isNightExtensionSupported = isNight,
            supportedVideoResolutions = resOptions,
            supportedFps = supportedFps,
            isVideoStabilisationSupported = isStabSupported,
            isVideoSupported = hasVideoProfiles && supportedQualities.isNotEmpty()
        )
    }

    fun setZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        cam.cameraControl.setZoomRatio(clamped)
    }

    fun setFlashMode(flashMode: FlashModeOption) {
        imageCapture?.flashMode = when (flashMode) {
            FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
            FlashModeOption.OFF -> ImageCapture.FLASH_MODE_OFF
        }
    }

    fun focusAtPoint(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    fun capturePhotoToTempFile(
        onCaptured: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        val cap = imageCapture
        if (cap == null) {
            onError("Camera not ready")
            return
        }
        val tempFile = File(context.cacheDir, "lumora_raw_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        cap.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onCaptured(tempFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed", exception)
                    onError(exception.localizedMessage ?: "Capture failed")
                }
            }
        )
    }

    fun startVideoRecording(
        enableAudio: Boolean,
        onStarted: () -> Unit,
        onFinalized: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val vc = videoCapture
        if (vc == null) {
            onError("Video mode not ready")
            return
        }
        if (activeRecording != null) return

        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "LUMORA_$name.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/LUMORA")
            }
        }

        val mediaStoreOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(contentValues)
            .build()

        var pending = vc.output.prepareRecording(context, mediaStoreOptions)
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (enableAudio && hasAudioPerm) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onError("Video recording failed (${event.error})")
                    } else {
                        onFinalized(event.outputResults.outputUri)
                    }
                }
            }
        }
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
    }

    fun isRecording(): Boolean = activeRecording != null

    fun release() {
        activeRecording?.stop()
        cameraProvider?.unbindAll()
        analysisExecutor.shutdown()
    }

    private suspend fun getCameraProvider(): ProcessCameraProvider =
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                cont.resume(future.get())
            }, ContextCompat.getMainExecutor(context))
        }

    private suspend fun getExtensionsManager(provider: ProcessCameraProvider): ExtensionsManager =
        suspendCancellableCoroutine { cont ->
            val future = ExtensionsManager.getInstanceAsync(context, provider)
            future.addListener({
                cont.resume(future.get())
            }, ContextCompat.getMainExecutor(context))
        }
}
