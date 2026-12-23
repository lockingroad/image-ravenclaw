package com.example.shared.engine

import androidx.compose.ui.graphics.toArgb
import com.example.shared.model.InpaintMode
import com.example.shared.model.TextAlignOption
import com.example.shared.model.TextRegionEdit
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object MacosTextInpaintRenderer {

  fun sampleRegionPalette(
    image: BufferedImage,
    leftNorm: Float,
    topNorm: Float,
    rightNorm: Float,
    bottomNorm: Float,
  ): Pair<Int, Int> {
    val w = image.width
    val h = image.height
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
      addBgPixel(image.getRGB(x, ry0))
      addBgPixel(image.getRGB(x, ry1))
      x += ringStep
    }
    var y = ry0
    while (y <= ry1) {
      addBgPixel(image.getRGB(rx0, y))
      addBgPixel(image.getRGB(rx1, y))
      y += ringStep
    }

    bgRs.sort()
    bgGs.sort()
    bgBs.sort()
    val medR = if (bgRs.isNotEmpty()) bgRs[bgRs.size / 2] else 240
    val medG = if (bgGs.isNotEmpty()) bgGs[bgGs.size / 2] else 240
    val medB = if (bgBs.isNotEmpty()) bgBs[bgBs.size / 2] else 240
    val bgArgb = (0xFF shl 24) or (medR shl 16) or (medG shl 8) or medB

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
        val c = image.getRGB(px, py)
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
        val avgDist = candidates.first().dist
        if (avgDist < 42) {
          val bgLuma = (medR * 299 + medG * 587 + medB * 114) / 1000
          if (bgLuma > 135) 0xFF141820.toInt() else 0xFFFDFEFF.toInt()
        } else {
          (0xFF shl 24) or ((sumR / topCount) shl 16) or ((sumG / topCount) shl 8) or (sumB / topCount)
        }
      } else {
        0xFF141820.toInt()
      }

    return bgArgb to inkArgb
  }

  fun renderEditedImage(
    sourceImage: BufferedImage,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): BufferedImage {
    val w = sourceImage.width
    val h = sourceImage.height
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    val g2d = out.createGraphics()
    g2d.drawImage(sourceImage, 0, 0, null)

    val activeEdits = edits.filter { it.isModified || it.eraseOnly }
    for (edit in activeEdits) {
      val x0 = (edit.leftNorm * w).roundToInt().coerceIn(0, w - 2)
      val y0 = (edit.topNorm * h).roundToInt().coerceIn(0, h - 2)
      val x1 = (edit.rightNorm * w).roundToInt().coerceIn(x0 + 2, w)
      val y1 = (edit.bottomNorm * h).roundToInt().coerceIn(y0 + 2, h)

      val mode = if (edit.inpaintMode == InpaintMode.SMART_DIFFUSION || defaultInpaintMode == InpaintMode.SMART_DIFFUSION) {
        edit.inpaintMode
      } else {
        edit.inpaintMode
      }
      if (mode == InpaintMode.SMART_DIFFUSION) {
        inpaintRegionDiffusion(out, x0, y0, x1, y1)
      } else {
        fillRegionWithMedianBackdrop(out, g2d, x0, y0, x1, y1, edit.estimatedBgArgb)
      }

      if (!edit.eraseOnly && edit.editedText.isNotBlank()) {
        drawReplacementTypography(g2d, edit, x0, y0, x1, y1)
      }
    }
    g2d.dispose()
    return out
  }

  private fun fillRegionWithMedianBackdrop(
    image: BufferedImage,
    g2d: Graphics2D,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    fallbackBgArgb: Int,
  ) {
    val (bgArgb, _) =
      sampleRegionPalette(
        image = image,
        leftNorm = x0.toFloat() / image.width,
        topNorm = y0.toFloat() / image.height,
        rightNorm = x1.toFloat() / image.width,
        bottomNorm = y1.toFloat() / image.height,
      )
    val useColor = if (bgArgb != 0) bgArgb else fallbackBgArgb
    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2d.color = AwtColor(useColor, true)
    val radius = min((x1 - x0), (y1 - y0)) * 0.24
    g2d.fill(
      RoundRectangle2D.Double(
        x0.toDouble(),
        y0.toDouble(),
        (x1 - x0).toDouble(),
        (y1 - y0).toDouble(),
        radius,
        radius,
      ),
    )
  }

  private fun inpaintRegionDiffusion(
    image: BufferedImage,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
  ) {
    val bmpW = image.width
    val bmpH = image.height
    val collar = 3
    val rx0 = (x0 - collar).coerceAtLeast(0)
    val ry0 = (y0 - collar).coerceAtLeast(0)
    val rx1 = (x1 + collar).coerceAtMost(bmpW)
    val ry1 = (y1 + collar).coerceAtMost(bmpH)

    val patchW = rx1 - rx0
    val patchH = ry1 - ry0
    if (patchW <= collar * 2 || patchH <= collar * 2) return

    val pixels = image.getRGB(rx0, ry0, patchW, patchH, null, 0, patchW)
    val holeLeft = x0 - rx0
    val holeTop = y0 - ry0
    val holeRight = x1 - rx0 - 1
    val holeBottom = y1 - ry0 - 1
    val holeW = (holeRight - holeLeft + 1).coerceAtLeast(1)
    val holeH = (holeBottom - holeTop + 1).coerceAtLeast(1)

    val rBuf = FloatArray(patchW * patchH)
    val gBuf = FloatArray(patchW * patchH)
    val bBuf = FloatArray(patchW * patchH)

    for (i in pixels.indices) {
      val c = pixels[i]
      rBuf[i] = ((c shr 16) and 0xFF).toFloat()
      gBuf[i] = ((c shr 8) and 0xFF).toFloat()
      bBuf[i] = (c and 0xFF).toFloat()
    }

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

          rBuf[idx] =
            (rBuf[row + xm1] + rBuf[row + xp1] + rBuf[rowUp + px] + rBuf[rowDn + px] +
              0.5f * (rBuf[rowUp + xm1] + rBuf[rowUp + xp1] + rBuf[rowDn + xm1] + rBuf[rowDn + xp1])) / 6f
          gBuf[idx] =
            (gBuf[row + xm1] + gBuf[row + xp1] + gBuf[rowUp + px] + gBuf[rowDn + px] +
              0.5f * (gBuf[rowUp + xm1] + gBuf[rowUp + xp1] + gBuf[rowDn + xm1] + gBuf[rowDn + xp1])) / 6f
          bBuf[idx] =
            (bBuf[row + xm1] + bBuf[row + xp1] + bBuf[rowUp + px] + bBuf[rowDn + px] +
              0.5f * (bBuf[rowUp + xm1] + bBuf[rowUp + xp1] + bBuf[rowDn + xm1] + bBuf[rowDn + xp1])) / 6f
        }
      }
    }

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

    image.setRGB(rx0, ry0, patchW, patchH, pixels, 0, patchW)
  }

  private fun drawReplacementTypography(
    g2d: Graphics2D,
    edit: TextRegionEdit,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
  ) {
    val boxW = (x1 - x0).toFloat().coerceAtLeast(8f)
    val boxH = (y1 - y0).toFloat().coerceAtLeast(8f)
    val inkArgb = edit.inkPreset.color?.toArgb() ?: edit.estimatedInkArgb
    val text = edit.editedText.trim()

    g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g2d.color = AwtColor(inkArgb, true)

    val style = if (edit.bold) Font.BOLD else Font.PLAIN
    var fontSize = (boxH * 0.72f * edit.fontScale).coerceIn(10f, 360f)
    var font = Font(Font.SANS_SERIF, style, fontSize.roundToInt())
    g2d.font = font
    var metrics = g2d.fontMetrics
    val maxAvailW = boxW * 0.94f
    val measuredW = metrics.stringWidth(text).toFloat()
    if (measuredW > maxAvailW && measuredW > 1f) {
      val shrink = (maxAvailW / measuredW).coerceAtLeast(0.35f)
      fontSize = (fontSize * shrink).coerceAtLeast(10f)
      font = Font(Font.SANS_SERIF, style, fontSize.roundToInt())
      g2d.font = font
      metrics = g2d.fontMetrics
    }

    val drawW = metrics.stringWidth(text).toFloat()
    val padX = boxW * 0.04f
    val drawX =
      when (edit.align) {
        TextAlignOption.LEFT -> x0 + padX
        TextAlignOption.CENTER -> (x0 + x1) / 2f - drawW / 2f
        TextAlignOption.RIGHT -> x1 - padX - drawW
      }
    val baselineY = (y0 + y1) / 2f + (metrics.ascent - metrics.descent) / 2f

    val oldClip = g2d.clip
    g2d.setClip((x0 - 8).coerceAtLeast(0), (y0 - 8).coerceAtLeast(0), (x1 - x0 + 16), (y1 - y0 + 16))
    g2d.drawString(text, drawX, baselineY)
    g2d.clip = oldClip
  }

  fun saveImageToPictures(image: BufferedImage, fileNamePrefix: String): String {
    val exportDir = File(System.getProperty("user.home"), "Pictures/ImageStudio").apply { mkdirs() }
    val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
    val outFile = File(exportDir, fileName)
    ImageIO.write(image, "png", outFile)
    return "Saved to ${outFile.absolutePath}"
  }
}
