package com.example.feature.repository

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppError
import com.example.core.common.AppResult
import com.example.data.AppContainer
import com.example.domain.model.VercelBuildLogLine
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelEnvVar
import com.example.domain.model.VercelProject
import com.example.domain.model.VercelTeam
import com.example.domain.model.VercelUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VercelUiState(
  val user: VercelUser? = null,
  val teams: List<VercelTeam> = emptyList(),
  val selectedTeamId: String = "",
  val projects: List<VercelProject> = emptyList(),
  val searchQuery: String = "",
  val selectedProject: VercelProject? = null,
  val deployments: List<VercelDeployment> = emptyList(),
  val envVars: List<VercelEnvVar> = emptyList(),
  val inspectingDeployment: VercelDeployment? = null,
  val buildLogs: List<VercelBuildLogLine> = emptyList(),
  val isLoadingLogs: Boolean = false,
  val isLoading: Boolean = false,
  val isLoadingDetails: Boolean = false,
  val error: AppError? = null,
  val infoBanner: String? = null,
)

class VercelViewModel(
  private val container: AppContainer,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val selectedProject = MutableStateFlow<VercelProject?>(null)
  private val deployments = MutableStateFlow<List<VercelDeployment>>(emptyList())
  private val envVars = MutableStateFlow<List<VercelEnvVar>>(emptyList())
  private val inspectingDeployment = MutableStateFlow<VercelDeployment?>(null)
  private val buildLogs = MutableStateFlow<List<VercelBuildLogLine>>(emptyList())
  private val isLoadingLogs = MutableStateFlow(false)
  private val isLoading = MutableStateFlow(false)
  private val isLoadingDetails = MutableStateFlow(false)
  private val error = MutableStateFlow<AppError?>(null)
  private val infoBanner = MutableStateFlow<String?>(null)

  private val basePart = combine(
    container.vercelRepository.currentUser,
    container.vercelRepository.teams,
    container.vercelRepository.selectedTeamId,
    container.vercelRepository.cachedProjects,
    searchQuery,
  ) { user, teams, teamId, projects, query ->
    BasePart(user, teams, teamId, projects, query)
  }

  private val detailsPart = combine(
    selectedProject,
    deployments,
    envVars,
    inspectingDeployment,
    buildLogs,
  ) { proj, deps, envs, inspDep, logs ->
    DetailsPart(proj, deps, envs, inspDep, logs)
  }

  private val statusPart = combine(
    isLoading,
    isLoadingDetails,
    isLoadingLogs,
    error,
    infoBanner,
  ) { loading, detailsLoading, logsLoading, err, banner ->
    StatusPart(loading, detailsLoading, logsLoading, err, banner)
  }

  val uiState: StateFlow<VercelUiState> = combine(basePart, detailsPart, statusPart) { base, details, status ->
    val filteredProjects = if (base.query.isBlank()) {
      base.projects
    } else {
      base.projects.filter {
        it.name.contains(base.query, ignoreCase = true) ||
          it.framework.orEmpty().contains(base.query, ignoreCase = true)
      }
    }
    VercelUiState(
      user = base.user,
      teams = base.teams,
      selectedTeamId = base.teamId,
      projects = filteredProjects,
      searchQuery = base.query,
      selectedProject = details.project,
      deployments = details.deployments,
      envVars = details.envVars,
      inspectingDeployment = details.inspectingDeployment,
      buildLogs = details.buildLogs,
      isLoadingLogs = status.logsLoading,
      isLoading = status.loading,
      isLoadingDetails = status.detailsLoading,
      error = status.error,
      infoBanner = status.banner,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = VercelUiState(),
  )

  init {
    refreshAll()
  }

  fun updateSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun connectWithToken(token: String) {
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      infoBanner.value = null
      when (val res = container.vercelRepository.validateAndSaveToken(token)) {
        is AppResult.Success -> {
          infoBanner.value = "Connected Vercel @${res.data.username}"
          container.vercelRepository.fetchTeams()
          refreshProjects()
          refreshDeployments(selectedProject.value?.id)
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun disconnect(deleteCredentials: Boolean) {
    viewModelScope.launch {
      container.vercelRepository.disconnect(clearCredentials = deleteCredentials)
      selectedProject.value = null
      deployments.value = emptyList()
      envVars.value = emptyList()
      inspectingDeployment.value = null
      buildLogs.value = emptyList()
      error.value = null
      infoBanner.value = if (deleteCredentials) "Vercel token erased from Keystore" else "Disconnected Vercel session"
    }
  }

  fun refreshAll() {
    viewModelScope.launch {
      if (!container.vercelRepository.hasSavedToken()) return@launch
      isLoading.value = true
      error.value = null
      when (val res = container.vercelRepository.refreshSavedSession()) {
        is AppResult.Success -> {
          container.vercelRepository.fetchTeams()
          refreshProjects()
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun selectTeam(teamId: String) {
    container.vercelRepository.selectTeam(teamId)
    selectedProject.value = null
    deployments.value = emptyList()
    envVars.value = emptyList()
    refreshProjects()
  }

  fun refreshProjects() {
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      when (val res = container.vercelRepository.fetchProjects()) {
        is AppResult.Success -> {
          val first = selectedProject.value ?: res.data.firstOrNull()
          if (first != null) {
            selectProject(first)
          } else {
            refreshDeployments(null)
          }
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun selectProject(project: VercelProject) {
    selectedProject.value = project
    viewModelScope.launch {
      container.settingsRepository.setDefaultVercelProject(
        projectId = project.id,
        projectName = project.name,
        teamId = container.vercelRepository.selectedTeamId.let { uiState.value.selectedTeamId },
      )
      isLoadingDetails.value = true
      refreshDeploymentsSuspend(project.id)
      when (val envRes = container.vercelRepository.fetchProjectEnvVars(project.id)) {
        is AppResult.Success -> envVars.value = envRes.data
        is AppResult.Failure -> envVars.value = emptyList()
      }
      isLoadingDetails.value = false
    }
  }

  fun createProject(
    name: String,
    framework: String?,
    buildCommand: String?,
    outputDirectory: String?,
    rootDirectory: String?,
  ) {
    if (name.isBlank()) return
    viewModelScope.launch {
      isLoading.value = true
      error.value = null
      when (
        val res = container.vercelRepository.createProject(
          name = name,
          framework = framework,
          buildCommand = buildCommand,
          outputDirectory = outputDirectory,
          rootDirectory = rootDirectory,
        )
      ) {
        is AppResult.Success -> {
          infoBanner.value = "Created Vercel project '${res.data.name}'"
          selectProject(res.data)
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoading.value = false
    }
  }

  fun addEnvVar(key: String, value: String) {
    val project = selectedProject.value ?: return
    viewModelScope.launch {
      isLoadingDetails.value = true
      error.value = null
      when (val res = container.vercelRepository.addProjectEnvVar(project.id, key, value)) {
        is AppResult.Success -> {
          infoBanner.value = "Added environment variable $key"
          when (val listRes = container.vercelRepository.fetchProjectEnvVars(project.id)) {
            is AppResult.Success -> envVars.value = listRes.data
            is AppResult.Failure -> Unit
          }
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoadingDetails.value = false
    }
  }

  fun refreshDeployments(projectId: String? = selectedProject.value?.id) {
    viewModelScope.launch {
      isLoadingDetails.value = true
      refreshDeploymentsSuspend(projectId)
      isLoadingDetails.value = false
    }
  }

  private suspend fun refreshDeploymentsSuspend(projectId: String?) {
    when (val res = container.vercelRepository.fetchDeployments(projectId)) {
      is AppResult.Success -> deployments.value = res.data
      is AppResult.Failure -> error.value = res.error
    }
  }

  fun openDeploymentBuildLog(deployment: VercelDeployment) {
    inspectingDeployment.value = deployment
    buildLogs.value = emptyList()
    viewModelScope.launch {
      isLoadingLogs.value = true
      error.value = null
      when (val res = container.vercelRepository.fetchDeploymentBuildLogs(deployment.uid)) {
        is AppResult.Success -> {
          val extraError = if (res.data.isEmpty() && !deployment.errorMessage.isNullOrBlank()) {
            listOf(
              VercelBuildLogLine(
                id = "err_summary",
                timestampMillis = deployment.createdAt,
                type = "error",
                text = "[${deployment.errorCode ?: deployment.state}] ${deployment.errorMessage}",
              ),
            )
          } else {
            res.data
          }
          buildLogs.value = extraError
        }
        is AppResult.Failure -> error.value = res.error
      }
      isLoadingLogs.value = false
    }
  }

  fun closeDeploymentBuildLog() {
    inspectingDeployment.value = null
    buildLogs.value = emptyList()
  }

  private data class BasePart(
    val user: VercelUser?,
    val teams: List<VercelTeam>,
    val teamId: String,
    val projects: List<VercelProject>,
    val query: String,
  )

  private data class DetailsPart(
    val project: VercelProject?,
    val deployments: List<VercelDeployment>,
    val envVars: List<VercelEnvVar>,
    val inspectingDeployment: VercelDeployment?,
    val buildLogs: List<VercelBuildLogLine>,
  )

  private data class StatusPart(
    val loading: Boolean,
    val detailsLoading: Boolean,
    val logsLoading: Boolean,
    val error: AppError?,
    val banner: String?,
  )

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return VercelViewModel(container) as T
    }
  }
}
