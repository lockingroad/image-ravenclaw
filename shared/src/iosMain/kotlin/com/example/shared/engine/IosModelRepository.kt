package com.example.shared.engine

import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InstalledModelInfo
import com.example.shared.model.ModelArchitectureTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class IosModelRepository : ModelRepository {
  private val visionCutoutSpec =
    BiRefNetModelSpec(
      id = "apple_vision_foreground",
      displayName = "Apple Vision · Foreground Mask",
      subtitle = "Native iOS Vision.framework (VNGenerateForegroundInstanceMaskRequest) · Neural Engine",
      architecture = ModelArchitectureTag.APPLE_VISION,
      repoId = "Apple iOS System SDK",
      fileName = "Vision.framework",
      bundledAssetPath = "system://vision",
      approxSizeMb = 0,
      defaultInputSize = 0,
      supportsDynamicSize = false,
      isRecommended = true,
    )

  private val visionTextSpec =
    BiRefNetModelSpec(
      id = "apple_vision_text",
      displayName = "Apple Vision · Text & OCR",
      subtitle = "Native iOS VNRecognizeTextRequest for multilingual text boundaries & reading",
      architecture = ModelArchitectureTag.APPLE_VISION,
      repoId = "Apple iOS System SDK",
      fileName = "Vision.framework",
      bundledAssetPath = "system://vision-text",
      approxSizeMb = 0,
      defaultInputSize = 0,
      supportsDynamicSize = true,
      isRecommended = true,
    )

  private val defaultEntries =
    listOf(
      InstalledModelInfo(
        spec = visionCutoutSpec,
        localPath = "system://vision",
        fileSizeBytes = 0L,
        isDownloaded = true,
      ),
      InstalledModelInfo(
        spec = visionTextSpec,
        localPath = "system://vision-text",
        fileSizeBytes = 0L,
        isDownloaded = true,
      ),
    )

  private val _installedModels = MutableStateFlow(defaultEntries)
  override val installedModels: StateFlow<List<InstalledModelInfo>> = _installedModels.asStateFlow()

  private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
  override val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

  override suspend fun refreshModels() {
    _installedModels.value = defaultEntries
  }

  override suspend fun downloadModel(spec: BiRefNetModelSpec): Result<InstalledModelInfo> =
    Result.success(defaultEntries.first())

  override fun cancelDownload() = Unit

  override suspend fun deleteModel(modelId: String): Result<Unit> = Result.success(Unit)

  override suspend fun importCustomModelFromUri(
    uriString: String,
    displayName: String?,
  ): Result<InstalledModelInfo> =
    Result.failure(UnsupportedOperationException("iOS uses native Apple Vision instead of external ONNX files."))
}
