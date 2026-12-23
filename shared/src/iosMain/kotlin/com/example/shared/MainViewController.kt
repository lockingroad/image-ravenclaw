package com.example.shared

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.ComposeUIViewController
import com.example.shared.engine.IosModelRepository
import com.example.shared.engine.IosVisionSegmentationEngine
import com.example.shared.engine.IosVisionTextAiEngine
import com.example.shared.model.AppRoute
import com.example.shared.platform.IosNativeVisionHost
import com.example.shared.platform.IosPlatformBridge
import com.example.shared.state.CutoutStudioStateHolder
import com.example.shared.state.TextEditorStateHolder
import com.example.shared.ui.CutoutStudioApp
import com.example.shared.ui.theme.CutoutStudioTheme
import platform.UIKit.UIViewController

fun MainViewController(nativeHost: IosNativeVisionHost): UIViewController =
  ComposeUIViewController {
    val scope = rememberCoroutineScope()
    val bridge = remember(nativeHost) { IosPlatformBridge(nativeHost) }
    val repository = remember { IosModelRepository() }
    val segmentationEngine = remember(nativeHost) { IosVisionSegmentationEngine(nativeHost) }
    val textEngine = remember(nativeHost) { IosVisionTextAiEngine(nativeHost) }

    val cutoutStateHolder =
      remember {
        CutoutStudioStateHolder(
          scope = scope,
          engine = segmentationEngine,
          modelRepository = repository,
          platformBridge = bridge,
        )
      }
    val textStateHolder =
      remember {
        TextEditorStateHolder(
          scope = scope,
          textEngine = textEngine,
          modelRepository = repository,
          platformBridge = bridge,
        )
      }

    CutoutStudioTheme {
      CutoutStudioApp(
        stateHolder = cutoutStateHolder,
        textStateHolder = textStateHolder,
        onPickPhoto = { targetRoute ->
          nativeHost.launchPhotoPicker { bytes ->
            if (bytes != null) {
              val token = "ios_picked_${targetRoute.name}"
              bridge.cachePickedBytes(token, bytes)
              when (targetRoute) {
                AppRoute.TEXT_EDITOR -> textStateHolder.loadPickedImageUri(token)
                else -> cutoutStateHolder.loadPickedImageUri(token)
              }
            }
          }
        },
        onImportLocalOnnx = {},
      )
    }
  }
