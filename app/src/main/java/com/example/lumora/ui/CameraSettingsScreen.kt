package com.example.lumora.ui

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lumora.camera.CameraViewModel
import com.example.lumora.data.GoogleAccountHelper
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.HdrOption
import com.example.lumora.model.ImageQualityOption
import com.example.lumora.model.VideoResolutionOption
import com.example.ui.theme.LumoraBlack
import com.example.ui.theme.LumoraDivider
import com.example.ui.theme.LumoraGreen
import com.example.ui.theme.LumoraObsidian
import com.example.ui.theme.LumoraSilver
import com.example.ui.theme.LumoraSurface
import com.example.ui.theme.LumoraSurfaceElevated
import com.example.ui.theme.LumoraWhite
import com.example.ui.theme.LumoraYellow
import kotlinx.coroutines.launch

@Composable
fun CameraSettingsScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val hasGeminiKey by viewModel.activeAccountHasGeminiKey.collectAsStateWithLifecycle()

    var showGoogleAccountModal by remember { mutableStateOf(false) }
    var showApiKeyModal by remember { mutableStateOf(false) }
    var activeKeyInput by remember { mutableStateOf("") }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!email.isNullOrBlank()) {
                scope.launch {
                    viewModel.settingsRepository.setActiveGoogleAccount(email, email.substringBefore("@"))
                    val existingKey = viewModel.settingsRepository.getGeminiKeyForAccount(email)
                    if (existingKey.isNullOrBlank()) {
                        activeKeyInput = ""
                        showApiKeyModal = true
                    }
                }
            }
        }
    }

    fun update(transform: (CameraSettings) -> CameraSettings) {
        scope.launch { viewModel.settingsRepository.updateSettings(transform) }
    }

    Scaffold(
        containerColor = LumoraBlack,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LumoraObsidian)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to camera",
                        tint = LumoraWhite
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = LumoraWhite
                )
            }
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // 0. Google Account & Own Gemini Integration
                item {
                    SettingsSectionCard(title = "Google Account & Own Gemini") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Google account",
                                tint = if (settings.activeGoogleEmail != null) LumoraYellow else LumoraSilver,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.activeGoogleEmail ?: "No Google account selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LumoraWhite
                                )
                                Text(
                                    text = when {
                                        settings.activeGoogleEmail == null ->
                                            "Sign in with a Google account to use its own Gemini API key"
                                        hasGeminiKey ->
                                            "Personal Gemini key linked (encrypted on device)"
                                        else ->
                                            "Account selected — link this account's Gemini API key"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (hasGeminiKey) LumoraGreen else LumoraSilver
                                )
                            }
                            if (settings.activeGoogleEmail != null) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            viewModel.settingsRepository.setActiveGoogleAccount(null, null)
                                        }
                                    },
                                    modifier = Modifier.testTag("google_signout_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Logout,
                                        contentDescription = "Sign out Google account",
                                        tint = LumoraSilver
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Button(
                                onClick = { showGoogleAccountModal = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LumoraWhite,
                                    contentColor = LumoraBlack
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("google_signin_button")
                            ) {
                                Text(
                                    text = if (settings.activeGoogleEmail == null) "Login with Google" else "Switch Account",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (settings.activeGoogleEmail != null) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            activeKeyInput = viewModel.settingsRepository
                                                .getGeminiKeyForAccount(settings.activeGoogleEmail)
                                                .orEmpty()
                                            showApiKeyModal = true
                                        }
                                    },
                                    border = BorderStroke(1.dp, LumoraYellow),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("manage_gemini_key_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        tint = LumoraYellow,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (hasGeminiKey) "Update Key" else "Link Gemini Key",
                                        color = LumoraYellow,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        SettingsDivider()

                        SettingsToggleRow(
                            title = "Cloud Gemini Scene Analysis",
                            subtitle = "Use selected Google account's Gemini API for deep scene coaching (off = on-device only)",
                            checked = settings.cloudGeminiEnabled,
                            onCheckedChange = { enabled -> update { it.copy(cloudGeminiEnabled = enabled) } },
                            tag = "toggle_cloud_gemini"
                        )
                    }
                }

                // 1. Camera Controls
                item {
                    SettingsSectionCard(title = "Camera Controls") {
                        SettingsToggleRow(
                            title = "Shutter Sound",
                            subtitle = "Play camera shutter & recording tones",
                            checked = settings.shutterSound,
                            onCheckedChange = { v -> update { it.copy(shutterSound = v) } },
                            tag = "toggle_shutter_sound"
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Grid Lines",
                            subtitle = "Rule of thirds composition guides",
                            checked = settings.gridLines,
                            onCheckedChange = { v -> update { it.copy(gridLines = v) } },
                            tag = "toggle_grid_lines"
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Level Indicator",
                            subtitle = "Live gyroscope horizon guide",
                            checked = settings.levelIndicator,
                            onCheckedChange = { v -> update { it.copy(levelIndicator = v) } },
                            tag = "toggle_level_indicator"
                        )
                        SettingsDivider()
                        SettingsChipsRow(
                            title = "Camera Timer",
                            options = listOf(0 to "Off", 3 to "3s", 5 to "5s", 10 to "10s"),
                            selected = settings.timerSeconds,
                            onSelect = { sec -> update { it.copy(timerSeconds = sec) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Mirror Front Camera",
                            subtitle = "Flip selfie photos horizontally as previewed",
                            checked = settings.mirrorFrontCamera,
                            onCheckedChange = { v -> update { it.copy(mirrorFrontCamera = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Save Original Photos",
                            subtitle = "Also keep unenhanced raw copy in gallery",
                            checked = settings.saveOriginalPhotos,
                            onCheckedChange = { v -> update { it.copy(saveOriginalPhotos = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Quick Capture",
                            subtitle = "Save immediately without opening editor after shot",
                            checked = settings.quickCapture,
                            onCheckedChange = { v -> update { it.copy(quickCapture = v) } }
                        )
                    }
                }

                // 2. Photo Quality
                item {
                    SettingsSectionCard(title = "Photo Quality") {
                        SettingsChipsRow(
                            title = "Image Quality",
                            options = ImageQualityOption.entries.map { it to it.label },
                            selected = settings.imageQuality,
                            onSelect = { q -> update { it.copy(imageQuality = q) } }
                        )
                        SettingsDivider()
                        SettingsChipsRow(
                            title = if (capabilities.isHdrSupported) "HDR" else "HDR (Unavailable on this lens)",
                            options = HdrOption.entries.map { it to it.label },
                            selected = settings.hdrMode,
                            enabled = capabilities.isHdrSupported,
                            onSelect = { h -> update { it.copy(hdrMode = h) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Auto Enhancement",
                            subtitle = "Applies natural atmosphere-based tone & color balance automatically on capture",
                            checked = settings.autoEnhancement,
                            onCheckedChange = { v -> update { it.copy(autoEnhancement = v) } },
                            tag = "toggle_auto_enhancement"
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "AI Scene Detection",
                            subtitle = "Identify portraits, architecture, murals, and landscapes",
                            checked = settings.aiSceneDetection,
                            onCheckedChange = { v -> update { it.copy(aiSceneDetection = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "AI Composition Guidance",
                            subtitle = "Live framing, distance, and zoom suggestions",
                            checked = settings.aiCompositionGuidance,
                            onCheckedChange = { v -> update { it.copy(aiCompositionGuidance = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Automatic White Balance",
                            subtitle = "Neutralize harsh color casts during auto-enhancement",
                            checked = settings.autoWhiteBalance,
                            onCheckedChange = { v -> update { it.copy(autoWhiteBalance = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Low-Light Enhancement",
                            subtitle = if (capabilities.isNightExtensionSupported) {
                                "Hardware Night extension supported"
                            } else {
                                "Software shadow & brightness optimization in dim scenes"
                            },
                            checked = settings.lowLightEnhancement,
                            onCheckedChange = { v -> update { it.copy(lowLightEnhancement = v) } }
                        )
                    }
                }

                // 3. Video Settings
                item {
                    SettingsSectionCard(title = "Video Settings") {
                        SettingsChipsRow(
                            title = "Video Resolution",
                            options = VideoResolutionOption.entries.map { it to it.label },
                            selected = settings.videoResolution,
                            enabledPredicate = { it in capabilities.supportedVideoResolutions },
                            onSelect = { res -> update { it.copy(videoResolution = res) } }
                        )
                        SettingsDivider()
                        SettingsChipsRow(
                            title = "Frame Rate",
                            options = listOf(24 to "24 FPS", 30 to "30 FPS", 60 to "60 FPS"),
                            selected = settings.videoFps,
                            enabledPredicate = { it in capabilities.supportedFps },
                            onSelect = { fps -> update { it.copy(videoFps = fps) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Video Stabilisation",
                            subtitle = if (capabilities.isVideoStabilisationSupported) {
                                "Smooth handheld video recording"
                            } else {
                                "Unavailable on this device camera"
                            },
                            checked = settings.videoStabilisation && capabilities.isVideoStabilisationSupported,
                            enabled = capabilities.isVideoStabilisationSupported,
                            onCheckedChange = { v -> update { it.copy(videoStabilisation = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Recording Sound",
                            subtitle = "Capture microphone audio during video",
                            checked = settings.recordingSound,
                            onCheckedChange = { v -> update { it.copy(recordingSound = v) } }
                        )
                    }
                }

                // 4. AI Assistant Settings
                item {
                    SettingsSectionCard(title = "AI Assistant Settings") {
                        SettingsToggleRow(
                            title = "AI Voice Guidance",
                            subtitle = "Speak concise framing instructions aloud",
                            checked = settings.aiVoiceGuidance,
                            onCheckedChange = { v -> update { it.copy(aiVoiceGuidance = v) } },
                            tag = "toggle_ai_voice"
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "AI Instruction Text",
                            subtitle = "Show floating coaching instructions over viewfinder",
                            checked = settings.aiInstructionText,
                            onCheckedChange = { v -> update { it.copy(aiInstructionText = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Real-Time Subject Tracking",
                            subtitle = "Draw yellow targeting rectangle on primary subject",
                            checked = settings.realTimeSubjectTracking,
                            onCheckedChange = { v -> update { it.copy(realTimeSubjectTracking = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Automatic Scene Recognition",
                            subtitle = "Refresh Gemini scene insight when scene settles",
                            checked = settings.autoSceneRecognition,
                            onCheckedChange = { v -> update { it.copy(autoSceneRecognition = v) } }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "AI Auto-Capture When Steady",
                            subtitle = "Optional: automatically trigger shutter once AI framing & steadiness lock (manual shutter always works)",
                            checked = settings.aiAutoCaptureWhenSteady,
                            onCheckedChange = { v -> update { it.copy(aiAutoCaptureWhenSteady = v) } },
                            tag = "toggle_ai_auto_shutter"
                        )
                    }
                }

                // 5. Optional Watermark
                item {
                    SettingsSectionCard(title = "Watermark (Optional)") {
                        SettingsToggleRow(
                            title = "Auto-Watermark on Capture",
                            subtitle = "Off by default — stamp LUMORA EXIF bar onto new captures",
                            checked = settings.autoWatermarkOnCapture,
                            onCheckedChange = { v -> update { it.copy(autoWatermarkOnCapture = v) } },
                            tag = "toggle_auto_watermark"
                        )
                        SettingsDivider()
                        var sigDraft by remember(settings.watermarkSignature) {
                            mutableStateOf(settings.watermarkSignature)
                        }
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = "Watermark Signature",
                                style = MaterialTheme.typography.titleSmall,
                                color = LumoraWhite
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = sigDraft,
                                onValueChange = { next ->
                                    sigDraft = next
                                    update { it.copy(watermarkSignature = next.take(36)) }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = LumoraYellow,
                                    unfocusedBorderColor = LumoraDivider,
                                    focusedTextColor = LumoraWhite,
                                    unfocusedTextColor = LumoraWhite
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGoogleAccountModal) {
        GoogleAccountLoginDialog(
            savedAccounts = savedAccounts,
            activeEmail = settings.activeGoogleEmail,
            onPickDeviceAccount = {
                showGoogleAccountModal = false
                runCatching {
                    accountPickerLauncher.launch(GoogleAccountHelper.createChooseGoogleAccountIntent(context))
                }
            },
            onSelectOrAddEmail = { email ->
                showGoogleAccountModal = false
                scope.launch {
                    viewModel.settingsRepository.setActiveGoogleAccount(email, email.substringBefore("@"))
                    val existingKey = viewModel.settingsRepository.getGeminiKeyForAccount(email)
                    if (existingKey.isNullOrBlank()) {
                        activeKeyInput = ""
                        showApiKeyModal = true
                    }
                }
            },
            onDismiss = { showGoogleAccountModal = false }
        )
    }

    if (showApiKeyModal && settings.activeGoogleEmail != null) {
        val currentEmail = settings.activeGoogleEmail!!
        var showPlain by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showApiKeyModal = false },
            containerColor = LumoraSurfaceElevated,
            titleContentColor = LumoraWhite,
            textContentColor = LumoraSilver,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = LumoraYellow,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Account Gemini Key", style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the Gemini API key belonging to $currentEmail. Stored encrypted on this device and never shared across accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumoraSilver
                    )
                    OutlinedTextField(
                        value = activeKeyInput,
                        onValueChange = { activeKeyInput = it },
                        placeholder = { Text("AIza...") },
                        singleLine = true,
                        visualTransformation = if (showPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPlain = !showPlain }) {
                                Icon(
                                    imageVector = if (showPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle visibility",
                                    tint = LumoraSilver
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LumoraYellow,
                            unfocusedBorderColor = LumoraDivider,
                            focusedTextColor = LumoraWhite,
                            unfocusedTextColor = LumoraWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_key_input")
                    )
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = null,
                            tint = LumoraYellow,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Get key from Google AI Studio", color = LumoraYellow)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.settingsRepository.saveGeminiKeyForAccount(currentEmail, activeKeyInput)
                            showApiKeyModal = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumoraYellow, contentColor = LumoraBlack),
                    modifier = Modifier.testTag("save_gemini_key_button")
                ) {
                    Text("Save Key", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyModal = false }) {
                    Text("Cancel", color = LumoraSilver)
                }
            }
        )
    }
}

@Composable
private fun GoogleAccountLoginDialog(
    savedAccounts: List<String>,
    activeEmail: String?,
    onPickDeviceAccount: () -> Unit,
    onSelectOrAddEmail: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var manualEmail by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LumoraSurfaceElevated,
        titleContentColor = LumoraWhite,
        textContentColor = LumoraSilver,
        title = { Text("Sign in with Google", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Each Google account uses its own personal Gemini API key and quota.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumoraSilver
                )
                Button(
                    onClick = onPickDeviceAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = LumoraWhite, contentColor = LumoraBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose Device Google Account", fontWeight = FontWeight.SemiBold)
                }

                if (savedAccounts.isNotEmpty()) {
                    Text(
                        text = "Saved Accounts",
                        style = MaterialTheme.typography.labelLarge,
                        color = LumoraSilver
                    )
                    savedAccounts.forEach { email ->
                        Surface(
                            color = if (email == activeEmail) Color(0x26FACC15) else LumoraSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (email == activeEmail) LumoraYellow else LumoraDivider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectOrAddEmail(email) }
                        ) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LumoraWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = manualEmail,
                    onValueChange = { manualEmail = it },
                    label = { Text("Or enter Google email") },
                    placeholder = { Text("name@gmail.com") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LumoraYellow,
                        unfocusedBorderColor = LumoraDivider,
                        focusedTextColor = LumoraWhite,
                        unfocusedTextColor = LumoraWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectOrAddEmail(manualEmail.trim()) },
                enabled = GoogleAccountHelper.isValidGoogleEmail(manualEmail),
                colors = ButtonDefaults.buttonColors(containerColor = LumoraYellow, contentColor = LumoraBlack)
            ) {
                Text("Use Account", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = LumoraSilver)
            }
        }
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = LumoraYellow,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        Surface(
            color = LumoraSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(0.75.dp, LumoraDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = LumoraDivider,
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    tag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LumoraWhite
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (!enabled) "UNAVAILABLE" else if (checked) "ON" else "OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        !enabled -> LumoraSilver
                        checked -> LumoraYellow
                        else -> LumoraSilver
                    }
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = LumoraSilver
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LumoraBlack,
                checkedTrackColor = LumoraYellow,
                uncheckedThumbColor = LumoraSilver,
                uncheckedTrackColor = LumoraSurfaceElevated
            ),
            modifier = if (tag != null) Modifier.testTag(tag) else Modifier
        )
    }
}

@Composable
private fun <T> SettingsChipsRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean = true,
    enabledPredicate: (T) -> Boolean = { true },
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = LumoraWhite
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            options.forEach { (value, label) ->
                val isItemEnabled = enabled && enabledPredicate(value)
                val isSelected = value == selected
                Surface(
                    color = if (isSelected) LumoraYellow else LumoraSurfaceElevated,
                    shape = CircleShape,
                    border = BorderStroke(
                        0.75.dp,
                        if (isSelected) LumoraYellow else LumoraDivider
                    ),
                    modifier = Modifier
                        .alpha(if (isItemEnabled) 1f else 0.4f)
                        .clip(CircleShape)
                        .clickable(enabled = isItemEnabled) { onSelect(value) }
                ) {
                    Text(
                        text = if (isItemEnabled) label else "$label (N/A)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) LumoraBlack else LumoraWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
