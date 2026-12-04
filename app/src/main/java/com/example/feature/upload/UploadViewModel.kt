package com.example.feature.upload

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppError
import com.example.core.common.AppResult
import com.example.core.common.FormatUtils
import com.example.core.security.PathSecurity
import com.example.core.storage.BuildLogExporter
import com.example.data.AppContainer
import com.example.domain.model.AppSettings
import com.example.domain.model.ConflictStrategy
import com.example.domain.model.GitHubBranch
import com.example.domain.model.GitHubRepo
import com.example.domain.model.LfsClassification
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.TargetPlatform
import com.example.domain.model.UploadTaskModel
import com.example.domain.model.VercelBuildLogLine
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelProject
import com.example.domain.model.ZipMode
import com.example.feature.dashboard.UploadQuickLaunchMode
import com.example.gitlfs.GitLfsClassifier
import com.example.upload.openStreamForItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConflictPromptState(
  val expectedSha: String,
  val remoteHeadSha: String,
)

data class VercelUploadTargetState(
  val projectNameInput: String = "",
  val selectedProject: VercelProject? = null,
  val isProduction: Boolean = true,
  val framework: String = "",
  val buildCommand: String = "",
  val outputDirectory: String = "",
  val rootDirectory: String = "",
  val isDeploying: Boolean = false,
  val progressMessage: String? = null,
  val activeDeployment: VercelDeployment? = null,
  val buildLogs: List<VercelBuildLogLine> = emptyList(),
  val isLoadingLogs: Boolean = false,
  val showLogDialog: Boolean = false,
)

data class UploadUiState(
  val activePlatform: TargetPlatform = TargetPlatform.GITHUB,
  val selectedPickerCategory: FilePickerCategory = FilePickerCategory.SOURCE_CODE,
  val projectName: String = "My Project",
  val allFiles: List<SelectedFileItem> = emptyList(),
  val visibleFiles: List<SelectedFileItem> = emptyList(),
  val availableExtensions: List<String> = emptyList(),
  val activeExtensionFilter: String? = null,
  val excludedFolders: Set<String> = AppSettings.DEFAULT_EXCLUDED_FOLDERS,
  val pendingZipItem: SelectedFileItem? = null,
  val selectedZipMode: ZipMode? = null,
  val zipCommonRootFolder: String? = null,
  val stripZipRootFolder: Boolean = true,
  val zipSkippedCount: Int = 0,
  val zipDuplicateCount: Int = 0,
  val repos: List<GitHubRepo> = emptyList(),
  val selectedRepo: GitHubRepo? = null,
  val branches: List<GitHubBranch> = emptyList(),
  val selectedBranch: String = "main",
  val commitMessage: String = "Update project via Qusin Git Uploader",
  val checkRemoteSync: Boolean = true,
  val vercelProjects: List<VercelProject> = emptyList(),
  val vercel: VercelUploadTargetState = VercelUploadTargetState(),
  val isScanning: Boolean = false,
  val error: AppError? = null,
  val conflictPrompt: ConflictPromptState? = null,
  val tasks: List<UploadTaskModel> = emptyList(),
) {
  val selectedCount: Int get() = allFiles.count { it.isSelected }
  val selectedTotalBytes: Long get() = allFiles.filter { it.isSelected }.sumOf { it.sizeBytes }
  val lfsCount: Int get() = allFiles.count { it.isSelected && it.useLfs }
}

class UploadViewModel(
  private val container: AppContainer,
) : ViewModel() {

  val logExporter: BuildLogExporter = container.buildLogExporter

  private val selectedPickerCategory = MutableStateFlow(FilePickerCategory.SOURCE_CODE)
  private val projectName = MutableStateFlow("My Project")
  private val rawFiles = MutableStateFlow<List<SelectedFileItem>>(emptyList())
  private val extensionFilter = MutableStateFlow<String?>(null)
  private val excludedFoldersOverride = MutableStateFlow<Set<String>?>(null)
  private val pendingZipItem = MutableStateFlow<SelectedFileItem?>(null)
  private val selectedZipMode = MutableStateFlow<ZipMode?>(null)
  private val zipCommonRootFolder = MutableStateFlow<String?>(null)
  private val stripZipRootFolder = MutableStateFlow(true)
  private val zipMeta = MutableStateFlow(0 to 0)
  private val selectedRepo = MutableStateFlow<GitHubRepo?>(null)
  private val branches = MutableStateFlow<List<GitHubBranch>>(emptyList())
  private val selectedBranch = MutableStateFlow("main")
  private val commitMessage = MutableStateFlow("Update project via Qusin Git Uploader")
  private val checkRemoteSync = MutableStateFlow(true)
  private val isScanning = MutableStateFlow(false)
  private val error = MutableStateFlow<AppError?>(null)
  private val conflictPrompt = MutableStateFlow<ConflictPromptState?>(null)
  private val vercelState = MutableStateFlow(VercelUploadTargetState())
  private var expectedBaseSha: String? = null
  private var lastSyncedWorkspaceVersion: Long = 0L

  private val sourceFlow = combine(
    projectName,
    rawFiles,
    extensionFilter,
    excludedFoldersOverride,
    container.settingsRepository.settings,
  ) { pName, files, ext, exOverride, settings ->
    SourceTuple(pName, files, ext, exOverride ?: settings.excludedFolders, settings)
  }

  private val targetFlow = combine(
    container.gitHubRepoRepository.cachedRepos,
    selectedRepo,
    branches,
    selectedBranch,
    commitMessage,
  ) { repos, repo, branchList, branch, msg ->
    TargetTuple(repos, repo, branchList, branch, msg)
  }

  private val zipRootFlow = combine(
    zipCommonRootFolder,
    stripZipRootFolder,
  ) { root, strip -> root to strip }

  private val metaFlow = combine(
    pendingZipItem,
    selectedZipMode,
    zipMeta,
    checkRemoteSync,
    isScanning,
  ) { zipItem, zipMode, zMeta, sync, scanning ->
    MetaTuple(zipItem, zipMode, zMeta.first, zMeta.second, sync, scanning)
  }

  private val vercelFlow = combine(
    container.vercelRepository.cachedProjects,
    vercelState,
  ) { projects, vState -> projects to vState }

  val uiState: StateFlow<UploadUiState> = combine(
    sourceFlow,
    targetFlow,
    metaFlow,
    zipRootFlow,
    error,
    conflictPrompt,
    container.historyRepository.activeTasks,
    vercelFlow,
  ) { flows ->
    val src = flows[0] as SourceTuple
    val tgt = flows[1] as TargetTuple
    val meta = flows[2] as MetaTuple
    @Suppress("UNCHECKED_CAST")
    val zipRootPair = flows[3] as Pair<String?, Boolean>
    val err = flows[4] as AppError?
    val conflict = flows[5] as ConflictPromptState?
    @Suppress("UNCHECKED_CAST")
    val taskList = flows[6] as List<UploadTaskModel>
    @Suppress("UNCHECKED_CAST")
    val vercelPair = flows[7] as Pair<List<VercelProject>, VercelUploadTargetState>

    val (commonRoot, stripRoot) = zipRootPair
    val effectiveFiles = if (commonRoot != null && stripRoot) {
      src.files.mapNotNull { item ->
        val mapped = PathSecurity.applyRootStripAndPrefix(
          relativePath = item.relativePath,
          commonRootToStrip = commonRoot,
        ) ?: return@mapNotNull null
        item.copy(relativePath = mapped)
      }
    } else {
      src.files
    }

    val afterExclusions = effectiveFiles.filter { !PathSecurity.isExcludedPath(it.relativePath, src.excluded) }
    val extensions = afterExclusions.map { it.extension }.filter { it.isNotEmpty() }.distinct().sorted()
    val visible = if (src.extFilter == null) {
      afterExclusions
    } else {
      afterExclusions.filter { it.extension.equals(src.extFilter, ignoreCase = true) }
    }

    val effectiveRepo = tgt.repo ?: tgt.repos.firstOrNull { it.fullName == src.settings.defaultRepoFullName } ?: tgt.repos.firstOrNull()
    val effectiveBranch = if (tgt.repo != null) tgt.branch else effectiveRepo?.defaultBranch ?: src.settings.defaultBranch

    val defaultVProject = vercelPair.second.selectedProject
      ?: vercelPair.first.firstOrNull { it.id == src.settings.defaultVercelProjectId }
      ?: vercelPair.first.firstOrNull()
    val effectiveVName = vercelPair.second.projectNameInput.ifBlank {
      defaultVProject?.name ?: src.projectName
    }

    UploadUiState(
      activePlatform = src.settings.activePlatform,
      selectedPickerCategory = selectedPickerCategory.value,
      projectName = src.projectName,
      allFiles = afterExclusions,
      visibleFiles = visible,
      availableExtensions = extensions,
      activeExtensionFilter = src.extFilter,
      excludedFolders = src.excluded,
      pendingZipItem = meta.zipItem,
      selectedZipMode = meta.zipMode,
      zipCommonRootFolder = commonRoot,
      stripZipRootFolder = stripRoot,
      zipSkippedCount = meta.zipSkipped,
      zipDuplicateCount = meta.zipDup,
      repos = tgt.repos,
      selectedRepo = effectiveRepo,
      branches = tgt.branches,
      selectedBranch = effectiveBranch,
      commitMessage = tgt.msg.ifBlank { src.settings.defaultCommitMessage },
      checkRemoteSync = meta.sync,
      vercelProjects = vercelPair.first,
      vercel = vercelPair.second.copy(
        selectedProject = defaultVProject,
        projectNameInput = effectiveVName,
      ),
      isScanning = meta.scanning,
      error = err,
      conflictPrompt = conflict,
      tasks = taskList,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = UploadUiState(),
  )

  init {
    viewModelScope.launch {
      val s = container.settingsRepository.settings.first()
      commitMessage.value = s.defaultCommitMessage
      val repos = container.gitHubRepoRepository.cachedRepos.first()
      val initialRepo = repos.firstOrNull { it.fullName == s.defaultRepoFullName } ?: repos.firstOrNull()
      if (initialRepo != null) {
        selectRepository(initialRepo)
      }
    }
    viewModelScope.launch {
      container.projectWorkspaceStore.state.collect { ws ->
        if (ws.versionToken != 0L && ws.versionToken != lastSyncedWorkspaceVersion) {
          lastSyncedWorkspaceVersion = ws.versionToken
          if (ws.files.isNotEmpty() || rawFiles.value.isNotEmpty()) {
            projectName.value = ws.projectName
            rawFiles.value = ws.files
            zipCommonRootFolder.value = null
          }
        }
      }
    }
  }

  private fun publishToWorkspace(name: String, files: List<SelectedFileItem>, resetOrigin: Boolean) {
    if (resetOrigin) {
      container.projectWorkspaceStore.setLocalWorkspace(name, files)
    } else {
      container.projectWorkspaceStore.updateLocalFilesFromUpload(name, files)
    }
    lastSyncedWorkspaceVersion = container.projectWorkspaceStore.state.value.versionToken
  }

  fun selectPickerCategory(category: FilePickerCategory) {
    selectedPickerCategory.value = category
  }

  fun prepareQuickLaunchMode(mode: UploadQuickLaunchMode) {
    selectedPickerCategory.value = when (mode) {
      UploadQuickLaunchMode.PROJECT, UploadQuickLaunchMode.FOLDER -> FilePickerCategory.PROJECT_FOLDER
      UploadQuickLaunchMode.ZIP -> FilePickerCategory.ARCHIVES
      UploadQuickLaunchMode.FILES -> FilePickerCategory.SOURCE_CODE
    }
  }

  fun onSingleOrMultiFilesPicked(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      isScanning.value = true
      error.value = null
      pendingZipItem.value = null
      selectedZipMode.value = null
      zipCommonRootFolder.value = null
      try {
        val settings = container.settingsRepository.settings.first()
        val scanned = withContext(container.dispatchers.io) {
          container.safFileScanner.scanSingleOrMultipleUris(uris, settings)
        }
        if (scanned.size == 1 && scanned.first().extension.equals("zip", ignoreCase = true)) {
          pendingZipItem.value = scanned.first()
          projectName.value = scanned.first().name.removeSuffix(".zip")
          rawFiles.value = emptyList()
          publishToWorkspace(projectName.value, emptyList(), resetOrigin = true)
        } else {
          rawFiles.value = scanned
          projectName.value = if (scanned.size == 1) scanned.first().name else "Selected Files (${scanned.size})"
          publishToWorkspace(projectName.value, scanned, resetOrigin = true)
        }
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      isScanning.value = false
    }
  }

  fun onZipPicked(uri: Uri) {
    viewModelScope.launch {
      isScanning.value = true
      error.value = null
      zipCommonRootFolder.value = null
      try {
        val settings = container.settingsRepository.settings.first()
        val scanned = withContext(container.dispatchers.io) {
          container.safFileScanner.scanSingleOrMultipleUris(listOf(uri), settings)
        }
        val archiveItem = scanned.firstOrNull()
        if (archiveItem != null) {
          if (archiveItem.extension.equals("zip", ignoreCase = true)) {
            pendingZipItem.value = archiveItem
            selectedZipMode.value = null
            projectName.value = archiveItem.name.removeSuffix(".zip")
            rawFiles.value = emptyList()
            publishToWorkspace(projectName.value, emptyList(), resetOrigin = true)
          } else {
            pendingZipItem.value = null
            selectedZipMode.value = null
            projectName.value = archiveItem.name
            val list = listOf(archiveItem)
            rawFiles.value = list
            publishToWorkspace(projectName.value, list, resetOrigin = true)
          }
        }
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      isScanning.value = false
    }
  }

  fun onFolderPicked(treeUri: Uri) {
    viewModelScope.launch {
      isScanning.value = true
      error.value = null
      pendingZipItem.value = null
      selectedZipMode.value = null
      zipCommonRootFolder.value = null
      try {
        val settings = container.settingsRepository.settings.first()
        val effectiveSettings = settings.copy(
          excludedFolders = excludedFoldersOverride.value ?: settings.excludedFolders,
        )
        val (folderName, scanned) = withContext(container.dispatchers.io) {
          container.safFileScanner.scanTreeUri(treeUri, effectiveSettings)
        }
        projectName.value = folderName
        rawFiles.value = scanned
        publishToWorkspace(folderName, scanned, resetOrigin = true)
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      isScanning.value = false
    }
  }

  fun chooseZipMode(mode: ZipMode) {
    val zipItem = pendingZipItem.value ?: return
    selectedZipMode.value = mode
    if (mode == ZipMode.RAW_ZIP) {
      zipCommonRootFolder.value = null
      val list = listOf(zipItem)
      rawFiles.value = list
      zipMeta.value = 0 to 0
      publishToWorkspace(projectName.value, list, resetOrigin = true)
      return
    }
    viewModelScope.launch {
      isScanning.value = true
      error.value = null
      try {
        val settings = container.settingsRepository.settings.first()
        val effectiveSettings = settings.copy(
          excludedFolders = excludedFoldersOverride.value ?: settings.excludedFolders,
        )
        val uri = zipItem.sourceUri ?: return@launch
        val result = withContext(container.dispatchers.io) {
          container.zipManager.inspectAndExtractSafely(
            zipUri = uri,
            zipName = zipItem.name,
            zipSizeBytes = zipItem.sizeBytes,
            settings = effectiveSettings,
          )
        }
        zipCommonRootFolder.value = result.commonRootFolder
        stripZipRootFolder.value = true
        rawFiles.value = result.entries
        zipMeta.value = result.skippedExcludedCount to result.duplicateCount
        val stripped = if (result.commonRootFolder != null) {
          result.entries.mapNotNull { item ->
            val mapped = PathSecurity.applyRootStripAndPrefix(item.relativePath, result.commonRootFolder)
              ?: return@mapNotNull null
            item.copy(relativePath = mapped)
          }
        } else {
          result.entries
        }
        publishToWorkspace(projectName.value, stripped, resetOrigin = true)
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      isScanning.value = false
    }
  }

  fun toggleStripZipRootFolder(strip: Boolean) {
    stripZipRootFolder.value = strip
  }

  fun toggleFileSelected(fileId: String) {
    val updated = rawFiles.value.map {
      if (it.id == fileId) it.copy(isSelected = !it.isSelected) else it
    }
    rawFiles.value = updated
    publishToWorkspace(projectName.value, updated, resetOrigin = false)
  }

  fun toggleFileLfs(fileId: String) {
    val updated = rawFiles.value.map { item ->
      if (item.id == fileId && item.lfsClassification != LfsClassification.LFS_REQUIRED) {
        item.copy(useLfs = !item.useLfs)
      } else {
        item
      }
    }
    rawFiles.value = updated
    publishToWorkspace(projectName.value, updated, resetOrigin = false)
  }

  fun setExtensionFilter(ext: String?) {
    extensionFilter.value = ext
  }

  fun addExcludedFolder(folder: String) {
    val clean = folder.trim().trim('/')
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val current = excludedFoldersOverride.value ?: container.settingsRepository.settings.first().excludedFolders
      excludedFoldersOverride.value = current + clean
    }
  }

  fun removeExcludedFolder(folder: String) {
    viewModelScope.launch {
      val current = excludedFoldersOverride.value ?: container.settingsRepository.settings.first().excludedFolders
      excludedFoldersOverride.value = current - folder
    }
  }

  fun selectRepository(repo: GitHubRepo) {
    selectedRepo.value = repo
    selectedBranch.value = repo.defaultBranch
    expectedBaseSha = null
    viewModelScope.launch {
      when (val bRes = container.gitHubRepoRepository.fetchBranches(repo.ownerLogin, repo.name)) {
        is AppResult.Success -> {
          branches.value = bRes.data
          val match = bRes.data.firstOrNull { it.name == repo.defaultBranch } ?: bRes.data.firstOrNull()
          if (match != null) {
            selectedBranch.value = match.name
            expectedBaseSha = match.commitSha
          }
        }
        is AppResult.Failure -> branches.value = emptyList()
      }
    }
  }

  fun selectBranch(branch: String) {
    selectedBranch.value = branch
    expectedBaseSha = branches.value.firstOrNull { it.name == branch }?.commitSha
  }

  fun updateCommitMessage(msg: String) {
    commitMessage.value = msg
  }

  fun toggleCheckRemoteSync(enabled: Boolean) {
    checkRemoteSync.value = enabled
  }

  // Vercel Target Configuration & Deployment
  fun selectVercelProject(project: VercelProject) {
    vercelState.value = vercelState.value.copy(
      selectedProject = project,
      projectNameInput = project.name,
      framework = project.framework.orEmpty(),
      buildCommand = project.buildCommand.orEmpty(),
      outputDirectory = project.outputDirectory.orEmpty(),
      rootDirectory = project.rootDirectory.orEmpty(),
    )
  }

  fun updateVercelProjectName(name: String) {
    vercelState.value = vercelState.value.copy(
      projectNameInput = name,
      selectedProject = null,
    )
  }

  fun toggleVercelProduction(prod: Boolean) {
    vercelState.value = vercelState.value.copy(isProduction = prod)
  }

  fun updateVercelFramework(fw: String) {
    vercelState.value = vercelState.value.copy(framework = fw)
  }

  fun updateVercelBuildCommand(cmd: String) {
    vercelState.value = vercelState.value.copy(buildCommand = cmd)
  }

  fun updateVercelOutputDir(dir: String) {
    vercelState.value = vercelState.value.copy(outputDirectory = dir)
  }

  fun updateVercelRootDir(dir: String) {
    vercelState.value = vercelState.value.copy(rootDirectory = dir)
  }

  fun startVercelDeploy() {
    val current = uiState.value
    val chosenFiles = current.allFiles.filter { it.isSelected }
    if (chosenFiles.isEmpty()) {
      error.value = AppError.Http400("No files selected to deploy to Vercel")
      return
    }
    val targetName = current.vercel.projectNameInput.ifBlank { current.projectName }
    if (targetName.isBlank()) {
      error.value = AppError.Http400("Vercel project name is required")
      return
    }

    viewModelScope.launch {
      error.value = null
      vercelState.value = vercelState.value.copy(
        isDeploying = true,
        progressMessage = "Preparing ${chosenFiles.size} files for Vercel...",
        buildLogs = emptyList(),
      )
      try {
        val settings = container.settingsRepository.settings.first()
        val wsState = container.projectWorkspaceStore.state.value
        val hydratedFiles = withContext(container.dispatchers.io) {
          val syncDir = java.io.File(container.appContext.cacheDir, "qusin_vercel_upload_sync").apply {
            deleteRecursively()
            mkdirs()
          }
          chosenFiles.map { item ->
            if (item.localTempPath != null || item.sourceUri != null) {
              item
            } else {
              val owner = wsState.remoteOwner
              val repo = wsState.remoteRepo
              val branch = wsState.remoteBranch
              if (owner.isNullOrBlank() || repo.isNullOrBlank() || branch.isNullOrBlank()) {
                throw com.example.core.common.AppErrorException(
                  AppError.Http404("Missing file source for ${item.relativePath}"),
                )
              }
              when (val fetched = container.gitHubRepoRepository.fetchRemoteTextFile(owner, repo, item.relativePath, branch)) {
                is AppResult.Success -> {
                  val dest = PathSecurity.resolveSafeExtractTarget(syncDir, item.relativePath)
                    ?: throw com.example.core.common.AppErrorException(AppError.Http400("Unsafe path: ${item.relativePath}"))
                  dest.parentFile?.mkdirs()
                  java.io.FileOutputStream(dest).use { it.write(fetched.data) }
                  item.copy(localTempPath = dest.absolutePath, sizeBytes = fetched.data.size.toLong())
                }
                is AppResult.Failure -> throw com.example.core.common.AppErrorException(fetched.error)
              }
            }
          }
        }
        val deployRes = container.vercelRepository.deployFiles(
          projectName = targetName,
          projectId = current.vercel.selectedProject?.id,
          isProduction = current.vercel.isProduction,
          framework = current.vercel.framework.trim().ifEmpty { null },
          buildCommand = current.vercel.buildCommand.trim().ifEmpty { null },
          outputDirectory = current.vercel.outputDirectory.trim().ifEmpty { null },
          rootDirectory = current.vercel.rootDirectory.trim().ifEmpty { null },
          files = hydratedFiles,
          openStreamFor = { item -> openStreamForItem(container.appContext, item) },
          concurrency = settings.uploadConcurrency,
          onProgress = { done, total, msg ->
            vercelState.value = vercelState.value.copy(
              progressMessage = "($done/$total) $msg",
            )
          },
        )
        when (deployRes) {
          is AppResult.Success -> {
            var latestDep = deployRes.data
            vercelState.value = vercelState.value.copy(
              activeDeployment = latestDep,
              progressMessage = "Deployment ${latestDep.state}...",
            )
            container.vercelRepository.fetchProjects()

            // Poll live build status briefly so user gets READY or ERROR immediately
            repeat(12) {
              val st = latestDep.state.uppercase()
              if (st == "READY" || st == "ERROR" || st == "CANCELED") return@repeat
              delay(2500L)
              when (val pollRes = container.vercelRepository.getDeployment(latestDep.uid)) {
                is AppResult.Success -> {
                  latestDep = pollRes.data
                  vercelState.value = vercelState.value.copy(
                    activeDeployment = latestDep,
                    progressMessage = "Build status: ${latestDep.state}",
                  )
                }
                is AppResult.Failure -> return@repeat
              }
            }
          }
          is AppResult.Failure -> error.value = deployRes.error
        }
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      vercelState.value = vercelState.value.copy(
        isDeploying = false,
        progressMessage = null,
      )
    }
  }

  fun refreshActiveVercelDeployment() {
    val dep = vercelState.value.activeDeployment ?: return
    viewModelScope.launch {
      when (val res = container.vercelRepository.getDeployment(dep.uid)) {
        is AppResult.Success -> vercelState.value = vercelState.value.copy(activeDeployment = res.data)
        is AppResult.Failure -> error.value = res.error
      }
    }
  }

  fun openVercelDeployBuildLog() {
    val dep = vercelState.value.activeDeployment ?: return
    vercelState.value = vercelState.value.copy(
      showLogDialog = true,
      isLoadingLogs = true,
      buildLogs = emptyList(),
    )
    viewModelScope.launch {
      when (val res = container.vercelRepository.fetchDeploymentBuildLogs(dep.uid)) {
        is AppResult.Success -> {
          val lines = if (res.data.isEmpty() && !dep.errorMessage.isNullOrBlank()) {
            listOf(
              VercelBuildLogLine(
                id = "err",
                timestampMillis = dep.createdAt,
                type = "error",
                text = "[${dep.errorCode ?: dep.state}] ${dep.errorMessage}",
              ),
            )
          } else {
            res.data
          }
          vercelState.value = vercelState.value.copy(
            buildLogs = lines,
            isLoadingLogs = false,
          )
        }
        is AppResult.Failure -> {
          error.value = res.error
          vercelState.value = vercelState.value.copy(isLoadingLogs = false)
        }
      }
    }
  }

  fun closeVercelDeployBuildLog() {
    vercelState.value = vercelState.value.copy(showLogDialog = false)
  }

  fun startUpload(conflictStrategy: ConflictStrategy = ConflictStrategy.ABORT) {
    val current = uiState.value
    val repo = current.selectedRepo ?: run {
      error.value = AppError.Http404("Please connect GitHub and select a target repository")
      return
    }
    val chosenFiles = current.allFiles.filter { it.isSelected }
    if (chosenFiles.isEmpty()) {
      error.value = AppError.Http400("No files selected for upload")
      return
    }

    viewModelScope.launch {
      error.value = null
      conflictPrompt.value = null
      try {
        if (current.checkRemoteSync && conflictStrategy == ConflictStrategy.ABORT && expectedBaseSha != null) {
          val snap = withContext(container.dispatchers.io) {
            container.gitEngine.inspectRemoteBranch(repo.ownerLogin, repo.name, current.selectedBranch)
          }
          if (snap.branchExists && snap.headCommitSha != null && snap.headCommitSha != expectedBaseSha) {
            conflictPrompt.value = ConflictPromptState(
              expectedSha = expectedBaseSha!!,
              remoteHeadSha = snap.headCommitSha,
            )
            return@launch
          }
        }

        container.uploadCoordinator.enqueueUpload(
          projectName = current.projectName,
          owner = repo.ownerLogin,
          repoName = repo.name,
          branch = current.selectedBranch,
          commitMessage = current.commitMessage,
          expectedBaseSha = expectedBaseSha,
          conflictStrategy = conflictStrategy,
          selectedFiles = chosenFiles,
        )
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
    }
  }

  fun dismissConflictPrompt() {
    conflictPrompt.value = null
  }

  fun pauseTask(taskId: String) {
    container.uploadCoordinator.pauseOrCancel(taskId)
  }

  fun resumeOrRetryTask(taskId: String) {
    viewModelScope.launch {
      container.uploadCoordinator.retryOrResume(taskId)
    }
  }

  fun cancelAndRemoveTask(taskId: String) {
    viewModelScope.launch {
      container.uploadCoordinator.removeTask(taskId)
    }
  }

  private data class SourceTuple(
    val projectName: String,
    val files: List<SelectedFileItem>,
    val extFilter: String?,
    val excluded: Set<String>,
    val settings: AppSettings,
  )

  private data class TargetTuple(
    val repos: List<GitHubRepo>,
    val repo: GitHubRepo?,
    val branches: List<GitHubBranch>,
    val branch: String,
    val msg: String,
  )

  private data class MetaTuple(
    val zipItem: SelectedFileItem?,
    val zipMode: ZipMode?,
    val zipSkipped: Int,
    val zipDup: Int,
    val sync: Boolean,
    val scanning: Boolean,
  )

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return UploadViewModel(container) as T
    }
  }
}
