package com.example.domain.model

enum class TargetPlatform(val label: String) {
  GITHUB("GitHub"),
  VERCEL("Vercel"),
}

data class VercelUser(
  val id: String,
  val username: String,
  val email: String?,
  val name: String?,
  val avatarUrl: String?,
)

data class VercelTeam(
  val id: String,
  val slug: String,
  val name: String,
)

data class VercelProject(
  val id: String,
  val name: String,
  val framework: String?,
  val updatedAt: Long,
  val latestDeploymentUrl: String?,
  val latestDeploymentState: String?,
  val rootDirectory: String?,
  val buildCommand: String?,
  val outputDirectory: String?,
)

data class VercelDeployment(
  val uid: String,
  val name: String,
  val url: String,
  val state: String,
  val target: String?,
  val createdAt: Long,
  val inspectorUrl: String?,
  val errorMessage: String?,
  val errorCode: String?,
)

data class VercelBuildLogLine(
  val id: String,
  val timestampMillis: Long,
  val type: String,
  val text: String,
) {
  val isErrorLine: Boolean
    get() = type.equals("stderr", ignoreCase = true) ||
      type.equals("error", ignoreCase = true) ||
      text.contains("error", ignoreCase = true) ||
      text.contains("failed", ignoreCase = true) ||
      text.contains("exception", ignoreCase = true)
}

data class VercelEnvVar(
  val id: String,
  val key: String,
  val target: List<String>,
  val type: String,
)

data class WorkflowRunSummary(
  val id: Long,
  val name: String,
  val workflowName: String?,
  val headBranch: String,
  val headSha: String,
  val status: String,
  val conclusion: String?,
  val htmlUrl: String,
  val createdAt: String,
  val updatedAt: String,
  val runNumber: Int,
) {
  val isFailure: Boolean
    get() = conclusion.equals("failure", ignoreCase = true) ||
      conclusion.equals("timed_out", ignoreCase = true) ||
      conclusion.equals("startup_failure", ignoreCase = true)
}

data class WorkflowJobSummary(
  val id: Long,
  val name: String,
  val status: String,
  val conclusion: String?,
  val failedSteps: List<String>,
)
