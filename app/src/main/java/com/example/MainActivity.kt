package com.example

import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.shared.engine.AndroidBiRefNetOnnxEngine
import com.example.shared.engine.AndroidModelRepository
import com.example.shared.engine.AndroidTextAiEngine
import com.example.shared.model.AppRoute
import com.example.shared.platform.AndroidPlatformBridge
import com.example.shared.state.CutoutStudioStateHolder
import com.example.shared.state.TextEditorStateHolder
import com.example.shared.ui.CutoutStudioApp
import com.example.shared.ui.theme.CutoutStudioTheme

class CutoutStudioAndroidViewModel(application: Application) : AndroidViewModel(application) {
  private val engine = AndroidBiRefNetOnnxEngine()
  private val textEngine = AndroidTextAiEngine(application)
  private val repository = AndroidModelRepository(application)
  private val bridge =
    AndroidPlatformBridge(
      context = application,
      sampleDrawableMap =
        mapOf(
          "featured_portrait" to R.drawable.img_sample_featured_portrait,
          "portrait" to R.drawable.img_sample_portrait_1796714350556,
          "product" to R.drawable.img_sample_product_1796714350697,
          "cat" to R.drawable.img_sample_cat_1796714352318,
        ),
      textSampleDrawableMap =
        mapOf(
          "signage" to R.drawable.img_sample_signage_1796726063358,
        ),
    )

  val stateHolder =
    CutoutStudioStateHolder(
      scope = viewModelScope,
      engine = engine,
      modelRepository = repository,
      platformBridge = bridge,
    )

  val textStateHolder =
    TextEditorStateHolder(
      scope = viewModelScope,
      textEngine = textEngine,
      modelRepository = repository,
      platformBridge = bridge,
    )

  override fun onCleared() {
    super.onCleared()
    stateHolder.release()
    textStateHolder.release()
  }
}

class MainActivity : ComponentActivity() {

  private val displayFont = FontFamily(Font(R.font.space_grotesk))
  private val bodyFont = FontFamily(Font(R.font.plus_jakarta_sans))
  private val monoFont = FontFamily(Font(R.font.jetbrains_mono))

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
    )
    setContent {
      val vm: CutoutStudioAndroidViewModel = viewModel()
      val stateHolder = vm.stateHolder
      val textStateHolder = vm.textStateHolder
      val uiState by stateHolder.uiState.collectAsState()
      var pickTargetRoute by remember { mutableStateOf(AppRoute.CUTOUT_WORKSPACE) }

      val photoPickerLauncher =
        rememberLauncherForActivityResult(
          contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
          if (uri != null) {
            when (pickTargetRoute) {
              AppRoute.TEXT_EDITOR -> textStateHolder.loadPickedImageUri(uri.toString())
              else -> stateHolder.loadPickedImageUri(uri.toString())
            }
          }
        }

      val onnxPickerLauncher =
        rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
          if (uri != null) {
            stateHolder.importCustomModel(uri.toString())
          }
        }

      BackHandler(enabled = uiState.currentRoute != AppRoute.HOME) {
        stateHolder.navigateBack()
      }

      CutoutStudioTheme(
        displayFontFamily = displayFont,
        bodyFontFamily = bodyFont,
        monoFontFamily = monoFont,
      ) {
        CutoutStudioApp(
          stateHolder = stateHolder,
          textStateHolder = textStateHolder,
          onPickPhoto = { targetRoute ->
            pickTargetRoute = targetRoute
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          onImportLocalOnnx = {
            onnxPickerLauncher.launch(arrayOf("*/*"))
          },
        )
      }
    }
  }
}
