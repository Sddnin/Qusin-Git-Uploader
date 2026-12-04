package com.example.feature.repository

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.common.AppResult
import com.example.core.common.AppStrings
import com.example.core.designsystem.CyberBadge
import com.example.core.designsystem.LocalCyberPalette
import com.example.core.storage.BuildLogExporter
import com.example.core.storage.ExportedLogFile
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.launch

data class BuildLogEntryLine(
  val text: String,
  val isError: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BuildLogViewerDialog(
  title: String,
  subtitle: String?,
  suggestedFileName: String,
  lines: List<BuildLogEntryLine>,
  isLoading: Boolean,
  strings: AppStrings,
  logExporter: BuildLogExporter,
  onDownloadZip: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val palette = LocalCyberPalette.current
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()

  var errorsOnly by remember { mutableStateOf(false) }
  var savedFile by remember { mutableStateOf<ExportedLogFile?>(null) }
  var exportStatus by remember { mutableStateOf<String?>(null) }

  val filteredLines = remember(lines, errorsOnly) {
    if (errorsOnly) lines.filter { it.isError } else lines
  }
  val errorCount = remember(lines) { lines.count { it.isError } }
  val fullText = remember(lines) { lines.joinToString("\n") { it.text } }

  val saveAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/plain"),
  ) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        val textToSave = if (errorsOnly && filteredLines.isNotEmpty()) {
          filteredLines.joinToString("\n") { it.text }
        } else {
          fullText
        }
        when (val res = logExporter.writeBytesToUri(uri, textToSave.toByteArray(StandardCharsets.UTF_8))) {
          is AppResult.Success -> exportStatus = "${strings.buildLogSavedMsg}: $suggestedFileName"
          is AppResult.Failure -> exportStatus = res.error.title(strings.isVi)
        }
      }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Scaffold(
      modifier = Modifier
        .fillMaxSize()
        .testTag("build_log_viewer_dialog"),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        Column {
          TopAppBar(
            title = {
              Column {
                Text(
                  text = title,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                  Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            },
            navigationIcon = {
              IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_build_log_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close)
              }
            },
            actions = {
              IconButton(
                onClick = {
                  clipboard.setText(AnnotatedString(fullText))
                  exportStatus = strings.linkCopiedMsg
                },
                enabled = fullText.isNotEmpty(),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyLinkBtn)
              }
            },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
      },
      bottomBar = {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            exportStatus?.let { status ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = status,
                  style = MaterialTheme.typography.labelSmall,
                  color = palette.successAccent,
                  modifier = Modifier.weight(1f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                savedFile?.let { exported ->
                  IconButton(
                    onClick = {
                      runCatching {
                        context.startActivity(
                          logExporter.buildShareIntent(exported.contentUri, "text/plain", exported.fileName),
                        )
                      }
                    },
                  ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share log", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
            FlowRow(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Button(
                onClick = {
                  scope.launch {
                    val content = if (errorsOnly && filteredLines.isNotEmpty()) {
                      filteredLines.joinToString("\n") { it.text }
                    } else {
                      fullText
                    }
                    when (val res = logExporter.saveTextToDownloads(suggestedFileName, content)) {
                      is AppResult.Success -> {
                        savedFile = res.data
                        exportStatus = "${strings.buildLogSavedMsg}: ${res.data.displayLocation}"
                      }
                      is AppResult.Failure -> {
                        exportStatus = res.error.title(strings.isVi)
                      }
                    }
                  }
                },
                enabled = !isLoading && fullText.isNotEmpty(),
                modifier = Modifier.testTag("download_build_log_btn"),
                colors = ButtonDefaults.buttonColors(
                  containerColor = palette.cyanGlow,
                  contentColor = Color(0xFF08111E),
                ),
              ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.downloadLogBtn, fontWeight = FontWeight.SemiBold)
              }

              OutlinedButton(
                onClick = {
                  saveAsLauncher.launch(logExporter.sanitizeFileName(suggestedFileName, "log"))
                },
                enabled = !isLoading && fullText.isNotEmpty(),
                modifier = Modifier.testTag("save_build_log_as_btn"),
              ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.saveLogAsBtn)
              }

              if (onDownloadZip != null) {
                OutlinedButton(
                  onClick = onDownloadZip,
                  enabled = !isLoading,
                  modifier = Modifier.testTag("download_build_log_zip_btn"),
                ) {
                  Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.downloadZipLogBtn)
                }
              }
            }
          }
        }
      },
    ) { padding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .padding(12.dp),
      ) {
        if (isLoading) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CyberBadge(text = "${lines.size} lines", color = palette.cyanGlow)
            if (errorCount > 0) {
              CyberBadge(text = "$errorCount errors", color = palette.errorAccent)
            }
          }
          FilterChip(
            selected = errorsOnly,
            onClick = { errorsOnly = !errorsOnly },
            leadingIcon = {
              Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (errorsOnly) palette.errorAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
            label = { Text(strings.buildLogErrorsOnly) },
            modifier = Modifier.testTag("build_log_errors_filter"),
          )
        }

        Spacer(Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = palette.terminalBg,
          modifier = Modifier.fillMaxSize(),
        ) {
          val hScroll = rememberScrollState()
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .horizontalScroll(hScroll)
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            items(filteredLines) { entry ->
              Text(
                text = entry.text,
                style = MaterialTheme.typography.bodySmall.copy(
                  fontFamily = FontFamily.Monospace,
                  fontSize = 11.5.sp,
                  lineHeight = 16.sp,
                ),
                color = if (entry.isError) palette.errorAccent else palette.terminalText,
              )
            }
          }
        }
      }
    }
  }
}

fun isLikelyErrorLine(line: String): Boolean {
  return line.contains("error", ignoreCase = true) ||
    line.contains("failed", ignoreCase = true) ||
    line.contains("exception", ignoreCase = true) ||
    line.contains("fatal", ignoreCase = true) ||
    line.contains("##[error]", ignoreCase = true) ||
    line.contains("ERR!")
}
