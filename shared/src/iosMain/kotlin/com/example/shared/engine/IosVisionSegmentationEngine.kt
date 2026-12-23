package com.example.shared.engine

import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.ModelMetadata
import com.example.shared.model.OutputTensorPick
import com.example.shared.platform.IosNativeVisionHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * iOS implementation of [SegmentationEngine] powered by Apple's native Vision framework
 * (VNGenerateForegroundInstanceMaskRequest on iOS 17+ / VNGeneratePersonSegmentationRequest fallback),
 * replacing ONNX inference on iOS.
 */
class IosVisionSegmentationEngine(
  private val nativeHost: IosNativeVisionHost,
) : SegmentationEngine {

  private var loadedMeta: ModelMetadata? = null
  private var loadedId: String? = null

  override val activeModelId: String?
    get() = loadedId

  override suspend fun loadModel(
    modelId: String,
    modelName: String,
    localPath: String,
    outputPick: OutputTensorPick,
  ): Result<ModelMetadata> {
    val meta =
      ModelMetadata(
        modelName = "Apple Vision · Foreground Mask",
        runtimeVersion = "Apple Vision.framework",
        executionProvider = "Apple Neural Engine / Metal GPU",
        inputName = "CIImage / CVPixelBuffer",
        inputShape = listOf(1L, 4L, -1L, -1L),
        inputDataType = "RGBA8",
        outputName = "VNInstanceMaskObservation",
        outputShape = listOf(1L, 1L, -1L, -1L),
        outputDataType = "FLOAT32",
        supportsDynamicResolution = false,
        fileSizeBytes = 0L,
      )
    loadedId = "apple_vision_foreground"
    loadedMeta = meta
    return Result.success(meta)
  }

  override suspend fun segment(
    imageBytes: ByteArray,
    preferredInputSize: Int,
  ): Result<AlphaMatteResult> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val payload =
          nativeHost.runVisionForegroundCutout(imageBytes)
            ?: error("Apple Vision could not isolate a foreground subject in this photo.")
        val total = payload.preprocessMs + payload.inferenceMs + payload.postprocessMs
        AlphaMatteResult(
          originalWidth = payload.originalWidth,
          originalHeight = payload.originalHeight,
          alphaData = payload.alphaData,
          metrics =
            InferenceMetrics(
              preprocessMs = payload.preprocessMs,
              inferenceMs = payload.inferenceMs,
              postprocessMs = payload.postprocessMs,
              totalMs = total,
              inputWidth = payload.inputWidth,
              inputHeight = payload.inputHeight,
              outputWidth = payload.originalWidth,
              outputHeight = payload.originalHeight,
            ),
        )
      }
    }
  }

  override fun getLoadedMetadata(): ModelMetadata? = loadedMeta

  override fun release() {
    loadedMeta = null
    loadedId = null
  }
}
