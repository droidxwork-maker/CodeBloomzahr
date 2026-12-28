package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AgentAccessibilityController
import com.example.accessibility.AgentOverlayMode
import com.example.ai.models.AgentErrorMapper
import com.example.ai.models.CapabilityRegistry
import com.example.ai.models.ProviderType
import com.example.ai.models.TokenPolicyEngine
import com.example.ai.models.TokenValidationResult
import com.example.ai.providers.AudioGenerationResult
import com.example.ai.providers.ImageServiceType
import com.example.ai.providers.ProviderRepository
import com.example.ai.providers.SttServiceType
import com.example.ai.providers.VisionServiceType
import com.example.appagent.AppAgentProjectManager
import com.example.appagent.BuildForegroundState
import com.example.appagent.icons.LocalIconBrowsePage
import com.example.appagent.model.AppProjectSummary
import com.example.appagent.model.BuildPhase
import com.example.appagent.model.BuildVariant
import com.example.appagent.model.JavaVersion
import com.example.appagent.toolchain.InstallOutcome
import com.example.localization.LocalizationRegistry
import com.example.data.db.AuditLogEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.GrantedFolderEntity
import com.example.data.db.ImageServiceEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderConnectionEntity
import com.example.data.db.SttServiceEntity
import com.example.data.db.VisionServiceEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskStepEntity
import com.example.data.db.UsageLedgerEntity
import com.example.file.CodingProjectSummary
import com.example.file.FileReference
import com.example.localization.AppLanguage
import com.example.permission.CapabilityPermissionStatus
import com.example.planning.AgentActivityUiState
import com.example.research.ResearchStatus
import com.example.research.SearchResultItem
import com.example.research.WebViewSessionState
import com.example.settings.AgentSettingsState
import com.example.settings.ApprovalMode
import com.example.studyagent.StudyAgentWorkspaceSummary
import com.example.studyagent.StudyAssetItem
import com.example.studyagent.StudyOutputArtifact
import com.example.studyagent.StudyQuiz
import com.example.tool.engine.ToolManifest
import com.example.ui.theme.FontScalePreset
import com.example.ui.theme.ThemeMode
import com.example.videoagent.OfflineVideoAsset
import com.example.videoagent.VideoRenderState
import com.example.videoagent.VideoWorkspaceSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class AttachedImageItem(
    val id: String,
    val label: String,
    val bytes: ByteArray
)

data class AudioStudioUiState(
    val isGeneratingTts: Boolean = false,
    val isPlaying: Boolean = false,
    val lastAudioPath: String? = null,
    val lastModelUsed: String? = null,
    val statusNote: String? = null
)

data class TerminalConsoleEntry(
    val id: String,
    val command: String,
    val cwdBefore: String,
    val cwdAfter: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long
)

data class TerminalStudioUiState(
    val cwd: String = "~",
    val isRunning: Boolean = false,
    val entries: List<TerminalConsoleEntry> = emptyList(),
    val history: List<String> = emptyList(),
    val suggestions: List<String> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModel(application: Application) : AndroidViewModel(application) {
    private val container = AgentAppContainer.getInstance(application)

    private val initialCachedSettings = container.settingsRepo.readFastStartupSnapshot()
    private val _isSettingsLoaded = MutableStateFlow(initialCachedSettings != null)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val settings: StateFlow<AgentSettingsState> = container.settingsRepo.settingsFlow
        .onEach { loaded ->
            container.settingsRepo.syncFastStartupSnapshot(loaded)
            _isSettingsLoaded.value = true
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialCachedSettings ?: AgentSettingsState())

    private val _showArchivedChats = MutableStateFlow(false)
    val showArchivedChats: StateFlow<Boolean> = _showArchivedChats.asStateFlow()

    private val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    private val allConversationsUnarchived: StateFlow<List<ConversationEntity>> = container.database.conversationDao()
        .observeConversations(false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = combine(
        _showArchivedChats.flatMapLatest { includeArch ->
            container.database.conversationDao().observeConversations(includeArch)
        },
        _chatSearchQuery
    ) { list, query ->
        val standardAndAcc = list.filter { !it.isAppAgentSession && !it.isVideoAgentSession && !it.isStudyAgentSession }
        if (query.isBlank()) standardAndAcc
        else standardAndAcc.filter { it.title.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val accessibilityConversations: StateFlow<List<ConversationEntity>> = allConversationsUnarchived
        .map { list -> list.filter { it.isAccessibilitySession } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentAccessibilityConversationId: StateFlow<String?> = container.currentAccessibilityConversationId

    val appAgentConversations: StateFlow<List<ConversationEntity>> = allConversationsUnarchived
        .map { list -> list.filter { it.isAppAgentSession } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentAppAgentConversationId: StateFlow<String?> = container.currentAppAgentConversationId

    val currentAppAgentConversation: StateFlow<ConversationEntity?> = combine(
        appAgentConversations,
        currentAppAgentConversationId
    ) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val appAgentMessages: StateFlow<List<MessageEntity>> = currentAppAgentConversation.flatMapLatest { conv ->
        if (conv == null) flowOf(emptyList())
        else container.database.conversationDao().observeMessages(conv.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val videoAgentConversations: StateFlow<List<ConversationEntity>> = allConversationsUnarchived
        .map { list -> list.filter { it.isVideoAgentSession } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentVideoAgentConversationId: StateFlow<String?> = container.currentVideoAgentConversationId

    val currentVideoAgentConversation: StateFlow<ConversationEntity?> = combine(
        videoAgentConversations,
        currentVideoAgentConversationId
    ) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val videoAgentMessages: StateFlow<List<MessageEntity>> = currentVideoAgentConversation.flatMapLatest { conv ->
        if (conv == null) flowOf(emptyList())
        else container.database.conversationDao().observeMessages(conv.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyAgentConversations: StateFlow<List<ConversationEntity>> = allConversationsUnarchived
        .map { list -> list.filter { it.isStudyAgentSession } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentStudyAgentConversationId: StateFlow<String?> = container.currentStudyAgentConversationId

    val currentStudyAgentConversation: StateFlow<ConversationEntity?> = combine(
        studyAgentConversations,
        currentStudyAgentConversationId
    ) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val studyAgentMessages: StateFlow<List<MessageEntity>> = currentStudyAgentConversation.flatMapLatest { conv ->
        if (conv == null) flowOf(emptyList())
        else container.database.conversationDao().observeMessages(conv.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyAssets: StateFlow<List<StudyAssetItem>> = combine(
        currentStudyAgentConversation,
        container.studyAssetRepository.assetsByConv
    ) { conv, map ->
        conv?.id?.let { map[it].orEmpty() }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyArtifacts: StateFlow<List<StudyOutputArtifact>> = combine(
        currentStudyAgentConversation,
        container.studyAssetRepository.artifactsByConv
    ) { conv, map ->
        conv?.id?.let { map[it].orEmpty() }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyQuizzes: StateFlow<List<StudyQuiz>> = combine(
        currentStudyAgentConversation,
        container.studyAssetRepository.quizzesByConv
    ) { conv, map ->
        conv?.id?.let { map[it].orEmpty() }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyWorkspaceSummary: StateFlow<StudyAgentWorkspaceSummary> = combine(
        studyAssets,
        studyArtifacts,
        studyQuizzes
    ) { a, o, q ->
        StudyAgentWorkspaceSummary(assetCount = a.size, outputCount = o.size, quizCount = q.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudyAgentWorkspaceSummary())

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    val currentConversation: StateFlow<ConversationEntity?> = combine(
        conversations,
        _currentConversationId
    ) { list, id ->
        list.firstOrNull { it.id == id && !it.isAccessibilitySession && !it.isAppAgentSession && !it.isVideoAgentSession && !it.isStudyAgentSession }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<MessageEntity>> = _currentConversationId.flatMapLatest { convId ->
        if (convId == null) flowOf(emptyList())
        else container.database.conversationDao().observeMessages(convId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val connections: StateFlow<List<ProviderConnectionEntity>> = container.providerRepository.connectionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val imageServices: StateFlow<List<ImageServiceEntity>> = container.imageGenRepository.imageServicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sttServices: StateFlow<List<SttServiceEntity>> = container.sttRepository.sttServicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasConfiguredSttService: StateFlow<Boolean> = container.sttRepository.hasConfiguredSttFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val visionServices: StateFlow<List<VisionServiceEntity>> = container.visionAnalysisRepository.visionServicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pollinationsActiveModel: StateFlow<String> = container.imageGenRepository.pollinationsActiveModel
    val preferPollinationsFallback: StateFlow<Boolean> = container.imageGenRepository.preferPollinationsFallback

    val tasks: StateFlow<List<TaskEntity>> = container.database.taskDao().observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allSteps: StateFlow<List<TaskStepEntity>> = container.database.taskDao().observeAllSteps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val grantedFolders: StateFlow<List<GrantedFolderEntity>> = container.permissionManager.grantedFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = container.database.memoryDao().observeAllMemories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = container.database.governanceDao().observeAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val usageLedger: StateFlow<List<UsageLedgerEntity>> = container.database.governanceDao().observeUsageLedger()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activity: StateFlow<AgentActivityUiState> = container.orchestrator.activity
    val webSessionState: StateFlow<WebViewSessionState> = container.webResearchEngine.sessionState
    val incompleteRecoveryTasks: StateFlow<List<TaskEntity>> = combine(
        container.incompleteRecoveryTasks,
        allConversationsUnarchived
    ) { tasksList, convs ->
        val isolatedIds = convs.filter { it.isAppAgentSession || it.isVideoAgentSession || it.isStudyAgentSession }.map { it.id }.toSet()
        tasksList.filterNot { it.conversationId in isolatedIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val appAgentRecoveryTasks: StateFlow<List<TaskEntity>> = combine(
        container.incompleteRecoveryTasks,
        appAgentConversations
    ) { tasksList, appConvs ->
        val appAgentIds = appConvs.map { it.id }.toSet()
        tasksList.filter { it.conversationId in appAgentIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val videoAgentRecoveryTasks: StateFlow<List<TaskEntity>> = combine(
        container.incompleteRecoveryTasks,
        videoAgentConversations
    ) { tasksList, videoConvs ->
        val videoIds = videoConvs.map { it.id }.toSet()
        tasksList.filter { it.conversationId in videoIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyAgentRecoveryTasks: StateFlow<List<TaskEntity>> = combine(
        container.incompleteRecoveryTasks,
        studyAgentConversations
    ) { tasksList, studyConvs ->
        val studyIds = studyConvs.map { it.id }.toSet()
        tasksList.filter { it.conversationId in studyIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeAppAgentProject: StateFlow<AppProjectSummary?> = container.appAgentProjectManager.activeProjectSummary
    val appAgentBuildState: StateFlow<BuildForegroundState> = container.appAgentProjectManager.buildState

    val videoWorkspaceSummary: StateFlow<VideoWorkspaceSummary> = container.videoAgentProjectManager.activeWorkspaceSummary
    val videoRenderState: StateFlow<VideoRenderState> = container.videoAgentProjectManager.renderState
    val videoOfflineAssets: StateFlow<List<OfflineVideoAsset>> = container.videoAgentProjectManager.offlineAssets

    private val _appProjects = MutableStateFlow<List<AppProjectSummary>>(emptyList())
    val appProjects: StateFlow<List<AppProjectSummary>> = _appProjects.asStateFlow()

    private val _localIconCatalog = MutableStateFlow<LocalIconBrowsePage?>(null)
    val localIconCatalog: StateFlow<LocalIconBrowsePage?> = _localIconCatalog.asStateFlow()

    val networkOnline: StateFlow<Boolean> = container.networkMonitor.isOnline

    private val _attachedImages = MutableStateFlow<List<AttachedImageItem>>(emptyList())
    val attachedImages: StateFlow<List<AttachedImageItem>> = _attachedImages.asStateFlow()

    private val _attachedFileHints = MutableStateFlow<List<String>>(emptyList())
    val attachedFileHints: StateFlow<List<String>> = _attachedFileHints.asStateFlow()

    private val _capabilityStatuses = MutableStateFlow(container.permissionManager.getCapabilityStatuses())
    val capabilityStatuses: StateFlow<List<CapabilityPermissionStatus>> = _capabilityStatuses.asStateFlow()

    val allPermissionsGranted: StateFlow<Boolean> = _capabilityStatuses
        .map { list -> list.isNotEmpty() && list.all { it.isGranted } }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            container.permissionManager.areAllPermissionsGranted()
        )

    private val _hasFullStorageAccess = MutableStateFlow(container.permissionManager.hasAllFilesAccess())
    val hasFullStorageAccess: StateFlow<Boolean> = _hasFullStorageAccess.asStateFlow()

    private val _isAccessibilityEnabled = MutableStateFlow(AgentAccessibilityController.isAccessibilityEnabled(application))
    val isAccessibilityServiceConnected: StateFlow<Boolean> = AgentAccessibilityController.isServiceConnected
    val isAccessibilityEnabled: StateFlow<Boolean> = combine(
        _isAccessibilityEnabled,
        AgentAccessibilityController.isServiceConnected
    ) { enabled, connected ->
        enabled || connected
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AgentAccessibilityController.isAccessibilityEnabled(application)
    )
    val overlayMode: StateFlow<AgentOverlayMode> = AgentAccessibilityController.overlayMode

    private val _deviceRootFolders = MutableStateFlow<List<FileReference>>(emptyList())
    val deviceRootFolders: StateFlow<List<FileReference>> = _deviceRootFolders.asStateFlow()

    private val _providerTestStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val providerTestStatus: StateFlow<Map<String, String>> = _providerTestStatus.asStateFlow()

    private val _imageServiceTestStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val imageServiceTestStatus: StateFlow<Map<String, String>> = _imageServiceTestStatus.asStateFlow()

    private val _sttServiceTestStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val sttServiceTestStatus: StateFlow<Map<String, String>> = _sttServiceTestStatus.asStateFlow()

    private val _visionServiceTestStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val visionServiceTestStatus: StateFlow<Map<String, String>> = _visionServiceTestStatus.asStateFlow()

    private val _tokenValidationError = MutableStateFlow<String?>(null)
    val tokenValidationError: StateFlow<String?> = _tokenValidationError.asStateFlow()

    private val _audioStudioState = MutableStateFlow(AudioStudioUiState())
    val audioStudioState: StateFlow<AudioStudioUiState> = _audioStudioState.asStateFlow()

    private val _webTestResults = MutableStateFlow<Pair<ResearchStatus, List<SearchResultItem>>?>(null)
    val webTestResults: StateFlow<Pair<ResearchStatus, List<SearchResultItem>>?> = _webTestResults.asStateFlow()

    private val _toolInspectorOutput = MutableStateFlow<String?>(null)
    val toolInspectorOutput: StateFlow<String?> = _toolInspectorOutput.asStateFlow()

    private val _terminalStudioState = MutableStateFlow(TerminalStudioUiState())
    val terminalStudioState: StateFlow<TerminalStudioUiState> = _terminalStudioState.asStateFlow()

    private val _codingProjects = MutableStateFlow<List<CodingProjectSummary>>(emptyList())
    val codingProjects: StateFlow<List<CodingProjectSummary>> = _codingProjects.asStateFlow()

    private val _codingProjectsRootPath = MutableStateFlow(container.toolRegistry.codingProjectRepo.getProjectsRootPath())
    val codingProjectsRootPath: StateFlow<String> = _codingProjectsRootPath.asStateFlow()

    private val _selectedProjectTree = MutableStateFlow<Pair<String, String>?>(null)
    val selectedProjectTree: StateFlow<Pair<String, String>?> = _selectedProjectTree.asStateFlow()

    private val _exportedChatText = MutableStateFlow<String?>(null)
    val exportedChatText: StateFlow<String?> = _exportedChatText.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            container.providerRepository.ensureSeeded()
            container.database.conversationDao().getAllSnapshot().forEach { conv ->
                val connId = if (conv.providerConnectionId == "gemini_builtin_default") {
                    ProviderRepository.DEFAULT_GEMINI_CONNECTION_ID
                } else {
                    conv.providerConnectionId
                }
                val conn = container.providerRepository.getConnectionOrDefault(connId)
                val pType = conn?.providerType?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() }
                    ?: ProviderType.GEMINI_KEY
                val healedModel = CapabilityRegistry.normalizeModelId(pType, conv.modelId)
                val finalConnId = conn?.id ?: connId
                if (healedModel != conv.modelId || finalConnId != conv.providerConnectionId) {
                    container.database.conversationDao().upsert(
                        conv.copy(providerConnectionId = finalConnId, modelId = healedModel)
                    )
                }
            }
            container.permissionManager.refreshPersistedFolders()
            refreshCapabilities()
            container.refreshIncompleteTasks()
            // Select most recent STANDARD conversation if one exists (never auto-open Accessibility or App Agent chats in ChatScreen)
            launchInitWatchers()
        }
    }

    private fun launchInitWatchers() {
        viewModelScope.launch {
            conversations.collect { list ->
                val firstStandard = list.firstOrNull {
                    !it.isAccessibilitySession && !it.isAppAgentSession && !it.isVideoAgentSession && !it.isStudyAgentSession
                }
                val currentIsValidStandard = _currentConversationId.value?.let { id ->
                    list.any {
                        it.id == id && !it.isAccessibilitySession && !it.isAppAgentSession && !it.isVideoAgentSession && !it.isStudyAgentSession
                    }
                } ?: false
                if (!currentIsValidStandard) {
                    _currentConversationId.value = firstStandard?.id
                }
                if (container.currentAccessibilityConversationId.value == null) {
                    val firstAcc = list.firstOrNull { it.isAccessibilitySession }
                    if (firstAcc != null) {
                        container.setCurrentAccessibilityConversationId(firstAcc.id)
                    }
                }
            }
        }
        viewModelScope.launch {
            appAgentConversations.collect { list ->
                val cur = container.currentAppAgentConversationId.value
                val valid = cur != null && list.any { it.id == cur }
                if (!valid) {
                    container.setCurrentAppAgentConversationId(list.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            videoAgentConversations.collect { list ->
                val cur = container.currentVideoAgentConversationId.value
                val valid = cur != null && list.any { it.id == cur }
                if (!valid) {
                    container.setCurrentVideoAgentConversationId(list.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            studyAgentConversations.collect { list ->
                val cur = container.currentStudyAgentConversationId.value
                val valid = cur != null && list.any { it.id == cur }
                if (!valid) {
                    container.setCurrentStudyAgentConversationId(list.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            refreshAppProjectsInternal(autoSelectMostRecent = true)
            container.videoAgentProjectManager.refreshOfflineAssets()
        }
    }

    fun setUiInForeground(inForeground: Boolean) {
        container.setUiInForeground(inForeground)
    }

    fun getAllToolManifests(): List<ToolManifest> = container.toolRegistry.getAllManifests()

    fun refreshCapabilities() {
        container.networkMonitor.refreshState()
        _capabilityStatuses.value = container.permissionManager.getCapabilityStatuses()
        _hasFullStorageAccess.value = container.permissionManager.hasAllFilesAccess()
        _isAccessibilityEnabled.value = AgentAccessibilityController.isAccessibilityEnabled(getApplication())
        viewModelScope.launch {
            _deviceRootFolders.value = container.fileRepo.listDeviceRootFolders()
            container.toolRegistry.codingProjectRepo.ensureProjectsRoot()
            _codingProjectsRootPath.value = container.toolRegistry.codingProjectRepo.getProjectsRootPath()
            _codingProjects.value = container.toolRegistry.codingProjectRepo.listAndSearchProjects(null)
        }
    }

    fun refreshCodingProjects() {
        viewModelScope.launch {
            container.toolRegistry.codingProjectRepo.ensureProjectsRoot()
            _codingProjectsRootPath.value = container.toolRegistry.codingProjectRepo.getProjectsRootPath()
            _codingProjects.value = container.toolRegistry.codingProjectRepo.listAndSearchProjects(null)
        }
    }

    fun inspectCodingProjectTree(projectName: String) {
        viewModelScope.launch {
            runCatching {
                container.toolRegistry.codingProjectRepo.getProjectTree(projectName, maxDepth = 6, maxEntries = 400).first
            }.onSuccess { tree ->
                _selectedProjectTree.value = projectName to tree
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun clearSelectedProjectTree() {
        _selectedProjectTree.value = null
    }

    fun exportCodingProjectZip(projectName: String) {
        viewModelScope.launch {
            container.toolRegistry.codingProjectRepo.exportProjectZip(projectName)
                .onSuccess { res ->
                    _snackbarMessage.value = "ZIP: ${res.zipAbsolutePath} (${res.entryCount} files)"
                }
                .onFailure { err ->
                    _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
                }
        }
    }

    fun getMissingRuntimePermissions(): List<String> = container.permissionManager.getMissingRuntimePermissions()

    fun buildAllFilesAccessIntent(): Intent = container.permissionManager.buildAllFilesAccessIntent()

    fun buildAppDetailsSettingsIntent(): Intent = container.permissionManager.buildAppDetailsSettingsIntent()

    fun buildAccessibilitySettingsIntent(): Intent = AgentAccessibilityController.buildAccessibilitySettingsIntent()

    fun startAgentOverlayPreparing(): Boolean {
        refreshCapabilities()
        return AgentAccessibilityController.beginPreparing(getApplication())
    }

    fun finishPreparingAndActivateOverlay() {
        AgentAccessibilityController.activateOverlayAndGoHome()
    }

    fun cancelPreparingOverlay() {
        if (AgentAccessibilityController.overlayMode.value == AgentOverlayMode.PREPARING) {
            AgentAccessibilityController.setOverlayMode(AgentOverlayMode.INACTIVE)
        }
    }

    fun stopAgentOverlay() {
        container.stopAccessibilityOverlayMode()
    }

    fun selectAccessibilityConversation(id: String) {
        container.setCurrentAccessibilityConversationId(id)
    }

    fun createNewAccessibilityConversation() {
        viewModelScope.launch {
            container.createAccessibilityConversation()
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showSnackbarMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearExportedChat() {
        _exportedChatText.value = null
    }

    fun setChatSearchQuery(q: String) {
        _chatSearchQuery.value = q
    }

    fun setShowArchivedChats(show: Boolean) {
        _showArchivedChats.value = show
    }

    fun selectConversation(id: String) {
        val target = conversations.value.firstOrNull { it.id == id }
            ?: allConversationsUnarchived.value.firstOrNull { it.id == id }
        if (target?.isAppAgentSession == true || target?.isVideoAgentSession == true || target?.isStudyAgentSession == true) {
            return
        }
        if (target?.isAccessibilitySession == true) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.agentChatLockedMessage
            return
        }
        _currentConversationId.value = id
    }

    fun createNewConversation(initialTitle: String = "New Chat") {
        viewModelScope.launch {
            val defaultConn = container.providerRepository.getConnectionOrDefault(null)
            val pType = defaultConn?.providerType?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() }
                ?: ProviderType.GEMINI_KEY
            val normalizedModel = CapabilityRegistry.normalizeModelId(
                pType,
                defaultConn?.defaultModelId ?: "gemini-2.5-flash"
            )
            val id = "conv_${UUID.randomUUID().toString().take(8)}"
            val conv = ConversationEntity(
                id = id,
                title = initialTitle,
                providerConnectionId = defaultConn?.id ?: ProviderRepository.DEFAULT_GEMINI_CONNECTION_ID,
                modelId = normalizedModel
            )
            container.database.conversationDao().upsert(conv)
            _currentConversationId.value = id
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val conv = container.database.conversationDao().getById(id) ?: return@launch
            container.database.conversationDao().upsert(
                conv.copy(title = clean, updatedAt = System.currentTimeMillis())
            )
        }
    }

    fun archiveConversation(id: String, archive: Boolean) {
        viewModelScope.launch {
            val conv = container.database.conversationDao().getById(id) ?: return@launch
            container.database.conversationDao().upsert(
                conv.copy(isArchived = archive, updatedAt = System.currentTimeMillis())
            )
            if (archive && _currentConversationId.value == id) {
                _currentConversationId.value = null
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            container.database.conversationDao().deleteById(id)
            container.database.memoryDao().deleteForConversation(id)
            if (_currentConversationId.value == id) {
                _currentConversationId.value = null
            }
        }
    }

    fun exportConversation(id: String) {
        viewModelScope.launch {
            val conv = container.database.conversationDao().getById(id) ?: return@launch
            val msgs = container.database.conversationDao().getMessagesSnapshot(id)
            val md = buildString {
                appendLine("# ${conv.title}")
                appendLine("Provider: ${conv.providerConnectionId} | Model: ${conv.modelId}")
                appendLine()
                msgs.forEach { m ->
                    appendLine("### ${m.role.uppercase()}")
                    appendLine(m.content)
                    appendLine()
                }
            }
            val fileRes = container.fileRepo.writeWorkspaceFile(
                relativePath = "exports/chat_${conv.id}.md",
                content = md
            )
            _exportedChatText.value = md
            if (fileRes.isSuccess) {
                _snackbarMessage.value = "Exported to app_private://agent_workspace/exports/chat_${conv.id}.md"
            }
        }
    }

    fun setConversationProviderAndModel(connectionId: String, modelId: String) {
        viewModelScope.launch {
            val convId = _currentConversationId.value ?: return@launch
            val conv = container.database.conversationDao().getById(convId) ?: return@launch
            val conn = container.providerRepository.getConnectionOrDefault(connectionId)
            val pType = conn?.providerType?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() }
                ?: ProviderType.GEMINI_KEY
            val normalizedModel = CapabilityRegistry.normalizeModelId(pType, modelId)
            container.database.conversationDao().upsert(
                conv.copy(
                    providerConnectionId = connectionId,
                    modelId = normalizedModel,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun attachPickedImageUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read selected image")
                if (bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) {
                    _snackbarMessage.value = localizedErrorMessage("Image exceeds 10MB limit or is unreadable.")
                    return@launch
                }
                val label = queryDisplayName(uri) ?: "image_${_attachedImages.value.size + 1}.jpg"
                _attachedImages.value = _attachedImages.value + AttachedImageItem(
                    id = UUID.randomUUID().toString(),
                    label = label,
                    bytes = bytes
                )
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun removeAttachedImage(id: String) {
        _attachedImages.value = _attachedImages.value.filterNot { it.id == id }
    }

    fun attachFileUri(uri: Uri) {
        runCatching {
            val label = queryDisplayName(uri) ?: uri.lastPathSegment ?: "document"
            _attachedFileHints.value = (_attachedFileHints.value + "[$label]($uri)").distinct()
        }.onFailure { err ->
            _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
        }
    }

    fun removeAttachedFileHint(hint: String) {
        _attachedFileHints.value = _attachedFileHints.value - hint
    }

    fun registerSafFolder(uri: Uri) {
        viewModelScope.launch {
            val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "Granted Folder"
            container.permissionManager.registerPersistedFolder(uri, name)
            refreshCapabilities()
            _snackbarMessage.value = "SAF folder granted: $name"
        }
    }

    fun removeGrantedFolder(folder: GrantedFolderEntity) {
        viewModelScope.launch {
            container.permissionManager.removeGrantedFolder(folder.id, folder.uriString)
            refreshCapabilities()
        }
    }

    private fun activeConnectionForCurrentChat(): ProviderConnectionEntity? {
        val conv = currentConversation.value
        return connections.value.firstOrNull { it.id == conv?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
            ?: connections.value.firstOrNull()
    }

    fun notifyMissingApiKey(connectionName: String?) {
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        val prefix = connectionName?.takeIf { it.isNotBlank() } ?: strings.providerLabel
        _snackbarMessage.value = "$prefix: ${strings.apiKeyRequiredToSend}"
    }

    fun sendMessage(rawText: String) {
        val trimmed = rawText.trim()
        val imagesSnapshot = _attachedImages.value
        val fileHintsSnapshot = _attachedFileHints.value
        if (trimmed.isEmpty() && imagesSnapshot.isEmpty() && fileHintsSnapshot.isEmpty()) return

        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }

        val currentConv = currentConversation.value
        if (currentConv?.isAccessibilitySession == true) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.agentChatLockedMessage
            return
        }

        val activeConn = activeConnectionForCurrentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }

        _attachedImages.value = emptyList()
        _attachedFileHints.value = emptyList()

        container.submitUserMessage(
            initialConvId = _currentConversationId.value,
            trimmedInput = trimmed,
            attachedImages = imagesSnapshot.map { it.bytes },
            fileHints = fileHintsSnapshot,
            settingsSnapshot = settings.value,
            sessionType = ConversationEntity.SESSION_TYPE_STANDARD,
            onConversationReady = { createdId -> _currentConversationId.value = createdId },
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun retryFailedMessage(errorMessageId: String) {
        val convId = _currentConversationId.value ?: return
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val activeConn = activeConnectionForCurrentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }
        container.retryFailedMessage(
            convId = convId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun resumeConversationWithProviderModel(
        connectionId: String,
        modelId: String,
        errorMessageId: String? = null
    ) {
        val convId = _currentConversationId.value ?: return
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val targetConn = connections.value.firstOrNull { it.id == connectionId }
        if (targetConn == null || !container.providerRepository.hasValidCredentials(targetConn)) {
            notifyMissingApiKey(targetConn?.displayName)
            return
        }
        container.resumeWithProviderAndModel(
            convId = convId,
            connectionId = connectionId,
            modelId = modelId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    private fun localizedErrorMessage(raw: String?, throwable: Throwable? = null): String {
        val effectiveLang = AppLanguage.resolveEffective(settings.value.language)
        val strings = LocalizationRegistry.getStrings(effectiveLang)
        val friendly = AgentErrorMapper.classifyThrowable(
            throwable = throwable,
            rawMessage = raw,
            strings = strings,
            isRtl = effectiveLang.isRtl
        )
        return "${friendly.title}: ${friendly.message}"
    }

    fun stopGeneration() {
        container.stopGeneration()
    }

    fun resolveApproval(approved: Boolean) {
        container.orchestrator.resolvePendingApproval(approved)
    }

    // Task controls & Recovery
    fun cancelTask(taskId: String) {
        container.cancelTask(taskId)
    }

    fun pauseTask(taskId: String) {
        container.pauseTask(taskId)
    }

    fun resumeOrRetryTask(task: TaskEntity) {
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val taskConv = allConversationsUnarchived.value.firstOrNull { it.id == task.conversationId }
            ?: conversations.value.firstOrNull { it.id == task.conversationId }
            ?: appAgentConversations.value.firstOrNull { it.id == task.conversationId }
            ?: videoAgentConversations.value.firstOrNull { it.id == task.conversationId }
            ?: studyAgentConversations.value.firstOrNull { it.id == task.conversationId }
        val taskConn = connections.value.firstOrNull { it.id == taskConv?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
            ?: connections.value.firstOrNull()
        if (taskConn == null || !container.providerRepository.hasValidCredentials(taskConn)) {
            when {
                taskConv?.isAppAgentSession == true -> container.setCurrentAppAgentConversationId(task.conversationId)
                taskConv?.isVideoAgentSession == true -> container.setCurrentVideoAgentConversationId(task.conversationId)
                taskConv?.isStudyAgentSession == true -> container.setCurrentStudyAgentConversationId(task.conversationId)
                taskConv?.isAccessibilitySession == true -> container.setCurrentAccessibilityConversationId(task.conversationId)
                else -> _currentConversationId.value = task.conversationId
            }
            notifyMissingApiKey(taskConn?.displayName)
            return
        }
        when {
            taskConv?.isAppAgentSession == true -> container.setCurrentAppAgentConversationId(task.conversationId)
            taskConv?.isVideoAgentSession == true -> container.setCurrentVideoAgentConversationId(task.conversationId)
            taskConv?.isStudyAgentSession == true -> container.setCurrentStudyAgentConversationId(task.conversationId)
            taskConv?.isAccessibilitySession == true -> container.setCurrentAccessibilityConversationId(task.conversationId)
            else -> _currentConversationId.value = task.conversationId
        }
        container.resumeTaskFromCheckpoint(
            task = task,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun dismissRecoveryBanner() {
        container.dismissRecoveryBanner()
    }

    // Settings updates
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { container.settingsRepo.setLanguage(lang) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { container.settingsRepo.setThemeMode(mode) }
    fun setFontScale(scale: FontScalePreset) = viewModelScope.launch { container.settingsRepo.setFontScale(scale) }
    fun setAnimationsEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setAnimationsEnabled(enabled) }
    fun completeOnboarding() {
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        viewModelScope.launch { container.settingsRepo.setOnboardingCompleted(true) }
    }
    fun markWelcomeShowcaseSeen() = viewModelScope.launch {
        container.settingsRepo.setWelcomeShowcaseSeen(true)
    }
    fun setApprovalMode(mode: ApprovalMode) = viewModelScope.launch { container.settingsRepo.setApprovalMode(mode) }
    fun setAutoSummarize(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setAutoSummarize(enabled) }
    fun setAgentLimits(maxSteps: Int, maxRetries: Int, parallel: Boolean) =
        viewModelScope.launch { container.settingsRepo.setAgentLimits(maxSteps, maxRetries, parallel) }
    fun setRecoveryPreferences(autoResumeOnNetwork: Boolean, autoFailoverModel: Boolean) =
        viewModelScope.launch { container.settingsRepo.setRecoveryPreferences(autoResumeOnNetwork, autoFailoverModel) }
    fun setLongTermMemoryEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setLongTermMemoryEnabled(enabled) }
    fun setGoogleSearchGroundingEnabled(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setGoogleSearchGroundingEnabled(enabled) }
    fun setWebResearchSettings(enabled: Boolean, engineId: String, maxResults: Int) =
        viewModelScope.launch { container.settingsRepo.setWebResearchSettings(enabled, engineId, maxResults) }
    fun setNotificationSettings(complete: Boolean, failed: Boolean, approval: Boolean) =
        viewModelScope.launch { container.settingsRepo.setNotificationSettings(complete, failed, approval) }
    fun setToolEnabled(toolId: String, enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setToolEnabled(toolId, enabled) }
    fun setToolTrusted(toolId: String, trusted: Boolean) =
        viewModelScope.launch { container.settingsRepo.setToolTrusted(toolId, trusted) }

    fun saveTokenLimits(maxInput: Int, maxOutput: Int): Boolean {
        val activeConn = connections.value.firstOrNull { it.id == currentConversation.value?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
        val pType = activeConn?.providerType?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() }
            ?: ProviderType.GEMINI_KEY
        val modelId = currentConversation.value?.modelId ?: activeConn?.defaultModelId ?: "gemini-2.5-flash"
        val caps = CapabilityRegistry.resolve(pType, modelId)

        return when (val validation = TokenPolicyEngine.validateLimits(maxInput, maxOutput, caps)) {
            is TokenValidationResult.Valid -> {
                _tokenValidationError.value = null
                viewModelScope.launch {
                    container.settingsRepo.setTokenLimits(validation.maxInput, validation.maxOutput)
                    _snackbarMessage.value = "Token limits saved (${validation.maxInput} / ${validation.maxOutput})"
                }
                true
            }
            is TokenValidationResult.Invalid -> {
                _tokenValidationError.value = validation.reason
                false
            }
        }
    }

    fun clearTokenValidationError() {
        _tokenValidationError.value = null
    }

    // Provider Connections CRUD
    fun saveProviderConnection(
        id: String?,
        providerType: ProviderType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        customEndpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean,
        fallbackModelId: String? = null
    ) {
        viewModelScope.launch {
            val previousConn = id?.let { connections.value.firstOrNull { c -> c.id == it } }
            val saved = container.providerRepository.saveConnection(
                id = id,
                providerType = providerType,
                displayName = displayName,
                rawApiKey = rawApiKey,
                baseUrl = baseUrl,
                customEndpointPath = customEndpointPath,
                defaultModelId = defaultModelId,
                setAsDefault = setAsDefault,
                fallbackModelId = fallbackModelId
            )
            if (previousConn != null && previousConn.providerType != providerType.name) {
                container.database.conversationDao().getAllSnapshot()
                    .filter { it.providerConnectionId == saved.id }
                    .forEach { conv ->
                        container.database.conversationDao().upsert(
                            conv.copy(
                                modelId = saved.defaultModelId,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
            }
            _snackbarMessage.value = "Provider saved"
        }
    }

    fun setDefaultProvider(connectionId: String) {
        viewModelScope.launch { container.providerRepository.setDefault(connectionId) }
    }

    fun deleteProvider(connectionId: String) {
        viewModelScope.launch { container.providerRepository.deleteConnection(connectionId) }
    }

    fun testProviderConnection(connectionId: String) {
        viewModelScope.launch {
            _providerTestStatus.value = _providerTestStatus.value + (connectionId to "Testing...")
            val res = container.providerRepository.testConnection(connectionId)
            _providerTestStatus.value = _providerTestStatus.value + (connectionId to "${res.status.name}: ${res.message}")
        }
    }

    fun refreshProviderModels(connectionId: String) {
        viewModelScope.launch {
            val models = container.providerRepository.refreshModels(connectionId)
            _providerTestStatus.value = _providerTestStatus.value + (
                connectionId to if (models.isNotEmpty()) "Loaded ${models.size} model(s)" else "Using default model catalog"
            )
        }
    }

    // Dedicated Image Generation Services CRUD
    fun saveImageService(
        id: String?,
        serviceType: ImageServiceType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        customEndpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ) {
        viewModelScope.launch {
            container.imageGenRepository.saveImageService(
                id = id,
                serviceType = serviceType,
                displayName = displayName,
                rawApiKey = rawApiKey,
                baseUrl = baseUrl,
                customEndpointPath = customEndpointPath,
                defaultModelId = defaultModelId,
                setAsDefault = setAsDefault
            )
            _snackbarMessage.value = "Image service saved"
        }
    }

    fun setDefaultImageService(serviceId: String) {
        viewModelScope.launch { container.imageGenRepository.setDefault(serviceId) }
    }

    fun deleteImageService(serviceId: String) {
        viewModelScope.launch { container.imageGenRepository.deleteImageService(serviceId) }
    }

    fun testImageService(serviceId: String) {
        viewModelScope.launch {
            _imageServiceTestStatus.value = _imageServiceTestStatus.value + (serviceId to "Testing...")
            val res = container.imageGenRepository.testImageService(serviceId)
            _imageServiceTestStatus.value = _imageServiceTestStatus.value + (serviceId to "${res.status.name}: ${res.message}")
        }
    }

    fun refreshImageServiceModels(serviceId: String) {
        viewModelScope.launch {
            val models = container.imageGenRepository.refreshModels(serviceId)
            _imageServiceTestStatus.value = _imageServiceTestStatus.value + (
                serviceId to if (models.isNotEmpty()) "Loaded ${models.size} model(s)" else "Using default model catalog"
            )
        }
    }

    // Dedicated Speech-to-Text (STT) Services CRUD (Required for Video Agent)
    fun saveSttService(
        id: String?,
        serviceType: SttServiceType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        customEndpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ) {
        viewModelScope.launch {
            container.sttRepository.saveSttService(
                id = id,
                serviceType = serviceType,
                displayName = displayName,
                rawApiKey = rawApiKey,
                baseUrl = baseUrl,
                customEndpointPath = customEndpointPath,
                defaultModelId = defaultModelId,
                setAsDefault = setAsDefault
            )
            _snackbarMessage.value = "STT service saved"
        }
    }

    fun setDefaultSttService(serviceId: String) {
        viewModelScope.launch { container.sttRepository.setDefault(serviceId) }
    }

    fun deleteSttService(serviceId: String) {
        viewModelScope.launch { container.sttRepository.deleteSttService(serviceId) }
    }

    fun testSttService(serviceId: String) {
        viewModelScope.launch {
            _sttServiceTestStatus.value = _sttServiceTestStatus.value + (serviceId to "Testing...")
            val res = container.sttRepository.testSttService(serviceId)
            _sttServiceTestStatus.value = _sttServiceTestStatus.value + (serviceId to "${res.status.name}: ${res.message}")
        }
    }

    fun refreshSttServiceModels(serviceId: String) {
        viewModelScope.launch {
            val models = container.sttRepository.refreshModels(serviceId)
            _sttServiceTestStatus.value = _sttServiceTestStatus.value + (
                serviceId to if (models.isNotEmpty()) "Loaded ${models.size} model(s)" else "Using default model catalog"
            )
        }
    }

    // Dedicated Vision Analysis Services CRUD (Optional Pro boost for Video Agent)
    fun saveVisionService(
        id: String?,
        serviceType: VisionServiceType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        customEndpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ) {
        viewModelScope.launch {
            val res = container.visionAnalysisRepository.saveVisionService(
                id = id,
                type = serviceType,
                displayName = displayName,
                rawApiKey = rawApiKey,
                baseUrl = baseUrl,
                endpointPath = customEndpointPath,
                defaultModelId = defaultModelId,
                setAsDefault = setAsDefault
            )
            _snackbarMessage.value = if (res.isSuccess) {
                "Vision service saved"
            } else {
                res.exceptionOrNull()?.message ?: "Failed to save Vision service"
            }
        }
    }

    fun setDefaultVisionService(serviceId: String) {
        viewModelScope.launch { container.visionAnalysisRepository.setDefaultVisionService(serviceId) }
    }

    fun deleteVisionService(serviceId: String) {
        viewModelScope.launch { container.visionAnalysisRepository.deleteVisionService(serviceId) }
    }

    fun testVisionService(serviceId: String) {
        viewModelScope.launch {
            _visionServiceTestStatus.value = _visionServiceTestStatus.value + (serviceId to "Testing...")
            val res = container.visionAnalysisRepository.testVisionService(serviceId)
            _visionServiceTestStatus.value = _visionServiceTestStatus.value + (serviceId to "${res.status.name}: ${res.message}")
        }
    }

    // Memory actions
    fun addManualMemory(tier: String, key: String, value: String, tags: String) {
        val cleanKey = key.trim()
        val cleanVal = value.trim()
        if (cleanKey.isBlank() || cleanVal.isBlank()) {
            _snackbarMessage.value = localizedErrorMessage("Topic key and value cannot be empty.")
            return
        }
        viewModelScope.launch {
            runCatching {
                val existing = if (tier == "LONG_TERM") {
                    container.database.memoryDao().getByTierAndKey(tier, cleanKey)
                } else null
                container.database.memoryDao().upsert(
                    MemoryEntity(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        tier = tier,
                        conversationId = if (tier == "LONG_TERM") null else _currentConversationId.value,
                        memoryKey = cleanKey,
                        memoryValue = cleanVal,
                        tags = tags.trim(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            runCatching { container.database.memoryDao().deleteById(id) }
                .onFailure { _snackbarMessage.value = localizedErrorMessage(it.localizedMessage, it) }
        }
    }

    fun clearMemoryTier(tier: String) {
        viewModelScope.launch {
            runCatching { container.database.memoryDao().clearTier(tier) }
                .onFailure { _snackbarMessage.value = localizedErrorMessage(it.localizedMessage, it) }
        }
    }

    // Web Research & Tools Studio
    fun clearResearchCache() {
        viewModelScope.launch {
            runCatching {
                container.database.governanceDao().clearResearchCache()
                _snackbarMessage.value = "Research cache cleared"
            }.onFailure { _snackbarMessage.value = localizedErrorMessage(it.localizedMessage, it) }
        }
    }

    fun clearUsageLedger() {
        viewModelScope.launch {
            runCatching {
                container.database.governanceDao().clearUsageLedger()
                _snackbarMessage.value = LocalizationRegistry.getStrings(settings.value.language).usageClearDone
            }.onFailure { _snackbarMessage.value = localizedErrorMessage(it.localizedMessage, it) }
        }
    }

    fun runWebSearchCheck(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val s = settings.value
                val lang = AppLanguage.resolveEffective(s.language).code
                val res = container.webResearchEngine.searchWeb(query, s.preferredSearchEngine, lang, s.maxSearchResults)
                _webTestResults.value = res
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun runToolManually(toolId: String, jsonArgs: String) {
        viewModelScope.launch {
            runCatching {
                val activeConv = currentConversation.value
                val conn = container.providerRepository.getConnectionOrDefault(activeConv?.providerConnectionId)
                val activeModelId = activeConv?.modelId?.ifBlank { null } ?: conn?.defaultModelId.orEmpty()
                val record = container.toolEngine.executeToolCall(
                    callId = "manual_${UUID.randomUUID().toString().take(6)}",
                    toolId = toolId,
                    argumentsJson = jsonArgs,
                    taskId = "manual_studio",
                    stepId = "manual_step",
                    conversationId = _currentConversationId.value ?: "studio",
                    settings = settings.value,
                    connectionId = conn?.id.orEmpty(),
                    modelId = activeModelId,
                    onApprovalRequired = { true } // Explicit user-initiated run in Tools Studio
                )
                _toolInspectorOutput.value = buildString {
                    appendLine("Tool: $toolId")
                    appendLine("Success: ${record.output.success} | Verification: ${record.verification.status}")
                    appendLine("Summary: ${record.output.summaryForUser}")
                    appendLine("Evidence: ${record.verification.summary}")
                    appendLine("Payload:")
                    appendLine(record.output.structuredJson.toString(2).take(2000))
                }
            }.onFailure { err ->
                _toolInspectorOutput.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun runTerminalConsoleCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty() || _terminalStudioState.value.isRunning) return
        if (trimmed.equals("clear", ignoreCase = true)) {
            _terminalStudioState.value = _terminalStudioState.value.copy(entries = emptyList())
            return
        }
        viewModelScope.launch {
            val sessionKey = _currentConversationId.value ?: "studio_terminal"
            val cwdBefore = container.toolRegistry.terminalEngine.getCwdDisplay(sessionKey)
            _terminalStudioState.value = _terminalStudioState.value.copy(isRunning = true, cwd = cwdBefore)
            runCatching {
                val activeConv = currentConversation.value
                val conn = container.providerRepository.getConnectionOrDefault(activeConv?.providerConnectionId)
                val activeModelId = activeConv?.modelId?.ifBlank { null } ?: conn?.defaultModelId.orEmpty()
                val argsJson = JSONObject().put("command", trimmed).toString()
                val record = container.toolEngine.executeToolCall(
                    callId = "term_${UUID.randomUUID().toString().take(6)}",
                    toolId = "terminal_exec",
                    argumentsJson = argsJson,
                    taskId = "manual_terminal",
                    stepId = "term_step_${System.currentTimeMillis()}",
                    conversationId = sessionKey,
                    settings = settings.value,
                    connectionId = conn?.id.orEmpty(),
                    modelId = activeModelId,
                    onApprovalRequired = { true } // Explicit user-initiated run in Tools Terminal tab
                )
                val json = record.output.structuredJson
                val stdout = json.optString("stdout", "")
                val stderr = json.optString("stderr", record.output.errorMessage.orEmpty())
                val exitCode = if (json.has("exit_code")) json.optInt("exit_code", 0) else if (record.output.success) 0 else 1
                val cwdAfter = json.optString("cwd", container.toolRegistry.terminalEngine.getCwdDisplay(sessionKey))
                val updatedHistory = container.toolRegistry.terminalEngine.getHistorySnapshot(sessionKey)
                if (stdout == "[CONSOLE_CLEAR]") {
                    _terminalStudioState.value = TerminalStudioUiState(
                        cwd = cwdAfter,
                        isRunning = false,
                        entries = emptyList(),
                        history = updatedHistory,
                        suggestions = emptyList()
                    )
                } else {
                    val entry = TerminalConsoleEntry(
                        id = UUID.randomUUID().toString(),
                        command = trimmed,
                        cwdBefore = cwdBefore,
                        cwdAfter = cwdAfter,
                        exitCode = exitCode,
                        stdout = stdout,
                        stderr = stderr,
                        durationMs = record.output.durationMs
                    )
                    _terminalStudioState.value = _terminalStudioState.value.copy(
                        cwd = cwdAfter,
                        isRunning = false,
                        entries = (_terminalStudioState.value.entries + entry).takeLast(60),
                        history = updatedHistory,
                        suggestions = emptyList()
                    )
                }
            }.onFailure { err ->
                val updatedHistory = container.toolRegistry.terminalEngine.getHistorySnapshot(sessionKey)
                val entry = TerminalConsoleEntry(
                    id = UUID.randomUUID().toString(),
                    command = trimmed,
                    cwdBefore = cwdBefore,
                    cwdAfter = cwdBefore,
                    exitCode = 1,
                    stdout = "",
                    stderr = localizedErrorMessage(err.localizedMessage, err),
                    durationMs = 0L
                )
                _terminalStudioState.value = _terminalStudioState.value.copy(
                    isRunning = false,
                    entries = (_terminalStudioState.value.entries + entry).takeLast(60),
                    history = updatedHistory,
                    suggestions = emptyList()
                )
            }
        }
    }

    fun updateTerminalSuggestions(currentInput: String) {
        val sessionKey = _currentConversationId.value ?: "studio_terminal"
        val items = runCatching {
            container.toolRegistry.terminalEngine.suggestCompletions(sessionKey, currentInput)
        }.getOrDefault(emptyList())
        _terminalStudioState.value = _terminalStudioState.value.copy(suggestions = items)
    }

    fun saveTerminalTranscript() {
        val entries = _terminalStudioState.value.entries
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val content = buildString {
                appendLine("# Terminal Session Transcript (${_terminalStudioState.value.cwd})")
                appendLine()
                entries.forEach { entry ->
                    appendLine("${entry.cwdBefore} $ ${entry.command}")
                    appendLine("[exit=${entry.exitCode} | ${entry.durationMs}ms]")
                    if (entry.stdout.isNotBlank()) appendLine(entry.stdout)
                    if (entry.stderr.isNotBlank()) appendLine("STDERR:\n${entry.stderr}")
                    appendLine("------------------------------------------------------------")
                }
            }
            val relPath = "terminal_logs/session_${System.currentTimeMillis()}.log"
            container.fileRepo.writeWorkspaceFile(relPath, content, append = false)
                .onSuccess { ref ->
                    val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
                    _snackbarMessage.value = "${strings.terminalLogSaved}: ~/${ref.uriOrPath}"
                }
                .onFailure { err ->
                    _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
                }
        }
    }

    fun clearTerminalConsole() {
        _terminalStudioState.value = _terminalStudioState.value.copy(entries = emptyList())
    }

    fun resetTerminalSession() {
        val sessionKey = _currentConversationId.value ?: "studio_terminal"
        container.toolRegistry.terminalEngine.resetSession(sessionKey)
        _terminalStudioState.value = _terminalStudioState.value.copy(
            cwd = container.toolRegistry.terminalEngine.getCwdDisplay(sessionKey),
            history = emptyList(),
            suggestions = emptyList()
        )
    }

    // Audio & Music Studio
    fun generateSpeech(text: String, useLite: Boolean) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _audioStudioState.value = _audioStudioState.value.copy(isGeneratingTts = true, statusNote = "Synthesizing speech...")
            when (val res = container.audioService.generateSpeechToFile(text, useLite)) {
                is AudioGenerationResult.Success -> {
                    _audioStudioState.value = _audioStudioState.value.copy(
                        isGeneratingTts = false,
                        lastAudioPath = res.filePath,
                        lastModelUsed = res.modelUsed,
                        statusNote = res.note
                    )
                }
                is AudioGenerationResult.UnavailableOrError -> {
                    _audioStudioState.value = _audioStudioState.value.copy(
                        isGeneratingTts = false,
                        statusNote = res.message
                    )
                }
            }
        }
    }

    fun playLastGeneratedAudio() {
        val path = _audioStudioState.value.lastAudioPath ?: return
        _audioStudioState.value = _audioStudioState.value.copy(isPlaying = true)
        container.audioService.playAudioFile(path) {
            _audioStudioState.value = _audioStudioState.value.copy(isPlaying = false)
        }
    }

    fun stopGeneratedAudio() {
        container.audioService.stopPlayback()
        _audioStudioState.value = _audioStudioState.value.copy(isPlaying = false)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    // Dedicated App Agent (Android Java/XML Builder) Actions & Settings

    fun selectAppAgentConversation(id: String) {
        container.setCurrentAppAgentConversationId(id)
    }

    fun createNewAppAgentConversation() {
        viewModelScope.launch {
            container.createAppAgentConversation()
        }
    }

    fun renameAppAgentConversation(id: String, newTitle: String) {
        renameConversation(id, newTitle)
    }

    fun deleteAppAgentConversation(id: String) {
        viewModelScope.launch {
            container.database.conversationDao().deleteById(id)
            container.database.memoryDao().deleteForConversation(id)
            if (container.currentAppAgentConversationId.value == id) {
                container.setCurrentAppAgentConversationId(null)
            }
        }
    }

    fun setAppAgentConversationProviderAndModel(connectionId: String, modelId: String) {
        viewModelScope.launch {
            val conv = currentAppAgentConversation.value ?: container.createAppAgentConversation()
            container.setConversationProviderAndModel(conv.id, connectionId, modelId)
        }
    }

    private fun activeConnectionForAppAgentChat(): ProviderConnectionEntity? {
        val conv = currentAppAgentConversation.value
        return connections.value.firstOrNull { it.id == conv?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
            ?: connections.value.firstOrNull()
    }

    fun sendAppAgentMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }

        val activeConn = activeConnectionForAppAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }

        container.submitUserMessage(
            initialConvId = currentAppAgentConversation.value?.id,
            trimmedInput = trimmed,
            attachedImages = emptyList(),
            fileHints = emptyList(),
            settingsSnapshot = settings.value,
            sessionType = ConversationEntity.SESSION_TYPE_APP_AGENT,
            onConversationReady = { createdId -> container.setCurrentAppAgentConversationId(createdId) },
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun retryFailedAppAgentMessage(errorMessageId: String) {
        val convId = currentAppAgentConversation.value?.id ?: return
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val activeConn = activeConnectionForAppAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }
        container.retryFailedMessage(
            convId = convId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun resumeAppAgentWithProviderModel(
        connectionId: String,
        modelId: String,
        errorMessageId: String? = null
    ) {
        val convId = currentAppAgentConversation.value?.id ?: return
        refreshCapabilities()
        if (!container.permissionManager.areAllPermissionsGranted()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val targetConn = connections.value.firstOrNull { it.id == connectionId }
        if (targetConn == null || !container.providerRepository.hasValidCredentials(targetConn)) {
            notifyMissingApiKey(targetConn?.displayName)
            return
        }
        container.resumeWithProviderAndModel(
            convId = convId,
            connectionId = connectionId,
            modelId = modelId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun refreshAppProjects() {
        viewModelScope.launch {
            refreshAppProjectsInternal(autoSelectMostRecent = activeAppAgentProject.value == null)
        }
    }

    private suspend fun refreshAppProjectsInternal(autoSelectMostRecent: Boolean) {
        runCatching {
            val list = container.appAgentProjectManager.listAppProjects()
            _appProjects.value = list
            if (autoSelectMostRecent && activeAppAgentProject.value == null && list.isNotEmpty()) {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                container.appAgentProjectManager.createOrOpenProject(
                    projectName = list.first().projectName,
                    sessionKey = sessionKey
                )
            }
        }
    }

    private fun isAppAgentAiBusy(): Boolean {
        val act = container.orchestrator.activity.value
        val activeConvId = act.activeConversationId
        val appAgentConvIds = appAgentConversations.value.map { it.id }.toSet()
        val isAppAgentSessionActive = activeConvId == null ||
            activeConvId == currentAppAgentConversationId.value ||
            activeConvId in appAgentConvIds
        return (act.isActive && isAppAgentSessionActive) ||
            (container.isExecutionBusy.value && isAppAgentSessionActive)
    }

    private fun isAppAgentWorkspaceLocked(): Boolean {
        return isAppAgentAiBusy() || container.appAgentProjectManager.buildState.value.isBuilding
    }

    fun openOrCreateAppAgentProject(
        projectName: String,
        packageName: String? = null,
        appName: String? = null
    ) {
        if (isAppAgentWorkspaceLocked()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.appBuilderLockedDuringAi
            return
        }
        viewModelScope.launch {
            runCatching {
                val s = settings.value
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                container.appAgentProjectManager.createOrOpenProject(
                    projectName = projectName,
                    packageName = packageName,
                    appName = appName,
                    defaultMinSdk = s.appAgentDefaultMinSdk,
                    defaultTargetSdk = s.appAgentDefaultTargetSdk,
                    defaultJavaVersion = JavaVersion.fromString(s.appAgentDefaultJavaVersion),
                    defaultVariant = BuildVariant.fromString(s.appAgentDefaultBuildVariant),
                    sessionKey = sessionKey
                )
                refreshAppProjectsInternal(autoSelectMostRecent = false)
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun updateAppAgentConfig(
        minSdk: Int? = null,
        targetSdk: Int? = null,
        javaVersion: JavaVersion? = null,
        variant: BuildVariant? = null,
        appName: String? = null,
        packageName: String? = null,
        viewBindingEnabled: Boolean? = null
    ) {
        if (isAppAgentWorkspaceLocked()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.appBuilderLockedDuringAi
            return
        }
        viewModelScope.launch {
            runCatching {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                container.appAgentProjectManager.updateConfig(
                    sessionKey = sessionKey,
                    minSdk = minSdk,
                    targetSdk = targetSdk,
                    javaVersion = javaVersion,
                    variant = variant,
                    appName = appName,
                    packageName = packageName,
                    viewBindingEnabled = viewBindingEnabled
                )
                refreshAppProjectsInternal(autoSelectMostRecent = false)
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun triggerAppAgentBuild(variantOverride: BuildVariant? = null) {
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        if (isAppAgentWorkspaceLocked()) {
            _snackbarMessage.value = strings.appBuilderLockedDuringAi
            return
        }
        val currentSummary = container.appAgentProjectManager.activeProjectSummary.value
        if (currentSummary == null || !currentSummary.isReadyForBuild) {
            _snackbarMessage.value = strings.appBuilderBuildWaitingAiConfirm
            return
        }
        viewModelScope.launch {
            runCatching {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                val res = container.appAgentProjectManager.buildApk(
                    sessionKey = sessionKey,
                    variantOverride = variantOverride
                )
                refreshAppProjectsInternal(autoSelectMostRecent = false)
                val latestStrings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
                _snackbarMessage.value = when {
                    res.success -> "${latestStrings.appBuilderBuildSucceeded} (${res.apkSizeBytes / 1024} KB)"
                    res.error?.phase == BuildPhase.CANCELLED -> latestStrings.appBuilderBuildCancelled
                    else -> "${latestStrings.appBuilderBuildFailed}: ${res.error?.message ?: res.problems.firstOrNull()?.message.orEmpty()}"
                }
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun manageAppAgentRepositories(
        action: String,
        repoId: String? = null,
        name: String? = null,
        url: String? = null,
        priority: Int? = null,
        enabled: Boolean? = null
    ) {
        if (action.lowercase() != "list" && isAppAgentWorkspaceLocked()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.appBuilderLockedDuringAi
            return
        }
        viewModelScope.launch {
            runCatching {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                val res = container.appAgentProjectManager.manageRepositories(
                    sessionKey = sessionKey,
                    action = action,
                    repoId = repoId,
                    name = name,
                    url = url,
                    priority = priority,
                    enabled = enabled
                )
                refreshAppProjectsInternal(autoSelectMostRecent = false)
                if (action.lowercase() in setOf("add", "update", "remove", "delete", "reset_defaults")) {
                    _snackbarMessage.value = res.message
                }
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun browseAppAgentLocalIcons(query: String = "", category: String? = null) {
        viewModelScope.launch {
            runCatching {
                _localIconCatalog.value = container.appAgentProjectManager.browseLocalIcons(
                    query = query,
                    category = category,
                    offset = 0,
                    limit = 150
                )
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun addAppAgentLocalIcon(
        iconId: String,
        targetName: String? = null,
        tintColor: String? = null
    ) {
        if (isAppAgentWorkspaceLocked()) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.appBuilderLockedDuringAi
            return
        }
        viewModelScope.launch {
            runCatching {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                val (_, added) = container.appAgentProjectManager.addLocalIconsToProject(
                    sessionKey = sessionKey,
                    iconRequests = listOf(Triple(iconId, targetName, tintColor)),
                    overwrite = true
                )
                val first = added.firstOrNull()
                if (first != null) {
                    val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
                    _snackbarMessage.value = strings.appBuilderIconAddedFormat
                        .replace("{xml}", first.xmlReference)
                        .replace("{java}", first.javaReference)
                }
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun cancelAppAgentBuild() {
        container.appAgentProjectManager.cancelBuild(byUser = true)
    }

    fun installAppAgentApk() {
        viewModelScope.launch {
            runCatching {
                val sessionKey = currentAppAgentConversation.value?.id ?: AppAgentProjectManager.DEFAULT_SESSION
                when (val outcome = container.appAgentProjectManager.installApk(sessionKey = sessionKey)) {
                    is InstallOutcome.Installed -> {
                        _snackbarMessage.value = "Installed: ${outcome.packageName}"
                    }
                    is InstallOutcome.LaunchedSystemInstaller -> {
                        _snackbarMessage.value = outcome.note
                    }
                    is InstallOutcome.NeedsUserConfirmation -> {
                        _snackbarMessage.value = outcome.message
                    }
                    is InstallOutcome.Failed -> {
                        _snackbarMessage.value = outcome.message
                    }
                }
            }.onFailure { err ->
                _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
            }
        }
    }

    fun launchAppAgentInstalledApp(packageName: String) {
        val ok = container.appAgentProjectManager.launchInstalledApp(packageName)
        if (!ok) {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            _snackbarMessage.value = strings.appBuilderInstallFirstHint
        }
    }

    fun setAppAgentLimits(maxSteps: Int, maxRetries: Int, maxBuildFixAttempts: Int, toolTimeoutMs: Long) =
        viewModelScope.launch {
            container.settingsRepo.setAppAgentLimits(maxSteps, maxRetries, maxBuildFixAttempts, toolTimeoutMs)
        }

    fun setAppAgentTokenLimits(maxInput: Int, maxOutput: Int) =
        viewModelScope.launch {
            container.settingsRepo.setAppAgentTokenLimits(maxInput, maxOutput)
        }

    fun setAppAgentBuildDefaults(minSdk: Int, targetSdk: Int, javaVersion: String, buildVariant: String) =
        viewModelScope.launch {
            container.settingsRepo.setAppAgentBuildDefaults(minSdk, targetSdk, javaVersion, buildVariant)
        }

    fun setAppAgentToggles(
        autoBuild: Boolean,
        autoInstall: Boolean,
        terminalEnabled: Boolean,
        webSearchEnabled: Boolean
    ) = viewModelScope.launch {
        container.settingsRepo.setAppAgentToggles(autoBuild, autoInstall, terminalEnabled, webSearchEnabled)
    }

    fun acknowledgeAppAgentTokenNotice() = viewModelScope.launch {
        container.settingsRepo.setAppAgentTokenNoticeAcknowledged(true)
    }

    fun setAppAgentIconGenConfig(
        enabled: Boolean,
        serviceId: String,
        modelId: String,
        styleHint: String
    ) = viewModelScope.launch {
        container.settingsRepo.setAppAgentIconGenConfig(enabled, serviceId, modelId, styleHint)
    }

    // Dedicated Video Agent Studio Actions & Settings

    fun selectVideoAgentConversation(id: String) {
        container.setCurrentVideoAgentConversationId(id)
    }

    fun createNewVideoAgentConversation() {
        viewModelScope.launch {
            container.createVideoAgentConversation()
        }
    }

    fun deleteVideoAgentConversation(id: String) {
        viewModelScope.launch {
            container.database.conversationDao().deleteById(id)
            container.database.memoryDao().deleteForConversation(id)
            container.videoAgentProjectManager.deleteProjectData(id)
            if (container.currentVideoAgentConversationId.value == id) {
                container.setCurrentVideoAgentConversationId(null)
            }
        }
    }

    fun setVideoAgentConversationProviderAndModel(connectionId: String, modelId: String) {
        viewModelScope.launch {
            val conv = currentVideoAgentConversation.value ?: container.createVideoAgentConversation()
            container.setConversationProviderAndModel(conv.id, connectionId, modelId)
        }
    }

    private fun activeConnectionForVideoAgentChat(): ProviderConnectionEntity? {
        val conv = currentVideoAgentConversation.value
        return connections.value.firstOrNull { it.id == conv?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
            ?: connections.value.firstOrNull()
    }

    fun sendVideoAgentMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        refreshCapabilities()
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        if (!container.permissionManager.areAllPermissionsGranted()) {
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }

        val activeConn = activeConnectionForVideoAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }

        viewModelScope.launch {
            if (!container.sttRepository.hasConfiguredSttService()) {
                _snackbarMessage.value = strings.videoAgentSttRequiredGateMessage
                return@launch
            }
            container.submitUserMessage(
                initialConvId = currentVideoAgentConversation.value?.id,
                trimmedInput = trimmed,
                attachedImages = emptyList(),
                fileHints = emptyList(),
                settingsSnapshot = settings.value,
                sessionType = ConversationEntity.SESSION_TYPE_VIDEO_AGENT,
                onConversationReady = { createdId -> container.setCurrentVideoAgentConversationId(createdId) },
                onSnackbar = { msg -> _snackbarMessage.value = msg }
            )
        }
    }

    fun retryFailedVideoAgentMessage(errorMessageId: String) {
        val convId = currentVideoAgentConversation.value?.id ?: return
        refreshCapabilities()
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        if (!container.permissionManager.areAllPermissionsGranted()) {
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val activeConn = activeConnectionForVideoAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }
        viewModelScope.launch {
            if (!container.sttRepository.hasConfiguredSttService()) {
                _snackbarMessage.value = strings.videoAgentSttRequiredGateMessage
                return@launch
            }
            container.retryFailedMessage(
                convId = convId,
                errorMessageId = errorMessageId,
                settingsSnapshot = settings.value,
                onSnackbar = { msg -> _snackbarMessage.value = msg }
            )
        }
    }

    fun resumeVideoAgentWithProviderModel(
        connectionId: String,
        modelId: String,
        errorMessageId: String? = null
    ) {
        val convId = currentVideoAgentConversation.value?.id ?: return
        refreshCapabilities()
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        if (!container.permissionManager.areAllPermissionsGranted()) {
            _snackbarMessage.value = strings.allPermissionsRequiredWarning
            return
        }
        val targetConn = connections.value.firstOrNull { it.id == connectionId }
        if (targetConn == null || !container.providerRepository.hasValidCredentials(targetConn)) {
            notifyMissingApiKey(targetConn?.displayName)
            return
        }
        viewModelScope.launch {
            if (!container.sttRepository.hasConfiguredSttService()) {
                _snackbarMessage.value = strings.videoAgentSttRequiredGateMessage
                return@launch
            }
            container.resumeWithProviderAndModel(
                convId = convId,
                connectionId = connectionId,
                modelId = modelId,
                errorMessageId = errorMessageId,
                settingsSnapshot = settings.value,
                onSnackbar = { msg -> _snackbarMessage.value = msg }
            )
        }
    }

    fun importVideoToActiveSession(uri: Uri) {
        viewModelScope.launch {
            val s = settings.value
            val conv = currentVideoAgentConversation.value ?: container.createVideoAgentConversation()
            container.videoAgentProjectManager.importVideoFromUri(conv.id, uri, s)
                .onSuccess { proj ->
                    val clip = proj.sourceClip
                    _snackbarMessage.value = if (clip != null) {
                        "${clip.fileName} (${clip.width}x${clip.height})"
                    } else {
                        "Video imported"
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
                }
        }
    }

    fun importAudioAsset(uri: Uri, titleOverride: String? = null) {
        viewModelScope.launch {
            container.videoAgentProjectManager.importAudioAssetFromUri(uri, titleOverride)
                .onSuccess { asset ->
                    _snackbarMessage.value = "${asset.title} (${asset.durationMs / 1000}s)"
                }
                .onFailure { err ->
                    _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
                }
        }
    }

    fun deleteOfflineVideoAsset(assetId: String) {
        viewModelScope.launch {
            container.videoAgentProjectManager.deleteOfflineAsset(assetId)
        }
    }

    fun renderCurrentTimelineToMp4() {
        val convId = currentVideoAgentConversation.value?.id ?: return
        if (videoRenderState.value is VideoRenderState.Rendering) return
        viewModelScope.launch {
            val s = settings.value
            val project = container.videoAgentProjectManager.loadOrCreateProject(convId, s)
            if (project.sourceClip == null) {
                _snackbarMessage.value = "Pick a source video first."
                return@launch
            }
            val outFile = File(
                container.videoAgentProjectManager.exportsDir(convId),
                "edited_${System.currentTimeMillis()}.mp4"
            )
            container.videoAgentProjectManager.setRenderState(VideoRenderState.Rendering(0f, "Starting MP4 render..."))
            val res = container.videoRenderEngine.renderProjectToMp4(
                project = project,
                outputMp4File = outFile,
                tempDir = container.videoAgentProjectManager.projectDir(convId)
            ) { progress, stage ->
                container.videoAgentProjectManager.setRenderState(VideoRenderState.Rendering(progress, stage))
            }
            res.onSuccess { renderedFile ->
                val updated = project.copy(lastRenderedPath = renderedFile.absolutePath)
                container.videoAgentProjectManager.saveProject(updated)
                val galleryPath = if (s.videoAgentAutoSaveToGallery) {
                    container.videoAgentProjectManager.saveRenderedVideoToGallery(renderedFile).getOrNull()
                } else null
                container.videoAgentProjectManager.setRenderState(
                    VideoRenderState.Completed(
                        outputFilePath = renderedFile.absolutePath,
                        durationMs = updated.computeOutputDurationMs(),
                        sizeBytes = renderedFile.length()
                    )
                )
                _snackbarMessage.value = if (!galleryPath.isNullOrBlank()) {
                    "MP4 rendered & saved: $galleryPath"
                } else {
                    "MP4 rendered (${renderedFile.length() / 1024} KB)"
                }
            }.onFailure { err ->
                val msg = localizedErrorMessage(err.localizedMessage, err)
                container.videoAgentProjectManager.setRenderState(VideoRenderState.Failed(msg))
                _snackbarMessage.value = msg
            }
        }
    }

    fun saveRenderedVideoToGallery() {
        val path = videoWorkspaceSummary.value.renderedOutputPath ?: return
        viewModelScope.launch {
            val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
            container.videoAgentProjectManager.saveRenderedVideoToGallery(File(path))
                .onSuccess { savedLabel ->
                    _snackbarMessage.value = "${strings.videoAgentSavedGalleryPrefix} $savedLabel"
                }
                .onFailure { err ->
                    _snackbarMessage.value = localizedErrorMessage(err.localizedMessage, err)
                }
        }
    }

    fun buildRenderedVideoShareIntent(): Intent? {
        val path = videoWorkspaceSummary.value.renderedOutputPath ?: return null
        return container.videoAgentProjectManager.buildShareIntent(File(path))
    }

    fun acknowledgeVideoAgentTokenNotice() = viewModelScope.launch {
        container.settingsRepo.setVideoAgentTokenNoticeAcknowledged(true)
    }

    fun resetVideoAgentTokenNotice() = viewModelScope.launch {
        container.settingsRepo.setVideoAgentTokenNoticeAcknowledged(false)
    }

    fun setVideoAgentLimits(maxSteps: Int, maxRetries: Int, toolTimeoutMs: Long) =
        viewModelScope.launch {
            container.settingsRepo.setVideoAgentLimits(maxSteps, maxRetries, toolTimeoutMs)
        }

    fun setVideoAgentTokenLimits(maxInput: Int, maxOutput: Int) =
        viewModelScope.launch {
            container.settingsRepo.setVideoAgentTokenLimits(maxInput, maxOutput)
        }

    fun setVideoAgentDefaults(
        resolution: String,
        subtitleStyle: String,
        autoDucking: Boolean,
        autoSaveToGallery: Boolean
    ) = viewModelScope.launch {
        container.settingsRepo.setVideoAgentDefaults(resolution, subtitleStyle, autoDucking, autoSaveToGallery)
    }

    fun setVideoAgentToolsConfig(
        webSearchEnabled: Boolean,
        imageGenEnabled: Boolean,
        imageGenServiceId: String,
        imageGenModelId: String
    ) = viewModelScope.launch {
        container.settingsRepo.setVideoAgentToolsConfig(
            webSearchEnabled,
            imageGenEnabled,
            imageGenServiceId,
            imageGenModelId
        )
    }

    fun setScreenAgentLimits(maxSteps: Int, maxRetries: Int, maxNodes: Int) =
        viewModelScope.launch {
            container.settingsRepo.setScreenAgentLimits(maxSteps, maxRetries, maxNodes)
        }

    fun setScreenAgentTokenLimits(maxInput: Int, maxOutput: Int) =
        viewModelScope.launch {
            container.settingsRepo.setScreenAgentTokenLimits(maxInput, maxOutput)
        }

    fun setScreenAgentBehavior(
        actionSettleMs: Long,
        autoMinimizeOverlay: Boolean,
        showCursorOverlay: Boolean,
        cursorMotionSpeed: String
    ) = viewModelScope.launch {
        container.settingsRepo.setScreenAgentBehavior(
            actionSettleMs = actionSettleMs,
            autoMinimizeOverlay = autoMinimizeOverlay,
            showCursorOverlay = showCursorOverlay,
            cursorMotionSpeed = cursorMotionSpeed
        )
    }

    // ==================== Study Agent ====================

    fun selectStudyAgentConversation(id: String) {
        container.setCurrentStudyAgentConversationId(id)
    }

    fun createNewStudyAgentConversation() {
        viewModelScope.launch {
            container.createStudyAgentConversation()
        }
    }

    fun deleteStudyAgentConversation(id: String) {
        viewModelScope.launch {
            container.database.conversationDao().deleteById(id)
            container.database.memoryDao().deleteForConversation(id)
            container.studyAssetRepository.deleteConversationWorkspace(id)
            if (container.currentStudyAgentConversationId.value == id) {
                container.setCurrentStudyAgentConversationId(null)
            }
        }
    }

    fun setStudyAgentConversationProviderAndModel(connectionId: String, modelId: String) {
        viewModelScope.launch {
            val conv = currentStudyAgentConversation.value ?: container.createStudyAgentConversation()
            container.setConversationProviderAndModel(conv.id, connectionId, modelId)
        }
    }

    private fun activeConnectionForStudyAgentChat(): ProviderConnectionEntity? {
        val conv = currentStudyAgentConversation.value
        return connections.value.firstOrNull { it.id == conv?.providerConnectionId }
            ?: connections.value.firstOrNull { it.isDefault }
            ?: connections.value.firstOrNull()
    }

    fun sendStudyAgentMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        refreshCapabilities()
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        val activeConn = activeConnectionForStudyAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }

        container.submitUserMessage(
            initialConvId = currentStudyAgentConversation.value?.id,
            trimmedInput = trimmed,
            attachedImages = emptyList(),
            fileHints = emptyList(),
            settingsSnapshot = settings.value,
            sessionType = ConversationEntity.SESSION_TYPE_STUDY_AGENT,
            onConversationReady = { createdId -> container.setCurrentStudyAgentConversationId(createdId) },
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun retryFailedStudyAgentMessage(errorMessageId: String) {
        val convId = currentStudyAgentConversation.value?.id ?: return
        refreshCapabilities()
        val activeConn = activeConnectionForStudyAgentChat()
        if (activeConn == null || !container.providerRepository.hasValidCredentials(activeConn)) {
            notifyMissingApiKey(activeConn?.displayName)
            return
        }
        container.retryFailedMessage(
            convId = convId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun resumeStudyAgentWithProviderModel(
        connectionId: String,
        modelId: String,
        errorMessageId: String? = null
    ) {
        val convId = currentStudyAgentConversation.value?.id ?: return
        refreshCapabilities()
        val targetConn = connections.value.firstOrNull { it.id == connectionId }
        if (targetConn == null || !container.providerRepository.hasValidCredentials(targetConn)) {
            notifyMissingApiKey(targetConn?.displayName)
            return
        }
        container.resumeWithProviderAndModel(
            convId = convId,
            connectionId = connectionId,
            modelId = modelId,
            errorMessageId = errorMessageId,
            settingsSnapshot = settings.value,
            onSnackbar = { msg -> _snackbarMessage.value = msg }
        )
    }

    fun importStudyAssetUri(uri: Uri) {
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        viewModelScope.launch {
            val conv = currentStudyAgentConversation.value ?: container.createStudyAgentConversation()
            val res = container.studyAssetRepository.importAssetFromUri(conv.id, uri)
            res.fold(
                onSuccess = { item ->
                    _snackbarMessage.value = if (item.isScannedOrEmpty) {
                        "${item.fileName} — ${strings.studyScannedWarning}"
                    } else {
                        "${strings.studyAssetUploadedPrefix}: ${item.fileName}"
                    }
                },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    _snackbarMessage.value = if (msg.startsWith("UNSUPPORTED_EXT:")) {
                        strings.studyUnsupportedExtError
                    } else {
                        msg.ifBlank { strings.studyAssetUploadFailed }
                    }
                }
            )
        }
    }

    fun deleteStudyAsset(assetId: String) {
        val convId = currentStudyAgentConversation.value?.id ?: return
        viewModelScope.launch {
            container.studyAssetRepository.deleteAsset(convId, assetId)
        }
    }

    fun submitStudyQuizScore(quizId: String, scorePercent: Int) {
        val convId = currentStudyAgentConversation.value?.id ?: return
        viewModelScope.launch {
            container.studyAssetRepository.updateQuizScore(convId, quizId, scorePercent)
        }
    }

    fun saveStudyArtifactToDevice(artifact: StudyOutputArtifact) {
        val strings = LocalizationRegistry.getStrings(AppLanguage.resolveEffective(settings.value.language))
        viewModelScope.launch {
            val res = container.studyAssetRepository.saveArtifactToDevice(artifact)
            res.fold(
                onSuccess = { count ->
                    _snackbarMessage.value = "${strings.studySavedToDeviceMsg} ($count)"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.message ?: strings.studySaveFailedMsg
                }
            )
        }
    }

    fun buildStudyShareIntent(filePaths: List<String>, chooserTitle: String): Intent? =
        container.studyAssetRepository.buildShareIntent(filePaths, chooserTitle)

    fun setStudyAgentLimits(maxSteps: Int, maxRetries: Int) =
        viewModelScope.launch {
            container.settingsRepo.setStudyAgentLimits(maxSteps, maxRetries)
        }

    fun setStudyAgentTokenLimits(maxInput: Int, maxOutput: Int) =
        viewModelScope.launch {
            container.settingsRepo.setStudyAgentTokenLimits(maxInput, maxOutput)
        }

    fun setStudyAgentDefaults(
        webSearchEnabled: Boolean,
        defaultTheme: String,
        defaultQuizCount: Int,
        autoSaveGallery: Boolean
    ) = viewModelScope.launch {
        container.settingsRepo.setStudyAgentDefaults(
            webSearchEnabled = webSearchEnabled,
            defaultTheme = defaultTheme,
            defaultQuizCount = defaultQuizCount,
            autoSaveGallery = autoSaveGallery
        )
    }

    override fun onCleared() {
        container.audioService.stopPlayback()
        super.onCleared()
    }
}

fun parseAvailableModels(json: String): List<String> {
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
}
