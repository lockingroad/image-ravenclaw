package com.example.shared.engine

import androidx.compose.ui.graphics.ImageBitmap
import com.example.shared.model.InpaintMode
import com.example.shared.model.ModelMetadata
import com.example.shared.model.TextDetectionResult
import com.example.shared.model.TextRegionEdit

interface TextAiEngine {
  val isReady: Boolean

  suspend fun loadModels(
    detModelPath: String,
    recModelPath: String?,
  ): Result<ModelMetadata>

  suspend fun detectTextBoundaries(
    imageBytes: ByteArray,
    binaryThreshold: Float = 0.30f,
    boxThreshold: Float = 0.45f,
    unclipRatio: Float = 1.60f,
    runRecognition: Boolean = true,
  ): Result<TextDetectionResult>

  suspend fun renderHeatmapBitmap(detection: TextDetectionResult): ImageBitmap?

  suspend fun renderEditedBitmap(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): ImageBitmap?

  suspend fun exportEditedPng(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
    fileNamePrefix: String,
  ): Result<String>

  fun getLoadedMetadata(): ModelMetadata?

  fun release()
}
