package com.example.vercel.api

import com.example.vercel.dto.CreateVercelDeploymentRequestDto
import com.example.vercel.dto.CreateVercelEnvRequestDto
import com.example.vercel.dto.CreateVercelProjectRequestDto
import com.example.vercel.dto.VercelDeploymentDto
import com.example.vercel.dto.VercelDeploymentsResponseDto
import com.example.vercel.dto.VercelEnvListResponseDto
import com.example.vercel.dto.VercelProjectDto
import com.example.vercel.dto.VercelProjectsResponseDto
import com.example.vercel.dto.VercelTeamsResponseDto
import com.example.vercel.dto.VercelUserEnvelopeDto
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface VercelApiService {
  @GET("v2/user")
  suspend fun getAuthenticatedUser(): Response<VercelUserEnvelopeDto>

  @GET("v2/user")
  suspend fun validateTokenWithExplicitHeader(
    @Header("Authorization") authorization: String,
  ): Response<VercelUserEnvelopeDto>

  @GET("v2/teams")
  suspend fun listTeams(
    @Query("limit") limit: Int = 25,
  ): Response<VercelTeamsResponseDto>

  @GET("v9/projects")
  suspend fun listProjects(
    @Query("teamId") teamId: String? = null,
    @Query("search") search: String? = null,
    @Query("limit") limit: Int = 50,
  ): Response<VercelProjectsResponseDto>

  @POST("v10/projects")
  suspend fun createProject(
    @Query("teamId") teamId: String? = null,
    @Body body: CreateVercelProjectRequestDto,
  ): Response<VercelProjectDto>

  @GET("v6/deployments")
  suspend fun listDeployments(
    @Query("projectId") projectId: String? = null,
    @Query("teamId") teamId: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<VercelDeploymentsResponseDto>

  @GET("v13/deployments/{idOrUrl}")
  suspend fun getDeployment(
    @Path("idOrUrl") idOrUrl: String,
    @Query("teamId") teamId: String? = null,
  ): Response<VercelDeploymentDto>

  @POST("v2/files")
  suspend fun uploadFile(
    @Query("teamId") teamId: String? = null,
    @Header("x-vercel-digest") sha1Digest: String,
    @Body body: RequestBody,
  ): Response<ResponseBody>

  @POST("v13/deployments")
  suspend fun createDeployment(
    @Query("teamId") teamId: String? = null,
    @Query("skipAutoDetectionConfirmation") skipAutoDetection: String = "1",
    @Body body: CreateVercelDeploymentRequestDto,
  ): Response<VercelDeploymentDto>

  @Streaming
  @GET("v3/deployments/{idOrUrl}/events")
  suspend fun getDeploymentEvents(
    @Path("idOrUrl") idOrUrl: String,
    @Query("builds") builds: Int = 1,
    @Query("limit") limit: Int = -1,
    @Query("direction") direction: String = "forward",
    @Query("teamId") teamId: String? = null,
  ): Response<ResponseBody>

  @GET("v9/projects/{idOrName}/env")
  suspend fun listProjectEnvs(
    @Path("idOrName") idOrName: String,
    @Query("teamId") teamId: String? = null,
  ): Response<VercelEnvListResponseDto>

  @POST("v10/projects/{idOrName}/env")
  suspend fun createProjectEnv(
    @Path("idOrName") idOrName: String,
    @Query("teamId") teamId: String? = null,
    @Body body: CreateVercelEnvRequestDto,
  ): Response<ResponseBody>
}
