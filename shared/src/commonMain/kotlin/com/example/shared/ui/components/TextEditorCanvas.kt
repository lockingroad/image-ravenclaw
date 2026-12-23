package com.example.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.shared.model.TextPreviewMode
import com.example.shared.model.TextRegionEdit
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun TextEditorCanvas(
  originalBitmap: ImageBitmap?,
  editedBitmap: ImageBitmap?,
  heatmapBitmap: ImageBitmap?,
  previewMode: TextPreviewMode,
  splitFraction: Float,
  onSplitFractionChange: (Float) -> Unit,
  regions: List<TextRegionEdit>,
  selectedRegionId: String?,
  onSelectRegion: (String) -> Unit,
  isBusy: Boolean,
  busyLabel: String,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current

  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .background(studioColors.cardElevatedBg)
        .border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp))
        .pointerInput(originalBitmap, regions, previewMode) {
          detectTapGestures { offset ->
            val bmp = originalBitmap ?: return@detectTapGestures
            val fit = computeFitRect(size.width.toFloat(), size.height.toFloat(), bmp.width.toFloat(), bmp.height.toFloat())
            val normX = (offset.x - fit.left) / fit.width
            val normY = (offset.y - fit.top) / fit.height
            if (normX in 0f..1f && normY in 0f..1f) {
              val hit =
                regions.firstOrNull { reg ->
                  normX in (reg.leftNorm - 0.02f)..(reg.rightNorm + 0.02f) &&
                    normY in (reg.topNorm - 0.02f)..(reg.bottomNorm + 0.02f)
                }
              if (hit != null) {
                onSelectRegion(hit.id)
              }
            }
          }
        }
        .pointerInput(previewMode, editedBitmap) {
          if (previewMode == TextPreviewMode.SPLIT_WIPE && editedBitmap != null) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
              onSplitFractionChange(frac)
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val orig = originalBitmap ?: return@Canvas
      val fit = computeFitRect(size.width, size.height, orig.width.toFloat(), orig.height.toFloat())
      val dstOffset = IntOffset(fit.left.roundToInt(), fit.top.roundToInt())
      val dstSize = IntSize(fit.width.roundToInt().coerceAtLeast(1), fit.height.roundToInt().coerceAtLeast(1))

      when (previewMode) {
        TextPreviewMode.ORIGINAL -> {
          drawImage(image = orig, dstOffset = dstOffset, dstSize = dstSize)
        }
        TextPreviewMode.HEATMAP -> {
          drawImage(image = orig, dstOffset = dstOffset, dstSize = dstSize)
          if (heatmapBitmap != null) {
            drawImage(image = heatmapBitmap, dstOffset = dstOffset, dstSize = dstSize, alpha = 0.78f)
          }
        }
        TextPreviewMode.BOUNDARIES -> {
          drawImage(image = editedBitmap ?: orig, dstOffset = dstOffset, dstSize = dstSize)
        }
        TextPreviewMode.EDITED -> {
          drawImage(image = editedBitmap ?: orig, dstOffset = dstOffset, dstSize = dstSize)
        }
        TextPreviewMode.SPLIT_WIPE -> {
          val after = editedBitmap ?: orig
          val splitX = (size.width * splitFraction).coerceIn(0f, size.width)
          clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
            drawImage(image = orig, dstOffset = dstOffset, dstSize = dstSize)
          }
          clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
            drawImage(image = after, dstOffset = dstOffset, dstSize = dstSize)
          }
          drawLine(
            color = studioColors.mintAccent,
            start = Offset(splitX, 0f),
            end = Offset(splitX, size.height),
            strokeWidth = 3.dp.toPx(),
          )
        }
      }

      // Draw ONNX text boundary overlays in BOUNDARIES and HEATMAP modes (and subtle selected outline in EDITED)
      val showAllBounds =
        previewMode == TextPreviewMode.BOUNDARIES || previewMode == TextPreviewMode.HEATMAP
      regions.forEach { region ->
        val isSelected = region.id == selectedRegionId
        if (!showAllBounds && !isSelected) return@forEach

        val left = fit.left + region.leftNorm * fit.width
        val top = fit.top + region.topNorm * fit.height
        val boxW = region.widthNorm * fit.width
        val boxH = region.heightNorm * fit.height

        val strokeColor =
          when {
            isSelected -> studioColors.primaryAccent
            region.isModified -> studioColors.warning
            else -> studioColors.secondaryAccent
          }
        val fillAlpha = if (isSelected) 0.16f else 0.08f
        drawRect(
          color = strokeColor.copy(alpha = fillAlpha),
          topLeft = Offset(left, top),
          size = Size(boxW, boxH),
        )
        drawRect(
          color = strokeColor,
          topLeft = Offset(left, top),
          size = Size(boxW, boxH),
          style = Stroke(width = if (isSelected) 2.5.dp.toPx() else 1.5.dp.toPx()),
        )
      }
    }

    if (previewMode == TextPreviewMode.SPLIT_WIPE && editedBitmap != null) {
      Surface(
        shape = RoundedCornerShape(50),
        color = studioColors.cardElevatedBg.copy(alpha = 0.92f),
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 12.dp)
            .border(1.dp, studioColors.mintAccent.copy(alpha = 0.5f), RoundedCornerShape(50)),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
          contentDescription = "Drag to compare before and after text editing",
          tint = studioColors.mintAccent,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).size(18.dp),
        )
      }
    }

    if (isBusy) {
      Box(
        modifier = Modifier.fillMaxSize().background(studioColors.canvasBg.copy(alpha = 0.58f)),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = studioColors.mintAccent, strokeWidth = 3.dp)
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = busyLabel,
            style = MaterialTheme.typography.labelLarge,
            color = studioColors.textPrimary,
          )
        }
      }
    }
  }
}

private data class FitRect(val left: Float, val top: Float, val width: Float, val height: Float)

private fun computeFitRect(canvasW: Float, canvasH: Float, imgW: Float, imgH: Float): FitRect {
  if (canvasW <= 0f || canvasH <= 0f || imgW <= 0f || imgH <= 0f) {
    return FitRect(0f, 0f, canvasW, canvasH)
  }
  val scale = min(canvasW / imgW, canvasH / imgH)
  val drawW = imgW * scale
  val drawH = imgH * scale
  val left = (canvasW - drawW) / 2f
  val top = (canvasH - drawH) / 2f
  return FitRect(left, top, drawW, drawH)
}
