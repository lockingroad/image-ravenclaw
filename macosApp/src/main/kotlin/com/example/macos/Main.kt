package com.example.macos

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.shared.engine.MacosModelRepository
import com.example.shared.engine.MacosOnnxSegmentationEngine
import com.example.shared.engine.MacosTextAiEngine
import com.example.shared.model.AppRoute
import com.example.shared.platform.MacosPlatformBridge
import com.example.shared.state.CutoutStudioStateHolder
import com.example.shared.state.TextEditorStateHolder
import com.example.shared.ui.CutoutStudioApp
import com.example.shared.ui.theme.CutoutStudioTheme
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter

fun main() {
  System.setProperty("apple.awt.application.name", "Image Studio")
  System.setProperty("apple.laf.useScreenMenuBar", "true")

  application {
    val scope = rememberCoroutineScope()
    val bridge = remember { MacosPlatformBridge() }
    val repository = remember { MacosModelRepository() }
    val segmentationEngine = remember { MacosOnnxSegmentationEngine() }
    val textEngine = remember { MacosTextAiEngine() }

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

    DisposableEffect(Unit) {
      onDispose {
        cutoutStateHolder.release()
        textStateHolder.release()
      }
    }

    var pickTargetRoute by remember { mutableStateOf(AppRoute.CUTOUT_WORKSPACE) }

    fun openPhotoPicker(route: AppRoute) {
      pickTargetRoute = route
      val selectedPath =
        showMacosFileDialog(
          title = "Select Photo for Image Studio",
          allowedExtensions = setOf("png", "jpg", "jpeg", "webp", "bmp"),
        )
      if (selectedPath != null) {
        when (pickTargetRoute) {
          AppRoute.TEXT_EDITOR -> textStateHolder.loadPickedImageUri(selectedPath)
          else -> cutoutStateHolder.loadPickedImageUri(selectedPath)
        }
      }
    }

    fun openOnnxPicker() {
      val selectedPath =
        showMacosFileDialog(
          title = "Import Local ONNX Model",
          allowedExtensions = setOf("onnx"),
        )
      if (selectedPath != null) {
        cutoutStateHolder.importCustomModel(selectedPath)
      }
    }

    val windowState = rememberWindowState(width = 1180.dp, height = 820.dp)

    Window(
      onCloseRequest = ::exitApplication,
      state = windowState,
      title = "Image Studio · macOS",
    ) {
      MenuBar {
        Menu("File") {
          Item("Import Photo for Cutout...") {
            cutoutStateHolder.openRoute(AppRoute.CUTOUT_WORKSPACE)
            openPhotoPicker(AppRoute.CUTOUT_WORKSPACE)
          }
          Item("Import Photo for Text Edit...") {
            cutoutStateHolder.openRoute(AppRoute.TEXT_EDITOR)
            openPhotoPicker(AppRoute.TEXT_EDITOR)
          }
          Separator()
          Item("Import Local .onnx Model...") {
            openOnnxPicker()
          }
          Item("Open Exports Folder") {
            val exportDir = File(System.getProperty("user.home"), "Pictures/ImageStudio").apply { mkdirs() }
            if (Desktop.isDesktopSupported()) {
              runCatching { Desktop.getDesktop().open(exportDir) }
            }
          }
        }
        Menu("Tools") {
          Item("Home Directory") { cutoutStateHolder.openRoute(AppRoute.HOME) }
          Item("Background Cutout") { cutoutStateHolder.openRoute(AppRoute.CUTOUT_WORKSPACE) }
          Item("Text Detection & Edit") { cutoutStateHolder.openRoute(AppRoute.TEXT_EDITOR) }
          Separator()
          Item("Models Hub") { cutoutStateHolder.openRoute(AppRoute.MODELS) }
          Item("Runtime Inspector") { cutoutStateHolder.openRoute(AppRoute.INSPECT) }
        }
      }

      CutoutStudioTheme {
        CutoutStudioApp(
          stateHolder = cutoutStateHolder,
          textStateHolder = textStateHolder,
          onPickPhoto = { route -> openPhotoPicker(route) },
          onImportLocalOnnx = { openOnnxPicker() },
        )
      }
    }
  }
}

private fun showMacosFileDialog(
  title: String,
  allowedExtensions: Set<String>,
): String? {
  val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
  dialog.filenameFilter = FilenameFilter { _, name ->
    val ext = name.substringAfterLast('.', "").lowercase()
    ext in allowedExtensions
  }
  dialog.isVisible = true
  val dir = dialog.directory ?: return null
  val file = dialog.file ?: return null
  return File(dir, file).absolutePath
}
