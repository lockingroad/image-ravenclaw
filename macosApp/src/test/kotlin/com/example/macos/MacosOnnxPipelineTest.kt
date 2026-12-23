package com.example.macos

import com.example.shared.engine.MacosModelRepository
import com.example.shared.engine.MacosOnnxSegmentationEngine
import com.example.shared.engine.MacosTextAiEngine
import com.example.shared.model.BiRefNetCatalog
import com.example.shared.platform.MacosPlatformBridge
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class MacosOnnxPipelineTest {

  @Test
  fun macosBridgeAndOnnxSegmentationWorkEndToEnd() = runTest {
    val bridge = MacosPlatformBridge()
    val samples = bridge.getSampleSubjects()
    assertTrue("Expected default samples including Studio Look", samples.any { it.id == "featured_portrait" })

    val imageBytes = bridge.loadSampleImageBytes("featured_portrait")
    assertTrue("Expected featured portrait sample bytes", imageBytes.isNotEmpty())

    val repo = MacosModelRepository()
    repo.refreshModels()
    val bundled =
      repo.installedModels.value.firstOrNull {
        it.spec.id == BiRefNetCatalog.BUNDLED_MODEL_ID && it.isDownloaded
      }
    assertTrue("Expected bundled silueta.onnx to be resolved for macOS", bundled != null)

    val segEngine = MacosOnnxSegmentationEngine()
    val metaResult =
      segEngine.loadModel(
        modelId = bundled!!.spec.id,
        modelName = bundled.spec.displayName,
        localPath = bundled.localPath,
        outputPick = bundled.spec.outputPick,
      )
    assertTrue("Expected macOS ONNX model load to succeed", metaResult.isSuccess)

    val matte = segEngine.segment(imageBytes, preferredInputSize = 320).getOrThrow()
    assertTrue("Expected positive dimensions", matte.originalWidth > 0 && matte.originalHeight > 0)
    assertTrue("Expected non-empty alpha matte", matte.alphaData.isNotEmpty())
    segEngine.release()

    val textEngine = MacosTextAiEngine()
    val detModel =
      repo.installedModels.value.firstOrNull {
        it.spec.id == BiRefNetCatalog.BUNDLED_TEXT_DET_ID && it.isDownloaded
      }
    val recModel =
      repo.installedModels.value.firstOrNull {
        it.spec.id == BiRefNetCatalog.BUNDLED_TEXT_REC_ID && it.isDownloaded
      }
    assertTrue("Expected bundled text detection model for macOS", detModel != null)
    val textMeta = textEngine.loadModels(detModel!!.localPath, recModel?.localPath)
    assertTrue("Expected macOS text engine load to succeed", textMeta.isSuccess)
    val signageBytes = bridge.loadTextSampleBytes("signage")
    val detected = textEngine.detectTextBoundaries(signageBytes).getOrThrow()
    assertTrue("Expected detected text regions on signage sample", detected.regions.isNotEmpty())
    textEngine.release()
  }
}
