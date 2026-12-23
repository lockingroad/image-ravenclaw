package com.example

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.File
import java.nio.FloatBuffer
import javax.imageio.ImageIO
import kotlin.math.roundToInt

class OnnxModelVerificationTest {

  @Test
  fun `bundled silueta onnx segments real portrait photo cleanly`() {
    val modelFile = File("src/main/assets/models/silueta.onnx")
    val sampleFile = File("src/main/res/drawable/img_sample_portrait_1796714350556.jpg")
    assertTrue("Bundled model missing at ${modelFile.absolutePath}", modelFile.exists())
    assertTrue("Sample portrait missing at ${sampleFile.absolutePath}", sampleFile.exists())

    val srcImg = ImageIO.read(sampleFile)
    val scaled = BufferedImage(320, 320, BufferedImage.TYPE_INT_RGB)
    val g = scaled.createGraphics()
    g.drawImage(srcImg.getScaledInstance(320, 320, Image.SCALE_SMOOTH), 0, 0, null)
    g.dispose()

    val pixelCount = 320 * 320
    val buf = FloatBuffer.allocate(3 * pixelCount)
    val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
    val std = floatArrayOf(0.229f, 0.224f, 0.225f)
    for (y in 0 until 320) {
      for (x in 0 until 320) {
        val rgb = scaled.getRGB(x, y)
        val idx = y * 320 + x
        val r = ((rgb shr 16) and 0xFF) / 255f
        val gr = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        buf.put(idx, (r - mean[0]) / std[0])
        buf.put(pixelCount + idx, (gr - mean[1]) / std[1])
        buf.put(pixelCount * 2 + idx, (b - mean[2]) / std[2])
      }
    }
    buf.position(0)

    val env = OrtEnvironment.getEnvironment()
    val opts =
      OrtSession.SessionOptions().apply {
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        setMemoryPatternOptimization(false)
        setCPUArenaAllocator(false)
        setIntraOpNumThreads(2)
      }

    env.createSession(modelFile.absolutePath, opts).use { session ->
      val inputName = session.inputNames.first()
      val shape = longArrayOf(1L, 3L, 320L, 320L)
      OnnxTensor.createTensor(env, buf, shape).use { inputTensor ->
        session.run(mapOf(inputName to inputTensor)).use { result ->
          val firstOut = result[0] as OnnxTensor
          val outShape = firstOut.info.shape
          assertEquals(4, outShape.size)
          assertEquals(320L, outShape[2])
          assertEquals(320L, outShape[3])
          val outBuf = firstOut.floatBuffer
          var minV = Float.POSITIVE_INFINITY
          var maxV = Float.NEGATIVE_INFINITY
          var fgPixels = 0
          while (outBuf.hasRemaining()) {
            val v = outBuf.get()
            if (v < minV) minV = v
            if (v > maxV) maxV = v
            if (v > 0.5f) fgPixels++
          }
          println("Portrait segmentation range: [$minV, $maxV], fgPixels=$fgPixels / $pixelCount")
          assertTrue("Expected high-confidence foreground (>0.8)", maxV > 0.8f)
          assertTrue("Expected clear background (<0.2)", minV < 0.2f)
          assertTrue("Expected realistic foreground ratio", fgPixels in 10_000..90_000)
        }
      }
    }
  }

  @Test
  fun `bundled ppocr v4 det and rec onnx detect and read signage text`() {
    val detFile = File("src/main/assets/models/ch_ppocr_v4_det.onnx")
    val recFile = File("src/main/assets/models/ch_ppocr_v4_rec.onnx")
    val sampleFile = File("src/main/res/drawable/img_sample_signage_1796726063358.jpg")
    assertTrue("Bundled text det model missing", detFile.exists())
    assertTrue("Bundled text rec model missing", recFile.exists())
    assertTrue("Sample signage missing", sampleFile.exists())

    val srcImg = ImageIO.read(sampleFile)
    val inW = 640
    val inH = 480
    val scaled = BufferedImage(inW, inH, BufferedImage.TYPE_INT_RGB)
    val g = scaled.createGraphics()
    g.drawImage(srcImg.getScaledInstance(inW, inH, Image.SCALE_SMOOTH), 0, 0, null)
    g.dispose()

    val pixelCount = inW * inH
    val detBuf = FloatBuffer.allocate(3 * pixelCount)
    val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
    val std = floatArrayOf(0.229f, 0.224f, 0.225f)
    for (y in 0 until inH) {
      for (x in 0 until inW) {
        val rgb = scaled.getRGB(x, y)
        val idx = y * inW + x
        val r = ((rgb shr 16) and 0xFF) / 255f
        val gr = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        detBuf.put(idx, (b - mean[0]) / std[0])
        detBuf.put(pixelCount + idx, (gr - mean[1]) / std[1])
        detBuf.put(pixelCount * 2 + idx, (r - mean[2]) / std[2])
      }
    }
    detBuf.position(0)

    val env = OrtEnvironment.getEnvironment()
    val opts =
      OrtSession.SessionOptions().apply {
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        setMemoryPatternOptimization(false)
        setCPUArenaAllocator(false)
        setIntraOpNumThreads(2)
      }

    var highProbPixels = 0
    var maxProb = 0f
    var topMinX = inW
    var topMaxX = 0
    var topMinY = inH
    var topMaxY = 0

    env.createSession(detFile.absolutePath, opts).use { detSession ->
      val inName = detSession.inputNames.first()
      OnnxTensor.createTensor(env, detBuf, longArrayOf(1L, 3L, inH.toLong(), inW.toLong())).use { tensor ->
        detSession.run(mapOf(inName to tensor)).use { result ->
          val out = result[0] as OnnxTensor
          val outShape = out.info.shape
          assertEquals(4, outShape.size)
          assertEquals(inH.toLong(), outShape[2])
          assertEquals(inW.toLong(), outShape[3])
          val outBuf = out.floatBuffer
          val probs = FloatArray(outBuf.remaining()).also { outBuf.get(it) }
          for (y in 0 until inH) {
            for (x in 0 until inW) {
              val p = probs[y * inW + x]
              if (p > maxProb) maxProb = p
              if (p > 0.35f) {
                highProbPixels++
                // Track bounding area of the headline around y in 140..250
                if (y in 140..240 && x in 50..360) {
                  if (x < topMinX) topMinX = x
                  if (x > topMaxX) topMaxX = x
                  if (y < topMinY) topMinY = y
                  if (y > topMaxY) topMaxY = y
                }
              }
            }
          }
        }
      }
    }

    println("Text det maxProb=$maxProb, highProbPixels=$highProbPixels, headline=[$topMinX,$topMinY..$topMaxX,$topMaxY]")
    assertTrue("Expected confident text probability (>0.75)", maxProb > 0.75f)
    assertTrue("Expected substantial text boundary pixels (>500)", highProbPixels > 500)
    assertTrue("Expected headline bounding box found", topMaxX > topMinX && topMaxY > topMinY)

    // Verify PP-OCRv4 Rec session loads and exposes embedded CTC vocab & reads headline
    env.createSession(recFile.absolutePath, opts).use { recSession ->
      val rawChars = recSession.metadata?.customMetadata?.get("character").orEmpty()
      val vocab = rawChars.split('\n').map { it.trimEnd('\r') }
      assertTrue("Expected embedded CTC dictionary (>5000 chars)", vocab.size > 5000)

      val pad = 8
      val x0 = (topMinX - pad).coerceAtLeast(0)
      val y0 = (topMinY - pad).coerceAtLeast(0)
      val x1 = (topMaxX + pad).coerceAtMost(inW)
      val y1 = (topMaxY + pad).coerceAtMost(inH)
      val crop = scaled.getSubimage(x0, y0, x1 - x0, y1 - y0)
      val recH = 48
      val recW = (((crop.width.toFloat() / crop.height.toFloat()) * recH).roundToInt().coerceIn(32, 640) + 7) / 8 * 8
      val recScaled = BufferedImage(recW, recH, BufferedImage.TYPE_INT_RGB)
      val rg = recScaled.createGraphics()
      rg.drawImage(crop.getScaledInstance(recW, recH, Image.SCALE_SMOOTH), 0, 0, null)
      rg.dispose()

      val recPix = recW * recH
      val recBuf = FloatBuffer.allocate(3 * recPix)
      for (y in 0 until recH) {
        for (x in 0 until recW) {
          val rgb = recScaled.getRGB(x, y)
          val idx = y * recW + x
          val r = ((rgb shr 16) and 0xFF) / 127.5f - 1f
          val gr = ((rgb shr 8) and 0xFF) / 127.5f - 1f
          val b = (rgb and 0xFF) / 127.5f - 1f
          recBuf.put(idx, b)
          recBuf.put(recPix + idx, gr)
          recBuf.put(recPix * 2 + idx, r)
        }
      }
      recBuf.position(0)

      val inName = recSession.inputNames.first()
      OnnxTensor.createTensor(env, recBuf, longArrayOf(1L, 3L, recH.toLong(), recW.toLong())).use { tensor ->
        recSession.run(mapOf(inName to tensor)).use { result ->
          val out = result[0] as OnnxTensor
          val shape = out.info.shape
          val steps = shape[1].toInt()
          val numClasses = shape[2].toInt()
          val arr = FloatArray(out.floatBuffer.remaining()).also { out.floatBuffer.get(it) }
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
              if (charIdx in vocab.indices) sb.append(vocab[charIdx])
              else if (charIdx == vocab.size) sb.append(' ')
            }
            prevIdx = bestIdx
          }
          val text = sb.toString().trim()
          println("Recognized headline via ch_ppocr_v4_rec.onnx: '$text'")
          assertTrue("Expected recognizable letters in '$text'", text.isNotEmpty())
        }
      }
    }
  }
}
