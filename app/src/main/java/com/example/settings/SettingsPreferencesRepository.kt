package com.example.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.FontScalePreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.agentSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "agent_settings")

enum class ApprovalMode {
    ASK_EVERY_TIME,
    TRUSTED_OPERATIONS,
    CUSTOM_POLICY
}

data class AgentSettingsState(
    val language: AppLanguage = AppLanguage.SYSTEM_DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScale: FontScalePreset = FontScalePreset.MEDIUM,
    val animationsEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val welcomeShowcaseSeen: Boolean = false,
    val maxInputTokens: Int = 16_000,
    val maxOutputTokens: Int = 8_192,
    val autoSummarizeLongChats: Boolean = true,
    val approvalMode: ApprovalMode = ApprovalMode.TRUSTED_OPERATIONS,
    val maxStepsPerTask: Int = 12,
    val maxRetriesPerStep: Int = 3,
    val allowParallelSafeTools: Boolean = true,
    val toolTimeoutMs: Long = 25_000L,
    val longTermMemoryEnabled: Boolean = true,
    val googleSearchGroundingEnabled: Boolean = true,
    val webResearchEnabled: Boolean = true,
    val preferredSearchEngine: String = "duckduckgo",
    val maxSearchResults: Int = 5,
    val maxPagesToRead: Int = 3,
    val notifyTaskComplete: Boolean = true,
    val notifyTaskFailed: Boolean = true,
    val notifyApprovalNeeded: Boolean = true,
    val autoResumeOnNetwork: Boolean = true,
    val autoFailoverModel: Boolean = true,
    val disabledToolIds: Set<String> = emptySet(),
    val customTrustedToolIds: Set<String> = emptySet(),
    // Dedicated App Agent Settings (strictly isolated from Chat / General Agent)
    val appAgentMaxSteps: Int = 150,
    val appAgentMaxRetries: Int = 3,
    val appAgentMaxBuildFixAttempts: Int = 5,
    val appAgentToolTimeoutMs: Long = SettingsPreferencesRepository.DEFAULT_APP_AGENT_TOOL_TIMEOUT_MS,
    val appAgentMaxInputTokens: Int = 32_768,
    val appAgentMaxOutputTokens: Int = 32_768,
    val appAgentDefaultMinSdk: Int = 24,
    val appAgentDefaultTargetSdk: Int = 34,
    val appAgentDefaultJavaVersion: String = "JAVA_17",
    val appAgentDefaultBuildVariant: String = "DEBUG",
    val appAgentAutoBuildOnFinish: Boolean = true,
    val appAgentAutoInstallOnSuccess: Boolean = false,
    val appAgentTerminalEnabled: Boolean = true,
    val appAgentWebSearchEnabled: Boolean = true,
    val appAgentTokenNoticeAcknowledged: Boolean = false,
    val appAgentIconGenEnabled: Boolean = true,
    val appAgentIconGenServiceId: String = "",
    val appAgentIconGenModelId: String = "",
    val appAgentIconGenStyleHint: String = "",
    // Dedicated Video Agent Settings (strictly isolated from Chat / App Agent)
    val videoAgentMaxSteps: Int = 40,
    val videoAgentMaxRetries: Int = 3,
    val videoAgentToolTimeoutMs: Long = SettingsPreferencesRepository.DEFAULT_VIDEO_AGENT_TOOL_TIMEOUT_MS,
    val videoAgentMaxInputTokens: Int = 32_768,
    val videoAgentMaxOutputTokens: Int = 16_384,
    val videoAgentDefaultResolution: String = "1080p",
    val videoAgentDefaultSubtitleStyle: String = "VAZIRMATN_BOX",
    val videoAgentDefaultAutoDucking: Boolean = true,
    val videoAgentAutoSaveToGallery: Boolean = false,
    val videoAgentWebSearchEnabled: Boolean = true,
    val videoAgentImageGenEnabled: Boolean = true,
    val videoAgentImageGenServiceId: String = "",
    val videoAgentImageGenModelId: String = "",
    val videoAgentVisionEnabled: Boolean = true,
    val videoAgentVisionServiceId: String = "",
    val videoAgentVisionModelId: String = "",
    val videoAgentTokenNoticeAcknowledged: Boolean = false,
    // Dedicated Screen Control Agent Settings (strictly isolated from Chat / App / Video Agents)
    val screenAgentMaxSteps: Int = 24,
    val screenAgentMaxRetries: Int = 3,
    val screenAgentMaxNodes: Int = 90,
    val screenAgentMaxInputTokens: Int = 16_000,
    val screenAgentMaxOutputTokens: Int = 8_192,
    val screenAgentActionSettleMs: Long = SettingsPreferencesRepository.DEFAULT_SCREEN_AGENT_SETTLE_MS,
    val screenAgentAutoMinimizeOverlay: Boolean = true,
    val screenAgentShowCursorOverlay: Boolean = true,
    val screenAgentCursorMotionSpeed: String = "NORMAL",
    // Study Agent isolated settings
    val studyAgentMaxSteps: Int = 20,
    val studyAgentMaxRetries: Int = 3,
    val studyAgentMaxInputTokens: Int = 24_000,
    val studyAgentMaxOutputTokens: Int = 8_192,
    val studyAgentWebSearchEnabled: Boolean = true,
    val studyAgentDefaultTheme: String = "ACADEMIC",
    val studyAgentDefaultQuizCount: Int = 10,
    val studyAgentAutoSaveGallery: Boolean = false
)

class SettingsPreferencesRepository(private val context: Context) {

    companion object {
        const val MIN_STEPS_PER_TASK = 5
        const val MAX_STEPS_PER_TASK = 32
        const val DEFAULT_STEPS_PER_TASK = 12
        const val MIN_RETRIES_PER_STEP = 3
        const val MAX_RETRIES_PER_STEP = 10
        const val DEFAULT_RETRIES_PER_STEP = 3
        const val MIN_APP_AGENT_TOOL_TIMEOUT_MS = 30_000L
        const val MAX_APP_AGENT_TOOL_TIMEOUT_MS = 4_000_000L
        const val DEFAULT_APP_AGENT_TOOL_TIMEOUT_MS = 1_000_000L
        const val MIN_VIDEO_AGENT_TOOL_TIMEOUT_MS = 60_000L
        const val MAX_VIDEO_AGENT_TOOL_TIMEOUT_MS = 3_600_000L
        const val DEFAULT_VIDEO_AGENT_TOOL_TIMEOUT_MS = 600_000L
        const val MIN_SCREEN_AGENT_STEPS = 10
        const val MAX_SCREEN_AGENT_STEPS = 60
        const val MIN_SCREEN_AGENT_NODES = 40
        const val MAX_SCREEN_AGENT_NODES = 150
        const val MIN_SCREEN_AGENT_SETTLE_MS = 100L
        const val MAX_SCREEN_AGENT_SETTLE_MS = 1_000L
        const val DEFAULT_SCREEN_AGENT_SETTLE_MS = 260L
        const val MIN_STUDY_AGENT_STEPS = 6
        const val MAX_STUDY_AGENT_STEPS = 50
        const val MIN_STUDY_AGENT_QUIZ_COUNT = 3
        const val MAX_STUDY_AGENT_QUIZ_COUNT = 30
    }

    private val startupCache: SharedPreferences by lazy {
        context.getSharedPreferences("agent_startup_cache", Context.MODE_PRIVATE)
    }

    private object CacheKeys {
        const val INITIALIZED = "cache_initialized"
        const val LANGUAGE = "language"
        const val THEME_MODE = "theme_mode"
        const val FONT_SCALE = "font_scale"
        const val ANIMATIONS_ENABLED = "animations_enabled"
        const val ONBOARDING_COMPLETED = "onboarding_completed"
        const val WELCOME_SHOWCASE_SEEN = "welcome_showcase_seen"
    }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val WELCOME_SHOWCASE_SEEN = booleanPreferencesKey("welcome_showcase_seen")
        val MAX_INPUT_TOKENS = intPreferencesKey("max_input_tokens")
        val MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val AUTO_SUMMARIZE = booleanPreferencesKey("auto_summarize")
        val APPROVAL_MODE = stringPreferencesKey("approval_mode")
        val MAX_STEPS_PER_TASK = intPreferencesKey("max_steps_per_task")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val ALLOW_PARALLEL_TOOLS = booleanPreferencesKey("allow_parallel_tools")
        val TOOL_TIMEOUT_MS = longPreferencesKey("tool_timeout_ms")
        val LONG_TERM_MEMORY_ENABLED = booleanPreferencesKey("long_term_memory_enabled")
        val GOOGLE_SEARCH_GROUNDING_ENABLED = booleanPreferencesKey("google_search_grounding_enabled")
        val WEB_RESEARCH_ENABLED = booleanPreferencesKey("web_research_enabled")
        val PREFERRED_SEARCH_ENGINE = stringPreferencesKey("preferred_search_engine")
        val MAX_SEARCH_RESULTS = intPreferencesKey("max_search_results")
        val MAX_PAGES_TO_READ = intPreferencesKey("max_pages_to_read")
        val NOTIFY_TASK_COMPLETE = booleanPreferencesKey("notify_task_complete")
        val NOTIFY_TASK_FAILED = booleanPreferencesKey("notify_task_failed")
        val NOTIFY_APPROVAL_NEEDED = booleanPreferencesKey("notify_approval_needed")
        val AUTO_RESUME_ON_NETWORK = booleanPreferencesKey("auto_resume_on_network")
        val AUTO_FAILOVER_MODEL = booleanPreferencesKey("auto_failover_model")
        val DISABLED_TOOL_IDS = stringSetPreferencesKey("disabled_tool_ids")
        val CUSTOM_TRUSTED_TOOL_IDS = stringSetPreferencesKey("custom_trusted_tool_ids")
        val POLLINATIONS_ACTIVE_MODEL = stringPreferencesKey("pollinations_active_model")
        val PREFER_POLLINATIONS_FALLBACK = booleanPreferencesKey("prefer_pollinations_fallback")
        // App Agent isolated keys
        val APP_AGENT_MAX_STEPS = intPreferencesKey("app_agent_max_steps")
        val APP_AGENT_MAX_RETRIES = intPreferencesKey("app_agent_max_retries")
        val APP_AGENT_MAX_BUILD_FIX_ATTEMPTS = intPreferencesKey("app_agent_max_build_fix_attempts")
        val APP_AGENT_TOOL_TIMEOUT_MS = longPreferencesKey("app_agent_tool_timeout_ms")
        val APP_AGENT_MAX_INPUT_TOKENS = intPreferencesKey("app_agent_max_input_tokens")
        val APP_AGENT_MAX_OUTPUT_TOKENS = intPreferencesKey("app_agent_max_output_tokens")
        val APP_AGENT_DEFAULT_MIN_SDK = intPreferencesKey("app_agent_default_min_sdk")
        val APP_AGENT_DEFAULT_TARGET_SDK = intPreferencesKey("app_agent_default_target_sdk")
        val APP_AGENT_DEFAULT_JAVA_VERSION = stringPreferencesKey("app_agent_default_java_version")
        val APP_AGENT_DEFAULT_BUILD_VARIANT = stringPreferencesKey("app_agent_default_build_variant")
        val APP_AGENT_AUTO_BUILD_ON_FINISH = booleanPreferencesKey("app_agent_auto_build_on_finish")
        val APP_AGENT_AUTO_INSTALL_ON_SUCCESS = booleanPreferencesKey("app_agent_auto_install_on_success")
        val APP_AGENT_TERMINAL_ENABLED = booleanPreferencesKey("app_agent_terminal_enabled")
        val APP_AGENT_WEB_SEARCH_ENABLED = booleanPreferencesKey("app_agent_web_search_enabled")
        val APP_AGENT_TOKEN_NOTICE_ACK = booleanPreferencesKey("app_agent_token_notice_ack")
        val APP_AGENT_ICON_GEN_ENABLED = booleanPreferencesKey("app_agent_icon_gen_enabled")
        val APP_AGENT_ICON_GEN_SERVICE_ID = stringPreferencesKey("app_agent_icon_gen_service_id")
        val APP_AGENT_ICON_GEN_MODEL_ID = stringPreferencesKey("app_agent_icon_gen_model_id")
        val APP_AGENT_ICON_GEN_STYLE_HINT = stringPreferencesKey("app_agent_icon_gen_style_hint")
        // Video Agent isolated keys
        val VIDEO_AGENT_MAX_STEPS = intPreferencesKey("video_agent_max_steps")
        val VIDEO_AGENT_MAX_RETRIES = intPreferencesKey("video_agent_max_retries")
        val VIDEO_AGENT_TOOL_TIMEOUT_MS = longPreferencesKey("video_agent_tool_timeout_ms")
        val VIDEO_AGENT_MAX_INPUT_TOKENS = intPreferencesKey("video_agent_max_input_tokens")
        val VIDEO_AGENT_MAX_OUTPUT_TOKENS = intPreferencesKey("video_agent_max_output_tokens")
        val VIDEO_AGENT_DEFAULT_RESOLUTION = stringPreferencesKey("video_agent_default_resolution")
        val VIDEO_AGENT_DEFAULT_SUBTITLE_STYLE = stringPreferencesKey("video_agent_default_subtitle_style")
        val VIDEO_AGENT_DEFAULT_AUTO_DUCKING = booleanPreferencesKey("video_agent_default_auto_ducking")
        val VIDEO_AGENT_AUTO_SAVE_TO_GALLERY = booleanPreferencesKey("video_agent_auto_save_to_gallery")
        val VIDEO_AGENT_WEB_SEARCH_ENABLED = booleanPreferencesKey("video_agent_web_search_enabled")
        val VIDEO_AGENT_IMAGE_GEN_ENABLED = booleanPreferencesKey("video_agent_image_gen_enabled")
        val VIDEO_AGENT_IMAGE_GEN_SERVICE_ID = stringPreferencesKey("video_agent_image_gen_service_id")
        val VIDEO_AGENT_IMAGE_GEN_MODEL_ID = stringPreferencesKey("video_agent_image_gen_model_id")
        val VIDEO_AGENT_VISION_ENABLED = booleanPreferencesKey("video_agent_vision_enabled")
        val VIDEO_AGENT_VISION_SERVICE_ID = stringPreferencesKey("video_agent_vision_service_id")
        val VIDEO_AGENT_VISION_MODEL_ID = stringPreferencesKey("video_agent_vision_model_id")
        val VIDEO_AGENT_TOKEN_NOTICE_ACK = booleanPreferencesKey("video_agent_token_notice_ack")
        // Screen Control Agent isolated keys
        val SCREEN_AGENT_MAX_STEPS = intPreferencesKey("screen_agent_max_steps")
        val SCREEN_AGENT_MAX_RETRIES = intPreferencesKey("screen_agent_max_retries")
        val SCREEN_AGENT_MAX_NODES = intPreferencesKey("screen_agent_max_nodes")
        val SCREEN_AGENT_MAX_INPUT_TOKENS = intPreferencesKey("screen_agent_max_input_tokens")
        val SCREEN_AGENT_MAX_OUTPUT_TOKENS = intPreferencesKey("screen_agent_max_output_tokens")
        val SCREEN_AGENT_ACTION_SETTLE_MS = longPreferencesKey("screen_agent_action_settle_ms")
        val SCREEN_AGENT_AUTO_MINIMIZE_OVERLAY = booleanPreferencesKey("screen_agent_auto_minimize_overlay")
        val SCREEN_AGENT_SHOW_CURSOR_OVERLAY = booleanPreferencesKey("screen_agent_show_cursor_overlay")
        val SCREEN_AGENT_CURSOR_MOTION_SPEED = stringPreferencesKey("screen_agent_cursor_motion_speed")
        // Study Agent isolated keys
        val STUDY_AGENT_MAX_STEPS = intPreferencesKey("study_agent_max_steps")
        val STUDY_AGENT_MAX_RETRIES = intPreferencesKey("study_agent_max_retries")
        val STUDY_AGENT_MAX_INPUT_TOKENS = intPreferencesKey("study_agent_max_input_tokens")
        val STUDY_AGENT_MAX_OUTPUT_TOKENS = intPreferencesKey("study_agent_max_output_tokens")
        val STUDY_AGENT_WEB_SEARCH_ENABLED = booleanPreferencesKey("study_agent_web_search_enabled")
        val STUDY_AGENT_DEFAULT_THEME = stringPreferencesKey("study_agent_default_theme")
        val STUDY_AGENT_DEFAULT_QUIZ_COUNT = intPreferencesKey("study_agent_default_quiz_count")
        val STUDY_AGENT_AUTO_SAVE_GALLERY = booleanPreferencesKey("study_agent_auto_save_gallery")
    }

    fun readFastStartupSnapshot(): AgentSettingsState? {
        if (!startupCache.getBoolean(CacheKeys.INITIALIZED, false)) {
            return null
        }
        val lang = AppLanguage.fromCode(startupCache.getString(CacheKeys.LANGUAGE, null))
        val theme = startupCache.getString(CacheKeys.THEME_MODE, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val font = startupCache.getString(CacheKeys.FONT_SCALE, null)
            ?.let { runCatching { FontScalePreset.valueOf(it) }.getOrNull() }
            ?: FontScalePreset.MEDIUM
        val animations = startupCache.getBoolean(CacheKeys.ANIMATIONS_ENABLED, true)
        val onboardingDone = startupCache.getBoolean(CacheKeys.ONBOARDING_COMPLETED, false)
        val welcomeSeen = startupCache.getBoolean(CacheKeys.WELCOME_SHOWCASE_SEEN, false)
        return AgentSettingsState(
            language = lang,
            themeMode = theme,
            fontScale = font,
            animationsEnabled = animations,
            onboardingCompleted = onboardingDone,
            welcomeShowcaseSeen = welcomeSeen
        )
    }

    fun syncFastStartupSnapshot(state: AgentSettingsState) {
        startupCache.edit()
            .putBoolean(CacheKeys.INITIALIZED, true)
            .putString(CacheKeys.LANGUAGE, state.language.code)
            .putString(CacheKeys.THEME_MODE, state.themeMode.name)
            .putString(CacheKeys.FONT_SCALE, state.fontScale.name)
            .putBoolean(CacheKeys.ANIMATIONS_ENABLED, state.animationsEnabled)
            .putBoolean(CacheKeys.ONBOARDING_COMPLETED, state.onboardingCompleted)
            .putBoolean(CacheKeys.WELCOME_SHOWCASE_SEEN, state.welcomeShowcaseSeen)
            .apply()
    }

    val settingsFlow: Flow<AgentSettingsState> = context.agentSettingsStore.data.map { prefs ->
        AgentSettingsState(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            fontScale = prefs[Keys.FONT_SCALE]?.let { runCatching { FontScalePreset.valueOf(it) }.getOrNull() } ?: FontScalePreset.MEDIUM,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            welcomeShowcaseSeen = prefs[Keys.WELCOME_SHOWCASE_SEEN] ?: false,
            maxInputTokens = prefs[Keys.MAX_INPUT_TOKENS] ?: 16_000,
            maxOutputTokens = prefs[Keys.MAX_OUTPUT_TOKENS] ?: 8_192,
            autoSummarizeLongChats = prefs[Keys.AUTO_SUMMARIZE] ?: true,
            approvalMode = prefs[Keys.APPROVAL_MODE]?.let { runCatching { ApprovalMode.valueOf(it) }.getOrNull() } ?: ApprovalMode.TRUSTED_OPERATIONS,
            maxStepsPerTask = (prefs[Keys.MAX_STEPS_PER_TASK] ?: DEFAULT_STEPS_PER_TASK)
                .coerceIn(MIN_STEPS_PER_TASK, MAX_STEPS_PER_TASK),
            maxRetriesPerStep = (prefs[Keys.MAX_RETRIES] ?: DEFAULT_RETRIES_PER_STEP)
                .coerceIn(MIN_RETRIES_PER_STEP, MAX_RETRIES_PER_STEP),
            allowParallelSafeTools = prefs[Keys.ALLOW_PARALLEL_TOOLS] ?: true,
            toolTimeoutMs = prefs[Keys.TOOL_TIMEOUT_MS] ?: 25_000L,
            longTermMemoryEnabled = prefs[Keys.LONG_TERM_MEMORY_ENABLED] ?: true,
            googleSearchGroundingEnabled = prefs[Keys.GOOGLE_SEARCH_GROUNDING_ENABLED] ?: true,
            webResearchEnabled = prefs[Keys.WEB_RESEARCH_ENABLED] ?: true,
            preferredSearchEngine = prefs[Keys.PREFERRED_SEARCH_ENGINE] ?: "duckduckgo",
            maxSearchResults = prefs[Keys.MAX_SEARCH_RESULTS] ?: 5,
            maxPagesToRead = prefs[Keys.MAX_PAGES_TO_READ] ?: 3,
            notifyTaskComplete = prefs[Keys.NOTIFY_TASK_COMPLETE] ?: true,
            notifyTaskFailed = prefs[Keys.NOTIFY_TASK_FAILED] ?: true,
            notifyApprovalNeeded = prefs[Keys.NOTIFY_APPROVAL_NEEDED] ?: true,
            autoResumeOnNetwork = prefs[Keys.AUTO_RESUME_ON_NETWORK] ?: true,
            autoFailoverModel = prefs[Keys.AUTO_FAILOVER_MODEL] ?: true,
            disabledToolIds = prefs[Keys.DISABLED_TOOL_IDS] ?: emptySet(),
            customTrustedToolIds = prefs[Keys.CUSTOM_TRUSTED_TOOL_IDS] ?: emptySet(),
            appAgentMaxSteps = (prefs[Keys.APP_AGENT_MAX_STEPS] ?: 150).coerceIn(20, 300),
            appAgentMaxRetries = (prefs[Keys.APP_AGENT_MAX_RETRIES] ?: 3).coerceIn(1, 10),
            appAgentMaxBuildFixAttempts = (prefs[Keys.APP_AGENT_MAX_BUILD_FIX_ATTEMPTS] ?: 5).coerceIn(1, 15),
            appAgentToolTimeoutMs = (prefs[Keys.APP_AGENT_TOOL_TIMEOUT_MS] ?: DEFAULT_APP_AGENT_TOOL_TIMEOUT_MS)
                .coerceIn(MIN_APP_AGENT_TOOL_TIMEOUT_MS, MAX_APP_AGENT_TOOL_TIMEOUT_MS),
            appAgentMaxInputTokens = (prefs[Keys.APP_AGENT_MAX_INPUT_TOKENS] ?: 32_768).coerceIn(8_000, 200_000),
            appAgentMaxOutputTokens = (prefs[Keys.APP_AGENT_MAX_OUTPUT_TOKENS] ?: 32_768).coerceIn(4_096, 65_536),
            appAgentDefaultTargetSdk = (prefs[Keys.APP_AGENT_DEFAULT_TARGET_SDK] ?: 34).coerceIn(24, 36),
            appAgentDefaultMinSdk = (prefs[Keys.APP_AGENT_DEFAULT_MIN_SDK] ?: 24).coerceIn(21, (prefs[Keys.APP_AGENT_DEFAULT_TARGET_SDK] ?: 34).coerceIn(24, 36)),
            appAgentDefaultJavaVersion = prefs[Keys.APP_AGENT_DEFAULT_JAVA_VERSION] ?: "JAVA_17",
            appAgentDefaultBuildVariant = prefs[Keys.APP_AGENT_DEFAULT_BUILD_VARIANT] ?: "DEBUG",
            appAgentAutoBuildOnFinish = prefs[Keys.APP_AGENT_AUTO_BUILD_ON_FINISH] ?: true,
            appAgentAutoInstallOnSuccess = prefs[Keys.APP_AGENT_AUTO_INSTALL_ON_SUCCESS] ?: false,
            appAgentTerminalEnabled = prefs[Keys.APP_AGENT_TERMINAL_ENABLED] ?: true,
            appAgentWebSearchEnabled = prefs[Keys.APP_AGENT_WEB_SEARCH_ENABLED] ?: true,
            appAgentTokenNoticeAcknowledged = prefs[Keys.APP_AGENT_TOKEN_NOTICE_ACK] ?: false,
            appAgentIconGenEnabled = prefs[Keys.APP_AGENT_ICON_GEN_ENABLED] ?: true,
            appAgentIconGenServiceId = prefs[Keys.APP_AGENT_ICON_GEN_SERVICE_ID] ?: "",
            appAgentIconGenModelId = prefs[Keys.APP_AGENT_ICON_GEN_MODEL_ID] ?: "",
            appAgentIconGenStyleHint = prefs[Keys.APP_AGENT_ICON_GEN_STYLE_HINT] ?: "",
            videoAgentMaxSteps = (prefs[Keys.VIDEO_AGENT_MAX_STEPS] ?: 40).coerceIn(12, 100),
            videoAgentMaxRetries = (prefs[Keys.VIDEO_AGENT_MAX_RETRIES] ?: 3).coerceIn(1, 10),
            videoAgentToolTimeoutMs = (prefs[Keys.VIDEO_AGENT_TOOL_TIMEOUT_MS] ?: DEFAULT_VIDEO_AGENT_TOOL_TIMEOUT_MS)
                .coerceIn(MIN_VIDEO_AGENT_TOOL_TIMEOUT_MS, MAX_VIDEO_AGENT_TOOL_TIMEOUT_MS),
            videoAgentMaxInputTokens = (prefs[Keys.VIDEO_AGENT_MAX_INPUT_TOKENS] ?: 32_768).coerceIn(8_000, 200_000),
            videoAgentMaxOutputTokens = (prefs[Keys.VIDEO_AGENT_MAX_OUTPUT_TOKENS] ?: 16_384).coerceIn(4_096, 65_536),
            videoAgentDefaultResolution = prefs[Keys.VIDEO_AGENT_DEFAULT_RESOLUTION] ?: "1080p",
            videoAgentDefaultSubtitleStyle = prefs[Keys.VIDEO_AGENT_DEFAULT_SUBTITLE_STYLE] ?: "VAZIRMATN_BOX",
            videoAgentDefaultAutoDucking = prefs[Keys.VIDEO_AGENT_DEFAULT_AUTO_DUCKING] ?: true,
            videoAgentAutoSaveToGallery = prefs[Keys.VIDEO_AGENT_AUTO_SAVE_TO_GALLERY] ?: false,
            videoAgentWebSearchEnabled = prefs[Keys.VIDEO_AGENT_WEB_SEARCH_ENABLED] ?: true,
            videoAgentImageGenEnabled = prefs[Keys.VIDEO_AGENT_IMAGE_GEN_ENABLED] ?: true,
            videoAgentImageGenServiceId = prefs[Keys.VIDEO_AGENT_IMAGE_GEN_SERVICE_ID] ?: "",
            videoAgentImageGenModelId = prefs[Keys.VIDEO_AGENT_IMAGE_GEN_MODEL_ID] ?: "",
            videoAgentVisionEnabled = prefs[Keys.VIDEO_AGENT_VISION_ENABLED] ?: true,
            videoAgentVisionServiceId = prefs[Keys.VIDEO_AGENT_VISION_SERVICE_ID] ?: "",
            videoAgentVisionModelId = prefs[Keys.VIDEO_AGENT_VISION_MODEL_ID] ?: "",
            videoAgentTokenNoticeAcknowledged = prefs[Keys.VIDEO_AGENT_TOKEN_NOTICE_ACK] ?: false,
            screenAgentMaxSteps = (prefs[Keys.SCREEN_AGENT_MAX_STEPS] ?: 24)
                .coerceIn(MIN_SCREEN_AGENT_STEPS, MAX_SCREEN_AGENT_STEPS),
            screenAgentMaxRetries = (prefs[Keys.SCREEN_AGENT_MAX_RETRIES] ?: 3).coerceIn(1, 10),
            screenAgentMaxNodes = (prefs[Keys.SCREEN_AGENT_MAX_NODES] ?: 90)
                .coerceIn(MIN_SCREEN_AGENT_NODES, MAX_SCREEN_AGENT_NODES),
            screenAgentMaxInputTokens = (prefs[Keys.SCREEN_AGENT_MAX_INPUT_TOKENS] ?: 16_000).coerceIn(8_000, 128_000),
            screenAgentMaxOutputTokens = (prefs[Keys.SCREEN_AGENT_MAX_OUTPUT_TOKENS] ?: 8_192).coerceIn(2_048, 32_768),
            screenAgentActionSettleMs = (prefs[Keys.SCREEN_AGENT_ACTION_SETTLE_MS] ?: DEFAULT_SCREEN_AGENT_SETTLE_MS)
                .coerceIn(MIN_SCREEN_AGENT_SETTLE_MS, MAX_SCREEN_AGENT_SETTLE_MS),
            screenAgentAutoMinimizeOverlay = prefs[Keys.SCREEN_AGENT_AUTO_MINIMIZE_OVERLAY] ?: true,
            screenAgentShowCursorOverlay = prefs[Keys.SCREEN_AGENT_SHOW_CURSOR_OVERLAY] ?: true,
            screenAgentCursorMotionSpeed = prefs[Keys.SCREEN_AGENT_CURSOR_MOTION_SPEED]
                ?.takeIf { it == "FAST" || it == "NORMAL" || it == "SMOOTH" } ?: "NORMAL",
            studyAgentMaxSteps = (prefs[Keys.STUDY_AGENT_MAX_STEPS] ?: 20)
                .coerceIn(MIN_STUDY_AGENT_STEPS, MAX_STUDY_AGENT_STEPS),
            studyAgentMaxRetries = (prefs[Keys.STUDY_AGENT_MAX_RETRIES] ?: 3).coerceIn(1, 8),
            studyAgentMaxInputTokens = (prefs[Keys.STUDY_AGENT_MAX_INPUT_TOKENS] ?: 24_000).coerceIn(8_000, 128_000),
            studyAgentMaxOutputTokens = (prefs[Keys.STUDY_AGENT_MAX_OUTPUT_TOKENS] ?: 8_192).coerceIn(2_048, 32_768),
            studyAgentWebSearchEnabled = prefs[Keys.STUDY_AGENT_WEB_SEARCH_ENABLED] ?: true,
            studyAgentDefaultTheme = prefs[Keys.STUDY_AGENT_DEFAULT_THEME]
                ?.takeIf { it in setOf("ACADEMIC", "PASTEL", "NOTEBOOK", "MIDNIGHT", "EMERALD", "SUNSET") }
                ?: "ACADEMIC",
            studyAgentDefaultQuizCount = (prefs[Keys.STUDY_AGENT_DEFAULT_QUIZ_COUNT] ?: 10)
                .coerceIn(MIN_STUDY_AGENT_QUIZ_COUNT, MAX_STUDY_AGENT_QUIZ_COUNT),
            studyAgentAutoSaveGallery = prefs[Keys.STUDY_AGENT_AUTO_SAVE_GALLERY] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putString(CacheKeys.LANGUAGE, language.code).apply()
        context.agentSettingsStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putString(CacheKeys.THEME_MODE, mode.name).apply()
        context.agentSettingsStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setFontScale(scale: FontScalePreset) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putString(CacheKeys.FONT_SCALE, scale.name).apply()
        context.agentSettingsStore.edit { it[Keys.FONT_SCALE] = scale.name }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putBoolean(CacheKeys.ANIMATIONS_ENABLED, enabled).apply()
        context.agentSettingsStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putBoolean(CacheKeys.ONBOARDING_COMPLETED, completed).apply()
        context.agentSettingsStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setWelcomeShowcaseSeen(seen: Boolean) {
        startupCache.edit().putBoolean(CacheKeys.INITIALIZED, true).putBoolean(CacheKeys.WELCOME_SHOWCASE_SEEN, seen).apply()
        context.agentSettingsStore.edit { it[Keys.WELCOME_SHOWCASE_SEEN] = seen }
    }

    suspend fun setTokenLimits(maxInput: Int, maxOutput: Int) {
        context.agentSettingsStore.edit {
            it[Keys.MAX_INPUT_TOKENS] = maxInput
            it[Keys.MAX_OUTPUT_TOKENS] = maxOutput
        }
    }

    suspend fun setAutoSummarize(enabled: Boolean) {
        context.agentSettingsStore.edit { it[Keys.AUTO_SUMMARIZE] = enabled }
    }

    suspend fun setApprovalMode(mode: ApprovalMode) {
        context.agentSettingsStore.edit { it[Keys.APPROVAL_MODE] = mode.name }
    }

    suspend fun setAgentLimits(maxSteps: Int, maxRetries: Int, parallel: Boolean) {
        context.agentSettingsStore.edit {
            it[Keys.MAX_STEPS_PER_TASK] = maxSteps.coerceIn(MIN_STEPS_PER_TASK, MAX_STEPS_PER_TASK)
            it[Keys.MAX_RETRIES] = maxRetries.coerceIn(MIN_RETRIES_PER_STEP, MAX_RETRIES_PER_STEP)
            it[Keys.ALLOW_PARALLEL_TOOLS] = parallel
        }
    }

    suspend fun setRecoveryPreferences(autoResumeOnNetwork: Boolean, autoFailoverModel: Boolean) {
        context.agentSettingsStore.edit {
            it[Keys.AUTO_RESUME_ON_NETWORK] = autoResumeOnNetwork
            it[Keys.AUTO_FAILOVER_MODEL] = autoFailoverModel
        }
    }

    suspend fun setLongTermMemoryEnabled(enabled: Boolean) {
        context.agentSettingsStore.edit { it[Keys.LONG_TERM_MEMORY_ENABLED] = enabled }
    }

    suspend fun setGoogleSearchGroundingEnabled(enabled: Boolean) {
        context.agentSettingsStore.edit { it[Keys.GOOGLE_SEARCH_GROUNDING_ENABLED] = enabled }
    }

    suspend fun setWebResearchSettings(enabled: Boolean, engineId: String, maxResults: Int) {
        context.agentSettingsStore.edit {
            it[Keys.WEB_RESEARCH_ENABLED] = enabled
            it[Keys.PREFERRED_SEARCH_ENGINE] = engineId
            it[Keys.MAX_SEARCH_RESULTS] = maxResults.coerceIn(2, 10)
        }
    }

    suspend fun setNotificationSettings(complete: Boolean, failed: Boolean, approval: Boolean) {
        context.agentSettingsStore.edit {
            it[Keys.NOTIFY_TASK_COMPLETE] = complete
            it[Keys.NOTIFY_TASK_FAILED] = failed
            it[Keys.NOTIFY_APPROVAL_NEEDED] = approval
        }
    }

    suspend fun setToolEnabled(toolId: String, enabled: Boolean) {
        context.agentSettingsStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_TOOL_IDS] ?: emptySet()
            prefs[Keys.DISABLED_TOOL_IDS] = if (enabled) current - toolId else current + toolId
        }
    }

    suspend fun setToolTrusted(toolId: String, trusted: Boolean) {
        context.agentSettingsStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TRUSTED_TOOL_IDS] ?: emptySet()
            prefs[Keys.CUSTOM_TRUSTED_TOOL_IDS] = if (trusted) current + toolId else current - toolId
        }
    }

    val pollinationsActiveModelFlow: Flow<String> = context.agentSettingsStore.data.map { prefs ->
        prefs[Keys.POLLINATIONS_ACTIVE_MODEL]?.trim()?.takeIf { it.isNotBlank() } ?: "flux"
    }

    val preferPollinationsFallbackFlow: Flow<Boolean> = context.agentSettingsStore.data.map { prefs ->
        prefs[Keys.PREFER_POLLINATIONS_FALLBACK] ?: false
    }

    suspend fun setPollinationsActiveModel(model: String) {
        val clean = model.trim().ifBlank { "flux" }
        context.agentSettingsStore.edit { it[Keys.POLLINATIONS_ACTIVE_MODEL] = clean }
    }

    suspend fun setPreferPollinationsFallback(prefer: Boolean) {
        context.agentSettingsStore.edit { it[Keys.PREFER_POLLINATIONS_FALLBACK] = prefer }
    }

    suspend fun setAppAgentLimits(
        maxSteps: Int,
        maxRetries: Int,
        maxBuildFixAttempts: Int,
        toolTimeoutMs: Long
    ) {
        context.agentSettingsStore.edit {
            it[Keys.APP_AGENT_MAX_STEPS] = maxSteps.coerceIn(20, 300)
            it[Keys.APP_AGENT_MAX_RETRIES] = maxRetries.coerceIn(1, 10)
            it[Keys.APP_AGENT_MAX_BUILD_FIX_ATTEMPTS] = maxBuildFixAttempts.coerceIn(1, 15)
            it[Keys.APP_AGENT_TOOL_TIMEOUT_MS] = toolTimeoutMs.coerceIn(
                MIN_APP_AGENT_TOOL_TIMEOUT_MS,
                MAX_APP_AGENT_TOOL_TIMEOUT_MS
            )
        }
    }

    suspend fun setAppAgentTokenLimits(maxInput: Int, maxOutput: Int) {
        context.agentSettingsStore.edit {
            it[Keys.APP_AGENT_MAX_INPUT_TOKENS] = maxInput.coerceIn(8_000, 200_000)
            it[Keys.APP_AGENT_MAX_OUTPUT_TOKENS] = maxOutput.coerceIn(4_096, 65_536)
        }
    }

    suspend fun setAppAgentBuildDefaults(
        minSdk: Int,
        targetSdk: Int,
        javaVersion: String,
        buildVariant: String
    ) {
        val safeTarget = targetSdk.coerceIn(24, 36)
        val safeMin = minSdk.coerceIn(21, safeTarget)
        context.agentSettingsStore.edit {
            it[Keys.APP_AGENT_DEFAULT_MIN_SDK] = safeMin
            it[Keys.APP_AGENT_DEFAULT_TARGET_SDK] = safeTarget
            it[Keys.APP_AGENT_DEFAULT_JAVA_VERSION] = javaVersion
            it[Keys.APP_AGENT_DEFAULT_BUILD_VARIANT] = buildVariant
        }
    }

    suspend fun setAppAgentToggles(
        autoBuildOnFinish: Boolean,
        autoInstallOnSuccess: Boolean,
        terminalEnabled: Boolean,
        webSearchEnabled: Boolean
    ) {
        context.agentSettingsStore.edit {
            it[Keys.APP_AGENT_AUTO_BUILD_ON_FINISH] = autoBuildOnFinish
            it[Keys.APP_AGENT_AUTO_INSTALL_ON_SUCCESS] = autoInstallOnSuccess
            it[Keys.APP_AGENT_TERMINAL_ENABLED] = terminalEnabled
            it[Keys.APP_AGENT_WEB_SEARCH_ENABLED] = webSearchEnabled
        }
    }

    suspend fun setAppAgentTokenNoticeAcknowledged(acknowledged: Boolean) {
        context.agentSettingsStore.edit { it[Keys.APP_AGENT_TOKEN_NOTICE_ACK] = acknowledged }
    }

    suspend fun setAppAgentIconGenConfig(
        enabled: Boolean,
        serviceId: String,
        modelId: String,
        styleHint: String
    ) {
        context.agentSettingsStore.edit {
            it[Keys.APP_AGENT_ICON_GEN_ENABLED] = enabled
            it[Keys.APP_AGENT_ICON_GEN_SERVICE_ID] = serviceId.trim()
            it[Keys.APP_AGENT_ICON_GEN_MODEL_ID] = modelId.trim()
            it[Keys.APP_AGENT_ICON_GEN_STYLE_HINT] = styleHint.trim()
        }
    }

    suspend fun setVideoAgentLimits(
        maxSteps: Int,
        maxRetries: Int,
        toolTimeoutMs: Long
    ) {
        context.agentSettingsStore.edit {
            it[Keys.VIDEO_AGENT_MAX_STEPS] = maxSteps.coerceIn(12, 100)
            it[Keys.VIDEO_AGENT_MAX_RETRIES] = maxRetries.coerceIn(1, 10)
            it[Keys.VIDEO_AGENT_TOOL_TIMEOUT_MS] = toolTimeoutMs.coerceIn(
                MIN_VIDEO_AGENT_TOOL_TIMEOUT_MS,
                MAX_VIDEO_AGENT_TOOL_TIMEOUT_MS
            )
        }
    }

    suspend fun setVideoAgentTokenLimits(maxInput: Int, maxOutput: Int) {
        context.agentSettingsStore.edit {
            it[Keys.VIDEO_AGENT_MAX_INPUT_TOKENS] = maxInput.coerceIn(8_000, 200_000)
            it[Keys.VIDEO_AGENT_MAX_OUTPUT_TOKENS] = maxOutput.coerceIn(4_096, 65_536)
        }
    }

    suspend fun setVideoAgentDefaults(
        resolution: String,
        subtitleStyle: String,
        autoDucking: Boolean,
        autoSaveToGallery: Boolean
    ) {
        context.agentSettingsStore.edit {
            it[Keys.VIDEO_AGENT_DEFAULT_RESOLUTION] = resolution
            it[Keys.VIDEO_AGENT_DEFAULT_SUBTITLE_STYLE] = subtitleStyle
            it[Keys.VIDEO_AGENT_DEFAULT_AUTO_DUCKING] = autoDucking
            it[Keys.VIDEO_AGENT_AUTO_SAVE_TO_GALLERY] = autoSaveToGallery
        }
    }

    suspend fun setVideoAgentToolsConfig(
        webSearchEnabled: Boolean,
        imageGenEnabled: Boolean,
        imageGenServiceId: String,
        imageGenModelId: String,
        visionEnabled: Boolean = true,
        visionServiceId: String = "",
        visionModelId: String = ""
    ) {
        context.agentSettingsStore.edit {
            it[Keys.VIDEO_AGENT_WEB_SEARCH_ENABLED] = webSearchEnabled
            it[Keys.VIDEO_AGENT_IMAGE_GEN_ENABLED] = imageGenEnabled
            it[Keys.VIDEO_AGENT_IMAGE_GEN_SERVICE_ID] = imageGenServiceId.trim()
            it[Keys.VIDEO_AGENT_IMAGE_GEN_MODEL_ID] = imageGenModelId.trim()
            it[Keys.VIDEO_AGENT_VISION_ENABLED] = visionEnabled
            it[Keys.VIDEO_AGENT_VISION_SERVICE_ID] = visionServiceId.trim()
            it[Keys.VIDEO_AGENT_VISION_MODEL_ID] = visionModelId.trim()
        }
    }

    suspend fun setVideoAgentTokenNoticeAcknowledged(acknowledged: Boolean) {
        context.agentSettingsStore.edit { it[Keys.VIDEO_AGENT_TOKEN_NOTICE_ACK] = acknowledged }
    }

    suspend fun setScreenAgentLimits(
        maxSteps: Int,
        maxRetries: Int,
        maxNodes: Int
    ) {
        context.agentSettingsStore.edit {
            it[Keys.SCREEN_AGENT_MAX_STEPS] = maxSteps.coerceIn(MIN_SCREEN_AGENT_STEPS, MAX_SCREEN_AGENT_STEPS)
            it[Keys.SCREEN_AGENT_MAX_RETRIES] = maxRetries.coerceIn(1, 10)
            it[Keys.SCREEN_AGENT_MAX_NODES] = maxNodes.coerceIn(MIN_SCREEN_AGENT_NODES, MAX_SCREEN_AGENT_NODES)
        }
    }

    suspend fun setScreenAgentTokenLimits(maxInput: Int, maxOutput: Int) {
        context.agentSettingsStore.edit {
            it[Keys.SCREEN_AGENT_MAX_INPUT_TOKENS] = maxInput.coerceIn(8_000, 128_000)
            it[Keys.SCREEN_AGENT_MAX_OUTPUT_TOKENS] = maxOutput.coerceIn(2_048, 32_768)
        }
    }

    suspend fun setScreenAgentBehavior(
        actionSettleMs: Long,
        autoMinimizeOverlay: Boolean,
        showCursorOverlay: Boolean,
        cursorMotionSpeed: String
    ) {
        val safeSpeed = cursorMotionSpeed.takeIf { it == "FAST" || it == "NORMAL" || it == "SMOOTH" } ?: "NORMAL"
        context.agentSettingsStore.edit {
            it[Keys.SCREEN_AGENT_ACTION_SETTLE_MS] = actionSettleMs.coerceIn(
                MIN_SCREEN_AGENT_SETTLE_MS,
                MAX_SCREEN_AGENT_SETTLE_MS
            )
            it[Keys.SCREEN_AGENT_AUTO_MINIMIZE_OVERLAY] = autoMinimizeOverlay
            it[Keys.SCREEN_AGENT_SHOW_CURSOR_OVERLAY] = showCursorOverlay
            it[Keys.SCREEN_AGENT_CURSOR_MOTION_SPEED] = safeSpeed
        }
    }

    suspend fun setStudyAgentLimits(maxSteps: Int, maxRetries: Int) {
        context.agentSettingsStore.edit {
            it[Keys.STUDY_AGENT_MAX_STEPS] = maxSteps.coerceIn(MIN_STUDY_AGENT_STEPS, MAX_STUDY_AGENT_STEPS)
            it[Keys.STUDY_AGENT_MAX_RETRIES] = maxRetries.coerceIn(1, 8)
        }
    }

    suspend fun setStudyAgentTokenLimits(maxInput: Int, maxOutput: Int) {
        context.agentSettingsStore.edit {
            it[Keys.STUDY_AGENT_MAX_INPUT_TOKENS] = maxInput.coerceIn(8_000, 128_000)
            it[Keys.STUDY_AGENT_MAX_OUTPUT_TOKENS] = maxOutput.coerceIn(2_048, 32_768)
        }
    }

    suspend fun setStudyAgentDefaults(
        defaultTheme: String,
        defaultQuizCount: Int,
        autoSaveGallery: Boolean,
        webSearchEnabled: Boolean
    ) {
        val safeTheme = defaultTheme.takeIf {
            it in setOf("ACADEMIC", "PASTEL", "NOTEBOOK", "MIDNIGHT", "EMERALD", "SUNSET")
        } ?: "ACADEMIC"
        context.agentSettingsStore.edit {
            it[Keys.STUDY_AGENT_DEFAULT_THEME] = safeTheme
            it[Keys.STUDY_AGENT_DEFAULT_QUIZ_COUNT] = defaultQuizCount.coerceIn(
                MIN_STUDY_AGENT_QUIZ_COUNT,
                MAX_STUDY_AGENT_QUIZ_COUNT
            )
            it[Keys.STUDY_AGENT_AUTO_SAVE_GALLERY] = autoSaveGallery
            it[Keys.STUDY_AGENT_WEB_SEARCH_ENABLED] = webSearchEnabled
        }
    }
}
