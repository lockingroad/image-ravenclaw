package com.example.shared.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.shared.model.InferenceMetrics
import com.example.shared.model.InpaintMode
import com.example.shared.model.ModelMetadata
import com.example.shared.model.TextDetectionResult
import com.example.shared.model.TextRegionEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class AndroidTextAiEngine(
  private val context: Context,
) : TextAiEngine {

  private val mutex = Mutex()
  private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

  private var detSession: OrtSession? = null
  private var recSession: OrtSession? = null
  private var detMetadata: ModelMetadata? = null
  private var recInputName: String = "x"
  private var recVocab: List<String> = emptyList()

  override val isReady: Boolean
    get() = detSession != null

  override suspend fun loadModels(
    detModelPath: String,
    recModelPath: String?,
  ): Result<ModelMetadata> {
    return withContext(Dispatchers.IO) {
      mutex.withLock {
        runCatching {
          val detFile = File(detModelPath)
          require(detFile.exists() && detFile.length() > 100_000L) {
            "Text detection ONNX model not found at $detModelPath"
          }

          detSession?.close()
          recSession?.close()
          detSession = null
          recSession = null
          detMetadata = null
          recVocab = emptyList()

          val options =
            OrtSession.SessionOptions().apply {
              setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
              setMemoryPatternOptimization(false)
              setCPUArenaAllocator(false)
              setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 2))
            }

          val newDet = env.createSession(detModelPath, options)
          val inName = newDet.inputNames.firstOrNull() ?: "x"
          val outName = newDet.outputNames.firstOrNull() ?: "sigmoid_0.tmp_0"
          val inInfo = newDet.inputInfo[inName]?.info as? TensorInfo
          val outInfo = newDet.outputInfo[outName]?.info as? TensorInfo

          val meta =
            ModelMetadata(
              modelName = "PP-OCRv4 DBNet · Text Bounds",
              runtimeVersion = env.version ?: "ONNX Runtime",
              executionProvider = "CPUExecutionProvider (Low-RAM Mode)",
              inputName = inName,
              inputShape = inInfo?.shape?.toList() ?: listOf(1L, 3L, -1L, -1L),
              inputDataType = inInfo?.type?.name ?: "FLOAT",
              outputName = outName,
              outputShape = outInfo?.shape?.toList() ?: listOf(1L, 1L, -1L, -1L),
              outputDataType = outInfo?.type?.name ?: "FLOAT",
              supportsDynamicResolution = true,
              fileSizeBytes = detFile.length(),
            )

          if (recModelPath != null) {
            val recFile = File(recModelPath)
            if (recFile.exists() && recFile.length() > 100_000L) {
              val newRec = env.createSession(recModelPath, options)
              recInputName = newRec.inputNames.firstOrNull() ?: "x"
              val rawChars = newRec.metadata?.customMetadata?.get("character").orEmpty()
              recVocab =
                if (rawChars.isNotBlank()) {
                  rawChars.split('\n').map { it.trimEnd('\r') }
                } else {
                  emptyList()
                }
              recSession = newRec
            }
          }

          detSession = newDet
          detMetadata = meta
          meta
        }
      }
    }
  }

  override suspend fun detectTextBoundaries(
    imageBytes: ByteArray,
    binaryThreshold: Float,
    boxThreshold: Float,
    unclipRatio: Float,
    runRecognition: Boolean,
  ): Result<TextDetectionResult> {
    return withContext(Dispatchers.Default) {
      mutex.withLock {
        runCatching {
          val activeDet = detSession ?: error("Text boundary ONNX model not loaded.")
          val meta = detMetadata ?: error("Detection metadata unavailable.")

          val t0 = System.nanoTime()
          val srcBitmap =
            decodeBoundedBitmap(imageBytes, maxDimension = 1600)
              ?: error("Failed to decode image.")
          val origW = srcBitmap.width
          val origH = srcBitmap.height

          val (inputW, inputH) = computeDbNetDimensions(origW, origH, maxSide = 640)
          val scaledRaw =
            if (origW == inputW && origH == inputH) {
              srcBitmap
            } else {
              Bitmap.createScaledBitmap(srcBitmap, inputW, inputH, true)
            }
          val scaledBitmap =
            if (scaledRaw.config == Bitmap.Config.ARGB_8888) {
              scaledRaw
            } else {
              scaledRaw.copy(Bitmap.Config.ARGB_8888, false).also {
                if (scaledRaw !== srcBitmap) scaledRaw.recycle()
              }
            }

          val inputBuffer = createDbNetBgrNchwBuffer(scaledBitmap, inputW, inputH)
          if (scaledBitmap !== srcBitmap) {
            scaledBitmap.recycle()
          }

          val tPre = System.nanoTime()
          val probMap: FloatArray
          var mapH = inputH
          var mapW = inputW

          OnnxTensor.createTensor(
            env,
            inputBuffer,
            longArrayOf(1L, 3L, inputH.toLong(), inputW.toLong()),
          ).use { tensor ->
            activeDet.run(mapOf(meta.inputName to tensor)).use { result ->
              val outTensor =
                (result[0] as? OnnxTensor) ?: error("Unexpected output from text detector.")
              val outShape = outTensor.info.shape
              if (outShape.size >= 4) {
                mapH = outShape[2].toInt().coerceAtLeast(1)
                mapW = outShape[3].toInt().coerceAtLeast(1)
              }
              val outBuf = outTensor.floatBuffer
              probMap = FloatArray(outBuf.remaining()).also { outBuf.get(it) }
            }
          }

          val tInf = System.nanoTime()

          val rawRegions =
            extractDbNetBoxes(
              probMap = probMap,
              mapW = mapW,
              mapH = mapH,
              binThreshold = binaryThreshold,
              boxThreshold = boxThreshold,
              unclipRatio = unclipRatio,
            )

          val enrichedRegions =
            rawRegions.mapIndexed { idx, box ->
              val (bgArgb, inkArgb) =
                AndroidTextInpaintRenderer.sampleRegionPalette(
                  bitmap = srcBitmap,
                  leftNorm = box.leftNorm,
                  topNorm = box.topNorm,
                  rightNorm = box.rightNorm,
                  bottomNorm = box.bottomNorm,
                )
              val recognized =
                if (runRecognition && recSession != null && recVocab.isNotEmpty()) {
                  recognizeRegionCtc(
                    srcBitmap = srcBitmap,
                    leftNorm = box.leftNorm,
                    topNorm = box.topNorm,
                    rightNorm = box.rightNorm,
                    bottomNorm = box.bottomNorm,
                  )
                } else {
                  ""
                }
              box.copy(
                id = "txt_${idx + 1}",
                recognizedText = recognized,
                editedText = recognized,
                estimatedBgArgb = bgArgb,
                estimatedInkArgb = inkArgb,
              )
            }

          srcBitmap.recycle()
          val tPost = System.nanoTime()

          val preMs = (tPre - t0) / 1_000_000L
          val infMs = (tInf - tPre) / 1_000_000L
          val postMs = (tPost - tInf) / 1_000_000L

          TextDetectionResult(
            imageWidth = origW,
            imageHeight = origH,
            mapWidth = mapW,
            mapHeight = mapH,
            probabilityMap = probMap,
            regions = enrichedRegions,
            metrics =
              InferenceMetrics(
                preprocessMs = preMs,
                inferenceMs = infMs,
                postprocessMs = postMs,
                totalMs = preMs + infMs + postMs,
                inputWidth = inputW,
                inputHeight = inputH,
                outputWidth = mapW,
                outputHeight = mapH,
              ),
          )
        }
      }
    }
  }

  private fun recognizeRegionCtc(
    srcBitmap: Bitmap,
    leftNorm: Float,
    topNorm: Float,
    rightNorm: Float,
    bottomNorm: Float,
  ): String {
    val activeRec = recSession ?: return ""
    if (recVocab.isEmpty()) return ""

    val imgW = srcBitmap.width
    val imgH = srcBitmap.height
    val x0 = (leftNorm * imgW).roundToInt().coerceIn(0, imgW - 2)
    val y0 = (topNorm * imgH).roundToInt().coerceIn(0, imgH - 2)
    val x1 = (rightNorm * imgW).roundToInt().coerceIn(x0 + 2, imgW)
    val y1 = (bottomNorm * imgH).roundToInt().coerceIn(y0 + 2, imgH)

    val cropW = x1 - x0
    val cropH = y1 - y0
    if (cropW < 4 || cropH < 4) return ""

    val targetH = 48
    val rawTargetW = ((cropW.toFloat() / cropH.toFloat()) * targetH).roundToInt().coerceIn(32, 640)
    val targetW = ((rawTargetW + 7) / 8) * 8

    val cropped = Bitmap.createBitmap(srcBitmap, x0, y0, cropW, cropH)
    val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
    cropped.recycle()
    val argb =
      if (scaled.config == Bitmap.Config.ARGB_8888) scaled
      else scaled.copy(Bitmap.Config.ARGB_8888, false).also { scaled.recycle() }

    val buf = createRecBgrNchwBuffer(argb, targetW, targetH)
    argb.recycle()

    return runCatching {
      OnnxTensor.createTensor(
        env,
        buf,
        longArrayOf(1L, 3L, targetH.toLong(), targetW.toLong()),
      ).use { tensor ->
        activeRec.run(mapOf(recInputName to tensor)).use { result ->
          val outTensor = (result[0] as? OnnxTensor) ?: return@runCatching ""
          val shape = outTensor.info.shape
          if (shape.size < 3) return@runCatching ""
          val steps = shape[1].toInt()
          val numClasses = shape[2].toInt()
          val probs = outTensor.floatBuffer
          val arr = FloatArray(probs.remaining()).also { probs.get(it) }

          val sb = StringBuilder()
          var prevIdx = 0
          for (t in 0 until steps) {
            val offset = t * numClasses
            var bestIdx = 0
            var bestVal = Float.NEGATIVE_INFINITY
            for (c in 0 until numClasses) {
              val v = arr[offset + c]
              if (v > bestVal) {
                bestVal = v
                bestIdx = c
              }
            }
            if (bestIdx != 0 && bestIdx != prevIdx) {
              val charIdx = bestIdx - 1
              if (charIdx in recVocab.indices) {
                sb.append(recVocab[charIdx])
              } else if (charIdx == recVocab.size) {
                sb.append(' ')
              }
            }
            prevIdx = bestIdx
          }
          sb.toString().trim()
        }
      }
    }.getOrDefault("")
  }

  override suspend fun renderHeatmapBitmap(detection: TextDetectionResult): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      val w = detection.mapWidth
      val h = detection.mapHeight
      val count = (w * h).coerceAtMost(detection.probabilityMap.size)
      if (count <= 0) return@withContext null

      val pixels = IntArray(count)
      for (i in 0 until count) {
        val p = detection.probabilityMap[i].coerceIn(0f, 1f)
        // Darkroom indigo -> emerald mint -> warm gold thermal heatmap
        val r: Int
        val g: Int
        val b: Int
        if (p < 0.35f) {
          val t = p / 0.35f
          r = (10 + t * 14).roundToInt()
          g = (16 + t * 56).roundToInt()
          b = (34 + t * 90).roundToInt()
        } else if (p < 0.72f) {
          val t = (p - 0.35f) / 0.37f
          r = (24 + t * 22).roundToInt()
          g = (72 + t * 158).roundToInt()
          b = (124 + t * 42).roundToInt()
        } else {
          val t = (p - 0.72f) / 0.28f
          r = (46 + t * 204).roundToInt()
          g = (230 + t * 18).roundToInt()
          b = (166 - t * 116).roundToInt()
        }
        pixels[i] = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
      }
      val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      bmp.setPixels(pixels, 0, w, 0, 0, w, h)
      bmp.asImageBitmap()
    }
  }

  override suspend fun renderEditedBitmap(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
  ): ImageBitmap? {
    return withContext(Dispatchers.Default) {
      val src = decodeBoundedBitmap(sourceBytes, maxDimension = 1600) ?: return@withContext null
      val edited = AndroidTextInpaintRenderer.renderEditedBitmap(src, edits, defaultInpaintMode)
      src.recycle()
      edited.asImageBitmap()
    }
  }

  override suspend fun exportEditedPng(
    sourceBytes: ByteArray,
    edits: List<TextRegionEdit>,
    defaultInpaintMode: InpaintMode,
    fileNamePrefix: String,
  ): Result<String> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val src =
          decodeBoundedBitmap(sourceBytes, maxDimension = 2048)
            ?: error("Unable to decode image for export.")
        val edited = AndroidTextInpaintRenderer.renderEditedBitmap(src, edits, defaultInpaintMode)
        src.recycle()
        val msg = AndroidTextInpaintRenderer.saveEditedBitmapToGallery(context, edited, fileNamePrefix)
        edited.recycle()
        msg
      }
    }
  }

  override fun getLoadedMetadata(): ModelMetadata? = detMetadata

  override fun release() {
    detSession?.close()
    recSession?.close()
    detSession = null
    recSession = null
    detMetadata = null
    recVocab = emptyList()
  }

  private fun computeDbNetDimensions(origW: Int, origH: Int, maxSide: Int): Pair<Int, Int> {
    val scale =
      if (max(origW, origH) > maxSide) maxSide.toFloat() / max(origW, origH).toFloat()
      else 1f
    val rawW = (origW * scale).roundToInt().coerceAtLeast(32)
    val rawH = (origH * scale).roundToInt().coerceAtLeast(32)
    val alignedW = (((rawW + 15) / 32) * 32).coerceIn(32, maxSide)
    val alignedH = (((rawH + 15) / 32) * 32).coerceIn(32, maxSide)
    return alignedW to alignedH
  }

  private fun createDbNetBgrNchwBuffer(bitmap: Bitmap, width: Int, height: Int): FloatBuffer {
    val pixelCount = width * height
    val pixels = IntArray(pixelCount)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val byteBuffer =
      ByteBuffer.allocateDirect(3 * pixelCount * 4).order(ByteOrder.nativeOrder())
    val floatBuffer = byteBuffer.asFloatBuffer()

    val inv255 = 1f / 255f
    // RapidOCR / PaddleOCR DBNet channel order: BGR with ImageNet mean/std
    val mean0 = 0.485f
    val mean1 = 0.456f
    val mean2 = 0.406f
    val invStd0 = 1f / 0.229f
    val invStd1 = 1f / 0.224f
    val invStd2 = 1f / 0.225f

    val c1Offset = pixelCount
    val c2Offset = pixelCount * 2

    for (i in 0 until pixelCount) {
      val px = pixels[i]
      val r = ((px shr 16) and 0xFF) * inv255
      val g = ((px shr 8) and 0xFF) * inv255
      val b = (px and 0xFF) * inv255

      floatBuffer.put(i, (b - mean0) * invStd0)
      floatBuffer.put(c1Offset + i, (g - mean1) * invStd1)
      floatBuffer.put(c2Offset + i, (r - mean2) * invStd2)
    }
    floatBuffer.position(0)
    return floatBuffer
  }

  private fun createRecBgrNchwBuffer(bitmap: Bitmap, width: Int, height: Int): FloatBuffer {
    val pixelCount = width * height
    val pixels = IntArray(pixelCount)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val byteBuffer =
      ByteBuffer.allocateDirect(3 * pixelCount * 4).order(ByteOrder.nativeOrder())
    val floatBuffer = byteBuffer.asFloatBuffer()

    val inv127 = 1f / 127.5f
    val c1Offset = pixelCount
    val c2Offset = pixelCount * 2

    for (i in 0 until pixelCount) {
      val px = pixels[i]
      val r = ((px shr 16) and 0xFF) * inv127 - 1f
      val g = ((px shr 8) and 0xFF) * inv127 - 1f
      val b = (px and 0xFF) * inv127 - 1f

      floatBuffer.put(i, b)
      floatBuffer.put(c1Offset + i, g)
      floatBuffer.put(c2Offset + i, r)
    }
    floatBuffer.position(0)
    return floatBuffer
  }

  private fun extractDbNetBoxes(
    probMap: FloatArray,
    mapW: Int,
    mapH: Int,
    binThreshold: Float,
    boxThreshold: Float,
    unclipRatio: Float,
  ): List<TextRegionEdit> {
    val total = mapW * mapH
    if (total <= 0 || probMap.size < total) return emptyList()

    val visited = BooleanArray(total)
    val queue = IntArray(total)
    val candidates = ArrayList<TextRegionEdit>()

    val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
    val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

    for (startY in 0 until mapH) {
      for (startX in 0 until mapW) {
        val startIdx = startY * mapW + startX
        if (visited[startIdx] || probMap[startIdx] < binThreshold) continue

        var head = 0
        var tail = 0
        queue[tail++] = startIdx
        visited[startIdx] = true

        var minX = startX
        var maxX = startX
        var minY = startY
        var maxY = startY
        var area = 0
        var probSum = 0f

        while (head < tail) {
          val cur = queue[head++]
          val cy = cur / mapW
          val cx = cur - cy * mapW

          if (cx < minX) minX = cx
          if (cx > maxX) maxX = cx
          if (cy < minY) minY = cy
          if (cy > maxY) maxY = cy
          area++
          probSum += probMap[cur]

          for (k in 0 until 8) {
            val nx = cx + dx[k]
            val ny = cy + dy[k]
            if (nx in 0 until mapW && ny in 0 until mapH) {
              val nIdx = ny * mapW + nx
              if (!visited[nIdx] && probMap[nIdx] >= binThreshold) {
                visited[nIdx] = true
                queue[tail++] = nIdx
              }
            }
          }
        }

        if (area < 14) continue
        val coreW = (maxX - minX + 1).toFloat()
        val coreH = (maxY - minY + 1).toFloat()
        if (coreW < 4f || coreH < 3f) continue

        // Compute mean score inside bounding box
        var boxSum = 0f
        var boxCount = 0
        for (by in minY..maxY) {
          val row = by * mapW
          for (bx in minX..maxX) {
            boxSum += probMap[row + bx]
            boxCount++
          }
        }
        val boxScore = if (boxCount > 0) boxSum / boxCount else (probSum / area)
        if (boxScore < boxThreshold) continue

        // DBNet unclip expansion distance: d = (A * r) / L
        val boxArea = coreW * coreH
        val perimeter = 2f * (coreW + coreH)
        val distance = (boxArea * unclipRatio / perimeter).coerceIn(1f, min(coreW, coreH) * 0.9f)

        val expLeft = ((minX - distance) / mapW.toFloat()).coerceIn(0f, 0.98f)
        val expTop = ((minY - distance) / mapH.toFloat()).coerceIn(0f, 0.98f)
        val expRight = ((maxX + 1f + distance) / mapW.toFloat()).coerceIn(expLeft + 0.02f, 1f)
        val expBottom = ((maxY + 1f + distance) / mapH.toFloat()).coerceIn(expTop + 0.02f, 1f)

        candidates.add(
          TextRegionEdit(
            id = "cand_${candidates.size}",
            leftNorm = expLeft,
            topNorm = expTop,
            rightNorm = expRight,
            bottomNorm = expBottom,
            confidence = boxScore.coerceIn(0f, 1f),
            recognizedText = "",
            editedText = "",
          ),
        )
      }
    }

    // Sort by confidence descending to suppress overlapping boxes, then sort in reading order
    val kept = ArrayList<TextRegionEdit>()
    for (cand in candidates.sortedByDescending { it.confidence }) {
      val overlaps = kept.any { computeIoU(it, cand) > 0.55f }
      if (!overlaps) {
        kept.add(cand)
        if (kept.size >= 24) break
      }
    }

    return kept.sortedWith(
      compareBy<TextRegionEdit> { (it.topNorm * 14f).roundToInt() }.thenBy { it.leftNorm },
    )
  }

  private fun computeIoU(a: TextRegionEdit, b: TextRegionEdit): Float {
    val ix0 = max(a.leftNorm, b.leftNorm)
    val iy0 = max(a.topNorm, b.topNorm)
    val ix1 = min(a.rightNorm, b.rightNorm)
    val iy1 = min(a.bottomNorm, b.bottomNorm)
    val iw = (ix1 - ix0).coerceAtLeast(0f)
    val ih = (iy1 - iy0).coerceAtLeast(0f)
    val inter = iw * ih
    if (inter <= 0f) return 0f
    val union = a.widthNorm * a.heightNorm + b.widthNorm * b.heightNorm - inter
    return if (union > 0f) inter / union else 0f
  }

  private fun decodeBoundedBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w / 2 >= maxDimension || h / 2 >= maxDimension) {
      w /= 2
      h /= 2
      sampleSize *= 2
    }

    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }
}
