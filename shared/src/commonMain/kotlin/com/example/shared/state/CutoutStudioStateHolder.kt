package com.example.shared.state

import androidx.compose.ui.graphics.ImageBitmap
import com.example.shared.engine.ModelRepository
import com.example.shared.engine.SegmentationEngine
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.AppRoute
import com.example.shared.model.BackdropPreset
import com.example.shared.model.BiRefNetCatalog
import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.InstalledModelInfo
import com.example.shared.model.ModelMetadata
import com.example.shared.model.PreviewDisplayMode
import com.example.shared.model.SampleSubject
import com.example.shared.model.StudioTab
import com.example.shared.platform.PlatformBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CutoutStudioUiState(
  val currentRoute: AppRoute = AppRoute.HOME,
  val selectedTab: StudioTab = StudioTab.HOME,
  val samples: List<SampleSubject> = emptyList(),
  val selectedSampleId: String? = null,
  val currentSourceLabel: String = "Portrait",
  val originalBitmap: ImageBitmap? = null,
  val cutoutBitmap: ImageBitmap? = null,
  val matteBitmap: ImageBitmap? = null,
  val displayMode: PreviewDisplayMode = PreviewDisplayMode.SPLIT_WIPE,
  val backdrop: BackdropPreset = BackdropPreset.CHECKERBOARD,
  val threshold: Float = 0.50f,
  val softness: Float = 0.10f,
  val preferredResolution: Int = 512,
  val splitFraction: Float = 0.52f,
  val installedModels: List<InstalledModelInfo> = emptyList(),
  val downloadState: DownloadState = DownloadState.Idle,
  val activeModelId: String? = null,
  val loadedMetadata: ModelMetadata? = null,
  val lastMetrics: InferenceMetrics? = null,
  val isLoadingModel: Boolean = false,
  val isSegmenting: Boolean = false,
  val isExporting: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val platformName: String = "",
  val multiplatformSummary: String = "",
  val usesNativeVisionEngine: Boolean = false,
  val cutoutEngineTag: String = "Silueta · BiRefNet",
  val textEngineTag: String = "PP-OCRv4 DBNet",
)

class CutoutStudioStateHolder(
  private val scope: CoroutineScope,
  private val engine: SegmentationEngine,
  private val modelRepository: ModelRepository,
  private val platformBridge: PlatformBridge,
) {
  private val _uiState =
    MutableStateFlow(
      CutoutStudioUiState(
        samples = platformBridge.getSampleSubjects(),
        platformName = platformBridge.platformName,
        multiplatformSummary = platformBridge.multiplatformTargetsSummary,
        usesNativeVisionEngine = platformBridge.usesNativeVisionEngine,
        cutoutEngineTag = platformBridge.cutoutEngineTag,
        textEngineTag = platformBridge.textEngineTag,
      ),
    )
  val uiState: StateFlow<CutoutStudioUiState> = _uiState.asStateFlow()

  private var currentImageBytes: ByteArray? = null
  private var currentMatte: AlphaMatteResult? = null
  private var recompositeJob: Job? = null
  private var downloadJob: Job? = null

  init {
    scope.launch {
      modelRepository.installedModels.collect { list ->
        _uiState.update { it.copy(installedModels = list) }
      }
    }
    scope.launch {
      modelRepository.downloadState.collect { dl ->
        _uiState.update { it.copy(downloadState = dl) }
      }
    }
    scope.launch {
      _uiState.update { it.copy(isLoadingModel = true) }
      modelRepository.refreshModels()
      val preferred =
        modelRepository.installedModels.value.firstOrNull {
          it.spec.id == BiRefNetCatalog.BUNDLED_MODEL_ID && it.isDownloaded
        } ?: modelRepository.installedModels.value.firstOrNull { it.isDownloaded }

      val firstSample = platformBridge.getSampleSubjects().firstOrNull()
      if (firstSample != null) {
        selectSample(firstSample.id)
      }
      if (preferred != null) {
        loadModelInternal(preferred, showLoadedToast = false)
      } else if (platformBridge.usesNativeVisionEngine) {
        engine.loadModel(
          modelId = "apple_vision_foreground",
          modelName = "Apple Vision · Foreground Mask",
          localPath = "system://vision",
        ).onSuccess { meta ->
          _uiState.update {
            it.copy(
              isLoadingModel = false,
              activeModelId = "apple_vision_foreground",
              loadedMetadata = meta,
            )
          }
        }.onFailure {
          _uiState.update { it.copy(isLoadingModel = false) }
        }
      } else {
        _uiState.update { it.copy(isLoadingModel = false) }
      }
    }
  }

  fun selectTab(tab: StudioTab) {
    val route =
      when (tab) {
        StudioTab.HOME -> AppRoute.HOME
        StudioTab.MODELS -> AppRoute.MODELS
        StudioTab.INSPECT -> AppRoute.INSPECT
      }
    _uiState.update { it.copy(selectedTab = tab, currentRoute = route) }
  }

  fun openRoute(route: AppRoute) {
    val tab =
      when (route) {
        AppRoute.HOME,
        AppRoute.CUTOUT_WORKSPACE,
        AppRoute.TEXT_EDITOR, -> StudioTab.HOME
        AppRoute.MODELS -> StudioTab.MODELS
        AppRoute.INSPECT -> StudioTab.INSPECT
      }
    _uiState.update { it.copy(currentRoute = route, selectedTab = tab) }
  }

  fun navigateBack(): Boolean {
    val cur = _uiState.value.currentRoute
    if (cur == AppRoute.HOME) return false
    _uiState.update { it.copy(currentRoute = AppRoute.HOME, selectedTab = StudioTab.HOME) }
    return true
  }

  fun selectSample(sampleId: String) {
    val sample = _uiState.value.samples.firstOrNull { it.id == sampleId } ?: return
    scope.launch {
      val bytes = platformBridge.loadSampleImageBytes(sampleId)
      val bmp = platformBridge.decodeImageBitmap(bytes)
      currentImageBytes = bytes
      currentMatte = null
      _uiState.update {
        it.copy(
          selectedSampleId = sampleId,
          currentSourceLabel = sample.title,
          originalBitmap = bmp,
          cutoutBitmap = null,
          matteBitmap = null,
          lastMetrics = null,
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
      currentMatte = null
      _uiState.update {
        it.copy(
          selectedSampleId = null,
          currentSourceLabel = "Custom Photo",
          originalBitmap = bmp,
          cutoutBitmap = null,
          matteBitmap = null,
          lastMetrics = null,
          errorMessage = null,
        )
      }
    }
  }

  fun downloadModel(spec: BiRefNetModelSpec, autoLoadAfterDownload: Boolean = true) {
    downloadJob?.cancel()
    downloadJob =
      scope.launch {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
        val res = modelRepository.downloadModel(spec)
        res.onSuccess { info ->
          _uiState.update { it.copy(statusMessage = "${spec.displayName} downloaded") }
          if (autoLoadAfterDownload) {
            loadModelInternal(info)
          }
        }.onFailure { err ->
          if (err !is kotlinx.coroutines.CancellationException) {
            _uiState.update {
              it.copy(errorMessage = err.message ?: "Failed to download ${spec.displayName}")
            }
          }
        }
      }
  }

  fun cancelDownload() {
    modelRepository.cancelDownload()
    downloadJob?.cancel()
    downloadJob = null
    _uiState.update { it.copy(statusMessage = "Download cancelled") }
  }

  fun loadInstalledModel(info: InstalledModelInfo) {
    scope.launch { loadModelInternal(info, showLoadedToast = true) }
  }

  fun loadBundledModel() {
    scope.launch {
      modelRepository.refreshModels()
      val bundled =
        modelRepository.installedModels.value.firstOrNull {
          it.spec.id == BiRefNetCatalog.BUNDLED_MODEL_ID && it.isDownloaded
        }
      if (bundled != null) {
        loadModelInternal(bundled, showLoadedToast = true)
      } else {
        _uiState.update { it.copy(errorMessage = "Bundled ONNX model asset could not be initialized.") }
      }
    }
  }

  private suspend fun loadModelInternal(
    info: InstalledModelInfo,
    showLoadedToast: Boolean = true,
  ) {
    _uiState.update { it.copy(isLoadingModel = true, errorMessage = null) }
    val result =
      engine.loadModel(
        modelId = info.spec.id,
        modelName = info.spec.displayName,
        localPath = info.localPath,
        outputPick = info.spec.outputPick,
      )
    result
      .onSuccess { meta ->
        val defaultRes =
          if (!meta.supportsDynamicResolution && meta.inputShape.size >= 4) {
            meta.inputShape[2].toInt().takeIf { it > 0 } ?: info.spec.defaultInputSize
          } else {
            info.spec.defaultInputSize
          }
        _uiState.update {
          it.copy(
            isLoadingModel = false,
            activeModelId = info.spec.id,
            loadedMetadata = meta,
            preferredResolution = defaultRes,
            statusMessage = if (showLoadedToast) "Loaded ${info.spec.displayName}" else it.statusMessage,
          )
        }
      }
      .onFailure { err ->
        _uiState.update {
          it.copy(
            isLoadingModel = false,
            errorMessage = "Model load failed: ${err.message}",
          )
        }
      }
  }

  fun deleteModel(modelId: String) {
    scope.launch {
      if (_uiState.value.activeModelId == modelId) {
        engine.release()
        _uiState.update { it.copy(activeModelId = null, loadedMetadata = null) }
      }
      modelRepository.deleteModel(modelId)
      _uiState.update { it.copy(statusMessage = "Model removed from device") }
    }
  }

  fun importCustomModel(uriString: String) {
    scope.launch {
      _uiState.update { it.copy(isLoadingModel = true, errorMessage = null) }
      val res = modelRepository.importCustomModelFromUri(uriString, null)
      res
        .onSuccess { info -> loadModelInternal(info) }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingModel = false,
              errorMessage = err.message ?: "Failed to import ONNX file",
            )
          }
        }
    }
  }

  fun runSegmentation() {
    val bytes = currentImageBytes
    if (bytes == null) {
      _uiState.update { it.copy(errorMessage = "Select a photo first.") }
      return
    }
    if (_uiState.value.activeModelId == null) {
      _uiState.update {
        it.copy(
          currentRoute = AppRoute.MODELS,
          selectedTab = StudioTab.MODELS,
          statusMessage = "Load an ONNX segmentation model to begin",
        )
      }
      return
    }
    scope.launch {
      _uiState.update { it.copy(isSegmenting = true, errorMessage = null) }
      val res = engine.segment(bytes, _uiState.value.preferredResolution)
      res
        .onSuccess { matte ->
          currentMatte = matte
          val state = _uiState.value
          val cutout =
            platformBridge.buildCutoutBitmap(
              sourceBytes = bytes,
              matte = matte,
              threshold = state.threshold,
              softness = state.softness,
              backdropColor = state.backdrop.color,
            )
          val matteBmp =
            platformBridge.buildMatteBitmap(
              matte = matte,
              threshold = state.threshold,
              softness = state.softness,
            )
          _uiState.update {
            it.copy(
              isSegmenting = false,
              cutoutBitmap = cutout,
              matteBitmap = matteBmp,
              lastMetrics = matte.metrics,
              displayMode =
                if (it.displayMode == PreviewDisplayMode.ORIGINAL) {
                  PreviewDisplayMode.SPLIT_WIPE
                } else {
                  it.displayMode
                },
              statusMessage = "Matte extracted in ${matte.metrics.totalMs} ms",
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSegmenting = false,
              errorMessage = "ONNX inference error: ${err.message}",
            )
          }
        }
    }
  }

  fun setDisplayMode(mode: PreviewDisplayMode) {
    _uiState.update { it.copy(displayMode = mode) }
  }

  fun setSplitFraction(fraction: Float) {
    _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.05f, 0.95f)) }
  }

  fun setBackdrop(preset: BackdropPreset) {
    _uiState.update { it.copy(backdrop = preset) }
    recompositeDebounced()
  }

  fun setThreshold(value: Float) {
    _uiState.update { it.copy(threshold = value.coerceIn(0.05f, 0.95f)) }
    recompositeDebounced()
  }

  fun setSoftness(value: Float) {
    _uiState.update { it.copy(softness = value.coerceIn(0f, 0.35f)) }
    recompositeDebounced()
  }

  fun setPreferredResolution(res: Int) {
    _uiState.update { it.copy(preferredResolution = res) }
  }

  private fun recompositeDebounced() {
    val bytes = currentImageBytes ?: return
    val matte = currentMatte ?: return
    recompositeJob?.cancel()
    recompositeJob =
      scope.launch(Dispatchers.Default) {
        val state = _uiState.value
        val cutout =
          platformBridge.buildCutoutBitmap(
            sourceBytes = bytes,
            matte = matte,
            threshold = state.threshold,
            softness = state.softness,
            backdropColor = state.backdrop.color,
          )
        val matteBmp =
          platformBridge.buildMatteBitmap(
            matte = matte,
            threshold = state.threshold,
            softness = state.softness,
          )
        _uiState.update { it.copy(cutoutBitmap = cutout, matteBitmap = matteBmp) }
      }
  }

  fun exportCutout() {
    val bytes = currentImageBytes ?: return
    val matte = currentMatte
    if (matte == null) {
      _uiState.update { it.copy(errorMessage = "Run segmentation before exporting.") }
      return
    }
    scope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null) }
      val state = _uiState.value
      val res =
        platformBridge.exportCutoutPng(
          sourceBytes = bytes,
          matte = matte,
          threshold = state.threshold,
          softness = state.softness,
          backdropColor = state.backdrop.color,
          fileNamePrefix = "cutout_${state.currentSourceLabel.lowercase().replace(' ', '_')}",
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
    engine.release()
  }
}
