package com.example.upload

import android.content.Context
import android.net.Uri
import com.example.core.common.AppError
import com.example.core.common.AppErrorException
import com.example.core.common.FormatUtils
import com.example.core.security.PathSecurity
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.ZipMode
import com.example.gitlfs.GitLfsClassifier
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class WorkspaceOrigin {
  NONE,
  LOCAL_SAF,
  GITHUB_REPO,
}

data class ProjectWorkspaceState(
  val projectName: String = "My Project",
  val files: List<SelectedFileItem> = emptyList(),
  val origin: WorkspaceOrigin = WorkspaceOrigin.NONE,
  val remoteOwner: String? = null,
  val remoteRepo: String? = null,
  val remoteBranch: String? = null,
  val modifiedPaths: Set<String> = emptySet(),
  val addedPaths: Set<String> = emptySet(),
  val deletedPaths: Set<String> = emptySet(),
  val versionToken: Long = 0L,
) {
  val dirtyCount: Int get() = modifiedPaths.size + addedPaths.size + deletedPaths.size
  val remoteRepoFullName: String?
    get() = if (!remoteOwner.isNullOrBlank() && !remoteRepo.isNullOrBlank()) "$remoteOwner/$remoteRepo" else null
}

class ProjectWorkspaceStore(private val context: Context) {

  private val _state = MutableStateFlow(ProjectWorkspaceState())
  val state: StateFlow<ProjectWorkspaceState> = _state.asStateFlow()

  fun setLocalWorkspace(
    projectName: String,
    files: List<SelectedFileItem>,
  ) {
    _state.update { current ->
      current.copy(
        projectName = projectName.ifBlank { "My Project" },
        files = files,
        origin = WorkspaceOrigin.LOCAL_SAF,
        remoteOwner = null,
        remoteRepo = null,
        remoteBranch = null,
        modifiedPaths = emptySet(),
        addedPaths = emptySet(),
        deletedPaths = emptySet(),
        versionToken = System.currentTimeMillis(),
      )
    }
  }

  fun setRemoteGitHubWorkspace(
    owner: String,
    repo: String,
    branch: String,
    files: List<SelectedFileItem>,
  ) {
    _state.update { current ->
      current.copy(
        projectName = repo,
        files = files,
        origin = WorkspaceOrigin.GITHUB_REPO,
        remoteOwner = owner,
        remoteRepo = repo,
        remoteBranch = branch,
        modifiedPaths = emptySet(),
        addedPaths = emptySet(),
        deletedPaths = emptySet(),
        versionToken = System.currentTimeMillis(),
      )
    }
  }

  fun updateLocalFilesFromUpload(projectName: String, files: List<SelectedFileItem>) {
    val prev = _state.value
    // Avoid clobbering dirty edits if caller passes same base list size & identity; update when new scan arrives
    _state.value = prev.copy(
      projectName = projectName.ifBlank { prev.projectName },
      files = files,
      origin = if (prev.origin == WorkspaceOrigin.GITHUB_REPO && files.any { it.id.startsWith("remote:") }) {
        WorkspaceOrigin.GITHUB_REPO
      } else {
        WorkspaceOrigin.LOCAL_SAF
      },
      versionToken = System.currentTimeMillis(),
    )
  }

  fun saveEditedFile(relativePath: String, content: String): SelectedFileItem {
    val cleanPath = PathSecurity.sanitizeRelativeGitPath(relativePath)
      ?: throw AppErrorException(AppError.Http400("Invalid file path: $relativePath"))

    val bytes = content.toByteArray(StandardCharsets.UTF_8)
    val editDir = File(context.cacheDir, "qusin_edits").apply { mkdirs() }
    val hash = MessageDigest.getInstance("SHA-1")
      .digest(cleanPath.toByteArray(StandardCharsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
    val outFile = File(editDir, "${hash}_${cleanPath.substringAfterLast('/')}")
    FileOutputStream(outFile).use { out ->
      out.write(bytes)
      out.flush()
    }

    val existing = _state.value.files.firstOrNull { it.relativePath == cleanPath }
    val fileName = cleanPath.substringAfterLast('/')
    val newSize = bytes.size.toLong()
    val updatedItem = if (existing != null) {
      existing.copy(
        localTempPath = outFile.absolutePath,
        sizeBytes = newSize,
        isSelected = true,
        lfsClassification = GitLfsClassifier.classify(newSize),
      )
    } else {
      SelectedFileItem(
        id = "edited:$cleanPath:${System.currentTimeMillis()}",
        name = fileName,
        relativePath = cleanPath,
        extension = FormatUtils.extensionOf(fileName),
        fileType = FormatUtils.mimeCategory(fileName),
        sizeBytes = newSize,
        sourceUri = null,
        localTempPath = outFile.absolutePath,
        isSelected = true,
        useLfs = false,
        lfsClassification = GitLfsClassifier.classify(newSize),
      )
    }

    _state.update { current ->
      val replaced = if (existing != null) {
        current.files.map { if (it.relativePath == cleanPath) updatedItem else it }
      } else {
        (current.files + updatedItem).sortedBy { it.relativePath.lowercase() }
      }
      current.copy(
        files = replaced,
        modifiedPaths = if (existing != null && cleanPath !in current.addedPaths) {
          current.modifiedPaths + cleanPath
        } else {
          current.modifiedPaths
        },
        addedPaths = if (existing == null) current.addedPaths + cleanPath else current.addedPaths,
        deletedPaths = current.deletedPaths - cleanPath,
        versionToken = System.currentTimeMillis(),
      )
    }
    return updatedItem
  }

  fun markFileDeleted(relativePath: String) {
    val cleanPath = PathSecurity.sanitizeRelativeGitPath(relativePath) ?: return
    _state.update { current ->
      val remaining = current.files.filterNot { it.relativePath == cleanPath }
      val wasAddedLocally = cleanPath in current.addedPaths
      current.copy(
        files = remaining,
        addedPaths = current.addedPaths - cleanPath,
        modifiedPaths = current.modifiedPaths - cleanPath,
        deletedPaths = if (!wasAddedLocally && current.origin == WorkspaceOrigin.GITHUB_REPO) {
          current.deletedPaths + cleanPath
        } else {
          current.deletedPaths
        },
        versionToken = System.currentTimeMillis(),
      )
    }
  }

  fun clearModifiedMarks() {
    _state.update {
      it.copy(
        modifiedPaths = emptySet(),
        addedPaths = emptySet(),
        deletedPaths = emptySet(),
      )
    }
  }
}
