package com.example.shared.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.shared.model.BiRefNetCatalog
import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InstalledModelInfo
import com.example.shared.model.ModelArchitectureTag
import com.example.shared.model.OutputTensorPick
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class AndroidModelRepository(
  private val context: Context,
) : ModelRepository {

  private val modelsDir: File = File(context.filesDir, "birefnet_models").apply { mkdirs() }

  private val httpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  @Volatile private var activeCall: Call? = null

  private val _installedModels = MutableStateFlow<List<InstalledModelInfo>>(emptyList())
  override val installedModels: StateFlow<List<InstalledModelInfo>> = _installedModels.asStateFlow()

  private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
  override val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

  override suspend fun refreshModels() {
    withContext(Dispatchers.IO) {
      ensureBundledAssetsExtracted()

      val builtIn =
        BiRefNetCatalog.builtInModels.map { spec ->
          val file = File(modelsDir, spec.fileName)
          val exists = file.exists() && file.length() > 100_000L
          InstalledModelInfo(
            spec = spec,
            localPath = file.absolutePath,
            fileSizeBytes = if (exists) file.length() else 0L,
            isDownloaded = exists,
          )
        }

      val builtInFileNames = BiRefNetCatalog.builtInModels.map { it.fileName }.toSet()
      val customModels =
        modelsDir
          .listFiles { file ->
            file.isFile &&
              file.name.endsWith(".onnx", ignoreCase = true) &&
              file.name !in builtInFileNames &&
              file.length() > 100_000L
          }
          ?.sortedByDescending { it.lastModified() }
          ?.map { file ->
            val id = "custom_${file.nameWithoutExtension}"
            val spec =
              BiRefNetModelSpec(
                id = id,
                displayName = file.nameWithoutExtension.replace('_', ' '),
                subtitle = "Imported local ONNX model",
                architecture = ModelArchitectureTag.CUSTOM,
                repoId = "Local Storage",
                fileName = file.name,
                downloadUrl = "",
                approxSizeMb = (file.length() / (1024L * 1024L)).toInt().coerceAtLeast(1),
                defaultInputSize = 512,
                supportsDynamicSize = true,
                outputPick = OutputTensorPick.LAST,
              )
            InstalledModelInfo(
              spec = spec,
              localPath = file.absolutePath,
              fileSizeBytes = file.length(),
              isDownloaded = true,
            )
          }
          .orEmpty()

      _installedModels.value = customModels + builtIn
    }
  }

  private fun ensureBundledAssetsExtracted() {
    BiRefNetCatalog.builtInModels.forEach { spec ->
      val assetPath = spec.bundledAssetPath ?: return@forEach
      val destFile = File(modelsDir, spec.fileName)
      if (!destFile.exists() || destFile.length() < 100_000L) {
        val partFile = File(modelsDir, "${spec.fileName}.extracting")
        runCatching {
          context.assets.open(assetPath).use { input ->
            FileOutputStream(partFile).use { output ->
              input.copyTo(output, 65536)
              output.flush()
            }
          }
          if (destFile.exists()) destFile.delete()
          if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
          }
        }.onFailure {
          partFile.delete()
        }
      }
    }
  }

  override suspend fun downloadModel(spec: BiRefNetModelSpec): Result<InstalledModelInfo> {
    if (spec.bundledAssetPath != null) {
      refreshModels()
      val existing = _installedModels.value.firstOrNull { it.spec.id == spec.id && it.isDownloaded }
      if (existing != null) return Result.success(existing)
    }
    if (spec.downloadUrl.isBlank()) {
      return Result.failure(IllegalStateException("No download URL configured for ${spec.displayName}."))
    }
    if (_downloadState.value is DownloadState.Downloading) {
      return Result.failure(IllegalStateException("Another download is already in progress."))
    }
    return withContext(Dispatchers.IO) {
      val targetFile = File(modelsDir, spec.fileName)
      val partFile = File(modelsDir, "${spec.fileName}.part")
      try {
        _downloadState.value = DownloadState.Downloading(spec.id, 0L, spec.approxSizeMb * 1024L * 1024L)
        val request = Request.Builder().url(spec.downloadUrl).build()
        val call = httpClient.newCall(request)
        activeCall = call

        call.execute().use { response ->
          if (!response.isSuccessful) {
            val msg = "Download failed (HTTP ${response.code})"
            _downloadState.value = DownloadState.Failed(spec.id, msg)
            return@withContext Result.failure(IllegalStateException(msg))
          }
          val body =
            response.body
              ?: run {
                val msg = "Empty response body from model host"
                _downloadState.value = DownloadState.Failed(spec.id, msg)
                return@withContext Result.failure(IllegalStateException(msg))
              }
          val totalBytes =
            body.contentLength().takeIf { it > 0L } ?: (spec.approxSizeMb * 1024L * 1024L)

          var bytesReadTotal = 0L
          var lastEmitTime = 0L
          body.byteStream().use { input ->
            FileOutputStream(partFile).use { output ->
              val buffer = ByteArray(64 * 1024)
              while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                bytesReadTotal += read
                val now = System.currentTimeMillis()
                if (now - lastEmitTime >= 120L) {
                  _downloadState.value = DownloadState.Downloading(spec.id, bytesReadTotal, totalBytes)
                  lastEmitTime = now
                }
              }
              output.flush()
            }
          }

          if (targetFile.exists()) targetFile.delete()
          if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
          }
        }

        _downloadState.value = DownloadState.Idle
        refreshModels()
        val info =
          _installedModels.value.firstOrNull { it.spec.id == spec.id }
            ?: InstalledModelInfo(
              spec = spec,
              localPath = targetFile.absolutePath,
              fileSizeBytes = targetFile.length(),
              isDownloaded = true,
            )
        Result.success(info)
      } catch (ce: CancellationException) {
        partFile.delete()
        _downloadState.value = DownloadState.Idle
        throw ce
      } catch (t: Throwable) {
        partFile.delete()
        val msg = t.message ?: "Network error during download"
        _downloadState.value =
          if (activeCall?.isCanceled() == true) {
            DownloadState.Idle
          } else {
            DownloadState.Failed(spec.id, msg)
          }
        Result.failure(t)
      } finally {
        activeCall = null
      }
    }
  }

  override fun cancelDownload() {
    activeCall?.cancel()
    activeCall = null
    _downloadState.value = DownloadState.Idle
  }

  override suspend fun deleteModel(modelId: String): Result<Unit> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val target = _installedModels.value.firstOrNull { it.spec.id == modelId }
        if (target != null && target.spec.bundledAssetPath == null) {
          File(target.localPath).delete()
        }
        refreshModels()
      }
    }
  }

  override suspend fun importCustomModelFromUri(
    uriString: String,
    displayName: String?,
  ): Result<InstalledModelInfo> {
    return withContext(Dispatchers.IO) {
      runCatching {
        val uri = Uri.parse(uriString)
        val rawName = displayName ?: resolveDisplayName(uri) ?: "custom_model.onnx"
        val safeName =
          rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").let {
            if (it.endsWith(".onnx", ignoreCase = true)) it else "$it.onnx"
          }
        val destFile = File(modelsDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
          FileOutputStream(destFile).use { output -> input.copyTo(output, 64 * 1024) }
        } ?: error("Cannot open selected ONNX file.")
        if (destFile.length() < 100_000L) {
          destFile.delete()
          error("Selected file does not look like a valid ONNX model.")
        }
        refreshModels()
        _installedModels.value.first { it.localPath == destFile.absolutePath }
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
      cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx)
      }
    }
    return uri.lastPathSegment
  }
}
