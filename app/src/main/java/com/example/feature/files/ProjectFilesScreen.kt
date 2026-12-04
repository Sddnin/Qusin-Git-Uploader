package com.example.feature.files

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.FormatUtils
import com.example.core.common.LocalStrings
import com.example.core.designsystem.AppErrorCard
import com.example.core.designsystem.CyberBadge
import com.example.core.designsystem.GlassCard
import com.example.core.designsystem.LocalCyberPalette
import com.example.domain.model.TargetPlatform

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectFilesScreen(
  viewModel: ProjectFilesViewModel,
  onNavigateToUpload: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val strings = LocalStrings.current
  val palette = LocalCyberPalette.current
  val context = LocalContext.current

  var showNewFileDialog by remember { mutableStateOf(false) }
  var showPushGitHubDialog by remember { mutableStateOf(false) }
  var showDeployVercelDialog by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("project_files_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Workspace Header & GitHub Repo Loader
    item {
      GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.cyanGlow)
            Column {
              Text(strings.projectFilesTitle, style = MaterialTheme.typography.titleLarge)
              Text(
                text = "${state.projectName} • ${state.totalFilesCount} files" +
                  if (state.dirtyCount > 0) " • ${state.dirtyCount} edited" else "",
                style = MaterialTheme.typography.labelMedium,
                color = palette.cyanGlow,
              )
            }
          }
          OutlinedButton(
            onClick = { showNewFileDialog = true },
            modifier = Modifier.testTag("new_workspace_file_btn"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.editorNewFileBtn)
          }
        }

        if (state.repos.isNotEmpty()) {
          Spacer(Modifier.height(10.dp))
          Text(strings.loadFromGitHubRepoLabel, style = MaterialTheme.typography.labelMedium)
          Spacer(Modifier.height(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.repos.take(15), key = { it.id }) { repo ->
              FilterChip(
                selected = state.remoteRepoFullName == repo.fullName,
                onClick = { viewModel.loadGitHubRepoTree(repo) },
                label = { Text(repo.name) },
              )
            }
          }
        }

        if (state.isLoadingTree || state.isPushingOrDeploying) {
          Spacer(Modifier.height(10.dp))
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          state.progressMessage?.let { msg ->
            Spacer(Modifier.height(4.dp))
            Text(msg, style = MaterialTheme.typography.labelSmall, color = palette.cyanGlow)
          }
        }
      }
    }

    state.statusBanner?.let { banner ->
      item {
        GlassCard(glowColor = palette.successAccent, contentPadding = PaddingValues(12.dp)) {
          Text(banner, style = MaterialTheme.typography.bodyMedium, color = palette.successAccent)
          state.lastDeployment?.let { dep ->
            if (dep.url.isNotBlank()) {
              Spacer(Modifier.height(6.dp))
              OutlinedButton(
                onClick = {
                  runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dep.url)))
                  }
                },
              ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("${strings.vercelOpenPreviewBtn}: ${dep.url.removePrefix("https://")}")
              }
            }
          }
        }
      }
    }

    state.error?.let { err ->
      item { AppErrorCard(error = err, isVi = strings.isVi) }
    }

    // Search + Breadcrumb + Tree/Flat toggle + Direct Push/Deploy bar
    if (state.totalFilesCount > 0) {
      item {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = { Text(strings.searchProjectFilesHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("project_files_search_input"),
          )
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              if (state.currentDirectory.isNotEmpty() && !state.showFlatAllFiles) {
                IconButton(
                  onClick = viewModel::navigateUp,
                  modifier = Modifier.size(36.dp),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up directory")
                }
              }
              Text(
                text = if (state.showFlatAllFiles) {
                  strings.allProjectFilesMode
                } else {
                  "/${state.currentDirectory}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = palette.cyanGlow,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            FilterChip(
              selected = state.showFlatAllFiles,
              onClick = { viewModel.setShowFlatAllFiles(!state.showFlatAllFiles) },
              label = { Text(strings.flatListToggle) },
            )
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (state.repos.isNotEmpty()) {
              Button(
                onClick = { showPushGitHubDialog = true },
                enabled = !state.isPushingOrDeploying,
                modifier = Modifier.testTag("explorer_push_github_btn"),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (state.activePlatform == TargetPlatform.GITHUB) palette.cyanGlow else MaterialTheme.colorScheme.secondary,
                  contentColor = Color(0xFF08111E),
                ),
              ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.pushToGitHubBtn, fontWeight = FontWeight.SemiBold)
              }
            }
            Button(
              onClick = { showDeployVercelDialog = true },
              enabled = !state.isPushingOrDeploying,
              modifier = Modifier.testTag("explorer_deploy_vercel_btn"),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (state.activePlatform == TargetPlatform.VERCEL) palette.cyanGlow else palette.purpleGlow,
                contentColor = if (state.activePlatform == TargetPlatform.VERCEL) Color(0xFF08111E) else Color.White,
              ),
            ) {
              Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.deployToVercelBtn, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Folders inside current directory
      items(state.foldersInCurrentDir, key = { "dir:${it.fullPath}" }) { folder ->
        GlassCard(
          onClick = { viewModel.openDirectory(folder.fullPath) },
          contentPadding = PaddingValues(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.Folder, contentDescription = null, tint = palette.cyanGlow)
              Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              if (folder.modifiedInsideCount > 0) {
                CyberBadge(text = "${folder.modifiedInsideCount} edited", color = palette.warningAccent)
              }
              CyberBadge(text = "${folder.fileCount} files", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }

      // Files inside current directory (or flat search results)
      items(state.filesInCurrentDir.take(250), key = { "file:${it.relativePath}" }) { file ->
        val isModified = file.relativePath in state.modifiedPaths
        val isAdded = file.relativePath in state.addedPaths
        GlassCard(
          onClick = { viewModel.openFileInEditor(file) },
          glowColor = if (isModified || isAdded) palette.warningAccent else null,
          contentPadding = PaddingValues(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("explorer_file_${file.name}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = if (isModified || isAdded) palette.warningAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (state.showFlatAllFiles || state.searchQuery.isNotBlank()) file.relativePath else file.name,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${file.fileType} • ${FormatUtils.formatBytes(file.sizeBytes)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              if (isAdded) {
                CyberBadge(text = "NEW", color = palette.successAccent)
              } else if (isModified) {
                CyberBadge(text = "EDITED", color = palette.warningAccent)
              }
              Icon(
                Icons.Rounded.Edit,
                contentDescription = strings.editorOpenBtn,
                tint = palette.cyanGlow,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    } else if (!state.isLoadingTree) {
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.cyanGlow, modifier = Modifier.size(40.dp))
            Text(
              text = strings.projectFilesEmptyHint,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onNavigateToUpload) {
              Text(strings.navUpload)
            }
          }
        }
      }
    }
  }

  state.editor?.let { editor ->
    CodeEditorDialog(
      editor = editor,
      strings = strings,
      onContentChange = viewModel::updateEditorContent,
      onSave = viewModel::saveEditorFile,
      onRevert = viewModel::revertEditorChanges,
      onDelete = { viewModel.deleteFile(editor.relativePath) },
      onExportUri = viewModel::exportEditedFileToUri,
      onClose = viewModel::closeEditor,
    )
  }

  if (showNewFileDialog) {
    var pathInput by remember {
      mutableStateOf(if (state.currentDirectory.isEmpty()) "" else "${state.currentDirectory}/")
    }
    var initialText by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showNewFileDialog = false },
      title = { Text(strings.editorNewFileBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = pathInput,
            onValueChange = { pathInput = it },
            label = { Text(strings.newFilePathLabel) },
            placeholder = { Text("vercel.json or src/index.ts") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = initialText,
            onValueChange = { initialText = it },
            label = { Text(strings.newFileContentLabel) },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.createNewTextFile(pathInput, initialText)
            showNewFileDialog = false
          },
          enabled = pathInput.isNotBlank(),
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewFileDialog = false }) { Text(strings.cancel) }
      },
    )
  }

  if (showPushGitHubDialog && state.repos.isNotEmpty()) {
    val defaultRepo = state.repos.firstOrNull { it.fullName == state.remoteRepoFullName } ?: state.repos.first()
    var selectedRepo by remember { mutableStateOf(defaultRepo) }
    var branch by remember { mutableStateOf(state.remoteBranch ?: defaultRepo.defaultBranch) }
    var commitMsg by remember { mutableStateOf("Edit project files via Qusin Editor") }
    var onlyModified by remember { mutableStateOf(state.dirtyCount > 0) }

    AlertDialog(
      onDismissRequest = { showPushGitHubDialog = false },
      title = { Text(strings.pushToGitHubBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.repos, key = { it.id }) { repo ->
              FilterChip(
                selected = selectedRepo.id == repo.id,
                onClick = {
                  selectedRepo = repo
                  branch = repo.defaultBranch
                },
                label = { Text(repo.name) },
              )
            }
          }
          OutlinedTextField(
            value = branch,
            onValueChange = { branch = it },
            label = { Text(strings.targetBranchLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = commitMsg,
            onValueChange = { commitMsg = it },
            label = { Text(strings.commitMessageLabel) },
            modifier = Modifier.fillMaxWidth(),
          )
          if (state.remoteRepoFullName != null && state.dirtyCount > 0) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(strings.pushOnlyModifiedLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              Switch(checked = onlyModified, onCheckedChange = { onlyModified = it })
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.pushChangesToGitHub(selectedRepo, branch, commitMsg, onlyModified)
            showPushGitHubDialog = false
          },
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showPushGitHubDialog = false }) { Text(strings.cancel) }
      },
    )
  }

  if (showDeployVercelDialog) {
    var projectName by remember { mutableStateOf(state.projectName) }
    var selectedProjId by remember { mutableStateOf<String?>(null) }
    var isProd by remember { mutableStateOf(true) }

    AlertDialog(
      onDismissRequest = { showDeployVercelDialog = false },
      title = { Text(strings.deployToVercelBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (state.vercelProjects.isNotEmpty()) {
            Text(strings.vercelTargetProjectLabel, style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(state.vercelProjects, key = { it.id }) { proj ->
                FilterChip(
                  selected = selectedProjId == proj.id,
                  onClick = {
                    selectedProjId = proj.id
                    projectName = proj.name
                  },
                  label = { Text(proj.name) },
                )
              }
            }
          }
          OutlinedTextField(
            value = projectName,
            onValueChange = {
              projectName = it
              selectedProjId = null
            },
            label = { Text(strings.vercelProjectNameLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.vercelProductionTargetLabel, style = MaterialTheme.typography.bodyMedium)
            Switch(checked = isProd, onCheckedChange = { isProd = it })
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deployWorkspaceToVercel(projectName, selectedProjId, isProd)
            showDeployVercelDialog = false
          },
          enabled = projectName.isNotBlank(),
        ) {
          Text(strings.deployToVercelBtn)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeployVercelDialog = false }) { Text(strings.cancel) }
      },
    )
  }
}
