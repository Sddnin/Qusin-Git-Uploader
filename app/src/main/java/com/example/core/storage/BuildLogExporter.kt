package com.example.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.common.AppError
import com.example.core.common.AppResult
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportedLogFile(
  val fileName: String,
  val displayLocation: String,
  val contentUri: Uri,
)

class BuildLogExporter(private val context: Context) {

  fun sanitizeFileName(rawName: String, fallbackExt: String = "log"): String {
    val clean = rawName.trim()
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .trim('_')
      .ifBlank { "build_error_log" }
    return if (clean.contains('.')) clean else "$clean.$fallbackExt"
  }

  suspend fun writeBytesToUri(uri: Uri, bytes: ByteArray): AppResult<Unit> = withContext(Dispatchers.IO) {
    try {
      context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
        out.write(bytes)
        out.flush()
      } ?: return@withContext AppResult.Failure(AppError.Unknown("Unable to open output stream for selected URI."))
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  suspend fun writeFileToUri(uri: Uri, sourceFile: File): AppResult<Unit> = withContext(Dispatchers.IO) {
    try {
      if (!sourceFile.exists()) {
        return@withContext AppResult.Failure(AppError.Http404("Temporary log file not found."))
      }
      context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
        sourceFile.inputStream().use { input ->
          val buf = ByteArray(32 * 1024)
          while (true) {
            val read = input.read(buf)
            if (read == -1) break
            out.write(buf, 0, read)
          }
          out.flush()
        }
      } ?: return@withContext AppResult.Failure(AppError.Unknown("Unable to write selected file URI."))
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  /**
   * Saves a build error log directly to Downloads/QusinLogs on Android 10+ via scoped MediaStore
   * (zero permissions needed), or falls back to FileProvider cache URI on older Android versions.
   */
  suspend fun saveToDownloadsOrCache(
    rawFileName: String,
    mimeType: String,
    bytes: ByteArray,
  ): AppResult<ExportedLogFile> = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(
      rawName = rawFileName,
      fallbackExt = if (mimeType.contains("zip")) "zip" else "log",
    )
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, safeName)
          put(MediaStore.Downloads.MIME_TYPE, mimeType)
          put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/QusinLogs")
          put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (itemUri != null) {
          resolver.openOutputStream(itemUri)?.use { out ->
            out.write(bytes)
            out.flush()
          }
          val publishValues = ContentValues().apply {
            put(MediaStore.Downloads.IS_PENDING, 0)
          }
          resolver.update(itemUri, publishValues, null, null)
          return@withContext AppResult.Success(
            ExportedLogFile(
              fileName = safeName,
              displayLocation = "Downloads/QusinLogs/$safeName",
              contentUri = itemUri,
            ),
          )
        }
      }

      // Fallback for Android 7-9: save in FileProvider cache dir so user can open/share immediately
      val dir = File(context.cacheDir, "qusin_logs").apply { mkdirs() }
      val outFile = File(dir, safeName)
      FileOutputStream(outFile).use { out ->
        out.write(bytes)
        out.flush()
      }
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      AppResult.Success(
        ExportedLogFile(
          fileName = safeName,
          displayLocation = "App Cache/$safeName",
          contentUri = uri,
        ),
      )
    } catch (t: Throwable) {
      AppResult.Failure(AppError.fromThrowable(t))
    }
  }

  suspend fun saveTextToDownloads(
    rawFileName: String,
    text: String,
  ): AppResult<ExportedLogFile> = saveToDownloadsOrCache(
    rawFileName = rawFileName,
    mimeType = "text/plain",
    bytes = text.toByteArray(StandardCharsets.UTF_8),
  )

  fun buildShareIntent(uri: Uri, mimeType: String = "text/plain", title: String): Intent {
    val share = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(share, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
}
