package com.example.domain.repository

import android.net.Uri
import com.example.core.common.AppLanguage
import com.example.core.common.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.GitHubBranch
import com.example.domain.model.GitHubCommit
import com.example.domain.model.GitHubRepo
import com.example.domain.model.GitHubUser
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.TargetPlatform
import com.example.domain.model.UploadHistoryModel
import com.example.domain.model.UploadTaskModel
import com.example.domain.model.VercelBuildLogLine
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelEnvVar
import com.example.domain.model.VercelProject
import com.example.domain.model.VercelTeam
import com.example.domain.model.VercelUser
import com.example.domain.model.WorkflowJobSummary
import com.example.domain.model.WorkflowRunSummary
import java.io.InputStream
import kotlinx.coroutines.flow.Flow

interface GitHubAuthRepository {
  val currentUser: Flow<GitHubUser?>
  suspend fun hasSavedToken(): Boolean
  suspend fun validateAndSaveToken(token: String): AppResult<GitHubUser>
  suspend fun completeOAuthLogin(callbackUri: Uri): AppResult<GitHubUser>
  suspend fun refreshSavedSession(): AppResult<GitHubUser>
  suspend fun disconnect(clearCredentials: Boolean)
}

interface GitHubRepoRepository {
  val cachedRepos: Flow<List<GitHubRepo>>
  suspend fun fetchRepositories(query: String = ""): AppResult<List<GitHubRepo>>
  suspend fun createRepository(name: String, description: String?, isPrivate: Boolean): AppResult<GitHubRepo>
  suspend fun fetchBranches(owner: String, repo: String): AppResult<List<GitHubBranch>>
  suspend fun createBranch(owner: String, repo: String, newBranch: String, fromSha: String): AppResult<GitHubBranch>
  suspend fun fetchCommits(owner: String, repo: String, branch: String): AppResult<List<GitHubCommit>>
  suspend fun downloadRepoZipball(owner: String, repo: String, ref: String, destinationFilePath: String): AppResult<Int>
  suspend fun fetchRepoFiles(owner: String, repo: String, branch: String): AppResult<List<SelectedFileItem>>
  suspend fun fetchRemoteTextFile(owner: String, repo: String, path: String, ref: String): AppResult<ByteArray>
  suspend fun fetchWorkflowRuns(owner: String, repo: String): AppResult<List<WorkflowRunSummary>>
  suspend fun fetchWorkflowJobs(owner: String, repo: String, runId: Long): AppResult<List<WorkflowJobSummary>>
  suspend fun fetchJobLogText(owner: String, repo: String, jobId: Long): AppResult<String>
  suspend fun downloadWorkflowRunLogsZip(owner: String, repo: String, runId: Long, destinationFilePath: String): AppResult<Int>
}

interface VercelRepository {
  val currentUser: Flow<VercelUser?>
  val cachedProjects: Flow<List<VercelProject>>
  val teams: Flow<List<VercelTeam>>
  val selectedTeamId: Flow<String>
  suspend fun hasSavedToken(): Boolean
  suspend fun validateAndSaveToken(token: String): AppResult<VercelUser>
  suspend fun refreshSavedSession(): AppResult<VercelUser>
  suspend fun disconnect(clearCredentials: Boolean)
  fun selectTeam(teamId: String)
  suspend fun fetchTeams(): AppResult<List<VercelTeam>>
  suspend fun fetchProjects(search: String = ""): AppResult<List<VercelProject>>
  suspend fun createProject(
    name: String,
    framework: String? = null,
    buildCommand: String? = null,
    outputDirectory: String? = null,
    rootDirectory: String? = null,
  ): AppResult<VercelProject>
  suspend fun fetchDeployments(projectId: String? = null): AppResult<List<VercelDeployment>>
  suspend fun getDeployment(deploymentId: String): AppResult<VercelDeployment>
  suspend fun fetchDeploymentBuildLogs(deploymentId: String): AppResult<List<VercelBuildLogLine>>
  suspend fun fetchProjectEnvVars(projectId: String): AppResult<List<VercelEnvVar>>
  suspend fun addProjectEnvVar(
    projectId: String,
    key: String,
    value: String,
    targets: List<String> = listOf("production", "preview", "development"),
  ): AppResult<Unit>
  suspend fun deployFiles(
    projectName: String,
    projectId: String?,
    isProduction: Boolean,
    framework: String?,
    buildCommand: String?,
    outputDirectory: String?,
    rootDirectory: String?,
    files: List<SelectedFileItem>,
    openStreamFor: (SelectedFileItem) -> InputStream,
    concurrency: Int,
    onProgress: (uploadedFiles: Int, totalFiles: Int, message: String) -> Unit,
  ): AppResult<VercelDeployment>
}

interface HistoryRepository {
  val historyItems: Flow<List<UploadHistoryModel>>
  val activeTasks: Flow<List<UploadTaskModel>>
  val totalCompletedUploads: Flow<Int>
  val totalUploadedBytes: Flow<Long>
  suspend fun saveHistory(item: UploadHistoryModel)
  suspend fun upsertTask(task: UploadTaskModel)
  suspend fun getTaskById(taskId: String): UploadTaskModel?
  suspend fun clearLocalHistory()
}

interface SettingsRepository {
  val settings: Flow<AppSettings>
  suspend fun setActivePlatform(platform: TargetPlatform)
  suspend fun setDarkMode(dark: Boolean)
  suspend fun setLanguage(language: AppLanguage)
  suspend fun setDefaultRepoAndBranch(repoFullName: String, branch: String)
  suspend fun setDefaultVercelProject(projectId: String, projectName: String, teamId: String)
  suspend fun setDefaultCommitMessage(message: String)
  suspend fun setLfsConfig(enabled: Boolean, thresholdMb: Int)
  suspend fun setUploadConcurrency(concurrency: Int)
  suspend fun setMaxExtractionSizeMb(maxMb: Int)
  suspend fun setExcludedFolders(folders: Set<String>)
}
