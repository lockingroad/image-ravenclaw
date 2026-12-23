package com.example.shared.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.SampleSubject
import com.example.shared.model.TextSampleItem

interface PlatformBridge {
  val platformName: String
  val multiplatformTargetsSummary: String
  val usesNativeVisionEngine: Boolean
    get() = false
  val cutoutEngineTag: String
    get() = "Silueta · BiRefNet"
  val textEngineTag: String
    get() = "PP-OCRv4 DBNet"

  fun getSampleSubjects(): List<SampleSubject>

  suspend fun loadSampleImageBytes(sampleId: String): ByteArray

  fun getTextSamples(): List<TextSampleItem>

  suspend fun loadTextSampleBytes(sampleId: String): ByteArray

  suspend fun decodeImageBitmap(imageBytes: ByteArray): ImageBitmap?

  suspend fun buildCutoutBitmap(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
  ): ImageBitmap?

  suspend fun buildMatteBitmap(
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
  ): ImageBitmap?

  suspend fun exportCutoutPng(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
    fileNamePrefix: String,
  ): Result<String>

  suspend fun readUriBytes(uriString: String): ByteArray?
}
