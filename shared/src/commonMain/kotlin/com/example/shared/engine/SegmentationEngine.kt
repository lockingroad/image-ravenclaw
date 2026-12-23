package com.example.shared.engine

import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.ModelMetadata
import com.example.shared.model.OutputTensorPick

interface SegmentationEngine {
  val activeModelId: String?

  suspend fun loadModel(
    modelId: String,
    modelName: String,
    localPath: String,
    outputPick: OutputTensorPick = OutputTensorPick.FIRST,
  ): Result<ModelMetadata>

  suspend fun segment(
    imageBytes: ByteArray,
    preferredInputSize: Int,
  ): Result<AlphaMatteResult>

  fun getLoadedMetadata(): ModelMetadata?

  fun release()
}
