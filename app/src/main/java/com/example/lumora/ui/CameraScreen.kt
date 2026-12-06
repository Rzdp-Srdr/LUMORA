package com.example.lumora.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.lumora.camera.CameraUiEvent
import com.example.lumora.camera.CameraViewModel
import com.example.lumora.model.AiAssistantPhase
import com.example.lumora.model.AspectRatioOption
import com.example.lumora.model.CaptureMode
import com.example.lumora.model.FlashModeOption
import com.example.ui.theme.LumoraBlack
import com.example.ui.theme.LumoraObsidian
import com.example.ui.theme.LumoraRed
import com.example.ui.theme.LumoraSilver
import com.example.ui.theme.LumoraSurface
import com.example.ui.theme.LumoraWhite
import com.example.ui.theme.LumoraYellow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenEditor: (uriString: String, metadataLabel: String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasCameraPermission by viewModel.hasCameraPermission.collectAsStateWithLifecycle()
    val lensFacing by viewModel.lensFacing.collectAsStateWithLifecycle()
    val captureMode by viewModel.captureMode.collectAsStateWithLifecycle()
    val aspectRatio by viewModel.aspectRatio.collectAsStateWithLifecycle()
    val flashMode by viewModel.flashMode.collectAsStateWithLifecycle()
    val currentZoom by viewModel.currentZoom.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val guidance by viewModel.guidanceState.collectAsStateWithLifecycle()
    val isCapturing by viewModel.isCapturing.collectAsStateWithLifecycle()
    val timerRemaining by viewModel.timerRemainingSec.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingSec by viewModel.recordingDurationSec.collectAsStateWithLifecycle()
    val screenFlashActive by viewModel.screenFlashActive.collectAsStateWithLifecycle()
    val shutterFlashVisible by viewModel.shutterFlashVisible.collectAsStateWithLifecycle()
    val latestGalleryUri by viewModel.latestGalleryUri.collectAsStateWithLifecycle()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionUpdated(granted)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startVideoRecording()
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionUpdated(granted)
        if (!granted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is CameraUiEvent.OpenEditor -> onOpenEditor(event.uriString, event.metadataLabel)
                is CameraUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                CameraUiEvent.RequestAudioPermissionForVideo -> {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }

    val activePhotoQuality = if (captureMode == CaptureMode.PHOTO) settings.imageQuality else null
    val activeHdrMode = if (captureMode == CaptureMode.PHOTO) settings.hdrMode else null
    val activeLowLight = if (captureMode == CaptureMode.PHOTO) settings.lowLightEnhancement else null
    val activeVideoResolution = if (captureMode == CaptureMode.VIDEO) settings.videoResolution else null
    val activeVideoFps = if (captureMode == CaptureMode.VIDEO) settings.videoFps else null
    val activeVideoStab = if (captureMode == CaptureMode.VIDEO) settings.videoStabilisation else null

    LaunchedEffect(
        hasCameraPermission,
        lensFacing,
        captureMode,
        aspectRatio,
        activePhotoQuality,
        activeHdrMode,
        activeLowLight,
        activeVideoResolution,
        activeVideoFps,
        activeVideoStab
    ) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (hasCameraPermission) {
            viewModel.bindCameraToPreview(lifecycleOwner, pv)
        }
    }

    Scaffold(
        containerColor = LumoraBlack,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LumoraBlack)
                .padding(bottom = 0.dp)
        ) {
            if (!hasCameraPermission) {
                CameraPermissionGate(
                    onRequestPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(innerPadding)
                )
            } else {
                // Live Camera Preview Viewport
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = if (aspectRatio == AspectRatioOption.FULL) 0.dp else 74.dp,
                            bottom = if (aspectRatio == AspectRatioOption.FULL) 0.dp else 148.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val ratioMod = when (aspectRatio.ratioValue) {
                        null -> Modifier.fillMaxSize()
                        else -> Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectRatio.ratioValue!!)
                    }

                    Box(
                        modifier = ratioMod
                            .clip(
                                if (aspectRatio == AspectRatioOption.FULL) {
                                    RoundedCornerShape(0.dp)
                                } else {
                                    RoundedCornerShape(16.dp)
                                }
                            )
                            .pointerInput(capabilities.minZoomRatio, capabilities.maxZoomRatio) {
                                detectTransformGestures { _, _, zoomChange, _ ->
                                    if (abs(zoomChange - 1f) > 0.01f) {
                                        viewModel.setZoomRatio(currentZoom * zoomChange)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val pv = previewViewRef ?: return@detectTapGestures
                                    tapFocusOffset = offset
                                    viewModel.focusAtPoint(pv, offset.x, offset.y)
                                    scope.launch {
                                        delay(1100L)
                                        tapFocusOffset = null
                                    }
                                }
                            }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    previewViewRef = this
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (settings.gridLines) {
                            RuleOfThirdsGridOverlay()
                        }

                        if (settings.levelIndicator) {
                            LevelIndicatorOverlay(
                                rollDegrees = guidance.rollDegrees,
                                isLevel = guidance.isLevel
                            )
                        }

                        if (settings.realTimeSubjectTracking || guidance.phase != AiAssistantPhase.IDLE) {
                            AiTargetingOverlay(guidance = guidance)
                        }

                        tapFocusOffset?.let { pos ->
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (pos.x - 28.dp.toPx()).roundToInt(),
                                            (pos.y - 28.dp.toPx()).roundToInt()
                                        )
                                    }
                                    .size(56.dp)
                                    .border(1.5.dp, LumoraYellow, CircleShape)
                            )
                        }

                        AiGuidanceHudPill(
                            guidance = guidance,
                            showInstructionText = settings.aiInstructionText,
                            onApplySuggestedZoom = { z -> viewModel.setZoomRatio(z) },
                            onOpenAiSettings = onOpenSettings,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                        )
                    }
                }

                // Top Camera Controls Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val flashSupported = capabilities.hasFlash || lensFacing == CameraSelector.LENS_FACING_FRONT
                        IconButton(
                            onClick = { viewModel.cycleFlashMode() },
                            enabled = flashSupported,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("flash_button")
                        ) {
                            val flashIcon = when (flashMode) {
                                FlashModeOption.AUTO -> Icons.Default.FlashAuto
                                FlashModeOption.ON -> Icons.Default.FlashOn
                                FlashModeOption.OFF -> Icons.Default.FlashOff
                            }
                            Icon(
                                imageVector = flashIcon,
                                contentDescription = "Flash mode ${flashMode.label}",
                                tint = when {
                                    !flashSupported -> Color.White.copy(alpha = 0.35f)
                                    flashMode == FlashModeOption.ON -> LumoraYellow
                                    else -> LumoraWhite
                                }
                            )
                        }

                        Surface(
                            color = Color(0x8814161A),
                            shape = CircleShape,
                            border = BorderStroke(0.75.dp, Color(0x2EFFFFFF)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.cycleAspectRatio() }
                                .testTag("aspect_ratio_button")
                        ) {
                            Text(
                                text = aspectRatio.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = LumoraWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        if (settings.timerSeconds > 0) {
                            Surface(
                                color = Color(0x33FACC15),
                                shape = CircleShape,
                                border = BorderStroke(0.75.dp, LumoraYellow)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = "Timer",
                                        tint = LumoraYellow,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${settings.timerSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LumoraYellow
                                    )
                                }
                            }
                        }
                    }

                    if (isRecording) {
                        Surface(
                            color = LumoraRed,
                            shape = CircleShape
                        ) {
                            val mins = recordingSec / 60
                            val secs = recordingSec % 60
                            Text(
                                text = String.format(Locale.US, "REC %02d:%02d", mins, secs),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = LumoraWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("camera_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Camera Settings",
                            tint = LumoraWhite
                        )
                    }
                }

                // Bottom Camera Control Deck
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color(0xCC000000))
                        .navigationBarsPadding()
                        .padding(top = 10.dp, bottom = 14.dp)
                ) {
                    // Hardware-Probed Zoom Pills
                    ZoomPresetsRow(
                        presets = capabilities.supportedZoomPresets,
                        currentZoom = currentZoom,
                        onSelectZoom = { viewModel.setZoomRatio(it) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode Switcher (Photo / Video)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CaptureMode.entries.forEach { mode ->
                            val selected = captureMode == mode
                            Text(
                                text = mode.name,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = 1.1.sp
                                ),
                                color = if (selected) LumoraYellow else LumoraSilver,
                                modifier = Modifier
                                    .clickable(enabled = !isRecording) { viewModel.setCaptureMode(mode) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Primary Capture Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    ) {
                        // Gallery Thumbnail Preview Button
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(LumoraSurface)
                                .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(12.dp))
                                .clickable { onOpenGallery() }
                                .testTag("gallery_preview_button")
                        ) {
                            if (latestGalleryUri != null) {
                                AsyncImage(
                                    model = latestGalleryUri,
                                    contentDescription = "Open Gallery",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Open Gallery",
                                    tint = LumoraWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Shutter / Video Button
                        ShutterButton(
                            captureMode = captureMode,
                            isRecording = isRecording,
                            isBusy = isCapturing,
                            onClick = {
                                viewModel.onShutterPressed(
                                    needsAudioPermissionCallback = {
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) != PackageManager.PERMISSION_GRANTED
                                    }
                                )
                            }
                        )

                        // AI Capture Assistant + Flip Camera
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AiCaptureTriggerButton(
                                phase = guidance.phase,
                                enabled = captureMode == CaptureMode.PHOTO,
                                onClick = { viewModel.triggerAiCaptureAssistant() }
                            )

                            IconButton(
                                onClick = { viewModel.toggleLensFacing() },
                                enabled = !isRecording,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(LumoraSurface)
                                    .testTag("flip_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Switch Camera",
                                    tint = LumoraWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Timer Countdown Overlay
            AnimatedVisibility(
                visible = timerRemaining > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$timerRemaining",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = LumoraYellow
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = Color(0x99000000),
                        shape = CircleShape,
                        modifier = Modifier.clickable { viewModel.cancelTimer() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel timer",
                                tint = LumoraWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", style = MaterialTheme.typography.labelLarge, color = LumoraWhite)
                        }
                    }
                }
            }

            // Front Screen Flash & Shutter Blink Overlays
            if (screenFlashActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.92f))
                )
            }
            if (shutterFlashVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                )
            }

            // First-Launch-Only Developer Credit Pop-Up
            DeveloperCreditOverlay(
                visible = !settings.hasSeenDeveloperCredit,
                onContinue = { viewModel.markDeveloperCreditSeen() }
            )
        }
    }
}

@Composable
private fun ZoomPresetsRow(
    presets: List<Float>,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit
) {
    Surface(
        color = Color(0x9914161A),
        shape = CircleShape,
        border = BorderStroke(0.75.dp, Color(0x22FFFFFF))
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = abs(currentZoom - preset) < 0.25f ||
                    (presets.minByOrNull { abs(it - currentZoom) } == preset && abs(currentZoom - preset) < 0.45f)
                val label = if (preset == preset.toInt().toFloat()) {
                    "${preset.toInt()}x"
                } else {
                    String.format(Locale.US, "%.1fx", preset)
                }
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) LumoraYellow else Color.Transparent,
                    label = "zoomBg"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable { onSelectZoom(preset) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("zoom_preset_$label")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) LumoraBlack else LumoraWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun ShutterButton(
    captureMode: CaptureMode,
    isRecording: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isBusy) 0.90f else 1f,
        animationSpec = spring(),
        label = "shutterScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .scale(scale)
            .clip(CircleShape)
            .border(3.dp, LumoraWhite, CircleShape)
            .clickable(enabled = !isBusy) { onClick() }
            .padding(6.dp)
            .testTag("shutter_button")
    ) {
        when {
            isBusy -> CircularProgressIndicator(
                color = LumoraYellow,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(30.dp)
            )
            captureMode == CaptureMode.VIDEO -> Box(
                modifier = Modifier
                    .size(if (isRecording) 26.dp else 54.dp)
                    .clip(if (isRecording) RoundedCornerShape(6.dp) else CircleShape)
                    .background(LumoraRed)
            )
            else -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(LumoraWhite)
            )
        }
    }
}

@Composable
private fun AiCaptureTriggerButton(
    phase: AiAssistantPhase,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val isActive = phase != AiAssistantPhase.IDLE
    val pulseTransition = rememberInfiniteTransition(label = "aiPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isActive) 1.09f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aiBtnScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(if (isActive) LumoraYellow else Color(0x26FACC15))
            .border(1.2.dp, LumoraYellow, CircleShape)
            .clickable(enabled = enabled) { onClick() }
            .testTag("ai_capture_button")
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = "AI Capture Assistant",
            tint = if (isActive) LumoraBlack else LumoraYellow,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun CameraPermissionGate(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp)
    ) {
        Surface(
            color = Color(0x1FFACC15),
            shape = CircleShape,
            border = BorderStroke(1.dp, LumoraYellow)
        ) {
            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = "Camera Icon",
                tint = LumoraYellow,
                modifier = Modifier
                    .padding(20.dp)
                    .size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.camera_permission_title),
            style = MaterialTheme.typography.headlineSmall,
            color = LumoraWhite,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.camera_permission_rationale),
            style = MaterialTheme.typography.bodyMedium,
            color = LumoraSilver,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = LumoraYellow,
                contentColor = LumoraBlack
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("grant_camera_permission_button")
        ) {
            Text(
                text = stringResource(R.string.grant_camera_permission),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            color = LumoraObsidian,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0x30FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable { onOpenSettings() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("Open Settings", style = MaterialTheme.typography.labelLarge, color = LumoraWhite)
            }
        }
    }
}
