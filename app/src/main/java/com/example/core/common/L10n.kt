package com.example.core.common

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.common.l10n.DeStrings
import com.example.core.common.l10n.EnStrings
import com.example.core.common.l10n.EsStrings
import com.example.core.common.l10n.FrStrings
import com.example.core.common.l10n.IdStrings
import com.example.core.common.l10n.JaStrings
import com.example.core.common.l10n.KoStrings
import com.example.core.common.l10n.PtStrings
import com.example.core.common.l10n.RuStrings
import com.example.core.common.l10n.ViStrings
import com.example.core.common.l10n.ZhStrings
import java.util.Locale

enum class AppLanguage(val code: String, val displayName: String) {
  SYSTEM("system", "System Auto"),
  VI("vi", "Tiếng Việt"),
  EN("en", "English"),
  ZH("zh", "中文 (简体)"),
  JA("ja", "日本語"),
  KO("ko", "한국어"),
  ES("es", "Español"),
  FR("fr", "Français"),
  DE("de", "Deutsch"),
  PT("pt", "Português"),
  RU("ru", "Русский"),
  ID("id", "Bahasa Indonesia"),
}

fun resolveAppLanguage(
  selected: AppLanguage,
  systemLocale: Locale = Locale.getDefault(),
): AppLanguage {
  if (selected != AppLanguage.SYSTEM) return selected
  val langCode = systemLocale.language.lowercase(Locale.ROOT)
  return when {
    langCode == "vi" -> AppLanguage.VI
    langCode == "en" -> AppLanguage.EN
    langCode == "zh" -> AppLanguage.ZH
    langCode == "ja" -> AppLanguage.JA
    langCode == "ko" -> AppLanguage.KO
    langCode == "es" -> AppLanguage.ES
    langCode == "fr" -> AppLanguage.FR
    langCode == "de" -> AppLanguage.DE
    langCode == "pt" -> AppLanguage.PT
    langCode == "ru" -> AppLanguage.RU
    langCode == "id" || langCode == "in" -> AppLanguage.ID
    else -> AppLanguage.EN
  }
}

fun resolveStrings(
  selected: AppLanguage,
  systemLocale: Locale = Locale.getDefault(),
): AppStrings {
  return when (resolveAppLanguage(selected, systemLocale)) {
    AppLanguage.SYSTEM, AppLanguage.EN -> EnStrings
    AppLanguage.VI -> ViStrings
    AppLanguage.ZH -> ZhStrings
    AppLanguage.JA -> JaStrings
    AppLanguage.KO -> KoStrings
    AppLanguage.ES -> EsStrings
    AppLanguage.FR -> FrStrings
    AppLanguage.DE -> DeStrings
    AppLanguage.PT -> PtStrings
    AppLanguage.RU -> RuStrings
    AppLanguage.ID -> IdStrings
  }
}

data class PlatformExtensionStrings(
  val navFiles: String,
  val platformGitHub: String,
  val platformVercel: String,
  val platformSwitchHint: String,
  val connectVercelPrompt: String,
  val actionDeployVercel: String,
  val actionBrowseEditFiles: String,
  val actionVercelHub: String,
  val recentDeployments: String,
  val noRecentDeployments: String,
  val browseEditRepoFilesBtn: String,
  val actionsRunsTitle: String,
  val actionsFailuresOnly: String,
  val actionsNoRuns: String,
  val viewBuildLogBtn: String,
  val downloadLogBtn: String,
  val downloadZipLogBtn: String,
  val saveLogAsBtn: String,
  val buildLogErrorsOnly: String,
  val buildLogSavedMsg: String,
  val vercelAuthTitle: String,
  val vercelTokenHint: String,
  val vercelTokenHelpBtn: String,
  val vercelTeamLabel: String,
  val vercelPersonalScope: String,
  val vercelProjectsTitle: String,
  val vercelSearchProjectsHint: String,
  val vercelCreateProjectBtn: String,
  val vercelTargetProjectLabel: String,
  val vercelProjectNameLabel: String,
  val vercelFrameworkLabel: String,
  val vercelBuildCommandLabel: String,
  val vercelOutputDirLabel: String,
  val vercelRootDirLabel: String,
  val vercelProductionTargetLabel: String,
  val deployToVercelBtn: String,
  val deployingToVercelStatus: String,
  val vercelOpenPreviewBtn: String,
  val vercelDeploymentsTitle: String,
  val vercelEnvVarsTitle: String,
  val vercelAddEnvVarBtn: String,
  val vercelEnvKeyLabel: String,
  val vercelEnvValueLabel: String,
  val projectFilesTitle: String,
  val openFileExplorerBtn: String,
  val loadFromGitHubRepoLabel: String,
  val searchProjectFilesHint: String,
  val allProjectFilesMode: String,
  val flatListToggle: String,
  val projectFilesEmptyHint: String,
  val editorNewFileBtn: String,
  val newFilePathLabel: String,
  val newFileContentLabel: String,
  val editorOpenBtn: String,
  val editorSaveBtn: String,
  val editorRevertBtn: String,
  val editorDeleteFileBtn: String,
  val editorUnsavedBadge: String,
  val editorBinaryWarning: String,
  val pushToGitHubBtn: String,
  val pushOnlyModifiedLabel: String,
)

data class AppStrings(
  val isVi: Boolean,
  val appName: String,
  val navDashboard: String,
  val navUpload: String,
  val navUpdate: String,
  val navRepos: String,
  val navHistory: String,
  val navSettings: String,
  val toggleThemeTooltip: String,
  // Dashboard
  val orbitalUplinkReady: String,
  val connectedStatus: String,
  val disconnectedStatus: String,
  val connectGithubPrompt: String,
  val connectNow: String,
  val totalUploads: String,
  val totalDataSent: String,
  val gitLfsStatus: String,
  val lfsReadyLabel: String,
  val activeMission: String,
  val noActiveMission: String,
  val quickActions: String,
  val actionUploadProject: String,
  val actionUpdateSync: String,
  val actionUploadZip: String,
  val actionSelectFolder: String,
  val actionSelectFiles: String,
  val actionRepoManager: String,
  val actionUploadHistory: String,
  val actionSettings: String,
  val recentRepositories: String,
  val recentUploads: String,
  val systemTelemetry: String,
  val noRecentRepos: String,
  val noRecentUploads: String,
  // GitHub Auth & Repo Manager
  val githubAuthTitle: String,
  val githubOAuthBrowserBtn: String,
  val githubOAuthWaiting: String,
  val githubOAuthConfigTitle: String,
  val githubOAuthClientIdLabel: String,
  val githubOAuthClientIdHint: String,
  val githubOAuthClientIdMissingMsg: String,
  val githubOAuthRedirectUriLabel: String,
  val githubOAuthCreateAppBtn: String,
  val githubOAuthSaveClientIdBtn: String,
  val githubPatFallbackToggle: String,
  val patClassicOrFine: String,
  val tokenHint: String,
  val tokenSecurityNote: String,
  val validateAndConnect: String,
  val updateToken: String,
  val disconnectGithub: String,
  val deleteCredentials: String,
  val tokenScopesLabel: String,
  val writePermissionOk: String,
  val writePermissionMissing: String,
  val searchReposHint: String,
  val createRepo: String,
  val createBranch: String,
  val repoNameLabel: String,
  val repoDescLabel: String,
  val privateRepoLabel: String,
  val branchNameLabel: String,
  val selectBranch: String,
  val viewOnGithub: String,
  val viewCommits: String,
  val recentCommitsTitle: String,
  val refresh: String,
  val cloneInspectRepo: String,
  // Upload Manager & File Manager
  val uploadWorkbench: String,
  val step1SelectSource: String,
  val filePickerSubtitle: String,
  val pickerCatSourceCode: String,
  val pickerCatArchives: String,
  val pickerCatApk: String,
  val pickerCatFolder: String,
  val pickerCatAny: String,
  val pickerDescSourceCode: String,
  val pickerDescArchives: String,
  val pickerDescApk: String,
  val pickerDescFolder: String,
  val pickerDescAny: String,
  val pickSourceCodeFiles: String,
  val pickApkFile: String,
  val step2ReviewFiles: String,
  val step3TargetAndPush: String,
  val pickSingleFile: String,
  val pickMultipleFiles: String,
  val pickProjectFolder: String,
  val pickZipArchive: String,
  val zipModeTitle: String,
  val zipModeRawTitle: String,
  val zipModeRawDesc: String,
  val zipModeExtractTitle: String,
  val zipModeExtractDesc: String,
  val stripZipRootLabel: String,
  val stripZipRootDescOn: String,
  val stripZipRootDescOff: String,
  val totalFilesLabel: String,
  val totalSizeLabel: String,
  val filterByExtension: String,
  val allExtensions: String,
  val excludedFoldersTitle: String,
  val addExclusionHint: String,
  val lfsAutoSummary: String,
  val lfsBadgeStandard: String,
  val lfsBadgeRecommended: String,
  val lfsBadgeRequired: String,
  val targetRepoLabel: String,
  val targetBranchLabel: String,
  val commitMessageLabel: String,
  val defaultCommitMsg: String,
  val checkRemoteSync: String,
  val startUpload: String,
  val pauseTask: String,
  val resumeTask: String,
  val retryTask: String,
  val cancelTask: String,
  val viewLogs: String,
  val viewErrorDetails: String,
  val conflictDetectedTitle: String,
  val conflictSyncAction: String,
  val conflictForceAction: String,
  val conflictCancelAction: String,
  // Advanced Update & Sync (Section XXIII)
  val updateSyncTitle: String,
  val updateSyncSubtitle: String,
  val updateStepTarget: String,
  val updateStepSource: String,
  val updateStepMode: String,
  val updateStepDiffPreview: String,
  val targetSubfolderPrefix: String,
  val targetSubfolderHint: String,
  val modeUpdateChangesTitle: String,
  val modeUpdateChangesDesc: String,
  val modeSyncProjectTitle: String,
  val modeSyncProjectDesc: String,
  val modeOverwriteProjectTitle: String,
  val modeOverwriteProjectDesc: String,
  val modeUpdateSelectedTitle: String,
  val modeUpdateSelectedDesc: String,
  val analyzeDiffBtn: String,
  val analyzingDiffStatus: String,
  val diffAddedLabel: String,
  val diffModifiedLabel: String,
  val diffDeletedLabel: String,
  val diffUnchangedLabel: String,
  val showUnchangedFiles: String,
  val confirmDeletionLabel: String,
  val confirmOverwriteScopeLabel: String,
  val executeUpdateBtn: String,
  val noChangesToCommit: String,
  val rollbackBtn: String,
  val rollbackDialogTitle: String,
  val rollbackWarningMsg: String,
  val rollbackConfirmBtn: String,
  val rollbackSuccessMsg: String,
  // History
  val searchHistoryHint: String,
  val filterAll: String,
  val filterCompleted: String,
  val filterFailed: String,
  val filterRunning: String,
  val clearLocalHistory: String,
  val clearHistoryConfirmMsg: String,
  val openCommit: String,
  // Settings & App Update
  val settingsAppearance: String,
  val darkModeLabel: String,
  val lightModeLabel: String,
  val languageLabel: String,
  val languageSystemLabel: String,
  val languageSystemDesc: String,
  val settingsGitLfs: String,
  val lfsThresholdLabel: String,
  val defaultRepoBranch: String,
  val uploadConcurrencyLabel: String,
  val maxZipExtractLabel: String,
  val clearCacheBtn: String,
  val cacheClearedMsg: String,
  val appUpdateSectionTitle: String,
  val currentVersionLabel: String,
  val repoLinkLabel: String,
  val openRepoBtn: String,
  val openReleasesBtn: String,
  val openActionsBtn: String,
  val copyLinkBtn: String,
  val linkCopiedMsg: String,
  val checkUpdateBtn: String,
  val checkingUpdateStatus: String,
  val upToDateMsg: String,
  val noReleasePublishedMsg: String,
  val updateAvailableTitle: String,
  val downloadAndInstallApkBtn: String,
  val installDownloadedApkBtn: String,
  val downloadingApkStatus: String,
  val grantInstallPermissionMsg: String,
  val overwriteInstallNote: String,
  val aboutAppTitle: String,
  val aboutAppDesc: String,
  val cancel: String,
  val confirm: String,
  val close: String,
  val ext: PlatformExtensionStrings,
) {
  val navFiles: String get() = ext.navFiles
  val platformGitHub: String get() = ext.platformGitHub
  val platformVercel: String get() = ext.platformVercel
  val platformSwitchHint: String get() = ext.platformSwitchHint
  val connectVercelPrompt: String get() = ext.connectVercelPrompt
  val actionDeployVercel: String get() = ext.actionDeployVercel
  val actionBrowseEditFiles: String get() = ext.actionBrowseEditFiles
  val actionVercelHub: String get() = ext.actionVercelHub
  val recentDeployments: String get() = ext.recentDeployments
  val noRecentDeployments: String get() = ext.noRecentDeployments
  val browseEditRepoFilesBtn: String get() = ext.browseEditRepoFilesBtn
  val actionsRunsTitle: String get() = ext.actionsRunsTitle
  val actionsFailuresOnly: String get() = ext.actionsFailuresOnly
  val actionsNoRuns: String get() = ext.actionsNoRuns
  val viewBuildLogBtn: String get() = ext.viewBuildLogBtn
  val downloadLogBtn: String get() = ext.downloadLogBtn
  val downloadZipLogBtn: String get() = ext.downloadZipLogBtn
  val saveLogAsBtn: String get() = ext.saveLogAsBtn
  val buildLogErrorsOnly: String get() = ext.buildLogErrorsOnly
  val buildLogSavedMsg: String get() = ext.buildLogSavedMsg
  val vercelAuthTitle: String get() = ext.vercelAuthTitle
  val vercelTokenHint: String get() = ext.vercelTokenHint
  val vercelTokenHelpBtn: String get() = ext.vercelTokenHelpBtn
  val vercelTeamLabel: String get() = ext.vercelTeamLabel
  val vercelPersonalScope: String get() = ext.vercelPersonalScope
  val vercelProjectsTitle: String get() = ext.vercelProjectsTitle
  val vercelSearchProjectsHint: String get() = ext.vercelSearchProjectsHint
  val vercelCreateProjectBtn: String get() = ext.vercelCreateProjectBtn
  val vercelTargetProjectLabel: String get() = ext.vercelTargetProjectLabel
  val vercelProjectNameLabel: String get() = ext.vercelProjectNameLabel
  val vercelFrameworkLabel: String get() = ext.vercelFrameworkLabel
  val vercelBuildCommandLabel: String get() = ext.vercelBuildCommandLabel
  val vercelOutputDirLabel: String get() = ext.vercelOutputDirLabel
  val vercelRootDirLabel: String get() = ext.vercelRootDirLabel
  val vercelProductionTargetLabel: String get() = ext.vercelProductionTargetLabel
  val deployToVercelBtn: String get() = ext.deployToVercelBtn
  val deployingToVercelStatus: String get() = ext.deployingToVercelStatus
  val vercelOpenPreviewBtn: String get() = ext.vercelOpenPreviewBtn
  val vercelDeploymentsTitle: String get() = ext.vercelDeploymentsTitle
  val vercelEnvVarsTitle: String get() = ext.vercelEnvVarsTitle
  val vercelAddEnvVarBtn: String get() = ext.vercelAddEnvVarBtn
  val vercelEnvKeyLabel: String get() = ext.vercelEnvKeyLabel
  val vercelEnvValueLabel: String get() = ext.vercelEnvValueLabel
  val projectFilesTitle: String get() = ext.projectFilesTitle
  val openFileExplorerBtn: String get() = ext.openFileExplorerBtn
  val loadFromGitHubRepoLabel: String get() = ext.loadFromGitHubRepoLabel
  val searchProjectFilesHint: String get() = ext.searchProjectFilesHint
  val allProjectFilesMode: String get() = ext.allProjectFilesMode
  val flatListToggle: String get() = ext.flatListToggle
  val projectFilesEmptyHint: String get() = ext.projectFilesEmptyHint
  val editorNewFileBtn: String get() = ext.editorNewFileBtn
  val newFilePathLabel: String get() = ext.newFilePathLabel
  val newFileContentLabel: String get() = ext.newFileContentLabel
  val editorOpenBtn: String get() = ext.editorOpenBtn
  val editorSaveBtn: String get() = ext.editorSaveBtn
  val editorRevertBtn: String get() = ext.editorRevertBtn
  val editorDeleteFileBtn: String get() = ext.editorDeleteFileBtn
  val editorUnsavedBadge: String get() = ext.editorUnsavedBadge
  val editorBinaryWarning: String get() = ext.editorBinaryWarning
  val pushToGitHubBtn: String get() = ext.pushToGitHubBtn
  val pushOnlyModifiedLabel: String get() = ext.pushOnlyModifiedLabel
}

val LocalStrings = staticCompositionLocalOf { ViStrings }
