package com.example.shared.state

import androidx.compose.ui.graphics.ImageBitmap
import com.example.shared.engine.ModelRepository
import com.example.shared.engine.TextAiEngine
import com.example.shared.model.BiRefNetCatalog
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.InpaintMode
import com.example.shared.model.ModelMetadata
import com.example.shared.model.TextAlignOption
import com.example.shared.model.TextDetectionResult
import com.example.shared.model.TextInkPreset
import com.example.shared.model.TextPreviewMode
import com.example.shared.model.TextRegionEdit
import com.example.shared.model.TextSampleItem
import com.example.shared.platform.PlatformBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TextEditorUiState(
  val samples: List<TextSampleItem> = emptyList(),
  val selectedSampleId: String? = null,
  val sourceLabel: String = "Cafe Menu",
  val originalBitmap: ImageBitmap? = null,
  val editedBitmap: ImageBitmap? = null,
  val heatmapBitmap: ImageBitmap? = null,
  val previewMode: TextPreviewMode = TextPreviewMode.BOUNDARIES,
  val splitFraction: Float = 0.52f,
  val regions: List<TextRegionEdit> = emptyList(),
  val selectedRegionId: String? = null,
  val binaryThreshold: Float = 0.30f,
  val unclipRatio: Float = 1.60f,
  val defaultInpaintMode: InpaintMode = InpaintMode.SMART_DIFFUSION,
  val isModelReady: Boolean = false,
  val isLoadingModel: Boolean = false,
  val isDetecting: Boolean = false,
  val isRendering: Boolean = false,
  val isExporting: Boolean = false,
  val loadedMetadata: ModelMetadata? = null,
  val lastMetrics: InferenceMetrics? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val selectedRegion: TextRegionEdit?
    get() = regions.firstOrNull { it.id == selectedRegionId }

  val hasEditedRegions: Boolean
    get() = regions.any { it.isModified || it.eraseOnly }
}

class TextEditorStateHolder(
  private val scope: CoroutineScope,
  private val textEngine: TextAiEngine,
  private val modelRepository: ModelRepository,
  private val platformBridge: PlatformBridge,
) {
  private val _uiState =
    MutableStateFlow(
      TextEditorUiState(
        samples = platformBridge.getTextSamples(),
      ),
    )
  val uiState: StateFlow<TextEditorUiState> = _uiState.asStateFlow()

  private var currentImageBytes: ByteArray? = null
  private var latestDetection: TextDetectionResult? = null
  private var renderJob: Job? = null

  init {
    scope.launch {
      _uiState.update { it.copy(isLoadingModel = true) }
      modelRepository.refreshModels()
      val installed = modelRepository.installedModels.value
      val detInfo =
        installed.firstOrNull { it.spec.id == BiRefNetCatalog.BUNDLED_TEXT_DET_ID && it.isDownloaded }
      val recInfo =
        installed.firstOrNull { it.spec.id == BiRefNetCatalog.BUNDLED_TEXT_REC_ID && it.isDownloaded }

      val firstSample = platformBridge.getTextSamples().firstOrNull()
      if (firstSample != null) {
        selectSample(firstSample.id)
      }

      if (detInfo != null || platformBridge.usesNativeVisionEngine) {
        val detPath = detInfo?.localPath ?: "system://vision-text"
        textEngine
          .loadModels(detModelPath = detPath, recModelPath = recInfo?.localPath)
          .onSuccess { meta ->
            _uiState.update {
              it.copy(
                isLoadingModel = false,
                isModelReady = true,
                loadedMetadata = meta,
              )
            }
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                isLoadingModel = false,
                errorMessage = "Text engine init failed: ${err.message}",
              )
            }
          }
      } else {
        _uiState.update { it.copy(isLoadingModel = false) }
      }
    }
  }

  fun selectSample(sampleId: String) {
    val sample = _uiState.value.samples.firstOrNull { it.id == sampleId } ?: return
    scope.launch {
      val bytes = platformBridge.loadTextSampleBytes(sampleId)
      val bmp = platformBridge.decodeImageBitmap(bytes)
      currentImageBytes = bytes
      latestDetection = null
      _uiState.update {
        it.copy(
          selectedSampleId = sampleId,
          sourceLabel = sample.title,
          originalBitmap = bmp,
          editedBitmap = null,
          heatmapBitmap = null,
          regions = emptyList(),
          selectedRegionId = null,
          lastMetrics = null,
          previewMode = TextPreviewMode.BOUNDARIES,
          errorMessage = null,
        )
      }
    }
  }

  fun loadPickedImageUri(uriString: String) {
    scope.launch {
      val bytes = platformBridge.readUriBytes(uriString)
      if (bytes == null) {
        _uiState.update { it.copy(errorMessage = "Could not read selected image.") }
        return@launch
      }
      val bmp = platformBridge.decodeImageBitmap(bytes)
      if (bmp == null) {
        _uiState.update { it.copy(errorMessage = "Unsupported image format.") }
        return@launch
      }
      currentImageBytes = bytes
      latestDetection = null
      _uiState.update {
        it.copy(
          selectedSampleId = null,
          sourceLabel = "Custom Photo",
          originalBitmap = bmp,
          editedBitmap = null,
          heatmapBitmap = null,
          regions = emptyList(),
          selectedRegionId = null,
          lastMetrics = null,
          previewMode = TextPreviewMode.BOUNDARIES,
          errorMessage = null,
        )
      }
    }
  }

  fun detectTextBoundaries() {
    val bytes = currentImageBytes
    if (bytes == null) {
      _uiState.update { it.copy(errorMessage = "Select a photo first.") }
      return
    }
    if (!textEngine.isReady) {
      _uiState.update { it.copy(errorMessage = "ONNX text model is still initializing.") }
      return
    }
    scope.launch {
      _uiState.update { it.copy(isDetecting = true, errorMessage = null) }
      val state = _uiState.value
      val res =
        textEngine.detectTextBoundaries(
          imageBytes = bytes,
          binaryThreshold = state.binaryThreshold,
          boxThreshold = 0.44f,
          unclipRatio = state.unclipRatio,
          runRecognition = true,
        )
      res
        .onSuccess { det ->
          latestDetection = det
          val heatBmp = textEngine.renderHeatmapBitmap(det)
          val firstRegion = det.regions.firstOrNull()
          _uiState.update {
            it.copy(
              isDetecting = false,
              heatmapBitmap = heatBmp,
              regions = det.regions,
              selectedRegionId = firstRegion?.id,
              lastMetrics = det.metrics,
              previewMode =
                if (it.previewMode == TextPreviewMode.ORIGINAL) {
                  TextPreviewMode.BOUNDARIES
                } else {
                  it.previewMode
                },
              statusMessage =
                if (det.regions.isEmpty()) {
                  "No text bounds found — try lowering threshold or add a manual box"
                } else {
                  "Detected ${det.regions.size} text regions in ${det.metrics.totalMs} ms"
                },
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isDetecting = false,
              errorMessage = "Text ONNX error: ${err.message}",
            )
          }
        }
    }
  }

  fun selectRegion(regionId: String) {
    _uiState.update { it.copy(selectedRegionId = regionId) }
  }

  fun addManualRegion() {
    val existing = _uiState.value.regions
    val newId = "manual_${existing.size + 1}"
    val region =
      TextRegionEdit(
        id = newId,
        leftNorm = 0.25f,
        topNorm = 0.42f,
        rightNorm = 0.75f,
        bottomNorm = 0.56f,
        confidence = 1.0f,
        recognizedText = "",
        editedText = "NEW TEXT",
        isModified = true,
      )
    _uiState.update {
      it.copy(
        regions = it.regions + region,
        selectedRegionId = newId,
        previewMode = TextPreviewMode.EDITED,
      )
    }
    scheduleRender()
  }

  fun updateSelectedText(newText: String) {
    updateSelectedRegion { region ->
      region.copy(
        editedText = newText,
        eraseOnly = false,
        isModified = newText != region.recognizedText || region.eraseOnly,
      )
    }
  }

  fun toggleEraseOnly(erase: Boolean) {
    updateSelectedRegion { region ->
      region.copy(
        eraseOnly = erase,
        isModified = erase || region.editedText != region.recognizedText,
      )
    }
  }

  fun setRegionInpaintMode(mode: InpaintMode) {
    _uiState.update { it.copy(defaultInpaintMode = mode) }
    updateSelectedRegion { region ->
      region.copy(inpaintMode = mode, isModified = true)
    }
  }

  fun setRegionInkPreset(preset: TextInkPreset) {
    updateSelectedRegion { region ->
      region.copy(inkPreset = preset, isModified = true)
    }
  }

  fun setRegionAlign(align: TextAlignOption) {
    updateSelectedRegion { region ->
      region.copy(align = align, isModified = true)
    }
  }

  fun setRegionFontScale(scale: Float) {
    updateSelectedRegion { region ->
      region.copy(fontScale = scale.coerceIn(0.55f, 1.85f), isModified = true)
    }
  }

  fun toggleRegionBold() {
    updateSelectedRegion { region ->
      region.copy(bold = !region.bold, isModified = true)
    }
  }

  fun resetSelectedRegion() {
    updateSelectedRegion { region ->
      region.copy(
        editedText = region.recognizedText,
        eraseOnly = false,
        fontScale = 1.0f,
        inkPreset = TextInkPreset.AUTO,
        isModified = false,
      )
    }
  }

  private fun updateSelectedRegion(transform: (TextRegionEdit) -> TextRegionEdit) {
    val targetId = _uiState.value.selectedRegionId ?: return
    val updated =
      _uiState.value.regions.map { reg ->
        if (reg.id == targetId) transform(reg) else reg
      }
    _uiState.update {
      it.copy(
        regions = updated,
        previewMode =
          if (it.previewMode == TextPreviewMode.BOUNDARIES || it.previewMode == TextPreviewMode.ORIGINAL) {
            TextPreviewMode.EDITED
          } else {
            it.previewMode
          },
      )
    }
    scheduleRender()
  }

  fun setPreviewMode(mode: TextPreviewMode) {
    _uiState.update { it.copy(previewMode = mode) }
  }

  fun setSplitFraction(fraction: Float) {
    _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.05f, 0.95f)) }
  }

  fun setBinaryThreshold(value: Float) {
    _uiState.update { it.copy(binaryThreshold = value.coerceIn(0.12f, 0.65f)) }
  }

  fun setUnclipRatio(value: Float) {
    _uiState.update { it.copy(unclipRatio = value.coerceIn(1.2f, 2.2f)) }
  }

  private fun scheduleRender() {
    val bytes = currentImageBytes ?: return
    val currentRegions = _uiState.value.regions
    val mode = _uiState.value.defaultInpaintMode
    renderJob?.cancel()
    renderJob =
      scope.launch(Dispatchers.Default) {
        delay(60L)
        _uiState.update { it.copy(isRendering = true) }
        val bmp = textEngine.renderEditedBitmap(bytes, currentRegions, mode)
        _uiState.update { it.copy(isRendering = false, editedBitmap = bmp) }
      }
  }

  fun exportEditedPng() {
    val bytes = currentImageBytes ?: return
    val state = _uiState.value
    if (!state.hasEditedRegions) {
      _uiState.update { it.copy(errorMessage = "Edit or erase at least one text region first.") }
      return
    }
    scope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null) }
      val res =
        textEngine.exportEditedPng(
          sourceBytes = bytes,
          edits = state.regions,
          defaultInpaintMode = state.defaultInpaintMode,
          fileNamePrefix = "textedit_${state.sourceLabel.lowercase().replace(' ', '_')}",
        )
      res
        .onSuccess { msg ->
          _uiState.update { it.copy(isExporting = false, statusMessage = msg) }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isExporting = false, errorMessage = err.message ?: "Export failed")
          }
        }
    }
  }

  fun clearNotifications() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun release() {
    textEngine.release()
  }
}
