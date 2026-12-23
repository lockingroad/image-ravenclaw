package com.example.shared.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import com.example.shared.model.InpaintMode
import com.example.shared.model.TextAlignOption
import com.example.shared.model.TextRegionEdit
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object AndroidTextInpaintRenderer {

  fun sampleRegionPalette(
    bitmap: Bitmap,
    leftNorm: Float,
    topNorm: Float,
    rightNorm: Float,
    bottomNorm: Float,
  ): Pair<Int, Int> {
    val w = bitmap.width
    val h = bitmap.height
    val x0 = (leftNorm * w).roundToInt().coerceIn(0, w - 1)
    val y0 = (topNorm * h).roundToInt().coerceIn(0, h - 1)
    val x1 = (rightNorm * w).roundToInt().coerceIn(x0 + 1, w)
    val y1 = (bottomNorm * h).roundToInt().coerceIn(y0 + 1, h)

    val ringStep = max(1, min(x1 - x0, y1 - y0) / 24)
    val margin = 4
    val rx0 = (x0 - margin).coerceAtLeast(0)
    val ry0 = (y0 - margin).coerceAtLeast(0)
    val rx1 = (x1 + margin).coerceAtMost(w - 1)
    val ry1 = (y1 + margin).coerceAtMost(h - 1)

    val bgRs = ArrayList<Int>(64)
    val bgGs = ArrayList<Int>(64)
    val bgBs = ArrayList<Int>(64)

    fun addBgPixel(px: Int) {
      bgRs.add((px shr 16) and 0xFF)
      bgGs.add((px shr 8) and 0xFF)
      bgBs.add(px and 0xFF)
    }

    var x = rx0
    while (x <= rx1) {
      addBgPixel(bitmap.getPixel(x, ry0))
      addBgPixel(bitmap.getPixel(x, ry1))
      x += ringStep
    }
    var y = ry0
    while (y <= ry1) {
      addBgPixel(bitmap.getPixel(rx0, y))
      addBgPixel(bitmap.getPixel(rx1, y))
      y += ringStep
    }

    bgRs.sort()
    bgGs.sort()
    bgBs.sort()
    val medR = if (bgRs.isNotEmpty()) bgRs[bgRs.size / 2] else 240
    val medG = if (bgGs.isNotEmpty()) bgGs[bgGs.size / 2] else 240
    val medB = if (bgBs.isNotEmpty()) bgBs[bgBs.size / 2] else 240
    val bgArgb = (0xFF shl 24) or (medR shl 16) or (medG shl 8) or medB

    // Find interior pixels with highest color distance from sampled border background -> likely text ink
    val boxW = (x1 - x0).coerceAtLeast(1)
    val boxH = (y1 - y0).coerceAtLeast(1)
    val sampleCols = min(40, boxW)
    val sampleRows = min(20, boxH)
    val stepX = max(1, boxW / sampleCols)
    val stepY = max(1, boxH / sampleRows)

    data class DistPixel(val dist: Int, val r: Int, val g: Int, val b: Int)
    val candidates = ArrayList<DistPixel>(sampleCols * sampleRows)
    var py = y0 + max(0, boxH / 8)
    val endY = (y1 - boxH / 8).coerceAtLeast(py + 1)
    while (py < endY) {
      var px = x0 + max(0, boxW / 16)
      val endX = (x1 - boxW / 16).coerceAtLeast(px + 1)
      while (px < endX) {
        val c = bitmap.getPixel(px, py)
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val dist = abs(r - medR) + abs(g - medG) + abs(b - medB)
        candidates.add(DistPixel(dist, r, g, b))
        px += stepX
      }
      py += stepY
    }

    val inkArgb =
      if (candidates.isNotEmpty()) {
        candidates.sortByDescending { it.dist }
        val topCount = (candidates.size / 6).coerceIn(1, 24)
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (i in 0 until topCount) {
          sumR += candidates[i].r
          sumG += candidates[i].g
          sumB += candidates[i].b
        }
        val avgR = sumR / topCount
        val avgG = sumG / topCount
        val avgB = sumB / topCount
        val avgDist = candidates.first().dist
        if (avgDist < 42) {
          val bgLuma = (medR * 299 + medG * 587 + medB * 114) / 1000
          if (bgLuma > 135) 0xFF141820.toInt() else 0xFFFDFEFF.toInt()
        } else {
          (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
        }
      } else {
        0xFF141820.toInt()
      }

    return bgArgb to inkArgb
  }

  fun renderEditedBitmap(
    sourceBitmap: Bitmap,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): Bitmap {
    val out = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val w = out.width
    val h = out.height

    val activeEdits = edits.filter { it.isModified || it.eraseOnly }
    for (edit in activeEdits) {
      val x0 = (edit.leftNorm * w).roundToInt().coerceIn(0, w - 2)
      val y0 = (edit.topNorm * h).roundToInt().coerceIn(0, h - 2)
      val x1 = (edit.rightNorm * w).roundToInt().coerceIn(x0 + 2, w)
      val y1 = (edit.bottomNorm * h).roundToInt().coerceIn(y0 + 2, h)

      val mode = edit.inpaintMode
      if (mode == InpaintMode.SMART_DIFFUSION || defaultInpaintMode == InpaintMode.SMART_DIFFUSION && edit.inpaintMode == InpaintMode.SMART_DIFFUSION) {
        if (mode == InpaintMode.SMART_DIFFUSION) {
          inpaintRegionDiffusion(out, x0, y0, x1, y1)
        } else {
          fillRegionWithMedianBackdrop(out, x0, y0, x1, y1, edit.estimatedBgArgb)
        }
      } else {
        fillRegionWithMedianBackdrop(out, x0, y0, x1, y1, edit.estimatedBgArgb)
      }

      if (!edit.eraseOnly && edit.editedText.isNotBlank()) {
        drawReplacementTypography(canvas, edit, x0, y0, x1, y1)
      }
    }
    return out
  }

  private fun fillRegionWithMedianBackdrop(
    bitmap: Bitmap,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    fallbackBgArgb: Int,
  ) {
    val (bgArgb, _) =
      sampleRegionPalette(
        bitmap = bitmap,
        leftNorm = x0.toFloat() / bitmap.width,
        topNorm = y0.toFloat() / bitmap.height,
        rightNorm = x1.toFloat() / bitmap.width,
        bottomNorm = y1.toFloat() / bitmap.height,
      )
    val useColor = if (bgArgb != 0) bgArgb else fallbackBgArgb
    val canvas = Canvas(bitmap)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = useColor
        style = Paint.Style.FILL
      }
    val radius = min((x1 - x0), (y1 - y0)) * 0.12f
    canvas.drawRoundRect(
      x0.toFloat(),
      y0.toFloat(),
      x1.toFloat(),
      y1.toFloat(),
      radius,
      radius,
      paint,
    )
  }

  /**
   * Boundary-guided harmonic diffusive inpainting:
   * 1. Reads a 3px collar surrounding [x0, y0, x1, y1] from the bitmap.
   * 2. Initializes interior via bidirectional inverse-distance interpolation from top/bottom/left/right
   *    collar pixels so gradients & shadows carry smoothly across the region.
   * 3. Runs 18 iterative 8-neighbor Laplace smoothing passes inside the patch.
   * 4. Feathers the outer 2px seam so edited edges blend seamlessly into paper, wood, or gradients.
   */
  private fun inpaintRegionDiffusion(
    bitmap: Bitmap,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
  ) {
    val bmpW = bitmap.width
    val bmpH = bitmap.height
    val collar = 3
    val rx0 = (x0 - collar).coerceAtLeast(0)
    val ry0 = (y0 - collar).coerceAtLeast(0)
    val rx1 = (x1 + collar).coerceAtMost(bmpW)
    val ry1 = (y1 + collar).coerceAtMost(bmpH)

    val patchW = rx1 - rx0
    val patchH = ry1 - ry0
    if (patchW <= collar * 2 || patchH <= collar * 2) return

    val pixels = IntArray(patchW * patchH)
    bitmap.getPixels(pixels, 0, patchW, rx0, ry0, patchW, patchH)

    val holeLeft = x0 - rx0
    val holeTop = y0 - ry0
    val holeRight = x1 - rx0 - 1
    val holeBottom = y1 - ry0 - 1
    val holeW = (holeRight - holeLeft + 1).coerceAtLeast(1)
    val holeH = (holeBottom - holeTop + 1).coerceAtLeast(1)

    val rBuf = FloatArray(patchW * patchH)
    val gBuf = FloatArray(patchW * patchH)
    val bBuf = FloatArray(patchW * patchH)
    val isHole = BooleanArray(patchW * patchH)

    for (py in 0 until patchH) {
      for (px in 0 until patchW) {
        val idx = py * patchW + px
        val c = pixels[idx]
        rBuf[idx] = ((c shr 16) and 0xFF).toFloat()
        gBuf[idx] = ((c shr 8) and 0xFF).toFloat()
        bBuf[idx] = (c and 0xFF).toFloat()
        isHole[idx] = px in holeLeft..holeRight && py in holeTop..holeBottom
      }
    }

    // 1. Directional bidirectional boundary initialization
    for (py in holeTop..holeBottom) {
      val vFrac = (py - holeTop + 0.5f) / holeH.toFloat()
      val topIdx = (holeTop - 1).coerceAtLeast(0) * patchW
      val botIdx = (holeBottom + 1).coerceAtMost(patchH - 1) * patchW
      val leftC = pixels[py * patchW + (holeLeft - 1).coerceAtLeast(0)]
      val rightC = pixels[py * patchW + (holeRight + 1).coerceAtMost(patchW - 1)]

      for (px in holeLeft..holeRight) {
        val hFrac = (px - holeLeft + 0.5f) / holeW.toFloat()
        val topC = pixels[topIdx + px]
        val botC = pixels[botIdx + px]

        val dTop = py - holeTop + 1f
        val dBot = holeBottom - py + 1f
        val dLeft = px - holeLeft + 1f
        val dRight = holeRight - px + 1f

        val wVert = 1f / min(dTop, dBot)
        val wHoriz = 1f / min(dLeft, dRight)
        val wSum = wVert + wHoriz

        val vR = ((topC shr 16) and 0xFF) * (1f - vFrac) + ((botC shr 16) and 0xFF) * vFrac
        val vG = ((topC shr 8) and 0xFF) * (1f - vFrac) + ((botC shr 8) and 0xFF) * vFrac
        val vB = (topC and 0xFF) * (1f - vFrac) + (botC and 0xFF) * vFrac

        val hR = ((leftC shr 16) and 0xFF) * (1f - hFrac) + ((rightC shr 16) and 0xFF) * hFrac
        val hG = ((leftC shr 8) and 0xFF) * (1f - hFrac) + ((rightC shr 8) and 0xFF) * hFrac
        val hB = (leftC and 0xFF) * (1f - hFrac) + (rightC and 0xFF) * hFrac

        val idx = py * patchW + px
        rBuf[idx] = (vR * wVert + hR * wHoriz) / wSum
        gBuf[idx] = (vG * wVert + hG * wHoriz) / wSum
        bBuf[idx] = (vB * wVert + hB * wHoriz) / wSum
      }
    }

    // 2. Multi-pass 8-neighbor Laplace diffusion (forward + backward Gauss-Seidel sweep)
    val passes = 18
    for (iter in 0 until passes) {
      val forward = iter % 2 == 0
      val yRange = if (forward) (holeTop..holeBottom) else (holeBottom downTo holeTop)
      val xRange = if (forward) (holeLeft..holeRight) else (holeRight downTo holeLeft)
      for (py in yRange) {
        val row = py * patchW
        val rowUp = (py - 1).coerceAtLeast(0) * patchW
        val rowDn = (py + 1).coerceAtMost(patchH - 1) * patchW
        for (px in xRange) {
          val xm1 = (px - 1).coerceAtLeast(0)
          val xp1 = (px + 1).coerceAtMost(patchW - 1)
          val idx = row + px

          val sumR =
            rBuf[row + xm1] + rBuf[row + xp1] + rBuf[rowUp + px] + rBuf[rowDn + px] +
              0.5f * (rBuf[rowUp + xm1] + rBuf[rowUp + xp1] + rBuf[rowDn + xm1] + rBuf[rowDn + xp1])
          val sumG =
            gBuf[row + xm1] + gBuf[row + xp1] + gBuf[rowUp + px] + gBuf[rowDn + px] +
              0.5f * (gBuf[rowUp + xm1] + gBuf[rowUp + xp1] + gBuf[rowDn + xm1] + gBuf[rowDn + xp1])
          val sumB =
            bBuf[row + xm1] + bBuf[row + xp1] + bBuf[rowUp + px] + bBuf[rowDn + px] +
              0.5f * (bBuf[rowUp + xm1] + bBuf[rowUp + xp1] + bBuf[rowDn + xm1] + bBuf[rowDn + xp1])

          rBuf[idx] = sumR / 6f
          gBuf[idx] = sumG / 6f
          bBuf[idx] = sumB / 6f
        }
      }
    }

    // 3. Write back with 2px boundary feathering
    for (py in holeTop..holeBottom) {
      val dEdgeY = min(py - holeTop, holeBottom - py)
      for (px in holeLeft..holeRight) {
        val dEdgeX = min(px - holeLeft, holeRight - px)
        val dEdge = min(dEdgeX, dEdgeY)
        val blend =
          when {
            dEdge >= 2 -> 1f
            dEdge == 1 -> 0.85f
            else -> 0.55f
          }
        val idx = py * patchW + px
        val orig = pixels[idx]
        val oR = (orig shr 16) and 0xFF
        val oG = (orig shr 8) and 0xFF
        val oB = orig and 0xFF

        val nR = (oR * (1f - blend) + rBuf[idx] * blend).roundToInt().coerceIn(0, 255)
        val nG = (oG * (1f - blend) + gBuf[idx] * blend).roundToInt().coerceIn(0, 255)
        val nB = (oB * (1f - blend) + bBuf[idx] * blend).roundToInt().coerceIn(0, 255)
        pixels[idx] = (0xFF shl 24) or (nR shl 16) or (nG shl 8) or nB
      }
    }

    bitmap.setPixels(pixels, 0, patchW, rx0, ry0, patchW, patchH)
  }

  private fun drawReplacementTypography(
    canvas: Canvas,
    edit: TextRegionEdit,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
  ) {
    val boxW = (x1 - x0).toFloat().coerceAtLeast(8f)
    val boxH = (y1 - y0).toFloat().coerceAtLeast(8f)
    val inkColor = edit.inkPreset.color?.toArgb() ?: edit.estimatedInkArgb

    val paint =
      TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = inkColor
        typeface =
          Typeface.create(
            Typeface.SANS_SERIF,
            if (edit.bold) Typeface.BOLD else Typeface.NORMAL,
          )
        textSize = (boxH * 0.72f * edit.fontScale).coerceIn(10f, 360f)
        textAlign =
          when (edit.align) {
            TextAlignOption.LEFT -> Paint.Align.LEFT
            TextAlignOption.CENTER -> Paint.Align.CENTER
            TextAlignOption.RIGHT -> Paint.Align.RIGHT
          }
      }

    // Fit long replacement strings gracefully inside box width
    val text = edit.editedText.trim()
    val maxAvailW = boxW * 0.94f
    var measuredW = paint.measureText(text)
    if (measuredW > maxAvailW && measuredW > 1f) {
      val shrink = (maxAvailW / measuredW).coerceAtLeast(0.35f)
      paint.textSize = (paint.textSize * shrink).coerceAtLeast(10f)
      measuredW = paint.measureText(text)
    }

    val bounds = Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    val centerY = (y0 + y1) / 2f
    val baselineY = centerY - bounds.exactCenterY()

    val padX = boxW * 0.04f
    val anchorX =
      when (edit.align) {
        TextAlignOption.LEFT -> x0 + padX
        TextAlignOption.CENTER -> (x0 + x1) / 2f
        TextAlignOption.RIGHT -> x1 - padX
      }

    canvas.save()
    canvas.clipRect(x0.toFloat() - 8f, y0.toFloat() - 8f, x1.toFloat() + 8f, y1.toFloat() + 8f)
    canvas.drawText(text, anchorX, baselineY, paint)
    canvas.restore()
  }

  fun saveEditedBitmapToGallery(
    context: Context,
    bitmap: Bitmap,
    fileNamePrefix: String,
  ): String {
    val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
    val pngBytes =
      ByteArrayOutputStream().use { bos ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
        bos.toByteArray()
      }

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
