package com.example.feature.repository

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.common.AppStrings
import com.example.core.common.FormatUtils
import com.example.core.designsystem.AppErrorCard
import com.example.core.designsystem.CyberBadge
import com.example.core.designsystem.GlassCard
import com.example.core.designsystem.LocalCyberPalette
import com.example.core.designsystem.SkeletonShimmerBox
import com.example.core.security.OAuthBrowserLauncher
import com.example.core.storage.BuildLogExporter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VercelHubSection(
  state: VercelUiState,
  viewModel: VercelViewModel,
  logExporter: BuildLogExporter,
  strings: AppStrings,
) {
  val palette = LocalCyberPalette.current
  val context = LocalContext.current
  val toolbarColorInt = MaterialTheme.colorScheme.surface.toArgb()

  var tokenInput by remember { mutableStateOf("") }
  var showToken by remember { mutableStateOf(false) }
  var showUpdateTokenInput by remember { mutableStateOf(false) }
  var showCreateProjectDialog by remember { mutableStateOf(false) }
  var showAddEnvDialog by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("vercel_hub_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Vercel Authentication Card
    item {
      GlassCard(
        modifier = Modifier.fillMaxWidth(),
        glowColor = palette.purpleGlow,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.Bolt, contentDescription = null, tint = palette.purpleGlow)
          Text(strings.vercelAuthTitle, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(10.dp))

        if (state.user != null && !showUpdateTokenInput) {
          val u = state.user
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (!u.avatarUrl.isNullOrBlank()) {
              AsyncImage(
                model = u.avatarUrl,
                contentDescription = u.username,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(46.dp)
                  .clip(CircleShape),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text("@${u.username}", style = MaterialTheme.typography.titleMedium)
              if (!u.email.isNullOrBlank()) {
                Text(
                  text = u.email,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            CyberBadge(text = strings.connectedStatus, color = palette.successAccent)
          }
          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { showUpdateTokenInput = true },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.updateToken, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { viewModel.disconnect(deleteCredentials = false) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.disconnectGithub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(Modifier.height(4.dp))
          TextButton(
            onClick = { viewModel.disconnect(deleteCredentials = true) },
            colors = ButtonDefaults.textButtonColors(contentColor = palette.errorAccent),
          ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.deleteCredentials)
          }
        } else {
          OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            placeholder = { Text(strings.vercelTokenHint) },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showToken = !showToken }) {
                Icon(
                  imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = "Toggle token visibility",
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("vercel_token_input"),
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = strings.tokenSecurityNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                viewModel.connectWithToken(tokenInput)
                tokenInput = ""
                showUpdateTokenInput = false
              },
              enabled = tokenInput.isNotBlank() && !state.isLoading,
              modifier = Modifier.testTag("vercel_connect_button"),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.cyanGlow,
                contentColor = Color(0xFF08111E),
              ),
            ) {
              Text(strings.validateAndConnect, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
              onClick = {
                OAuthBrowserLauncher.launchAuthUrl(
                  context = context,
                  authUri = Uri.parse("https://vercel.com/account/tokens"),
                  isDarkMode = palette.isDark,
                  toolbarColor = toolbarColorInt,
                )
              },
              modifier = Modifier.testTag("vercel_open_token_page_btn"),
            ) {
              Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.vercelTokenHelpBtn)
            }
            if (showUpdateTokenInput) {
              TextButton(onClick = { showUpdateTokenInput = false }) {
                Text(strings.cancel)
              }
            }
          }
        }
      }
    }

    state.infoBanner?.let { banner ->
      item {
        GlassCard(glowColor = palette.successAccent, contentPadding = PaddingValues(12.dp)) {
          Text(banner, style = MaterialTheme.typography.bodyMedium, color = palette.successAccent)
        }
      }
    }

    state.error?.let { err ->
      item {
        AppErrorCard(
          error = err,
          isVi = strings.isVi,
          onRetry = { viewModel.refreshProjects() },
          retryLabel = strings.retryTask,
        )
      }
    }

    if (state.user != null) {
      // Teams / Scope Selector
      if (state.teams.isNotEmpty()) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Text(strings.vercelTeamLabel, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                FilterChip(
                  selected = state.selectedTeamId.isEmpty(),
                  onClick = { viewModel.selectTeam("") },
                  label = { Text(strings.vercelPersonalScope) },
                )
              }
              items(state.teams, key = { it.id }) { team ->
                FilterChip(
                  selected = state.selectedTeamId == team.id,
                  onClick = { viewModel.selectTeam(team.id) },
                  label = { Text(team.name) },
                )
              }
            }
          }
        }
      }

      // Search & Create Project bar
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = { Text(strings.vercelSearchProjectsHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("vercel_project_search_input"),
          )
          IconButton(
            onClick = { viewModel.refreshProjects() },
            modifier = Modifier.testTag("vercel_refresh_projects_btn"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = strings.refresh)
          }
          Button(
            onClick = { showCreateProjectDialog = true },
            modifier = Modifier.testTag("vercel_create_project_btn"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.vercelCreateProjectBtn)
          }
        }
      }

      if (state.isLoading) {
        items(3) {
          SkeletonShimmerBox(
            modifier = Modifier
              .fillMaxWidth()
              .height(78.dp),
          )
        }
      } else {
        items(state.projects, key = { it.id }) { proj ->
          val isSelected = state.selectedProject?.id == proj.id
          GlassCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("vercel_project_card_${proj.name}"),
            glowColor = if (isSelected) palette.cyanGlow else null,
            onClick = { viewModel.selectProject(proj) },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(proj.name, style = MaterialTheme.typography.titleMedium)
                proj.latestDeploymentUrl?.let { url ->
                  Text(
                    text = url.removePrefix("https://"),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.cyanGlow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              proj.latestDeploymentUrl?.let { url ->
                IconButton(
                  onClick = {
                    runCatching {
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                  },
                ) {
                  Icon(Icons.Rounded.OpenInNew, contentDescription = strings.vercelOpenPreviewBtn)
                }
              }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              proj.framework?.let { fw ->
                CyberBadge(text = fw, color = palette.purpleGlow)
              }
              proj.latestDeploymentState?.let { depState ->
                val stateColor = when (depState.uppercase()) {
                  "READY" -> palette.successAccent
                  "ERROR", "CANCELED" -> palette.errorAccent
                  else -> palette.warningAccent
                }
                CyberBadge(text = depState.uppercase(), color = stateColor)
              }
            }
          }
        }
      }

      // Deployments & Build Logs for Selected Project
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = state.selectedProject?.let { "${it.name} • ${strings.vercelDeploymentsTitle}" }
                ?: strings.vercelDeploymentsTitle,
              style = MaterialTheme.typography.titleLarge,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { viewModel.refreshDeployments() }) {
              Icon(Icons.Rounded.Refresh, contentDescription = strings.refresh)
            }
          }

          if (state.isLoadingDetails) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }

          Spacer(Modifier.height(8.dp))
          if (state.deployments.isEmpty()) {
            Text(
              text = strings.noRecentDeployments,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              state.deployments.take(15).forEach { dep ->
                val badgeColor = when (dep.state.uppercase()) {
                  "READY" -> palette.successAccent
                  "ERROR", "CANCELED" -> palette.errorAccent
                  else -> palette.warningAccent
                }
                GlassCard(
                  modifier = Modifier.fillMaxWidth(),
                  glowColor = if (dep.state.equals("ERROR", ignoreCase = true)) palette.errorAccent else null,
                  contentPadding = PaddingValues(12.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = dep.url.removePrefix("https://").ifBlank { dep.uid },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${dep.target ?: "preview"} • ${FormatUtils.formatTimestamp(dep.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    CyberBadge(text = dep.state, color = badgeColor)
                  }
                  if (!dep.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                      text = dep.errorMessage,
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.errorAccent,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Spacer(Modifier.height(8.dp))
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    OutlinedButton(
                      onClick = { viewModel.openDeploymentBuildLog(dep) },
                      modifier = Modifier.testTag("vercel_view_log_${dep.uid}"),
                    ) {
                      Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text(strings.viewBuildLogBtn)
                    }
                    if (dep.url.isNotBlank()) {
                      OutlinedButton(
                        onClick = {
                          runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dep.url)))
                          }
                        },
                      ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.vercelOpenPreviewBtn)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Environment Variables Card
      state.selectedProject?.let { selProject ->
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
                Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, tint = palette.cyanGlow)
                Text("${selProject.name} • ${strings.vercelEnvVarsTitle}", style = MaterialTheme.typography.titleMedium)
              }
              OutlinedButton(
                onClick = { showAddEnvDialog = true },
                modifier = Modifier.testTag("vercel_add_env_btn"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.vercelAddEnvVarBtn)
              }
            }
            Spacer(Modifier.height(8.dp))
            if (state.envVars.isEmpty()) {
              Text(
                text = "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                state.envVars.forEach { env ->
                  CyberBadge(
                    text = "${env.key} (${env.target.joinToString("/")})",
                    color = palette.cyanGlow,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  state.inspectingDeployment?.let { dep ->
    val logEntries = remember(state.buildLogs) {
      state.buildLogs.map { line ->
        BuildLogEntryLine(
          text = "[${line.type}] ${line.text}",
          isError = line.isErrorLine,
        )
      }
    }
    BuildLogViewerDialog(
      title = "${dep.name} • ${dep.state}",
      subtitle = dep.url.removePrefix("https://"),
      suggestedFileName = "vercel_${dep.name}_${dep.uid.take(8)}.log",
      lines = logEntries,
      isLoading = state.isLoadingLogs,
      strings = strings,
      logExporter = logExporter,
      onDismiss = viewModel::closeDeploymentBuildLog,
    )
  }

  if (showCreateProjectDialog) {
    var name by remember { mutableStateOf("") }
    var framework by remember { mutableStateOf("") }
    var buildCmd by remember { mutableStateOf("") }
    var outDir by remember { mutableStateOf("") }
    var rootDir by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showCreateProjectDialog = false },
      title = { Text(strings.vercelCreateProjectBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings.vercelProjectNameLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = framework,
            onValueChange = { framework = it },
            label = { Text(strings.vercelFrameworkLabel) },
            placeholder = { Text("nextjs, vite, create-react-app") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = buildCmd,
            onValueChange = { buildCmd = it },
            label = { Text(strings.vercelBuildCommandLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = outDir,
            onValueChange = { outDir = it },
            label = { Text(strings.vercelOutputDirLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = rootDir,
            onValueChange = { rootDir = it },
            label = { Text(strings.vercelRootDirLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.createProject(name, framework, buildCmd, outDir, rootDir)
            showCreateProjectDialog = false
          },
          enabled = name.isNotBlank(),
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateProjectDialog = false }) { Text(strings.cancel) }
      },
    )
  }

  if (showAddEnvDialog) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddEnvDialog = false },
      title = { Text(strings.vercelAddEnvVarBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(strings.vercelEnvKeyLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(strings.vercelEnvValueLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.addEnvVar(key, value)
            showAddEnvDialog = false
          },
          enabled = key.isNotBlank(),
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddEnvDialog = false }) { Text(strings.cancel) }
      },
    )
  }
}
