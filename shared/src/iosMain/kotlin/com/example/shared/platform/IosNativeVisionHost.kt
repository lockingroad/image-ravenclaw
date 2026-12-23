package com.example.shared.platform

data class IosVisionMaskPayload(
  val originalWidth: Int,
  val originalHeight: Int,
  val alphaData: FloatArray,
  val preprocessMs: Long,
  val inferenceMs: Long,
  val postprocessMs: Long,
  val inputWidth: Int,
  val inputHeight: Int,
)

data class IosVisionTextBox(
  val id: String,
  val leftNorm: Float,
  val topNorm: Float,
  val rightNorm: Float,
  val bottomNorm: Float,
  val confidence: Float,
  val recognizedText: String,
  val estimatedBgArgb: Int,
  val estimatedInkArgb: Int,
)

data class IosVisionTextPayload(
  val imageWidth: Int,
  val imageHeight: Int,
  val boxes: List<IosVisionTextBox>,
  val preprocessMs: Long,
  val inferenceMs: Long,
  val postprocessMs: Long,
)

data class IosTextEditInstruction(
  val id: String,
  val leftNorm: Float,
  val topNorm: Float,
  val rightNorm: Float,
  val bottomNorm: Float,
  val editedText: String,
  val eraseOnly: Boolean,
  val useSmartDiffusion: Boolean,
  val alignIndex: Int,
  val fontScale: Float,
  val bold: Boolean,
  val inkArgb: Int,
  val bgArgb: Int,
)

/**
 * Implemented in Swift inside iosApp/ using Apple's native Vision, CoreImage,
 * PhotosUI, and CoreGraphics frameworks.
 */
interface IosNativeVisionHost {
  fun loadSampleImageBytes(sampleId: String): ByteArray

  fun runVisionForegroundCutout(imageBytes: ByteArray): IosVisionMaskPayload?

  fun composeCutoutPng(
    sourceBytes: ByteArray,
    width: Int,
    height: Int,
    alphaData: FloatArray,
    threshold: Float,
    softness: Float,
    hasBackdropColor: Boolean,
    backdropArgb: Int,
  ): ByteArray?

  fun composeMattePng(
    width: Int,
    height: Int,
    alphaData: FloatArray,
    threshold: Float,
    softness: Float,
  ): ByteArray?

  fun detectTextWithVision(
    imageBytes: ByteArray,
    runRecognition: Boolean,
  ): IosVisionTextPayload?

  fun renderEditedTextPng(
    sourceBytes: ByteArray,
    edits: List<IosTextEditInstruction>,
  ): ByteArray?

  fun renderTextHeatmapPng(
    width: Int,
    height: Int,
    boxes: List<IosVisionTextBox>,
  ): ByteArray?

  fun savePngToPhotos(pngBytes: ByteArray, fileNamePrefix: String): String

  fun launchPhotoPicker(onPickedBytes: (ByteArray?) -> Unit)
}
