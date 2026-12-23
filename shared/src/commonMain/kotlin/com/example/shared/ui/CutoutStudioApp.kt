package com.example.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shared.model.AppRoute
import com.example.shared.model.StudioTab
import com.example.shared.state.CutoutStudioStateHolder
import com.example.shared.state.CutoutStudioUiState
import com.example.shared.state.TextEditorStateHolder
import com.example.shared.state.TextEditorUiState
import com.example.shared.ui.screens.HomeScreen
import com.example.shared.ui.screens.InspectorScreen
import com.example.shared.ui.screens.ModelHubScreen
import com.example.shared.ui.screens.StudioWorkspaceScreen
import com.example.shared.ui.screens.TextEditorScreen
import com.example.shared.ui.theme.LocalStudioColors

@Composable
fun CutoutStudioApp(
  stateHolder: CutoutStudioStateHolder,
  textStateHolder: TextEditorStateHolder,
  onPickPhoto: (AppRoute) -> Unit,
  onImportLocalOnnx: () -> Unit,
) {
  val state by stateHolder.uiState.collectAsState()
  val textState by textStateHolder.uiState.collectAsState()
  val studioColors = LocalStudioColors.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.statusMessage, state.errorMessage) {
    val msg = state.errorMessage ?: state.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      stateHolder.clearNotifications()
    }
  }

  LaunchedEffect(textState.statusMessage, textState.errorMessage) {
    val msg = textState.errorMessage ?: textState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      textStateHolder.clearNotifications()
    }
  }

  val showTopLevelNav = !state.currentRoute.isSecondary

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(studioColors.canvasBg)) {
    val isExpanded = maxWidth >= 720.dp

    Scaffold(
      containerColor = studioColors.canvasBg,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = {
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.navigationBarsPadding(),
        ) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = studioColors.textPrimary,
            contentColor = Color.White,
            actionColor = Color(0xFF93C5FD),
            shape = RoundedCornerShape(12.dp),
          )
        }
      },
      bottomBar = {
        if (!isExpanded && showTopLevelNav) {
          StudioBottomBar(
            selectedTab = state.selectedTab,
            onSelectTab = stateHolder::selectTab,
          )
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding(),
      ) {
        if (isExpanded && showTopLevelNav) {
          StudioSideRail(
            selectedTab = state.selectedTab,
            onSelectTab = stateHolder::selectTab,
          )
        }

        Column(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          StudioHeaderBar(
            state = state,
            textState = textState,
            onNavigateBack = { stateHolder.navigateBack() },
          )

          Box(
            modifier =
              Modifier.weight(1f)
                .fillMaxWidth()
                .widthIn(max = 820.dp)
                .let { mod ->
                  if (state.currentRoute.isSecondary) mod.navigationBarsPadding() else mod
                },
          ) {
            when (state.currentRoute) {
              AppRoute.HOME ->
                HomeScreen(
                  cutoutState = state,
                  textState = textState,
                  onOpenRoute = stateHolder::openRoute,
                )
              AppRoute.CUTOUT_WORKSPACE ->
                StudioWorkspaceScreen(
                  state = state,
                  onSelectSample = stateHolder::selectSample,
                  onPickPhoto = { onPickPhoto(AppRoute.CUTOUT_WORKSPACE) },
                  onRunSegmentation = stateHolder::runSegmentation,
                  onLoadBundledModel = stateHolder::loadBundledModel,
                  onOpenModelsTab = { stateHolder.openRoute(AppRoute.MODELS) },
                  onDisplayModeChange = stateHolder::setDisplayMode,
                  onSplitChange = stateHolder::setSplitFraction,
                  onBackdropChange = stateHolder::setBackdrop,
                  onThresholdChange = stateHolder::setThreshold,
                  onSoftnessChange = stateHolder::setSoftness,
                  onResolutionChange = stateHolder::setPreferredResolution,
                  onExportPng = stateHolder::exportCutout,
                )
              AppRoute.TEXT_EDITOR ->
                TextEditorScreen(
                  state = textState,
                  onSelectSample = textStateHolder::selectSample,
                  onPickPhoto = { onPickPhoto(AppRoute.TEXT_EDITOR) },
                  onDetectText = textStateHolder::detectTextBoundaries,
                  onSelectRegion = textStateHolder::selectRegion,
                  onAddManualRegion = textStateHolder::addManualRegion,
                  onTextChange = textStateHolder::updateSelectedText,
                  onToggleEraseOnly = textStateHolder::toggleEraseOnly,
                  onInpaintModeChange = textStateHolder::setRegionInpaintMode,
                  onInkPresetChange = textStateHolder::setRegionInkPreset,
                  onAlignChange = textStateHolder::setRegionAlign,
                  onFontScaleChange = textStateHolder::setRegionFontScale,
                  onToggleBold = textStateHolder::toggleRegionBold,
                  onResetRegion = textStateHolder::resetSelectedRegion,
                  onPreviewModeChange = textStateHolder::setPreviewMode,
                  onSplitChange = textStateHolder::setSplitFraction,
                  onBinaryThresholdChange = textStateHolder::setBinaryThreshold,
                  onUnclipRatioChange = textStateHolder::setUnclipRatio,
                  onExportPng = textStateHolder::exportEditedPng,
                )
              AppRoute.MODELS ->
                ModelHubScreen(
                  state = state,
                  onDownloadModel = { spec -> stateHolder.downloadModel(spec) },
                  onCancelDownload = stateHolder::cancelDownload,
                  onLoadModel = stateHolder::loadInstalledModel,
                  onDeleteModel = stateHolder::deleteModel,
                  onImportLocalOnnx = onImportLocalOnnx,
                )
              AppRoute.INSPECT ->
                InspectorScreen(
                  state = state,
                  textState = textState,
                )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudioHeaderBar(
  state: CutoutStudioUiState,
  textState: TextEditorUiState,
  onNavigateBack: () -> Unit,
) {
  val studioColors = LocalStudioColors.current
  val isSecondary = state.currentRoute.isSecondary

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      if (isSecondary) {
        IconButton(
          onClick = onNavigateBack,
          modifier =
            Modifier.size(44.dp)
              .clip(CircleShape)
              .background(studioColors.panelBg)
              .border(1.dp, studioColors.hairline, CircleShape)
              .testTag("secondary_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to Home",
            tint = studioColors.textPrimary,
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
      }

      Column {
        Text(
          text = if (isSecondary) state.currentRoute.title else "Image Studio",
          style = MaterialTheme.typography.headlineMedium,
          color = studioColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            when (state.currentRoute) {
              AppRoute.TEXT_EDITOR ->
                if (state.usesNativeVisionEngine) "Apple Vision Text · Inpainting"
                else "PP-OCRv4 DBNet · Text Inpainting"
              AppRoute.CUTOUT_WORKSPACE ->
                if (state.usesNativeVisionEngine) "Apple Vision · Foreground Mask"
                else "Silueta / BiRefNet ONNX Matting"
              else ->
                if (state.usesNativeVisionEngine) "Apple Vision · Compose Multiplatform"
                else "On-device ONNX · Offline Tools"
            },
          style = MaterialTheme.typography.labelSmall,
          color = studioColors.textSecondary,
        )
      }
    }

    val (badgeReady, badgeText) =
      when (state.currentRoute) {
        AppRoute.TEXT_EDITOR ->
          textState.isModelReady to
            if (textState.isModelReady) {
              if (state.usesNativeVisionEngine) "Apple Vision" else "PP-OCRv4"
            } else {
              "Loading"
            }
        else -> {
          val activeMeta = state.loadedMetadata
          (activeMeta != null) to (activeMeta?.modelName ?: "No Model")
        }
      }

    Surface(
      shape = RoundedCornerShape(50),
      color = studioColors.panelBg,
      modifier = Modifier.border(1.dp, studioColors.hairline, RoundedCornerShape(50)),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Box(
          modifier =
            Modifier.size(7.dp)
              .clip(CircleShape)
              .background(if (badgeReady) Color(0xFF16A34A) else studioColors.warning),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = studioColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.widthIn(max = 128.dp),
        )
      }
    }
  }
}

@Composable
private fun StudioBottomBar(
  selectedTab: StudioTab,
  onSelectTab: (StudioTab) -> Unit,
) {
  val studioColors = LocalStudioColors.current
  Column {
    HorizontalDivider(thickness = 1.dp, color = studioColors.hairline)
    NavigationBar(
      containerColor = studioColors.panelBg,
      contentColor = studioColors.textPrimary,
      modifier = Modifier.navigationBarsPadding(),
    ) {
      StudioTab.entries.forEach { tab ->
        val selected = selectedTab == tab
        NavigationBarItem(
          selected = selected,
          onClick = { onSelectTab(tab) },
          icon = {
            Icon(
              imageVector = tabIcon(tab, selected),
              contentDescription = tab.label,
            )
          },
          label = { Text(tab.label) },
          colors =
            NavigationBarItemDefaults.colors(
              selectedIconColor = studioColors.primaryAccent,
              selectedTextColor = studioColors.primaryAccent,
              indicatorColor = studioColors.primaryAccent.copy(alpha = 0.10f),
              unselectedIconColor = studioColors.textSecondary,
              unselectedTextColor = studioColors.textSecondary,
            ),
          modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
private fun StudioSideRail(
  selectedTab: StudioTab,
  onSelectTab: (StudioTab) -> Unit,
) {
  val studioColors = LocalStudioColors.current
  NavigationRail(
    containerColor = studioColors.panelBg,
    contentColor = studioColors.textPrimary,
    modifier = Modifier.fillMaxHeight().navigationBarsPadding(),
  ) {
    Spacer(modifier = Modifier.weight(0.1f))
    StudioTab.entries.forEach { tab ->
      val selected = selectedTab == tab
      NavigationRailItem(
        selected = selected,
        onClick = { onSelectTab(tab) },
        icon = {
          Icon(
            imageVector = tabIcon(tab, selected),
            contentDescription = tab.label,
          )
        },
        label = { Text(tab.label) },
        colors =
          NavigationRailItemDefaults.colors(
            selectedIconColor = studioColors.primaryAccent,
            selectedTextColor = studioColors.primaryAccent,
            indicatorColor = studioColors.primaryAccent.copy(alpha = 0.10f),
            unselectedIconColor = studioColors.textSecondary,
            unselectedTextColor = studioColors.textSecondary,
          ),
        modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
      )
    }
    Spacer(modifier = Modifier.weight(1f))
  }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) =
  when (tab) {
    StudioTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    StudioTab.MODELS -> if (selected) Icons.Rounded.Hub else Icons.Outlined.Hub
    StudioTab.INSPECT -> if (selected) Icons.Rounded.QueryStats else Icons.Outlined.QueryStats
  }
