package com.example.feature.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppError
import com.example.core.common.AppErrorException
import com.example.core.common.AppResult
import com.example.core.security.PathSecurity
import com.example.data.AppContainer
import com.example.domain.model.ConflictStrategy
import com.example.domain.model.GitHubRepo
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.TargetPlatform
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelProject
import com.example.upload.WorkspaceOrigin
import com.example.upload.openStreamForItem
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExplorerFolderEntry(
  val name: String,
  val fullPath: String,
  val fileCount: Int,
  val modifiedInsideCount: Int,
)

data class OpenEditorState(
  val relativePath: String,
  val originalContent: String,
  val editedContent: String,
  val isBinary: Boolean = false,
  val sizeBytes: Long = 0L,
  val isLoading: Boolean = false,
) {
  val isDirty: Boolean get() = !isBinary && editedContent != originalContent
}

data class ProjectFilesUiState(
  val activePlatform: TargetPlatform = TargetPlatform.GITHUB,
  val projectName: String = "My Project",
  val origin: WorkspaceOrigin = WorkspaceOrigin.NONE,
  val remoteRepoFullName: String? = null,
  val remoteBranch: String? = null,
  val currentDirectory: String = "",
  val showFlatAllFiles: Boolean = false,
  val searchQuery: String = "",
  val foldersInCurrentDir: List<ExplorerFolderEntry> = emptyList(),
  val filesInCurrentDir: List<SelectedFileItem> = emptyList(),
  val totalFilesCount: Int = 0,
  val modifiedPaths: Set<String> = emptySet(),
  val addedPaths: Set<String> = emptySet(),
  val deletedPaths: Set<String> = emptySet(),
  val dirtyCount: Int = 0,
  val repos: List<GitHubRepo> = emptyList(),
  val vercelProjects: List<VercelProject> = emptyList(),
  val editor: OpenEditorState? = null,
  val isLoadingTree: Boolean = false,
  val isPushingOrDeploying: Boolean = false,
  val progressMessage: String? = null,
  val lastDeployment: VercelDeployment? = null,
  val statusBanner: String? = null,
  val error: AppError? = null,
)

class ProjectFilesViewModel(
  private val container: AppContainer,
) : ViewModel() {

  private val currentDirectory = MutableStateFlow("")
  private val showFlatAllFiles = MutableStateFlow(false)
  private val searchQuery = MutableStateFlow("")
  private val editorState = MutableStateFlow<OpenEditorState?>(null)
  private val isLoadingTree = MutableStateFlow(false)
  private val isPushingOrDeploying = MutableStateFlow(false)
  private val progressMessage = MutableStateFlow<String?>(null)
  private val lastDeployment = MutableStateFlow<VercelDeployment?>(null)
  private val statusBanner = MutableStateFlow<String?>(null)
  private val error = MutableStateFlow<AppError?>(null)

  private val navPart = combine(
    currentDirectory,
    showFlatAllFiles,
    searchQuery,
    editorState,
  ) { dir, flat, query, editor ->
    NavPart(dir, flat, query, editor)
  }

  private val opsPart = combine(
    isLoadingTree,
    isPushingOrDeploying,
    progressMessage,
    lastDeployment,
    statusBanner,
  ) { loadingTree, busy, msg, dep, banner ->
    OpsPart(loadingTree, busy, msg, dep, banner)
  }

  val uiState: StateFlow<ProjectFilesUiState> = combine(
    container.projectWorkspaceStore.state,
    container.settingsRepository.settings,
    container.gitHubRepoRepository.cachedRepos,
    container.vercelRepository.cachedProjects,
    navPart,
    opsPart,
    error,
  ) { flows ->
    val ws = flows[0] as com.example.upload.ProjectWorkspaceState
    val settings = flows[1] as com.example.domain.model.AppSettings
    @Suppress("UNCHECKED_CAST")
    val repos = flows[2] as List<GitHubRepo>
    @Suppress("UNCHECKED_CAST")
    val vProjects = flows[3] as List<VercelProject>
    val nav = flows[4] as NavPart
    val ops = flows[5] as OpsPart
    val err = flows[6] as AppError?

    val dirtySet = ws.modifiedPaths + ws.addedPaths
    val query = nav.query.trim()

    val (folders, visibleFiles) = if (nav.showFlat || query.isNotEmpty()) {
      val matching = if (query.isEmpty()) {
        ws.files
      } else {
        ws.files.filter {
          it.relativePath.contains(query, ignoreCase = true) ||
            it.name.contains(query, ignoreCase = true)
        }
      }
      emptyList<ExplorerFolderEntry>() to matching
    } else {
      computeDirectoryEntries(
        files = ws.files,
        currentDir = nav.currentDir,
        dirtyPaths = dirtySet,
      )
    }

    ProjectFilesUiState(
      activePlatform = settings.activePlatform,
      projectName = ws.projectName,
      origin = ws.origin,
      remoteRepoFullName = ws.remoteRepoFullName,
      remoteBranch = ws.remoteBranch,
      currentDirectory = nav.currentDir,
      showFlatAllFiles = nav.showFlat,
      searchQuery = nav.query,
      foldersInCurrentDir = folders,
      filesInCurrentDir = visibleFiles,
      totalFilesCount = ws.files.size,
      modifiedPaths = ws.modifiedPaths,
      addedPaths = ws.addedPaths,
      deletedPaths = ws.deletedPaths,
      dirtyCount = ws.dirtyCount,
      repos = repos,
      vercelProjects = vProjects,
      editor = nav.editor,
      isLoadingTree = ops.loadingTree,
      isPushingOrDeploying = ops.busy,
      progressMessage = ops.progressMsg,
      lastDeployment = ops.deployment,
      statusBanner = ops.banner,
      error = err,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = ProjectFilesUiState(),
  )

  fun openDirectory(path: String) {
    currentDirectory.value = path.trim('/')
  }

  fun navigateUp() {
    val cur = currentDirectory.value
    if (cur.isEmpty()) return
    currentDirectory.value = if ('/' in cur) cur.substringBeforeLast('/') else ""
  }

  fun setShowFlatAllFiles(flat: Boolean) {
    showFlatAllFiles.value = flat
  }

  fun updateSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun loadGitHubRepoTree(repo: GitHubRepo, branch: String? = null) {
    val targetBranch = branch?.ifBlank { null } ?: repo.defaultBranch
    viewModelScope.launch {
      isLoadingTree.value = true
      error.value = null
      statusBanner.value = null
      when (val res = container.gitHubRepoRepository.fetchRepoFiles(repo.ownerLogin, repo.name, targetBranch)) {
        is AppResult.Success -> {
          container.projectWorkspaceStore.setRemoteGitHubWorkspace(
            owner = repo.ownerLogin,
            repo = repo.name,
            branch = targetBranch,
            files = res.data,
          )
          currentDirectory.value = ""
          statusBanner.value = "Loaded ${res.data.size} files from ${repo.fullName}@$targetBranch"
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoadingTree.value = false
    }
  }

  fun openFileInEditor(item: SelectedFileItem) {
    val binaryExt = item.extension.lowercase() in BINARY_EXTENSIONS
    if (binaryExt || item.sizeBytes > MAX_EDITOR_BYTES) {
      editorState.value = OpenEditorState(
        relativePath = item.relativePath,
        originalContent = "",
        editedContent = "",
        isBinary = true,
        sizeBytes = item.sizeBytes,
        isLoading = false,
      )
      return
    }

    editorState.value = OpenEditorState(
      relativePath = item.relativePath,
      originalContent = "",
      editedContent = "",
      isBinary = false,
      sizeBytes = item.sizeBytes,
      isLoading = true,
    )

    viewModelScope.launch {
      error.value = null
      try {
        val bytes = readItemBytes(item)
        val hasNul = bytes.take(4096).any { it == 0.toByte() }
        if (hasNul || bytes.size > MAX_EDITOR_BYTES) {
          editorState.value = OpenEditorState(
            relativePath = item.relativePath,
            originalContent = "",
            editedContent = "",
            isBinary = true,
            sizeBytes = bytes.size.toLong(),
            isLoading = false,
          )
        } else {
          val text = String(bytes, StandardCharsets.UTF_8)
          editorState.value = OpenEditorState(
            relativePath = item.relativePath,
            originalContent = text,
            editedContent = text,
            isBinary = false,
            sizeBytes = bytes.size.toLong(),
            isLoading = false,
          )
        }
      } catch (t: Throwable) {
        editorState.value = null
        error.value = AppError.fromThrowable(t)
      }
    }
  }

  fun updateEditorContent(newText: String) {
    val cur = editorState.value ?: return
    editorState.value = cur.copy(editedContent = newText)
  }

  fun revertEditorChanges() {
    val cur = editorState.value ?: return
    editorState.value = cur.copy(editedContent = cur.originalContent)
  }

  fun saveEditorFile() {
    val cur = editorState.value ?: return
    if (cur.isBinary) return
    try {
      val updated = container.projectWorkspaceStore.saveEditedFile(
        relativePath = cur.relativePath,
        content = cur.editedContent,
      )
      editorState.value = cur.copy(
        originalContent = cur.editedContent,
        sizeBytes = updated.sizeBytes,
      )
      statusBanner.value = "Saved ${cur.relativePath} in project workspace."
    } catch (t: Throwable) {
      error.value = AppError.fromThrowable(t)
    }
  }

  fun createNewTextFile(relativePath: String, initialContent: String = "") {
    val clean = PathSecurity.sanitizeRelativeGitPath(relativePath)
    if (clean == null) {
      error.value = AppError.Http400("Invalid relative file path: $relativePath")
      return
    }
    try {
      val item = container.projectWorkspaceStore.saveEditedFile(clean, initialContent)
      val parentDir = if ('/' in clean) clean.substringBeforeLast('/') else ""
      currentDirectory.value = parentDir
      openFileInEditor(item)
      statusBanner.value = "Created $clean"
    } catch (t: Throwable) {
      error.value = AppError.fromThrowable(t)
    }
  }

  fun deleteFile(relativePath: String) {
    container.projectWorkspaceStore.markFileDeleted(relativePath)
    if (editorState.value?.relativePath == relativePath) {
      editorState.value = null
    }
    statusBanner.value = "Removed $relativePath from workspace."
  }

  fun closeEditor() {
    editorState.value = null
  }

  fun exportEditedFileToUri(uri: Uri) {
    val cur = editorState.value ?: return
    viewModelScope.launch {
      when (val res = container.buildLogExporter.writeBytesToUri(uri, cur.editedContent.toByteArray(StandardCharsets.UTF_8))) {
        is AppResult.Success -> statusBanner.value = "Exported ${cur.relativePath}"
        is AppResult.Failure -> error.value = res.error
      }
    }
  }

  fun pushChangesToGitHub(
    repo: GitHubRepo,
    branch: String,
    commitMessage: String,
    pushOnlyModified: Boolean,
  ) {
    val ws = container.projectWorkspaceStore.state.value
    val filesToPush = if (pushOnlyModified && ws.origin == WorkspaceOrigin.GITHUB_REPO) {
      val targetPaths = ws.modifiedPaths + ws.addedPaths
      ws.files.filter { it.relativePath in targetPaths && it.localTempPath != null }
    } else {
      ws.files.filter { it.isSelected && (it.localTempPath != null || it.sourceUri != null) }
    }
    val deletes = if (ws.origin == WorkspaceOrigin.GITHUB_REPO) ws.deletedPaths.toList() else emptyList()

    if (filesToPush.isEmpty() && deletes.isEmpty()) {
      error.value = AppError.Http400("No modified or staged local files to push to GitHub.")
      return
    }

    viewModelScope.launch {
      isPushingOrDeploying.value = true
      error.value = null
      statusBanner.value = null
      try {
        container.uploadCoordinator.enqueueUpload(
          projectName = ws.projectName,
          owner = repo.ownerLogin,
          repoName = repo.name,
          branch = branch.ifBlank { repo.defaultBranch },
          commitMessage = commitMessage.ifBlank { "Update ${filesToPush.size} file(s) via Qusin Editor" },
          expectedBaseSha = null,
          conflictStrategy = ConflictStrategy.SYNC_AND_STACK,
          selectedFiles = filesToPush,
          filesToDelete = deletes,
          updateMode = if (pushOnlyModified && ws.origin == WorkspaceOrigin.GITHUB_REPO) "EDITOR_PATCH" else "WORKSPACE_PUSH",
          addedCount = ws.addedPaths.size,
          modifiedCount = ws.modifiedPaths.size,
        )
        container.projectWorkspaceStore.clearModifiedMarks()
        statusBanner.value = "Queued push to ${repo.fullName}@$branch (${filesToPush.size} updated, ${deletes.size} deleted)."
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      isPushingOrDeploying.value = false
    }
  }

  fun deployWorkspaceToVercel(
    projectName: String,
    projectId: String?,
    isProduction: Boolean,
  ) {
    val ws = container.projectWorkspaceStore.state.value
    if (ws.files.isEmpty()) {
      error.value = AppError.Http400("Workspace is empty. Select a folder/ZIP or load a GitHub repository first.")
      return
    }

    viewModelScope.launch {
      isPushingOrDeploying.value = true
      error.value = null
      statusBanner.value = null
      progressMessage.value = "Preparing ${ws.files.size} workspace files for Vercel..."
      try {
        val settings = container.settingsRepository.settings.first()
        val readyFiles = materializeRemoteFilesIfNeeded(ws.files, ws.remoteOwner, ws.remoteRepo, ws.remoteBranch)
        val deployRes = container.vercelRepository.deployFiles(
          projectName = projectName.ifBlank { ws.projectName },
          projectId = projectId,
          isProduction = isProduction,
          framework = null,
          buildCommand = null,
          outputDirectory = null,
          rootDirectory = null,
          files = readyFiles,
          openStreamFor = { item -> openStreamForItem(container.appContext, item) },
          concurrency = settings.uploadConcurrency,
          onProgress = { done, total, msg ->
            progressMessage.value = "($done/$total) $msg"
          },
        )
        when (deployRes) {
          is AppResult.Success -> {
            lastDeployment.value = deployRes.data
            container.projectWorkspaceStore.clearModifiedMarks()
            statusBanner.value = "Vercel deployment created: ${deployRes.data.url} (${deployRes.data.state})"
          }
          is AppResult.Failure -> error.value = deployRes.error
        }
      } catch (t: Throwable) {
        error.value = AppError.fromThrowable(t)
      }
      progressMessage.value = null
      isPushingOrDeploying.value = false
    }
  }

  private suspend fun materializeRemoteFilesIfNeeded(
    files: List<SelectedFileItem>,
    owner: String?,
    repo: String?,
    branch: String?,
  ): List<SelectedFileItem> {
    val needHydrate = files.any { it.localTempPath == null && it.sourceUri == null }
    if (!needHydrate) return files.filter { it.isSelected }
    if (owner.isNullOrBlank() || repo.isNullOrBlank() || branch.isNullOrBlank()) {
      return files.filter { it.isSelected && (it.localTempPath != null || it.sourceUri != null) }
    }

    return withContext(container.dispatchers.io) {
      val syncDir = File(container.appContext.cacheDir, "qusin_vercel_sync_${repo.hashCode()}").apply {
        deleteRecursively()
        mkdirs()
      }
      files.filter { it.isSelected }.map { item ->
        if (item.localTempPath != null || item.sourceUri != null) {
          item
        } else {
          val fetched = container.gitHubRepoRepository.fetchRemoteTextFile(owner, repo, item.relativePath, branch)
          when (fetched) {
            is AppResult.Success -> {
              val dest = PathSecurity.resolveSafeExtractTarget(syncDir, item.relativePath)
                ?: throw AppErrorException(AppError.Http400("Unsafe path: ${item.relativePath}"))
              dest.parentFile?.mkdirs()
              FileOutputStream(dest).use { it.write(fetched.data) }
              item.copy(localTempPath = dest.absolutePath, sizeBytes = fetched.data.size.toLong())
            }
            is AppResult.Failure -> throw AppErrorException(fetched.error)
          }
        }
      }
    }
  }

  private suspend fun readItemBytes(item: SelectedFileItem): ByteArray {
    if (item.localTempPath != null || item.sourceUri != null) {
      return withContext(container.dispatchers.io) {
        openStreamForItem(container.appContext, item).use { it.readBytes() }
      }
    }
    val ws = container.projectWorkspaceStore.state.value
    val owner = ws.remoteOwner
    val repo = ws.remoteRepo
    val branch = ws.remoteBranch
    if (!owner.isNullOrBlank() && !repo.isNullOrBlank() && !branch.isNullOrBlank()) {
      return when (val res = container.gitHubRepoRepository.fetchRemoteTextFile(owner, repo, item.relativePath, branch)) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> throw AppErrorException(res.error)
      }
    }
    throw AppErrorException(AppError.Http404("File source unavailable for ${item.relativePath}"))
  }

  private fun computeDirectoryEntries(
    files: List<SelectedFileItem>,
    currentDir: String,
    dirtyPaths: Set<String>,
  ): Pair<List<ExplorerFolderEntry>, List<SelectedFileItem>> {
    val prefix = if (currentDir.isEmpty()) "" else "$currentDir/"
    val folderCounts = linkedMapOf<String, Pair<Int, Int>>()
    val directFiles = mutableListOf<SelectedFileItem>()

    for (file in files) {
      if (prefix.isNotEmpty() && !file.relativePath.startsWith(prefix)) continue
      val remainder = if (prefix.isEmpty()) file.relativePath else file.relativePath.removePrefix(prefix)
      val slashIdx = remainder.indexOf('/')
      if (slashIdx > 0) {
        val folderName = remainder.substring(0, slashIdx)
        val folderPath = if (prefix.isEmpty()) folderName else "$prefix$folderName"
        val prev = folderCounts[folderPath] ?: (0 to 0)
        val modInc = if (file.relativePath in dirtyPaths) 1 else 0
        folderCounts[folderPath] = (prev.first + 1) to (prev.second + modInc)
      } else {
        directFiles.add(file)
      }
    }

    val folders = folderCounts.entries.map { (path, counts) ->
      ExplorerFolderEntry(
        name = path.substringAfterLast('/'),
        fullPath = path,
        fileCount = counts.first,
        modifiedInsideCount = counts.second,
      )
    }.sortedBy { it.name.lowercase() }

    return folders to directFiles.sortedBy { it.name.lowercase() }
  }

  private data class NavPart(
    val currentDir: String,
    val showFlat: Boolean,
    val query: String,
    val editor: OpenEditorState?,
  )

  private data class OpsPart(
    val loadingTree: Boolean,
    val busy: Boolean,
    val progressMsg: String?,
    val deployment: VercelDeployment?,
    val banner: String?,
  )

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ProjectFilesViewModel(container) as T
    }
  }

  companion object {
    private const val MAX_EDITOR_BYTES = 1_500_000L
    private val BINARY_EXTENSIONS = setOf(
      "apk", "aab", "zip", "tar", "gz", "7z", "rar",
      "png", "jpg", "jpeg", "webp", "gif", "ico",
      "ttf", "otf", "woff", "woff2",
      "so", "dex", "jar", "jks", "keystore", "pdf", "mp4", "mp3",
    )
  }
}
