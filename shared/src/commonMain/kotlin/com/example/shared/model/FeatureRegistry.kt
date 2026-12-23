package com.example.shared.model

enum class FeatureCategory(val title: String) {
  IMAGE_TOOLS("Editing Tools"),
  WORKSPACE("Models & Diagnostics"),
}

enum class FeatureIconKey {
  CUTOUT,
  TEXT_EDIT,
  MODELS,
  INSPECTOR,
}

/**
 * Extensible tool descriptor so future ONNX features (e.g., upscaling, inpainting,
 * style transfer) can be registered in one place and rendered uniformly on Home.
 */
data class StudioFeatureDescriptor(
  val id: String,
  val route: AppRoute,
  val title: String,
  val subtitle: String,
  val modelTag: String,
  val category: FeatureCategory,
  val iconKey: FeatureIconKey,
  val testTag: String,
)

object ImageStudioFeatureRegistry {
  val features: List<StudioFeatureDescriptor> =
    listOf(
      StudioFeatureDescriptor(
        id = "background_cutout",
        route = AppRoute.CUTOUT_WORKSPACE,
        title = "Background Cutout",
        subtitle = "Remove backgrounds, refine edges, export transparent PNG",
        modelTag = "Silueta · BiRefNet",
        category = FeatureCategory.IMAGE_TOOLS,
        iconKey = FeatureIconKey.CUTOUT,
        testTag = "entry_cutout_studio",
      ),
      StudioFeatureDescriptor(
        id = "text_boundary_edit",
        route = AppRoute.TEXT_EDITOR,
        title = "Text Detection & Edit",
        subtitle = "Detect text bounds, erase or rewrite copy on image",
        modelTag = "PP-OCRv4 DBNet",
        category = FeatureCategory.IMAGE_TOOLS,
        iconKey = FeatureIconKey.TEXT_EDIT,
        testTag = "entry_text_editor",
      ),
      StudioFeatureDescriptor(
        id = "model_hub",
        route = AppRoute.MODELS,
        title = "ONNX Model Hub",
        subtitle = "Manage bundled offline models or import .onnx files",
        modelTag = "Local ONNX",
        category = FeatureCategory.WORKSPACE,
        iconKey = FeatureIconKey.MODELS,
        testTag = "entry_model_hub",
      ),
      StudioFeatureDescriptor(
        id = "runtime_inspector",
        route = AppRoute.INSPECT,
        title = "Runtime Inspector",
        subtitle = "Inspect active tensor shapes and inference latency",
        modelTag = "Telemetry",
        category = FeatureCategory.WORKSPACE,
        iconKey = FeatureIconKey.INSPECTOR,
        testTag = "entry_inspector",
      ),
    )

  fun byCategory(category: FeatureCategory): List<StudioFeatureDescriptor> =
    features.filter { it.category == category }
}
