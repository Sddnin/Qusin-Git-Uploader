package com.example.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppError
import com.example.core.common.AppResult
import com.example.data.AppContainer
import com.example.domain.model.GitHubRepo
import com.example.domain.model.GitHubUser
import com.example.domain.model.TargetPlatform
import com.example.domain.model.UploadHistoryModel
import com.example.domain.model.UploadStage
import com.example.domain.model.UploadTaskModel
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelProject
import com.example.domain.model.VercelUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
  val activePlatform: TargetPlatform = TargetPlatform.GITHUB,
  val user: GitHubUser? = null,
  val vercelUser: VercelUser? = null,
  val isConnecting: Boolean = false,
  val connectionError: AppError? = null,
  val recentRepos: List<GitHubRepo> = emptyList(),
  val recentVercelProjects: List<VercelProject> = emptyList(),
  val recentVercelDeployments: List<VercelDeployment> = emptyList(),
  val workspaceFileCount: Int = 0,
  val totalUploads: Int = 0,
  val totalBytesUploaded: Long = 0L,
  val activeTasks: List<UploadTaskModel> = emptyList(),
  val recentHistory: List<UploadHistoryModel> = emptyList(),
  val systemMessage: String = "GitHub REST + Git LFS • Vercel Deploy Ready",
)

class DashboardViewModel(
  private val container: AppContainer,
) : ViewModel() {

  private val isConnecting = MutableStateFlow(false)
  private val connectionError = MutableStateFlow<AppError?>(null)
  private val recentVercelDeployments = MutableStateFlow<List<VercelDeployment>>(emptyList())
  private val systemMessage = MutableStateFlow("GitHub REST + Git LFS • Vercel Deploy Ready")

  private val baseFlows = combine(
    container.gitHubAuthRepository.currentUser,
    container.gitHubRepoRepository.cachedRepos,
    container.historyRepository.totalCompletedUploads,
    container.historyRepository.totalUploadedBytes,
  ) { user, repos, count, bytes ->
    Quad(user, repos, count, bytes)
  }

  private val vercelFlows = combine(
    container.settingsRepository.settings,
    container.vercelRepository.currentUser,
    container.vercelRepository.cachedProjects,
    recentVercelDeployments,
    container.projectWorkspaceStore.state,
  ) { settings, vUser, vProjects, vDeps, ws ->
    VercelTuple(settings.activePlatform, vUser, vProjects, vDeps, ws.files.size)
  }

  private val activityFlows = combine(
    container.historyRepository.activeTasks,
    container.historyRepository.historyItems,
    isConnecting,
    connectionError,
    systemMessage,
  ) { tasks, history, connecting, err, sysMsg ->
    ActivityTuple(tasks, history, connecting, err, sysMsg)
  }

  val uiState: StateFlow<DashboardUiState> = combine(baseFlows, vercelFlows, activityFlows) { base, v, act ->
    DashboardUiState(
      activePlatform = v.platform,
      user = base.first,
      vercelUser = v.user,
      isConnecting = act.connecting,
      connectionError = act.error,
      recentRepos = base.second.take(4),
      recentVercelProjects = v.projects.take(4),
      recentVercelDeployments = v.deployments.take(4),
      workspaceFileCount = v.workspaceCount,
      totalUploads = base.third,
      totalBytesUploaded = base.fourth,
      activeTasks = act.tasks.filter {
        it.stage != UploadStage.COMPLETED && it.stage != UploadStage.FAILED
      },
      recentHistory = act.history.take(5),
      systemMessage = act.systemMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = DashboardUiState(),
  )

  init {
    refreshSessionIfAvailable()
  }

  fun setActivePlatform(platform: TargetPlatform) {
    viewModelScope.launch {
      container.settingsRepository.setActivePlatform(platform)
    }
  }

  fun refreshSessionIfAvailable() {
    viewModelScope.launch {
      isConnecting.value = true
      connectionError.value = null
      if (container.gitHubAuthRepository.hasSavedToken()) {
        when (val res = container.gitHubAuthRepository.refreshSavedSession()) {
          is AppResult.Success -> {
            systemMessage.value = "GitHub @${res.data.login} • LFS Ready"
            container.gitHubRepoRepository.fetchRepositories()
          }
          is AppResult.Failure -> {
            connectionError.value = res.error
            systemMessage.value = "${res.error.code} • ${res.error.titleEn}"
          }
        }
      }
      if (container.vercelRepository.hasSavedToken()) {
        when (val vRes = container.vercelRepository.refreshSavedSession()) {
          is AppResult.Success -> {
            systemMessage.value = "Vercel @${vRes.data.username} • Deploy Engine Ready"
            container.vercelRepository.fetchProjects()
            when (val dRes = container.vercelRepository.fetchDeployments(null)) {
              is AppResult.Success -> recentVercelDeployments.value = dRes.data
              is AppResult.Failure -> Unit
            }
          }
          is AppResult.Failure -> {
            if (connectionError.value == null) {
              connectionError.value = vRes.error
            }
          }
        }
      }
      isConnecting.value = false
    }
  }

  fun pauseTask(taskId: String) {
    container.uploadCoordinator.pauseOrCancel(taskId)
  }

  private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  private data class VercelTuple(
    val platform: TargetPlatform,
    val user: VercelUser?,
    val projects: List<VercelProject>,
    val deployments: List<VercelDeployment>,
    val workspaceCount: Int,
  )

  private data class ActivityTuple(
    val tasks: List<UploadTaskModel>,
    val history: List<UploadHistoryModel>,
    val connecting: Boolean,
    val error: AppError?,
    val systemMessage: String,
  )

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return DashboardViewModel(container) as T
    }
  }
}
