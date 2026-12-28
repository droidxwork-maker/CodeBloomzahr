package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.annotation.DrawableRes
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.accessibility.AgentOverlayMode
import com.example.ai.models.CapabilityRegistry
import com.example.ai.models.ModelCapabilities
import com.example.ai.models.ProviderType
import com.example.ai.providers.ImageServiceType
import com.example.ai.providers.SttServiceType
import com.example.ai.providers.VisionServiceType
import com.example.data.db.ImageServiceEntity
import com.example.data.db.ProviderConnectionEntity
import com.example.data.db.SttServiceEntity
import com.example.data.db.UsageLedgerEntity
import com.example.data.db.VisionServiceEntity
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.permission.CapabilityPermissionStatus
import com.example.settings.AgentSettingsState
import com.example.settings.ApprovalMode
import com.example.tool.engine.ToolManifest
import com.example.ui.components.AddEditImageServiceDialog
import com.example.ui.components.AddEditProviderDialog
import com.example.ui.components.AddEditSttServiceDialog
import com.example.ui.components.AddEditVisionServiceDialog
import com.example.ui.components.rememberFullStorageAccessLauncher
import com.example.ui.theme.FontScalePreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.ThemeMode

private data class HubCategorySpec(
    val category: SettingsCategory,
    val icon: ImageVector,
    @DrawableRes val iconDrawableRes: Int? = null,
    val accent: Color,
    val title: String,
    val subtitle: String,
    val badgeText: String? = null,
    val badgeIsWarning: Boolean = false,
    val searchKeywords: String
)

@Composable
fun SettingsScreen(
    settings: AgentSettingsState,
    connections: List<ProviderConnectionEntity>,
    providerTestStatus: Map<String, String>,
    tokenValidationError: String?,
    usageLedger: List<UsageLedgerEntity>,
    capabilities: List<CapabilityPermissionStatus>,
    allTools: List<ToolManifest>,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetFontScale: (FontScalePreset) -> Unit,
    onSetAnimations: (Boolean) -> Unit,
    onSaveProvider: (String?, ProviderType, String, String?, String, String, String, Boolean, String) -> Unit,
    onSetDefaultProvider: (String) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onTestProvider: (String) -> Unit,
    onRefreshProviderModels: (String) -> Unit,
    onSaveTokenLimits: (Int, Int) -> Boolean,
    onClearTokenError: () -> Unit,
    onSetAutoSummarize: (Boolean) -> Unit,
    onClearUsageLedger: () -> Unit = {},
    onSetApprovalMode: (ApprovalMode) -> Unit,
    onSetAgentLimits: (Int, Int, Boolean) -> Unit,
    onSetLongTermMemory: (Boolean) -> Unit,
    onSetToolEnabled: (String, Boolean) -> Unit,
    onSetToolTrusted: (String, Boolean) -> Unit,
    onSetGoogleSearchGrounding: (Boolean) -> Unit,
    onSetWebResearchSettings: (Boolean, String, Int) -> Unit,
    onClearResearchCache: () -> Unit,
    onSetNotificationSettings: (Boolean, Boolean, Boolean) -> Unit,
    onBuildAllFilesAccessIntent: () -> Intent,
    onRefreshCapabilities: () -> Unit,
    onSetRecoveryPreferences: (Boolean, Boolean) -> Unit = { _, _ -> },
    imageServices: List<ImageServiceEntity> = emptyList(),
    imageServiceTestStatus: Map<String, String> = emptyMap(),
    pollinationsActiveModel: String = "flux",
    preferPollinationsDefault: Boolean = false,
    onSaveImageService: (String?, ImageServiceType, String, String?, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetDefaultImageService: (String) -> Unit = {},
    onDeleteImageService: (String) -> Unit = {},
    onTestImageService: (String) -> Unit = {},
    onRefreshImageServiceModels: (String) -> Unit = {},
    onSetAppAgentLimits: (Int, Int, Int, Long) -> Unit = { _, _, _, _ -> },
    onSetAppAgentTokenLimits: (Int, Int) -> Unit = { _, _ -> },
    onSetAppAgentBuildDefaults: (Int, Int, String, String) -> Unit = { _, _, _, _ -> },
    onSetAppAgentToggles: (Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onSetAppAgentIconGenConfig: (Boolean, String, String, String) -> Unit = { _, _, _, _ -> },
    sttServices: List<SttServiceEntity> = emptyList(),
    sttServiceTestStatus: Map<String, String> = emptyMap(),
    hasConfiguredSttService: Boolean = false,
    onSaveSttService: (String?, SttServiceType, String, String?, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetDefaultSttService: (String) -> Unit = {},
    onDeleteSttService: (String) -> Unit = {},
    onTestSttService: (String) -> Unit = {},
    onRefreshSttServiceModels: (String) -> Unit = {},
    visionServices: List<VisionServiceEntity> = emptyList(),
    visionServiceTestStatus: Map<String, String> = emptyMap(),
    onSaveVisionService: (String?, VisionServiceType, String, String?, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetDefaultVisionService: (String) -> Unit = {},
    onDeleteVisionService: (String) -> Unit = {},
    onTestVisionService: (String) -> Unit = {},
    onSetVideoAgentLimits: (Int, Int, Long) -> Unit = { _, _, _ -> },
    onSetVideoAgentTokenLimits: (Int, Int) -> Unit = { _, _ -> },
    onSetVideoAgentDefaults: (String, String, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onSetVideoAgentToolsConfig: (Boolean, Boolean, String, String) -> Unit = { _, _, _, _ -> },
    onResetVideoAgentTokenNotice: () -> Unit = {},
    isAccessibilityEnabled: Boolean = false,
    isAccessibilityConnected: Boolean = false,
    overlayMode: AgentOverlayMode = AgentOverlayMode.INACTIVE,
    onBuildAccessibilitySettingsIntent: () -> Intent = { Intent() },
    onBuildAppDetailsSettingsIntent: () -> Intent = { Intent() },
    onSetScreenAgentLimits: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onSetScreenAgentTokenLimits: (Int, Int) -> Unit = { _, _ -> },
    onSetScreenAgentBehavior: (Long, Boolean, Boolean, String) -> Unit = { _, _, _, _ -> },
    onSetStudyAgentLimits: (Int, Int) -> Unit = { _, _ -> },
    onSetStudyAgentTokenLimits: (Int, Int) -> Unit = { _, _ -> },
    onSetStudyAgentDefaults: (Boolean, String, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onShowSnackbar: (String) -> Unit = {},
    requestedCategory: SettingsCategory? = null,
    onConsumeRequestedCategory: () -> Unit = {},
    onAppAgentComingSoonClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    var selectedCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val handleSelectCategory: (SettingsCategory) -> Unit = { cat ->
        if (cat == SettingsCategory.APP_AGENT && com.example.ui.components.APP_BUILDER_COMING_SOON && onAppAgentComingSoonClick != null) {
            onAppAgentComingSoonClick()
        } else {
            selectedCategory = cat
        }
    }
    LaunchedEffect(requestedCategory) {
        if (requestedCategory != null) {
            handleSelectCategory(requestedCategory)
            onConsumeRequestedCategory()
        }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var showProviderDialog by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<ProviderConnectionEntity?>(null) }
    var showImageServiceDialog by remember { mutableStateOf(false) }
    var editingImageService by remember { mutableStateOf<ImageServiceEntity?>(null) }
    var showSttServiceDialog by remember { mutableStateOf(false) }
    var editingSttService by remember { mutableStateOf<SttServiceEntity?>(null) }
    var showVisionServiceDialog by remember { mutableStateOf(false) }
    var editingVisionService by remember { mutableStateOf<VisionServiceEntity?>(null) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSearchEngineSheet by remember { mutableStateOf(false) }
    var showMaxResultsSheet by remember { mutableStateOf(false) }

    val activeConn = connections.firstOrNull { it.isDefault } ?: connections.firstOrNull()
    val activeType = activeConn?.providerType?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() } ?: ProviderType.GEMINI_KEY
    val activeCaps = CapabilityRegistry.resolve(activeType, activeConn?.defaultModelId ?: "gemini-2.5-flash")

    val launchFullStorageAccess = rememberFullStorageAccessLauncher(
        buildIntent = onBuildAllFilesAccessIntent,
        onPermissionResult = onRefreshCapabilities
    )
    val runtimePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        onRefreshCapabilities()
    }

    val currentLanguageName = if (settings.language == AppLanguage.SYSTEM_DEFAULT) {
        AppLanguage.detectDeviceLanguage().nativeLabel
    } else {
        settings.language.nativeLabel
    }
    val themeName = when (settings.themeMode) {
        ThemeMode.LIGHT -> strings.themeLight
        ThemeMode.DARK -> strings.themeDark
        ThemeMode.SYSTEM -> strings.themeSystem
    }
    val approvalTitle = when (settings.approvalMode) {
        ApprovalMode.ASK_EVERY_TIME -> strings.approvalAskEveryTime
        ApprovalMode.TRUSTED_OPERATIONS -> strings.approvalTrustedOps
        ApprovalMode.CUSTOM_POLICY -> strings.approvalCustomPolicy
    }
    val grantedPermsCount = capabilities.count { it.isGranted }
    val enabledToolsCount = allTools.count { it.toolId !in settings.disabledToolIds }
    val providerNeedsSetup = activeConn == null ||
        activeConn.connectionStatus == "NOT_CONFIGURED" ||
        activeConn.baseUrl.isBlank()

    val usageGrandTotal = remember(usageLedger) {
        usageLedger.sumOf { maxOf(it.totalTokens.toLong(), it.inputTokens.toLong() + it.outputTokens.toLong()) }
    }

    val coreGroup = listOf(
        HubCategorySpec(
            category = SettingsCategory.AI_PROVIDERS,
            icon = Icons.Default.Hub,
            accent = MaterialTheme.colorScheme.primary,
            title = strings.settingsAiProviders,
            subtitle = activeConn?.let { "${it.displayName} • ${it.defaultModelId}" } ?: strings.providerNotConfigured,
            badgeText = "${connections.size}",
            badgeIsWarning = providerNeedsSetup || !hasConfiguredSttService,
            searchKeywords = "ai provider api key gemini openai anthropic mistral groq custom url model image generation pollinations flux dall-e stt speech to text whisper تشخیص گفتار زیرنویس تصویر عکس"
        ),
        HubCategorySpec(
            category = SettingsCategory.TOKEN_CONTEXT,
            icon = Icons.Default.Speed,
            accent = agentColors.info,
            title = strings.settingsTokenContext,
            subtitle = "${strings.maxInputTokens}: ${settings.maxInputTokens} • ${strings.maxOutputTokens}: ${settings.maxOutputTokens}",
            badgeText = if (usageGrandTotal > 0L) formatCompactTokens(usageGrandTotal) else "${activeCaps.contextWindow / 1000}K",
            searchKeywords = "token context input output usage ledger cost dashboard chart مصرف توکن نمودار داشبورد"
        ),
        HubCategorySpec(
            category = SettingsCategory.AGENT_MEMORY,
            icon = Icons.Default.Psychology,
            accent = agentColors.warning,
            title = "${strings.settingsAgentBehavior} • ${strings.settingsMemory}",
            subtitle = approvalTitle,
            searchKeywords = "agent approval memory parallel retry failover resume max steps tasks limit مراحل تسک تلاش مجدد"
        )
    )

    val screenReady = isAccessibilityEnabled && isAccessibilityConnected
    val screenActive = overlayMode == AgentOverlayMode.ACTIVE_EXPANDED ||
        overlayMode == AgentOverlayMode.ACTIVE_MINIMIZED

    val agentsGroup = listOf(
        HubCategorySpec(
            category = SettingsCategory.SCREEN_AGENT,
            icon = Icons.Default.Psychology,
            iconDrawableRes = R.drawable.img_agent_screen_1797370006755,
            accent = MaterialTheme.colorScheme.secondary,
            title = strings.settingsScreenAgentTitle,
            subtitle = "${settings.screenAgentMaxSteps} steps • ${settings.screenAgentActionSettleMs}ms • ${settings.screenAgentMaxNodes} nodes",
            badgeText = when {
                screenActive -> strings.agentsHubActiveBadge
                screenReady -> strings.agentsHubReadyBadge
                else -> strings.agentsHubNeedsSetupBadge
            },
            badgeIsWarning = !screenReady && !screenActive,
            searchKeywords = "screen control agent accessibility cursor mouse overlay steps nodes settle delay کنترل صفحه نشانگر ماوس دسترسی‌پذیری"
        ),
        HubCategorySpec(
            category = SettingsCategory.APP_AGENT,
            icon = Icons.Default.Android,
            iconDrawableRes = R.drawable.img_agent_app_builder_1797370008179,
            accent = if (com.example.ui.components.APP_BUILDER_COMING_SOON) agentColors.warning else MaterialTheme.colorScheme.primary,
            title = strings.settingsAppAgentTitle,
            subtitle = if (com.example.ui.components.APP_BUILDER_COMING_SOON) {
                strings.appBuilderComingSoonPill
            } else {
                "${settings.appAgentDefaultJavaVersion.replace('_', ' ')} • SDK ${settings.appAgentDefaultMinSdk}–${settings.appAgentDefaultTargetSdk}"
            },
            badgeText = if (com.example.ui.components.APP_BUILDER_COMING_SOON) strings.comingSoonBadge else settings.appAgentDefaultBuildVariant,
            badgeIsWarning = com.example.ui.components.APP_BUILDER_COMING_SOON,
            searchKeywords = "app agent studio android apk java xml sdk build d8 aapt2 icon image generator آیکون تصویر اپ ساز اندروید به زودی coming soon"
        ),
        HubCategorySpec(
            category = SettingsCategory.VIDEO_AGENT,
            icon = Icons.Default.MovieCreation,
            iconDrawableRes = R.drawable.img_agent_video_1797597612837,
            accent = MaterialTheme.colorScheme.tertiary,
            title = strings.settingsVideoAgentTitle,
            subtitle = "${settings.videoAgentDefaultResolution} • ${settings.videoAgentMaxSteps} steps • ${if (hasConfiguredSttService) "STT OK" else "STT !"}",
            badgeText = settings.videoAgentDefaultResolution,
            badgeIsWarning = !hasConfiguredSttService,
            searchKeywords = "video agent editor subtitles stt music ducking overlays mp4 render 1080p 720p ویدیو ایجنت زیرنویس تدوین"
        ),
        HubCategorySpec(
            category = SettingsCategory.STUDY_AGENT,
            icon = Icons.Default.School,
            iconDrawableRes = R.drawable.img_agent_study_1798490141818,
            accent = agentColors.info,
            title = strings.settingsStudyAgentTitle,
            subtitle = "${settings.studyAgentDefaultTheme} • ${settings.studyAgentMaxSteps} steps • ${if (settings.studyAgentWebSearchEnabled) "Web OK" else "Offline"}",
            badgeText = settings.studyAgentDefaultTheme,
            badgeIsWarning = false,
            searchKeywords = "study agent pdf pdfbox quiz cards summary notes flashcards مطالعه جزوه آزمون کارت گرافیکی"
        )
    )

    val systemGroup = listOf(
        HubCategorySpec(
            category = SettingsCategory.WEB_RESEARCH,
            icon = Icons.Default.TravelExplore,
            accent = MaterialTheme.colorScheme.secondary,
            title = strings.settingsWebResearch,
            subtitle = "${settings.preferredSearchEngine.replaceFirstChar { it.uppercase() }} • ${settings.maxSearchResults}",
            searchKeywords = "web search duckduckgo bing google grounding webview cache"
        ),
        HubCategorySpec(
            category = SettingsCategory.TOOLS,
            icon = Icons.Default.Build,
            accent = agentColors.verified,
            title = strings.settingsTools,
            subtitle = allTools.take(3).joinToString(" • ") { it.displayName },
            badgeText = "$enabledToolsCount/${allTools.size}",
            searchKeywords = "tools terminal archive file media enable disable"
        ),
        HubCategorySpec(
            category = SettingsCategory.PERMISSIONS_NOTIFICATIONS,
            icon = Icons.Default.Security,
            accent = if (grantedPermsCount == capabilities.size) agentColors.verified else agentColors.warning,
            title = "${strings.settingsPermissionsSecurity} • ${strings.settingsNotifications}",
            subtitle = "${strings.permissionsProgressLabel}: $grantedPermsCount/${capabilities.size}",
            badgeText = "$grantedPermsCount/${capabilities.size}",
            badgeIsWarning = grantedPermsCount < capabilities.size,
            searchKeywords = "permissions storage camera notifications alerts"
        )
    )

    val personalGroup = listOf(
        HubCategorySpec(
            category = SettingsCategory.APPEARANCE,
            icon = Icons.Default.Palette,
            accent = MaterialTheme.colorScheme.secondary,
            title = strings.settingsAppearanceTitle,
            subtitle = "$currentLanguageName • $themeName",
            badgeText = currentLanguageName,
            searchKeywords = "language فارسی english arabic theme dark light font size animation"
        ),
        HubCategorySpec(
            category = SettingsCategory.ABOUT,
            icon = Icons.Default.Info,
            accent = MaterialTheme.colorScheme.primary,
            title = strings.settingsAbout,
            subtitle = "${strings.appName} • v1.0",
            searchKeywords = "about version developer رضا زنده‌دل"
        )
    )

    val categoryTitles = remember(strings) {
        mapOf(
            SettingsCategory.AI_PROVIDERS to strings.settingsAiProviders,
            SettingsCategory.APPEARANCE to strings.settingsAppearanceTitle,
            SettingsCategory.TOKEN_CONTEXT to strings.settingsTokenContext,
            SettingsCategory.AGENT_MEMORY to "${strings.settingsAgentBehavior} • ${strings.settingsMemory}",
            SettingsCategory.WEB_RESEARCH to strings.settingsWebResearch,
            SettingsCategory.TOOLS to strings.settingsTools,
            SettingsCategory.SCREEN_AGENT to strings.settingsScreenAgentTitle,
            SettingsCategory.APP_AGENT to strings.settingsAppAgentTitle,
            SettingsCategory.VIDEO_AGENT to strings.settingsVideoAgentTitle,
            SettingsCategory.STUDY_AGENT to strings.settingsStudyAgentTitle,
            SettingsCategory.PERMISSIONS_NOTIFICATIONS to "${strings.settingsPermissionsSecurity} • ${strings.settingsNotifications}",
            SettingsCategory.ABOUT to strings.settingsAbout
        )
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompactPhone = maxWidth < 360.dp
        val isSplitPane = maxWidth >= 680.dp
        val horizontalPad = if (isCompactPhone) 12.dp else 16.dp

        if (!isSplitPane && selectedCategory != null) {
            BackHandler {
                selectedCategory = null
            }
        }

        val renderCategoryDetail: @Composable (SettingsCategory) -> Unit = { cat ->
            SettingsCategoryDetailContent(
                category = cat,
                settings = settings,
                connections = connections,
                providerTestStatus = providerTestStatus,
                imageServices = imageServices,
                imageServiceTestStatus = imageServiceTestStatus,
                pollinationsActiveModel = pollinationsActiveModel,
                preferPollinationsDefault = preferPollinationsDefault,
                activeCaps = activeCaps,
                tokenValidationError = tokenValidationError,
                usageLedger = usageLedger,
                capabilities = capabilities,
                allTools = allTools,
                onAddProvider = {
                    editingProvider = null
                    showProviderDialog = true
                },
                onEditProvider = { conn ->
                    editingProvider = conn
                    showProviderDialog = true
                },
                onSetDefaultProvider = onSetDefaultProvider,
                onDeleteProvider = onDeleteProvider,
                onTestProvider = onTestProvider,
                onRefreshProviderModels = onRefreshProviderModels,
                onAddImageService = {
                    editingImageService = null
                    showImageServiceDialog = true
                },
                onEditImageService = { svc ->
                    editingImageService = svc
                    showImageServiceDialog = true
                },
                onSetDefaultImageService = onSetDefaultImageService,
                onDeleteImageService = onDeleteImageService,
                onTestImageService = onTestImageService,
                onRefreshImageServiceModels = onRefreshImageServiceModels,
                onOpenLanguagePicker = { showLanguageSheet = true },
                onSetThemeMode = onSetThemeMode,
                onSetFontScale = onSetFontScale,
                onSetAnimations = onSetAnimations,
                onSaveTokenLimits = onSaveTokenLimits,
                onClearTokenError = onClearTokenError,
                onSetAutoSummarize = onSetAutoSummarize,
                onClearUsageLedger = onClearUsageLedger,
                onSetApprovalMode = onSetApprovalMode,
                onSetAgentLimits = onSetAgentLimits,
                onSetRecoveryPreferences = onSetRecoveryPreferences,
                onSetLongTermMemory = onSetLongTermMemory,
                onSetGoogleSearchGrounding = onSetGoogleSearchGrounding,
                onSetWebResearchSettings = onSetWebResearchSettings,
                onOpenSearchEnginePicker = { showSearchEngineSheet = true },
                onOpenMaxResultsPicker = { showMaxResultsSheet = true },
                onClearResearchCache = onClearResearchCache,
                onSetToolEnabled = onSetToolEnabled,
                onSetToolTrusted = onSetToolTrusted,
                onLaunchFullStorageAccess = launchFullStorageAccess,
                onRequestRuntimePermissions = { perms -> runtimePermLauncher.launch(perms) },
                onSetNotificationSettings = onSetNotificationSettings,
                onSetAppAgentLimits = onSetAppAgentLimits,
                onSetAppAgentTokenLimits = onSetAppAgentTokenLimits,
                onSetAppAgentBuildDefaults = onSetAppAgentBuildDefaults,
                onSetAppAgentToggles = onSetAppAgentToggles,
                onSetAppAgentIconGenConfig = onSetAppAgentIconGenConfig,
                sttServices = sttServices,
                sttServiceTestStatus = sttServiceTestStatus,
                onAddSttService = {
                    editingSttService = null
                    showSttServiceDialog = true
                },
                onEditSttService = { svc ->
                    editingSttService = svc
                    showSttServiceDialog = true
                },
                onSetDefaultSttService = onSetDefaultSttService,
                onDeleteSttService = onDeleteSttService,
                onTestSttService = onTestSttService,
                onRefreshSttServiceModels = onRefreshSttServiceModels,
                visionServices = visionServices,
                visionServiceTestStatus = visionServiceTestStatus,
                onAddVisionService = {
                    editingVisionService = null
                    showVisionServiceDialog = true
                },
                onEditVisionService = { svc ->
                    editingVisionService = svc
                    showVisionServiceDialog = true
                },
                onSetDefaultVisionService = onSetDefaultVisionService,
                onDeleteVisionService = onDeleteVisionService,
                onTestVisionService = onTestVisionService,
                onSetVideoAgentLimits = onSetVideoAgentLimits,
                onSetVideoAgentTokenLimits = onSetVideoAgentTokenLimits,
                onSetVideoAgentDefaults = onSetVideoAgentDefaults,
                onSetVideoAgentToolsConfig = onSetVideoAgentToolsConfig,
                onResetVideoAgentTokenNotice = onResetVideoAgentTokenNotice,
                isAccessibilityEnabled = isAccessibilityEnabled,
                isAccessibilityConnected = isAccessibilityConnected,
                overlayMode = overlayMode,
                onBuildAccessibilitySettingsIntent = onBuildAccessibilitySettingsIntent,
                onBuildAppDetailsSettingsIntent = onBuildAppDetailsSettingsIntent,
                onRefreshCapabilities = onRefreshCapabilities,
                onSetScreenAgentLimits = onSetScreenAgentLimits,
                onSetScreenAgentTokenLimits = onSetScreenAgentTokenLimits,
                onSetScreenAgentBehavior = onSetScreenAgentBehavior,
                onSetStudyAgentLimits = onSetStudyAgentLimits,
                onSetStudyAgentTokenLimits = onSetStudyAgentTokenLimits,
                onSetStudyAgentDefaults = onSetStudyAgentDefaults,
                onShowSnackbar = onShowSnackbar
            )
        }

        if (isSplitPane) {
            val activeDetail = selectedCategory ?: SettingsCategory.AI_PROVIDERS
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1080.dp)
                    .padding(horizontal = horizontalPad, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                ) {
                    SettingsHubPane(
                        activeConn = activeConn,
                        providerNeedsSetup = providerNeedsSetup,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        coreGroup = coreGroup,
                        agentsGroup = agentsGroup,
                        systemGroup = systemGroup,
                        personalGroup = personalGroup,
                        selectedCategory = activeDetail,
                        onSelectCategory = handleSelectCategory
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = categoryTitles[activeDetail].orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    renderCategoryDetail(activeDetail)
                    Spacer(Modifier.height(20.dp))
                }
            }
        } else {
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    if (!settings.animationsEnabled) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else if (targetState != null) {
                        (slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(180)) { -it / 8 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(220)) { -it / 5 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(180)) { it / 8 } + fadeOut(tween(180)))
                    }
                },
                label = "settings_nav_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) { category ->
                if (category == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = horizontalPad, vertical = 12.dp)
                    ) {
                        SettingsHubPane(
                            activeConn = activeConn,
                            providerNeedsSetup = providerNeedsSetup,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            coreGroup = coreGroup,
                            agentsGroup = agentsGroup,
                            systemGroup = systemGroup,
                            personalGroup = personalGroup,
                            selectedCategory = null,
                            onSelectCategory = handleSelectCategory
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { selectedCategory = null },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("settings_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.close
                                    )
                                }
                                Text(
                                    text = categoryTitles[category].orEmpty(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.6f))
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = horizontalPad, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            renderCategoryDetail(category)
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    if (showProviderDialog) {
        AddEditProviderDialog(
            initialConnection = editingProvider,
            onSave = onSaveProvider,
            onDismiss = { showProviderDialog = false }
        )
    }

    if (showImageServiceDialog) {
        AddEditImageServiceDialog(
            initialService = editingImageService,
            onSave = onSaveImageService,
            onDismiss = { showImageServiceDialog = false }
        )
    }

    if (showSttServiceDialog) {
        AddEditSttServiceDialog(
            initialService = editingSttService,
            onSave = onSaveSttService,
            onDismiss = { showSttServiceDialog = false }
        )
    }

    if (showVisionServiceDialog) {
        AddEditVisionServiceDialog(
            initialService = editingVisionService,
            onSave = { id, type, name, key, base, path, model, def ->
                onSaveVisionService(id, type, name, key, base, path, model, def)
                showVisionServiceDialog = false
            },
            onDismiss = { showVisionServiceDialog = false }
        )
    }

    if (showLanguageSheet) {
        LanguagePickerBottomSheet(
            selectedLanguage = settings.language,
            onSelectLanguage = onSetLanguage,
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showSearchEngineSheet) {
        OptionPickerBottomSheet(
            title = strings.searchEngineLabel,
            options = listOf(
                PickerSheetOption("duckduckgo", "DuckDuckGo", "Privacy-focused web search"),
                PickerSheetOption("bing", "Bing", "Microsoft web search index"),
                PickerSheetOption("google", "Google", "Google web search")
            ),
            selectedValue = settings.preferredSearchEngine,
            onSelect = { engine ->
                onSetWebResearchSettings(settings.webResearchEnabled, engine, settings.maxSearchResults)
            },
            onDismiss = { showSearchEngineSheet = false }
        )
    }

    if (showMaxResultsSheet) {
        OptionPickerBottomSheet(
            title = strings.maxSearchResults,
            options = listOf(3, 5, 8, 10).map { count ->
                PickerSheetOption(count, "$count", null)
            },
            selectedValue = settings.maxSearchResults,
            onSelect = { count ->
                onSetWebResearchSettings(settings.webResearchEnabled, settings.preferredSearchEngine, count)
            },
            onDismiss = { showMaxResultsSheet = false }
        )
    }
}

@Composable
private fun SettingsHubPane(
    activeConn: ProviderConnectionEntity?,
    providerNeedsSetup: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    coreGroup: List<HubCategorySpec>,
    agentsGroup: List<HubCategorySpec>,
    systemGroup: List<HubCategorySpec>,
    personalGroup: List<HubCategorySpec>,
    selectedCategory: SettingsCategory?,
    onSelectCategory: (SettingsCategory) -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    val filterFn: (HubCategorySpec) -> Boolean = { item ->
        searchQuery.isBlank() ||
            item.title.contains(searchQuery, ignoreCase = true) ||
            item.subtitle.contains(searchQuery, ignoreCase = true) ||
            item.searchKeywords.contains(searchQuery, ignoreCase = true)
    }

    val filteredCore = remember(coreGroup, searchQuery) { coreGroup.filter(filterFn) }
    val filteredAgents = remember(agentsGroup, searchQuery) { agentsGroup.filter(filterFn) }
    val filteredSystem = remember(systemGroup, searchQuery) { systemGroup.filter(filterFn) }
    val filteredPersonal = remember(personalGroup, searchQuery) { personalGroup.filter(filterFn) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Search
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(strings.settingsSearchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.close)
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input")
            )
        }

        // Hero Active AI Engine Banner (hidden while actively filtering)
        if (searchQuery.isBlank()) {
            val statusColor = if (providerNeedsSetup) agentColors.warning else agentColors.verified
            val statusLabel = if (providerNeedsSetup) strings.providerNotConfigured else strings.activeProviderReady
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onSelectCategory(SettingsCategory.AI_PROVIDERS) }
                    .testTag("settings_hero_provider_banner")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f),
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = strings.settingsActiveEngineLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = activeConn?.displayName ?: strings.providerNotConfigured,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = "$statusLabel • ${activeConn?.defaultModelId.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = strings.settingsManageProvidersAction,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (filteredCore.isNotEmpty()) {
            HubGroupSection(
                title = strings.settingsGroupCore,
                items = filteredCore,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory
            )
        }

        if (filteredAgents.isNotEmpty()) {
            HubGroupSection(
                title = strings.settingsGroupAgents,
                items = filteredAgents,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory
            )
        }

        if (filteredSystem.isNotEmpty()) {
            HubGroupSection(
                title = strings.settingsGroupSystem,
                items = filteredSystem,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory
            )
        }

        if (filteredPersonal.isNotEmpty()) {
            HubGroupSection(
                title = strings.settingsGroupPersonalization,
                items = filteredPersonal,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory
            )
        }

        if (filteredCore.isEmpty() && filteredAgents.isEmpty() && filteredSystem.isEmpty() && filteredPersonal.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = strings.settingsSearchHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HubGroupSection(
    title: String,
    items: List<HubCategorySpec>,
    selectedCategory: SettingsCategory?,
    onSelectCategory: (SettingsCategory) -> Unit
) {
    val agentColors = LocalAgentColors.current
    SettingsGroupContainer(title = title) {
        items.forEachIndexed { idx, spec ->
            SettingsHubCategoryRow(
                icon = spec.icon,
                iconDrawableRes = spec.iconDrawableRes,
                accent = spec.accent,
                title = spec.title,
                subtitle = spec.subtitle,
                badgeText = spec.badgeText,
                badgeIsWarning = spec.badgeIsWarning,
                isSelected = selectedCategory == spec.category,
                testTag = "settings_hub_${spec.category.name.lowercase()}",
                onClick = { onSelectCategory(spec.category) }
            )
            if (idx < items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp),
                    color = agentColors.cardBorder.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryDetailContent(
    category: SettingsCategory,
    settings: AgentSettingsState,
    connections: List<ProviderConnectionEntity>,
    providerTestStatus: Map<String, String>,
    imageServices: List<ImageServiceEntity>,
    imageServiceTestStatus: Map<String, String>,
    pollinationsActiveModel: String,
    preferPollinationsDefault: Boolean,
    activeCaps: ModelCapabilities,
    tokenValidationError: String?,
    usageLedger: List<UsageLedgerEntity>,
    capabilities: List<CapabilityPermissionStatus>,
    allTools: List<ToolManifest>,
    onAddProvider: () -> Unit,
    onEditProvider: (ProviderConnectionEntity) -> Unit,
    onSetDefaultProvider: (String) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onTestProvider: (String) -> Unit,
    onRefreshProviderModels: (String) -> Unit,
    onAddImageService: () -> Unit,
    onEditImageService: (ImageServiceEntity) -> Unit,
    onSetDefaultImageService: (String) -> Unit,
    onDeleteImageService: (String) -> Unit,
    onTestImageService: (String) -> Unit,
    onRefreshImageServiceModels: (String) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetFontScale: (FontScalePreset) -> Unit,
    onSetAnimations: (Boolean) -> Unit,
    onSaveTokenLimits: (Int, Int) -> Boolean,
    onClearTokenError: () -> Unit,
    onSetAutoSummarize: (Boolean) -> Unit,
    onClearUsageLedger: () -> Unit = {},
    onSetApprovalMode: (ApprovalMode) -> Unit,
    onSetAgentLimits: (Int, Int, Boolean) -> Unit,
    onSetRecoveryPreferences: (Boolean, Boolean) -> Unit,
    onSetLongTermMemory: (Boolean) -> Unit,
    onSetGoogleSearchGrounding: (Boolean) -> Unit,
    onSetWebResearchSettings: (Boolean, String, Int) -> Unit,
    onOpenSearchEnginePicker: () -> Unit,
    onOpenMaxResultsPicker: () -> Unit,
    onClearResearchCache: () -> Unit,
    onSetToolEnabled: (String, Boolean) -> Unit,
    onSetToolTrusted: (String, Boolean) -> Unit,
    onLaunchFullStorageAccess: () -> Unit,
    onRequestRuntimePermissions: (Array<String>) -> Unit,
    onSetNotificationSettings: (Boolean, Boolean, Boolean) -> Unit,
    onSetAppAgentLimits: (Int, Int, Int, Long) -> Unit,
    onSetAppAgentTokenLimits: (Int, Int) -> Unit,
    onSetAppAgentBuildDefaults: (Int, Int, String, String) -> Unit,
    onSetAppAgentToggles: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSetAppAgentIconGenConfig: (Boolean, String, String, String) -> Unit,
    sttServices: List<SttServiceEntity>,
    sttServiceTestStatus: Map<String, String>,
    onAddSttService: () -> Unit,
    onEditSttService: (SttServiceEntity) -> Unit,
    onSetDefaultSttService: (String) -> Unit,
    onDeleteSttService: (String) -> Unit,
    onTestSttService: (String) -> Unit,
    onRefreshSttServiceModels: (String) -> Unit,
    visionServices: List<VisionServiceEntity>,
    visionServiceTestStatus: Map<String, String>,
    onAddVisionService: () -> Unit,
    onEditVisionService: (VisionServiceEntity) -> Unit,
    onSetDefaultVisionService: (String) -> Unit,
    onDeleteVisionService: (String) -> Unit,
    onTestVisionService: (String) -> Unit,
    onSetVideoAgentLimits: (Int, Int, Long) -> Unit,
    onSetVideoAgentTokenLimits: (Int, Int) -> Unit,
    onSetVideoAgentDefaults: (String, String, Boolean, Boolean) -> Unit,
    onSetVideoAgentToolsConfig: (Boolean, Boolean, String, String) -> Unit,
    onResetVideoAgentTokenNotice: () -> Unit,
    isAccessibilityEnabled: Boolean,
    isAccessibilityConnected: Boolean,
    overlayMode: AgentOverlayMode,
    onBuildAccessibilitySettingsIntent: () -> Intent,
    onBuildAppDetailsSettingsIntent: () -> Intent,
    onRefreshCapabilities: () -> Unit,
    onSetScreenAgentLimits: (Int, Int, Int) -> Unit,
    onSetScreenAgentTokenLimits: (Int, Int) -> Unit,
    onSetScreenAgentBehavior: (Long, Boolean, Boolean, String) -> Unit,
    onSetStudyAgentLimits: (Int, Int) -> Unit,
    onSetStudyAgentTokenLimits: (Int, Int) -> Unit,
    onSetStudyAgentDefaults: (Boolean, String, Int, Boolean) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    when (category) {
        SettingsCategory.AI_PROVIDERS -> AiProvidersSubpage(
            connections = connections,
            providerTestStatus = providerTestStatus,
            imageServices = imageServices,
            imageServiceTestStatus = imageServiceTestStatus,
            pollinationsActiveModel = pollinationsActiveModel,
            preferPollinationsDefault = preferPollinationsDefault,
            onAddProvider = onAddProvider,
            onEditProvider = onEditProvider,
            onSetDefaultProvider = onSetDefaultProvider,
            onDeleteProvider = onDeleteProvider,
            onTestProvider = onTestProvider,
            onRefreshProviderModels = onRefreshProviderModels,
            onAddImageService = onAddImageService,
            onEditImageService = onEditImageService,
            onSetDefaultImageService = onSetDefaultImageService,
            onDeleteImageService = onDeleteImageService,
            onTestImageService = onTestImageService,
            onRefreshImageServiceModels = onRefreshImageServiceModels,
            sttServices = sttServices,
            sttServiceTestStatus = sttServiceTestStatus,
            onAddSttService = onAddSttService,
            onEditSttService = onEditSttService,
            onSetDefaultSttService = onSetDefaultSttService,
            onDeleteSttService = onDeleteSttService,
            onTestSttService = onTestSttService,
            onRefreshSttServiceModels = onRefreshSttServiceModels,
            visionServices = visionServices,
            visionServiceTestStatus = visionServiceTestStatus,
            onAddVisionService = onAddVisionService,
            onEditVisionService = onEditVisionService,
            onSetDefaultVisionService = onSetDefaultVisionService,
            onDeleteVisionService = onDeleteVisionService,
            onTestVisionService = onTestVisionService
        )
        SettingsCategory.APPEARANCE -> AppearanceLanguageSubpage(
            settings = settings,
            onOpenLanguagePicker = onOpenLanguagePicker,
            onSetThemeMode = onSetThemeMode,
            onSetFontScale = onSetFontScale,
            onSetAnimations = onSetAnimations
        )
        SettingsCategory.TOKEN_CONTEXT -> TokenContextSubpage(
            settings = settings,
            activeCaps = activeCaps,
            tokenValidationError = tokenValidationError,
            usageLedger = usageLedger,
            onSaveTokenLimits = onSaveTokenLimits,
            onClearTokenError = onClearTokenError,
            onSetAutoSummarize = onSetAutoSummarize,
            onClearUsageLedger = onClearUsageLedger
        )
        SettingsCategory.AGENT_MEMORY -> AgentMemorySubpage(
            settings = settings,
            allTools = allTools,
            onSetApprovalMode = onSetApprovalMode,
            onSetAgentLimits = onSetAgentLimits,
            onSetRecoveryPreferences = onSetRecoveryPreferences,
            onSetLongTermMemory = onSetLongTermMemory,
            onSetToolTrusted = onSetToolTrusted
        )
        SettingsCategory.WEB_RESEARCH -> WebResearchSubpage(
            settings = settings,
            onSetGoogleSearchGrounding = onSetGoogleSearchGrounding,
            onSetWebResearchSettings = onSetWebResearchSettings,
            onOpenSearchEnginePicker = onOpenSearchEnginePicker,
            onOpenMaxResultsPicker = onOpenMaxResultsPicker,
            onClearResearchCache = onClearResearchCache
        )
        SettingsCategory.TOOLS -> ToolsControlSubpage(
            allTools = allTools,
            disabledToolIds = settings.disabledToolIds,
            approvalMode = settings.approvalMode,
            customTrustedToolIds = settings.customTrustedToolIds,
            onSetToolEnabled = onSetToolEnabled,
            onSetToolTrusted = onSetToolTrusted
        )
        SettingsCategory.SCREEN_AGENT -> ScreenAgentSettingsSubpage(
            settings = settings,
            isAccessibilityEnabled = isAccessibilityEnabled,
            isAccessibilityConnected = isAccessibilityConnected,
            overlayMode = overlayMode,
            onBuildAccessibilitySettingsIntent = onBuildAccessibilitySettingsIntent,
            onBuildAppDetailsSettingsIntent = onBuildAppDetailsSettingsIntent,
            onRefreshCapabilities = onRefreshCapabilities,
            onSetLimits = onSetScreenAgentLimits,
            onSetTokenLimits = onSetScreenAgentTokenLimits,
            onSetBehavior = onSetScreenAgentBehavior
        )
        SettingsCategory.APP_AGENT -> AppAgentSettingsSubpage(
            settings = settings,
            imageServices = imageServices,
            pollinationsActiveModel = pollinationsActiveModel,
            preferPollinationsDefault = preferPollinationsDefault,
            onSetLimits = onSetAppAgentLimits,
            onSetTokenLimits = onSetAppAgentTokenLimits,
            onSetBuildDefaults = onSetAppAgentBuildDefaults,
            onSetToggles = onSetAppAgentToggles,
            onSetIconGenConfig = onSetAppAgentIconGenConfig
        )
        SettingsCategory.VIDEO_AGENT -> VideoAgentSettingsSubpage(
            settings = settings,
            imageServices = imageServices,
            pollinationsActiveModel = pollinationsActiveModel,
            preferPollinationsDefault = preferPollinationsDefault,
            onSetLimits = onSetVideoAgentLimits,
            onSetTokenLimits = onSetVideoAgentTokenLimits,
            onSetDefaults = onSetVideoAgentDefaults,
            onSetToolsConfig = onSetVideoAgentToolsConfig,
            onResetTokenNotice = onResetVideoAgentTokenNotice
        )
        SettingsCategory.STUDY_AGENT -> StudyAgentSettingsSubpage(
            settings = settings,
            onSetLimits = onSetStudyAgentLimits,
            onSetTokenLimits = onSetStudyAgentTokenLimits,
            onSetDefaults = onSetStudyAgentDefaults,
            onSavedSnackbar = onShowSnackbar
        )
        SettingsCategory.PERMISSIONS_NOTIFICATIONS -> PermissionsNotificationsSubpage(
            capabilities = capabilities,
            settings = settings,
            onLaunchFullStorageAccess = onLaunchFullStorageAccess,
            onRequestRuntimePermissions = onRequestRuntimePermissions,
            onSetNotificationSettings = onSetNotificationSettings
        )
        SettingsCategory.ABOUT -> AboutAppSubpage()
    }
}
