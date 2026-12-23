package com.example.shared.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.example.shared.engine.MacosOnnxSegmentationEngine
import com.example.shared.engine.MacosTextInpaintRenderer
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.SampleSubject
import com.example.shared.model.TextSampleItem
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage

class MacosPlatformBridge : PlatformBridge {

  override val platformName: String =
    "${System.getProperty("os.name") ?: "macOS"} ${System.getProperty("os.version") ?: ""} (${System.getProperty("os.arch") ?: "arm64"})".trim()

  override val multiplatformTargetsSummary: String =
    "Compose Multiplatform · macOS Desktop (Active) · Android (ONNX) · iOS (Vision)"

  override fun getSampleSubjects(): List<SampleSubject> =
    listOf(
      SampleSubject(
        id = "featured_portrait",
        title = "Studio Look",
        subtitle = "Default custom photo",
      ),
      SampleSubject(
        id = "portrait",
        title = "Portrait",
        subtitle = "Rim-lit hair strands",
      ),
      SampleSubject(
        id = "product",
        title = "Headphones",
        subtitle = "Product silhouette",
      ),
      SampleSubject(
        id = "cat",
        title = "Tabby Cat",
        subtitle = "Fine fur & whiskers",
      ),
    )

  override suspend fun loadSampleImageBytes(sampleId: String): ByteArray {
    return withContext(Dispatchers.IO) {
      val resourceFileName =
        when (sampleId) {
          "featured_portrait" -> "img_sample_featured_portrait.jpg"
          "portrait" -> "img_sample_portrait.jpg"
          "product" -> "img_sample_product.jpg"
          "cat" -> "img_sample_cat.jpg"
          else -> "img_sample_featured_portrait.jpg"
        }

      loadResourceOrFallbackBytes(
        classpathPath = "samples/$resourceFileName",
        fallbackFiles =
          listOf(
            "macosApp/src/main/resources/samples/$resourceFileName",
            "app/src/main/res/drawable/${fallbackAndroidName(sampleId)}",
          ),
      ) ?: generateFallbackSamplePng()
    }
  }

  override fun getTextSamples(): List<TextSampleItem> =
    listOf(
      TextSampleItem(
        id = "signage",
        title = "Cafe Menu",
        subtitle = "Real photo signage",
      ),
      TextSampleItem(
        id = "bilingual_poster",
        title = "CN/EN Poster",
        subtitle = "Bilingual promo card",
      ),
    )

  override suspend fun loadTextSampleBytes(sampleId: String): ByteArray {
    return withContext(Dispatchers.IO) {
      if (sampleId == "signage") {
        loadResourceOrFallbackBytes(
          classpathPath = "samples/img_sample_signage.jpg",
          fallbackFiles =
            listOf(
              "macosApp/src/main/resources/samples/img_sample_signage.jpg",
              "app/src/main/res/drawable/img_sample_signage_1796726063358.jpg",
            ),
        ) ?: generateBilingualPosterBytes()
      } else {
        generateBilingualPosterBytes()
      }
    }
  }

  private fun fallbackAndroidName(sampleId: String): String =
    when (sampleId) {
      "featured_portrait" -> "img_sample_featured_portrait.jpg"
      "portrait" -> "img_sample_portrait_1796714350556.jpg"
      "product" -> "img_sample_product_1796714350697.jpg"
      "cat" -> "img_sample_cat_1796714352318.jpg"
      else -> "img_sample_featured_portrait.jpg"
    }

  private fun loadResourceOrFallbackBytes(
    classpathPath: String,
    fallbackFiles: List<String>,
  ): ByteArray? {
    this::class.java.classLoader?.getResourceAsStream(classpathPath)?.use { return it.readBytes() }
    for (path in fallbackFiles) {
      val f = File(path)
      if (f.exists() && f.isFile) return f.readBytes()
    }
    return null
  }

  private fun generateBilingualPosterBytes(): ByteArray {
    val w = 960
    val h = 720
    val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.color = java.awt.Color(0xF7, 0xF2, 0xE7)
    g.fillRect(0, 0, w, h)
    g.color = java.awt.Color(0x1A, 0x22, 0x36)
    g.fillRoundRect(72, 84, w - 144, 164, 28, 28)
    g.color = java.awt.Color(0x2E, 0xE6, 0xA6)
    g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 56)
    g.drawString("IMAGE STUDIO MAC", 220, 186)
    g.color = java.awt.Color(0x16, 0x1D, 0x2E)
    g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 52)
    g.drawString("ONNX STUDIO 2026", 220, 354)
    g.color = java.awt.Color(0x3E, 0x4B, 0x68)
    g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 38)
    g.drawString("Offline Cutout & Text Edit", 240, 456)
    g.dispose()
    return ByteArrayOutputStream().use { bos ->
      ImageIO.write(img, "png", bos)
      bos.toByteArray()
    }
  }

  private fun generateFallbackSamplePng(): ByteArray {
    val img = BufferedImage(640, 640, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.color = java.awt.Color(0xF4, 0xF5, 0xF7)
    g.fillRect(0, 0, 640, 640)
    g.color = java.awt.Color(0x25, 0x63, 0xEB)
    g.fillOval(160, 140, 320, 360)
    g.dispose()
    return ByteArrayOutputStream().use { bos ->
      ImageIO.write(img, "png", bos)
      bos.toByteArray()
    }
  }

  override suspend fun decodeImageBitmap(imageBytes: ByteArray): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      if (imageBytes.isEmpty()) return@withContext null
      runCatching { SkiaImage.makeFromEncoded(imageBytes).toComposeImageBitmap() }.getOrNull()
    }
  }

  override suspend fun buildCutoutBitmap(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
  ): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      val composed = composeCutoutImage(sourceBytes, matte, threshold, softness, backdropColor)
        ?: return@withContext null
      val bos = ByteArrayOutputStream()
      ImageIO.write(composed, "png", bos)
      runCatching { SkiaImage.makeFromEncoded(bos.toByteArray()).toComposeImageBitmap() }.getOrNull()
    }
  }

  override suspend fun buildMatteBitmap(
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
  ): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      val w = matte.originalWidth
      val h = matte.originalHeight
      val count = (w * h).coerceAtMost(matte.alphaData.size)
      val pixels = IntArray(count)
      val low = (threshold - softness).coerceIn(0f, 1f)
      val high = (threshold + softness).coerceIn(low + 0.001f, 1.001f)
      val invSpan = 1f / (high - low)

      for (i in 0 until count) {
        val raw = matte.alphaData[i]
        val adj =
          if (softness <= 0.002f) {
            if (raw >= threshold) 1f else 0f
          } else {
            ((raw - low) * invSpan).coerceIn(0f, 1f)
          }
        val gray = (adj * 255f + 0.5f).toInt().coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
      }

      val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
      img.setRGB(0, 0, w, h, pixels, 0, w)
      val bos = ByteArrayOutputStream()
      ImageIO.write(img, "png", bos)
      runCatching { SkiaImage.makeFromEncoded(bos.toByteArray()).toComposeImageBitmap() }.getOrNull()
    }
  }

  override suspend fun exportCutoutPng(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
    fileNamePrefix: String,
  ): Result<String> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val composed =
          composeCutoutImage(sourceBytes, matte, threshold, softness, backdropColor)
            ?: error("Unable to composite cutout PNG.")
        MacosTextInpaintRenderer.saveImageToPictures(composed, fileNamePrefix)
      }
    }
  }

  override suspend fun readUriBytes(uriString: String): ByteArray? {
    return withContext(Dispatchers.IO) {
      val file = File(uriString)
      if (file.exists() && file.isFile) file.readBytes() else null
    }
  }

  private fun composeCutoutImage(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
  ): BufferedImage? {
    val srcImg =
      MacosOnnxSegmentationEngine.decodeBoundedBufferedImage(sourceBytes, maxDimension = 2048)
        ?: return null
    val w = matte.originalWidth
    val h = matte.originalHeight
    val aligned =
      if (srcImg.width == w && srcImg.height == h) srcImg
      else MacosOnnxSegmentationEngine.scaleBufferedImage(srcImg, w, h)

    val count = (w * h).coerceAtMost(matte.alphaData.size)
    val pixels = aligned.getRGB(0, 0, w, h, null, 0, w)

    val low = (threshold - softness).coerceIn(0f, 1f)
    val high = (threshold + softness).coerceIn(low + 0.001f, 1.001f)
    val invSpan = 1f / (high - low)

    val bgArgb = backdropColor?.toArgb()
    val bgR = if (bgArgb != null) (bgArgb shr 16) and 0xFF else 0
    val bgG = if (bgArgb != null) (bgArgb shr 8) and 0xFF else 0
    val bgB = if (bgArgb != null) bgArgb and 0xFF else 0

    for (i in 0 until count) {
      val px = pixels[i]
      val rawAlpha = matte.alphaData[i]
      val alpha =
        if (softness <= 0.002f) {
          if (rawAlpha >= threshold) 1f else 0f
        } else {
          ((rawAlpha - low) * invSpan).coerceIn(0f, 1f)
        }

      val fgR = (px shr 16) and 0xFF
      val fgG = (px shr 8) and 0xFF
      val fgB = px and 0xFF

      if (bgArgb == null) {
        val outA = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        pixels[i] = (outA shl 24) or (fgR shl 16) or (fgG shl 8) or fgB
      } else {
        val invA = 1f - alpha
        val outR = (fgR * alpha + bgR * invA + 0.5f).toInt().coerceIn(0, 255)
        val outG = (fgG * alpha + bgG * invA + 0.5f).toInt().coerceIn(0, 255)
        val outB = (fgB * alpha + bgB * invA + 0.5f).toInt().coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
      }
    }

    val outImg = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    outImg.setRGB(0, 0, w, h, pixels, 0, w)
    return outImg
  }
}
