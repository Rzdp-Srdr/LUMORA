package com.example.lumora.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lumora.data.SettingsRepository
import com.example.lumora.gallery.MediaStoreRepository
import com.example.lumora.model.CameraSettings
import com.example.lumora.model.SceneAtmosphere
import com.example.lumora.model.SceneCategory
import com.example.lumora.model.WatermarkStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorUiState(
    val sourceUri: String = "",
    val metadataLabel: String = "",
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val params: EditParameters = EditParameters(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isComparingOriginal: Boolean = false,
    val activeTab: EditorTab = EditorTab.LOOKS,
    val selectedAdjustParam: AdjustParam = AdjustParam.BRIGHTNESS,
    val selectedEffectParam: EffectParam = EffectParam.VIGNETTE,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val statusMessage: String? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val mediaStoreRepository = MediaStoreRepository(application)

    val settings: StateFlow<CameraSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CameraSettings())

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<EditParameters>()
    private val redoStack = ArrayDeque<EditParameters>()
    private var renderJob: Job? = null

    fun loadImage(uriString: String, metadataLabel: String) {
        if (_uiState.value.sourceUri == uriString && _uiState.value.originalBitmap != null) return
        _uiState.value = EditorUiState(
            sourceUri = uriString,
            metadataLabel = metadataLabel,
            isLoading = true
        )
        undoStack.clear()
        redoStack.clear()

        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                PhotoProcessor.decodeOrientedBitmapFromUri(
                    context = getApplication(),
                    uri = Uri.parse(uriString),
                    maxDimension = 1280
                )
            }
            _uiState.value = _uiState.value.copy(
                originalBitmap = loaded,
                previewBitmap = loaded,
                isLoading = false,
                statusMessage = if (loaded == null) "Unable to open photo" else null
            )
        }
    }

    fun setActiveTab(tab: EditorTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    fun selectAdjustParam(param: AdjustParam) {
        _uiState.value = _uiState.value.copy(selectedAdjustParam = param)
    }

    fun selectEffectParam(param: EffectParam) {
        _uiState.value = _uiState.value.copy(selectedEffectParam = param)
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.value = _uiState.value.copy(isComparingOriginal = comparing)
    }

    fun selectLookPreset(preset: LookPreset) {
        applyNewParams(_uiState.value.params.copy(lookPreset = preset), pushHistory = true)
    }

    fun updateAdjustValue(param: AdjustParam, value: Float, commitToHistory: Boolean) {
        applyNewParams(_uiState.value.params.withAdjustValue(param, value), pushHistory = commitToHistory)
    }

    fun updateEffectValue(param: EffectParam, value: Float, commitToHistory: Boolean) {
        applyNewParams(_uiState.value.params.withEffectValue(param, value), pushHistory = commitToHistory)
    }

    fun selectFrameStyle(style: FrameStyle) {
        applyNewParams(_uiState.value.params.copy(frameStyle = style), pushHistory = true)
    }

    fun selectWatermarkStyle(style: WatermarkStyle) {
        applyNewParams(_uiState.value.params.copy(watermarkStyle = style), pushHistory = true)
    }

    fun applySmartAutoEnhance() {
        val orig = _uiState.value.originalBitmap ?: return
        val autoParams = PhotoProcessor.computeAtmosphereEnhancement(
            bitmap = orig,
            sceneCategory = SceneCategory.GENERAL,
            atmosphere = SceneAtmosphere.NATURAL,
            autoWhiteBalance = settings.value.autoWhiteBalance
        ).copy(
            frameStyle = _uiState.value.params.frameStyle,
            watermarkStyle = _uiState.value.params.watermarkStyle
        )
        applyNewParams(autoParams, pushHistory = true)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(_uiState.value.params)
        updateParamsAndRender(previous)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.params)
        updateParamsAndRender(next)
    }

    fun resetAll() {
        applyNewParams(EditParameters(), pushHistory = true)
    }

    private fun applyNewParams(newParams: EditParameters, pushHistory: Boolean) {
        val current = _uiState.value.params
        if (newParams == current) return
        if (pushHistory) {
            undoStack.addLast(current)
            if (undoStack.size > 30) undoStack.removeFirst()
            redoStack.clear()
        }
        updateParamsAndRender(newParams)
    }

    private fun updateParamsAndRender(newParams: EditParameters) {
        _uiState.value = _uiState.value.copy(
            params = newParams,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        val source = _uiState.value.originalBitmap ?: return
        val sig = settings.value.watermarkSignature
        val meta = _uiState.value.metadataLabel

        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(18L)
            val rendered = withContext(Dispatchers.Default) {
                if (newParams.isDefault()) {
                    source
                } else {
                    PhotoProcessor.renderEditedBitmap(
                        source = source,
                        params = newParams,
                        watermarkSignature = sig,
                        metadataLabel = meta
                    )
                }
            }
            _uiState.value = _uiState.value.copy(previewBitmap = rendered)
        }
    }

    fun saveEditedPhoto(onSaved: (String) -> Unit) {
        val uriString = _uiState.value.sourceUri
        if (uriString.isBlank() || _uiState.value.isSaving) return
        _uiState.value = _uiState.value.copy(isSaving = true, statusMessage = null)

        val currentParams = _uiState.value.params
        val cfg = settings.value
        val meta = _uiState.value.metadataLabel

        viewModelScope.launch {
            val savedUri = withContext(Dispatchers.Default) {
                val fullSource = PhotoProcessor.decodeOrientedBitmapFromUri(
                    context = getApplication(),
                    uri = Uri.parse(uriString),
                    maxDimension = 3072
                ) ?: return@withContext null

                try {
                    val finalBmp = if (currentParams.isDefault()) {
                        fullSource
                    } else {
                        PhotoProcessor.renderEditedBitmap(
                            source = fullSource,
                            params = currentParams,
                            watermarkSignature = cfg.watermarkSignature,
                            metadataLabel = meta
                        )
                    }
                    val uri = mediaStoreRepository.saveBitmapToGallery(
                        bitmap = finalBmp,
                        namePrefix = "LUMORA_EDIT",
                        jpegQuality = cfg.imageQuality.jpegQuality
                    )
                    if (finalBmp !== fullSource) finalBmp.recycle()
                    uri
                } finally {
                    fullSource.recycle()
                }
            }

            _uiState.value = _uiState.value.copy(
                isSaving = false,
                statusMessage = if (savedUri != null) "Saved to device gallery" else "Save failed"
            )
            if (savedUri != null) {
                onSaved(savedUri.toString())
            }
        }
    }

    fun deletePhoto(onDeleted: () -> Unit) {
        val uriString = _uiState.value.sourceUri
        if (uriString.isBlank()) return
        viewModelScope.launch {
            mediaStoreRepository.deleteMediaItem(uriString)
            onDeleted()
        }
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
    }
}
