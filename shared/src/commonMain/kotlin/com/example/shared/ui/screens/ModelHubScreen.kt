package com.example.shared.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InstalledModelInfo
import com.example.shared.model.ModelArchitectureTag
import com.example.shared.state.CutoutStudioUiState
import com.example.shared.ui.theme.LocalMonoFontFamily
import com.example.shared.ui.theme.LocalStudioColors
import kotlin.math.roundToInt

@Composable
fun ModelHubScreen(
  state: CutoutStudioUiState,
  onDownloadModel: (BiRefNetModelSpec) -> Unit,
  onCancelDownload: () -> Unit,
  onLoadModel: (InstalledModelInfo) -> Unit,
  onDeleteModel: (String) -> Unit,
  onImportLocalOnnx: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = studioColors.cardElevatedBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(20.dp)),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Memory,
              contentDescription = null,
              tint = studioColors.mintAccent,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (state.usesNativeVisionEngine) "iOS Vision Engine Hub"
                else "Offline & Open-Source ONNX Hub",
              style = MaterialTheme.typography.titleLarge,
              color = studioColors.textPrimary,
            )
          }
          Text(
            text =
              if (state.usesNativeVisionEngine) {
                "On iOS, background cutout uses Apple's native Vision framework (VNGenerateForegroundInstanceMaskRequest) and Neural Engine — no ONNX files or downloads required."
              } else {
                "Silueta Studio Matting (42 MB) is built directly into the app for zero-download, crash-free offline inference. You can also load optional BiRefNet Lite models or import a local .onnx file."
              },
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textSecondary,
          )
          if (!state.usesNativeVisionEngine) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
              onClick = onImportLocalOnnx,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_local_onnx_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Import Local .onnx File")
            }
          }
        }
      }
    }

    items(state.installedModels, key = { it.spec.id }) { item ->
      val isActive = state.activeModelId == item.spec.id
      val dlState = state.downloadState
      val isAnotherDownloading =
        dlState is DownloadState.Downloading && dlState.modelId != item.spec.id

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) studioColors.panelBg else studioColors.cardBg,
        modifier =
          Modifier.fillMaxWidth()
            .border(
              width = if (isActive) 1.5.dp else 1.dp,
              color = if (isActive) studioColors.mintAccent else studioColors.hairline,
              shape = RoundedCornerShape(18.dp),
            )
            .testTag("model_card_${item.spec.id}"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val tagColor =
                when (item.spec.architecture) {
                  ModelArchitectureTag.BUNDLED_OFFLINE -> studioColors.primaryAccent
                  ModelArchitectureTag.BIREFNET_LITE -> studioColors.secondaryAccent
                  ModelArchitectureTag.TEXT_DETECTION -> studioColors.primaryAccent
                  ModelArchitectureTag.TEXT_RECOGNITION -> studioColors.secondaryAccent
                  ModelArchitectureTag.APPLE_VISION -> studioColors.secondaryAccent
                  ModelArchitectureTag.CUSTOM -> studioColors.textSecondary
                }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = tagColor.copy(alpha = 0.16f),
              ) {
                Text(
                  text = item.spec.architecture.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = tagColor,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
              if (item.spec.isRecommended) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = studioColors.warning.copy(alpha = 0.16f),
                ) {
                  Text(
                    text = "Recommended",
                    style = MaterialTheme.typography.labelSmall,
                    color = studioColors.warning,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }

            val sizeText =
              if (item.isDownloaded && item.fileSizeBytes > 0L) {
                "${(item.fileSizeBytes / (1024f * 1024f)).roundToInt()} MB"
              } else {
                "~${item.spec.approxSizeMb} MB"
              }
            Text(
              text = sizeText,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.textSecondary,
            )
          }

          Text(
            text = item.spec.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = studioColors.textPrimary,
          )
          Text(
            text = item.spec.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = studioColors.textSecondary,
          )
          Text(
            text =
              if (item.spec.architecture == ModelArchitectureTag.APPLE_VISION) {
                "Framework: ${item.spec.repoId}"
              } else {
                "HF Repo: ${item.spec.repoId}"
              },
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
            color = studioColors.textSecondary.copy(alpha = 0.8f),
          )

          if (dlState is DownloadState.Downloading && dlState.modelId == item.spec.id) {
            val mbRead = dlState.bytesRead / (1024f * 1024f)
            val mbTotal = dlState.totalBytes / (1024f * 1024f)
            val pct = (dlState.progress * 100f).roundToInt()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              LinearProgressIndicator(
                progress = { dlState.progress },
                color = studioColors.mintAccent,
                trackColor = studioColors.hairline,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${mbRead.roundToInt()} / ${mbTotal.roundToInt()} MB ($pct%)",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                  color = studioColors.mintAccent,
                )
                FilledTonalButton(
                  onClick = onCancelDownload,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.height(36.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel download",
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Cancel")
                }
              }
            }
          } else if (item.isDownloaded) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val isTextEngineModel =
                item.spec.architecture == ModelArchitectureTag.TEXT_DETECTION ||
                  item.spec.architecture == ModelArchitectureTag.TEXT_RECOGNITION ||
                  item.spec.id == "apple_vision_text"
              if (isActive || isTextEngineModel) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color =
                    if (isTextEngineModel) studioColors.secondaryAccent.copy(alpha = 0.12f)
                    else studioColors.primaryAccent.copy(alpha = 0.12f),
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = null,
                      tint = if (isTextEngineModel) studioColors.secondaryAccent else studioColors.primaryAccent,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = if (isTextEngineModel) "Active in Text Editor" else "Active Session",
                      style = MaterialTheme.typography.labelLarge,
                      color = if (isTextEngineModel) studioColors.secondaryAccent else studioColors.primaryAccent,
                    )
                  }
                }
              } else {
                Button(
                  onClick = { onLoadModel(item) },
                  enabled = !state.isLoadingModel,
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = studioColors.indigoAccent,
                      contentColor = Color.White,
                    ),
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  if (state.isLoadingModel) {
                    CircularProgressIndicator(
                      color = Color.White,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(16.dp),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Model", fontWeight = FontWeight.SemiBold)
                  }
                }
              }

              if (item.spec.bundledAssetPath == null) {
                IconButton(
                  onClick = { onDeleteModel(item.spec.id) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${item.spec.displayName}",
                    tint = studioColors.textSecondary,
                  )
                }
              }
            }
          } else {
            Button(
              onClick = { onDownloadModel(item.spec) },
              enabled = !isAnotherDownloading && !state.isLoadingModel,
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = studioColors.primaryAccent,
                  contentColor = Color.White,
                ),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("download_${item.spec.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Download & Load", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
