package com.example.lumora.camera

import android.app.Application
import android.media.MediaActionSound
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.lumora.ai.GeminiResult
import com.example.lumora.ai.GeminiVisionAdvisor
import com.example.lumora.ai.OnDeviceFrameInsight
import com.example.lumora.ai.OnDeviceSceneAnalyzer
import com.example.lumora.data.SettingsRepository
import com.example.lumora.editor.EditParameters
import com.example.lumora.editor.PhotoProcessor
import com.example.lumora.gallery.MediaStoreRepository
import com.example.lumora.model.AiAssistantPhase
import com.example.lumora.model.AiGuidanceState
import com.example.lumora.model.AspectRatioOption
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.CaptureMode
import com.example.lumora.model.FlashModeOption
import com.example.lumora.model.FramingDirection
import com.example.lumora.model.HardwareCapabilities
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import com.example.lumora.model.WatermarkStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface CameraUiEvent {
    data class OpenEditor(val uriString: String, val metadataLabel: String) : CameraUiEvent
    data class ShowMessage(val message: String) : CameraUiEvent
    data object RequestAudioPermissionForVideo : CameraUiEvent
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CameraViewModel"
        private const val GEMINI_AUTO_COOLDOWN_MS = 6_000L
    }

    val settingsRepository = SettingsRepository(application)
    val mediaStoreRepository = MediaStoreRepository(application)
    private val cameraEngine = CameraEngineController(application)
    private val motionMonitor = MotionSensorMonitor(application)
    private val voiceSpeaker = VoiceGuidanceSpeaker(application)
    private val geminiAdvisor = GeminiVisionAdvisor()
    private val mediaActionSound = runCatching { MediaActionSound() }.getOrNull()

    val settings: StateFlow<CameraSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CameraSettings())

    val savedAccounts: StateFlow<List<String>> = settingsRepository.savedGoogleAccountsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeAccountHasGeminiKey: StateFlow<Boolean> = settingsRepository.observeActiveAccountHasGeminiKey()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _hasCameraPermission = MutableStateFlow(false)
    val hasCameraPermission: StateFlow<Boolean> = _hasCameraPermission.asStateFlow()

    private val _lensFacing = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    val lensFacing: StateFlow<Int> = _lensFacing.asStateFlow()

    private val _captureMode = MutableStateFlow(CaptureMode.PHOTO)
    val captureMode: StateFlow<CaptureMode> = _captureMode.asStateFlow()

    private val _aspectRatio = MutableStateFlow(AspectRatioOption.RATIO_3_4)
    val aspectRatio: StateFlow<AspectRatioOption> = _aspectRatio.asStateFlow()

    private val _flashMode = MutableStateFlow(FlashModeOption.AUTO)
    val flashMode: StateFlow<FlashModeOption> = _flashMode.asStateFlow()

    private val _currentZoom = MutableStateFlow(1.0f)
    val currentZoom: StateFlow<Float> = _currentZoom.asStateFlow()

    private val _capabilities = MutableStateFlow(HardwareCapabilities())
    val capabilities: StateFlow<HardwareCapabilities> = _capabilities.asStateFlow()

    private val _guidanceState = MutableStateFlow(AiGuidanceState())
    val guidanceState: StateFlow<AiGuidanceState> = _guidanceState.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _timerRemainingSec = MutableStateFlow(0)
    val timerRemainingSec: StateFlow<Int> = _timerRemainingSec.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0L)
    val recordingDurationSec: StateFlow<Long> = _recordingDurationSec.asStateFlow()

    private val _screenFlashActive = MutableStateFlow(false)
    val screenFlashActive: StateFlow<Boolean> = _screenFlashActive.asStateFlow()

    private val _shutterFlashVisible = MutableStateFlow(false)
    val shutterFlashVisible: StateFlow<Boolean> = _shutterFlashVisible.asStateFlow()

    private val _latestGalleryUri = MutableStateFlow<String?>(null)
    val latestGalleryUri: StateFlow<String?> = _latestGalleryUri.asStateFlow()

    private val _events = MutableSharedFlow<CameraUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<CameraUiEvent> = _events.asSharedFlow()

    private var timerJob: Job? = null
    private var recordingTickerJob: Job? = null
    private var geminiJob: Job? = null
    private var lastGeminiCallMs = 0L
    private var lastGeminiSignature = ""
    private var lastGeminiOverrideUntilMs = 0L
    private var steadyOptimalSinceMs = 0L
    private var autoCaptureFiredForSession = false

    private val onDeviceAnalyzer = OnDeviceSceneAnalyzer(
        isFrontCameraProvider = { _lensFacing.value == CameraSelector.LENS_FACING_FRONT },
        currentZoomProvider = { _currentZoom.value },
        isLevelProvider = { motionMonitor.telemetry.value.isLevel },
        rollDegreesProvider = { motionMonitor.telemetry.value.rollDegrees },
        steadinessProvider = { motionMonitor.telemetry.value.steadinessScore },
        onInsight = { insight -> handleOnDeviceInsight(insight) }
    )

    init {
        motionMonitor.start()
        refreshLatestThumbnail()

        viewModelScope.launch {
            motionMonitor.telemetry.collect { tel ->
                val cur = _guidanceState.value
                _guidanceState.value = cur.copy(
                    rollDegrees = tel.rollDegrees,
                    pitchDegrees = tel.pitchDegrees,
                    isLevel = tel.isLevel,
                    steadinessScore = tel.steadinessScore
                )
                evaluateAiAssistantSteadiness()
            }
        }
    }

    fun onPermissionUpdated(granted: Boolean) {
        _hasCameraPermission.value = granted
    }

    fun refreshLatestThumbnail() {
        viewModelScope.launch {
            val items = mediaStoreRepository.queryLumoraMedia()
            _latestGalleryUri.value = items.firstOrNull()?.uriString
        }
    }

    fun bindCameraToPreview(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (!_hasCameraPermission.value) return
        viewModelScope.launch {
            cameraEngine.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                lensFacing = _lensFacing.value,
                captureMode = _captureMode.value,
                aspectRatio = _aspectRatio.value,
                flashMode = _flashMode.value,
                settings = settings.value,
                analyzer = onDeviceAnalyzer,
                onZoomChanged = { zoom -> _currentZoom.value = zoom },
                onCapabilitiesProbed = { caps ->
                    _capabilities.value = caps
                    sanitizeSettingsAgainstCapabilities(caps)
                },
                onError = { msg ->
                    _events.tryEmit(CameraUiEvent.ShowMessage(msg))
                }
            )
        }
    }

    private fun sanitizeSettingsAgainstCapabilities(caps: HardwareCapabilities) {
        val current = settings.value
        val needsVideoResFix = current.videoResolution !in caps.supportedVideoResolutions
        val needsFpsFix = current.videoFps !in caps.supportedFps
        val needsStabFix = !caps.isVideoStabilisationSupported && current.videoStabilisation
        if (!needsVideoResFix && !needsFpsFix && !needsStabFix) return

        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                var updated = cur
                if (cur.videoResolution !in caps.supportedVideoResolutions) {
                    updated = updated.copy(videoResolution = caps.supportedVideoResolutions.first())
                }
                if (cur.videoFps !in caps.supportedFps) {
                    updated = updated.copy(videoFps = caps.supportedFps.first())
                }
                if (!caps.isVideoStabilisationSupported && cur.videoStabilisation) {
                    updated = updated.copy(videoStabilisation = false)
                }
                updated
            }
        }
    }

    fun toggleLensFacing() {
        _lensFacing.value = if (_lensFacing.value == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_isRecording.value) return
        _captureMode.value = mode
    }

    fun cycleAspectRatio() {
        val values = AspectRatioOption.entries
        val next = values[(values.indexOf(_aspectRatio.value) + 1) % values.size]
        _aspectRatio.value = next
    }

    fun setAspectRatio(option: AspectRatioOption) {
        _aspectRatio.value = option
    }

    fun cycleFlashMode() {
        val values = FlashModeOption.entries
        val next = values[(values.indexOf(_flashMode.value) + 1) % values.size]
        _flashMode.value = next
        cameraEngine.setFlashMode(next)
    }

    fun setZoomRatio(ratio: Float) {
        cameraEngine.setZoomRatio(ratio)
    }

    fun focusAtPoint(previewView: PreviewView, x: Float, y: Float) {
        cameraEngine.focusAtPoint(previewView, x, y)
    }

    fun markDeveloperCreditSeen() {
        viewModelScope.launch {
            settingsRepository.markDeveloperCreditSeen()
        }
    }

    private fun handleOnDeviceInsight(insight: OnDeviceFrameInsight) {
        val cfg = settings.value
        val now = SystemClock.elapsedRealtime()
        val telemetry = motionMonitor.telemetry.value

        val hasGeminiKey = activeAccountHasGeminiKey.value && cfg.cloudGeminiEnabled
        val preserveGeminiCue = now < lastGeminiOverrideUntilMs && _guidanceState.value.phase != AiAssistantPhase.IDLE

        val newInstruction = when {
            !cfg.aiCompositionGuidance -> ""
            preserveGeminiCue -> _guidanceState.value.instructionText
            else -> insight.instruction
        }

        val currentPhase = _guidanceState.value.phase
        val updatedPhase = if (currentPhase == AiAssistantPhase.IDLE || currentPhase == AiAssistantPhase.SCANNING) {
            currentPhase
        } else {
            when {
                insight.direction == FramingDirection.OPTIMAL && telemetry.steadinessScore >= 0.78f -> {
                    if (cfg.aiAutoCaptureWhenSteady) AiAssistantPhase.WAITING_STEADY else AiAssistantPhase.READY_MANUAL
                }
                else -> AiAssistantPhase.GUIDING
            }
        }

        _guidanceState.value = _guidanceState.value.copy(
            sceneCategory = if (cfg.aiSceneDetection) insight.sceneCategory else SceneCategory.GENERAL,
            atmosphere = insight.atmosphere,
            sceneLabel = if (cfg.aiSceneDetection) insight.sceneLabel else "Standard",
            instructionText = newInstruction,
            direction = if (preserveGeminiCue) _guidanceState.value.direction else insight.direction,
            suggestedZoom = if (preserveGeminiCue) _guidanceState.value.suggestedZoom else insight.suggestedZoom,
            targetSubject = if (cfg.realTimeSubjectTracking) insight.primaryTarget else null,
            phase = updatedPhase,
            isGeminiConnected = hasGeminiKey
        )

        if (cfg.aiVoiceGuidance && newInstruction.isNotBlank() && insight.direction != FramingDirection.NONE) {
            voiceSpeaker.speakCue(newInstruction, enabled = true)
        }

        // Throttled background Gemini key-frame check: ONLY when key is linked, scene shifted, steady, and cooldown elapsed
        if (hasGeminiKey &&
            cfg.autoSceneRecognition &&
            cfg.aiSceneDetection &&
            telemetry.steadinessScore >= 0.72f &&
            now - lastGeminiCallMs >= GEMINI_AUTO_COOLDOWN_MS &&
            insight.labelsSignature != lastGeminiSignature &&
            geminiJob?.isActive != true
        ) {
            lastGeminiSignature = insight.labelsSignature
            requestGeminiKeyframeAnalysis(isManualAiCapture = false)
        }
    }

    fun triggerAiCaptureAssistant() {
        if (!_hasCameraPermission.value) {
            _events.tryEmit(CameraUiEvent.ShowMessage("Camera permission is required for AI Capture"))
            return
        }
        val curPhase = _guidanceState.value.phase
        if (curPhase != AiAssistantPhase.IDLE) {
            // Cancel active AI capture guidance session
            steadyOptimalSinceMs = 0L
            autoCaptureFiredForSession = false
            _guidanceState.value = _guidanceState.value.copy(phase = AiAssistantPhase.IDLE)
            return
        }

        steadyOptimalSinceMs = 0L
        autoCaptureFiredForSession = false
        _guidanceState.value = _guidanceState.value.copy(
            phase = AiAssistantPhase.SCANNING,
            instructionText = "Analyzing scene..."
        )
        voiceSpeaker.speakCue("Analyzing scene", enabled = settings.value.aiVoiceGuidance, urgent = true)

        val cfg = settings.value
        if (cfg.cloudGeminiEnabled && activeAccountHasGeminiKey.value) {
            requestGeminiKeyframeAnalysis(isManualAiCapture = true)
        } else {
            // Immediate on-device coaching session
            viewModelScope.launch {
                delay(350L)
                if (_guidanceState.value.phase == AiAssistantPhase.SCANNING) {
                    _guidanceState.value = _guidanceState.value.copy(
                        phase = AiAssistantPhase.GUIDING,
                        geminiStatusNote = if (cfg.cloudGeminiEnabled) "On-device AI active (link Google key in Settings for Gemini Vision)" else null
                    )
                }
            }
        }
    }

    private fun requestGeminiKeyframeAnalysis(isManualAiCapture: Boolean) {
        val snapshot = onDeviceAnalyzer.snapshotForGemini() ?: return
        val cfg = settings.value
        val email = cfg.activeGoogleEmail

        geminiJob?.cancel()
        geminiJob = viewModelScope.launch {
            val apiKey = settingsRepository.getGeminiKeyForAccount(email)
            if (apiKey.isNullOrBlank()) {
                snapshot.recycle()
                if (isManualAiCapture) {
                    _guidanceState.value = _guidanceState.value.copy(
                        phase = AiAssistantPhase.GUIDING,
                        isGeminiAnalyzing = false,
                        geminiStatusNote = "Add your Google account's Gemini key in Settings for cloud scene intelligence"
                    )
                }
                return@launch
            }

            lastGeminiCallMs = SystemClock.elapsedRealtime()
            _guidanceState.value = _guidanceState.value.copy(isGeminiAnalyzing = true, geminiStatusNote = null)

            val result = geminiAdvisor.analyzeKeyframe(
                bitmap = snapshot,
                apiKey = apiKey,
                currentZoom = _currentZoom.value,
                supportedZooms = _capabilities.value.supportedZoomPresets,
                rollDegrees = motionMonitor.telemetry.value.rollDegrees
            )
            snapshot.recycle()

            when (result) {
                is GeminiResult.Success -> {
                    val data = result.analysis
                    lastGeminiOverrideUntilMs = SystemClock.elapsedRealtime() + 4500L
                    val nextPhase = when {
                        _guidanceState.value.phase == AiAssistantPhase.IDLE -> AiAssistantPhase.IDLE
                        data.isCompositionOptimal && settings.value.aiAutoCaptureWhenSteady -> AiAssistantPhase.WAITING_STEADY
                        data.isCompositionOptimal -> AiAssistantPhase.READY_MANUAL
                        else -> AiAssistantPhase.GUIDING
                    }
                    _guidanceState.value = _guidanceState.value.copy(
                        sceneCategory = data.sceneCategory,
                        atmosphere = data.atmosphere,
                        sceneLabel = data.sceneTitle,
                        instructionText = data.instruction,
                        direction = data.direction,
                        suggestedZoom = data.recommendedZoom,
                        phase = nextPhase,
                        isGeminiAnalyzing = false,
                        geminiStatusNote = null
                    )
                    if (settings.value.aiVoiceGuidance) {
                        voiceSpeaker.speakCue(data.instruction, enabled = true, urgent = isManualAiCapture)
                    }
                }
                is GeminiResult.Error -> {
                    _guidanceState.value = _guidanceState.value.copy(
                        isGeminiAnalyzing = false,
                        phase = if (_guidanceState.value.phase == AiAssistantPhase.SCANNING) AiAssistantPhase.GUIDING else _guidanceState.value.phase,
                        geminiStatusNote = result.message
                    )
                }
            }
        }
    }

    private fun evaluateAiAssistantSteadiness() {
        val state = _guidanceState.value
        val cfg = settings.value
        if (state.phase != AiAssistantPhase.WAITING_STEADY && state.phase != AiAssistantPhase.GUIDING) {
            steadyOptimalSinceMs = 0L
            return
        }
        if (!cfg.aiAutoCaptureWhenSteady || autoCaptureFiredForSession || _isCapturing.value) return

        val isOptimal = state.direction == FramingDirection.OPTIMAL && state.steadinessScore >= 0.80f
        val now = SystemClock.elapsedRealtime()
        if (isOptimal) {
            if (steadyOptimalSinceMs == 0L) {
                steadyOptimalSinceMs = now
            } else if (now - steadyOptimalSinceMs >= 750L) {
                autoCaptureFiredForSession = true
                _guidanceState.value = state.copy(
                    phase = AiAssistantPhase.IDLE,
                    instructionText = "Perfect framing. Capture now!"
                )
                voiceSpeaker.speakCue("Capturing", enabled = cfg.aiVoiceGuidance, urgent = true)
                capturePhotoNow()
            }
        } else {
            steadyOptimalSinceMs = 0L
        }
    }

    fun onShutterPressed(needsAudioPermissionCallback: () -> Boolean) {
        if (!_hasCameraPermission.value) {
            _events.tryEmit(CameraUiEvent.ShowMessage("Please grant camera permission first"))
            return
        }
        if (_captureMode.value == CaptureMode.VIDEO) {
            if (_isRecording.value || cameraEngine.isRecording()) {
                stopVideoRecording()
            } else {
                if (settings.value.recordingSound && needsAudioPermissionCallback()) {
                    _events.tryEmit(CameraUiEvent.RequestAudioPermissionForVideo)
                } else {
                    startVideoRecording()
                }
            }
            return
        }

        if (_isCapturing.value) return
        // Cancel AI session cleanly if user taps shutter manually
        if (_guidanceState.value.phase != AiAssistantPhase.IDLE) {
            _guidanceState.value = _guidanceState.value.copy(phase = AiAssistantPhase.IDLE)
        }

        val delaySec = settings.value.timerSeconds
        if (delaySec > 0) {
            startTimerAndCapture(delaySec)
        } else {
            capturePhotoNow()
        }
    }

    private fun startTimerAndCapture(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (rem in seconds downTo 1) {
                _timerRemainingSec.value = rem
                delay(1000L)
            }
            _timerRemainingSec.value = 0
            capturePhotoNow()
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        _timerRemainingSec.value = 0
    }

    private fun capturePhotoNow() {
        if (!_hasCameraPermission.value || _isCapturing.value) return
        _isCapturing.value = true
        val cfg = settings.value
        val isFront = _lensFacing.value == CameraSelector.LENS_FACING_FRONT

        viewModelScope.launch {
            if (isFront && _flashMode.value == FlashModeOption.ON) {
                _screenFlashActive.value = true
                delay(140L)
            }

            if (cfg.shutterSound) {
                runCatching { mediaActionSound?.play(MediaActionSound.SHUTTER_CLICK) }
            }
            _shutterFlashVisible.value = true

            cameraEngine.capturePhotoToTempFile(
                onCaptured = { tempFile ->
                    _screenFlashActive.value = false
                    _shutterFlashVisible.value = false
                    processCapturedFile(tempFile, isFront, cfg)
                },
                onError = { err ->
                    _screenFlashActive.value = false
                    _shutterFlashVisible.value = false
                    _isCapturing.value = false
                    _events.tryEmit(CameraUiEvent.ShowMessage(err))
                }
            )
        }
    }

    private fun processCapturedFile(
        tempFile: java.io.File,
        isFront: Boolean,
        cfg: CameraSettings
    ) {
        viewModelScope.launch {
            try {
                val sceneCat = _guidanceState.value.sceneCategory
                val atmosphere = _guidanceState.value.atmosphere
                val zoomTag = String.format(java.util.Locale.US, "%.1fx", _currentZoom.value)
                val metadataLabel = "$zoomTag • ${sceneCat.displayName}"

                val savedUri: Uri? = withContext(Dispatchers.Default) {
                    val decoded = PhotoProcessor.decodeOrientedBitmap(
                        file = tempFile,
                        maxDimension = 3072,
                        mirrorHorizontally = isFront && cfg.mirrorFrontCamera
                    ) ?: return@withContext null

                    try {
                        if (cfg.saveOriginalPhotos) {
                            mediaStoreRepository.saveBitmapToGallery(
                                bitmap = decoded,
                                namePrefix = "LUMORA_ORIG",
                                jpegQuality = cfg.imageQuality.jpegQuality
                            )
                        }

                        val watermarkToUse = if (cfg.autoWatermarkOnCapture) {
                            WatermarkStyle.EXIF_BAR
                        } else {
                            WatermarkStyle.NONE
                        }

                        val finalBitmap = if (cfg.autoEnhancement || watermarkToUse != WatermarkStyle.NONE) {
                            val autoParams = if (cfg.autoEnhancement) {
                                PhotoProcessor.computeAtmosphereEnhancement(
                                    bitmap = decoded,
                                    sceneCategory = sceneCat,
                                    atmosphere = atmosphere,
                                    autoWhiteBalance = cfg.autoWhiteBalance
                                ).copy(watermarkStyle = watermarkToUse)
                            } else {
                                EditParameters(watermarkStyle = watermarkToUse)
                            }
                            PhotoProcessor.renderEditedBitmap(
                                source = decoded,
                                params = autoParams,
                                watermarkSignature = cfg.watermarkSignature,
                                metadataLabel = metadataLabel
                            )
                        } else {
                            decoded
                        }

                        val uri = mediaStoreRepository.saveBitmapToGallery(
                            bitmap = finalBitmap,
                            namePrefix = "LUMORA",
                            jpegQuality = cfg.imageQuality.jpegQuality
                        )
                        if (finalBitmap !== decoded) finalBitmap.recycle()
                        uri
                    } finally {
                        decoded.recycle()
                        tempFile.delete()
                    }
                }

                _isCapturing.value = false
                if (savedUri != null) {
                    _latestGalleryUri.value = savedUri.toString()
                    if (!cfg.quickCapture) {
                        _events.tryEmit(CameraUiEvent.OpenEditor(savedUri.toString(), metadataLabel))
                    } else {
                        _events.tryEmit(CameraUiEvent.ShowMessage("Saved to Gallery"))
                    }
                } else {
                    _events.tryEmit(CameraUiEvent.ShowMessage("Failed saving captured photo"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing photo", e)
                _isCapturing.value = false
                _events.tryEmit(CameraUiEvent.ShowMessage("Could not process photo"))
            }
        }
    }

    fun startVideoRecording() {
        if (!_hasCameraPermission.value || _isRecording.value) return
        if (!_capabilities.value.isVideoSupported) {
            _events.tryEmit(CameraUiEvent.ShowMessage("Video recording is unavailable on this camera"))
            return
        }
        val cfg = settings.value
        if (cfg.shutterSound) {
            runCatching { mediaActionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        cameraEngine.startVideoRecording(
            enableAudio = cfg.recordingSound,
            onStarted = {
                _isRecording.value = true
                _recordingDurationSec.value = 0L
                recordingTickerJob?.cancel()
                recordingTickerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000L)
                        _recordingDurationSec.value += 1L
                    }
                }
            },
            onFinalized = { uri ->
                recordingTickerJob?.cancel()
                _isRecording.value = false
                _recordingDurationSec.value = 0L
                if (cfg.shutterSound) {
                    runCatching { mediaActionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
                }
                if (uri != null) {
                    _latestGalleryUri.value = uri.toString()
                    _events.tryEmit(CameraUiEvent.ShowMessage("Video saved to Gallery"))
                }
            },
            onError = { err ->
                recordingTickerJob?.cancel()
                _isRecording.value = false
                _events.tryEmit(CameraUiEvent.ShowMessage(err))
            }
        )
    }

    fun stopVideoRecording() {
        cameraEngine.stopVideoRecording()
    }

    override fun onCleared() {
        super.onCleared()
        motionMonitor.stop()
        voiceSpeaker.shutdown()
        onDeviceAnalyzer.close()
        cameraEngine.release()
        runCatching { mediaActionSound?.release() }
    }
}
