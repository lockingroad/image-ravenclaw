package com.example.shared.engine

import com.example.shared.model.BiRefNetModelSpec
import com.example.shared.model.DownloadState
import com.example.shared.model.InstalledModelInfo
import kotlinx.coroutines.flow.StateFlow

interface ModelRepository {
  val installedModels: StateFlow<List<InstalledModelInfo>>
  val downloadState: StateFlow<DownloadState>

  suspend fun refreshModels()

  suspend fun downloadModel(spec: BiRefNetModelSpec): Result<InstalledModelInfo>

  fun cancelDownload()

  suspend fun deleteModel(modelId: String): Result<Unit>

  suspend fun importCustomModelFromUri(uriString: String, displayName: String?): Result<InstalledModelInfo>
}
