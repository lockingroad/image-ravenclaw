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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.shared.model.InpaintMode
import com.example.shared.model.TextAlignOption
import com.example.shared.model.TextInkPreset
import com.example.shared.model.TextPreviewMode
import com.example.shared.model.TextRegionEdit
import com.example.shared.state.TextEditorUiState
import com.example.shared.ui.components.TextEditorCanvas
import com.example.shared.ui.theme.LocalMonoFontFamily
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.roundToInt

@Composable
fun TextEditorScreen(
  state: TextEditorUiState,
  onSelectSample: (String) -> Unit,
  onPickPhoto: () -> Unit,
  onDetectText: () -> Unit,
  onSelectRegion: (String) -> Unit,
  onAddManualRegion: () -> Unit,
  onTextChange: (String) -> Unit,
  onToggleEraseOnly: (Boolean) -> Unit,
  onInpaintModeChange: (InpaintMode) -> Unit,
  onInkPresetChange: (TextInkPreset) -> Unit,
  onAlignChange: (TextAlignOption) -> Unit,
  onFontScaleChange: (Float) -> Unit,
  onToggleBold: () -> Unit,
  onResetRegion: () -> Unit,
  onPreviewModeChange: (TextPreviewMode) -> Unit,
  onSplitChange: (Float) -> Unit,
  onBinaryThresholdChange: (Float) -> Unit,
  onUnclipRatioChange: (Float) -> Unit,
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
    // 1. Sample & Photo Strip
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
              contentColor = studioColors.primaryAccent,
            ),
          modifier = Modifier.height(48.dp).testTag("text_pick_photo_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddPhotoAlternate,
            contentDescription = "Pick photo for text editing",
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
          color = if (selected) studioColors.primaryAccent.copy(alpha = 0.08f) else studioColors.cardBg,
          modifier =
            Modifier.height(48.dp)
              .border(
                width = 1.dp,
                color = if (selected) studioColors.primaryAccent else studioColors.hairline,
                shape = RoundedCornerShape(14.dp),
              )
              .clip(RoundedCornerShape(14.dp))
              .clickable { onSelectSample(sample.id) }
              .testTag("text_sample_${sample.id}"),
        ) {
          Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 14.dp),
          ) {
            Text(
              text = sample.title,
              style = MaterialTheme.typography.labelLarge,
              color = if (selected) studioColors.primaryAccent else studioColors.textPrimary,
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

    // 2. Interactive Text Boundary & Edited Preview Canvas
    TextEditorCanvas(
      originalBitmap = state.originalBitmap,
      editedBitmap = state.editedBitmap,
      heatmapBitmap = state.heatmapBitmap,
      previewMode = state.previewMode,
      splitFraction = state.splitFraction,
      onSplitFractionChange = onSplitChange,
      regions = state.regions,
      selectedRegionId = state.selectedRegionId,
      onSelectRegion = onSelectRegion,
      isBusy = state.isDetecting || state.isRendering,
      busyLabel = if (state.isDetecting) "Running PP-OCRv4 ONNX..." else "Inpainting & Rendering...",
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 240.dp, max = 350.dp)
          .aspectRatio(1.25f, matchHeightConstraintsFirst = false),
    )

    // 3. View Mode Segmented Bar
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(studioColors.panelBg)
          .border(1.dp, studioColors.hairline, RoundedCornerShape(14.dp))
          .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      TextPreviewMode.entries.forEach { mode ->
        val active = state.previewMode == mode
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .background(if (active) studioColors.cardElevatedBg else Color.Transparent)
              .clickable { onPreviewModeChange(mode) }
              .padding(vertical = 8.dp)
              .testTag("text_mode_${mode.name.lowercase()}"),
        ) {
          Text(
            text = mode.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) studioColors.primaryAccent else studioColors.textSecondary,
            maxLines = 1,
          )
        }
      }
    }

    // 4. Primary Action Row: Detect Text (ONNX) + Add Box + Save PNG
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = onDetectText,
        enabled = state.isModelReady && !state.isDetecting && state.originalBitmap != null,
        shape = RoundedCornerShape(16.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = studioColors.primaryAccent,
            contentColor = Color.White,
          ),
        modifier = Modifier.weight(1f).height(52.dp).testTag("detect_text_onnx_button"),
      ) {
        if (state.isDetecting || state.isLoadingModel) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (state.isLoadingModel) "Loading..." else "Detecting...",
            fontWeight = FontWeight.Bold,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.DocumentScanner,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (state.regions.isEmpty()) "Detect Text (ONNX)" else "Re-Detect Bounds",
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedButton(
        onClick = onAddManualRegion,
        enabled = state.originalBitmap != null,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.height(52.dp).testTag("add_manual_box_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = "Add manual text box",
          modifier = Modifier.size(18.dp),
        )
      }

      FilledTonalButton(
        onClick = onExportPng,
        enabled = state.hasEditedRegions && !state.isExporting,
        shape = RoundedCornerShape(16.dp),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = studioColors.cardElevatedBg,
            contentColor = studioColors.textPrimary,
          ),
        modifier = Modifier.height(52.dp).testTag("export_text_png_button"),
      ) {
        if (state.isExporting) {
          CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
          Icon(
            imageVector = Icons.Rounded.SaveAlt,
            contentDescription = "Save edited PNG",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Save")
        }
      }
    }

    // Telemetry Pill
    state.lastMetrics?.let { metrics ->
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = studioColors.panelBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(12.dp)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${state.loadedMetadata?.modelName ?: "Text Bounds"} · ${state.regions.size} bounds",
            style = MaterialTheme.typography.labelLarge,
            color = studioColors.primaryAccent,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = "${metrics.inputWidth}×${metrics.inputHeight} · ${metrics.totalMs} ms",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
            color = studioColors.textSecondary,
          )
        }
      }
    }

    // 5. Detected Regions Chip Selector
    if (state.regions.isNotEmpty()) {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(state.regions, key = { it.id }) { region ->
          val selected = region.id == state.selectedRegionId
          val display =
            when {
              region.eraseOnly -> "[Erased]"
              region.editedText.isNotBlank() -> region.editedText
              else -> region.id
            }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              when {
                selected -> studioColors.mintAccent.copy(alpha = 0.16f)
                region.isModified -> studioColors.warning.copy(alpha = 0.12f)
                else -> studioColors.cardBg
              },
            modifier =
              Modifier.height(42.dp)
                .border(
                  width = 1.dp,
                  color =
                    when {
                      selected -> studioColors.mintAccent
                      region.isModified -> studioColors.warning.copy(alpha = 0.5f)
                      else -> studioColors.hairline
                    },
                  shape = RoundedCornerShape(12.dp),
                )
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectRegion(region.id) },
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 12.dp),
            ) {
              Text(
                text = display,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) studioColors.mintAccent else studioColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "${(region.confidence * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                color = studioColors.textSecondary,
              )
            }
          }
        }
      }
    }

    // 6. Selected Text Region Edit & Inpainting Card
    val selectedRegion = state.selectedRegion
    if (selectedRegion != null) {
      RegionEditorCard(
        region = selectedRegion,
        onTextChange = onTextChange,
        onToggleEraseOnly = onToggleEraseOnly,
        onInpaintModeChange = onInpaintModeChange,
        onInkPresetChange = onInkPresetChange,
        onAlignChange = onAlignChange,
        onFontScaleChange = onFontScaleChange,
        onToggleBold = onToggleBold,
        onResetRegion = onResetRegion,
      )
    } else {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = studioColors.cardBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Run ONNX Text Boundary Detection",
            style = MaterialTheme.typography.titleMedium,
            color = studioColors.textPrimary,
          )
          Text(
            text =
              "Tap 'Detect Text (ONNX)' to run bundled PP-OCRv4 DBNet++ boundary extraction and text reading, then tap any detected text box on the canvas to erase or rewrite it cleanly.",
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textSecondary,
          )
        }
      }
    }

    // 7. DBNet ONNX Boundary Parameters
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
            tint = studioColors.primaryAccent,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "ONNX Boundary Sensitivity (DBNet)",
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
              text = "Probability Threshold",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
            Text(
              text = "${(state.binaryThreshold * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.primaryAccent,
            )
          }
          Slider(
            value = state.binaryThreshold,
            onValueChange = onBinaryThresholdChange,
            valueRange = 0.15f..0.60f,
            colors =
              SliderDefaults.colors(
                thumbColor = studioColors.primaryAccent,
                activeTrackColor = studioColors.primaryAccent,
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
              text = "Boundary Expansion (Unclip)",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
            Text(
              text = "${((state.unclipRatio * 10f).roundToInt() / 10f)}×",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.mintAccent,
            )
          }
          Slider(
            value = state.unclipRatio,
            onValueChange = onUnclipRatioChange,
            valueRange = 1.25f..2.10f,
            colors =
              SliderDefaults.colors(
                thumbColor = studioColors.mintAccent,
                activeTrackColor = studioColors.mintAccent,
                inactiveTrackColor = studioColors.hairline,
              ),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
  }
}

@Composable
private fun RegionEditorCard(
  region: TextRegionEdit,
  onTextChange: (String) -> Unit,
  onToggleEraseOnly: (Boolean) -> Unit,
  onInpaintModeChange: (InpaintMode) -> Unit,
  onInkPresetChange: (TextInkPreset) -> Unit,
  onAlignChange: (TextAlignOption) -> Unit,
  onFontScaleChange: (Float) -> Unit,
  onToggleBold: () -> Unit,
  onResetRegion: () -> Unit,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = studioColors.cardBg,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, studioColors.mintAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Edit Detected Text",
            style = MaterialTheme.typography.titleMedium,
            color = studioColors.textPrimary,
          )
          if (region.recognizedText.isNotBlank()) {
            Text(
              text = "OCR: \"${region.recognizedText}\"",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        IconButton(onClick = onResetRegion, modifier = Modifier.size(48.dp)) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Reset text region",
            tint = studioColors.textSecondary,
          )
        }
      }

      OutlinedTextField(
        value = region.editedText,
        onValueChange = onTextChange,
        enabled = !region.eraseOnly,
        label = { Text("Replacement Text") },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = studioColors.mintAccent,
            unfocusedBorderColor = studioColors.hairline,
            focusedTextColor = studioColors.textPrimary,
            unfocusedTextColor = studioColors.textPrimary,
            focusedLabelColor = studioColors.mintAccent,
            unfocusedLabelColor = studioColors.textSecondary,
          ),
        modifier = Modifier.fillMaxWidth().testTag("text_replacement_input"),
      )

      // Erase Only Switch + Inpaint Mode Chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.DeleteSweep,
            contentDescription = null,
            tint = studioColors.warning,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Erase Text Only",
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textPrimary,
          )
        }
        Switch(
          checked = region.eraseOnly,
          onCheckedChange = onToggleEraseOnly,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = studioColors.primaryAccent,
            ),
          modifier = Modifier.testTag("erase_text_only_switch"),
        )
      }

      // Inpainting Algorithm Toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        InpaintMode.entries.forEach { mode ->
          val active = region.inpaintMode == mode
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (active) studioColors.indigoAccent.copy(alpha = 0.18f) else studioColors.panelBg,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .border(
                  1.dp,
                  if (active) studioColors.indigoAccent else studioColors.hairline,
                  RoundedCornerShape(10.dp),
                )
                .clip(RoundedCornerShape(10.dp))
                .clickable { onInpaintModeChange(mode) },
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier.padding(vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                tint = if (active) studioColors.indigoAccent else studioColors.textSecondary,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) studioColors.indigoAccent else studioColors.textSecondary,
              )
            }
          }
        }
      }

      if (!region.eraseOnly) {
        // Ink Swatches
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          TextInkPreset.entries.forEach { preset ->
            val selected = region.inkPreset == preset
            val dotColor = preset.color ?: Color(region.estimatedInkArgb)
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier =
                Modifier.clip(RoundedCornerShape(10.dp))
                  .clickable { onInkPresetChange(preset) }
                  .padding(4.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(34.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) studioColors.mintAccent else studioColors.hairline,
                      shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
              ) {
                if (preset == TextInkPreset.AUTO) {
                  Text(
                    text = "A",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = studioColors.mintAccent,
                  )
                }
              }
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) studioColors.mintAccent else studioColors.textSecondary,
              )
            }
          }
        }

        // Alignment + Bold + Font Scale
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextAlignOption.entries.forEach { align ->
            val selected = region.align == align
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) studioColors.mintAccent.copy(alpha = 0.16f) else studioColors.panelBg,
              modifier =
                Modifier.weight(1f)
                  .minimumInteractiveComponentSize()
                  .border(
                    1.dp,
                    if (selected) studioColors.mintAccent else studioColors.hairline,
                    RoundedCornerShape(10.dp),
                  )
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onAlignChange(align) },
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                  text = align.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) studioColors.mintAccent else studioColors.textSecondary,
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (region.bold) studioColors.mintAccent.copy(alpha = 0.16f) else studioColors.panelBg,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .border(
                  1.dp,
                  if (region.bold) studioColors.mintAccent else studioColors.hairline,
                  RoundedCornerShape(10.dp),
                )
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleBold),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.FormatBold,
                contentDescription = "Toggle bold text",
                tint = if (region.bold) studioColors.mintAccent else studioColors.textSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Font Size Scale",
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
            Text(
              text = "${(region.fontScale * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.mintAccent,
            )
          }
          Slider(
            value = region.fontScale,
            onValueChange = onFontScaleChange,
            valueRange = 0.55f..1.80f,
            colors =
              SliderDefaults.colors(
                thumbColor = studioColors.mintAccent,
                activeTrackColor = studioColors.mintAccent,
                inactiveTrackColor = studioColors.hairline,
              ),
          )
        }
      }
    }
  }
}
