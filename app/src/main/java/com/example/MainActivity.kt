package com.example

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.localization.LocalAppStrings
import com.example.ui.AgentAppContainer
import com.example.ui.AgentViewModel
import com.example.ui.components.ApprovalConfirmationDialog
import com.example.ui.screens.ActiveAgentSwitcherStrip
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.AgentsHubScreen
import com.example.ui.screens.AppAgentScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsCategory
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudyAgentScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VideoAgentScreen
import com.example.ui.screens.WorkspaceHubScreen
import com.example.ui.screens.WorkspaceSubTab
import com.example.ui.theme.AlabasterBgLight
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MyPersonalAgentTheme
import com.example.ui.theme.SlateBgDark
import com.example.ui.theme.ThemeMode

enum class AgentDestination {
    CHAT,
    AGENTS,
    AGENT,
    APP_AGENT,
    VIDEO_AGENT,
    STUDY_AGENT,
    WORKSPACE,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val startupSettings = AgentAppContainer.getInstance(applicationContext)
            .settingsRepo
            .readFastStartupSnapshot()
        val systemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialIsDark = when (startupSettings?.themeMode ?: ThemeMode.SYSTEM) {
            ThemeMode.SYSTEM -> systemNight
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        val initialBgColor = if (initialIsDark) SlateBgDark else AlabasterBgLight
        window.setBackgroundDrawable(ColorDrawable(initialBgColor.toArgb()))
        val initialBarStyle = if (initialIsDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle
        )
        super.onCreate(savedInstanceState)

        setContent {
            val viewModel: AgentViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()

            if (!isSettingsLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(initialBgColor)
                )
                return@setContent
            }

            MyPersonalAgentTheme(
                themeMode = settings.themeMode,
                language = settings.language,
                fontScale = settings.fontScale,
                animationsEnabled = settings.animationsEnabled
            ) {
                val isDarkTheme = LocalIsDarkTheme.current
                DisposableEffect(isDarkTheme) {
                    val windowBg = if (isDarkTheme) SlateBgDark else AlabasterBgLight
                    window.setBackgroundDrawable(ColorDrawable(windowBg.toArgb()))
                    val barStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                    onDispose {}
                }

                MyPersonalAgentApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MyPersonalAgentApp(viewModel: AgentViewModel) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentConversationId by viewModel.currentConversationId.collectAsStateWithLifecycle()
    val currentConversation by viewModel.currentConversation.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val connections by viewModel.connections.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val allSteps by viewModel.allSteps.collectAsStateWithLifecycle()
    val grantedFolders by viewModel.grantedFolders.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val usageLedger by viewModel.usageLedger.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val webSessionState by viewModel.webSessionState.collectAsStateWithLifecycle()
    val incompleteRecoveryTasks by viewModel.incompleteRecoveryTasks.collectAsStateWithLifecycle()
    val networkOnline by viewModel.networkOnline.collectAsStateWithLifecycle()
    val attachedImages by viewModel.attachedImages.collectAsStateWithLifecycle()
    val attachedFileHints by viewModel.attachedFileHints.collectAsStateWithLifecycle()
    val showArchivedChats by viewModel.showArchivedChats.collectAsStateWithLifecycle()
    val chatSearchQuery by viewModel.chatSearchQuery.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilityStatuses.collectAsStateWithLifecycle()
    val allPermissionsGranted by viewModel.allPermissionsGranted.collectAsStateWithLifecycle()
    val hasFullStorageAccess by viewModel.hasFullStorageAccess.collectAsStateWithLifecycle()
    val deviceRootFolders by viewModel.deviceRootFolders.collectAsStateWithLifecycle()
    val providerTestStatus by viewModel.providerTestStatus.collectAsStateWithLifecycle()
    val imageServices by viewModel.imageServices.collectAsStateWithLifecycle()
    val imageServiceTestStatus by viewModel.imageServiceTestStatus.collectAsStateWithLifecycle()
    val pollinationsActiveModel by viewModel.pollinationsActiveModel.collectAsStateWithLifecycle()
    val preferPollinationsDefault by viewModel.preferPollinationsFallback.collectAsStateWithLifecycle()
    val tokenError by viewModel.tokenValidationError.collectAsStateWithLifecycle()
    val audioStudioState by viewModel.audioStudioState.collectAsStateWithLifecycle()
    val webTestResults by viewModel.webTestResults.collectAsStateWithLifecycle()
    val toolInspectorOutput by viewModel.toolInspectorOutput.collectAsStateWithLifecycle()
    val terminalStudioState by viewModel.terminalStudioState.collectAsStateWithLifecycle()
    val codingProjects by viewModel.codingProjects.collectAsStateWithLifecycle()
    val codingProjectsRootPath by viewModel.codingProjectsRootPath.collectAsStateWithLifecycle()
    val selectedProjectTree by viewModel.selectedProjectTree.collectAsStateWithLifecycle()
    val exportedChatText by viewModel.exportedChatText.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityServiceConnected.collectAsStateWithLifecycle()
    val overlayMode by viewModel.overlayMode.collectAsStateWithLifecycle()
    val accessibilityConversations by viewModel.accessibilityConversations.collectAsStateWithLifecycle()
    val appAgentConversations by viewModel.appAgentConversations.collectAsStateWithLifecycle()
    val currentAppAgentConversation by viewModel.currentAppAgentConversation.collectAsStateWithLifecycle()
    val appAgentMessages by viewModel.appAgentMessages.collectAsStateWithLifecycle()
    val appAgentRecoveryTasks by viewModel.appAgentRecoveryTasks.collectAsStateWithLifecycle()
    val activeAppAgentProject by viewModel.activeAppAgentProject.collectAsStateWithLifecycle()
    val appProjects by viewModel.appProjects.collectAsStateWithLifecycle()
    val appAgentBuildState by viewModel.appAgentBuildState.collectAsStateWithLifecycle()
    val localIconCatalog by viewModel.localIconCatalog.collectAsStateWithLifecycle()
    val videoAgentConversations by viewModel.videoAgentConversations.collectAsStateWithLifecycle()
    val currentVideoAgentConversation by viewModel.currentVideoAgentConversation.collectAsStateWithLifecycle()
    val videoAgentMessages by viewModel.videoAgentMessages.collectAsStateWithLifecycle()
    val videoAgentRecoveryTasks by viewModel.videoAgentRecoveryTasks.collectAsStateWithLifecycle()
    val sttServices by viewModel.sttServices.collectAsStateWithLifecycle()
    val sttServiceTestStatus by viewModel.sttServiceTestStatus.collectAsStateWithLifecycle()
    val hasConfiguredSttService by viewModel.hasConfiguredSttService.collectAsStateWithLifecycle()
    val visionServices by viewModel.visionServices.collectAsStateWithLifecycle()
    val visionServiceTestStatus by viewModel.visionServiceTestStatus.collectAsStateWithLifecycle()
    val videoWorkspaceSummary by viewModel.videoWorkspaceSummary.collectAsStateWithLifecycle()
    val videoRenderState by viewModel.videoRenderState.collectAsStateWithLifecycle()
    val videoOfflineAssets by viewModel.videoOfflineAssets.collectAsStateWithLifecycle()
    val studyAgentConversations by viewModel.studyAgentConversations.collectAsStateWithLifecycle()
    val currentStudyAgentConversation by viewModel.currentStudyAgentConversation.collectAsStateWithLifecycle()
    val studyAgentMessages by viewModel.studyAgentMessages.collectAsStateWithLifecycle()
    val studyAssets by viewModel.studyAssets.collectAsStateWithLifecycle()
    val studyArtifacts by viewModel.studyArtifacts.collectAsStateWithLifecycle()
    val studyQuizzes by viewModel.studyQuizzes.collectAsStateWithLifecycle()
    val studyWorkspaceSummary by viewModel.studyWorkspaceSummary.collectAsStateWithLifecycle()
    val studyAgentRecoveryTasks by viewModel.studyAgentRecoveryTasks.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setUiInForeground(true)
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setUiInForeground(true)
                    viewModel.refreshCapabilities()
                }
                Lifecycle.Event.ON_STOP -> viewModel.setUiInForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(AgentDestination.CHAT) }
    var workspaceSubTab by rememberSaveable { mutableStateOf(WorkspaceSubTab.TOOLS) }
    var requestedSettingsCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var showAppBuilderComingSoon by remember { mutableStateOf(false) }
    var welcomeDismissedThisSession by rememberSaveable { mutableStateOf(false) }

    val openAgentDestination: (AgentDestination) -> Unit = { dest ->
        if (dest == AgentDestination.APP_AGENT && com.example.ui.components.APP_BUILDER_COMING_SOON) {
            showAppBuilderComingSoon = true
        } else {
            currentTab = dest
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val snackbarHost: @Composable () -> Unit = {
        SnackbarHost(hostState = snackbarHostState) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary
            )
        }
    }

    if (!settings.onboardingCompleted || !allPermissionsGranted) {
        val missingRuntime = remember(capabilities) {
            capabilities.filter { !it.isGranted }.flatMap { it.allRuntimePermissions }.distinct()
        }
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = snackbarHost
        ) { innerPadding ->
            OnboardingScreen(
                currentLanguage = settings.language,
                capabilities = capabilities,
                allPermissionsGranted = allPermissionsGranted,
                missingRuntimePermissions = missingRuntime,
                isPermissionGateOnly = settings.onboardingCompleted && !allPermissionsGranted,
                onSelectLanguage = viewModel::setLanguage,
                onBuildAllFilesAccessIntent = viewModel::buildAllFilesAccessIntent,
                onBuildAppSettingsIntent = viewModel::buildAppDetailsSettingsIntent,
                onPermissionResult = viewModel::refreshCapabilities,
                onContinue = viewModel::completeOnboarding,
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            )
        }
        return
    }

    if (currentTab != AgentDestination.CHAT) {
        BackHandler {
            currentTab = when (currentTab) {
                AgentDestination.AGENT,
                AgentDestination.APP_AGENT,
                AgentDestination.VIDEO_AGENT,
                AgentDestination.STUDY_AGENT -> AgentDestination.AGENTS
                else -> AgentDestination.CHAT
            }
        }
    }

    val isInAgentsBranch = currentTab in listOf(
        AgentDestination.AGENTS,
        AgentDestination.AGENT,
        AgentDestination.APP_AGENT,
        AgentDestination.VIDEO_AGENT,
        AgentDestination.STUDY_AGENT
    )

    val navItems: List<Triple<AgentDestination, String, ImageVector>> = listOf(
        Triple(AgentDestination.CHAT, strings.navChat, Icons.AutoMirrored.Filled.Chat),
        Triple(AgentDestination.AGENTS, strings.navAgents, Icons.Default.AutoAwesome),
        Triple(AgentDestination.WORKSPACE, strings.navWorkspace, Icons.Default.DashboardCustomize),
        Triple(AgentDestination.SETTINGS, strings.navSettings, Icons.Default.Settings)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = snackbarHost,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { (dest, label, icon) ->
                            val isSelected = if (dest == AgentDestination.AGENTS) {
                                isInAgentsBranch
                            } else {
                                currentTab == dest
                            }
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { currentTab = dest },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        navItems.forEach { (dest, label, icon) ->
                            val isSelected = if (dest == AgentDestination.AGENTS) {
                                isInAgentsBranch
                            } else {
                                currentTab == dest
                            }
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { currentTab = dest },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                when (currentTab) {
                    AgentDestination.CHAT -> ChatScreen(
                        conversations = conversations,
                        currentConversation = currentConversation,
                        messages = messages,
                        connections = connections,
                        activity = activity,
                        incompleteRecoveryTasks = incompleteRecoveryTasks,
                        attachedImages = attachedImages,
                        attachedFileHints = attachedFileHints,
                        showArchivedChats = showArchivedChats,
                        chatSearchQuery = chatSearchQuery,
                        animationsEnabled = settings.animationsEnabled,
                        exportedChatText = exportedChatText,
                        onSelectConversation = viewModel::selectConversation,
                        onCreateNewConversation = { viewModel.createNewConversation() },
                        onRenameConversation = viewModel::renameConversation,
                        onArchiveConversation = viewModel::archiveConversation,
                        onDeleteConversation = viewModel::deleteConversation,
                        onExportConversation = viewModel::exportConversation,
                        onClearExportedChat = viewModel::clearExportedChat,
                        onSetShowArchivedChats = viewModel::setShowArchivedChats,
                        onSetChatSearchQuery = viewModel::setChatSearchQuery,
                        onSelectProviderModel = viewModel::setConversationProviderAndModel,
                        onAttachImageUri = viewModel::attachPickedImageUri,
                        onRemoveAttachedImage = viewModel::removeAttachedImage,
                        onAttachFileUri = viewModel::attachFileUri,
                        onRemoveAttachedFileHint = viewModel::removeAttachedFileHint,
                        hasFullStorageAccess = hasFullStorageAccess,
                        onBuildAllFilesAccessIntent = viewModel::buildAllFilesAccessIntent,
                        onRefreshCapabilities = viewModel::refreshCapabilities,
                        onSendMessage = viewModel::sendMessage,
                        onStopGeneration = viewModel::stopGeneration,
                        onRetryFailedMessage = viewModel::retryFailedMessage,
                        onNavigateToSettings = { currentTab = AgentDestination.SETTINGS },
                        onNavigateToAgentScreen = { currentTab = AgentDestination.AGENT },
                        appAgentConversationIds = remember(appAgentConversations) {
                            appAgentConversations.map { it.id }.toSet()
                        },
                        onNavigateToAppAgentScreen = { openAgentDestination(AgentDestination.APP_AGENT) },
                        onResumeRecoveryTask = viewModel::resumeOrRetryTask,
                        onDismissRecoveryBanner = viewModel::dismissRecoveryBanner,
                        networkOnline = networkOnline,
                        autoResumeOnNetwork = settings.autoResumeOnNetwork,
                        onNotifyMissingApiKey = viewModel::notifyMissingApiKey,
                        onSwitchModelAndResume = viewModel::resumeConversationWithProviderModel,
                        onSaveProvider = viewModel::saveProviderConnection,
                        onShowSnackbar = viewModel::showSnackbarMessage,
                        modifier = Modifier.weight(1f)
                    )
                    AgentDestination.AGENTS -> AgentsHubScreen(
                        isAccessibilityEnabled = isAccessibilityEnabled,
                        isAccessibilityConnected = isAccessibilityConnected,
                        overlayMode = overlayMode,
                        activeAppProject = activeAppAgentProject,
                        isAppBuilding = appAgentBuildState.isBuilding,
                        hasConfiguredSttService = hasConfiguredSttService,
                        videoWorkspaceSummary = videoWorkspaceSummary,
                        studyWorkspaceSummary = studyWorkspaceSummary,
                        onOpenAgent = openAgentDestination,
                        modifier = Modifier.weight(1f)
                    )
                    AgentDestination.AGENT -> Column(modifier = Modifier.weight(1f)) {
                        ActiveAgentSwitcherStrip(
                            currentDestination = currentTab,
                            onSelectDestination = openAgentDestination,
                            onBackToHub = { currentTab = AgentDestination.AGENTS }
                        )
                        AgentScreen(
                            isAccessibilityEnabled = isAccessibilityEnabled,
                            isAccessibilityConnected = isAccessibilityConnected,
                            overlayMode = overlayMode,
                            accessibilityChatsCount = accessibilityConversations.size,
                            animationsEnabled = settings.animationsEnabled,
                            onBuildAccessibilitySettingsIntent = viewModel::buildAccessibilitySettingsIntent,
                            onBuildAppSettingsIntent = viewModel::buildAppDetailsSettingsIntent,
                            onRefreshCapabilities = viewModel::refreshCapabilities,
                            onStartPreparing = viewModel::startAgentOverlayPreparing,
                            onFinishPreparing = viewModel::finishPreparingAndActivateOverlay,
                            onCancelPreparing = viewModel::cancelPreparingOverlay,
                            onStopOverlay = viewModel::stopAgentOverlay,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AgentDestination.APP_AGENT -> Column(modifier = Modifier.weight(1f)) {
                        ActiveAgentSwitcherStrip(
                            currentDestination = currentTab,
                            onSelectDestination = openAgentDestination,
                            onBackToHub = { currentTab = AgentDestination.AGENTS }
                        )
                        AppAgentScreen(
                            settings = settings,
                            conversations = appAgentConversations,
                            currentConversation = currentAppAgentConversation,
                            messages = appAgentMessages,
                            connections = connections,
                            activity = activity,
                            recoveryTasks = appAgentRecoveryTasks,
                            activeProject = activeAppAgentProject,
                            appProjects = appProjects,
                            buildState = appAgentBuildState,
                            onSelectConversation = viewModel::selectAppAgentConversation,
                            onCreateNewConversation = viewModel::createNewAppAgentConversation,
                            onDeleteConversation = viewModel::deleteAppAgentConversation,
                            onSelectProviderModel = viewModel::setAppAgentConversationProviderAndModel,
                            onSendMessage = viewModel::sendAppAgentMessage,
                            onStopGeneration = viewModel::stopGeneration,
                            onRetryFailedMessage = viewModel::retryFailedAppAgentMessage,
                            onResumeRecoveryTask = viewModel::resumeOrRetryTask,
                            onDismissRecoveryBanner = viewModel::dismissRecoveryBanner,
                            onSwitchModelAndResume = viewModel::resumeAppAgentWithProviderModel,
                            onSaveProvider = viewModel::saveProviderConnection,
                            onRefreshProjects = viewModel::refreshAppProjects,
                            onOpenOrCreateProject = viewModel::openOrCreateAppAgentProject,
                            onUpdateProjectConfig = viewModel::updateAppAgentConfig,
                            onTriggerBuild = viewModel::triggerAppAgentBuild,
                            onCancelBuild = viewModel::cancelAppAgentBuild,
                            onInstallApk = viewModel::installAppAgentApk,
                            onOpenInstalledApp = viewModel::launchAppAgentInstalledApp,
                            onAcknowledgeTokenNotice = viewModel::acknowledgeAppAgentTokenNotice,
                            onNavigateToAppAgentSettings = {
                                requestedSettingsCategory = SettingsCategory.APP_AGENT
                                currentTab = AgentDestination.SETTINGS
                            },
                            onShowSnackbar = viewModel::showSnackbarMessage,
                            localIconCatalog = localIconCatalog,
                            onBrowseLocalIcons = viewModel::browseAppAgentLocalIcons,
                            onAddLocalIcon = viewModel::addAppAgentLocalIcon,
                            onManageRepository = viewModel::manageAppAgentRepositories,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AgentDestination.VIDEO_AGENT -> Column(modifier = Modifier.weight(1f)) {
                        ActiveAgentSwitcherStrip(
                            currentDestination = currentTab,
                            onSelectDestination = openAgentDestination,
                            onBackToHub = { currentTab = AgentDestination.AGENTS }
                        )
                        VideoAgentScreen(
                            settings = settings,
                            conversations = videoAgentConversations,
                            currentConversation = currentVideoAgentConversation,
                            messages = videoAgentMessages,
                            connections = connections,
                            activity = activity,
                            recoveryTasks = videoAgentRecoveryTasks,
                            hasConfiguredSttService = hasConfiguredSttService,
                            workspaceSummary = videoWorkspaceSummary,
                            renderState = videoRenderState,
                            offlineAssets = videoOfflineAssets,
                            onSelectConversation = viewModel::selectVideoAgentConversation,
                            onCreateNewConversation = viewModel::createNewVideoAgentConversation,
                            onDeleteConversation = viewModel::deleteVideoAgentConversation,
                            onSelectProviderModel = viewModel::setVideoAgentConversationProviderAndModel,
                            onSendMessage = viewModel::sendVideoAgentMessage,
                            onStopGeneration = viewModel::stopGeneration,
                            onRetryFailedMessage = viewModel::retryFailedVideoAgentMessage,
                            onResumeRecoveryTask = viewModel::resumeOrRetryTask,
                            onDismissRecoveryBanner = viewModel::dismissRecoveryBanner,
                            onSwitchModelAndResume = viewModel::resumeVideoAgentWithProviderModel,
                            onSaveProvider = viewModel::saveProviderConnection,
                            onImportVideoUri = viewModel::importVideoToActiveSession,
                            onImportAudioAssetUri = { uri -> viewModel.importAudioAsset(uri) },
                            onDeleteOfflineAsset = viewModel::deleteOfflineVideoAsset,
                            onRenderMp4 = viewModel::renderCurrentTimelineToMp4,
                            onSaveRenderedToGallery = viewModel::saveRenderedVideoToGallery,
                            onBuildShareIntent = viewModel::buildRenderedVideoShareIntent,
                            onAcknowledgeTokenNotice = viewModel::acknowledgeVideoAgentTokenNotice,
                            onNavigateToSttSettings = {
                                requestedSettingsCategory = SettingsCategory.AI_PROVIDERS
                                currentTab = AgentDestination.SETTINGS
                            },
                            onNavigateToVideoAgentSettings = {
                                requestedSettingsCategory = SettingsCategory.VIDEO_AGENT
                                currentTab = AgentDestination.SETTINGS
                            },
                            onShowSnackbar = viewModel::showSnackbarMessage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AgentDestination.STUDY_AGENT -> Column(modifier = Modifier.weight(1f)) {
                        ActiveAgentSwitcherStrip(
                            currentDestination = currentTab,
                            onSelectDestination = openAgentDestination,
                            onBackToHub = { currentTab = AgentDestination.AGENTS }
                        )
                        StudyAgentScreen(
                            conversations = studyAgentConversations,
                            activeConversation = currentStudyAgentConversation,
                            messages = studyAgentMessages,
                            assets = studyAssets,
                            artifacts = studyArtifacts,
                            quizzes = studyQuizzes,
                            workspaceSummary = studyWorkspaceSummary,
                            connections = connections,
                            activity = activity,
                            isBusy = activity.isActive,
                            settings = settings,
                            recoveryTasks = studyAgentRecoveryTasks,
                            onBack = { currentTab = AgentDestination.AGENTS },
                            onOpenSettings = {
                                requestedSettingsCategory = SettingsCategory.STUDY_AGENT
                                currentTab = AgentDestination.SETTINGS
                            },
                            onSelectConversation = viewModel::selectStudyAgentConversation,
                            onNewConversation = viewModel::createNewStudyAgentConversation,
                            onDeleteConversation = viewModel::deleteStudyAgentConversation,
                            onChangeProviderModel = viewModel::setStudyAgentConversationProviderAndModel,
                            onSendMessage = viewModel::sendStudyAgentMessage,
                            onRetryError = viewModel::retryFailedStudyAgentMessage,
                            onResumeWithProviderModel = viewModel::resumeStudyAgentWithProviderModel,
                            onStopGeneration = viewModel::stopGeneration,
                            onUploadAssetUri = viewModel::importStudyAssetUri,
                            onDeleteAsset = viewModel::deleteStudyAsset,
                            onSubmitQuizScore = viewModel::submitStudyQuizScore,
                            onSaveArtifact = viewModel::saveStudyArtifactToDevice,
                            onBuildShareIntent = viewModel::buildStudyShareIntent,
                            onShowSnackbar = viewModel::showSnackbarMessage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AgentDestination.WORKSPACE -> WorkspaceHubScreen(
                        selectedSubTab = workspaceSubTab,
                        onSelectSubTab = { workspaceSubTab = it },
                        incompleteTasksCount = incompleteRecoveryTasks.size,
                        toolsContent = {
                            ToolsScreen(
                                tools = viewModel.getAllToolManifests(),
                                disabledToolIds = settings.disabledToolIds,
                                hasFullStorageAccess = hasFullStorageAccess,
                                deviceRootFolders = deviceRootFolders,
                                grantedFolders = grantedFolders,
                                codingProjects = codingProjects,
                                codingProjectsRootPath = codingProjectsRootPath,
                                selectedProjectTree = selectedProjectTree,
                                webSessionState = webSessionState,
                                webTestResults = webTestResults,
                                toolInspectorOutput = toolInspectorOutput,
                                audioStudioState = audioStudioState,
                                terminalStudioState = terminalStudioState,
                                onBuildAllFilesAccessIntent = viewModel::buildAllFilesAccessIntent,
                                onRefreshCapabilities = viewModel::refreshCapabilities,
                                onRefreshCodingProjects = viewModel::refreshCodingProjects,
                                onInspectProjectTree = viewModel::inspectCodingProjectTree,
                                onDismissProjectTree = viewModel::clearSelectedProjectTree,
                                onExportProjectZip = viewModel::exportCodingProjectZip,
                                onRemoveSafFolder = viewModel::removeGrantedFolder,
                                onRunToolManually = viewModel::runToolManually,
                                onRunWebSearchTest = viewModel::runWebSearchCheck,
                                onGenerateSpeech = viewModel::generateSpeech,
                                onPlayAudio = viewModel::playLastGeneratedAudio,
                                onStopAudio = viewModel::stopGeneratedAudio,
                                onRunTerminalCommand = viewModel::runTerminalConsoleCommand,
                                onClearTerminalConsole = viewModel::clearTerminalConsole,
                                onResetTerminalSession = viewModel::resetTerminalSession,
                                onRequestTerminalSuggestions = viewModel::updateTerminalSuggestions,
                                onSaveTerminalLog = viewModel::saveTerminalTranscript,
                                modifier = Modifier.fillMaxSize()
                            )
                        },
                        tasksContent = {
                            TasksScreen(
                                tasks = tasks,
                                allSteps = allSteps,
                                auditLogs = auditLogs,
                                incompleteRecoveryTasks = incompleteRecoveryTasks,
                                onPauseTask = viewModel::pauseTask,
                                onResumeRetryTask = viewModel::resumeOrRetryTask,
                                onCancelTask = viewModel::cancelTask,
                                onDismissRecovery = viewModel::dismissRecoveryBanner,
                                modifier = Modifier.fillMaxSize()
                            )
                        },
                        memoryContent = {
                            MemoryScreen(
                                memories = memories,
                                currentConversationId = currentConversationId,
                                conversations = conversations,
                                onAddMemory = viewModel::addManualMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onClearTier = viewModel::clearMemoryTier,
                                modifier = Modifier.fillMaxSize()
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AgentDestination.SETTINGS -> SettingsScreen(
                        settings = settings,
                        connections = connections,
                        providerTestStatus = providerTestStatus,
                        imageServices = imageServices,
                        imageServiceTestStatus = imageServiceTestStatus,
                        pollinationsActiveModel = pollinationsActiveModel,
                        preferPollinationsDefault = preferPollinationsDefault,
                        tokenValidationError = tokenError,
                        usageLedger = usageLedger,
                        capabilities = capabilities,
                        allTools = viewModel.getAllToolManifests(),
                        onSetLanguage = viewModel::setLanguage,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetFontScale = viewModel::setFontScale,
                        onSetAnimations = viewModel::setAnimationsEnabled,
                        onSaveProvider = viewModel::saveProviderConnection,
                        onSetDefaultProvider = viewModel::setDefaultProvider,
                        onDeleteProvider = viewModel::deleteProvider,
                        onTestProvider = viewModel::testProviderConnection,
                        onRefreshProviderModels = viewModel::refreshProviderModels,
                        onSaveImageService = viewModel::saveImageService,
                        onSetDefaultImageService = viewModel::setDefaultImageService,
                        onDeleteImageService = viewModel::deleteImageService,
                        onTestImageService = viewModel::testImageService,
                        onRefreshImageServiceModels = viewModel::refreshImageServiceModels,
                        onSaveTokenLimits = viewModel::saveTokenLimits,
                        onClearTokenError = viewModel::clearTokenValidationError,
                        onSetAutoSummarize = viewModel::setAutoSummarize,
                        onClearUsageLedger = viewModel::clearUsageLedger,
                        onSetApprovalMode = viewModel::setApprovalMode,
                        onSetAgentLimits = viewModel::setAgentLimits,
                        onSetLongTermMemory = viewModel::setLongTermMemoryEnabled,
                        onSetToolEnabled = viewModel::setToolEnabled,
                        onSetToolTrusted = viewModel::setToolTrusted,
                        onSetGoogleSearchGrounding = viewModel::setGoogleSearchGroundingEnabled,
                        onSetWebResearchSettings = viewModel::setWebResearchSettings,
                        onClearResearchCache = viewModel::clearResearchCache,
                        onSetNotificationSettings = viewModel::setNotificationSettings,
                        onBuildAllFilesAccessIntent = viewModel::buildAllFilesAccessIntent,
                        onRefreshCapabilities = viewModel::refreshCapabilities,
                        onSetRecoveryPreferences = viewModel::setRecoveryPreferences,
                        onSetAppAgentLimits = viewModel::setAppAgentLimits,
                        onSetAppAgentTokenLimits = viewModel::setAppAgentTokenLimits,
                        onSetAppAgentBuildDefaults = viewModel::setAppAgentBuildDefaults,
                        onSetAppAgentToggles = viewModel::setAppAgentToggles,
                        onSetAppAgentIconGenConfig = viewModel::setAppAgentIconGenConfig,
                        sttServices = sttServices,
                        sttServiceTestStatus = sttServiceTestStatus,
                        hasConfiguredSttService = hasConfiguredSttService,
                        onSaveSttService = viewModel::saveSttService,
                        onSetDefaultSttService = viewModel::setDefaultSttService,
                        onDeleteSttService = viewModel::deleteSttService,
                        onTestSttService = viewModel::testSttService,
                        onRefreshSttServiceModels = viewModel::refreshSttServiceModels,
                        visionServices = visionServices,
                        visionServiceTestStatus = visionServiceTestStatus,
                        onSaveVisionService = viewModel::saveVisionService,
                        onSetDefaultVisionService = viewModel::setDefaultVisionService,
                        onDeleteVisionService = viewModel::deleteVisionService,
                        onTestVisionService = viewModel::testVisionService,
                        onSetVideoAgentLimits = viewModel::setVideoAgentLimits,
                        onSetVideoAgentTokenLimits = viewModel::setVideoAgentTokenLimits,
                        onSetVideoAgentDefaults = viewModel::setVideoAgentDefaults,
                        onSetVideoAgentToolsConfig = viewModel::setVideoAgentToolsConfig,
                        onResetVideoAgentTokenNotice = viewModel::resetVideoAgentTokenNotice,
                        isAccessibilityEnabled = isAccessibilityEnabled,
                        isAccessibilityConnected = isAccessibilityConnected,
                        overlayMode = overlayMode,
                        onBuildAccessibilitySettingsIntent = viewModel::buildAccessibilitySettingsIntent,
                        onBuildAppDetailsSettingsIntent = viewModel::buildAppDetailsSettingsIntent,
                        onSetScreenAgentLimits = viewModel::setScreenAgentLimits,
                        onSetScreenAgentTokenLimits = viewModel::setScreenAgentTokenLimits,
                        onSetScreenAgentBehavior = viewModel::setScreenAgentBehavior,
                        onSetStudyAgentLimits = viewModel::setStudyAgentLimits,
                        onSetStudyAgentTokenLimits = viewModel::setStudyAgentTokenLimits,
                        onSetStudyAgentDefaults = viewModel::setStudyAgentDefaults,
                        onShowSnackbar = viewModel::showSnackbarMessage,
                        requestedCategory = requestedSettingsCategory,
                        onConsumeRequestedCategory = { requestedSettingsCategory = null },
                        onAppAgentComingSoonClick = { showAppBuilderComingSoon = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    activity.pendingApproval?.let { req ->
        ApprovalConfirmationDialog(
            request = req,
            onApprove = { viewModel.resolveApproval(true) },
            onDecline = { viewModel.resolveApproval(false) }
        )
    }

    if (showAppBuilderComingSoon) {
        com.example.ui.components.AppBuilderComingSoonBottomSheet(
            animationsEnabled = settings.animationsEnabled,
            onDismiss = { showAppBuilderComingSoon = false }
        )
    }

    val shouldShowWelcome = settings.onboardingCompleted &&
        allPermissionsGranted &&
        !settings.welcomeShowcaseSeen &&
        !welcomeDismissedThisSession &&
        !showAppBuilderComingSoon
    if (shouldShowWelcome) {
        com.example.ui.components.WelcomeShowcaseBottomSheet(
            animationsEnabled = settings.animationsEnabled,
            onFinish = {
                welcomeDismissedThisSession = true
                viewModel.markWelcomeShowcaseSeen()
            }
        )
    }
}
