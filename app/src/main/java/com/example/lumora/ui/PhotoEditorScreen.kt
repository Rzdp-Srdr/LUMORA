package com.example.lumora.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lumora.editor.AdjustParam
import com.example.lumora.editor.EditorTab
import com.example.lumora.editor.EditorViewModel
import com.example.lumora.editor.EffectParam
import com.example.lumora.editor.FrameStyle
import com.example.lumora.editor.LookPreset
import com.example.lumora.model.WatermarkStyle
import com.example.ui.theme.LumoraBlack
import com.example.ui.theme.LumoraDivider
import com.example.ui.theme.LumoraObsidian
import com.example.ui.theme.LumoraRed
import com.example.ui.theme.LumoraSilver
import com.example.ui.theme.LumoraSurface
import com.example.ui.theme.LumoraSurfaceElevated
import com.example.ui.theme.LumoraWhite
import com.example.ui.theme.LumoraYellow
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PhotoEditorScreen(
    viewModel: EditorViewModel,
    uriString: String,
    metadataLabel: String,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: () -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(uriString) {
        viewModel.loadImage(uriString, metadataLabel)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = LumoraBlack,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LumoraObsidian)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = LumoraWhite
                        )
                    }
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("editor_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            tint = if (state.canUndo) LumoraWhite else LumoraSilver.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("editor_redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo",
                            tint = if (state.canRedo) LumoraWhite else LumoraSilver.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.applySmartAutoEnhance() },
                        modifier = Modifier.testTag("editor_auto_enhance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = "Auto enhance",
                            tint = LumoraYellow
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete photo",
                            tint = LumoraRed
                        )
                    }

                    Button(
                        onClick = { viewModel.saveEditedPhoto(onSaved) },
                        enabled = !state.isSaving && state.originalBitmap != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LumoraYellow,
                            contentColor = LumoraBlack
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("editor_save_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                color = LumoraBlack,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text("Save", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Live Image Preview Canvas with Hold-to-Compare Original
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(12.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                viewModel.setComparingOriginal(true)
                                tryAwaitRelease()
                                viewModel.setComparingOriginal(false)
                            }
                        )
                    }
            ) {
                val displayBitmap = if (state.isComparingOriginal) state.originalBitmap else state.previewBitmap
                if (state.isLoading) {
                    CircularProgressIndicator(color = LumoraYellow)
                } else if (displayBitmap != null) {
                    Image(
                        bitmap = displayBitmap.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                // Original Comparison Pill
                Surface(
                    color = if (state.isComparingOriginal) LumoraYellow else Color(0x99111317),
                    shape = CircleShape,
                    border = BorderStroke(0.75.dp, Color(0x33FFFFFF)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clickable { viewModel.setComparingOriginal(!state.isComparingOriginal) }
                        .testTag("editor_compare_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Compare,
                            contentDescription = "Compare original",
                            tint = if (state.isComparingOriginal) LumoraBlack else LumoraWhite,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (state.isComparingOriginal) "ORIGINAL" else "Compare",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (state.isComparingOriginal) LumoraBlack else LumoraWhite
                        )
                    }
                }
            }

            // Editor Tool Deck
            Surface(
                color = LumoraObsidian,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                border = BorderStroke(0.75.dp, LumoraDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(top = 12.dp, bottom = 14.dp)) {
                    when (state.activeTab) {
                        EditorTab.LOOKS -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                LookPreset.entries.forEach { preset ->
                                    val selected = state.params.lookPreset == preset
                                    Surface(
                                        color = if (selected) LumoraYellow else LumoraSurface,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) LumoraYellow else LumoraDivider
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { viewModel.selectLookPreset(preset) }
                                            .testTag("look_${preset.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) LumoraBlack else LumoraWhite,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        EditorTab.ADJUST -> {
                            val activeParam = state.selectedAdjustParam
                            val value = state.params.getAdjustValue(activeParam)
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = activeParam.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LumoraWhite
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%+.0f", value * 100f),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LumoraYellow
                                    )
                                }
                                Slider(
                                    value = value,
                                    onValueChange = { viewModel.updateAdjustValue(activeParam, it, commitToHistory = false) },
                                    onValueChangeFinished = {
                                        viewModel.updateAdjustValue(activeParam, state.params.getAdjustValue(activeParam), commitToHistory = true)
                                    },
                                    valueRange = activeParam.min..activeParam.max,
                                    colors = SliderDefaults.colors(
                                        thumbColor = LumoraYellow,
                                        activeTrackColor = LumoraYellow,
                                        inactiveTrackColor = LumoraSurfaceElevated
                                    )
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    AdjustParam.entries.forEach { param ->
                                        val selected = param == activeParam
                                        val isModified = kotlin.math.abs(state.params.getAdjustValue(param)) > 0.02f
                                        Surface(
                                            color = if (selected) LumoraYellow else LumoraSurface,
                                            shape = CircleShape,
                                            border = BorderStroke(
                                                0.75.dp,
                                                when {
                                                    selected -> LumoraYellow
                                                    isModified -> LumoraYellow.copy(alpha = 0.5f)
                                                    else -> LumoraDivider
                                                }
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { viewModel.selectAdjustParam(param) }
                                        ) {
                                            Text(
                                                text = param.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) LumoraBlack else LumoraWhite,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        EditorTab.EFFECTS -> {
                            val activeEffect = state.selectedEffectParam
                            val value = state.params.getEffectValue(activeEffect)
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = activeEffect.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LumoraWhite
                                    )
                                    Text(
                                        text = "${(value * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LumoraYellow
                                    )
                                }
                                Slider(
                                    value = value,
                                    onValueChange = { viewModel.updateEffectValue(activeEffect, it, commitToHistory = false) },
                                    onValueChangeFinished = {
                                        viewModel.updateEffectValue(activeEffect, state.params.getEffectValue(activeEffect), commitToHistory = true)
                                    },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = LumoraYellow,
                                        activeTrackColor = LumoraYellow,
                                        inactiveTrackColor = LumoraSurfaceElevated
                                    )
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    EffectParam.entries.forEach { effect ->
                                        val selected = effect == activeEffect
                                        Surface(
                                            color = if (selected) LumoraYellow else LumoraSurface,
                                            shape = CircleShape,
                                            border = BorderStroke(0.75.dp, if (selected) LumoraYellow else LumoraDivider),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { viewModel.selectEffectParam(effect) }
                                        ) {
                                            Text(
                                                text = effect.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) LumoraBlack else LumoraWhite,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        EditorTab.FRAMES -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text("Border Frame", style = MaterialTheme.typography.labelMedium, color = LumoraSilver)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    FrameStyle.entries.forEach { frame ->
                                        val selected = state.params.frameStyle == frame
                                        Surface(
                                            color = if (selected) LumoraYellow else LumoraSurface,
                                            shape = CircleShape,
                                            border = BorderStroke(0.75.dp, if (selected) LumoraYellow else LumoraDivider),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { viewModel.selectFrameStyle(frame) }
                                        ) {
                                            Text(
                                                text = frame.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) LumoraBlack else LumoraWhite,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }

                                Text("Watermark (Optional)", style = MaterialTheme.typography.labelMedium, color = LumoraSilver)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    WatermarkStyle.entries.forEach { wm ->
                                        val selected = state.params.watermarkStyle == wm
                                        Surface(
                                            color = if (selected) LumoraYellow else LumoraSurface,
                                            shape = CircleShape,
                                            border = BorderStroke(0.75.dp, if (selected) LumoraYellow else LumoraDivider),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { viewModel.selectWatermarkStyle(wm) }
                                        ) {
                                            Text(
                                                text = wm.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) LumoraBlack else LumoraWhite,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Bottom Editor Tabs + Reset
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        EditorTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            Surface(
                                color = if (selected) Color(0x26FACC15) else Color.Transparent,
                                shape = CircleShape,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { viewModel.setActiveTab(tab) }
                                    .testTag("editor_tab_${tab.name.lowercase()}")
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) LumoraYellow else LumoraSilver,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.resetAll() },
                            modifier = Modifier.testTag("editor_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "Reset edits",
                                tint = LumoraSilver
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = LumoraSurfaceElevated,
            titleContentColor = LumoraWhite,
            textContentColor = LumoraSilver,
            title = { Text("Delete Photo?") },
            text = { Text("This removes the photograph from your device gallery.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deletePhoto(onDeleted)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumoraRed, contentColor = LumoraWhite)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = LumoraSilver)
                }
            }
        )
    }
}
