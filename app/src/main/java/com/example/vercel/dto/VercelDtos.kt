package com.example.vercel.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VercelUserEnvelopeDto(
  val user: VercelUserDto,
)

@JsonClass(generateAdapter = true)
data class VercelUserDto(
  val id: String = "",
  val uid: String? = null,
  val username: String = "",
  val email: String? = null,
  val name: String? = null,
  val avatar: String? = null,
)

@JsonClass(generateAdapter = true)
data class VercelTeamsResponseDto(
  val teams: List<VercelTeamDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class VercelTeamDto(
  val id: String,
  val slug: String = "",
  val name: String = "",
)

@JsonClass(generateAdapter = true)
data class VercelProjectsResponseDto(
  val projects: List<VercelProjectDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class VercelProjectDto(
  val id: String,
  val name: String,
  val framework: String? = null,
  val updatedAt: Long = 0L,
  val rootDirectory: String? = null,
  val buildCommand: String? = null,
  val outputDirectory: String? = null,
  val latestDeployments: List<VercelDeploymentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CreateVercelProjectRequestDto(
  val name: String,
  val framework: String? = null,
  val buildCommand: String? = null,
  val outputDirectory: String? = null,
  val rootDirectory: String? = null,
)

@JsonClass(generateAdapter = true)
data class VercelDeploymentsResponseDto(
  val deployments: List<VercelDeploymentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class VercelDeploymentDto(
  val id: String? = null,
  val uid: String? = null,
  val name: String = "",
  val url: String? = null,
  val state: String? = null,
  val readyState: String? = null,
  val target: String? = null,
  val created: Long? = null,
  val createdAt: Long? = null,
  val inspectorUrl: String? = null,
  val errorMessage: String? = null,
  val errorCode: String? = null,
)

@JsonClass(generateAdapter = true)
data class VercelDeploymentFileDto(
  val file: String,
  val sha: String,
  val size: Long,
)

@JsonClass(generateAdapter = true)
data class VercelProjectSettingsDto(
  val framework: String? = null,
  val buildCommand: String? = null,
  val outputDirectory: String? = null,
  val rootDirectory: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateVercelDeploymentRequestDto(
  val name: String,
  val project: String? = null,
  val target: String? = null,
  val files: List<VercelDeploymentFileDto>,
  val projectSettings: VercelProjectSettingsDto? = null,
)

@JsonClass(generateAdapter = true)
data class VercelEventPayloadDto(
  val text: String? = null,
  val date: Long? = null,
  val statusCode: Int? = null,
)

@JsonClass(generateAdapter = true)
data class VercelBuildEventDto(
  val id: String? = null,
  val type: String? = null,
  val created: Long? = null,
  val date: Long? = null,
  val text: String? = null,
  val payload: VercelEventPayloadDto? = null,
)

@JsonClass(generateAdapter = true)
data class VercelEnvListResponseDto(
  val envs: List<VercelEnvVarDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class VercelEnvVarDto(
  val id: String = "",
  val key: String = "",
  val target: List<String> = emptyList(),
  val type: String = "encrypted",
)

@JsonClass(generateAdapter = true)
data class CreateVercelEnvRequestDto(
  val key: String,
  val value: String,
  val type: String = "encrypted",
  val target: List<String> = listOf("production", "preview", "development"),
)
