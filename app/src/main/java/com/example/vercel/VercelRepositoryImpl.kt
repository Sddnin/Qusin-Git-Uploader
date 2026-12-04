package com.example.vercel

import com.example.core.common.AppDispatchers
import com.example.core.common.AppError
import com.example.core.common.AppErrorException
import com.example.core.common.AppResult
import com.example.core.security.PathSecurity
import com.example.core.security.TokenStore
import com.example.domain.model.SelectedFileItem
import com.example.domain.model.VercelBuildLogLine
import com.example.domain.model.VercelDeployment
import com.example.domain.model.VercelEnvVar
import com.example.domain.model.VercelProject
import com.example.domain.model.VercelTeam
import com.example.domain.model.VercelUser
import com.example.domain.repository.VercelRepository
import com.example.vercel.api.VercelApiService
import com.example.vercel.dto.CreateVercelDeploymentRequestDto
import com.example.vercel.dto.CreateVercelEnvRequestDto
import com.example.vercel.dto.CreateVercelProjectRequestDto
import com.example.vercel.dto.VercelBuildEventDto
import com.example.vercel.dto.VercelDeploymentDto
import com.example.vercel.dto.VercelDeploymentFileDto
import com.example.vercel.dto.VercelProjectDto
import com.example.vercel.dto.VercelProjectSettingsDto
import com.example.vercel.dto.VercelUserDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink

class VercelRepositoryImpl(
  private val api: VercelApiService,
  private val tokenStore: TokenStore,
  private val dispatchers: AppDispatchers,
  private val moshi: Moshi,
) : VercelRepository {

  private val _currentUser = MutableStateFlow<VercelUser?>(null)
  override val currentUser: Flow<VercelUser?> = _currentUser.asStateFlow()

  private val _cachedProjects = MutableStateFlow<List<VercelProject>>(emptyList())
  override val cachedProjects: Flow<List<VercelProject>> = _cachedProjects.asStateFlow()

  private val _teams = MutableStateFlow<List<VercelTeam>>(emptyList())
  override val teams: Flow<List<VercelTeam>> = _teams.asStateFlow()

  private val _selectedTeamId = MutableStateFlow("")
  override val selectedTeamId: Flow<String> = _selectedTeamId.asStateFlow()

  private val eventAdapter = moshi.adapter(VercelBuildEventDto::class.java)
  private val eventListAdapter = moshi.adapter<List<VercelBuildEventDto>>(
    Types.newParameterizedType(List::class.java, VercelBuildEventDto::class.java),
  )

  private fun activeTeamQuery(): String? = _selectedTeamId.value.trim().ifEmpty { null }

  override suspend fun hasSavedToken(): Boolean = withContext(dispatchers.io) {
    tokenStore.hasToken()
  }

  override fun selectTeam(teamId: String) {
    _selectedTeamId.value = teamId.trim()
  }

  override suspend fun validateAndSaveToken(token: String): AppResult<VercelUser> = withContext(dispatchers.io) {
    val clean = token.trim()
    if (clean.isEmpty()) {
      return@withContext AppResult.Failure(AppError.Http401("Empty Vercel token"))
    }
    try {
      val response = api.validateTokenWithExplicitHeader("Bearer $clean")
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val dto = response.body()?.user
        ?: return@withContext AppResult.Failure(AppError.Unknown("Empty Vercel user response"))
      tokenStore.saveToken(clean)
      val user = dto.toDomain()
      _currentUser.value = user
      AppResult.Success(user)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun refreshSavedSession(): AppResult<VercelUser> = withContext(dispatchers.io) {
    if (!tokenStore.hasToken()) {
      _currentUser.value = null
      return@withContext AppResult.Failure(AppError.Http401("No saved Vercel token"))
    }
    try {
      val response = api.getAuthenticatedUser()
      if (!response.isSuccessful) {
        if (response.code() == 401 || response.code() == 403) {
          _currentUser.value = null
        }
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val dto = response.body()?.user
        ?: return@withContext AppResult.Failure(AppError.Unknown("Empty Vercel user response"))
      val user = dto.toDomain()
      _currentUser.value = user
      AppResult.Success(user)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun disconnect(clearCredentials: Boolean) = withContext(dispatchers.io) {
    if (clearCredentials) {
      tokenStore.clearToken()
    }
    _currentUser.value = null
    _cachedProjects.value = emptyList()
    _teams.value = emptyList()
    _selectedTeamId.value = ""
  }

  override suspend fun fetchTeams(): AppResult<List<VercelTeam>> = withContext(dispatchers.io) {
    try {
      val response = api.listTeams()
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val list = response.body()?.teams.orEmpty().map {
        VercelTeam(
          id = it.id,
          slug = it.slug,
          name = it.name.ifBlank { it.slug.ifBlank { it.id } },
        )
      }
      _teams.value = list
      AppResult.Success(list)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun fetchProjects(search: String): AppResult<List<VercelProject>> = withContext(dispatchers.io) {
    try {
      val response = api.listProjects(
        teamId = activeTeamQuery(),
        search = search.trim().ifEmpty { null },
      )
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val list = response.body()?.projects.orEmpty().map { it.toDomain() }
      if (search.isBlank()) {
        _cachedProjects.value = list
      }
      AppResult.Success(list)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun createProject(
    name: String,
    framework: String?,
    buildCommand: String?,
    outputDirectory: String?,
    rootDirectory: String?,
  ): AppResult<VercelProject> = withContext(dispatchers.io) {
    val safeName = sanitizeVercelProjectName(name)
    if (safeName.isEmpty()) {
      return@withContext AppResult.Failure(AppError.Http400("Invalid Vercel project name"))
    }
    try {
      val response = api.createProject(
        teamId = activeTeamQuery(),
        body = CreateVercelProjectRequestDto(
          name = safeName,
          framework = framework?.trim()?.ifEmpty { null },
          buildCommand = buildCommand?.trim()?.ifEmpty { null },
          outputDirectory = outputDirectory?.trim()?.ifEmpty { null },
          rootDirectory = rootDirectory?.trim()?.ifEmpty { null },
        ),
      )
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val created = response.body()?.toDomain()
        ?: return@withContext AppResult.Failure(AppError.Unknown("Empty Vercel create project response"))
      _cachedProjects.value = listOf(created) + _cachedProjects.value.filterNot { it.id == created.id }
      AppResult.Success(created)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun fetchDeployments(projectId: String?): AppResult<List<VercelDeployment>> = withContext(dispatchers.io) {
    try {
      val response = api.listDeployments(
        projectId = projectId?.trim()?.ifEmpty { null },
        teamId = activeTeamQuery(),
      )
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val list = response.body()?.deployments.orEmpty().map { it.toDomain() }
      AppResult.Success(list)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun getDeployment(deploymentId: String): AppResult<VercelDeployment> = withContext(dispatchers.io) {
    try {
      val response = api.getDeployment(deploymentId, activeTeamQuery())
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val dto = response.body()
        ?: return@withContext AppResult.Failure(AppError.Unknown("Empty deployment response"))
      AppResult.Success(dto.toDomain())
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun fetchDeploymentBuildLogs(deploymentId: String): AppResult<List<VercelBuildLogLine>> = withContext(dispatchers.io) {
    try {
      val response = api.getDeploymentEvents(
        idOrUrl = deploymentId,
        teamId = activeTeamQuery(),
      )
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val raw = response.body()?.string().orEmpty()
      AppResult.Success(parseDeploymentEventsPayload(raw))
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun fetchProjectEnvVars(projectId: String): AppResult<List<VercelEnvVar>> = withContext(dispatchers.io) {
    try {
      val response = api.listProjectEnvs(projectId, activeTeamQuery())
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      val list = response.body()?.envs.orEmpty().map {
        VercelEnvVar(
          id = it.id,
          key = it.key,
          target = it.target,
          type = it.type,
        )
      }
      AppResult.Success(list)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun addProjectEnvVar(
    projectId: String,
    key: String,
    value: String,
    targets: List<String>,
  ): AppResult<Unit> = withContext(dispatchers.io) {
    val cleanKey = key.trim()
    if (cleanKey.isEmpty()) {
      return@withContext AppResult.Failure(AppError.Http400("Environment variable key cannot be blank"))
    }
    try {
      val response = api.createProjectEnv(
        idOrName = projectId,
        teamId = activeTeamQuery(),
        body = CreateVercelEnvRequestDto(
          key = cleanKey,
          value = value,
          type = "encrypted",
          target = targets.ifEmpty { listOf("production", "preview", "development") },
        ),
      )
      if (!response.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(response.code(), response.errorBody()?.string()),
        )
      }
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  override suspend fun deployFiles(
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
  ): AppResult<VercelDeployment> = withContext(dispatchers.io) {
    val sanitizedFiles = files.mapNotNull { item ->
      val rel = PathSecurity.sanitizeRelativeGitPath(item.relativePath) ?: return@mapNotNull null
      item.copy(relativePath = rel)
    }
    if (sanitizedFiles.isEmpty()) {
      return@withContext AppResult.Failure(AppError.Http400("No project files selected to deploy to Vercel."))
    }

    val safeName = sanitizeVercelProjectName(projectName)
    if (safeName.isEmpty()) {
      return@withContext AppResult.Failure(AppError.Http400("Invalid Vercel deployment name."))
    }

    try {
      val teamId = activeTeamQuery()
      val workerPool = concurrency.coerceIn(1, 6)
      val semaphore = Semaphore(workerPool)
      val completedCount = AtomicInteger(0)
      val uploadedDigests = ConcurrentHashMap.newKeySet<String>()

      onProgress(0, sanitizedFiles.size, "Hashing & uploading ${sanitizedFiles.size} files to Vercel...")

      val deploymentFiles: List<VercelDeploymentFileDto> = coroutineScope {
        sanitizedFiles.map { item ->
          async {
            semaphore.withPermit {
              val (sha1, exactLength) = computeRawSha1AndLength { openStreamFor(item) }
              if (uploadedDigests.add(sha1)) {
                val streamingBody = object : RequestBody() {
                  override fun contentType() = "application/octet-stream".toMediaType()
                  override fun contentLength() = exactLength
                  override fun writeTo(sink: BufferedSink) {
                    val buf = ByteArray(128 * 1024)
                    openStreamFor(item).use { input ->
                      while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        sink.write(buf, 0, read)
                      }
                    }
                  }
                }
                val uploadResp = api.uploadFile(
                  teamId = teamId,
                  sha1Digest = sha1,
                  body = streamingBody,
                )
                if (!uploadResp.isSuccessful) {
                  throw AppErrorException(
                    AppError.fromHttpStatus(uploadResp.code(), uploadResp.errorBody()?.string()),
                  )
                }
              }
              val done = completedCount.incrementAndGet()
              onProgress(done, sanitizedFiles.size, "Uploaded $done/${sanitizedFiles.size}: ${item.relativePath}")
              VercelDeploymentFileDto(
                file = item.relativePath,
                sha = sha1,
                size = exactLength,
              )
            }
          }
        }.awaitAll()
      }

      onProgress(sanitizedFiles.size, sanitizedFiles.size, "Creating Vercel deployment ($safeName)...")

      val hasCustomSettings = !framework.isNullOrBlank() ||
        !buildCommand.isNullOrBlank() ||
        !outputDirectory.isNullOrBlank() ||
        !rootDirectory.isNullOrBlank()

      val projectSettings = if (hasCustomSettings) {
        VercelProjectSettingsDto(
          framework = framework?.trim()?.ifEmpty { null },
          buildCommand = buildCommand?.trim()?.ifEmpty { null },
          outputDirectory = outputDirectory?.trim()?.ifEmpty { null },
          rootDirectory = rootDirectory?.trim()?.ifEmpty { null },
        )
      } else {
        null
      }

      val deployResp = api.createDeployment(
        teamId = teamId,
        body = CreateVercelDeploymentRequestDto(
          name = safeName,
          project = projectId?.trim()?.ifEmpty { null },
          target = if (isProduction) "production" else null,
          files = deploymentFiles,
          projectSettings = projectSettings,
        ),
      )

      if (!deployResp.isSuccessful) {
        return@withContext AppResult.Failure(
          AppError.fromHttpStatus(deployResp.code(), deployResp.errorBody()?.string()),
        )
      }
      val dto = deployResp.body()
        ?: return@withContext AppResult.Failure(AppError.Unknown("Empty create deployment response"))
      AppResult.Success(dto.toDomain())
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  internal fun parseDeploymentEventsPayload(raw: String): List<VercelBuildLogLine> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()

    val events: List<VercelBuildEventDto> = if (trimmed.startsWith("[")) {
      runCatching { eventListAdapter.fromJson(trimmed).orEmpty() }.getOrElse { emptyList() }
    } else {
      trimmed.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("{") }
        .mapNotNull { line -> runCatching { eventAdapter.fromJson(line) }.getOrNull() }
        .toList()
    }

    return events.mapIndexedNotNull { index, ev ->
      val text = ev.payload?.text ?: ev.text
      val cleanText = text?.trimEnd('\r', '\n').orEmpty()
      if (cleanText.isBlank()) return@mapIndexedNotNull null
      val ts = ev.payload?.date ?: ev.date ?: ev.created ?: 0L
      val type = ev.type?.ifBlank { "stdout" } ?: "stdout"
      VercelBuildLogLine(
        id = ev.id ?: "evt_$index",
        timestampMillis = ts,
        type = type,
        text = cleanText,
      )
    }
  }

  private fun VercelUserDto.toDomain(): VercelUser = VercelUser(
    id = id.ifBlank { uid.orEmpty() },
    username = username,
    email = email,
    name = name,
    avatarUrl = avatar?.let { raw ->
      if (raw.startsWith("http")) raw else "https://vercel.com/api/www/avatar/$raw?s=128"
    },
  )

  private fun VercelProjectDto.toDomain(): VercelProject {
    val latest = latestDeployments.firstOrNull()
    return VercelProject(
      id = id,
      name = name,
      framework = framework,
      updatedAt = updatedAt,
      latestDeploymentUrl = latest?.url?.let { normalizeDeploymentUrl(it) },
      latestDeploymentState = latest?.readyState ?: latest?.state,
      rootDirectory = rootDirectory,
      buildCommand = buildCommand,
      outputDirectory = outputDirectory,
    )
  }

  private fun VercelDeploymentDto.toDomain(): VercelDeployment {
    val resolvedId = (uid ?: id).orEmpty()
    val resolvedState = (readyState ?: state ?: "QUEUED").uppercase()
    return VercelDeployment(
      uid = resolvedId,
      name = name,
      url = normalizeDeploymentUrl(url.orEmpty()),
      state = resolvedState,
      target = target,
      createdAt = created ?: createdAt ?: 0L,
      inspectorUrl = inspectorUrl,
      errorMessage = errorMessage,
      errorCode = errorCode,
    )
  }

  companion object {
    fun normalizeDeploymentUrl(raw: String): String {
      val clean = raw.trim()
      if (clean.isEmpty()) return ""
      return if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
    }

    fun sanitizeVercelProjectName(raw: String): String {
      val lower = raw.trim().lowercase()
        .replace(Regex("[^a-z0-9._-]"), "-")
        .replace(Regex("-{2,}"), "-")
        .replace(Regex("---"), "-")
        .trim('-', '.', '_')
      return lower.take(100)
    }

    fun computeRawSha1AndLength(openStream: () -> InputStream): Pair<String, Long> {
      val digest = MessageDigest.getInstance("SHA-1")
      val buf = ByteArray(128 * 1024)
      var total = 0L
      openStream().use { input ->
        while (true) {
          val read = input.read(buf)
          if (read == -1) break
          digest.update(buf, 0, read)
          total += read
        }
      }
      val hex = digest.digest().joinToString("") { "%02x".format(it) }
      return hex to total
    }
  }
}
