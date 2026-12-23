package com.example.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shared.model.AppRoute
import com.example.shared.model.FeatureCategory
import com.example.shared.model.FeatureIconKey
import com.example.shared.model.ImageStudioFeatureRegistry
import com.example.shared.model.StudioFeatureDescriptor
import com.example.shared.state.CutoutStudioUiState
import com.example.shared.state.TextEditorUiState
import com.example.shared.ui.theme.LocalMonoFontFamily
import com.example.shared.ui.theme.LocalStudioColors

@Composable
fun HomeScreen(
  cutoutState: CutoutStudioUiState,
  textState: TextEditorUiState,
  onOpenRoute: (AppRoute) -> Unit,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  val monoFont = LocalMonoFontFamily.current
  val bundledCount =
    cutoutState.installedModels.count { it.isDownloaded && it.spec.bundledAssetPath != null }

  val imageTools = ImageStudioFeatureRegistry.byCategory(FeatureCategory.IMAGE_TOOLS)
  val workspaceTools = ImageStudioFeatureRegistry.byCategory(FeatureCategory.WORKSPACE)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Minimal summary bar (low glare, quiet border)
    item {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = studioColors.panelBg,
        modifier =
          Modifier.fillMaxWidth().border(1.dp, studioColors.hairline, RoundedCornerShape(14.dp)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text =
                if (cutoutState.usesNativeVisionEngine) "Apple Vision Workspace"
                else "Offline ONNX Workspace",
              style = MaterialTheme.typography.titleMedium,
              color = studioColors.textPrimary,
            )
            Text(
              text =
                if (cutoutState.usesNativeVisionEngine) {
                  "Native iOS Vision.framework · On-device processing"
                } else {
                  "$bundledCount built-in models ready · Local processing"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = studioColors.textSecondary,
            )
          }
          Box(
            modifier =
              Modifier.size(10.dp)
                .clip(CircleShape)
                .background(
                  if (cutoutState.activeModelId != null && textState.isModelReady) {
                    Color(0xFF16A34A)
                  } else {
                    studioColors.warning
                  },
                ),
          )
        }
      }
    }

    // Section 1: Extensible Image Editing Tools
    item {
      SectionLabel(
        title = FeatureCategory.IMAGE_TOOLS.title,
        modifier = Modifier.padding(top = 6.dp),
      )
    }

    items(imageTools, key = { it.id }) { feature ->
      val status = resolveFeatureStatus(feature, cutoutState, textState)
      val displayFeature =
        when (feature.route) {
          AppRoute.CUTOUT_WORKSPACE -> feature.copy(modelTag = cutoutState.cutoutEngineTag)
          AppRoute.TEXT_EDITOR -> feature.copy(modelTag = cutoutState.textEngineTag)
          else -> feature
        }
      FeatureDirectoryRow(
        feature = displayFeature,
        statusLabel = status,
        accentColor =
          when (feature.iconKey) {
            FeatureIconKey.CUTOUT -> studioColors.primaryAccent
            FeatureIconKey.TEXT_EDIT -> studioColors.secondaryAccent
            else -> studioColors.textSecondary
          },
        onClick = { onOpenRoute(feature.route) },
      )
    }

    // Section 2: Models & System Utilities
    item {
      SectionLabel(
        title = FeatureCategory.WORKSPACE.title,
        modifier = Modifier.padding(top = 8.dp),
      )
    }

    items(workspaceTools, key = { it.id }) { feature ->
      val status = resolveFeatureStatus(feature, cutoutState, textState)
      FeatureDirectoryRow(
        feature = feature,
        statusLabel = status,
        accentColor = studioColors.textSecondary,
        onClick = { onOpenRoute(feature.route) },
        monoFont = monoFont,
      )
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun SectionLabel(
  title: String,
  modifier: Modifier = Modifier,
) {
  val studioColors = LocalStudioColors.current
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    color = studioColors.textSecondary,
    modifier = modifier.padding(horizontal = 4.dp),
  )
}

@Composable
private fun FeatureDirectoryRow(
  feature: StudioFeatureDescriptor,
  statusLabel: String,
  accentColor: Color,
  onClick: () -> Unit,
  monoFont: androidx.compose.ui.text.font.FontFamily = LocalMonoFontFamily.current,
) {
  val studioColors = LocalStudioColors.current

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = studioColors.cardBg,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, studioColors.hairline, RoundedCornerShape(16.dp))
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag(feature.testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.10f)),
      ) {
        Icon(
          imageVector = featureIcon(feature.iconKey),
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = feature.title,
            style = MaterialTheme.typography.titleMedium,
            color = studioColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = studioColors.cardElevatedBg,
          ) {
            Text(
              text = feature.modelTag,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
              color = studioColors.textSecondary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              maxLines = 1,
            )
          }
        }

        Text(
          text = feature.subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = studioColors.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (statusLabel.isNotBlank()) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
          )
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = "Open ${feature.title}",
        tint = studioColors.textSecondary,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

private fun featureIcon(key: FeatureIconKey): ImageVector =
  when (key) {
    FeatureIconKey.CUTOUT -> Icons.Rounded.AutoFixHigh
    FeatureIconKey.TEXT_EDIT -> Icons.Rounded.TextFields
    FeatureIconKey.MODELS -> Icons.Rounded.Hub
    FeatureIconKey.INSPECTOR -> Icons.Rounded.QueryStats
  }

private fun resolveFeatureStatus(
  feature: StudioFeatureDescriptor,
  cutoutState: CutoutStudioUiState,
  textState: TextEditorUiState,
): String =
  when (feature.route) {
    AppRoute.CUTOUT_WORKSPACE ->
      cutoutState.loadedMetadata?.modelName ?: if (cutoutState.isLoadingModel) "Loading model..." else ""
    AppRoute.TEXT_EDITOR ->
      if (textState.isModelReady) {
        if (cutoutState.usesNativeVisionEngine) "Apple Vision OCR ready" else "DBNet + Reader ready"
      } else if (textState.isLoadingModel) {
        "Initializing..."
      } else {
        ""
      }
    AppRoute.MODELS ->
      if (cutoutState.usesNativeVisionEngine) {
        "System Vision.framework active"
      } else {
        "${cutoutState.installedModels.count { it.isDownloaded }} local models installed"
      }
    AppRoute.INSPECT -> ""
    AppRoute.HOME -> ""
  }
