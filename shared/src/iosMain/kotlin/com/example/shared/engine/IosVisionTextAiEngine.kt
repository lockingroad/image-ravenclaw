package com.example.shared.engine

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.InpaintMode
import com.example.shared.model.ModelMetadata
import com.example.shared.model.TextAlignOption
import com.example.shared.model.TextDetectionResult
import com.example.shared.model.TextRegionEdit
import com.example.shared.platform.IosNativeVisionHost
import com.example.shared.platform.IosTextEditInstruction
import com.example.shared.platform.IosVisionTextBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

class IosVisionTextAiEngine(
  private val nativeHost: IosNativeVisionHost,
) : TextAiEngine {

  private var meta: ModelMetadata? = null

  override val isReady: Boolean
    get() = meta != null

  override suspend fun loadModels(
    detModelPath: String,
    recModelPath: String?,
  ): Result<ModelMetadata> {
    val info =
      ModelMetadata(
        modelName = "Apple Vision · Text Recognition",
        runtimeVersion = "Apple Vision.framework",
        executionProvider = "Apple Neural Engine",
        inputName = "CGImage",
        inputShape = listOf(1L, 3L, -1L, -1L),
        inputDataType = "RGBA8",
        outputName = "VNRecognizedTextObservation",
        outputShape = listOf(-1L, 4L),
        outputDataType = "NormalizedBox",
        supportsDynamicResolution = true,
        fileSizeBytes = 0L,
      )
    meta = info
    return Result.success(info)
  }

  override suspend fun detectTextBoundaries(
    imageBytes: ByteArray,
    binaryThreshold: Float,
    boxThreshold: Float,
    unclipRatio: Float,
    runRecognition: Boolean,
  ): Result<TextDetectionResult> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val payload =
          nativeHost.detectTextWithVision(imageBytes, runRecognition)
            ?: error("Apple Vision text detection failed.")
        val regions =
          payload.boxes.map { box ->
            TextRegionEdit(
              id = box.id,
              leftNorm = box.leftNorm,
              topNorm = box.topNorm,
              rightNorm = box.rightNorm,
              bottomNorm = box.bottomNorm,
              confidence = box.confidence,
              recognizedText = box.recognizedText,
              editedText = box.recognizedText,
              estimatedBgArgb = box.estimatedBgArgb,
              estimatedInkArgb = box.estimatedInkArgb,
            )
          }
        val total = payload.preprocessMs + payload.inferenceMs + payload.postprocessMs
        TextDetectionResult(
          imageWidth = payload.imageWidth,
          imageHeight = payload.imageHeight,
          mapWidth = payload.imageWidth,
          mapHeight = payload.imageHeight,
          probabilityMap = FloatArray(0),
          regions = regions,
          metrics =
            InferenceMetrics(
              preprocessMs = payload.preprocessMs,
              inferenceMs = payload.inferenceMs,
              postprocessMs = payload.postprocessMs,
              totalMs = total,
              inputWidth = payload.imageWidth,
              inputHeight = payload.imageHeight,
              outputWidth = payload.imageWidth,
              outputHeight = payload.imageHeight,
            ),
        )
      }
    }
  }

  override suspend fun renderHeatmapBitmap(detection: TextDetectionResult): ImageBitmap? {
    return withContext(Dispatchers.IO) {
      val boxes =
        detection.regions.map { reg ->
          IosVisionTextBox(
            id = reg.id,
            leftNorm = reg.leftNorm,
            topNorm = reg.topNorm,
            rightNorm = reg.rightNorm,
            bottomNorm = reg.bottomNorm,
            confidence = reg.confidence,
            recognizedText = reg.recognizedText,
            estimatedBgArgb = reg.estimatedBgArgb,
            estimatedInkArgb = reg.estimatedInkArgb,
          )
        }
      val png =
        nativeHost.renderTextHeatmapPng(detection.imageWidth, detection.imageHeight, boxes)
          ?: return@withContext null
      Image.makeFromEncoded(png).toComposeImageBitmap()
    }
  }

  override suspend fun renderEditedBitmap(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): ImageBitmap? {
    return withContext(Dispatchers.IO) {
      val instructions = toInstructions(edits, defaultInpaintMode)
      val png = nativeHost.renderEditedTextPng(sourceBytes, instructions) ?: return@withContext null
      Image.makeFromEncoded(png).toComposeImageBitmap()
    }
  }

  override suspend fun exportEditedPng(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
    fileNamePrefix: String,
  ): Result<String> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val instructions = toInstructions(edits, defaultInpaintMode)
        val png =
          nativeHost.renderEditedTextPng(sourceBytes, instructions)
            ?: error("Failed to render edited PNG.")
        nativeHost.savePngToPhotos(png, fileNamePrefix)
      }
    }
  }

  private fun toInstructions(
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): List<IosTextEditInstruction> =
    edits
      .filter { it.isModified || it.eraseOnly }
      .map { edit ->
        IosTextEditInstruction(
          id = edit.id,
          leftNorm = edit.leftNorm,
          topNorm = edit.topNorm,
          rightNorm = edit.rightNorm,
          bottomNorm = edit.bottomNorm,
          editedText = edit.editedText,
          eraseOnly = edit.eraseOnly,
          useSmartDiffusion =
            edit.inpaintMode == InpaintMode.SMART_DIFFUSION ||
              (defaultInpaintMode == InpaintMode.SMART_DIFFUSION && edit.inpaintMode == InpaintMode.SMART_DIFFUSION),
          alignIndex =
            when (edit.align) {
              TextAlignOption.LEFT -> 0
              TextAlignOption.CENTER -> 1
              TextAlignOption.RIGHT -> 2
            },
          fontScale = edit.fontScale,
          bold = edit.bold,
          inkArgb = edit.inkPreset.color?.toArgb() ?: edit.estimatedInkArgb,
          bgArgb = edit.estimatedBgArgb,
        )
      }

  override fun getLoadedMetadata(): ModelMetadata? = meta

  override fun release() {
    meta = null
  }
}
