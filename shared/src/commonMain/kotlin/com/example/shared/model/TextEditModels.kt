package com.example.shared.model

import androidx.compose.ui.graphics.Color

enum class InpaintMode(val label: String) {
  SMART_DIFFUSION("Smart Inpaint"),
  CLEAN_FILL("Solid Fill"),
}

enum class TextAlignOption(val label: String) {
  LEFT("Left"),
  CENTER("Center"),
  RIGHT("Right"),
}

enum class TextPreviewMode(val label: String) {
  EDITED("Edited"),
  SPLIT_WIPE("Split"),
  BOUNDARIES("Bounds"),
  HEATMAP("Heatmap"),
  ORIGINAL("Original"),
}

enum class TextInkPreset(val id: String, val label: String, val color: Color?) {
  AUTO("auto", "Auto Ink", null),
  CHARCOAL("charcoal", "Ink Black", Color(0xFF141820)),
  PURE_WHITE("white", "Pure White", Color(0xFFFDFEFF)),
  MINT("mint", "Mint", Color(0xFF2EE6A6)),
  CORAL("coral", "Coral", Color(0xFFEF4444)),
  AMBER("amber", "Gold", Color(0xFFF59E0B)),
  COBALT("cobalt", "Cobalt", Color(0xFF3B82F6)),
}

data class TextRegionEdit(
  val id: String,
  val leftNorm: Float,
  val topNorm: Float,
  val rightNorm: Float,
  val bottomNorm: Float,
  val confidence: Float,
  val recognizedText: String,
  val editedText: String,
  val eraseOnly: Boolean = false,
  val inpaintMode: InpaintMode = InpaintMode.SMART_DIFFUSION,
  val align: TextAlignOption = TextAlignOption.CENTER,
  val fontScale: Float = 1.0f,
  val bold: Boolean = true,
  val inkPreset: TextInkPreset = TextInkPreset.AUTO,
  val estimatedBgArgb: Int = 0xFFF5F3EC.toInt(),
  val estimatedInkArgb: Int = 0xFF16191F.toInt(),
  val isModified: Boolean = false,
) {
  val widthNorm: Float
    get() = (rightNorm - leftNorm).coerceAtLeast(0.01f)

  val heightNorm: Float
    get() = (bottomNorm - topNorm).coerceAtLeast(0.01f)
}

data class TextDetectionResult(
  val imageWidth: Int,
  val imageHeight: Int,
  val mapWidth: Int,
  val mapHeight: Int,
  val probabilityMap: FloatArray,
  val regions: List<TextRegionEdit>,
  val metrics: InferenceMetrics,
)

data class TextSampleItem(
  val id: String,
  val title: String,
  val subtitle: String,
)
