package com.example.shared.engine

import com.example.shared.model.BiRefNetCatalog
import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InstalledModelInfo
import com.example.shared.model.ModelArchitectureTag
import com.example.shared.model.OutputTensorPick
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

class MacosModelRepository : ModelRepository {

  private val modelsDir: File =
    File(System.getProperty("user.home"), ".imagestudio/models").apply { mkdirs() }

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
      ensureBundledModelsAvailable()

      val builtIn =
        BiRefNetCatalog.builtInModels.map { spec ->
          val resolved = resolveModelFile(spec.fileName)
          val exists = resolved != null && resolved.exists() && resolved.length() > 100_000L
          InstalledModelInfo(
            spec = spec,
            localPath = resolved?.absolutePath ?: File(modelsDir, spec.fileName).absolutePath,
            fileSizeBytes = if (exists) resolved.length() else 0L,
            isDownloaded = exists,
          )
        }

      val builtInNames = BiRefNetCatalog.builtInModels.map { it.fileName }.toSet()
      val customModels =
        modelsDir
          .listFiles { file ->
            file.isFile &&
              file.name.endsWith(".onnx", ignoreCase = true) &&
              file.name !in builtInNames &&
              file.length() > 100_000L
          }
          ?.sortedByDescending { it.lastModified() }
          ?.map { file ->
            val spec =
              BiRefNetModelSpec(
                id = "custom_${file.nameWithoutExtension}",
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

  private fun ensureBundledModelsAvailable() {
    BiRefNetCatalog.builtInModels.forEach { spec ->
      val assetPath = spec.bundledAssetPath ?: return@forEach
      val destFile = File(modelsDir, spec.fileName)
      if (destFile.exists() && destFile.length() > 100_000L) return@forEach

      val classLoader = this::class.java.classLoader
      val stream = classLoader?.getResourceAsStream(assetPath)
      if (stream != null) {
        val partFile = File(modelsDir, "${spec.fileName}.extracting")
        runCatching {
          stream.use { input ->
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
        }.onFailure { partFile.delete() }
        return@forEach
      }

      // When launched via Gradle in workspace, seed directly from app/src/main/assets/models
      val workspaceAsset = findWorkspaceModelFile(assetPath)
      if (workspaceAsset != null && workspaceAsset.exists() && workspaceAsset.length() > 100_000L) {
        runCatching { workspaceAsset.copyTo(destFile, overwrite = true) }
      }
    }
  }

  private fun resolveModelFile(fileName: String): File? {
    val cached = File(modelsDir, fileName)
    if (cached.exists() && cached.length() > 100_000L) return cached
    val workspace = findWorkspaceModelFile("models/$fileName")
    if (workspace != null && workspace.exists() && workspace.length() > 100_000L) return workspace
    return cached
  }

  private fun findWorkspaceModelFile(relativeAssetPath: String): File? {
    val candidates =
      listOf(
        File("app/src/main/assets/$relativeAssetPath"),
        File("../app/src/main/assets/$relativeAssetPath"),
      )
    return candidates.firstOrNull { it.exists() && it.isFile }
  }

  override suspend fun downloadModel(spec: BiRefNetModelSpec): Result<InstalledModelInfo> {
    if (spec.downloadUrl.isBlank()) {
      refreshModels()
      val existing = _installedModels.value.firstOrNull { it.spec.id == spec.id && it.isDownloaded }
      return if (existing != null) Result.success(existing)
      else Result.failure(IllegalStateException("Model ${spec.displayName} is bundled offline."))
    }

    return withContext(Dispatchers.IO) {
      val destFile = File(modelsDir, spec.fileName)
      val partFile = File(modelsDir, "${spec.fileName}.part")
      try {
        if (destFile.exists() && destFile.length() > 1_000_000L) {
          refreshModels()
          val info = _installedModels.value.first { it.spec.id == spec.id }
          _downloadState.value = DownloadState.Idle
          return@withContext Result.success(info)
        }

        _downloadState.value =
          DownloadState.Downloading(
            modelId = spec.id,
            bytesRead = 0L,
            totalBytes = spec.approxSizeMb * 1024L * 1024L,
          )

        val request =
          Request.Builder()
            .url(spec.downloadUrl)
            .header("User-Agent", "ImageStudio-macOS-ONNX/1.0")
            .build()
        val call = httpClient.newCall(request)
        activeCall = call

        call.execute().use { response ->
          if (!response.isSuccessful) {
            error("HTTP ${response.code}: unable to download ${spec.fileName}")
          }
          val body = response.body ?: error("Empty download response body.")
          val contentLength =
            body.contentLength().takeIf { it > 0L } ?: (spec.approxSizeMb * 1024L * 1024L)

          body.byteStream().use { input ->
            FileOutputStream(partFile).use { output ->
              val buffer = ByteArray(32 * 1024)
              var totalRead = 0L
              var lastEmitMs = 0L
              while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                totalRead += read

                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 120L) {
                  lastEmitMs = now
                  _downloadState.value =
                    DownloadState.Downloading(
                      modelId = spec.id,
                      bytesRead = totalRead,
                      totalBytes = contentLength,
                    )
                }
              }
              output.flush()
            }
          }
        }

        if (destFile.exists()) destFile.delete()
        if (!partFile.renameTo(destFile)) {
          partFile.copyTo(destFile, overwrite = true)
          partFile.delete()
        }

        refreshModels()
        _downloadState.value = DownloadState.Idle
        val installed = _installedModels.value.first { it.spec.id == spec.id }
        Result.success(installed)
      } catch (e: CancellationException) {
        partFile.delete()
        _downloadState.value = DownloadState.Idle
        throw e
      } catch (e: Exception) {
        partFile.delete()
        val msg = e.message ?: "Download failed"
        _downloadState.value = DownloadState.Failed(spec.id, msg)
        Result.failure(e)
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
        val srcFile = File(uriString)
        require(srcFile.exists() && srcFile.isFile && srcFile.length() > 100_000L) {
          "Selected .onnx file is invalid or missing."
        }
        val baseName =
          (displayName?.takeIf { it.isNotBlank() } ?: srcFile.name)
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".onnx", ignoreCase = true)) it else "$it.onnx" }

        val destFile = File(modelsDir, baseName)
        srcFile.copyTo(destFile, overwrite = true)
        refreshModels()
        _installedModels.value.first { it.localPath == destFile.absolutePath }
      }
    }
  }
}
