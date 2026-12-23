package com.example.shared.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.SampleSubject
import com.example.shared.model.TextSampleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.UIKit.UIDevice

class IosPlatformBridge(
  private val nativeHost: IosNativeVisionHost,
) : PlatformBridge {

  override val platformName: String = "iOS ${UIDevice.currentDevice.systemVersion}"
  override val multiplatformTargetsSummary: String =
    "Compose Multiplatform · iOS (Apple Vision Active) · Android (ONNX)"
  override val usesNativeVisionEngine: Boolean = true
  override val cutoutEngineTag: String = "Apple Vision"
  override val textEngineTag: String = "Apple Vision OCR"

  private val uriCache = mutableMapOf<String, ByteArray>()

  fun cachePickedBytes(token: String, bytes: ByteArray) {
    uriCache[token] = bytes
  }

  override fun getSampleSubjects(): List<SampleSubject> =
    listOf(
      SampleSubject(id = "featured_portrait", title = "Studio Look", subtitle = "Default custom photo"),
      SampleSubject(id = "portrait", title = "Portrait", subtitle = "Apple Vision Mask"),
      SampleSubject(id = "product", title = "Headphones", subtitle = "Product silhouette"),
      SampleSubject(id = "cat", title = "Tabby Cat", subtitle = "Subject isolation"),
    )

  override suspend fun loadSampleImageBytes(sampleId: String): ByteArray =
    withContext(Dispatchers.IO) {
      nativeHost.loadSampleImageBytes(sampleId)
    }

  override fun getTextSamples(): List<TextSampleItem> =
    listOf(
      TextSampleItem(id = "signage", title = "Cafe Menu", subtitle = "Real photo signage"),
      TextSampleItem(id = "bilingual_poster", title = "CN/EN Poster", subtitle = "Bilingual promo card"),
    )

  override suspend fun loadTextSampleBytes(sampleId: String): ByteArray =
    withContext(Dispatchers.IO) {
      nativeHost.loadSampleImageBytes(sampleId)
    }

  override suspend fun decodeImageBitmap(imageBytes: ByteArray): ImageBitmap? =
    withContext(Dispatchers.Default) {
      if (imageBytes.isEmpty()) return@withContext null
      runCatching { Image.makeFromEncoded(imageBytes).toComposeImageBitmap() }.getOrNull()
    }

  override suspend fun buildCutoutBitmap(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
  ): ImageBitmap? =
    withContext(Dispatchers.IO) {
      val pngBytes =
        nativeHost.composeCutoutPng(
          sourceBytes = sourceBytes,
          width = matte.originalWidth,
          height = matte.originalHeight,
          alphaData = matte.alphaData,
          threshold = threshold,
          softness = softness,
          hasBackdropColor = backdropColor != null,
          backdropArgb = backdropColor?.toArgb() ?: 0,
        ) ?: return@withContext null
      runCatching { Image.makeFromEncoded(pngBytes).toComposeImageBitmap() }.getOrNull()
    }

  override suspend fun buildMatteBitmap(
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
  ): ImageBitmap? =
    withContext(Dispatchers.IO) {
      val pngBytes =
        nativeHost.composeMattePng(
          width = matte.originalWidth,
          height = matte.originalHeight,
          alphaData = matte.alphaData,
          threshold = threshold,
          softness = softness,
        ) ?: return@withContext null
      runCatching { Image.makeFromEncoded(pngBytes).toComposeImageBitmap() }.getOrNull()
    }

  override suspend fun exportCutoutPng(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
    fileNamePrefix: String,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val pngBytes =
          nativeHost.composeCutoutPng(
            sourceBytes = sourceBytes,
            width = matte.originalWidth,
            height = matte.originalHeight,
            alphaData = matte.alphaData,
            threshold = threshold,
            softness = softness,
            hasBackdropColor = backdropColor != null,
            backdropArgb = backdropColor?.toArgb() ?: 0,
          ) ?: error("Unable to composite cutout PNG.")
        nativeHost.savePngToPhotos(pngBytes, fileNamePrefix)
      }
    }

  override suspend fun readUriBytes(uriString: String): ByteArray? = uriCache[uriString]
}
