package com.example.shared.model

import androidx.compose.ui.graphics.Color

enum class ModelArchitectureTag(val label: String) {
  BUNDLED_OFFLINE("Built-in Offline"),
  BIREFNET_LITE("BiRefNet Lite"),
  TEXT_DETECTION("Text Boundary ONNX"),
  TEXT_RECOGNITION("Text OCR ONNX"),
  APPLE_VISION("Apple Vision"),
  CUSTOM("Custom ONNX"),
}

enum class OutputTensorPick {
  FIRST,
  LAST,
}

data class BiRefNetModelSpec(
  val id: String,
  val displayName: String,
  val subtitle: String,
  val architecture: ModelArchitectureTag,
  val repoId: String,
  val fileName: String,
  val bundledAssetPath: String? = null,
  val downloadUrl: String = "",
  val approxSizeMb: Int,
  val defaultInputSize: Int,
  val supportsDynamicSize: Boolean,
  val outputPick: OutputTensorPick = OutputTensorPick.FIRST,
  val isRecommended: Boolean = false,
)

object BiRefNetCatalog {
  const val BUNDLED_MODEL_ID = "silueta_bundled_offline"
  const val BUNDLED_TEXT_DET_ID = "ppocr_v4_det_bundled"
  const val BUNDLED_TEXT_REC_ID = "ppocr_v4_rec_bundled"

  val bundledModel: BiRefNetModelSpec =
    BiRefNetModelSpec(
      id = BUNDLED_MODEL_ID,
      displayName = "Silueta · Studio Matting",
      subtitle = "Built-in offline ONNX model · fast, stable, zero-crash mobile segmentation",
      architecture = ModelArchitectureTag.BUNDLED_OFFLINE,
      repoId = "Bundled in APK (Apache-2.0)",
      fileName = "silueta.onnx",
      bundledAssetPath = "models/silueta.onnx",
      downloadUrl = "",
      approxSizeMb = 42,
      defaultInputSize = 320,
      supportsDynamicSize = false,
      outputPick = OutputTensorPick.FIRST,
      isRecommended = true,
    )

  val bundledTextDetModel: BiRefNetModelSpec =
    BiRefNetModelSpec(
      id = BUNDLED_TEXT_DET_ID,
      displayName = "PP-OCRv4 DBNet · Text Bounds",
      subtitle = "Built-in Pix2Text/RapidOCR scene text boundary detector (CN/EN/Numeric)",
      architecture = ModelArchitectureTag.TEXT_DETECTION,
      repoId = "SWHL/RapidOCR · CnSTD (Apache-2.0)",
      fileName = "ch_ppocr_v4_det.onnx",
      bundledAssetPath = "models/ch_ppocr_v4_det.onnx",
      downloadUrl = "",
      approxSizeMb = 5,
      defaultInputSize = 640,
      supportsDynamicSize = true,
      outputPick = OutputTensorPick.FIRST,
      isRecommended = true,
    )

  val bundledTextRecModel: BiRefNetModelSpec =
    BiRefNetModelSpec(
      id = BUNDLED_TEXT_REC_ID,
      displayName = "PP-OCRv4 SVTR · Text Reader",
      subtitle = "Built-in multilingual text recognition ONNX model with embedded 6.6k CTC vocab",
      architecture = ModelArchitectureTag.TEXT_RECOGNITION,
      repoId = "SWHL/RapidOCR (Apache-2.0)",
      fileName = "ch_ppocr_v4_rec.onnx",
      bundledAssetPath = "models/ch_ppocr_v4_rec.onnx",
      downloadUrl = "",
      approxSizeMb = 11,
      defaultInputSize = 48,
      supportsDynamicSize = true,
      outputPick = OutputTensorPick.FIRST,
      isRecommended = true,
    )

  val builtInModels: List<BiRefNetModelSpec> =
    listOf(
      bundledModel,
      bundledTextDetModel,
      bundledTextRecModel,
      BiRefNetModelSpec(
        id = "birefnet_lite_512",
        displayName = "BiRefNet Lite · 512px Mobile",
        subtitle = "Optional 512×512 BiRefNet export (requires 2GB+ free RAM)",
        architecture = ModelArchitectureTag.BIREFNET_LITE,
        repoId = "studioludens/birefnet-lite-512",
        fileName = "birefnet_lite_512.onnx",
        downloadUrl =
          "https://huggingface.co/studioludens/birefnet-lite-512/resolve/main/onnx/model.onnx",
        approxSizeMb = 192,
        defaultInputSize = 512,
        supportsDynamicSize = false,
        outputPick = OutputTensorPick.LAST,
      ),
      BiRefNetModelSpec(
        id = "birefnet_lite_dynamic",
        displayName = "BiRefNet Lite · Dynamic",
        subtitle = "Optional Opset 19 dynamic BiRefNet (512–768px, high RAM)",
        architecture = ModelArchitectureTag.BIREFNET_LITE,
        repoId = "senty-au/BiRefNet_lite-ONNX-dynamic",
        fileName = "birefnet_lite_dynamic.onnx",
        downloadUrl =
          "https://huggingface.co/senty-au/BiRefNet_lite-ONNX-dynamic/resolve/main/model.onnx",
        approxSizeMb = 214,
        defaultInputSize = 512,
        supportsDynamicSize = true,
        outputPick = OutputTensorPick.LAST,
      ),
    )
}

data class InstalledModelInfo(
  val spec: BiRefNetModelSpec,
  val localPath: String,
  val fileSizeBytes: Long,
  val isDownloaded: Boolean,
)

sealed interface DownloadState {
  data object Idle : DownloadState

  data class Downloading(
    val modelId: String,
    val bytesRead: Long,
    val totalBytes: Long,
  ) : DownloadState {
    val progress: Float
      get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
  }

  data class Failed(val modelId: String, val message: String) : DownloadState
}

data class ModelMetadata(
  val modelName: String,
  val runtimeVersion: String,
  val executionProvider: String,
  val inputName: String,
  val inputShape: List<Long>,
  val inputDataType: String,
  val outputName: String,
  val outputShape: List<Long>,
  val outputDataType: String,
  val supportsDynamicResolution: Boolean,
  val fileSizeBytes: Long,
)

data class InferenceMetrics(
  val preprocessMs: Long,
  val inferenceMs: Long,
  val postprocessMs: Long,
  val totalMs: Long,
  val inputWidth: Int,
  val inputHeight: Int,
  val outputWidth: Int,
  val outputHeight: Int,
)

data class AlphaMatteResult(
  val originalWidth: Int,
  val originalHeight: Int,
  val alphaData: FloatArray,
  val metrics: InferenceMetrics,
)

data class SampleSubject(
  val id: String,
  val title: String,
  val subtitle: String,
)

enum class PreviewDisplayMode(val label: String) {
  SPLIT_WIPE("Split"),
  CUTOUT("Cutout"),
  ALPHA_MATTE("Matte"),
  ORIGINAL("Original"),
}

enum class BackdropPreset(
  val id: String,
  val label: String,
  val color: Color?,
) {
  CHECKERBOARD("checker", "Transparent", null),
  PURE_WHITE("white", "Studio White", Color(0xFFF8FAFC)),
  OBSIDIAN("obsidian", "Obsidian", Color(0xFF0A0D14)),
  EMERALD("emerald", "Mint", Color(0xFF10B981)),
  CHROMA_GREEN("chroma", "Chroma", Color(0xFF00D65B)),
  INDIGO("indigo", "Indigo", Color(0xFF4F46E5)),
  CORAL("coral", "Terracotta", Color(0xFFE05A47)),
}

enum class StudioTab(val label: String) {
  HOME("Home"),
  MODELS("Models"),
  INSPECT("Inspect"),
}

enum class AppRoute(val title: String, val isSecondary: Boolean) {
  HOME("Image Studio", isSecondary = false),
  CUTOUT_WORKSPACE("Background Cutout", isSecondary = true),
  TEXT_EDITOR("Text Detection & Edit", isSecondary = true),
  MODELS("ONNX Model Hub", isSecondary = false),
  INSPECT("Runtime Inspector", isSecondary = false),
}
