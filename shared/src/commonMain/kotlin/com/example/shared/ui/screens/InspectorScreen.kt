package com.example.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.shared.state.CutoutStudioUiState
import com.example.shared.state.TextEditorUiState
import com.example.shared.ui.theme.LocalMonoFontFamily
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.roundToInt

@Composable
fun InspectorScreen(
  state: CutoutStudioUiState,
  textState: TextEditorUiState? = null,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. ONNX Session Tensor Inspector
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = studioColors.cardBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Terminal,
              contentDescription = null,
              tint = studioColors.mintAccent,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "ONNX Runtime Session",
              style = MaterialTheme.typography.titleMedium,
              color = studioColors.textPrimary,
            )
          }

          val meta = state.loadedMetadata
          if (meta == null) {
            Text(
              text =
                "No ONNX graph loaded yet. Download a BiRefNet V2 model from Model Hub to inspect tensor nodes.",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
          } else {
            InspectorRow("Model", meta.modelName)
            InspectorRow("ORT Version", meta.runtimeVersion, mono = true)
            InspectorRow("Provider", meta.executionProvider, mono = true)
            InspectorRow(
              "File Size",
              "${(meta.fileSizeBytes / (1024f * 1024f)).roundToInt()} MB",
              mono = true,
            )
            InspectorRow(
              "Input Node",
              "${meta.inputName} ${meta.inputShape} (${meta.inputDataType})",
              mono = true,
            )
            InspectorRow(
              "Output Node",
              "${meta.outputName} ${meta.outputShape} (${meta.outputDataType})",
              mono = true,
            )
            InspectorRow(
              "Dynamic Shape",
              if (meta.supportsDynamicResolution) "Supported (multiples of 64)" else "Fixed",
              mono = true,
            )
          }
        }
      }
    }

    // 2. Last Inference Latency Breakdown
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = studioColors.cardBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              tint = studioColors.indigoAccent,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Inference Pipeline Telemetry",
              style = MaterialTheme.typography.titleMedium,
              color = studioColors.textPrimary,
            )
          }

          val metrics = state.lastMetrics
          if (metrics == null) {
            Text(
              text = "Run segmentation on any image to measure preprocessing, ONNX execution, and alpha upsampling latency.",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
          } else {
            val total = metrics.totalMs.coerceAtLeast(1L).toFloat()
            Row(
              modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Box(
                modifier =
                  Modifier.weight((metrics.preprocessMs / total).coerceAtLeast(0.05f))
                    .fillMaxSize()
                    .background(studioColors.textSecondary),
              )
              Box(
                modifier =
                  Modifier.weight((metrics.inferenceMs / total).coerceAtLeast(0.05f))
                    .fillMaxSize()
                    .background(studioColors.primaryAccent),
              )
              Box(
                modifier =
                  Modifier.weight((metrics.postprocessMs / total).coerceAtLeast(0.05f))
                    .fillMaxSize()
                    .background(studioColors.secondaryAccent),
              )
            }
            InspectorRow("Tensor Input", "${metrics.inputWidth} × ${metrics.inputHeight}", mono = true)
            InspectorRow("Matte Output", "${metrics.outputWidth} × ${metrics.outputHeight}", mono = true)
            InspectorRow("Preprocess", "${metrics.preprocessMs} ms", mono = true)
            InspectorRow("ONNX Run", "${metrics.inferenceMs} ms", mono = true)
            InspectorRow("Postprocess", "${metrics.postprocessMs} ms", mono = true)
            InspectorRow("Total Time", "${metrics.totalMs} ms", mono = true)
          }
        }
      }
    }

    // 2b. Text Boundary ONNX Session & Telemetry
    if (textState != null) {
      item {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = studioColors.cardBg,
          modifier =
            Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = studioColors.secondaryAccent,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Text Boundary ONNX (PP-OCRv4)",
                style = MaterialTheme.typography.titleMedium,
                color = studioColors.textPrimary,
              )
            }
            val tMeta = textState.loadedMetadata
            if (tMeta == null) {
              Text(
                text = "PP-OCRv4 DBNet detector not initialized yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = studioColors.textSecondary,
              )
            } else {
              InspectorRow("Detector", tMeta.modelName)
              InspectorRow("Input Node", "${tMeta.inputName} ${tMeta.inputShape}", mono = true)
              InspectorRow("Output Node", "${tMeta.outputName} ${tMeta.outputShape}", mono = true)
            }
            textState.lastMetrics?.let { tm ->
              InspectorRow("Det Input", "${tm.inputWidth} × ${tm.inputHeight}", mono = true)
              InspectorRow("Regions Found", "${textState.regions.size} bounds", mono = true)
              InspectorRow("Det + OCR Time", "${tm.totalMs} ms", mono = true)
            }
          }
        }
      }
    }

    // 3. Compose Multiplatform Architecture Status
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = studioColors.cardBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Devices,
              contentDescription = null,
              tint = studioColors.primaryAccent,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Compose Multiplatform Architecture",
              style = MaterialTheme.typography.titleMedium,
              color = studioColors.textPrimary,
            )
          }
          Text(
            text =
              "All UI screens, comparison canvas, theme tokens, and state holder live inside :shared commonMain for multi-target portability.",
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textSecondary,
          )
          TargetBadgeRow(
            target = "Android (androidMain)",
            status = if (!state.usesNativeVisionEngine) "Active · onnxruntime-android" else "Multiplatform Target · ONNX",
            accent = if (!state.usesNativeVisionEngine) studioColors.primaryAccent else studioColors.textSecondary,
          )
          TargetBadgeRow(
            target = "iOS (iosMain)",
            status = if (state.usesNativeVisionEngine) "Active · Apple Vision.framework" else "Multiplatform Target · Apple Vision",
            accent = if (state.usesNativeVisionEngine) studioColors.primaryAccent else studioColors.secondaryAccent,
          )
          TargetBadgeRow(
            target = "Desktop JVM (desktopMain)",
            status = "Compiled Target · Ready for ORT-JVM",
            accent = studioColors.textSecondary,
          )
          Text(
            text = "Runtime Host: ${state.platformName}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
            color = studioColors.textSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun InspectorRow(
  label: String,
  value: String,
  mono: Boolean = false,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = studioColors.textSecondary,
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style =
        if (mono) MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont)
        else MaterialTheme.typography.labelLarge,
      color = studioColors.textPrimary,
    )
  }
}

@Composable
private fun TargetBadgeRow(
  target: String,
  status: String,
  accent: Color,
) {
  val studioColors = LocalStudioColors.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(studioColors.panelBg)
        .border(1.dp, studioColors.hairline, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = target,
      style = MaterialTheme.typography.labelLarge,
      color = studioColors.textPrimary,
    )
    Text(
      text = status,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
    )
  }
}
