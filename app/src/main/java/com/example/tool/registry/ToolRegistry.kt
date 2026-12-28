package com.example.tool.registry

import android.content.Context
import com.example.ai.models.UnifiedToolSchema
import com.example.planning.LazyToolDiscovery
import com.example.planning.ToolCatalogEntry
import com.example.ai.providers.AudioGenerationService
import com.example.ai.providers.ImageGenerationRepository
import com.example.ai.providers.ProviderRepository
import com.example.ai.providers.SttRepository
import com.example.ai.providers.VisionAnalysisRepository
import com.example.data.db.ConversationDao
import com.example.data.db.GovernanceDao
import com.example.data.db.MemoryDao
import com.example.data.db.TaskDao
import com.example.file.CodingProjectRepository
import com.example.file.FileAccessRepository
import com.example.permission.PermissionManager
import com.example.research.WebViewResearchEngine
import com.example.settings.SettingsPreferencesRepository
import com.example.tool.engine.AgentTool
import com.example.tool.engine.ToolLifecycleStatus
import com.example.tool.engine.ToolManifest
import com.example.appagent.AppAgentProjectManager
import com.example.tool.impl.ACCESSIBILITY_SCOPED_TOOL_IDS
import com.example.tool.impl.APP_AGENT_ALLOWED_TOOL_IDS
import com.example.tool.impl.APP_AGENT_ONLY_TOOL_IDS
import com.example.tool.impl.APP_AGENT_WEB_TOOL_IDS
import com.example.tool.impl.AgentTerminalEngine
import com.example.tool.impl.CODING_STUDIO_SCOPED_TOOL_IDS
import com.example.tool.impl.GroundedSearchExecutor
import com.example.tool.impl.VIDEO_AGENT_ALLOWED_TOOL_IDS
import com.example.tool.impl.VIDEO_AGENT_ONLY_TOOL_IDS
import com.example.tool.impl.VIDEO_AGENT_WEB_TOOL_IDS
import com.example.tool.impl.buildAppAgentTools
import com.example.tool.impl.buildCodingProjectTools
import com.example.tool.impl.buildCompanionActionTools
import com.example.tool.impl.buildDeviceAppIntegrationTools
import com.example.tool.impl.buildDeviceNetworkCalcTools
import com.example.tool.impl.buildFileAndArchiveTools
import com.example.tool.impl.buildMediaDocMemoryScheduleTools
import com.example.tool.impl.buildNetworkAndAiTools
import com.example.tool.impl.buildScreenAgentTools
import com.example.tool.impl.buildTerminalTools
import com.example.studyagent.StudyAssetRepository
import com.example.studyagent.StudyGraphicRenderer
import com.example.tool.impl.STUDY_AGENT_ALLOWED_TOOL_IDS
import com.example.tool.impl.STUDY_AGENT_ONLY_TOOL_IDS
import com.example.tool.impl.STUDY_AGENT_WEB_TOOL_IDS
import com.example.tool.impl.buildStudyAgentTools
import com.example.tool.impl.buildVideoAgentTools
import com.example.tool.impl.buildWebResearchTools
import com.example.videoagent.VideoAgentProjectManager
import com.example.videoagent.VideoAnalysisEngine
import com.example.videoagent.VideoEditingPlaybookRepository
import com.example.videoagent.VideoRenderEngine

class ToolRegistry(
    appContext: Context,
    fileRepo: FileAccessRepository,
    webEngine: WebViewResearchEngine,
    permissionManager: PermissionManager,
    settingsRepo: SettingsPreferencesRepository,
    memoryDao: MemoryDao,
    conversationDao: ConversationDao,
    governanceDao: GovernanceDao,
    audioService: AudioGenerationService,
    groundedSearchExecutor: GroundedSearchExecutor? = null,
    taskDao: TaskDao? = null,
    val codingProjectRepo: CodingProjectRepository = CodingProjectRepository(fileRepo),
    val terminalEngine: AgentTerminalEngine = AgentTerminalEngine(fileRepo, appContext),
    providerRepository: ProviderRepository? = null,
    imageGenRepository: ImageGenerationRepository? = null,
    val appAgentProjectManager: AppAgentProjectManager = AppAgentProjectManager(appContext, codingProjectRepo, terminalEngine),
    sttRepository: SttRepository? = null,
    val videoAnalysisEngine: VideoAnalysisEngine = VideoAnalysisEngine(),
    val videoRenderEngine: VideoRenderEngine = VideoRenderEngine(appContext, videoAnalysisEngine),
    val videoAgentProjectManager: VideoAgentProjectManager = VideoAgentProjectManager(appContext, videoAnalysisEngine),
    visionAnalysisRepository: VisionAnalysisRepository? = null,
    val studyAssetRepository: StudyAssetRepository = StudyAssetRepository(appContext),
    val studyGraphicRenderer: StudyGraphicRenderer = StudyGraphicRenderer(appContext)
) {
    private val toolsMap: LinkedHashMap<String, AgentTool> = linkedMapOf()
    val videoPlaybookRepository: VideoEditingPlaybookRepository = VideoEditingPlaybookRepository(appContext.assets)

    init {
        val all = buildList {
            addAll(buildCodingProjectTools(codingProjectRepo))
            addAll(buildAppAgentTools(appAgentProjectManager, imageGenRepository, providerRepository, settingsRepo))
            addAll(buildFileAndArchiveTools(fileRepo, taskDao))
            addAll(buildWebResearchTools(webEngine, settingsRepo, groundedSearchExecutor))
            addAll(buildDeviceNetworkCalcTools(appContext, permissionManager, fileRepo))
            addAll(buildDeviceAppIntegrationTools(appContext, fileRepo))
            addAll(buildCompanionActionTools(appContext, fileRepo, governanceDao))
            addAll(buildNetworkAndAiTools(fileRepo, providerRepository, imageGenRepository))
            addAll(buildTerminalTools(terminalEngine, fileRepo))
            addAll(buildScreenAgentTools())
            if (sttRepository != null) {
                addAll(
                    buildVideoAgentTools(
                        projectManager = videoAgentProjectManager,
                        analysisEngine = videoAnalysisEngine,
                        renderEngine = videoRenderEngine,
                        sttRepository = sttRepository,
                        imageGenRepository = imageGenRepository,
                        settingsRepo = settingsRepo,
                        visionRepository = visionAnalysisRepository,
                        playbookRepository = videoPlaybookRepository
                    )
                )
            }
            addAll(
                buildStudyAgentTools(
                    assetRepo = studyAssetRepository,
                    renderer = studyGraphicRenderer,
                    settingsRepo = settingsRepo
                )
            )
            addAll(
                buildMediaDocMemoryScheduleTools(
                    appContext = appContext,
                    fileRepo = fileRepo,
                    memoryDao = memoryDao,
                    conversationDao = conversationDao,
                    governanceDao = governanceDao,
                    audioService = audioService,
                    toolCatalogProvider = { getAllManifests() }
                )
            )
        }
        all.forEach { tool ->
            toolsMap[tool.manifest.toolId] = tool
        }
    }

    fun getAllManifests(
        includeAppAgent: Boolean = false,
        includeVideoAgent: Boolean = false,
        includeStudyAgent: Boolean = false
    ): List<ToolManifest> =
        toolsMap.values
            .map { it.manifest }
            .filter {
                (includeAppAgent || it.toolId !in APP_AGENT_ONLY_TOOL_IDS) &&
                    (includeVideoAgent || it.toolId !in VIDEO_AGENT_ONLY_TOOL_IDS) &&
                    (includeStudyAgent || it.toolId !in STUDY_AGENT_ONLY_TOOL_IDS)
            }

    fun getTool(toolId: String): AgentTool? = toolsMap[toolId]

    fun getCallableTools(
        disabledToolIds: Set<String>,
        includeCodingStudioTools: Boolean = false,
        includeAccessibilityTools: Boolean = false,
        isAppAgentMode: Boolean = false,
        appAgentTerminalEnabled: Boolean = true,
        appAgentWebSearchEnabled: Boolean = true,
        appAgentIconGenEnabled: Boolean = true,
        isVideoAgentMode: Boolean = false,
        videoAgentWebSearchEnabled: Boolean = true,
        videoAgentImageGenEnabled: Boolean = true,
        isStudyAgentMode: Boolean = false,
        studyAgentWebSearchEnabled: Boolean = true
    ): List<AgentTool> {
        return toolsMap.values.filter { tool ->
            val id = tool.manifest.toolId
            val st = tool.manifest.lifecycleStatus
            val activeLifecycle = (st == ToolLifecycleStatus.ACTIVE || st == ToolLifecycleStatus.BETA)
            val enabledByUser = id !in disabledToolIds
            when {
                isStudyAgentMode -> {
                    val allowed = id in STUDY_AGENT_ALLOWED_TOOL_IDS
                    val webOk = studyAgentWebSearchEnabled || id !in STUDY_AGENT_WEB_TOOL_IDS
                    activeLifecycle && enabledByUser && allowed && webOk
                }
                isVideoAgentMode -> {
                    val allowed = id in VIDEO_AGENT_ALLOWED_TOOL_IDS
                    val webOk = videoAgentWebSearchEnabled || id !in VIDEO_AGENT_WEB_TOOL_IDS
                    val imgOk = videoAgentImageGenEnabled || id != "video_generate_overlay_image"
                    activeLifecycle && enabledByUser && allowed && webOk && imgOk
                }
                isAppAgentMode -> {
                    val allowed = id in APP_AGENT_ALLOWED_TOOL_IDS
                    val terminalOk = appAgentTerminalEnabled || id != "terminal_exec"
                    val webOk = appAgentWebSearchEnabled || id !in APP_AGENT_WEB_TOOL_IDS
                    val iconGenOk = appAgentIconGenEnabled || (id != "app_generate_app_icon" && id != "app_generate_image")
                    val studioVisible = includeCodingStudioTools || id !in CODING_STUDIO_SCOPED_TOOL_IDS
                    activeLifecycle && enabledByUser && allowed && terminalOk && webOk && iconGenOk && studioVisible
                }
                else -> {
                    val nonAppAgentOnly = id !in APP_AGENT_ONLY_TOOL_IDS
                    val nonVideoAgentOnly = id !in VIDEO_AGENT_ONLY_TOOL_IDS
                    val nonStudyAgentOnly = id !in STUDY_AGENT_ONLY_TOOL_IDS
                    val studioVisible = includeCodingStudioTools || id !in CODING_STUDIO_SCOPED_TOOL_IDS
                    val accessibilityVisible = includeAccessibilityTools || id !in ACCESSIBILITY_SCOPED_TOOL_IDS
                    activeLifecycle && enabledByUser && nonAppAgentOnly && nonVideoAgentOnly && nonStudyAgentOnly && studioVisible && accessibilityVisible
                }
            }
        }
    }

    fun toUnifiedSchemas(
        disabledToolIds: Set<String>,
        includeCodingStudioTools: Boolean = false,
        includeAccessibilityTools: Boolean = false,
        isAppAgentMode: Boolean = false,
        appAgentTerminalEnabled: Boolean = true,
        appAgentWebSearchEnabled: Boolean = true,
        appAgentIconGenEnabled: Boolean = true,
        isVideoAgentMode: Boolean = false,
        videoAgentWebSearchEnabled: Boolean = true,
        videoAgentImageGenEnabled: Boolean = true,
        isStudyAgentMode: Boolean = false,
        studyAgentWebSearchEnabled: Boolean = true
    ): List<UnifiedToolSchema> {
        return getCallableTools(
            disabledToolIds = disabledToolIds,
            includeCodingStudioTools = includeCodingStudioTools,
            includeAccessibilityTools = includeAccessibilityTools,
            isAppAgentMode = isAppAgentMode,
            appAgentTerminalEnabled = appAgentTerminalEnabled,
            appAgentWebSearchEnabled = appAgentWebSearchEnabled,
            appAgentIconGenEnabled = appAgentIconGenEnabled,
            isVideoAgentMode = isVideoAgentMode,
            videoAgentWebSearchEnabled = videoAgentWebSearchEnabled,
            videoAgentImageGenEnabled = videoAgentImageGenEnabled,
            isStudyAgentMode = isStudyAgentMode,
            studyAgentWebSearchEnabled = studyAgentWebSearchEnabled
        ).map { tool ->
            UnifiedToolSchema(
                toolId = tool.manifest.toolId,
                description = tool.manifest.description,
                parametersJsonSchema = tool.manifest.inputSchema
            )
        }
    }

    fun toCatalogEntries(
        disabledToolIds: Set<String>,
        includeCodingStudioTools: Boolean = false,
        includeGoogleSearch: Boolean = true,
        includeAccessibilityTools: Boolean = false,
        isAppAgentMode: Boolean = false,
        appAgentTerminalEnabled: Boolean = true,
        appAgentWebSearchEnabled: Boolean = true,
        appAgentIconGenEnabled: Boolean = true,
        isVideoAgentMode: Boolean = false,
        videoAgentWebSearchEnabled: Boolean = true,
        videoAgentImageGenEnabled: Boolean = true,
        isStudyAgentMode: Boolean = false,
        studyAgentWebSearchEnabled: Boolean = true
    ): List<ToolCatalogEntry> {
        return getCallableTools(
            disabledToolIds = disabledToolIds,
            includeCodingStudioTools = includeCodingStudioTools,
            includeAccessibilityTools = includeAccessibilityTools,
            isAppAgentMode = isAppAgentMode,
            appAgentTerminalEnabled = appAgentTerminalEnabled,
            appAgentWebSearchEnabled = appAgentWebSearchEnabled,
            appAgentIconGenEnabled = appAgentIconGenEnabled,
            isVideoAgentMode = isVideoAgentMode,
            videoAgentWebSearchEnabled = videoAgentWebSearchEnabled,
            videoAgentImageGenEnabled = videoAgentImageGenEnabled,
            isStudyAgentMode = isStudyAgentMode,
            studyAgentWebSearchEnabled = studyAgentWebSearchEnabled
        )
            .filter { (!isAppAgentMode && !isVideoAgentMode && !isStudyAgentMode && includeGoogleSearch) || it.manifest.toolId != "google_web_search" }
            .map { tool ->
                val m = tool.manifest
                ToolCatalogEntry(
                    toolId = m.toolId,
                    displayName = m.displayName,
                    category = m.category.name,
                    riskLevel = m.riskLevel.name,
                    shortSummary = LazyToolDiscovery.shortSummaryFor(m.toolId, m.description),
                    fullDescription = m.description,
                    parametersSchemaJson = m.inputSchema.toString(),
                    requiredPermissions = m.requiredAndroidPermissions,
                    knownLimitations = m.knownLimitations
                )
            }
    }

    fun getCodingStudioLockedEntries(disabledToolIds: Set<String>): List<ToolCatalogEntry> {
        return toolsMap.values
            .filter { tool ->
                val st = tool.manifest.lifecycleStatus
                val activeLifecycle = (st == ToolLifecycleStatus.ACTIVE || st == ToolLifecycleStatus.BETA)
                activeLifecycle &&
                    tool.manifest.toolId !in disabledToolIds &&
                    tool.manifest.toolId in CODING_STUDIO_SCOPED_TOOL_IDS
            }
            .map { tool ->
                val m = tool.manifest
                ToolCatalogEntry(
                    toolId = m.toolId,
                    displayName = m.displayName,
                    category = m.category.name,
                    riskLevel = m.riskLevel.name,
                    shortSummary = LazyToolDiscovery.shortSummaryFor(m.toolId, m.description),
                    fullDescription = m.description,
                    parametersSchemaJson = m.inputSchema.toString(),
                    requiredPermissions = m.requiredAndroidPermissions,
                    knownLimitations = m.knownLimitations
                )
            }
    }
}
