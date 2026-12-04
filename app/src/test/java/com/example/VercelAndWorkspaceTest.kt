package com.example

import com.example.core.common.DefaultAppDispatchers
import com.example.core.security.TokenStore
import com.example.domain.model.AppSettings
import com.example.domain.model.TargetPlatform
import com.example.domain.model.VercelBuildLogLine
import com.example.domain.model.WorkflowRunSummary
import com.example.feature.repository.isLikelyErrorLine
import com.example.vercel.VercelRepositoryImpl
import com.example.vercel.api.VercelApiService
import com.squareup.moshi.Moshi
import java.io.ByteArrayInputStream
import java.lang.reflect.Proxy
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VercelAndWorkspaceTest {

  private fun fakeVercelRepository(): VercelRepositoryImpl {
    val api = Proxy.newProxyInstance(
      VercelApiService::class.java.classLoader,
      arrayOf(VercelApiService::class.java),
    ) { _, _, _ -> throw UnsupportedOperationException("Not called in unit parse test") } as VercelApiService
    val tokenStore = object : TokenStore {
      override fun saveToken(token: String) = Unit
      override fun getToken(): String? = null
      override fun clearToken() = Unit
      override fun hasToken(): Boolean = false
    }
    return VercelRepositoryImpl(
      api = api,
      tokenStore = tokenStore,
      dispatchers = DefaultAppDispatchers,
      moshi = Moshi.Builder().build(),
    )
  }

  @Test
  fun `sanitizeVercelProjectName normalizes invalid characters and casing`() {
    assertEquals("my-cool-app", VercelRepositoryImpl.sanitizeVercelProjectName("My Cool App!"))
    assertEquals("qusin_project-01", VercelRepositoryImpl.sanitizeVercelProjectName("  --Qusin_Project---01.. "))
    assertEquals("", VercelRepositoryImpl.sanitizeVercelProjectName("...---___"))
  }

  @Test
  fun `normalizeDeploymentUrl ensures https scheme`() {
    assertEquals("https://my-app.vercel.app", VercelRepositoryImpl.normalizeDeploymentUrl("my-app.vercel.app"))
    assertEquals("https://my-app.vercel.app", VercelRepositoryImpl.normalizeDeploymentUrl("https://my-app.vercel.app"))
    assertEquals("", VercelRepositoryImpl.normalizeDeploymentUrl("   "))
  }

  @Test
  fun `computeRawSha1AndLength hashes exact bytes without Git blob header`() {
    val payload = "console.log('hello vercel');\n".toByteArray(StandardCharsets.UTF_8)
    val (sha1, len) = VercelRepositoryImpl.computeRawSha1AndLength {
      ByteArrayInputStream(payload)
    }
    assertEquals(payload.size.toLong(), len)
    assertEquals(40, sha1.length)
    assertTrue(sha1.all { it in '0'..'9' || it in 'a'..'f' })
  }

  @Test
  fun `parseDeploymentEventsPayload parses JSON array and NDJSON streams`() {
    val repo = fakeVercelRepository()

    val jsonArray = """
      [
        {"id":"1","type":"command","payload":{"text":"npm run build","date":1700000000000}},
        {"id":"2","type":"stderr","payload":{"text":"Module not found: Error: Can't resolve './missing'","date":1700000001000}}
      ]
    """.trimIndent()
    val parsedArray = repo.parseDeploymentEventsPayload(jsonArray)
    assertEquals(2, parsedArray.size)
    assertEquals("npm run build", parsedArray[0].text)
    assertFalse(parsedArray[0].isErrorLine)
    assertTrue(parsedArray[1].isErrorLine)

    val ndjson = """
      {"id":"a","type":"stdout","text":"Installing dependencies...","created":1700000002000}
      {"id":"b","type":"stderr","text":"Type error: Property 'foo' does not exist","created":1700000003000}
    """.trimIndent()
    val parsedNdjson = repo.parseDeploymentEventsPayload(ndjson)
    assertEquals(2, parsedNdjson.size)
    assertEquals("Installing dependencies...", parsedNdjson[0].text)
    assertTrue(parsedNdjson[1].isErrorLine)
  }

  @Test
  fun `error line heuristics and defaults match platform expectations`() {
    val settings = AppSettings()
    assertEquals(TargetPlatform.GITHUB, settings.activePlatform)

    assertTrue(isLikelyErrorLine("##[error]Process completed with exit code 1."))
    assertTrue(isLikelyErrorLine("npm ERR! code ELIFECYCLE"))
    assertFalse(isLikelyErrorLine("Compiled successfully in 1.2s"))

    val failedRun = WorkflowRunSummary(
      id = 10L,
      name = "Android CI",
      workflowName = "CI",
      headBranch = "main",
      headSha = "abcdef1234567",
      status = "completed",
      conclusion = "failure",
      htmlUrl = "https://github.com/o/r/actions/runs/10",
      createdAt = "",
      updatedAt = "",
      runNumber = 42,
    )
    assertTrue(failedRun.isFailure)

    val okLine = VercelBuildLogLine("1", 0L, "stdout", "Build completed")
    assertFalse(okLine.isErrorLine)
  }
}
