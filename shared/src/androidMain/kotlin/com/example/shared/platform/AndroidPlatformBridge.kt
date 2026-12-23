package com.example.shared.platform

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.SampleSubject
import com.example.shared.model.TextSampleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class AndroidPlatformBridge(
  private val context: Context,
  private val sampleDrawableMap: Map<String, Int>,
  private val textSampleDrawableMap: Map<String, Int> = emptyMap(),
) : PlatformBridge {

  override val platformName: String = "Android ${Build.VERSION.RELEASE}"
  override val multiplatformTargetsSummary: String =
    "Compose Multiplatform · Android (Active) · iOS (Vision) · macOS (Desktop)"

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
      val resId = sampleDrawableMap[sampleId] ?: sampleDrawableMap.values.first()
      context.resources.openRawResource(resId).use { it.readBytes() }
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
      val resId = textSampleDrawableMap[sampleId]
      if (resId != null) {
        context.resources.openRawResource(resId).use { it.readBytes() }
      } else {
        generateBilingualPosterBytes()
      }
    }
  }

  private fun generateBilingualPosterBytes(): ByteArray {
    val w = 960
    val h = 720
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(0xFFF7F2E7.toInt(), 0xFFEBE2D1.toInt()),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    val accentCardPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A2236.toInt()
      }
    canvas.drawRoundRect(72f, 84f, w - 72f, 248f, 28f, 28f, accentCardPaint)

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2EE6A6.toInt()
        textSize = 62f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText("AI 视觉实验室", w / 2f, 186f, titlePaint)

    val darkHeadline =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF161D2E.toInt()
        textSize = 54f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText("ONNX STUDIO 2026", w / 2f, 354f, darkHeadline)

    val subPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3E4B68.toInt()
        textSize = 40f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText("智能文本边界检测与编辑", w / 2f, 456f, subPaint)

    val priceBadgePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE05A47.toInt()
      }
    canvas.drawRoundRect(250f, 520f, w - 250f, 628f, 54f, 54f, priceBadgePaint)

    val pricePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 46f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText("限时特惠 ¥99.00", w / 2f, 590f, pricePaint)

    return ByteArrayOutputStream().use { bos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 95, bos)
      bmp.recycle()
      bos.toByteArray()
    }
  }

  override suspend fun decodeImageBitmap(imageBytes: ByteArray): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      decodeBoundedBitmap(imageBytes, maxDimension = 2048)?.asImageBitmap()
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
      composeCutoutBitmap(sourceBytes, matte, threshold, softness, backdropColor)?.asImageBitmap()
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

      val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      bmp.setPixels(pixels, 0, w, 0, 0, w, h)
      bmp.asImageBitmap()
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
        val bitmap =
          composeCutoutBitmap(sourceBytes, matte, threshold, softness, backdropColor)
            ?: error("Unable to composite cutout bitmap.")

        val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
        val pngBytes =
          ByteArrayOutputStream().use { bos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
            bos.toByteArray()
          }
        bitmap.recycle()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values =
            ContentValues().apply {
              put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
              put(MediaStore.Images.Media.MIME_TYPE, "image/png")
              put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/ImageStudio",
              )
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
          val resolver = context.contentResolver
          val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: error("Failed to create MediaStore entry.")
          resolver.openOutputStream(uri)?.use { out ->
            out.write(pngBytes)
            out.flush()
          } ?: error("Failed to write PNG stream.")
          values.clear()
          values.put(MediaStore.Images.Media.IS_PENDING, 0)
          resolver.update(uri, values, null, null)
          "Saved to Pictures/ImageStudio/$fileName"
        } else {
          val outDir =
            File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ImageStudio").apply {
              mkdirs()
            }
          val outFile = File(outDir, fileName)
          FileOutputStream(outFile).use { it.write(pngBytes) }
          "Saved to ${outFile.absolutePath}"
        }
      }
    }
  }

  override suspend fun readUriBytes(uriString: String): ByteArray? {
    return withContext(Dispatchers.IO) {
      val uri = Uri.parse(uriString)
      context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }
  }

  private fun composeCutoutBitmap(
    sourceBytes: ByteArray,
    matte: AlphaMatteResult,
    threshold: Float,
    softness: Float,
    backdropColor: Color?,
  ): Bitmap? {
    val srcBitmap = decodeBoundedBitmap(sourceBytes, maxDimension = 2048) ?: return null
    val w = matte.originalWidth
    val h = matte.originalHeight
    val aligned =
      if (srcBitmap.width == w && srcBitmap.height == h) {
        srcBitmap
      } else {
        Bitmap.createScaledBitmap(srcBitmap, w, h, true).also { srcBitmap.recycle() }
      }

    val count = (w * h).coerceAtMost(matte.alphaData.size)
    val pixels = IntArray(count)
    aligned.getPixels(pixels, 0, w, 0, 0, w, h)
    aligned.recycle()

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

    val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    outBitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    return outBitmap
  }

  private fun decodeBoundedBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w / 2 >= maxDimension || h / 2 >= maxDimension) {
      w /= 2
      h /= 2
      sampleSize *= 2
    }

    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }
}
