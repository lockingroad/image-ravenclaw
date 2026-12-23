package com.example.shared.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.shared.model.PreviewDisplayMode
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.roundToInt

@Composable
fun SplitComparisonCanvas(
  originalBitmap: ImageBitmap?,
  cutoutBitmap: ImageBitmap?,
  matteBitmap: ImageBitmap?,
  displayMode: PreviewDisplayMode,
  splitFraction: Float,
  onSplitFractionChange: (Float) -> Unit,
  backdropColor: Color?,
  isSegmenting: Boolean,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  val shape = RoundedCornerShape(22.dp)

  BoxWithConstraints(
    modifier =
      modifier
        .clip(shape)
        .background(studioColors.panelBg)
        .border(1.dp, studioColors.hairline, shape)
        .testTag("comparison_canvas"),
    contentAlignment = Alignment.Center,
  ) {
    val boxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)

    // Background layer (either checkerboard for transparency or chosen solid color)
    if (backdropColor == null) {
      CheckerboardBackground(
        darkColor = studioColors.checkerDark,
        lightColor = studioColors.checkerLight,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(modifier = Modifier.fillMaxSize().background(backdropColor))
    }

    if (originalBitmap == null) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(24.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = studioColors.mintAccent,
          modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Select a sample or pick a photo",
          style = MaterialTheme.typography.titleMedium,
          color = studioColors.textPrimary,
        )
      }
    } else {
      val effectiveSplit =
        if (displayMode == PreviewDisplayMode.SPLIT_WIPE && cutoutBitmap != null) {
          splitFraction.coerceIn(0.05f, 0.95f)
        } else {
          0.5f
        }

      Box(
        modifier =
          Modifier.fillMaxSize()
            .then(
              if (displayMode == PreviewDisplayMode.SPLIT_WIPE && cutoutBitmap != null) {
                Modifier.pointerInput(boxWidthPx) {
                  detectTapGestures { offset ->
                    onSplitFractionChange((offset.x / boxWidthPx).coerceIn(0.05f, 0.95f))
                  }
                }.pointerInput(boxWidthPx) {
                  detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSplitFractionChange((change.position.x / boxWidthPx).coerceIn(0.05f, 0.95f))
                  }
                }
              } else {
                Modifier
              },
            ),
      ) {
        when (displayMode) {
          PreviewDisplayMode.ORIGINAL -> {
            Image(
              bitmap = originalBitmap,
              contentDescription = "Original image",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize(),
            )
          }
          PreviewDisplayMode.CUTOUT -> {
            val target = cutoutBitmap ?: originalBitmap
            Image(
              bitmap = target,
              contentDescription = if (cutoutBitmap != null) "Cutout result" else "Original image",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize(),
            )
          }
          PreviewDisplayMode.ALPHA_MATTE -> {
            val target = matteBitmap ?: originalBitmap
            Image(
              bitmap = target,
              contentDescription = if (matteBitmap != null) "Alpha matte map" else "Original image",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize(),
            )
          }
          PreviewDisplayMode.SPLIT_WIPE -> {
            if (cutoutBitmap == null) {
              Image(
                bitmap = originalBitmap,
                contentDescription = "Original image",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              // Right side: Original image clipped to [effectiveSplit..1]
              Image(
                bitmap = originalBitmap,
                contentDescription = "Original side",
                contentScale = ContentScale.Fit,
                modifier =
                  Modifier.fillMaxSize().drawWithContent {
                    clipRect(left = size.width * effectiveSplit) {
                      this@drawWithContent.drawContent()
                    }
                  },
              )

              // Left side: Cutout image clipped to [0..effectiveSplit]
              Image(
                bitmap = cutoutBitmap,
                contentDescription = "Cutout side",
                contentScale = ContentScale.Fit,
                modifier =
                  Modifier.fillMaxSize().drawWithContent {
                    clipRect(right = size.width * effectiveSplit) {
                      this@drawWithContent.drawContent()
                    }
                  },
              )

              // Luminous split divider + interactive drag handle
              val dividerX = (boxWidthPx * effectiveSplit).roundToInt()
              Box(
                modifier =
                  Modifier.offset { IntOffset(dividerX - 1, 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(
                      Brush.verticalGradient(
                        listOf(
                          studioColors.mintAccent.copy(alpha = 0.35f),
                          studioColors.mintAccent,
                          studioColors.mintAccent.copy(alpha = 0.35f),
                        ),
                      ),
                    ),
              )

              Surface(
                shape = CircleShape,
                color = studioColors.panelBg.copy(alpha = 0.94f),
                shadowElevation = 6.dp,
                modifier =
                  Modifier.offset {
                    IntOffset(dividerX - 18.dp.roundToPx(), 0)
                  }
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .border(1.5.dp, studioColors.mintAccent, CircleShape),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                    contentDescription = "Drag to compare",
                    tint = studioColors.mintAccent,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }

              // Corner labels
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                CanvasBadge(text = "CUTOUT", accent = studioColors.mintAccent)
                CanvasBadge(text = "ORIGINAL", accent = studioColors.textSecondary)
              }
            }
          }
        }
      }
    }

    // Animated ONNX inference scanning overlay
    if (isSegmenting) {
      InferenceScanOverlay(modifier = Modifier.fillMaxSize())
    }
  }
}

@Composable
private fun CheckerboardBackground(
  darkColor: Color,
  lightColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    drawRect(color = darkColor)
    val tilePx = 14.dp.toPx()
    val cols = (size.width / tilePx).toInt() + 1
    val rows = (size.height / tilePx).toInt() + 1
    for (r in 0..rows) {
      for (c in 0..cols) {
        if ((r + c) % 2 == 0) {
          drawRect(
            color = lightColor,
            topLeft = Offset(c * tilePx, r * tilePx),
            size = Size(tilePx, tilePx),
          )
        }
      }
    }
  }
}

@Composable
private fun CanvasBadge(
  text: String,
  accent: Color,
) {
  val studioColors = LocalStudioColors.current
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = studioColors.panelBg.copy(alpha = 0.90f),
    modifier = Modifier.border(1.dp, studioColors.hairline, RoundedCornerShape(8.dp)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun InferenceScanOverlay(modifier: Modifier = Modifier) {
  val studioColors = LocalStudioColors.current
  val transition = rememberInfiniteTransition(label = "scan_line")
  val scanProgress by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "scan_y",
    )

  Box(modifier = modifier.background(studioColors.canvasBg.copy(alpha = 0.72f))) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val y = size.height * scanProgress
      drawRect(
        brush =
          Brush.verticalGradient(
            colors =
              listOf(
                Color.Transparent,
                studioColors.mintAccent.copy(alpha = 0.25f),
                studioColors.mintAccent.copy(alpha = 0.0f),
              ),
            startY = (y - 60f).coerceAtLeast(0f),
            endY = y,
          ),
        topLeft = Offset(0f, (y - 60f).coerceAtLeast(0f)),
        size = Size(size.width, 60f),
      )
      drawLine(
        color = studioColors.mintAccent,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 3f,
      )
    }

    Surface(
      shape = RoundedCornerShape(16.dp),
      color = studioColors.panelBg.copy(alpha = 0.92f),
      modifier =
        Modifier.align(Alignment.Center)
          .border(1.dp, studioColors.mintAccent.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
      ) {
        CircularProgressIndicator(
          color = studioColors.mintAccent,
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = "Running ONNX Cutout...",
          style = MaterialTheme.typography.labelLarge,
          color = studioColors.textPrimary,
        )
      }
    }
  }
}
