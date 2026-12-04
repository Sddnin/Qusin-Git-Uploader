package com.example.feature.repository

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppError
import com.example.core.common.AppResult
import com.example.core.security.GitHubOAuthManager
import com.example.core.storage.BuildLogExporter
import com.example.data.AppContainer
import com.example.domain.model.GitHubBranch
import com.example.domain.model.GitHubCommit
import com.example.domain.model.GitHubRepo
import com.example.domain.model.GitHubUser
import com.example.domain.model.TargetPlatform
import com.example.domain.model.WorkflowJobSummary
import com.example.domain.model.WorkflowRunSummary
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RepositoryUiState(
  val activePlatform: TargetPlatform = TargetPlatform.GITHUB,
  val user: GitHubUser? = null,
  val hasToken: Boolean = false,
  val repos: List<GitHubRepo> = emptyList(),
  val searchQuery: String = "",
  val selectedRepo: GitHubRepo? = null,
  val branches: List<GitHubBranch> = emptyList(),
  val selectedBranch: String = "main",
  val commits: List<GitHubCommit> = emptyList(),
  val workflowRuns: List<WorkflowRunSummary> = emptyList(),
  val failuresOnlyFilter: Boolean = false,
  val inspectingRun: WorkflowRunSummary? = null,
  val inspectingRunJobs: List<WorkflowJobSummary> = emptyList(),
  val inspectingJobTitle: String? = null,
  val inspectingJobLogLines: List<BuildLogEntryLine> = emptyList(),
  val isLoadingActions: Boolean = false,
  val isLoadingJobLog: Boolean = false,
  val isLoading: Boolean = false,
  val isLoadingBranches: Boolean = false,
  val isOAuthInProgress: Boolean = false,
  val oauthClientId: String = "",
  val oauthRedirectUri: String = GitHubOAuthManager.REDIRECT_URI,
  val error: AppError? = null,
  val infoBanner: String? = null,
)

class RepositoryViewModel(
  private val container: AppContainer,
) : ViewModel() {

  val logExporter: BuildLogExporter = container.buildLogExporter

  private val searchQuery = MutableStateFlow("")
  private val selectedRepo = MutableStateFlow<GitHubRepo?>(null)
  private val branches = MutableStateFlow<List<GitHubBranch>>(emptyList())
  private val selectedBranch = MutableStateFlow("main")
  private val commits = MutableStateFlow<List<GitHubCommit>>(emptyList())
  private val workflowRuns = MutableStateFlow<List<WorkflowRunSummary>>(emptyList())
  private val failuresOnlyFilter = MutableStateFlow(false)
  private val inspectingRun = MutableStateFlow<WorkflowRunSummary?>(null)
  private val inspectingRunJobs = MutableStateFlow<List<WorkflowJobSummary>>(emptyList())
  private val inspectingJobTitle = MutableStateFlow<String?>(null)
  private val inspectingJobLogLines = MutableStateFlow<List<BuildLogEntryLine>>(emptyList())
  private val isLoadingActions = MutableStateFlow(false)
  private val isLoadingJobLog = MutableStateFlow(false)
  private val isLoading = MutableStateFlow(false)
  private val isLoadingBranches = MutableStateFlow(false)
  private val isOAuthInProgress = MutableStateFlow(false)
  private val oauthClientId = MutableStateFlow(container.oauthManager.getConfiguredClientId())
  private val error = MutableStateFlow<AppError?>(null)
  private val infoBanner = MutableStateFlow<String?>(null)
  private var lastConsumedCallbackUri: String? = null

  private val repoStatePart = combine(
    container.gitHubAuthRepository.currentUser,
    container.gitHubRepoRepository.cachedRepos,
    searchQuery,
    selectedRepo,
    branches,
  ) { user, repos, query, selRepo, branchList ->
    RepoTuple(user, repos, query, selRepo, branchList)
  }

  private val statusPart = combine(
    selectedBranch,
    commits,
    isLoading,
    isLoadingBranches,
    error,
  ) { selBranch, commitList, loading, branchLoading, err ->
    StatusTuple(selBranch, commitList, loading, branchLoading, err)
  }

  private val oauthPart = combine(
    isOAuthInProgress,
    oauthClientId,
    infoBanner,
  ) { inProgress, clientId, banner ->
    Triple(inProgress, clientId, banner)
  }

  private val actionsPart1 = combine(
    workflowRuns,
    failuresOnlyFilter,
    inspectingRun,
    inspectingRunJobs,
  ) { runs, failuresOnly, inspRun, jobs ->
    ActionsTuple1(runs, failuresOnly, inspRun, jobs)
  }

  private val actionsPart2 = combine(
    inspectingJobTitle,
    inspectingJobLogLines,
    isLoadingActions,
    isLoadingJobLog,
  ) { jobTitle, lines, loadingAct, loadingLog ->
    ActionsTuple2(jobTitle, lines, loadingAct, loadingLog)
  }

  val uiState: StateFlow<RepositoryUiState> = combine(
    repoStatePart,
    statusPart,
    oauthPart,
    actionsPart1,
    actionsPart2,
    container.settingsRepository.settings,
  ) { flows ->
    val r = flows[0] as RepoTuple
    val s = flows[1] as StatusTuple
    @Suppress("UNCHECKED_CAST")
    val oauth = flows[2] as Triple<Boolean, String, String?>
    val act1 = flows[3] as ActionsTuple1
    val act2 = flows[4] as ActionsTuple2
    val settings = flows[5] as com.example.domain.model.AppSettings

    val filtered = if (r.query.isBlank()) {
      r.repos
    } else {
      r.repos.filter {
        it.fullName.contains(r.query, ignoreCase = true) ||
          it.description.orEmpty().contains(r.query, ignoreCase = true)
      }
    }
    val filteredRuns = if (act1.failuresOnly) {
      act1.runs.filter { it.isFailure }
    } else {
      act1.runs
    }
    RepositoryUiState(
      activePlatform = settings.activePlatform,
      user = r.user,
      hasToken = r.user != null,
      repos = filtered,
      searchQuery = r.query,
      selectedRepo = r.selRepo,
      branches = r.branchList,
      selectedBranch = s.selectedBranch,
      commits = s.commits,
      workflowRuns = filteredRuns,
      failuresOnlyFilter = act1.failuresOnly,
      inspectingRun = act1.inspectingRun,
      inspectingRunJobs = act1.jobs,
      inspectingJobTitle = act2.jobTitle,
      inspectingJobLogLines = act2.lines,
      isLoadingActions = act2.loadingActions,
      isLoadingJobLog = act2.loadingJobLog,
      isLoading = s.loading,
      isLoadingBranches = s.branchLoading,
      isOAuthInProgress = oauth.first,
      oauthClientId = oauth.second,
      error = s.error,
      infoBanner = oauth.third,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = RepositoryUiState(oauthClientId = container.oauthManager.getConfiguredClientId()),
  )

  init {
    refreshAll()
    observeOAuthCallbacks()
  }

  private fun observeOAuthCallbacks() {
    viewModelScope.launch {
      container.oauthCallbacks.collect { uri ->
        val raw = uri.toString()
        if (raw == lastConsumedCallbackUri) return@collect
        lastConsumedCallbackUri = raw

        isOAuthInProgress.value = false
        isLoading.value = true
        error.value = null
        infoBanner.value = null
        when (val res = container.gitHubAuthRepository.completeOAuthLogin(uri)) {
          is AppResult.Success -> {
            infoBanner.value = "Connected @${res.data.login} via GitHub OAuth"
            refreshRepositories()
          }
          is AppResult.Failure -> {
            error.value = res.error
          }
        }
        isLoading.value = false
      }
    }
  }

  fun updateSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun saveOAuthClientId(clientId: String) {
    container.oauthManager.saveCustomClientId(clientId)
    oauthClientId.value = container.oauthManager.getConfiguredClientId()
    error.value = null
    if (oauthClientId.value.isNotEmpty()) {
      infoBanner.value = "Saved OAuth Client ID"
    }
  }

  fun startBrowserOAuth(
    clientIdInput: String? = null,
    launchBrowserTab: (Uri) -> AppResult<Unit>,
  ) {
    if (!clientIdInput.isNullOrBlank()) {
      saveOAuthClientId(clientIdInput)
    }
    val effectiveId = oauthClientId.value.trim()
    error.value = null
    infoBanner.value = null
    when (val authRes = container.oauthManager.beginAuthorization(effectiveId)) {
      is AppResult.Failure -> {
        isOAuthInProgress.value = false
        error.value = authRes.error
      }
      is AppResult.Success -> {
        isOAuthInProgress.value = true
        when (val launchRes = launchBrowserTab(authRes.data)) {
          is AppResult.Success -> Unit
          is AppResult.Failure -> {
            isOAuthInProgress.value = false
            container.oauthManager.cancelPendingSession()
            error.value = launchRes.error
          }
        }
      }
    }
  }

  fun cancelPendingOAuth() {
    container.oauthManager.cancelPendingSession()
    isOAuthInProgress.value = false
  }

  fun notifyInfo(message: String) {
    infoBanner.value = message
  }

  fun connectWithToken(token: String) {
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      infoBanner.value = null
      when (val res = container.gitHubAuthRepository.validateAndSaveToken(token)) {
        is AppResult.Success -> {
          infoBanner.value = "Connected @${res.data.login}"
          refreshRepositories()
        }
        is AppResult.Failure -> {
          error.value = res.error
        }
      }
      isLoading.value = false
    }
  }

  fun disconnect(deleteCredentials: Boolean) {
    viewModelScope.launch {
      container.gitHubAuthRepository.disconnect(clearCredentials = deleteCredentials)
      selectedRepo.value = null
      branches.value = emptyList()
      commits.value = emptyList()
      workflowRuns.value = emptyList()
      error.value = null
      infoBanner.value = if (deleteCredentials) "Credentials wiped from Keystore" else "Disconnected session"
    }
  }

  fun setActivePlatform(platform: TargetPlatform) {
    viewModelScope.launch {
      container.settingsRepository.setActivePlatform(platform)
    }
  }

  fun refreshAll() {
    viewModelScope.launch {
      if (!container.gitHubAuthRepository.hasSavedToken()) return@launch
      isLoading.value = true
      error.value = null
      when (val res = container.gitHubAuthRepository.refreshSavedSession()) {
        is AppResult.Success -> refreshRepositories()
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun refreshRepositories() {
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      when (val res = container.gitHubRepoRepository.fetchRepositories()) {
        is AppResult.Success -> {
          if (selectedRepo.value == null && res.data.isNotEmpty()) {
            selectRepository(res.data.first())
          }
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun selectRepository(repo: GitHubRepo) {
    selectedRepo.value = repo
    selectedBranch.value = repo.defaultBranch
    viewModelScope.launch {
      container.settingsRepository.setDefaultRepoAndBranch(repo.fullName, repo.defaultBranch)
      loadBranchesAndCommits(repo)
      loadWorkflowRuns(repo)
    }
  }

  fun selectBranch(branchName: String) {
    val repo = selectedRepo.value ?: return
    selectedBranch.value = branchName
    viewModelScope.launch {
      container.settingsRepository.setDefaultRepoAndBranch(repo.fullName, branchName)
      when (val commitRes = container.gitHubRepoRepository.fetchCommits(repo.ownerLogin, repo.name, branchName)) {
        is AppResult.Success -> commits.value = commitRes.data
        is AppResult.Failure -> commits.value = emptyList()
      }
    }
  }

  private suspend fun loadBranchesAndCommits(repo: GitHubRepo) {
    isLoadingBranches.value = true
    when (val bRes = container.gitHubRepoRepository.fetchBranches(repo.ownerLogin, repo.name)) {
      is AppResult.Success -> {
        branches.value = bRes.data
        val branch = bRes.data.firstOrNull { it.name == repo.defaultBranch }?.name
          ?: bRes.data.firstOrNull()?.name
          ?: repo.defaultBranch
        selectedBranch.value = branch
        when (val cRes = container.gitHubRepoRepository.fetchCommits(repo.ownerLogin, repo.name, branch)) {
          is AppResult.Success -> commits.value = cRes.data
          is AppResult.Failure -> commits.value = emptyList()
        }
      }
      is AppResult.Failure -> {
        branches.value = emptyList()
        commits.value = emptyList()
      }
    }
    isLoadingBranches.value = false
  }

  private suspend fun loadWorkflowRuns(repo: GitHubRepo) {
    isLoadingActions.value = true
    when (val res = container.gitHubRepoRepository.fetchWorkflowRuns(repo.ownerLogin, repo.name)) {
      is AppResult.Success -> workflowRuns.value = res.data
      is AppResult.Failure -> workflowRuns.value = emptyList()
    }
    isLoadingActions.value = false
  }

  fun refreshWorkflowRuns() {
    val repo = selectedRepo.value ?: return
    viewModelScope.launch {
      loadWorkflowRuns(repo)
    }
  }

  fun setFailuresOnlyFilter(failuresOnly: Boolean) {
    failuresOnlyFilter.value = failuresOnly
  }

  fun inspectWorkflowRun(run: WorkflowRunSummary) {
    val repo = selectedRepo.value ?: return
    inspectingRun.value = run
    inspectingRunJobs.value = emptyList()
    inspectingJobLogLines.value = emptyList()
    inspectingJobTitle.value = run.name
    viewModelScope.launch {
      isLoadingJobLog.value = true
      error.value = null
      when (val jobsRes = container.gitHubRepoRepository.fetchWorkflowJobs(repo.ownerLogin, repo.name, run.id)) {
        is AppResult.Success -> {
          inspectingRunJobs.value = jobsRes.data
          val preferredJob = jobsRes.data.firstOrNull {
            it.conclusion.equals("failure", ignoreCase = true) ||
              it.conclusion.equals("timed_out", ignoreCase = true) ||
              it.failedSteps.isNotEmpty()
          } ?: jobsRes.data.firstOrNull()
          if (preferredJob != null) {
            fetchAndApplyJobLog(repo, preferredJob)
          } else {
            inspectingJobLogLines.value = listOf(
              BuildLogEntryLine(
                text = "Run #${run.runNumber} (${run.status} / ${run.conclusion ?: "pending"}) has no job logs yet.",
                isError = run.isFailure,
              ),
            )
          }
        }
        is AppResult.Failure -> error.value = jobsRes.error
      }
      isLoadingJobLog.value = false
    }
  }

  fun loadJobBuildLog(job: WorkflowJobSummary) {
    val repo = selectedRepo.value ?: return
    viewModelScope.launch {
      isLoadingJobLog.value = true
      fetchAndApplyJobLog(repo, job)
      isLoadingJobLog.value = false
    }
  }

  private suspend fun fetchAndApplyJobLog(repo: GitHubRepo, job: WorkflowJobSummary) {
    inspectingJobTitle.value = job.name
    when (val logRes = container.gitHubRepoRepository.fetchJobLogText(repo.ownerLogin, repo.name, job.id)) {
      is AppResult.Success -> {
        val rawLines = logRes.data.lineSequence().map { raw ->
          BuildLogEntryLine(
            text = raw,
            isError = isLikelyErrorLine(raw),
          )
        }.toList()
        inspectingJobLogLines.value = if (rawLines.isNotEmpty()) {
          rawLines
        } else {
          listOf(BuildLogEntryLine("Job log is empty.", isError = false))
        }
      }
      is AppResult.Failure -> {
        inspectingJobLogLines.value = listOf(
          BuildLogEntryLine("Unable to load job log: ${logRes.error.titleEn}", isError = true),
        )
      }
    }
  }

  fun closeJobBuildLog() {
    inspectingRun.value = null
    inspectingRunJobs.value = emptyList()
    inspectingJobTitle.value = null
    inspectingJobLogLines.value = emptyList()
  }

  fun downloadRunLogsZipToDownloads(run: WorkflowRunSummary) {
    val repo = selectedRepo.value ?: return
    viewModelScope.launch {
      isLoadingActions.value = true
      error.value = null
      val tmpZip = File(
        container.appContext.cacheDir,
        "gh_actions_${repo.name}_run_${run.runNumber}.zip",
      )
      when (val dlRes = container.gitHubRepoRepository.downloadWorkflowRunLogsZip(repo.ownerLogin, repo.name, run.id, tmpZip.absolutePath)) {
        is AppResult.Success -> {
          val bytes = runCatching { tmpZip.readBytes() }.getOrElse { ByteArray(0) }
          when (
            val expRes = container.buildLogExporter.saveToDownloadsOrCache(
              rawFileName = "actions_${repo.name}_run${run.runNumber}.zip",
              mimeType = "application/zip",
              bytes = bytes,
            )
          ) {
            is AppResult.Success -> infoBanner.value = "Saved ZIP log: ${expRes.data.displayLocation}"
            is AppResult.Failure -> error.value = expRes.error
          }
          tmpZip.delete()
        }
        is AppResult.Failure -> error.value = dlRes.error
      }
      isLoadingActions.value = false
    }
  }

  fun openSelectedRepoInExplorer(onReady: () -> Unit) {
    val repo = selectedRepo.value ?: return
    val branch = selectedBranch.value.ifBlank { repo.defaultBranch }
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      when (val res = container.gitHubRepoRepository.fetchRepoFiles(repo.ownerLogin, repo.name, branch)) {
        is AppResult.Success -> {
          container.projectWorkspaceStore.setRemoteGitHubWorkspace(
            owner = repo.ownerLogin,
            repo = repo.name,
            branch = branch,
            files = res.data,
          )
          isLoading.value = false
          onReady()
        }
        is AppResult.Failure -> {
          error.value = res.error
          isLoading.value = false
        }
      }
    }
  }

  fun createRepository(name: String, description: String?, isPrivate: Boolean) {
    if (name.isBlank()) return
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      when (val res = container.gitHubRepoRepository.createRepository(name, description, isPrivate)) {
        is AppResult.Success -> {
          infoBanner.value = "Created ${res.data.fullName}"
          selectRepository(res.data)
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun createBranch(newBranchName: String) {
    val repo = selectedRepo.value ?: return
    val baseSha = branches.value.firstOrNull { it.name == selectedBranch.value }?.commitSha
      ?: branches.value.firstOrNull()?.commitSha
      ?: return
    viewModelScope.launch {
      isLoadingBranches.value = true
      error.value = null
      when (val res = container.gitHubRepoRepository.createBranch(repo.ownerLogin, repo.name, newBranchName, baseSha)) {
        is AppResult.Success -> {
          infoBanner.value = "Created branch '${res.data.name}'"
          loadBranchesAndCommits(repo)
          selectBranch(res.data.name)
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoadingBranches.value = false
    }
  }

  fun cloneZipballSnapshot() {
    val repo = selectedRepo.value ?: return
    val branch = selectedBranch.value
    viewModelScope.launch {
      isLoading.value = true
      val targetPath = File(
        container.appContext.cacheDir,
        "qusin_clone_${repo.name}_$branch.zip",
      ).absolutePath
      when (val res = container.gitHubRepoRepository.downloadRepoZipball(repo.ownerLogin, repo.name, branch, targetPath)) {
        is AppResult.Success -> {
          infoBanner.value = "Cloned ${repo.name}@$branch (${res.data} bytes) to local cache"
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  private data class RepoTuple(
    val user: GitHubUser?,
    val repos: List<GitHubRepo>,
    val query: String,
    val selRepo: GitHubRepo?,
    val branchList: List<GitHubBranch>,
  )

  private data class StatusTuple(
    val selectedBranch: String,
    val commits: List<GitHubCommit>,
    val loading: Boolean,
    val branchLoading: Boolean,
    val error: AppError?,
  )

  private data class ActionsTuple1(
    val runs: List<WorkflowRunSummary>,
    val failuresOnly: Boolean,
    val inspectingRun: WorkflowRunSummary?,
    val jobs: List<WorkflowJobSummary>,
  )

  private data class ActionsTuple2(
    val jobTitle: String?,
    val lines: List<BuildLogEntryLine>,
    val loadingActions: Boolean,
    val loadingJobLog: Boolean,
  )

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return RepositoryViewModel(container) as T
    }
  }
}
