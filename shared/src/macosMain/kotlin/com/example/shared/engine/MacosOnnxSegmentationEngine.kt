package com.example.shared.engine

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import ai.onnxruntime.platform.Fp16Conversions
import com.example.shared.model.AlphaMatteResult
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.ModelMetadata
import com.example.shared.model.OutputTensorPick
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.imageio.ImageIO
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MacosOnnxSegmentationEngine : SegmentationEngine {

  private val mutex = Mutex()
  private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

  private var session: OrtSession? = null
  private var loadedMetadata: ModelMetadata? = null
  private var currentModelId: String? = null
  private var currentOutputPick: OutputTensorPick = OutputTensorPick.FIRST

  override val activeModelId: String?
    get() = currentModelId

  override suspend fun loadModel(
    modelId: String,
    modelName: String,
    localPath: String,
    outputPick: OutputTensorPick,
  ): Result<ModelMetadata> {
    return withContext(Dispatchers.IO) {
      mutex.withLock {
        runCatching {
          val file = File(localPath)
          require(file.exists() && file.length() > 0L) {
            "ONNX model file not found at $localPath"
          }

          session?.close()
          session = null
          loadedMetadata = null
          currentModelId = null

          val options =
            OrtSession.SessionOptions().apply {
              setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
              val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
              setIntraOpNumThreads(cores)
            }

          val newSession = env.createSession(localPath, options)
          val inputName =
            newSession.inputNames.firstOrNull()
              ?: error("ONNX model does not expose any input tensor.")
          val inputTensorInfo =
            newSession.inputInfo[inputName]?.info as? TensorInfo
              ?: error("Unsupported input node info for $inputName.")

          val outputName =
            when (outputPick) {
              OutputTensorPick.FIRST -> newSession.outputNames.firstOrNull()
              OutputTensorPick.LAST -> newSession.outputNames.lastOrNull()
            } ?: error("ONNX model does not expose any output tensor.")

          val outputTensorInfo =
            newSession.outputInfo[outputName]?.info as? TensorInfo
              ?: error("Unsupported output node info for $outputName.")

          val inShape = inputTensorInfo.shape.toList()
          val dynamicRes =
            inShape.size >= 4 && (inShape[2] <= 0L || inShape[3] <= 0L)

          val meta =
            ModelMetadata(
              modelName = modelName,
              runtimeVersion = env.version ?: "ONNX Runtime JVM",
              executionProvider = "CPUExecutionProvider (macOS JVM)",
              inputName = inputName,
              inputShape = inShape,
              inputDataType = inputTensorInfo.type.name,
              outputName = outputName,
              outputShape = outputTensorInfo.shape.toList(),
              outputDataType = outputTensorInfo.type.name,
              supportsDynamicResolution = dynamicRes,
              fileSizeBytes = file.length(),
            )

          session = newSession
          loadedMetadata = meta
          currentModelId = modelId
          currentOutputPick = outputPick
          meta
        }
      }
    }
  }

  override suspend fun segment(
    imageBytes: ByteArray,
    preferredInputSize: Int,
  ): Result<AlphaMatteResult> {
    return withContext(Dispatchers.Default) {
      mutex.withLock {
        runCatching {
          val activeSession = session ?: error("No ONNX model loaded.")
          val meta = loadedMetadata ?: error("Model metadata unavailable.")

          val t0 = System.nanoTime()
          val sourceImage =
            decodeBoundedBufferedImage(imageBytes, maxDimension = 1600)
              ?: error("Failed to decode input image.")
          val origW = sourceImage.width
          val origH = sourceImage.height

          val (targetH, targetW) = resolveInputDimensions(meta.inputShape, preferredInputSize)
          val scaledImage = scaleBufferedImage(sourceImage, targetW, targetH)
          val floatBuffer = createNormalizedNchwBuffer(scaledImage, targetW, targetH)

          val inputShape = longArrayOf(1L, 3L, targetH.toLong(), targetW.toLong())
          val isFp16Input = meta.inputDataType == OnnxJavaType.FLOAT16.name
          val inputTensor =
            if (isFp16Input) {
              val fp16Buffer = Fp16Conversions.convertFloatBufferToFp16Buffer(floatBuffer)
              OnnxTensor.createTensor(env, fp16Buffer, inputShape, OnnxJavaType.FLOAT16)
            } else {
              OnnxTensor.createTensor(env, floatBuffer, inputShape)
            }

          val tPre = System.nanoTime()
          val rawLogits: FloatArray
          val outShape: LongArray
          inputTensor.use { tensor ->
            activeSession.run(mapOf(meta.inputName to tensor)).use { result ->
              val fallbackIndex =
                if (currentOutputPick == OutputTensorPick.FIRST) 0
                else (result.size() - 1).coerceAtLeast(0)
              val outputVal =
                result.get(meta.outputName).orElse(null) as? OnnxTensor
                  ?: (result[fallbackIndex] as? OnnxTensor)
                  ?: error("Unexpected output type from ONNX Runtime.")

              outShape = outputVal.info.shape
              rawLogits =
                when (outputVal.info.type) {
                  OnnxJavaType.FLOAT16 -> {
                    val fp32 = Fp16Conversions.convertFp16BufferToFloatBuffer(outputVal.shortBuffer)
                    FloatArray(fp32.remaining()).also { fp32.get(it) }
                  }
                  else -> {
                    val buf = outputVal.floatBuffer
                    FloatArray(buf.remaining()).also { buf.get(it) }
                  }
                }
            }
          }

          val tInf = System.nanoTime()
          val (outH, outW) = resolveOutputDimensions(outShape, targetH, targetW, rawLogits.size)
          val probs = convertToProbabilities(rawLogits, outW * outH)
          val fullAlpha =
            if (outW == origW && outH == origH) probs
            else bilinearResizeAlpha(probs, outW, outH, origW, origH)
          val tPost = System.nanoTime()

          val preMs = (tPre - t0) / 1_000_000L
          val infMs = (tInf - tPre) / 1_000_000L
          val postMs = (tPost - tInf) / 1_000_000L

          AlphaMatteResult(
            originalWidth = origW,
            originalHeight = origH,
            alphaData = fullAlpha,
            metrics =
              InferenceMetrics(
                preprocessMs = preMs,
                inferenceMs = infMs,
                postprocessMs = postMs,
                totalMs = preMs + infMs + postMs,
                inputWidth = targetW,
                inputHeight = targetH,
                outputWidth = outW,
                outputHeight = outH,
              ),
          )
        }
      }
    }
  }

  override fun getLoadedMetadata(): ModelMetadata? = loadedMetadata

  override fun release() {
    session?.close()
    session = null
    loadedMetadata = null
    currentModelId = null
  }

  private fun resolveInputDimensions(shape: List<Long>, preferredSize: Int): Pair<Int, Int> {
    val alignedPref = ((preferredSize + 31) / 64 * 64).coerceIn(256, 768)
    if (shape.size >= 4) {
      val h = shape[2].toInt()
      val w = shape[3].toInt()
      if (h > 0 && w > 0) return h to w
    }
    return alignedPref to alignedPref
  }

  private fun resolveOutputDimensions(
    shape: LongArray,
    fallbackH: Int,
    fallbackW: Int,
    elementCount: Int,
  ): Pair<Int, Int> {
    if (shape.size >= 4) {
      val h = shape[2].toInt()
      val w = shape[3].toInt()
      if (h > 0 && w > 0 && h * w <= elementCount) return h to w
    } else if (shape.size == 3) {
      val h = shape[1].toInt()
      val w = shape[2].toInt()
      if (h > 0 && w > 0 && h * w <= elementCount) return h to w
    }
    return fallbackH to fallbackW
  }

  private fun createNormalizedNchwBuffer(image: BufferedImage, width: Int, height: Int): FloatBuffer {
    val pixelCount = width * height
    val pixels = image.getRGB(0, 0, width, height, null, 0, width)

    val byteBuffer =
      ByteBuffer.allocateDirect(3 * pixelCount * 4).order(ByteOrder.nativeOrder())
    val floatBuffer = byteBuffer.asFloatBuffer()

    val inv255 = 1f / 255f
    val meanR = 0.485f
    val meanG = 0.456f
    val meanB = 0.406f
    val invStdR = 1f / 0.229f
    val invStdG = 1f / 0.224f
    val invStdB = 1f / 0.225f

    val gOffset = pixelCount
    val bOffset = pixelCount * 2

    for (i in 0 until pixelCount) {
      val px = pixels[i]
      val r = ((px shr 16) and 0xFF) * inv255
      val g = ((px shr 8) and 0xFF) * inv255
      val b = (px and 0xFF) * inv255

      floatBuffer.put(i, (r - meanR) * invStdR)
      floatBuffer.put(gOffset + i, (g - meanG) * invStdG)
      floatBuffer.put(bOffset + i, (b - meanB) * invStdB)
    }
    floatBuffer.position(0)
    return floatBuffer
  }

  private fun convertToProbabilities(raw: FloatArray, count: Int): FloatArray {
    val safeCount = count.coerceAtMost(raw.size)
    var minV = Float.POSITIVE_INFINITY
    var maxV = Float.NEGATIVE_INFINITY
    for (i in 0 until safeCount) {
      val v = raw[i]
      if (v < minV) minV = v
      if (v > maxV) maxV = v
    }

    val needsSigmoid = minV < -0.001f || maxV > 1.001f
    val out = FloatArray(safeCount)
    if (needsSigmoid) {
      for (i in 0 until safeCount) {
        val x = raw[i].coerceIn(-20f, 20f)
        out[i] = 1f / (1f + exp(-x))
      }
    } else {
      for (i in 0 until safeCount) {
        out[i] = raw[i].coerceIn(0f, 1f)
      }
    }
    return out
  }

  private fun bilinearResizeAlpha(
    src: FloatArray,
    srcW: Int,
    srcH: Int,
    dstW: Int,
    dstH: Int,
  ): FloatArray {
    val dst = FloatArray(dstW * dstH)
    val scaleX = if (dstW > 1) (srcW - 1).toFloat() / (dstW - 1) else 0f
    val scaleY = if (dstH > 1) (srcH - 1).toFloat() / (dstH - 1) else 0f

    for (y in 0 until dstH) {
      val gy = y * scaleY
      val y0 = gy.toInt().coerceIn(0, srcH - 1)
      val y1 = (y0 + 1).coerceAtMost(srcH - 1)
      val dy = gy - y0
      val row0 = y0 * srcW
      val row1 = y1 * srcW
      val dstRow = y * dstW

      for (x in 0 until dstW) {
        val gx = x * scaleX
        val x0 = gx.toInt().coerceIn(0, srcW - 1)
        val x1 = (x0 + 1).coerceAtMost(srcW - 1)
        val dx = gx - x0

        val v00 = src[row0 + x0]
        val v10 = src[row0 + x1]
        val v01 = src[row1 + x0]
        val v11 = src[row1 + x1]

        val top = v00 + (v10 - v00) * dx
        val bottom = v01 + (v11 - v01) * dx
        dst[dstRow + x] = (top + (bottom - top) * dy).coerceIn(0f, 1f)
      }
    }
    return dst
  }

  companion object {
    fun decodeBoundedBufferedImage(bytes: ByteArray, maxDimension: Int): BufferedImage? {
      if (bytes.isEmpty()) return null
      val decoded = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: return null
      val maxSide = max(decoded.width, decoded.height)
      if (maxSide <= maxDimension) return ensureArgbBufferedImage(decoded)
      val scale = maxDimension.toFloat() / maxSide.toFloat()
      val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
      val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
      return scaleBufferedImage(decoded, targetW, targetH)
    }

    fun scaleBufferedImage(src: BufferedImage, targetW: Int, targetH: Int): BufferedImage {
      val out = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB)
      val g = out.createGraphics()
      g.drawImage(src.getScaledInstance(targetW, targetH, Image.SCALE_SMOOTH), 0, 0, null)
      g.dispose()
      return out
    }

    private fun ensureArgbBufferedImage(src: BufferedImage): BufferedImage {
      if (src.type == BufferedImage.TYPE_INT_ARGB) return src
      val out = BufferedImage(src.width, src.height, BufferedImage.TYPE_INT_ARGB)
      val g = out.createGraphics()
      g.drawImage(src, 0, 0, null)
      g.dispose()
      return out
    }
  }
}
