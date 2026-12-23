package com.example.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shared.model.BackdropPreset
import com.example.shared.model.PreviewDisplayMode
import com.example.shared.state.CutoutStudioUiState
import com.example.shared.ui.components.SplitComparisonCanvas
import com.example.shared.ui.theme.LocalMonoFontFamily
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.roundToInt

@Composable
fun StudioWorkspaceScreen(
  state: CutoutStudioUiState,
  onSelectSample: (String) -> Unit,
  onPickPhoto: () -> Unit,
  onRunSegmentation: () -> Unit,
  onLoadBundledModel: () -> Unit,
  onOpenModelsTab: () -> Unit,
  onDisplayModeChange: (PreviewDisplayMode) -> Unit,
  onSplitChange: (Float) -> Unit,
  onBackdropChange: (BackdropPreset) -> Unit,
  onThresholdChange: (Float) -> Unit,
  onSoftnessChange: (Float) -> Unit,
  onResolutionChange: (Int) -> Unit,
  onExportPng: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current
  val scrollState = rememberScrollState()

  Column(
    modifier = modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Sample Strip + Photo Picker
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(vertical = 2.dp),
    ) {
      item {
        FilledTonalButton(
          onClick = onPickPhoto,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = studioColors.cardElevatedBg,
              contentColor = studioColors.mintAccent,
            ),
          modifier = Modifier.height(48.dp).testTag("pick_photo_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddPhotoAlternate,
            contentDescription = "Pick photo from gallery",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Photo")
        }
      }
      items(state.samples, key = { it.id }) { sample ->
        val selected = state.selectedSampleId == sample.id
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (selected) studioColors.mintAccent.copy(alpha = 0.14f) else studioColors.cardBg,
          modifier =
            Modifier.height(48.dp)
              .border(
                width = 1.dp,
                color = if (selected) studioColors.mintAccent else studioColors.hairline,
                shape = RoundedCornerShape(14.dp),
              )
              .clip(RoundedCornerShape(14.dp))
              .clickable { onSelectSample(sample.id) }
              .testTag("sample_${sample.id}"),
        ) {
          Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 14.dp),
          ) {
            Text(
              text = sample.title,
              style = MaterialTheme.typography.labelLarge,
              color = if (selected) studioColors.mintAccent else studioColors.textPrimary,
              maxLines = 1,
            )
            Text(
              text = sample.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = studioColors.textSecondary,
              maxLines = 1,
            )
          }
        }
      }
    }

    // 2. Interactive Split Comparison Canvas
    SplitComparisonCanvas(
      originalBitmap = state.originalBitmap,
      cutoutBitmap = state.cutoutBitmap,
      matteBitmap = state.matteBitmap,
      displayMode = state.displayMode,
      splitFraction = state.splitFraction,
      onSplitFractionChange = onSplitChange,
      backdropColor = state.backdrop.color,
      isSegmenting = state.isSegmenting,
      modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 380.dp).aspectRatio(1.05f, matchHeightConstraintsFirst = false),
    )

    // 3. View Mode Segmented Strip
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(studioColors.panelBg)
          .border(1.dp, studioColors.hairline, RoundedCornerShape(14.dp))
          .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      PreviewDisplayMode.entries.forEach { mode ->
        val active = state.displayMode == mode
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .background(if (active) studioColors.cardElevatedBg else Color.Transparent)
              .clickable { onDisplayModeChange(mode) }
              .padding(vertical = 8.dp)
              .testTag("mode_${mode.name.lowercase()}"),
        ) {
          Text(
            text = mode.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) studioColors.mintAccent else studioColors.textSecondary,
            maxLines = 1,
          )
        }
      }
    }

    // 4. Primary Action Row (Run ONNX Cutout / Initializing / Export)
    if (state.activeModelId == null) {
      NoModelOnboardingCard(
        isLoadingModel = state.isLoadingModel,
        onLoadBundled = onLoadBundledModel,
        onOpenHub = onOpenModelsTab,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onRunSegmentation,
          enabled = !state.isSegmenting && !state.isLoadingModel && state.originalBitmap != null,
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = studioColors.mintAccent,
              contentColor = Color.White,
            ),
          modifier = Modifier.weight(1f).height(52.dp).testTag("run_birefnet_button"),
        ) {
          if (state.isSegmenting) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Segmenting...", fontWeight = FontWeight.Bold)
          } else {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (state.cutoutBitmap == null) "Remove Background" else "Re-Run Cutout",
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        FilledTonalButton(
          onClick = onExportPng,
          enabled = state.cutoutBitmap != null && !state.isExporting && !state.isSegmenting,
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = studioColors.cardElevatedBg,
              contentColor = studioColors.textPrimary,
            ),
          modifier = Modifier.height(52.dp).testTag("export_png_button"),
        ) {
          if (state.isExporting) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
          } else {
            Icon(
              imageVector = Icons.Rounded.SaveAlt,
              contentDescription = "Export PNG",
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save PNG")
          }
        }
      }
    }

    // Latency badge row when metrics exist
    state.lastMetrics?.let { metrics ->
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = studioColors.panelBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(12.dp)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = state.loadedMetadata?.modelName ?: "BiRefNet ONNX",
            style = MaterialTheme.typography.labelLarge,
            color = studioColors.mintAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "${metrics.inputWidth}×${metrics.inputHeight} · ${metrics.totalMs} ms",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
            color = studioColors.textSecondary,
          )
        }
      }
    }

    // 5. Backdrop Swatches
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = studioColors.cardBg,
      modifier =
        Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Backdrop Composite",
          style = MaterialTheme.typography.titleMedium,
          color = studioColors.textPrimary,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          BackdropPreset.entries.forEach { preset ->
            val selected = state.backdrop == preset
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                  .clickable { onBackdropChange(preset) }
                  .padding(4.dp)
                  .testTag("backdrop_${preset.id}"),
            ) {
              Box(
                modifier =
                  Modifier.size(40.dp)
                    .clip(CircleShape)
                    .background(preset.color ?: studioColors.checkerLight)
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) studioColors.mintAccent else studioColors.hairline,
                      shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
              ) {
                if (preset.color == null) {
                  Text(
                    text = "α",
                    style = MaterialTheme.typography.labelLarge,
                    color = studioColors.textPrimary,
                  )
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) studioColors.mintAccent else studioColors.textSecondary,
              )
            }
          }
        }
      }
    }

    // 6. Matte Refinement & Resolution Controls
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = studioColors.cardBg,
      modifier =
        Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = studioColors.indigoAccent,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Matte Refinement",
            style = MaterialTheme.typography.titleMedium,
            color = studioColors.textPrimary,
          )
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Alpha Threshold",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
            Text(
              text = "${(state.threshold * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.mintAccent,
            )
          }
          Slider(
            value = state.threshold,
            onValueChange = onThresholdChange,
            valueRange = 0.10f..0.90f,
            colors =
              SliderDefaults.colors(
                thumbColor = studioColors.mintAccent,
                activeTrackColor = studioColors.mintAccent,
                inactiveTrackColor = studioColors.hairline,
              ),
          )
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Edge Feather",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
            Text(
              text = "${(state.softness * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.indigoAccent,
            )
          }
          Slider(
            value = state.softness,
            onValueChange = onSoftnessChange,
            valueRange = 0f..0.30f,
            colors =
              SliderDefaults.colors(
                thumbColor = studioColors.indigoAccent,
                activeTrackColor = studioColors.indigoAccent,
                inactiveTrackColor = studioColors.hairline,
              ),
          )
        }

        if (state.loadedMetadata?.supportsDynamicResolution == true) {
          Text(
            text = "Dynamic ONNX Input Size",
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textSecondary,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(384, 512, 640, 768).forEach { res ->
              val selected = state.preferredResolution == res
              Surface(
                shape = RoundedCornerShape(10.dp),
                color =
                  if (selected) studioColors.indigoAccent.copy(alpha = 0.18f)
                  else studioColors.panelBg,
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .border(
                      width = 1.dp,
                      color = if (selected) studioColors.indigoAccent else studioColors.hairline,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onResolutionChange(res) },
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(vertical = 8.dp),
                ) {
                  Text(
                    text = "${res}px",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                    color = if (selected) studioColors.indigoAccent else studioColors.textSecondary,
                  )
                }
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
  }
}

@Composable
private fun NoModelOnboardingCard(
  isLoadingModel: Boolean,
  onLoadBundled: () -> Unit,
  onOpenHub: () -> Unit,
) {
  val studioColors = LocalStudioColors.current

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = studioColors.cardBg,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, studioColors.mintAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = if (isLoadingModel) "Loading Built-in ONNX Engine..." else "Built-in ONNX Model Ready",
        style = MaterialTheme.typography.titleMedium,
        color = studioColors.textPrimary,
      )
      Text(
        text =
          "Silueta Studio Matting (42 MB) is bundled inside the app for 100% offline background removal without downloading.",
        style = MaterialTheme.typography.bodyMedium,
        color = studioColors.textSecondary,
      )

      if (isLoadingModel) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          CircularProgressIndicator(
            color = studioColors.mintAccent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Initializing ONNX Runtime session...",
            style = MaterialTheme.typography.labelLarge,
            color = studioColors.mintAccent,
          )
        }
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onLoadBundled,
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = studioColors.mintAccent,
                contentColor = Color.White,
              ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("load_bundled_model_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Load Built-in Model", fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onOpenHub,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(48.dp).testTag("browse_models_button"),
          ) {
            Text("Models")
          }
        }
      }
    }
  }
}
