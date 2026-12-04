package com.example.feature.files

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.common.AppStrings
import com.example.core.common.FormatUtils
import com.example.core.designsystem.CyberBadge
import com.example.core.designsystem.LocalCyberPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CodeEditorDialog(
  editor: OpenEditorState,
  strings: AppStrings,
  onContentChange: (String) -> Unit,
  onSave: () -> Unit,
  onRevert: () -> Unit,
  onDelete: () -> Unit,
  onExportUri: (android.net.Uri) -> Unit,
  onClose: () -> Unit,
) {
  val palette = LocalCyberPalette.current
  val saveDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/plain"),
  ) { uri ->
    if (uri != null) onExportUri(uri)
  }

  val lineCount = remember(editor.editedContent) {
    if (editor.editedContent.isEmpty()) 1 else editor.editedContent.count { it == '\n' } + 1
  }

  Dialog(
    onDismissRequest = onClose,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        Column {
          TopAppBar(
            title = {
              Column {
                Text(
                  text = editor.relativePath.substringAfterLast('/'),
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = editor.relativePath,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
            navigationIcon = {
              IconButton(onClick = onClose, modifier = Modifier.testTag("editor_close_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close)
              }
            },
            actions = {
              if (editor.isDirty) {
                CyberBadge(text = strings.editorUnsavedBadge, color = palette.warningAccent)
                Spacer(Modifier.width(6.dp))
              }
              if (!editor.isBinary && !editor.isLoading) {
                IconButton(
                  onClick = {
                    val fileName = editor.relativePath.substringAfterLast('/').ifBlank { "file.txt" }
                    saveDocumentLauncher.launch(fileName)
                  },
                ) {
                  Icon(Icons.Rounded.Download, contentDescription = strings.downloadLogBtn)
                }
                Button(
                  onClick = onSave,
                  enabled = editor.isDirty,
                  modifier = Modifier.testTag("editor_save_btn"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = palette.cyanGlow,
                    contentColor = Color(0xFF08111E),
                  ),
                ) {
                  Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.editorSaveBtn)
                }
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
          Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FlowRow(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              CyberBadge(
                text = "$lineCount lines • ${FormatUtils.formatBytes(editor.sizeBytes)}",
                color = palette.cyanGlow,
              )
              if (!editor.isBinary && editor.isDirty) {
                OutlinedButton(onClick = onRevert) {
                  Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.editorRevertBtn)
                }
              }
              TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = palette.errorAccent),
              ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.editorDeleteFileBtn)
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
        if (editor.isLoading) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (editor.isBinary) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.warningAccent, modifier = Modifier.size(32.dp))
              Text(strings.editorBinaryWarning, style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "${editor.relativePath} (${FormatUtils.formatBytes(editor.sizeBytes)})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          val lineNumbers = remember(lineCount) {
            (1..lineCount).joinToString("\n")
          }
          val vScroll = rememberScrollState()
          val hScroll = rememberScrollState()
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.terminalBg,
            modifier = Modifier.fillMaxSize(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(vScroll)
                .padding(10.dp),
            ) {
              Text(
                text = lineNumbers,
                style = MaterialTheme.typography.bodySmall.copy(
                  fontFamily = FontFamily.Monospace,
                  fontSize = 12.sp,
                  lineHeight = 18.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(end = 10.dp),
              )
              BasicTextField(
                value = editor.editedContent,
                onValueChange = onContentChange,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                  fontFamily = FontFamily.Monospace,
                  fontSize = 12.sp,
                  lineHeight = 18.sp,
                  color = palette.terminalText,
                  fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(palette.cyanGlow),
                modifier = Modifier
                  .weight(1f)
                  .horizontalScroll(hScroll)
                  .testTag("code_editor_textfield"),
              )
            }
          }
        }
      }
    }
  }
}
