package com.example.localization

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat

data class AppCoreStrings(
    val appName: String,
    val developerAttribution: String,
    val navChat: String,
    val navTasks: String,
    val navTools: String,
    val navMemory: String,
    val navSettings: String,
    val newChat: String,
    val chatHistory: String,
    val searchChats: String,
    val renameChat: String,
    val deleteChat: String,
    val archiveChat: String,
    val unarchiveChat: String,
    val showArchived: String,
    val exportChat: String,
    val inputPlaceholder: String,
    val send: String,
    val stop: String,
    val attachFile: String,
    val attachFolder: String,
    val attachImage: String,
    val welcomeTitle: String,
    val welcomeSubtitle: String,
    val quickPromptFiles: String,
    val quickPromptWeb: String,
    val quickPromptAudio: String,
    val quickPromptDevice: String,
    val providerLabel: String,
    val modelLabel: String,
    val selectProviderModel: String,
    val noChatsYet: String,
    val activeProviderReady: String,
    val providerNotConfigured: String,
    val agentActivityTitle: String,
    val stageAnalyzing: String,
    val stageDiscovering: String,
    val stagePlanning: String,
    val stageSelectingTool: String,
    val stageExecutingTool: String,
    val stageWaitingApproval: String,
    val stageReceivingResult: String,
    val stageVerifying: String,
    val stagePreparingResponse: String,
    val elapsedLabel: String,
    val showDetails: String,
    val hideDetails: String,
    val toolStatusPending: String,
    val toolStatusRunning: String,
    val toolStatusWaitingApproval: String,
    val toolStatusCompleted: String,
    val toolStatusFailed: String,
    val toolStatusVerifying: String,
    val toolStatusCancelled: String,
    val verificationVerified: String,
    val verificationWarnings: String,
    val verificationNotVerified: String,
    val verificationFailed: String
)

data class AppToolApprovalStrings(
    val approvalTitle: String,
    val approvalOperation: String,
    val approvalTarget: String,
    val approvalPath: String,
    val approvalChangeType: String,
    val approvalRiskLevel: String,
    val approvalConsequence: String,
    val approvalDestructiveWarning: String,
    val approve: String,
    val cancel: String,
    val viewDetails: String,
    val inputsLabel: String,
    val outputsLabel: String,
    val evidenceLabel: String,
    val tasksTitle: String,
    val activeTasks: String,
    val completedTasks: String,
    val noTasksYet: String,
    val pauseTask: String,
    val resumeTask: String,
    val cancelTask: String,
    val retryTask: String,
    val planSteps: String,
    val auditLogTitle: String,
    val incompleteTasksBanner: String,
    val toolsTitle: String,
    val searchTools: String,
    val allCategories: String,
    val grantedFolders: String,
    val grantFolderAccess: String,
    val noFoldersGranted: String,
    val fullStorageEnabledStatus: String,
    val manageStorageAccess: String,
    val runToolTest: String,
    val webSessionViewer: String,
    val audioMusicStudio: String,
    val ttsPromptHint: String,
    val generateSpeech: String,
    val musicPromptHint: String,
    val generateMusic: String,
    val playAudio: String,
    val stopAudio: String,
    val memoryTitle: String,
    val shortTermMemory: String,
    val longTermMemory: String,
    val operationalMemory: String,
    val searchMemory: String,
    val addMemory: String,
    val memoryKeyHint: String,
    val memoryValueHint: String,
    val clearMemory: String,
    val noMemoryItems: String
)

data class AppSettingsStrings(
    val settingsTitle: String,
    val settingsGeneral: String,
    val settingsAiProviders: String,
    val settingsTokenContext: String,
    val settingsAgentBehavior: String,
    val settingsPermissionsSecurity: String,
    val settingsMemory: String,
    val settingsTools: String,
    val settingsWebResearch: String,
    val settingsNotifications: String,
    val settingsAbout: String,
    val appLanguage: String,
    val systemDefault: String,
    val themeMode: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val fontSize: String,
    val fontSmall: String,
    val fontMedium: String,
    val fontLarge: String,
    val enableAnimations: String,
    val addProviderConnection: String,
    val connectionName: String,
    val apiKeyLabel: String,
    val baseUrlLabel: String,
    val defaultModelLabel: String,
    val testConnection: String,
    val refreshModels: String,
    val setDefaultProvider: String,
    val deleteConnection: String,
    val save: String,
    val edit: String,
    val delete: String,
    val close: String,
    val copy: String,
    val copied: String,
    val maxInputTokens: String,
    val maxOutputTokens: String,
    val contextWindowLabel: String,
    val minAllowedPrefix: String,
    val tokenLimitError: String,
    val autoSummarize: String,
    val usageLedgerTitle: String,
    val estimatedBadge: String,
    val realUsageBadge: String,
    val inputTokensLabel: String,
    val outputTokensLabel: String,
    val totalTokensLabel: String,
    val approvalModeLabel: String,
    val approvalAskEveryTime: String,
    val approvalTrustedOps: String,
    val approvalCustomPolicy: String,
    val maxStepsPerTask: String,
    val maxRetriesLabel: String,
    val parallelExecutionLabel: String,
    val memoryEnabledLabel: String,
    val webResearchEnabled: String,
    val searchEngineLabel: String,
    val maxSearchResults: String,
    val clearResearchCache: String
)

data class AppOnboardingAboutStrings(
    val onboardingTitle: String,
    val onboardingSubtitle: String,
    val capabilityReadiness: String,
    val essentialPermissions: String,
    val optionalPermissions: String,
    val getStarted: String,
    val grantPermission: String,
    val permissionGranted: String,
    val permissionNotGranted: String,
    val versionLabel: String,
    val buildLabel: String,
    val packageIdLabel: String,
    val openSourceTitle: String,
    val architectureNote: String,
    val mandatoryPermissionsTitle: String = "Required Permissions",
    val allPermissionsRequiredBanner: String = "All permissions are required before using the agent. Grant every capability below to unlock access.",
    val allPermissionsRequiredWarning: String = "Please grant every required permission before continuing.",
    val grantAllPermissions: String = "Grant All Runtime Permissions",
    val openAppSettings: String = "Open App Settings",
    val permissionsProgressLabel: String = "Permissions granted",
    val aboutExecutiveTagline: String = "Autonomous Multi-Provider Android Agent, Precision Device Automation & On-Device Build Studio",
    val aboutDeveloperSectionTitle: String = "Developer & Application Identity",
    val aboutDeveloperRoleLabel: String = "Creator & Lead Architect",
    val aboutSpecsSectionTitle: String = "Architecture & Security Standards",
    val aboutExecutionCoreLabel: String = "Execution Core",
    val aboutExecutionCoreValue: String = "Multi-Provider Agent • UI Automation • On-Device Java/APK Compiler",
    val aboutPlatformLabel: String = "Target Platform",
    val aboutPlatformValue: String = "Android 11 – 16 (API 30 – 36)",
    val aboutPrivacyLabel: String = "Data & Privacy",
    val aboutPrivacyValue: String = "100% local Room & DataStore persistence, zero developer telemetry, explicit permission & tool governance.",
    val aboutCopyrightFooter: String = "© 2026 Reza Zendedel • All Rights Reserved",
    val comingSoonBadge: String = "Coming Soon",
    val appBuilderComingSoonTitle: String = "App Builder Agent is Coming Soon",
    val appBuilderComingSoonPill: String = "In Active Development",
    val appBuilderComingSoonBody: String = "An agent that will let you design, code, and build ready-to-install Android apps directly from your phone with a simple description. We are refining and upgrading it before release.",
    val appBuilderComingSoonHighlight1: String = "Design & Code",
    val appBuilderComingSoonHighlight2: String = "On-Device APK",
    val appBuilderComingSoonHighlight3: String = "AI Auto-Fix",
    val appBuilderComingSoonButton: String = "Got it",
    val welcomeSlide1Badge: String = "Welcome",
    val welcomeSlide1Title: String = "Welcome to Personal Agent",
    val welcomeSlide1Body: String = "Your unified AI workspace bringing smart chat, autonomous agents, web research, memory, and device automation together in one fast studio.",
    val welcomeSlide1Chip1: String = "Multi-Model AI",
    val welcomeSlide1Chip2: String = "Long-Term Memory",
    val welcomeSlide1Chip3: String = "Full Control",
    val welcomeSlide2Badge: String = "Creator Studio",
    val welcomeSlide2Title: String = "Video Editing Agent",
    val welcomeSlide2Body: String = "With this agent you can effortlessly edit videos with animated subtitles, motion graphics, camera moves, scene transitions, synced sound effects, and smart color themes.",
    val welcomeSlide2Chip1: String = "Animated Subs",
    val welcomeSlide2Chip2: String = "VFX & SFX",
    val welcomeSlide2Chip3: String = "MP4 Export",
    val welcomeSlide3Badge: String = "Smart Automation",
    val welcomeSlide3Title: String = "Assistant & Control Hub",
    val welcomeSlide3Body: String = "Use Screen Control Agent, deep web search, task checklists, and local tools to finish real tasks faster — with App Builder Agent joining soon.",
    val welcomeSlide3Chip1: String = "Screen Control",
    val welcomeSlide3Chip2: String = "Web Research",
    val welcomeSlide3Chip3: String = "App Builder Soon",
    val welcomeSlide4Badge: String = "Smart Study",
    val welcomeSlide4Title: String = "Study Agent",
    val welcomeSlide4Body: String = "Upload your PDF or TXT notes to turn them into clean PDF handouts, visual study cards, key-point breakdowns, and interactive multiple-choice quizzes in an isolated workspace.",
    val welcomeSlide4Chip1: String = "PDF Handouts",
    val welcomeSlide4Chip2: String = "Graphic Cards",
    val welcomeSlide4Chip3: String = "Interactive Quiz",
    val welcomeNext: String = "Next",
    val welcomeBack: String = "Back",
    val welcomeSkip: String = "Skip",
    val welcomeGetStarted: String = "Start Exploring"
)

data class AppRuntimeStatusStrings(
    val retryAction: String = "Retry",
    val openSettingsAction: String = "Settings",
    val technicalDetailsLabel: String = "Technical details",
    val errorTitleNetwork: String = "Connection Issue",
    val errorTitleTimeout: String = "Request Timed Out",
    val errorTitleAuth: String = "Authentication Failed",
    val errorTitleQuota: String = "Rate Limit Reached",
    val errorTitleModel: String = "Model Unavailable",
    val errorTitleProtocol: String = "Invalid Request Format",
    val errorTitlePermission: String = "Permission Required",
    val errorTitleServer: String = "Service Temporarily Unavailable",
    val errorTitleGeneric: String = "Something Went Wrong",
    val jumpToBottom: String = "Latest",
    val memoryCurrentChatFilter: String = "This Chat",
    val memoryAllChatsFilter: String = "All Chats",
    val memoryGlobalLongTermNote: String = "Global Long-Term Memory is remembered by the AI across all conversations.",
    val memoryPerChatShortTermNote: String = "Short-Term Memory stays isolated to each individual chat.",
    val webSearchGrounding: String = "Search",
    val googleSearchGroundingTitle: String = "Live Web Search (Google Grounding)",
    val googleSearchGroundingDesc: String = "Enabled by default on supported Gemini models for real-time web answers and citations alongside all local device and file tools.",
    val terminalConsoleTitle: String = "Terminal",
    val terminalPlaceholder: String = "Command (e.g. curl -L -o ~/file.json https://... or ls -la)",
    val runCommand: String = "Run",
    val resetSession: String = "Reset",
    val saveTerminalLog: String = "Save Log",
    val terminalLogSaved: String = "Terminal log saved",
    val previousCommand: String = "Previous command",
    val nextCommand: String = "Next command",
    val terminalSuggestions: String = "Suggestions",
    val checkpointSavedPrefix: String = "Checkpoint at step",
    val backgroundServiceRunning: String = "Running in background — safe to switch apps",
    val backgroundTaskCompletedTitle: String = "Agent task completed",
    val backgroundTaskFailedTitle: String = "Agent task stopped with an error",
    val backgroundApprovalNeededTitle: String = "Agent needs your approval",
    val codingProjectsTitle: String = "Projects",
    val codingProjectsRootLabel: String = "Projects storage folder",
    val noCodingProjectsYet: String = "No coding projects yet. Ask the agent to build any app, script, or web project and it will be created here.",
    val exportProjectZip: String = "Export ZIP",
    val projectFilesCountSuffix: String = "files",
    val projectTreePreviewTitle: String = "Project Structure",
    val selectText: String = "Select Text",
    val share: String = "Share",
    val selectTextHint: String = "Long-press on any words to select and copy the exact part you want."
)

data class AppResilienceProviderStrings(
    val stageWaitingRetryBackoff: String = "Retrying after temporary issue",
    val stageWaitingNetwork: String = "Waiting for internet connection",
    val stageWaitingQuota: String = "Paused due to quota or API key limit",
    val resumeFromCheckpointAction: String = "Resume Checkpoint",
    val switchModelOrKeyAction: String = "Switch Model / Key",
    val autoResumeWaitingBanner: String = "Waiting for internet — will auto-resume from saved checkpoint",
    val waitingForQuotaBanner: String = "Paused on quota or key limit — switch model/key or resume",
    val offlineStatusBadge: String = "Offline",
    val fallbackModelLabel: String = "Fallback Model (Auto-failover)",
    val autoResumeNetworkSetting: String = "Auto-resume paused tasks when internet returns",
    val autoFailoverModelSetting: String = "Auto-failover to fallback model on quota or 5xx",
    val backgroundWaitingNetworkTitle: String = "Paused offline — will auto-resume when connected",
    val backgroundWaitingQuotaTitle: String = "Paused on quota / key limit",
    val backgroundAutoResumedTitle: String = "Internet restored — task resumed automatically",
    val apiKeyRequiredToSend: String = "Please enter your API key first.",
    val activeTaskInAnotherChat: String = "Task running in another chat",
    val openActiveChat: String = "Open",
    val editProviderConnection: String = "Edit Provider Connection",
    val customProtocolLabel: String = "API Protocol Format",
    val endpointPathLabel: String = "Endpoint Path",
    val apiKeyOptionalLabel: String = "API Key (Optional, Encrypted in Keystore)",
    val optionalBadge: String = "Optional",
    val customBaseUrlRequiredError: String = "Please enter a valid Base URL (https:// or http://).",
    val modelIdRequiredError: String = "Please enter a default model ID.",
    val geminiApiKeyHint: String = "Enter your Google AI Studio Gemini API key",
    val settingsSearchHint: String = "Search settings...",
    val settingsGroupCore: String = "AI & Intelligence",
    val settingsGroupSystem: String = "Capabilities & Access",
    val settingsGroupPersonalization: String = "Personalization & App",
    val settingsAppearanceTitle: String = "Appearance & Language",
    val settingsNotificationsTaskComplete: String = "Task Completed",
    val settingsNotificationsTaskFailed: String = "Task Failed",
    val settingsNotificationsApproval: String = "Approval Needed",
    val settingsFontPreviewSample: String = "Preview: Your autonomous agent is ready to plan and run tools.",
    val settingsActiveEngineLabel: String = "Active AI Engine",
    val settingsManageProvidersAction: String = "Manage",
    val settingsTapToSelect: String = "Tap to choose",
    val approvalAskEveryTimeDesc: String = "Prompt confirmation before file writes or network actions",
    val approvalTrustedOpsDesc: String = "Auto-approve read-only checks; ask before modifications",
    val approvalCustomPolicyDesc: String = "Follow custom per-tool trust configuration",
    val chatProvidersSectionTitle: String = "Chat & Agent LLM Providers",
    val imageServicesSectionTitle: String = "Image Generation Services & Keys",
    val imageServicesOnlyNote: String = "Keys and endpoints added here are exclusively for the Image Generation tool and never appear in chat model selectors.",
    val addImageService: String = "Add Image Service",
    val editImageService: String = "Edit Image Service",
    val imageFallbackActiveTitle: String = "Pollinations.ai (Free • No Key)",
    val imageFallbackActiveDesc: String = "Automatically active when no custom image key is set. Keyless and ready to use.",
    val imageServiceTypeLabel: String = "Image Service Type",
    val toolsExecutedSummaryFormat: String = "{count} tools executed",
    val toolsSingleExecutedLabel: String = "1 tool executed",
    val toolsFailedCountSuffix: String = "{count} failed",
    val maxStepsPerTaskDesc: String = "Ceiling per stage (5–32). AI may finish in fewer steps and is notified if exceeded.",
    val maxRetriesDesc: String = "Automatic retry attempts on temporary errors or failures (3–10).",
    val taskLimitReachedNote: String = "Stage task limit ({limit}) reached — ask to continue or adjust in Settings.",
    val customTrustedToolsTitle: String = "Custom Policy Trusted Tools",
    val customTrustedToolsDesc: String = "Read-only tools are always auto-allowed. Destructive tools always require approval. Toggle trust below for Low, Medium, or High risk tools.",
    val trustedBadge: String = "Trusted",
    val askEveryTimeBadge: String = "Ask",
    val tokenHeavyWorkloadAdvisoryTitle: String = "Heavy Tasks & Coding Projects",
    val tokenHeavyWorkloadAdvisoryDesc: String = "For coding projects, multi-step tools, or thinking/reasoning models, increase Max Output Tokens (e.g., 16,384–32,768) and Max Input Tokens. Low limits can cut off thinking or code mid-generation.",
    val agentBehaviorHeavyAdvisoryTitle: String = "Recommended for Coding & Heavy Workloads",
    val agentBehaviorHeavyAdvisoryDesc: String = "If you use the agent for coding projects or large multi-step tasks, increase Max Steps Per Task (e.g., 20–32) and also raise Max Output Tokens in Token & Context settings.",
    val quickTokenPresetsLabel: String = "Quick output token presets",
    val stageThinkingPrefix: String = "Thinking",
    val chatAgentName: String = "Chat Agent"
)

data class AppAgentScreenStrings(
    val navAgent: String = "Agent",
    val agentScreenTitle: String = "Agent Screen",
    val agentScreenSubtitle: String = "Control apps on screen with the AI Agent cursor and floating mini-chat",
    val agentStartButton: String = "Start",
    val agentPreparingLabel: String = "Preparing...",
    val agentActiveStopLabel: String = "Stop",
    val agentPermissionStatusReady: String = "Accessibility Service Ready",
    val agentPermissionStatusMissing: String = "Accessibility Permission Not Enabled (Optional)",
    val agentOverlayRunningBadge: String = "Floating Mini-Chat Active",
    val agentHowItWorksTitle: String = "How Agent Screen Works",
    val agentHowItWorksDesc: String = "Reads on-screen UI elements (UI Tree), moves the animated AI Agent cursor to tap, type, or scroll, and gives the floating mini-chat full access to all standard tools. Minimizes automatically while acting on screen.",
    val agentPrivacyNoteTitle: String = "Optional Access & Privacy",
    val agentPrivacyNoteDesc: String = "Accessibility is completely optional and never blocks normal chats. Password fields are always masked and excluded. Tap Stop anytime to end overlay mode and return to the app.",
    val agentGuideTitle: String = "Enable Screen Control Permission",
    val agentGuideBody: String = "To let AI Agent read screen UI elements and tap/scroll for you, enable \"My Personal Agent • Screen Control\" in Android Accessibility Settings.\n\nAndroid 13–16 tip (if installed via APK): if the toggle is greyed out, first tap \"App Info\" below, open the top-right 3-dot menu, tap \"Allow restricted settings\", then return to Accessibility Settings.",
    val agentOpenAccessibilitySettings: String = "Go to Settings",
    val agentOpenAppInfo: String = "App Info (Unlock)",
    val agentMiniChatTitle: String = "AI Agent",
    val agentMiniChatNewChat: String = "New Chat",
    val agentMiniChatStopMode: String = "Stop",
    val agentMiniChatMinimize: String = "Minimize",
    val agentMiniChatEmptyTitle: String = "AI Agent Ready on Screen",
    val agentMiniChatEmptyDesc: String = "Switch to any app or ask AI Agent right here to navigate, tap, type, scroll, or run any tool.",
    val agentMiniChatPlaceholder: String = "Tell AI Agent what to do...",
    val agentRunningPillWorking: String = "AI Agent active...",
    val agentRunningPillTapExpand: String = "AI Agent Ready • Open",
    val agentAccessibilityChatBadge: String = "Accessibility",
    val agentChatLockedTitle: String = "Accessibility Agent Chat",
    val agentChatLockedMessage: String = "Accessibility chats cannot be opened inside standard Chat. Activate Agent Screen to open and continue them in the floating mini-chat.",
    val agentGoToAgentScreen: String = "Open Agent Screen",
    val agentActiveChatsCountFormat: String = "{count} Accessibility chats",
    val agentCursorThinking: String = "Thinking...",
    val agentCursorInspecting: String = "Reading screen...",
    val agentCursorClick: String = "Click",
    val agentCursorType: String = "Typing...",
    val agentCursorScroll: String = "Scrolling...",
    val agentCursorHold: String = "Hold",
    val agentCursorSwipe: String = "Swiping...",
    val screenAgentName: String = "Screen Agent"
)

data class AppBuilderStrings(
    val navAppAgent: String = "App Studio",
    val appBuilderTitle: String = "App Agent Studio",
    val appBuilderSubtitle: String = "Autonomous Java & XML Android App Builder",
    val appBuilderNewChat: String = "New App Session",
    val appBuilderHistory: String = "App Sessions",
    val appBuilderEmptyTitle: String = "Build Real Android Apps On-Device",
    val appBuilderEmptyDesc: String = "Describe the Android app you want in Java & XML. App Agent plans the architecture, writes source files, resolves Maven dependencies, and compiles a real installable APK using its own isolated toolchain.",
    val appBuilderPlaceholder: String = "Describe the Android app to build or update...",
    val appBuilderQuickPrompt1: String = "Build a sleek scientific & standard calculator app called Epsilon with history",
    val appBuilderQuickPrompt2: String = "Create a Material notes & checklist app with search and local JSON persistence",
    val appBuilderQuickPrompt3: String = "Build a Pomodoro focus timer & habit tracker with custom themes and statistics",
    val appBuilderTokenNoticeTitle: String = "Isolated Studio Token Notice",
    val appBuilderTokenNoticeBody: String = "App Agent uses its own separate limits (default 32,768 input/output tokens and up to 150 steps) to generate full multi-file Java/XML Android projects cleanly. Normal Chat limits are unaffected. You can customize App Agent limits anytime in Settings → App Agent Studio.",
    val appBuilderTokenNoticeAcknowledge: String = "Got it, Start Building",
    val appBuilderNoProject: String = "No Active Project",
    val appBuilderCreateProject: String = "Create / Open Project",
    val appBuilderSwitchProject: String = "Projects",
    val appBuilderProjectConfig: String = "Project Config",
    val appBuilderProjectName: String = "Project Folder Name",
    val appBuilderPackageName: String = "Package Name",
    val appBuilderAppName: String = "App Display Name",
    val appBuilderJavaVersion: String = "Java Target",
    val appBuilderBuildVariant: String = "Build Variant",
    val appBuilderMinSdk: String = "Min SDK",
    val appBuilderTargetSdk: String = "Target SDK",
    val appBuilderDebug: String = "Debug",
    val appBuilderRelease: String = "Release",
    val appBuilderViewBinding: String = "ViewBinding",
    val appBuilderBuildAction: String = "Build APK",
    val appBuilderCancelBuild: String = "Cancel Build",
    val appBuilderInstallApk: String = "Install APK",
    val appBuilderOpenApp: String = "Open App",
    val appBuilderConsoleTitle: String = "Build Console",
    val appBuilderTabLogs: String = "Logs",
    val appBuilderTabSteps: String = "Steps",
    val appBuilderTabProblems: String = "Problems",
    val appBuilderTabApk: String = "APK",
    val appBuilderNoLogs: String = "No build output yet. Ask App Agent to build or tap Build APK.",
    val appBuilderNoProblems: String = "No compiler errors or warnings.",
    val appBuilderNoApkYet: String = "No compiled APK yet for this project.",
    val appBuilderBuilding: String = "Building APK...",
    val appBuilderBuildSucceeded: String = "APK build succeeded",
    val appBuilderBuildFailed: String = "APK build failed",
    val appBuilderInstallFirstHint: String = "App is not installed yet. Tap Install APK first.",
    val appBuilderApkSizeLabel: String = "APK Size",
    val appBuilderVerifyStatusLabel: String = "Last Verification",
    val appBuilderBuildNowPrompt: String = "Run real APK build for the active project now",
    val settingsAppAgentTitle: String = "App Agent Studio",
    val settingsAppAgentSubtitle: String = "Isolated Java/XML build engine, limits & SDK defaults",
    val appBuilderExecutionLimitsTitle: String = "Execution & Auto-Fix Limits",
    val appBuilderMaxStepsLabel: String = "Max Agent Steps per Task",
    val appBuilderMaxRetriesLabel: String = "Max Model Retries",
    val appBuilderMaxFixAttemptsLabel: String = "Max Build Auto-Fix Attempts",
    val appBuilderTimeoutSecLabel: String = "Build / Tool Timeout (seconds)",
    val appBuilderTokenLimitsTitle: String = "Dedicated App Agent Token Limits",
    val appBuilderDefaultBuildConfigTitle: String = "Default Android Build Config",
    val appBuilderTogglesTitle: String = "Studio Automation & Tools",
    val appBuilderAutoBuildAfterEdit: String = "Auto-build APK after project edits",
    val appBuilderAutoInstallAfterBuild: String = "Auto-prompt install on clean build",
    val appBuilderAllowTerminal: String = "Allow Terminal tool in App Agent",
    val appBuilderAllowWebSearch: String = "Allow Web Search for docs & dependencies",
    val appBuilderResetTokenNotice: String = "Show Token Notice on next visit",
    val appBuilderBuildCancelled: String = "Build cancelled",
    val appBuilderRepositories: String = "Repositories",
    val appBuilderManageRepos: String = "Maven Repositories",
    val appBuilderAddRepo: String = "Add Repository",
    val appBuilderEditRepo: String = "Edit Repository",
    val appBuilderRepoName: String = "Repository Name",
    val appBuilderRepoUrl: String = "Repository URL (https://...)",
    val appBuilderRepoPriority: String = "Priority (smaller = first)",
    val appBuilderResetDefaultRepos: String = "Reset Defaults",
    val appBuilderNoReposConfigured: String = "No repositories configured. Add a custom repository or reset defaults.",
    val appBuilderMoveUp: String = "Move Up",
    val appBuilderMoveDown: String = "Move Down",
    val appBuilderIconCatalog: String = "Icons",
    val appBuilderBrowseIcons: String = "Local Icon Repository",
    val appBuilderSearchIcons: String = "Search icons...",
    val appBuilderAllCategories: String = "All",
    val appBuilderAddIcon: String = "Add to Drawables",
    val appBuilderCustomIconName: String = "Custom Drawable Name (optional)",
    val appBuilderIconTintHex: String = "Tint Hex Color (optional, e.g. #212121)",
    val appBuilderIconAddedFormat: String = "Added {xml} ({java})",
    val appBuilderBuildWaitingAiConfirm: String = "Waiting for AI to finish & confirm ready",
    val appBuilderLockedDuringAi: String = "Locked while AI is working",
    val appBuilderAgentName: String = "App Builder Agent",
    val appBuilderIconGenTitle: String = "AI Icon & In-App Image Generator",
    val appBuilderIconGenEnable: String = "Allow AI to generate app icons & in-app images",
    val appBuilderIconGenEnableDesc: String = "Enables app_generate_app_icon (launcher icon) and app_generate_image (banners, backgrounds, illustrations) using your image service.",
    val appBuilderIconGenServiceLabel: String = "Image Service for App Agent",
    val appBuilderIconGenAutoService: String = "Auto (Active Image Service / Pollinations.ai)",
    val appBuilderIconGenModelLabel: String = "Model ID Override (Optional)",
    val appBuilderIconGenModelPlaceholder: String = "Leave blank for service default (e.g., flux, gpt-image-1)",
    val appBuilderIconGenStyleLabel: String = "Default Launcher Icon Style Prompt (Optional)",
    val appBuilderIconGenStylePlaceholder: String = "e.g., flat minimalist vector icon, clean gradient, crisp edges",
    val appBuilderIconGenNote: String = "Powers both app_generate_app_icon and app_generate_image via Image Services configured in AI Providers & Keys (Pollinations.ai Free works without an API key)."
)

data class AppVideoAgentStrings(
    val navVideoAgent: String = "Video Agent",
    val videoAgentTitle: String = "Agent Video Studio",
    val videoAgentSubtitle: String = "Autonomous AI Video Editing & Timeline Engine",
    val videoAgentAgentName: String = "Video Agent",
    val videoAgentNewChat: String = "New Video Session",
    val videoAgentHistory: String = "Video Sessions",
    val videoAgentEmptyTitle: String = "Edit Videos With AI Precision",
    val videoAgentEmptyDesc: String = "Pick a video and describe the edit you want. Agent Video transcribes speech with timestamps, analyzes faces & silence, mixes music with auto-ducking, burns crisp subtitles & AI graphics, and renders a playable MP4.",
    val videoAgentPlaceholder: String = "Describe how to edit your video (subtitles, cuts, music, overlays)...",
    val videoAgentQuickPrompt1: String = "Transcribe speech, burn crisp boxed subtitles, cut silent pauses, and add soft background music",
    val videoAgentQuickPrompt2: String = "Reframe to 9:16 vertical reel, track the speaker face, apply vibrant color grade, and add callouts",
    val videoAgentQuickPrompt3: String = "Apply cinematic warm grading, generate an AI sticker overlay, and add an intro badge card",
    val videoAgentSttRequiredGateMessage: String = "Video Agent requires a configured Speech-to-Text (STT) provider key in Settings -> AI Providers -> Speech-to-Text before editing or transcribing.",
    val videoAgentSttRequiredBannerTitle: String = "Speech-to-Text Key Required",
    val videoAgentSttRequiredBannerBody: String = "Add an STT provider (OpenAI Whisper, Groq Whisper, Gemini Audio, or Custom STT) in AI Providers & Keys to unlock Video Agent.",
    val videoAgentOpenSttSettings: String = "Configure STT Key",
    val videoAgentPickVideo: String = "Pick Video",
    val videoAgentReplaceVideo: String = "Change Video",
    val videoAgentUploadTitle: String = "Import Source Video",
    val videoAgentUploadSubtitle: String = "Choose a video from your gallery to start timeline editing",
    val videoAgentSourceTab: String = "Source",
    val videoAgentEditedTab: String = "Edited",
    val videoAgentRenderMp4: String = "Render MP4",
    val videoAgentRendering: String = "Rendering MP4...",
    val videoAgentSaveToGallery: String = "Save to Gallery",
    val videoAgentShare: String = "Share",
    val videoAgentSavedGalleryPrefix: String = "Saved to Gallery:",
    val videoAgentPreviewFrameAction: String = "Preview Frame",
    val videoAgentAssetLibraryTitle: String = "Offline Asset Library",
    val videoAgentAssetAll: String = "All",
    val videoAgentAssetMusic: String = "Music",
    val videoAgentAssetOverlays: String = "Overlays",
    val videoAgentImportAudio: String = "Import Audio",
    val videoAgentNoAssets: String = "No offline music tracks or generated graphics saved yet.",
    val videoAgentAssetUseInPrompt: String = "Use in prompt",
    val videoAgentTokenNoticeTitle: String = "High Token Usage Advisory",
    val videoAgentTokenNoticeBody: String = "AI video editing runs multi-step speech transcription, scene & face analysis, frame previews, web audio search, and graphic overlays—consuming significantly more tokens than normal chat. Separate budgets are configurable in Settings → Video Agent.",
    val videoAgentTokenNoticeAcknowledge: String = "I Understand, Open Studio",
    val sttServicesSectionTitle: String = "Speech-to-Text (STT) Services & Keys",
    val sttServicesOnlyNote: String = "Dedicated to Agent Video speech transcription and timestamped subtitles. Keys here remain isolated from chat models.",
    val sttMissingWarningBanner: String = "No Speech-to-Text service configured. Agent Video cannot transcribe or edit videos until an STT key is configured.",
    val addSttService: String = "Add STT Service",
    val editSttService: String = "Edit STT Service",
    val sttServiceTypeLabel: String = "Speech-to-Text Service Type",
    val settingsVideoAgentTitle: String = "Video Agent",
    val settingsVideoAgentSubtitle: String = "Isolated video studio limits, defaults & tool permissions",
    val videoAgentSettingsDesc: String = "Configure isolated step limits, token budgets, default export resolution, subtitle styling, audio auto-ducking, and external tools for Agent Video.",
    val videoAgentExecutionLimitsTitle: String = "Execution & Render Limits",
    val videoAgentMaxStepsLabel: String = "Max Steps per Edit Task",
    val videoAgentMaxRetriesLabel: String = "Max Model Retries",
    val videoAgentTimeoutSecLabel: String = "Tool / Render Timeout (seconds)",
    val videoAgentTokenLimitsTitle: String = "Dedicated Video Agent Token Limits",
    val videoAgentExportDefaultsTitle: String = "Export & Timeline Defaults",
    val videoAgentResolutionLabel: String = "Default Export Resolution",
    val videoAgentSubtitleStyleLabel: String = "Default Subtitle Style",
    val videoAgentAutoDucking: String = "Auto-duck music volume during speech",
    val videoAgentAutoSaveGallery: String = "Auto-save rendered MP4 to Gallery",
    val videoAgentToolsTitle: String = "External Studio Tools",
    val videoAgentAllowWebSearch: String = "Allow Web Search (for music discovery)",
    val videoAgentAllowWebSearchDesc: String = "Allows finding and saving royalty-free audio files into offline device storage.",
    val videoAgentAllowImageGen: String = "Allow AI Image Generation (for overlays)",
    val videoAgentAllowImageGenDesc: String = "Allows generating bespoke PNG stickers and overlay cards stored offline.",
    val videoAgentImageServiceLabel: String = "Image Service for Overlays",
    val videoAgentImageModelLabel: String = "Image Model Override (Optional)",
    val videoAgentResetTokenNotice: String = "Show High Token Notice on next visit",
    val videoAgentSubtitleModernBox: String = "Bold Box",
    val videoAgentSubtitleCleanOutline: String = "Clean Outline",
    val videoAgentSubtitleYellowPop: String = "Yellow Cinema",
    val videoAgentSubtitleMinimalTop: String = "Top Banner",
    val videoAgentStatDuration: String = "Duration",
    val videoAgentStatCuts: String = "Cuts",
    val videoAgentStatSubs: String = "Subtitles",
    val videoAgentStatOverlays: String = "Overlays",
    val videoAgentStatMusic: String = "Music",
    val videoAgentStatGrade: String = "Grade",
    val navAgents: String = "Agents",
    val navWorkspace: String = "Workspace",
    val agentsHubTitle: String = "Specialized AI Agents",
    val agentsHubSubtitle: String = "Choose a dedicated autonomous studio for screen control, Android app building, or precision video editing.",
    val agentsHubOpenStudio: String = "Open Studio",
    val agentsHubActiveBadge: String = "Active",
    val agentsHubReadyBadge: String = "Ready",
    val agentsHubNeedsSetupBadge: String = "Setup Required",
    val agentsHubBackToHub: String = "All Agents"
)

data class AppScreenAgentSettingsStrings(
    val settingsGroupAgents: String = "Agents",
    val settingsScreenAgentTitle: String = "Screen Control Agent",
    val settingsScreenAgentSubtitle: String = "Accessibility service, execution limits, tokens & cursor behavior",
    val screenAgentSettingsDesc: String = "Configure isolated step limits, UI tree depth, token budgets, post-action settle delay, and floating cursor behavior for Screen Control Agent.",
    val screenAgentServiceStatusTitle: String = "Accessibility Service Status",
    val screenAgentExecutionLimitsTitle: String = "Execution & UI Tree Limits",
    val screenAgentMaxStepsLabel: String = "Max Steps per Screen Task",
    val screenAgentMaxRetriesLabel: String = "Max Model Retries",
    val screenAgentMaxNodesLabel: String = "Max UI Tree Nodes per Snapshot",
    val screenAgentTokenLimitsTitle: String = "Dedicated Screen Agent Token Limits",
    val screenAgentAutomationTitle: String = "Cursor & Overlay Behavior",
    val screenAgentSettleDelayLabel: String = "Post-Action Settle Delay",
    val screenAgentSettleDelayDesc: String = "Wait time after tapping, typing, or scrolling before reading the next UI snapshot.",
    val screenAgentCursorSpeedLabel: String = "Cursor Motion Speed",
    val screenAgentSpeedFast: String = "Fast",
    val screenAgentSpeedNormal: String = "Normal",
    val screenAgentSpeedSmooth: String = "Smooth",
    val screenAgentAutoMinimizeTitle: String = "Auto-minimize floating chat",
    val screenAgentAutoMinimizeDesc: String = "Automatically collapses the mini-chat pill while executing taps, scrolls, or screen inspection.",
    val screenAgentShowCursorTitle: String = "Show AI Agent cursor",
    val screenAgentShowCursorDesc: String = "Displays the animated pointer arrow, click ripple, and status badge during screen control."
)

data class AppUsageDashboardStrings(
    val usageDashboardTitle: String = "Token Usage Dashboard",
    val usageDashboardSubtitle: String = "Real consumption split by agent for transparent cost & budget tracking",
    val usageRangeToday: String = "Today",
    val usageRange7d: String = "7D",
    val usageRange30d: String = "30D",
    val usageRangeAll: String = "All",
    val usageAllAgentsFilter: String = "All",
    val usageAgentChatLabel: String = "Chat Agent",
    val usageAgentScreenLabel: String = "Screen Control",
    val usageAgentVideoLabel: String = "Video Editing",
    val usageAgentStudyLabel: String = "Study Agent",
    val usageAgentAppLabel: String = "App Builder",
    val usageRequestsLabel: String = "Requests",
    val usageCachedTokensLabel: String = "Cached",
    val usageShareChartTitle: String = "Usage Share by Agent",
    val usageTrendChartTitle: String = "Token Trend",
    val usageAgentBreakdownTitle: String = "Breakdown & Limit Comparison",
    val usageAvgPerRequestLabel: String = "Avg/Req",
    val usagePeakRequestLabel: String = "Peak",
    val usageBudgetLimitsPrefix: String = "Limits",
    val usageNearLimitBadge: String = "Near limit",
    val usageTopModelsTitle: String = "Top Models",
    val usageRecentRequestsTitle: String = "Recent Requests",
    val usageNoDataTitle: String = "No token usage recorded yet",
    val usageNoDataDesc: String = "Send a message in Chat, Screen Control, or Video Editing to see live charts and per-agent breakdowns.",
    val usageClearAction: String = "Reset Stats",
    val usageClearConfirmTitle: String = "Reset token usage history?",
    val usageClearConfirmBody: String = "This clears all recorded token usage entries and charts. Your chats and configured limits will stay intact.",
    val usageClearDone: String = "Usage statistics cleared",
    val usageTapBarHint: String = "Tap any bar to inspect details",
    val usageAccuracyReportedRatio: String = "API Reported"
)

data class AppStudyAgentStrings(
    val settingsSaved: String = "Settings saved",
    val studyAgentName: String = "Study Agent",
    val settingsStudyAgentTitle: String = "Study Agent",
    val studyAgentSettingsSubtitle: String = "Isolated PDFBox study studio with native PDF, graphic cards, interactive quizzes, and optional web search",
    val studyAgentEmptyDesc: String = "Upload PDF or TXT notes to generate study guides, graphic summary cards, and interactive quizzes.",
    val studyIsolatedBadge: String = "Isolated workspace • PDFBox",
    val studySettingsLimitsTitle: String = "Execution Limits",
    val studySettingsMaxStepsTitle: String = "Max steps per request",
    val studySettingsMaxRetriesTitle: String = "Max auto-retries",
    val studySettingsTokenLimitsTitle: String = "Token Limits",
    val studySettingsDefaultsTitle: String = "Tools & Output Defaults",
    val studySettingsWebSearchTitle: String = "Allow Web Search",
    val studySettingsWebSearchDesc: String = "The only external tool Study Agent can access. Disable for 100% file-only answers.",
    val studySettingsAutoSaveTitle: String = "Auto-save exports to device",
    val studySettingsAutoSaveDesc: String = "Save generated PDFs and PNG study cards directly to Downloads/Pictures.",
    val studySettingsQuizCountTitle: String = "Default quiz questions",
    val studySettingsThemeTitle: String = "Default visual theme",
    val studyHistoryTitle: String = "Study Sessions",
    val studyEmptySessionsDesc: String = "No study sessions yet. Start one to keep your notes, quizzes, and PDFs isolated per chat.",
    val studyAssetsTitle: String = "Study Assets",
    val studyAssetsSubtitle: String = "Only .pdf, .txt, and .text files — indexed once with PDFBox to save tokens",
    val studyUploadButton: String = "Upload File",
    val studyNoAssetsTitle: String = "No files uploaded yet",
    val studyNoAssetsDesc: String = "Attach a PDF textbook, lecture handout, or TXT notes. Study Agent will search pages on demand.",
    val studyScannedWarning: String = "Scanned or image-only PDF (little selectable text found)",
    val studyAssetUploadedPrefix: String = "Indexed file",
    val studyUnsupportedExtError: String = "Only .pdf, .txt, and .text files are supported.",
    val studyAssetUploadFailed: String = "Failed to read file",
    val studyOutputsTitle: String = "Study Outputs",
    val studyNoOutputsDesc: String = "Generated PDFs, graphic summary cards, and interactive quizzes for this chat will appear here.",
    val studyQuizzesLabel: String = "Interactive Quizzes",
    val studyFilesLabel: String = "files",
    val studyOpenOutputsShort: String = "Outputs",
    val studyPreviewButton: String = "Preview",
    val studySaveButton: String = "Save",
    val studySavedToDeviceMsg: String = "Saved to device",
    val studySaveFailedMsg: String = "Could not save or share file",
    val studyPrevPage: String = "Previous",
    val studyNextPage: String = "Next",
    val studyStartQuizButton: String = "Start Quiz",
    val studyExportQuizPdf: String = "Export PDF",
    val studyQuizScoreTitle: String = "Quiz Score",
    val studyQuizPassMsg: String = "Great job! You mastered this section.",
    val studyQuizReviewMsg: String = "Review the highlighted explanations and try again.",
    val studyYourAnswerHint: String = "Write your answer here...",
    val studyModelAnswerLabel: String = "Model Answer",
    val studyMarkCorrect: String = "Got it right",
    val studyMarkNeedsReview: String = "Needs review",
    val studyRetakeQuizButton: String = "Retake Quiz",
    val studySubmitQuizButton: String = "Submit & Grade",
    val studyEmptyUploadHint: String = "Upload a PDF, TXT, or TEXT handout to begin.",
    val studyQuickPromptQuiz: String = "Create a 5-question interactive quiz from my uploaded notes (MCQ, True/False, and descriptive).",
    val studyQuickPromptPdf: String = "Build a complete, structured summary PDF handout from my uploaded document.",
    val studyQuickPromptCards: String = "Extract the key concepts into graphic study cards (PNG images) with a clean visual theme.",
    val studyComposerPlaceholder: String = "Ask for a PDF guide, graphic cards, or quiz..."
)

/**
 * Grouped string container keeping constructor and copy() parameter counts safely under
 * the 255-register Dalvik/ART bytecode limit while preserving flat property accessors.
 */
data class AppStrings(
    val core: AppCoreStrings,
    val toolsApproval: AppToolApprovalStrings,
    val settings: AppSettingsStrings,
    val onboardingAbout: AppOnboardingAboutStrings,
    val runtime: AppRuntimeStatusStrings = AppRuntimeStatusStrings(),
    val resilienceProvider: AppResilienceProviderStrings = AppResilienceProviderStrings(),
    val agentScreen: AppAgentScreenStrings = AppAgentScreenStrings(),
    val appBuilder: AppBuilderStrings = AppBuilderStrings(),
    val videoAgent: AppVideoAgentStrings = AppVideoAgentStrings(),
    val screenAgentSettings: AppScreenAgentSettingsStrings = AppScreenAgentSettingsStrings(),
    val usageDashboard: AppUsageDashboardStrings = AppUsageDashboardStrings(),
    val studyAgent: AppStudyAgentStrings = AppStudyAgentStrings()
) {
    val appName: String get() = core.appName
    val developerAttribution: String get() = core.developerAttribution
    val navChat: String get() = core.navChat
    val navTasks: String get() = core.navTasks
    val navTools: String get() = core.navTools
    val navMemory: String get() = core.navMemory
    val navSettings: String get() = core.navSettings
    val newChat: String get() = core.newChat
    val chatHistory: String get() = core.chatHistory
    val searchChats: String get() = core.searchChats
    val renameChat: String get() = core.renameChat
    val deleteChat: String get() = core.deleteChat
    val archiveChat: String get() = core.archiveChat
    val unarchiveChat: String get() = core.unarchiveChat
    val showArchived: String get() = core.showArchived
    val exportChat: String get() = core.exportChat
    val inputPlaceholder: String get() = core.inputPlaceholder
    val send: String get() = core.send
    val stop: String get() = core.stop
    val attachFile: String get() = core.attachFile
    val attachFolder: String get() = core.attachFolder
    val attachImage: String get() = core.attachImage
    val welcomeTitle: String get() = core.welcomeTitle
    val welcomeSubtitle: String get() = core.welcomeSubtitle
    val quickPromptFiles: String get() = core.quickPromptFiles
    val quickPromptWeb: String get() = core.quickPromptWeb
    val quickPromptAudio: String get() = core.quickPromptAudio
    val quickPromptDevice: String get() = core.quickPromptDevice
    val providerLabel: String get() = core.providerLabel
    val modelLabel: String get() = core.modelLabel
    val selectProviderModel: String get() = core.selectProviderModel
    val noChatsYet: String get() = core.noChatsYet
    val activeProviderReady: String get() = core.activeProviderReady
    val providerNotConfigured: String get() = core.providerNotConfigured
    val agentActivityTitle: String get() = core.agentActivityTitle
    val stageAnalyzing: String get() = core.stageAnalyzing
    val stageDiscovering: String get() = core.stageDiscovering
    val stagePlanning: String get() = core.stagePlanning
    val stageSelectingTool: String get() = core.stageSelectingTool
    val stageExecutingTool: String get() = core.stageExecutingTool
    val stageWaitingApproval: String get() = core.stageWaitingApproval
    val stageReceivingResult: String get() = core.stageReceivingResult
    val stageVerifying: String get() = core.stageVerifying
    val stagePreparingResponse: String get() = core.stagePreparingResponse
    val elapsedLabel: String get() = core.elapsedLabel
    val showDetails: String get() = core.showDetails
    val hideDetails: String get() = core.hideDetails
    val toolStatusPending: String get() = core.toolStatusPending
    val toolStatusRunning: String get() = core.toolStatusRunning
    val toolStatusWaitingApproval: String get() = core.toolStatusWaitingApproval
    val toolStatusCompleted: String get() = core.toolStatusCompleted
    val toolStatusFailed: String get() = core.toolStatusFailed
    val toolStatusVerifying: String get() = core.toolStatusVerifying
    val toolStatusCancelled: String get() = core.toolStatusCancelled
    val verificationVerified: String get() = core.verificationVerified
    val verificationWarnings: String get() = core.verificationWarnings
    val verificationNotVerified: String get() = core.verificationNotVerified
    val verificationFailed: String get() = core.verificationFailed

    val approvalTitle: String get() = toolsApproval.approvalTitle
    val approvalOperation: String get() = toolsApproval.approvalOperation
    val approvalTarget: String get() = toolsApproval.approvalTarget
    val approvalPath: String get() = toolsApproval.approvalPath
    val approvalChangeType: String get() = toolsApproval.approvalChangeType
    val approvalRiskLevel: String get() = toolsApproval.approvalRiskLevel
    val approvalConsequence: String get() = toolsApproval.approvalConsequence
    val approvalDestructiveWarning: String get() = toolsApproval.approvalDestructiveWarning
    val approve: String get() = toolsApproval.approve
    val cancel: String get() = toolsApproval.cancel
    val viewDetails: String get() = toolsApproval.viewDetails
    val inputsLabel: String get() = toolsApproval.inputsLabel
    val outputsLabel: String get() = toolsApproval.outputsLabel
    val evidenceLabel: String get() = toolsApproval.evidenceLabel
    val tasksTitle: String get() = toolsApproval.tasksTitle
    val activeTasks: String get() = toolsApproval.activeTasks
    val completedTasks: String get() = toolsApproval.completedTasks
    val noTasksYet: String get() = toolsApproval.noTasksYet
    val pauseTask: String get() = toolsApproval.pauseTask
    val resumeTask: String get() = toolsApproval.resumeTask
    val cancelTask: String get() = toolsApproval.cancelTask
    val retryTask: String get() = toolsApproval.retryTask
    val planSteps: String get() = toolsApproval.planSteps
    val auditLogTitle: String get() = toolsApproval.auditLogTitle
    val incompleteTasksBanner: String get() = toolsApproval.incompleteTasksBanner
    val toolsTitle: String get() = toolsApproval.toolsTitle
    val searchTools: String get() = toolsApproval.searchTools
    val allCategories: String get() = toolsApproval.allCategories
    val grantedFolders: String get() = toolsApproval.grantedFolders
    val grantFolderAccess: String get() = toolsApproval.grantFolderAccess
    val noFoldersGranted: String get() = toolsApproval.noFoldersGranted
    val fullStorageEnabledStatus: String get() = toolsApproval.fullStorageEnabledStatus
    val manageStorageAccess: String get() = toolsApproval.manageStorageAccess
    val runToolTest: String get() = toolsApproval.runToolTest
    val webSessionViewer: String get() = toolsApproval.webSessionViewer
    val audioMusicStudio: String get() = toolsApproval.audioMusicStudio
    val ttsPromptHint: String get() = toolsApproval.ttsPromptHint
    val generateSpeech: String get() = toolsApproval.generateSpeech
    val musicPromptHint: String get() = toolsApproval.musicPromptHint
    val generateMusic: String get() = toolsApproval.generateMusic
    val playAudio: String get() = toolsApproval.playAudio
    val stopAudio: String get() = toolsApproval.stopAudio
    val memoryTitle: String get() = toolsApproval.memoryTitle
    val shortTermMemory: String get() = toolsApproval.shortTermMemory
    val longTermMemory: String get() = toolsApproval.longTermMemory
    val operationalMemory: String get() = toolsApproval.operationalMemory
    val searchMemory: String get() = toolsApproval.searchMemory
    val addMemory: String get() = toolsApproval.addMemory
    val memoryKeyHint: String get() = toolsApproval.memoryKeyHint
    val memoryValueHint: String get() = toolsApproval.memoryValueHint
    val clearMemory: String get() = toolsApproval.clearMemory
    val noMemoryItems: String get() = toolsApproval.noMemoryItems

    val settingsTitle: String get() = settings.settingsTitle
    val settingsGeneral: String get() = settings.settingsGeneral
    val settingsAiProviders: String get() = settings.settingsAiProviders
    val settingsTokenContext: String get() = settings.settingsTokenContext
    val settingsAgentBehavior: String get() = settings.settingsAgentBehavior
    val settingsPermissionsSecurity: String get() = settings.settingsPermissionsSecurity
    val settingsMemory: String get() = settings.settingsMemory
    val settingsTools: String get() = settings.settingsTools
    val settingsWebResearch: String get() = settings.settingsWebResearch
    val settingsNotifications: String get() = settings.settingsNotifications
    val settingsAbout: String get() = settings.settingsAbout
    val appLanguage: String get() = settings.appLanguage
    val systemDefault: String get() = settings.systemDefault
    val themeMode: String get() = settings.themeMode
    val themeSystem: String get() = settings.themeSystem
    val themeLight: String get() = settings.themeLight
    val themeDark: String get() = settings.themeDark
    val fontSize: String get() = settings.fontSize
    val fontSmall: String get() = settings.fontSmall
    val fontMedium: String get() = settings.fontMedium
    val fontLarge: String get() = settings.fontLarge
    val enableAnimations: String get() = settings.enableAnimations
    val addProviderConnection: String get() = settings.addProviderConnection
    val connectionName: String get() = settings.connectionName
    val apiKeyLabel: String get() = settings.apiKeyLabel
    val baseUrlLabel: String get() = settings.baseUrlLabel
    val defaultModelLabel: String get() = settings.defaultModelLabel
    val testConnection: String get() = settings.testConnection
    val refreshModels: String get() = settings.refreshModels
    val setDefaultProvider: String get() = settings.setDefaultProvider
    val deleteConnection: String get() = settings.deleteConnection
    val save: String get() = settings.save
    val edit: String get() = settings.edit
    val delete: String get() = settings.delete
    val close: String get() = settings.close
    val copy: String get() = settings.copy
    val copied: String get() = settings.copied
    val maxInputTokens: String get() = settings.maxInputTokens
    val maxOutputTokens: String get() = settings.maxOutputTokens
    val contextWindowLabel: String get() = settings.contextWindowLabel
    val minAllowedPrefix: String get() = settings.minAllowedPrefix
    val tokenLimitError: String get() = settings.tokenLimitError
    val autoSummarize: String get() = settings.autoSummarize
    val usageLedgerTitle: String get() = settings.usageLedgerTitle
    val estimatedBadge: String get() = settings.estimatedBadge
    val realUsageBadge: String get() = settings.realUsageBadge
    val inputTokensLabel: String get() = settings.inputTokensLabel
    val outputTokensLabel: String get() = settings.outputTokensLabel
    val totalTokensLabel: String get() = settings.totalTokensLabel
    val approvalModeLabel: String get() = settings.approvalModeLabel
    val approvalAskEveryTime: String get() = settings.approvalAskEveryTime
    val approvalTrustedOps: String get() = settings.approvalTrustedOps
    val approvalCustomPolicy: String get() = settings.approvalCustomPolicy
    val maxStepsPerTask: String get() = settings.maxStepsPerTask
    val maxRetriesLabel: String get() = settings.maxRetriesLabel
    val parallelExecutionLabel: String get() = settings.parallelExecutionLabel
    val memoryEnabledLabel: String get() = settings.memoryEnabledLabel
    val webResearchEnabled: String get() = settings.webResearchEnabled
    val searchEngineLabel: String get() = settings.searchEngineLabel
    val maxSearchResults: String get() = settings.maxSearchResults
    val clearResearchCache: String get() = settings.clearResearchCache

    val onboardingTitle: String get() = onboardingAbout.onboardingTitle
    val onboardingSubtitle: String get() = onboardingAbout.onboardingSubtitle
    val capabilityReadiness: String get() = onboardingAbout.capabilityReadiness
    val essentialPermissions: String get() = onboardingAbout.essentialPermissions
    val optionalPermissions: String get() = onboardingAbout.optionalPermissions
    val getStarted: String get() = onboardingAbout.getStarted
    val grantPermission: String get() = onboardingAbout.grantPermission
    val permissionGranted: String get() = onboardingAbout.permissionGranted
    val permissionNotGranted: String get() = onboardingAbout.permissionNotGranted
    val versionLabel: String get() = onboardingAbout.versionLabel
    val buildLabel: String get() = onboardingAbout.buildLabel
    val packageIdLabel: String get() = onboardingAbout.packageIdLabel
    val openSourceTitle: String get() = onboardingAbout.openSourceTitle
    val architectureNote: String get() = onboardingAbout.architectureNote
    val mandatoryPermissionsTitle: String get() = onboardingAbout.mandatoryPermissionsTitle
    val allPermissionsRequiredBanner: String get() = onboardingAbout.allPermissionsRequiredBanner
    val allPermissionsRequiredWarning: String get() = onboardingAbout.allPermissionsRequiredWarning
    val grantAllPermissions: String get() = onboardingAbout.grantAllPermissions
    val openAppSettings: String get() = onboardingAbout.openAppSettings
    val permissionsProgressLabel: String get() = onboardingAbout.permissionsProgressLabel
    val aboutExecutiveTagline: String get() = onboardingAbout.aboutExecutiveTagline
    val aboutDeveloperSectionTitle: String get() = onboardingAbout.aboutDeveloperSectionTitle
    val aboutDeveloperRoleLabel: String get() = onboardingAbout.aboutDeveloperRoleLabel
    val aboutSpecsSectionTitle: String get() = onboardingAbout.aboutSpecsSectionTitle
    val aboutExecutionCoreLabel: String get() = onboardingAbout.aboutExecutionCoreLabel
    val aboutExecutionCoreValue: String get() = onboardingAbout.aboutExecutionCoreValue
    val aboutPlatformLabel: String get() = onboardingAbout.aboutPlatformLabel
    val aboutPlatformValue: String get() = onboardingAbout.aboutPlatformValue
    val aboutPrivacyLabel: String get() = onboardingAbout.aboutPrivacyLabel
    val aboutPrivacyValue: String get() = onboardingAbout.aboutPrivacyValue
    val aboutCopyrightFooter: String get() = onboardingAbout.aboutCopyrightFooter
    val comingSoonBadge: String get() = onboardingAbout.comingSoonBadge
    val appBuilderComingSoonTitle: String get() = onboardingAbout.appBuilderComingSoonTitle
    val appBuilderComingSoonPill: String get() = onboardingAbout.appBuilderComingSoonPill
    val appBuilderComingSoonBody: String get() = onboardingAbout.appBuilderComingSoonBody
    val appBuilderComingSoonHighlight1: String get() = onboardingAbout.appBuilderComingSoonHighlight1
    val appBuilderComingSoonHighlight2: String get() = onboardingAbout.appBuilderComingSoonHighlight2
    val appBuilderComingSoonHighlight3: String get() = onboardingAbout.appBuilderComingSoonHighlight3
    val appBuilderComingSoonButton: String get() = onboardingAbout.appBuilderComingSoonButton
    val welcomeSlide1Badge: String get() = onboardingAbout.welcomeSlide1Badge
    val welcomeSlide1Title: String get() = onboardingAbout.welcomeSlide1Title
    val welcomeSlide1Body: String get() = onboardingAbout.welcomeSlide1Body
    val welcomeSlide1Chip1: String get() = onboardingAbout.welcomeSlide1Chip1
    val welcomeSlide1Chip2: String get() = onboardingAbout.welcomeSlide1Chip2
    val welcomeSlide1Chip3: String get() = onboardingAbout.welcomeSlide1Chip3
    val welcomeSlide2Badge: String get() = onboardingAbout.welcomeSlide2Badge
    val welcomeSlide2Title: String get() = onboardingAbout.welcomeSlide2Title
    val welcomeSlide2Body: String get() = onboardingAbout.welcomeSlide2Body
    val welcomeSlide2Chip1: String get() = onboardingAbout.welcomeSlide2Chip1
    val welcomeSlide2Chip2: String get() = onboardingAbout.welcomeSlide2Chip2
    val welcomeSlide2Chip3: String get() = onboardingAbout.welcomeSlide2Chip3
    val welcomeSlide3Badge: String get() = onboardingAbout.welcomeSlide3Badge
    val welcomeSlide3Title: String get() = onboardingAbout.welcomeSlide3Title
    val welcomeSlide3Body: String get() = onboardingAbout.welcomeSlide3Body
    val welcomeSlide3Chip1: String get() = onboardingAbout.welcomeSlide3Chip1
    val welcomeSlide3Chip2: String get() = onboardingAbout.welcomeSlide3Chip2
    val welcomeSlide3Chip3: String get() = onboardingAbout.welcomeSlide3Chip3
    val welcomeSlide4Badge: String get() = onboardingAbout.welcomeSlide4Badge
    val welcomeSlide4Title: String get() = onboardingAbout.welcomeSlide4Title
    val welcomeSlide4Body: String get() = onboardingAbout.welcomeSlide4Body
    val welcomeSlide4Chip1: String get() = onboardingAbout.welcomeSlide4Chip1
    val welcomeSlide4Chip2: String get() = onboardingAbout.welcomeSlide4Chip2
    val welcomeSlide4Chip3: String get() = onboardingAbout.welcomeSlide4Chip3
    val welcomeNext: String get() = onboardingAbout.welcomeNext
    val welcomeBack: String get() = onboardingAbout.welcomeBack
    val welcomeSkip: String get() = onboardingAbout.welcomeSkip
    val welcomeGetStarted: String get() = onboardingAbout.welcomeGetStarted

    val retryAction: String get() = runtime.retryAction
    val openSettingsAction: String get() = runtime.openSettingsAction
    val technicalDetailsLabel: String get() = runtime.technicalDetailsLabel
    val errorTitleNetwork: String get() = runtime.errorTitleNetwork
    val errorTitleTimeout: String get() = runtime.errorTitleTimeout
    val errorTitleAuth: String get() = runtime.errorTitleAuth
    val errorTitleQuota: String get() = runtime.errorTitleQuota
    val errorTitleModel: String get() = runtime.errorTitleModel
    val errorTitleProtocol: String get() = runtime.errorTitleProtocol
    val errorTitlePermission: String get() = runtime.errorTitlePermission
    val errorTitleServer: String get() = runtime.errorTitleServer
    val errorTitleGeneric: String get() = runtime.errorTitleGeneric
    val jumpToBottom: String get() = runtime.jumpToBottom
    val memoryCurrentChatFilter: String get() = runtime.memoryCurrentChatFilter
    val memoryAllChatsFilter: String get() = runtime.memoryAllChatsFilter
    val memoryGlobalLongTermNote: String get() = runtime.memoryGlobalLongTermNote
    val memoryPerChatShortTermNote: String get() = runtime.memoryPerChatShortTermNote
    val webSearchGrounding: String get() = runtime.webSearchGrounding
    val googleSearchGroundingTitle: String get() = runtime.googleSearchGroundingTitle
    val googleSearchGroundingDesc: String get() = runtime.googleSearchGroundingDesc
    val terminalConsoleTitle: String get() = runtime.terminalConsoleTitle
    val terminalPlaceholder: String get() = runtime.terminalPlaceholder
    val runCommand: String get() = runtime.runCommand
    val resetSession: String get() = runtime.resetSession
    val saveTerminalLog: String get() = runtime.saveTerminalLog
    val terminalLogSaved: String get() = runtime.terminalLogSaved
    val previousCommand: String get() = runtime.previousCommand
    val nextCommand: String get() = runtime.nextCommand
    val terminalSuggestions: String get() = runtime.terminalSuggestions
    val checkpointSavedPrefix: String get() = runtime.checkpointSavedPrefix
    val backgroundServiceRunning: String get() = runtime.backgroundServiceRunning
    val backgroundTaskCompletedTitle: String get() = runtime.backgroundTaskCompletedTitle
    val backgroundTaskFailedTitle: String get() = runtime.backgroundTaskFailedTitle
    val backgroundApprovalNeededTitle: String get() = runtime.backgroundApprovalNeededTitle
    val codingProjectsTitle: String get() = runtime.codingProjectsTitle
    val codingProjectsRootLabel: String get() = runtime.codingProjectsRootLabel
    val noCodingProjectsYet: String get() = runtime.noCodingProjectsYet
    val exportProjectZip: String get() = runtime.exportProjectZip
    val projectFilesCountSuffix: String get() = runtime.projectFilesCountSuffix
    val projectTreePreviewTitle: String get() = runtime.projectTreePreviewTitle
    val selectText: String get() = runtime.selectText
    val share: String get() = runtime.share
    val selectTextHint: String get() = runtime.selectTextHint

    val stageWaitingRetryBackoff: String get() = resilienceProvider.stageWaitingRetryBackoff
    val stageWaitingNetwork: String get() = resilienceProvider.stageWaitingNetwork
    val stageWaitingQuota: String get() = resilienceProvider.stageWaitingQuota
    val resumeFromCheckpointAction: String get() = resilienceProvider.resumeFromCheckpointAction
    val switchModelOrKeyAction: String get() = resilienceProvider.switchModelOrKeyAction
    val autoResumeWaitingBanner: String get() = resilienceProvider.autoResumeWaitingBanner
    val waitingForQuotaBanner: String get() = resilienceProvider.waitingForQuotaBanner
    val offlineStatusBadge: String get() = resilienceProvider.offlineStatusBadge
    val fallbackModelLabel: String get() = resilienceProvider.fallbackModelLabel
    val autoResumeNetworkSetting: String get() = resilienceProvider.autoResumeNetworkSetting
    val autoFailoverModelSetting: String get() = resilienceProvider.autoFailoverModelSetting
    val backgroundWaitingNetworkTitle: String get() = resilienceProvider.backgroundWaitingNetworkTitle
    val backgroundWaitingQuotaTitle: String get() = resilienceProvider.backgroundWaitingQuotaTitle
    val backgroundAutoResumedTitle: String get() = resilienceProvider.backgroundAutoResumedTitle
    val apiKeyRequiredToSend: String get() = resilienceProvider.apiKeyRequiredToSend
    val activeTaskInAnotherChat: String get() = resilienceProvider.activeTaskInAnotherChat
    val openActiveChat: String get() = resilienceProvider.openActiveChat
    val editProviderConnection: String get() = resilienceProvider.editProviderConnection
    val customProtocolLabel: String get() = resilienceProvider.customProtocolLabel
    val endpointPathLabel: String get() = resilienceProvider.endpointPathLabel
    val apiKeyOptionalLabel: String get() = resilienceProvider.apiKeyOptionalLabel
    val optionalBadge: String get() = resilienceProvider.optionalBadge
    val customBaseUrlRequiredError: String get() = resilienceProvider.customBaseUrlRequiredError
    val modelIdRequiredError: String get() = resilienceProvider.modelIdRequiredError
    val geminiApiKeyHint: String get() = resilienceProvider.geminiApiKeyHint
    val settingsSearchHint: String get() = resilienceProvider.settingsSearchHint
    val settingsGroupCore: String get() = resilienceProvider.settingsGroupCore
    val settingsGroupSystem: String get() = resilienceProvider.settingsGroupSystem
    val settingsGroupPersonalization: String get() = resilienceProvider.settingsGroupPersonalization
    val settingsAppearanceTitle: String get() = resilienceProvider.settingsAppearanceTitle
    val settingsNotificationsTaskComplete: String get() = resilienceProvider.settingsNotificationsTaskComplete
    val settingsNotificationsTaskFailed: String get() = resilienceProvider.settingsNotificationsTaskFailed
    val settingsNotificationsApproval: String get() = resilienceProvider.settingsNotificationsApproval
    val settingsFontPreviewSample: String get() = resilienceProvider.settingsFontPreviewSample
    val settingsActiveEngineLabel: String get() = resilienceProvider.settingsActiveEngineLabel
    val settingsManageProvidersAction: String get() = resilienceProvider.settingsManageProvidersAction
    val settingsTapToSelect: String get() = resilienceProvider.settingsTapToSelect
    val approvalAskEveryTimeDesc: String get() = resilienceProvider.approvalAskEveryTimeDesc
    val approvalTrustedOpsDesc: String get() = resilienceProvider.approvalTrustedOpsDesc
    val approvalCustomPolicyDesc: String get() = resilienceProvider.approvalCustomPolicyDesc
    val chatProvidersSectionTitle: String get() = resilienceProvider.chatProvidersSectionTitle
    val imageServicesSectionTitle: String get() = resilienceProvider.imageServicesSectionTitle
    val imageServicesOnlyNote: String get() = resilienceProvider.imageServicesOnlyNote
    val addImageService: String get() = resilienceProvider.addImageService
    val editImageService: String get() = resilienceProvider.editImageService
    val imageFallbackActiveTitle: String get() = resilienceProvider.imageFallbackActiveTitle
    val imageFallbackActiveDesc: String get() = resilienceProvider.imageFallbackActiveDesc
    val imageServiceTypeLabel: String get() = resilienceProvider.imageServiceTypeLabel
    val toolsExecutedSummaryFormat: String get() = resilienceProvider.toolsExecutedSummaryFormat
    val toolsSingleExecutedLabel: String get() = resilienceProvider.toolsSingleExecutedLabel
    val toolsFailedCountSuffix: String get() = resilienceProvider.toolsFailedCountSuffix
    val maxStepsPerTaskDesc: String get() = resilienceProvider.maxStepsPerTaskDesc
    val maxRetriesDesc: String get() = resilienceProvider.maxRetriesDesc
    val taskLimitReachedNote: String get() = resilienceProvider.taskLimitReachedNote
    val customTrustedToolsTitle: String get() = resilienceProvider.customTrustedToolsTitle
    val customTrustedToolsDesc: String get() = resilienceProvider.customTrustedToolsDesc
    val trustedBadge: String get() = resilienceProvider.trustedBadge
    val askEveryTimeBadge: String get() = resilienceProvider.askEveryTimeBadge
    val tokenHeavyWorkloadAdvisoryTitle: String get() = resilienceProvider.tokenHeavyWorkloadAdvisoryTitle
    val tokenHeavyWorkloadAdvisoryDesc: String get() = resilienceProvider.tokenHeavyWorkloadAdvisoryDesc
    val agentBehaviorHeavyAdvisoryTitle: String get() = resilienceProvider.agentBehaviorHeavyAdvisoryTitle
    val agentBehaviorHeavyAdvisoryDesc: String get() = resilienceProvider.agentBehaviorHeavyAdvisoryDesc
    val quickTokenPresetsLabel: String get() = resilienceProvider.quickTokenPresetsLabel
    val stageThinkingPrefix: String get() = resilienceProvider.stageThinkingPrefix
    val chatAgentName: String get() = resilienceProvider.chatAgentName
    val navAgent: String get() = agentScreen.navAgent
    val agentScreenTitle: String get() = agentScreen.agentScreenTitle
    val agentScreenSubtitle: String get() = agentScreen.agentScreenSubtitle
    val agentStartButton: String get() = agentScreen.agentStartButton
    val agentPreparingLabel: String get() = agentScreen.agentPreparingLabel
    val agentActiveStopLabel: String get() = agentScreen.agentActiveStopLabel
    val agentPermissionStatusReady: String get() = agentScreen.agentPermissionStatusReady
    val agentPermissionStatusMissing: String get() = agentScreen.agentPermissionStatusMissing
    val agentOverlayRunningBadge: String get() = agentScreen.agentOverlayRunningBadge
    val agentHowItWorksTitle: String get() = agentScreen.agentHowItWorksTitle
    val agentHowItWorksDesc: String get() = agentScreen.agentHowItWorksDesc
    val agentPrivacyNoteTitle: String get() = agentScreen.agentPrivacyNoteTitle
    val agentPrivacyNoteDesc: String get() = agentScreen.agentPrivacyNoteDesc
    val agentGuideTitle: String get() = agentScreen.agentGuideTitle
    val agentGuideBody: String get() = agentScreen.agentGuideBody
    val agentOpenAccessibilitySettings: String get() = agentScreen.agentOpenAccessibilitySettings
    val agentOpenAppInfo: String get() = agentScreen.agentOpenAppInfo
    val agentMiniChatTitle: String get() = agentScreen.agentMiniChatTitle
    val agentMiniChatNewChat: String get() = agentScreen.agentMiniChatNewChat
    val agentMiniChatStopMode: String get() = agentScreen.agentMiniChatStopMode
    val agentMiniChatMinimize: String get() = agentScreen.agentMiniChatMinimize
    val agentMiniChatEmptyTitle: String get() = agentScreen.agentMiniChatEmptyTitle
    val agentMiniChatEmptyDesc: String get() = agentScreen.agentMiniChatEmptyDesc
    val agentMiniChatPlaceholder: String get() = agentScreen.agentMiniChatPlaceholder
    val agentRunningPillWorking: String get() = agentScreen.agentRunningPillWorking
    val agentRunningPillTapExpand: String get() = agentScreen.agentRunningPillTapExpand
    val agentAccessibilityChatBadge: String get() = agentScreen.agentAccessibilityChatBadge
    val agentChatLockedTitle: String get() = agentScreen.agentChatLockedTitle
    val agentChatLockedMessage: String get() = agentScreen.agentChatLockedMessage
    val agentGoToAgentScreen: String get() = agentScreen.agentGoToAgentScreen
    val agentActiveChatsCountFormat: String get() = agentScreen.agentActiveChatsCountFormat
    val agentCursorThinking: String get() = agentScreen.agentCursorThinking
    val agentCursorInspecting: String get() = agentScreen.agentCursorInspecting
    val agentCursorClick: String get() = agentScreen.agentCursorClick
    val agentCursorType: String get() = agentScreen.agentCursorType
    val agentCursorScroll: String get() = agentScreen.agentCursorScroll
    val agentCursorHold: String get() = agentScreen.agentCursorHold
    val agentCursorSwipe: String get() = agentScreen.agentCursorSwipe
    val screenAgentName: String get() = agentScreen.screenAgentName

    val navAppAgent: String get() = appBuilder.navAppAgent
    val appBuilderTitle: String get() = appBuilder.appBuilderTitle
    val appBuilderSubtitle: String get() = appBuilder.appBuilderSubtitle
    val appBuilderNewChat: String get() = appBuilder.appBuilderNewChat
    val appBuilderHistory: String get() = appBuilder.appBuilderHistory
    val appBuilderEmptyTitle: String get() = appBuilder.appBuilderEmptyTitle
    val appBuilderEmptyDesc: String get() = appBuilder.appBuilderEmptyDesc
    val appBuilderPlaceholder: String get() = appBuilder.appBuilderPlaceholder
    val appBuilderQuickPrompt1: String get() = appBuilder.appBuilderQuickPrompt1
    val appBuilderQuickPrompt2: String get() = appBuilder.appBuilderQuickPrompt2
    val appBuilderQuickPrompt3: String get() = appBuilder.appBuilderQuickPrompt3
    val appBuilderTokenNoticeTitle: String get() = appBuilder.appBuilderTokenNoticeTitle
    val appBuilderTokenNoticeBody: String get() = appBuilder.appBuilderTokenNoticeBody
    val appBuilderTokenNoticeAcknowledge: String get() = appBuilder.appBuilderTokenNoticeAcknowledge
    val appBuilderNoProject: String get() = appBuilder.appBuilderNoProject
    val appBuilderCreateProject: String get() = appBuilder.appBuilderCreateProject
    val appBuilderSwitchProject: String get() = appBuilder.appBuilderSwitchProject
    val appBuilderProjectConfig: String get() = appBuilder.appBuilderProjectConfig
    val appBuilderProjectName: String get() = appBuilder.appBuilderProjectName
    val appBuilderPackageName: String get() = appBuilder.appBuilderPackageName
    val appBuilderAppName: String get() = appBuilder.appBuilderAppName
    val appBuilderJavaVersion: String get() = appBuilder.appBuilderJavaVersion
    val appBuilderBuildVariant: String get() = appBuilder.appBuilderBuildVariant
    val appBuilderMinSdk: String get() = appBuilder.appBuilderMinSdk
    val appBuilderTargetSdk: String get() = appBuilder.appBuilderTargetSdk
    val appBuilderDebug: String get() = appBuilder.appBuilderDebug
    val appBuilderRelease: String get() = appBuilder.appBuilderRelease
    val appBuilderViewBinding: String get() = appBuilder.appBuilderViewBinding
    val appBuilderBuildAction: String get() = appBuilder.appBuilderBuildAction
    val appBuilderCancelBuild: String get() = appBuilder.appBuilderCancelBuild
    val appBuilderInstallApk: String get() = appBuilder.appBuilderInstallApk
    val appBuilderOpenApp: String get() = appBuilder.appBuilderOpenApp
    val appBuilderConsoleTitle: String get() = appBuilder.appBuilderConsoleTitle
    val appBuilderTabLogs: String get() = appBuilder.appBuilderTabLogs
    val appBuilderTabSteps: String get() = appBuilder.appBuilderTabSteps
    val appBuilderTabProblems: String get() = appBuilder.appBuilderTabProblems
    val appBuilderTabApk: String get() = appBuilder.appBuilderTabApk
    val appBuilderNoLogs: String get() = appBuilder.appBuilderNoLogs
    val appBuilderNoProblems: String get() = appBuilder.appBuilderNoProblems
    val appBuilderNoApkYet: String get() = appBuilder.appBuilderNoApkYet
    val appBuilderBuilding: String get() = appBuilder.appBuilderBuilding
    val appBuilderBuildSucceeded: String get() = appBuilder.appBuilderBuildSucceeded
    val appBuilderBuildFailed: String get() = appBuilder.appBuilderBuildFailed
    val appBuilderInstallFirstHint: String get() = appBuilder.appBuilderInstallFirstHint
    val appBuilderApkSizeLabel: String get() = appBuilder.appBuilderApkSizeLabel
    val appBuilderVerifyStatusLabel: String get() = appBuilder.appBuilderVerifyStatusLabel
    val appBuilderBuildNowPrompt: String get() = appBuilder.appBuilderBuildNowPrompt
    val settingsAppAgentTitle: String get() = appBuilder.settingsAppAgentTitle
    val settingsAppAgentSubtitle: String get() = appBuilder.settingsAppAgentSubtitle
    val appBuilderExecutionLimitsTitle: String get() = appBuilder.appBuilderExecutionLimitsTitle
    val appBuilderMaxStepsLabel: String get() = appBuilder.appBuilderMaxStepsLabel
    val appBuilderMaxRetriesLabel: String get() = appBuilder.appBuilderMaxRetriesLabel
    val appBuilderMaxFixAttemptsLabel: String get() = appBuilder.appBuilderMaxFixAttemptsLabel
    val appBuilderTimeoutSecLabel: String get() = appBuilder.appBuilderTimeoutSecLabel
    val appBuilderTokenLimitsTitle: String get() = appBuilder.appBuilderTokenLimitsTitle
    val appBuilderDefaultBuildConfigTitle: String get() = appBuilder.appBuilderDefaultBuildConfigTitle
    val appBuilderTogglesTitle: String get() = appBuilder.appBuilderTogglesTitle
    val appBuilderAutoBuildAfterEdit: String get() = appBuilder.appBuilderAutoBuildAfterEdit
    val appBuilderAutoInstallAfterBuild: String get() = appBuilder.appBuilderAutoInstallAfterBuild
    val appBuilderAllowTerminal: String get() = appBuilder.appBuilderAllowTerminal
    val appBuilderAllowWebSearch: String get() = appBuilder.appBuilderAllowWebSearch
    val appBuilderResetTokenNotice: String get() = appBuilder.appBuilderResetTokenNotice
    val appBuilderBuildCancelled: String get() = appBuilder.appBuilderBuildCancelled
    val appBuilderRepositories: String get() = appBuilder.appBuilderRepositories
    val appBuilderManageRepos: String get() = appBuilder.appBuilderManageRepos
    val appBuilderAddRepo: String get() = appBuilder.appBuilderAddRepo
    val appBuilderEditRepo: String get() = appBuilder.appBuilderEditRepo
    val appBuilderRepoName: String get() = appBuilder.appBuilderRepoName
    val appBuilderRepoUrl: String get() = appBuilder.appBuilderRepoUrl
    val appBuilderRepoPriority: String get() = appBuilder.appBuilderRepoPriority
    val appBuilderResetDefaultRepos: String get() = appBuilder.appBuilderResetDefaultRepos
    val appBuilderNoReposConfigured: String get() = appBuilder.appBuilderNoReposConfigured
    val appBuilderMoveUp: String get() = appBuilder.appBuilderMoveUp
    val appBuilderMoveDown: String get() = appBuilder.appBuilderMoveDown
    val appBuilderIconCatalog: String get() = appBuilder.appBuilderIconCatalog
    val appBuilderBrowseIcons: String get() = appBuilder.appBuilderBrowseIcons
    val appBuilderSearchIcons: String get() = appBuilder.appBuilderSearchIcons
    val appBuilderAllCategories: String get() = appBuilder.appBuilderAllCategories
    val appBuilderAddIcon: String get() = appBuilder.appBuilderAddIcon
    val appBuilderCustomIconName: String get() = appBuilder.appBuilderCustomIconName
    val appBuilderIconTintHex: String get() = appBuilder.appBuilderIconTintHex
    val appBuilderIconAddedFormat: String get() = appBuilder.appBuilderIconAddedFormat
    val appBuilderBuildWaitingAiConfirm: String get() = appBuilder.appBuilderBuildWaitingAiConfirm
    val appBuilderLockedDuringAi: String get() = appBuilder.appBuilderLockedDuringAi
    val appBuilderAgentName: String get() = appBuilder.appBuilderAgentName
    val appBuilderIconGenTitle: String get() = appBuilder.appBuilderIconGenTitle
    val appBuilderIconGenEnable: String get() = appBuilder.appBuilderIconGenEnable
    val appBuilderIconGenEnableDesc: String get() = appBuilder.appBuilderIconGenEnableDesc
    val appBuilderIconGenServiceLabel: String get() = appBuilder.appBuilderIconGenServiceLabel
    val appBuilderIconGenAutoService: String get() = appBuilder.appBuilderIconGenAutoService
    val appBuilderIconGenModelLabel: String get() = appBuilder.appBuilderIconGenModelLabel
    val appBuilderIconGenModelPlaceholder: String get() = appBuilder.appBuilderIconGenModelPlaceholder
    val appBuilderIconGenStyleLabel: String get() = appBuilder.appBuilderIconGenStyleLabel
    val appBuilderIconGenStylePlaceholder: String get() = appBuilder.appBuilderIconGenStylePlaceholder
    val appBuilderIconGenNote: String get() = appBuilder.appBuilderIconGenNote

    val navVideoAgent: String get() = videoAgent.navVideoAgent
    val videoAgentTitle: String get() = videoAgent.videoAgentTitle
    val videoAgentSubtitle: String get() = videoAgent.videoAgentSubtitle
    val videoAgentAgentName: String get() = videoAgent.videoAgentAgentName
    val videoAgentNewChat: String get() = videoAgent.videoAgentNewChat
    val videoAgentHistory: String get() = videoAgent.videoAgentHistory
    val videoAgentEmptyTitle: String get() = videoAgent.videoAgentEmptyTitle
    val videoAgentEmptyDesc: String get() = videoAgent.videoAgentEmptyDesc
    val videoAgentPlaceholder: String get() = videoAgent.videoAgentPlaceholder
    val videoAgentQuickPrompt1: String get() = videoAgent.videoAgentQuickPrompt1
    val videoAgentQuickPrompt2: String get() = videoAgent.videoAgentQuickPrompt2
    val videoAgentQuickPrompt3: String get() = videoAgent.videoAgentQuickPrompt3
    val videoAgentSttRequiredGateMessage: String get() = videoAgent.videoAgentSttRequiredGateMessage
    val videoAgentSttRequiredBannerTitle: String get() = videoAgent.videoAgentSttRequiredBannerTitle
    val videoAgentSttRequiredBannerBody: String get() = videoAgent.videoAgentSttRequiredBannerBody
    val videoAgentOpenSttSettings: String get() = videoAgent.videoAgentOpenSttSettings
    val videoAgentPickVideo: String get() = videoAgent.videoAgentPickVideo
    val videoAgentReplaceVideo: String get() = videoAgent.videoAgentReplaceVideo
    val videoAgentUploadTitle: String get() = videoAgent.videoAgentUploadTitle
    val videoAgentUploadSubtitle: String get() = videoAgent.videoAgentUploadSubtitle
    val videoAgentSourceTab: String get() = videoAgent.videoAgentSourceTab
    val videoAgentEditedTab: String get() = videoAgent.videoAgentEditedTab
    val videoAgentRenderMp4: String get() = videoAgent.videoAgentRenderMp4
    val videoAgentRendering: String get() = videoAgent.videoAgentRendering
    val videoAgentSaveToGallery: String get() = videoAgent.videoAgentSaveToGallery
    val videoAgentShare: String get() = videoAgent.videoAgentShare
    val videoAgentSavedGalleryPrefix: String get() = videoAgent.videoAgentSavedGalleryPrefix
    val videoAgentPreviewFrameAction: String get() = videoAgent.videoAgentPreviewFrameAction
    val videoAgentAssetLibraryTitle: String get() = videoAgent.videoAgentAssetLibraryTitle
    val videoAgentAssetAll: String get() = videoAgent.videoAgentAssetAll
    val videoAgentAssetMusic: String get() = videoAgent.videoAgentAssetMusic
    val videoAgentAssetOverlays: String get() = videoAgent.videoAgentAssetOverlays
    val videoAgentImportAudio: String get() = videoAgent.videoAgentImportAudio
    val videoAgentNoAssets: String get() = videoAgent.videoAgentNoAssets
    val videoAgentAssetUseInPrompt: String get() = videoAgent.videoAgentAssetUseInPrompt
    val videoAgentTokenNoticeTitle: String get() = videoAgent.videoAgentTokenNoticeTitle
    val videoAgentTokenNoticeBody: String get() = videoAgent.videoAgentTokenNoticeBody
    val videoAgentTokenNoticeAcknowledge: String get() = videoAgent.videoAgentTokenNoticeAcknowledge
    val sttServicesSectionTitle: String get() = videoAgent.sttServicesSectionTitle
    val sttServicesOnlyNote: String get() = videoAgent.sttServicesOnlyNote
    val sttMissingWarningBanner: String get() = videoAgent.sttMissingWarningBanner
    val addSttService: String get() = videoAgent.addSttService
    val editSttService: String get() = videoAgent.editSttService
    val sttServiceTypeLabel: String get() = videoAgent.sttServiceTypeLabel
    val settingsVideoAgentTitle: String get() = videoAgent.settingsVideoAgentTitle
    val settingsVideoAgentSubtitle: String get() = videoAgent.settingsVideoAgentSubtitle
    val videoAgentSettingsDesc: String get() = videoAgent.videoAgentSettingsDesc
    val videoAgentExecutionLimitsTitle: String get() = videoAgent.videoAgentExecutionLimitsTitle
    val videoAgentMaxStepsLabel: String get() = videoAgent.videoAgentMaxStepsLabel
    val videoAgentMaxRetriesLabel: String get() = videoAgent.videoAgentMaxRetriesLabel
    val videoAgentTimeoutSecLabel: String get() = videoAgent.videoAgentTimeoutSecLabel
    val videoAgentTokenLimitsTitle: String get() = videoAgent.videoAgentTokenLimitsTitle
    val videoAgentExportDefaultsTitle: String get() = videoAgent.videoAgentExportDefaultsTitle
    val videoAgentResolutionLabel: String get() = videoAgent.videoAgentResolutionLabel
    val videoAgentSubtitleStyleLabel: String get() = videoAgent.videoAgentSubtitleStyleLabel
    val videoAgentAutoDucking: String get() = videoAgent.videoAgentAutoDucking
    val videoAgentAutoSaveGallery: String get() = videoAgent.videoAgentAutoSaveGallery
    val videoAgentToolsTitle: String get() = videoAgent.videoAgentToolsTitle
    val videoAgentAllowWebSearch: String get() = videoAgent.videoAgentAllowWebSearch
    val videoAgentAllowWebSearchDesc: String get() = videoAgent.videoAgentAllowWebSearchDesc
    val videoAgentAllowImageGen: String get() = videoAgent.videoAgentAllowImageGen
    val videoAgentAllowImageGenDesc: String get() = videoAgent.videoAgentAllowImageGenDesc
    val videoAgentImageServiceLabel: String get() = videoAgent.videoAgentImageServiceLabel
    val videoAgentImageModelLabel: String get() = videoAgent.videoAgentImageModelLabel
    val videoAgentResetTokenNotice: String get() = videoAgent.videoAgentResetTokenNotice
    val videoAgentSubtitleModernBox: String get() = videoAgent.videoAgentSubtitleModernBox
    val videoAgentSubtitleCleanOutline: String get() = videoAgent.videoAgentSubtitleCleanOutline
    val videoAgentSubtitleYellowPop: String get() = videoAgent.videoAgentSubtitleYellowPop
    val videoAgentSubtitleMinimalTop: String get() = videoAgent.videoAgentSubtitleMinimalTop
    val videoAgentStatDuration: String get() = videoAgent.videoAgentStatDuration
    val videoAgentStatCuts: String get() = videoAgent.videoAgentStatCuts
    val videoAgentStatSubs: String get() = videoAgent.videoAgentStatSubs
    val videoAgentStatOverlays: String get() = videoAgent.videoAgentStatOverlays
    val videoAgentStatMusic: String get() = videoAgent.videoAgentStatMusic
    val videoAgentStatGrade: String get() = videoAgent.videoAgentStatGrade
    val navAgents: String get() = videoAgent.navAgents
    val navWorkspace: String get() = videoAgent.navWorkspace
    val agentsHubTitle: String get() = videoAgent.agentsHubTitle
    val agentsHubSubtitle: String get() = videoAgent.agentsHubSubtitle
    val agentsHubOpenStudio: String get() = videoAgent.agentsHubOpenStudio
    val agentsHubActiveBadge: String get() = videoAgent.agentsHubActiveBadge
    val agentsHubReadyBadge: String get() = videoAgent.agentsHubReadyBadge
    val agentsHubNeedsSetupBadge: String get() = videoAgent.agentsHubNeedsSetupBadge
    val agentsHubBackToHub: String get() = videoAgent.agentsHubBackToHub
    val settingsGroupAgents: String get() = screenAgentSettings.settingsGroupAgents
    val settingsScreenAgentTitle: String get() = screenAgentSettings.settingsScreenAgentTitle
    val settingsScreenAgentSubtitle: String get() = screenAgentSettings.settingsScreenAgentSubtitle
    val screenAgentSettingsDesc: String get() = screenAgentSettings.screenAgentSettingsDesc
    val screenAgentServiceStatusTitle: String get() = screenAgentSettings.screenAgentServiceStatusTitle
    val screenAgentExecutionLimitsTitle: String get() = screenAgentSettings.screenAgentExecutionLimitsTitle
    val screenAgentMaxStepsLabel: String get() = screenAgentSettings.screenAgentMaxStepsLabel
    val screenAgentMaxRetriesLabel: String get() = screenAgentSettings.screenAgentMaxRetriesLabel
    val screenAgentMaxNodesLabel: String get() = screenAgentSettings.screenAgentMaxNodesLabel
    val screenAgentTokenLimitsTitle: String get() = screenAgentSettings.screenAgentTokenLimitsTitle
    val screenAgentAutomationTitle: String get() = screenAgentSettings.screenAgentAutomationTitle
    val screenAgentSettleDelayLabel: String get() = screenAgentSettings.screenAgentSettleDelayLabel
    val screenAgentSettleDelayDesc: String get() = screenAgentSettings.screenAgentSettleDelayDesc
    val screenAgentCursorSpeedLabel: String get() = screenAgentSettings.screenAgentCursorSpeedLabel
    val screenAgentSpeedFast: String get() = screenAgentSettings.screenAgentSpeedFast
    val screenAgentSpeedNormal: String get() = screenAgentSettings.screenAgentSpeedNormal
    val screenAgentSpeedSmooth: String get() = screenAgentSettings.screenAgentSpeedSmooth
    val screenAgentAutoMinimizeTitle: String get() = screenAgentSettings.screenAgentAutoMinimizeTitle
    val screenAgentAutoMinimizeDesc: String get() = screenAgentSettings.screenAgentAutoMinimizeDesc
    val screenAgentShowCursorTitle: String get() = screenAgentSettings.screenAgentShowCursorTitle
    val screenAgentShowCursorDesc: String get() = screenAgentSettings.screenAgentShowCursorDesc
    val usageDashboardTitle: String get() = usageDashboard.usageDashboardTitle
    val usageDashboardSubtitle: String get() = usageDashboard.usageDashboardSubtitle
    val usageRangeToday: String get() = usageDashboard.usageRangeToday
    val usageRange7d: String get() = usageDashboard.usageRange7d
    val usageRange30d: String get() = usageDashboard.usageRange30d
    val usageRangeAll: String get() = usageDashboard.usageRangeAll
    val usageAllAgentsFilter: String get() = usageDashboard.usageAllAgentsFilter
    val usageAgentChatLabel: String get() = usageDashboard.usageAgentChatLabel
    val usageAgentScreenLabel: String get() = usageDashboard.usageAgentScreenLabel
    val usageAgentVideoLabel: String get() = usageDashboard.usageAgentVideoLabel
    val usageAgentStudyLabel: String get() = usageDashboard.usageAgentStudyLabel
    val usageAgentAppLabel: String get() = usageDashboard.usageAgentAppLabel
    val usageRequestsLabel: String get() = usageDashboard.usageRequestsLabel
    val usageCachedTokensLabel: String get() = usageDashboard.usageCachedTokensLabel
    val usageShareChartTitle: String get() = usageDashboard.usageShareChartTitle
    val usageTrendChartTitle: String get() = usageDashboard.usageTrendChartTitle
    val usageAgentBreakdownTitle: String get() = usageDashboard.usageAgentBreakdownTitle
    val usageAvgPerRequestLabel: String get() = usageDashboard.usageAvgPerRequestLabel
    val usagePeakRequestLabel: String get() = usageDashboard.usagePeakRequestLabel
    val usageBudgetLimitsPrefix: String get() = usageDashboard.usageBudgetLimitsPrefix
    val usageNearLimitBadge: String get() = usageDashboard.usageNearLimitBadge
    val usageTopModelsTitle: String get() = usageDashboard.usageTopModelsTitle
    val usageRecentRequestsTitle: String get() = usageDashboard.usageRecentRequestsTitle
    val usageNoDataTitle: String get() = usageDashboard.usageNoDataTitle
    val usageNoDataDesc: String get() = usageDashboard.usageNoDataDesc
    val usageClearAction: String get() = usageDashboard.usageClearAction
    val usageClearConfirmTitle: String get() = usageDashboard.usageClearConfirmTitle
    val usageClearConfirmBody: String get() = usageDashboard.usageClearConfirmBody
    val usageClearDone: String get() = usageDashboard.usageClearDone
    val usageTapBarHint: String get() = usageDashboard.usageTapBarHint
    val usageAccuracyReportedRatio: String get() = usageDashboard.usageAccuracyReportedRatio
    val settingsSaved: String get() = studyAgent.settingsSaved
    val studyAgentName: String get() = studyAgent.studyAgentName
    val settingsStudyAgentTitle: String get() = studyAgent.settingsStudyAgentTitle
    val studyAgentSettingsSubtitle: String get() = studyAgent.studyAgentSettingsSubtitle
    val studyAgentEmptyDesc: String get() = studyAgent.studyAgentEmptyDesc
    val studyIsolatedBadge: String get() = studyAgent.studyIsolatedBadge
    val studySettingsLimitsTitle: String get() = studyAgent.studySettingsLimitsTitle
    val studySettingsMaxStepsTitle: String get() = studyAgent.studySettingsMaxStepsTitle
    val studySettingsMaxRetriesTitle: String get() = studyAgent.studySettingsMaxRetriesTitle
    val studySettingsTokenLimitsTitle: String get() = studyAgent.studySettingsTokenLimitsTitle
    val studySettingsDefaultsTitle: String get() = studyAgent.studySettingsDefaultsTitle
    val studySettingsWebSearchTitle: String get() = studyAgent.studySettingsWebSearchTitle
    val studySettingsWebSearchDesc: String get() = studyAgent.studySettingsWebSearchDesc
    val studySettingsAutoSaveTitle: String get() = studyAgent.studySettingsAutoSaveTitle
    val studySettingsAutoSaveDesc: String get() = studyAgent.studySettingsAutoSaveDesc
    val studySettingsQuizCountTitle: String get() = studyAgent.studySettingsQuizCountTitle
    val studySettingsThemeTitle: String get() = studyAgent.studySettingsThemeTitle
    val studyHistoryTitle: String get() = studyAgent.studyHistoryTitle
    val studyEmptySessionsDesc: String get() = studyAgent.studyEmptySessionsDesc
    val studyAssetsTitle: String get() = studyAgent.studyAssetsTitle
    val studyAssetsSubtitle: String get() = studyAgent.studyAssetsSubtitle
    val studyUploadButton: String get() = studyAgent.studyUploadButton
    val studyNoAssetsTitle: String get() = studyAgent.studyNoAssetsTitle
    val studyNoAssetsDesc: String get() = studyAgent.studyNoAssetsDesc
    val studyScannedWarning: String get() = studyAgent.studyScannedWarning
    val studyAssetUploadedPrefix: String get() = studyAgent.studyAssetUploadedPrefix
    val studyUnsupportedExtError: String get() = studyAgent.studyUnsupportedExtError
    val studyAssetUploadFailed: String get() = studyAgent.studyAssetUploadFailed
    val studyOutputsTitle: String get() = studyAgent.studyOutputsTitle
    val studyNoOutputsDesc: String get() = studyAgent.studyNoOutputsDesc
    val studyQuizzesLabel: String get() = studyAgent.studyQuizzesLabel
    val studyFilesLabel: String get() = studyAgent.studyFilesLabel
    val studyOpenOutputsShort: String get() = studyAgent.studyOpenOutputsShort
    val studyPreviewButton: String get() = studyAgent.studyPreviewButton
    val studySaveButton: String get() = studyAgent.studySaveButton
    val studySavedToDeviceMsg: String get() = studyAgent.studySavedToDeviceMsg
    val studySaveFailedMsg: String get() = studyAgent.studySaveFailedMsg
    val studyPrevPage: String get() = studyAgent.studyPrevPage
    val studyNextPage: String get() = studyAgent.studyNextPage
    val studyStartQuizButton: String get() = studyAgent.studyStartQuizButton
    val studyExportQuizPdf: String get() = studyAgent.studyExportQuizPdf
    val studyQuizScoreTitle: String get() = studyAgent.studyQuizScoreTitle
    val studyQuizPassMsg: String get() = studyAgent.studyQuizPassMsg
    val studyQuizReviewMsg: String get() = studyAgent.studyQuizReviewMsg
    val studyYourAnswerHint: String get() = studyAgent.studyYourAnswerHint
    val studyModelAnswerLabel: String get() = studyAgent.studyModelAnswerLabel
    val studyMarkCorrect: String get() = studyAgent.studyMarkCorrect
    val studyMarkNeedsReview: String get() = studyAgent.studyMarkNeedsReview
    val studyRetakeQuizButton: String get() = studyAgent.studyRetakeQuizButton
    val studySubmitQuizButton: String get() = studyAgent.studySubmitQuizButton
    val studyEmptyUploadHint: String get() = studyAgent.studyEmptyUploadHint
    val studyQuickPromptQuiz: String get() = studyAgent.studyQuickPromptQuiz
    val studyQuickPromptPdf: String get() = studyAgent.studyQuickPromptPdf
    val studyQuickPromptCards: String get() = studyAgent.studyQuickPromptCards
    val studyComposerPlaceholder: String get() = studyAgent.studyComposerPlaceholder
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> {
    error("AppStrings not provided")
}

object LocalizationRegistry {
    fun getStrings(language: AppLanguage): AppStrings {
        return when (AppLanguage.resolveEffective(language)) {
            AppLanguage.ENGLISH -> EnglishStrings
            AppLanguage.PERSIAN -> PersianStrings
            AppLanguage.ARABIC -> ArabicStrings
            AppLanguage.CHINESE_SIMPLIFIED -> ChineseStrings
            AppLanguage.HINDI -> HindiStrings
            AppLanguage.SPANISH -> SpanishStrings
            AppLanguage.FRENCH -> FrenchStrings
            AppLanguage.PORTUGUESE -> PortugueseStrings
            AppLanguage.SYSTEM_DEFAULT -> EnglishStrings
        }
    }
}

object BidiUtils {
    private val ltrFormatter = BidiFormatter.getInstance(false)
    private val rtlFormatter = BidiFormatter.getInstance(true)

    fun isolateLtrToken(text: String, isRtlContext: Boolean): String {
        val formatter = if (isRtlContext) rtlFormatter else ltrFormatter
        return formatter.unicodeWrap(text, TextDirectionHeuristicsCompat.LTR)
    }

    fun formatMixed(text: String, isRtlContext: Boolean): String {
        val formatter = if (isRtlContext) rtlFormatter else ltrFormatter
        return formatter.unicodeWrap(text)
    }
}
