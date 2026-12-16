package com.example.tool.impl

import android.graphics.BitmapFactory
import com.example.ai.providers.GeneratedImagePayload
import com.example.ai.providers.ImageGenerationRepository
import com.example.ai.providers.ProviderRepository
import com.example.appagent.AppAgentProjectManager
import com.example.appagent.PreflightReport
import com.example.appagent.PreflightSeverity
import com.example.appagent.model.BuildPhase
import com.example.appagent.model.BuildVariant
import com.example.appagent.model.JavaVersion
import com.example.appagent.toolchain.InstallOutcome
import com.example.security.SecurityGuards
import com.example.settings.AgentSettingsState
import com.example.settings.SettingsPreferencesRepository
import com.example.tool.engine.AgentTool
import com.example.tool.engine.RiskLevel
import com.example.tool.engine.ToolCategory
import com.example.tool.engine.ToolExecutionContext
import com.example.tool.engine.ToolExecutionOutput
import com.example.tool.engine.ToolExecutionType
import com.example.tool.engine.ToolManifest
import com.example.tool.engine.VerificationStrategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

val APP_AGENT_ONLY_TOOL_IDS = setOf(
    "app_project_create_or_open",
    "app_get_status",
    "app_update_config",
    "app_preflight_check",
    "app_mark_ready_for_build",
    "app_get_ui_design_guide",
    "app_add_dependency",
    "app_remove_dependency",
    "app_list_dependencies",
    "app_manage_repositories",
    "app_browse_local_icons",
    "app_add_local_icon",
    "app_generate_app_icon",
    "app_generate_image",
    "app_download_asset",
    "app_build_apk",
    "app_read_build_log",
    "app_install_apk"
)

val APP_AGENT_WEB_TOOL_IDS = setOf(
    "web_search",
    "extract_page_content",
    "search_within_page"
)

val APP_AGENT_ALLOWED_TOOL_IDS: Set<String> =
    APP_AGENT_ONLY_TOOL_IDS +
        CODING_STUDIO_ENTRY_TOOL_IDS +
        CODING_STUDIO_SCOPED_TOOL_IDS +
        setOf("terminal_exec") +
        APP_AGENT_WEB_TOOL_IDS

private fun appSchema(
    props: Map<String, JSONObject>,
    required: List<String> = emptyList()
): JSONObject {
    val p = JSONObject()
    props.forEach { (k, v) -> p.put(k, v) }
    return JSONObject()
        .put("type", "object")
        .put("properties", p)
        .put("required", JSONArray(required))
}

private fun appStr(desc: String) = JSONObject().put("type", "string").put("description", desc)
private fun appInt(desc: String) = JSONObject().put("type", "integer").put("description", desc)
private fun appBool(desc: String) = JSONObject().put("type", "boolean").put("description", desc)

private fun appFail(context: ToolExecutionContext, userMsg: String, err: String): ToolExecutionOutput =
    ToolExecutionOutput(
        callId = context.executionId,
        executionId = context.executionId,
        success = false,
        structuredJson = JSONObject().put("error", err),
        summaryForUser = userMsg,
        summaryForModel = err,
        errorMessage = err
    )

private fun PreflightReport.toJson(projectName: String): JSONObject {
    val issuesArr = JSONArray()
    issues.take(40).forEach { issue ->
        issuesArr.put(
            JSONObject()
                .put("severity", issue.severity.name)
                .put("category", issue.category.name)
                .put("title", issue.title)
                .put("message", issue.message)
                .put("file_path", issue.filePath)
                .put("line", issue.line ?: -1)
                .put("fix_hint", issue.fixHint ?: "")
        )
    }
    val statsObj = JSONObject()
        .put("xml_files_scanned", stats.xmlFilesScanned)
        .put("java_files_scanned", stats.javaFilesScanned)
        .put("resource_defs_count", stats.resourceDefsCount)
        .put("activity_classes_count", stats.activityClassesCount)
        .put("declared_activities_count", stats.declaredActivitiesCount)
        .put("duration_ms", stats.durationMs)
    return JSONObject()
        .put("project_name", projectName)
        .put("passed", passed)
        .put("error_count", errorCount)
        .put("warning_count", warningCount)
        .put("stats", statsObj)
        .put("issues", issuesArr)
}

fun buildAppAgentTools(
    projectManager: AppAgentProjectManager,
    imageGenRepository: ImageGenerationRepository? = null,
    providerRepository: ProviderRepository? = null,
    settingsRepo: SettingsPreferencesRepository? = null
): List<AgentTool> = listOf(

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_project_create_or_open",
            displayName = "Create / Open Android App Project",
            description = "Creates a new Java + XML Android application project from the java_empty template (or opens an existing one), sets packageName/appName/minSdk/targetSdk/javaVersion/variant, and sets it as the active App Agent & terminal workspace.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Folder/project name (e.g., 'EpsilonCalc')."),
                    "package_name" to appStr("Optional Java package / applicationId (e.g., 'com.example.epsiloncalc')."),
                    "app_name" to appStr("Optional display name in strings.xml (e.g., 'Epsilon Calculator')."),
                    "min_sdk" to appInt("Optional minSdk (21..36, default 24)."),
                    "target_sdk" to appInt("Optional targetSdk (24..36, default 34)."),
                    "java_version" to appStr("Optional Java version: JAVA_8, JAVA_11, or JAVA_17 (default JAVA_17)."),
                    "variant" to appStr("Optional build variant: DEBUG or RELEASE (default DEBUG).")
                ),
                required = listOf("project_name")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val name = args.optString("project_name").trim()
            if (name.isEmpty()) return appFail(context, "Project name required", "project_name cannot be empty")
            return runCatching {
                val effTarget = args.optInt("target_sdk", 34).coerceIn(24, 36)
                val effMin = args.optInt("min_sdk", 24).coerceIn(21, effTarget)
                val (summary, isNew) = projectManager.createOrOpenProject(
                    projectName = name,
                    packageName = args.optString("package_name").takeIf { it.isNotBlank() },
                    appName = args.optString("app_name").takeIf { it.isNotBlank() },
                    defaultMinSdk = effMin,
                    defaultTargetSdk = effTarget,
                    defaultJavaVersion = JavaVersion.fromString(args.optString("java_version", "JAVA_17")),
                    defaultVariant = BuildVariant.fromString(args.optString("variant", "DEBUG")),
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
                )
                val cfg = summary.config
                val out = JSONObject()
                    .put("created_new", isNew)
                    .put("project_name", summary.projectName)
                    .put("root_path", summary.rootDir.absolutePath)
                    .put("package_name", cfg.packageName)
                    .put("app_name", cfg.appName)
                    .put("min_sdk", cfg.minSdk)
                    .put("target_sdk", cfg.targetSdk)
                    .put("java_version", cfg.javaVersion.name)
                    .put("variant", cfg.variant.name)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "${if (isNew) "Created" else "Opened"} Android app '${summary.projectName}' (${cfg.packageName})",
                    summaryForModel = out.toString(),
                    targetPathOrScope = summary.rootDir.absolutePath
                )
            }.getOrElse { e -> appFail(context, "Failed to open project: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_update_config",
            displayName = "Update App Config",
            description = "Updates Android app project settings (packageName, appName, minSdk, targetSdk, javaVersion, variant DEBUG/RELEASE, versionCode, versionName, viewBindingEnabled, useLegacyPackaging, minifyEnabled).",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "package_name" to appStr("New packageName (renames Java package and manifest)."),
                    "app_name" to appStr("New app_name in strings.xml."),
                    "min_sdk" to appInt("Minimum SDK (21..36)."),
                    "target_sdk" to appInt("Target SDK (24..36)."),
                    "java_version" to appStr("JAVA_8, JAVA_11, or JAVA_17."),
                    "variant" to appStr("DEBUG or RELEASE."),
                    "version_code" to appInt("Integer versionCode."),
                    "version_name" to appStr("Version name string (e.g. '1.0.1')."),
                    "view_binding_enabled" to appBool("Enable ViewBinding generation."),
                    "use_legacy_packaging" to appBool("Compress native .so libraries inside APK."),
                    "minify_enabled" to appBool("Enable R8 shrinking/optimization in RELEASE builds.")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val updated = projectManager.updateConfig(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    packageName = args.optString("package_name").takeIf { it.isNotBlank() },
                    appName = args.optString("app_name").takeIf { it.isNotBlank() },
                    minSdk = if (args.has("min_sdk")) args.optInt("min_sdk") else null,
                    targetSdk = if (args.has("target_sdk")) args.optInt("target_sdk") else null,
                    javaVersion = args.optString("java_version").takeIf { it.isNotBlank() }?.let { JavaVersion.fromString(it) },
                    variant = args.optString("variant").takeIf { it.isNotBlank() }?.let { BuildVariant.fromString(it) },
                    versionCode = if (args.has("version_code")) args.optInt("version_code") else null,
                    versionName = args.optString("version_name").takeIf { it.isNotBlank() },
                    viewBindingEnabled = if (args.has("view_binding_enabled")) args.optBoolean("view_binding_enabled") else null,
                    useLegacyPackaging = if (args.has("use_legacy_packaging")) args.optBoolean("use_legacy_packaging") else null,
                    minifyEnabled = if (args.has("minify_enabled")) args.optBoolean("minify_enabled") else null
                )
                val cfg = updated.config
                val json = JSONObject()
                    .put("project_name", cfg.name)
                    .put("package_name", cfg.packageName)
                    .put("app_name", cfg.appName)
                    .put("min_sdk", cfg.minSdk)
                    .put("target_sdk", cfg.targetSdk)
                    .put("java_version", cfg.javaVersion.name)
                    .put("variant", cfg.variant.name)
                    .put("version_code", cfg.versionCode)
                    .put("version_name", cfg.versionName)
                    .put("view_binding_enabled", cfg.viewBindingEnabled)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = json,
                    summaryForUser = "Updated config for '${cfg.name}'",
                    summaryForModel = json.toString(),
                    targetPathOrScope = updated.rootDir.absolutePath
                )
            }.getOrElse { e -> appFail(context, "Config update failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_add_dependency",
            displayName = "Add Maven Dependency",
            description = "Adds or updates a Maven/AAR/JAR dependency (Google Maven, Maven Central, JitPack) in the active Android app project (e.g., com.google.android.material:material:1.12.0 or androidx.appcompat:appcompat:1.7.0).",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name."),
                    "group_id" to appStr("Maven groupId (e.g., 'androidx.appcompat')."),
                    "artifact_id" to appStr("Maven artifactId (e.g., 'appcompat')."),
                    "version" to appStr("Maven version or range (e.g., '1.7.0')."),
                    "scope" to appStr("Optional scope: compile (default), runtime, or provided.")
                ),
                required = listOf("group_id", "artifact_id", "version")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val g = args.optString("group_id").trim()
                val a = args.optString("artifact_id").trim()
                val v = args.optString("version").trim()
                val scope = args.optString("scope", "compile").trim()
                val summary = projectManager.addDependency(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    groupId = g,
                    artifactId = a,
                    version = v,
                    scope = scope
                )
                val out = JSONObject()
                    .put("added", "$g:$a:$v")
                    .put("total_dependencies", summary.config.dependencies.size)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Added dependency $g:$a:$v",
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "Add dependency failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_remove_dependency",
            displayName = "Remove Maven Dependency",
            description = "Removes a Maven dependency by group_id and artifact_id from the active Android app project.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name."),
                    "group_id" to appStr("Maven groupId."),
                    "artifact_id" to appStr("Maven artifactId.")
                ),
                required = listOf("group_id", "artifact_id")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val g = args.optString("group_id").trim()
                val a = args.optString("artifact_id").trim()
                val summary = projectManager.removeDependency(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    groupId = g,
                    artifactId = a
                )
                val out = JSONObject()
                    .put("removed", "$g:$a")
                    .put("total_dependencies", summary.config.dependencies.size)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Removed dependency $g:$a",
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "Remove dependency failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_list_dependencies",
            displayName = "List App Dependencies",
            description = "Lists all Maven/AAR/JAR dependencies configured in the active Android app project.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(mapOf("project_name" to appStr("Optional project name."))),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val deps = projectManager.listDependencies(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() }
                )
                val arr = JSONArray()
                deps.forEach { d ->
                    arr.put(
                        JSONObject()
                            .put("group_id", d.groupId)
                            .put("artifact_id", d.artifactId)
                            .put("version", d.version)
                            .put("scope", d.scope)
                    )
                }
                val out = JSONObject().put("count", deps.size).put("dependencies", arr)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "${deps.size} dependencies configured",
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "List dependencies failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_build_apk",
            displayName = "Build Android APK",
            description = "Runs the full on-device Android build pipeline (Dependency Resolver, ManifestMergerV2, StyleThemeMerger, ResourceQualifierMerger, AAPT2 compile & link, LibraryRGeneratorV3, ViewBinding, ECJ Java 8-17, D8/R8 + Desugar, ApkPackager, zipalign, V1/V2/V3 ApkSigner, ApkVerifier) and saves .ide/last-build.log.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name."),
                    "variant" to appStr("Optional override: DEBUG or RELEASE."),
                    "skip_preflight" to appBool("Optional override to bypass fast pre-build sanity check (default false).")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            networkRequirement = true,
            timeoutMs = 1_000_000L,
            maxRetries = 1,
            isIdempotent = false,
            verificationStrategy = VerificationStrategy.FILE_EXISTS_AND_SIZE
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
                val explicitProject = args.optString("project_name").takeIf { it.isNotBlank() }
                val skipPreflight = args.optBoolean("skip_preflight", false)

                if (!skipPreflight) {
                    val (projSummary, preflight) = projectManager.runPreflightCheck(
                        sessionKey = sessionKey,
                        explicitProjectName = explicitProject
                    )
                    if (!preflight.passed) {
                        val probsArr = JSONArray()
                        preflight.issues.take(25).forEach { issue ->
                            probsArr.put(
                                JSONObject()
                                    .put("severity", issue.severity.name)
                                    .put("category", issue.category.name)
                                    .put("message", "${issue.title}: ${issue.message}")
                                    .put("file", issue.filePath)
                                    .put("line", issue.line ?: -1)
                                    .put("suggestion", issue.fixHint ?: "")
                            )
                        }
                        val firstErr = preflight.issues.firstOrNull { it.severity == PreflightSeverity.ERROR }
                        val summaryMsg = "Pre-build check caught ${preflight.errorCount} blocking error(s) in ${preflight.stats.durationMs}ms before starting APK compilation."
                        val json = JSONObject()
                            .put("success", false)
                            .put("preflight_failed", true)
                            .put("cancelled_by_user", false)
                            .put("failed_phase", "PREFLIGHT_CHECK")
                            .put("error_message", firstErr?.let { "${it.filePath}: ${it.message}" } ?: summaryMsg)
                            .put("problems", probsArr)
                            .put("preflight_report", preflight.toJson(projSummary.projectName))
                            .put("diagnostics_summary", summaryMsg)
                            .put("instruction", "Fix the preflight issues listed in 'problems' / 'preflight_report' first, then call app_mark_ready_for_build(ready=true) and retry app_build_apk.")
                        return@runCatching ToolExecutionOutput(
                            callId = context.executionId,
                            executionId = context.executionId,
                            success = false,
                            structuredJson = json,
                            summaryForUser = summaryMsg,
                            summaryForModel = json.toString(),
                            errorMessage = summaryMsg
                        )
                    }
                }

                val variant = args.optString("variant").takeIf { it.isNotBlank() }?.let { BuildVariant.fromString(it) }
                val res = projectManager.buildApk(
                    sessionKey = sessionKey,
                    explicitProjectName = explicitProject,
                    variantOverride = variant
                )
                val cancelledByUser = res.error?.phase == BuildPhase.CANCELLED &&
                    (res.error.message.contains("by user", ignoreCase = true))
                val probsArr = JSONArray()
                res.problems.take(25).forEach { p ->
                    probsArr.put(
                        JSONObject()
                            .put("severity", p.severity.name)
                            .put("category", p.category)
                            .put("message", p.message)
                            .put("file", p.filePath ?: "")
                            .put("line", p.line ?: -1)
                            .put("suggestion", p.suggestion ?: "")
                    )
                }
                val json = JSONObject()
                    .put("success", res.success)
                    .put("cancelled_by_user", cancelledByUser)
                    .put("variant", res.variant.name)
                    .put("apk_path", res.apkFile?.absolutePath ?: "")
                    .put("apk_size_bytes", res.apkSizeBytes)
                    .put("duration_ms", res.durationMs)
                    .put("failed_phase", res.error?.phase?.name ?: "")
                    .put("error_message", res.error?.message ?: "")
                    .put("problems", probsArr)
                    .put("diagnostics_summary", res.diagnosticsSummary)
                if (cancelledByUser) {
                    json.put(
                        "instruction",
                        "The user explicitly cancelled this build. Inform the user clearly that the build was stopped per their request and ask how they want to proceed. Do NOT automatically restart app_build_apk."
                    )
                }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = res.success,
                    structuredJson = json,
                    summaryForUser = when {
                        res.success -> "APK built (${res.variant.displayName}, ${res.apkSizeBytes / 1024} KB in ${res.durationMs}ms)"
                        cancelledByUser -> "Build cancelled by user"
                        else -> "Build failed at ${res.error?.phase?.title ?: "unknown"}: ${res.error?.message ?: ""}"
                    },
                    summaryForModel = json.toString(),
                    targetPathOrScope = res.apkFile?.absolutePath ?: "",
                    errorMessage = if (res.success) null else res.error?.message
                )
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                appFail(context, "APK build error: ${e.message}", e.message ?: "Error")
            }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_read_build_log",
            displayName = "Read Build Log",
            description = "Reads the persisted .ide/last-build.log with pagination and optional errors-only filter for diagnosing build errors.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name."),
                    "offset_lines" to appInt("0-based starting line index (default 0)."),
                    "limit_lines" to appInt("Maximum lines to return (default 150)."),
                    "only_errors" to appBool("If true, returns only error/exception lines.")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val offset = args.optInt("offset_lines", 0).coerceAtLeast(0)
                val limit = args.optInt("limit_lines", 150).coerceIn(1, 500)
                val onlyErrors = args.optBoolean("only_errors", false)
                val (slice, total, nextOffset) = projectManager.readBuildLog(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    offsetLines = offset,
                    limitLines = limit,
                    onlyErrors = onlyErrors
                )
                val json = JSONObject()
                    .put("total_lines", total)
                    .put("offset", offset)
                    .put("next_offset", nextOffset)
                    .put("only_errors", onlyErrors)
                    .put("log", slice)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = json,
                    summaryForUser = "Read build log lines $offset..$nextOffset of $total",
                    summaryForModel = json.toString()
                )
            }.getOrElse { e -> appFail(context, "Failed to read build log: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_install_apk",
            displayName = "Install Built APK",
            description = "Stages the built APK and triggers Android PackageInstaller / FileProvider installation flow on the device.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name."),
                    "apk_path" to appStr("Optional explicit APK file path.")
                )
            ),
            riskLevel = RiskLevel.MEDIUM_RISK,
            isIdempotent = false,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val outcome = projectManager.installApk(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    apkPathOverride = args.optString("apk_path").takeIf { it.isNotBlank() }
                )
                val (ok, msg, pkg) = when (outcome) {
                    is InstallOutcome.Installed -> Triple(true, "Installed ${outcome.packageName}", outcome.packageName)
                    is InstallOutcome.LaunchedSystemInstaller -> Triple(true, outcome.note, "")
                    is InstallOutcome.NeedsUserConfirmation -> Triple(true, outcome.message, "")
                    is InstallOutcome.Failed -> Triple(false, outcome.message, "")
                }
                val json = JSONObject().put("installed", ok).put("message", msg).put("package_name", pkg)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = ok,
                    structuredJson = json,
                    summaryForUser = msg,
                    summaryForModel = json.toString(),
                    errorMessage = if (ok) null else msg
                )
            }.getOrElse { e -> appFail(context, "APK install error: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_manage_repositories",
            displayName = "Manage Maven Repositories",
            description = "Lists, adds, updates, enables/disables, reorders, removes (including default Google/Central/JitPack), or resets the Maven repositories used to resolve and download dependencies for the active Android app project.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "action" to appStr("One of: list, add, update, remove, enable, disable, move_up, move_down, reset_defaults."),
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "repo_id" to appStr("Repository ID (e.g., 'google', 'central', 'jitpack', or custom id). Required for update/remove/enable/disable/move_up/move_down unless url matches."),
                    "name" to appStr("Human-readable repository name (for add/update)."),
                    "url" to appStr("Maven base URL starting with http:// or https:// (for add/update, e.g., 'https://maven.aliyun.com/repository/google')."),
                    "priority" to appInt("Sort priority integer (smaller runs earlier, e.g., 5, 10, 20, 50)."),
                    "enabled" to appBool("Whether the repository is active (for add/update).")
                ),
                required = listOf("action")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val action = args.optString("action", "list").trim().ifBlank { "list" }
                val res = projectManager.manageRepositories(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    action = action,
                    repoId = args.optString("repo_id").takeIf { it.isNotBlank() },
                    name = args.optString("name").takeIf { it.isNotBlank() },
                    url = args.optString("url").takeIf { it.isNotBlank() },
                    priority = if (args.has("priority")) args.optInt("priority") else null,
                    enabled = if (args.has("enabled")) args.optBoolean("enabled") else null
                )
                val repos = res.summary.config.repositories.sortedBy { it.priority }
                val reposArr = JSONArray().apply {
                    repos.forEach { r ->
                        put(
                            JSONObject()
                                .put("id", r.id)
                                .put("name", r.name)
                                .put("url", r.normalizedBaseUrl())
                                .put("type", r.type.name)
                                .put("priority", r.priority)
                                .put("enabled", r.enabled)
                        )
                    }
                }
                val out = JSONObject()
                    .put("project_name", res.summary.projectName)
                    .put("action", action)
                    .put("changed", res.changed)
                    .put("message", res.message)
                    .put("total_count", repos.size)
                    .put("active_count", repos.count { it.enabled })
                    .put("repositories", reposArr)
                res.affectedRepo?.let { out.put("affected_repo", it.toJson()) }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = res.message,
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "Repository action failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_browse_local_icons",
            displayName = "Browse Local Drawable Icons",
            description = "Loads and searches the built-in local Android Vector Drawable repository (130+ ready-to-use vector icons across navigation, action, communication, media, commerce, charts, device, status, etc.) and returns exact drawable_name, @drawable/... and R.drawable.... references.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "query" to appStr("Optional search keyword(s), e.g., 'settings', 'cart', 'arrow', 'battery', 'music'."),
                    "category" to appStr("Optional category filter (e.g., navigation, action, communication, social, media, files, commerce, charts, device, status, travel, coding, fitness, weather, education)."),
                    "offset" to appInt("0-based pagination offset (default 0)."),
                    "limit" to appInt("Maximum icons to return per call (1..150, default 40).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val query = args.optString("query", "").trim()
                val category = args.optString("category", "").trim().takeIf { it.isNotEmpty() }
                val offset = args.optInt("offset", 0).coerceAtLeast(0)
                val limit = args.optInt("limit", 40).coerceIn(1, 150)

                val page = projectManager.browseLocalIcons(
                    query = query,
                    category = category,
                    offset = offset,
                    limit = limit
                )
                val catsObj = JSONObject()
                page.categories.forEach { (k, v) -> catsObj.put(k, v) }
                val iconsArr = JSONArray().apply {
                    page.icons.forEach { icon ->
                        put(
                            JSONObject()
                                .put("id", icon.id)
                                .put("drawable_name", icon.drawableName)
                                .put("title", icon.title)
                                .put("category", icon.category)
                                .put("tags", JSONArray(icon.tags))
                                .put("xml_reference", "@drawable/${icon.drawableName}")
                                .put("java_reference", "R.drawable.${icon.drawableName}")
                        )
                    }
                }
                val out = JSONObject()
                    .put("total_catalog_count", page.totalCatalogCount)
                    .put("total_matched_count", page.totalMatchedCount)
                    .put("offset", page.offset)
                    .put("limit", page.limit)
                    .put("has_more", page.hasMore)
                    .put("categories", catsObj)
                    .put("icons", iconsArr)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Found ${page.totalMatchedCount} local icon(s) (showing ${page.icons.size})",
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "Browse local icons failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_add_local_icon",
            displayName = "Add Local Drawable Icon to Project",
            description = "Copies one or more selected vector icons from the built-in local icon repository into the active project's app/src/main/res/drawable/ folder (with optional custom drawable target_name and #RRGGBB/#AARRGGBB tint_color), and returns the exact drawable_name, @drawable/<name>, and R.drawable.<name> so you can reference it directly in XML and Java.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "icon_id" to appStr("Single icon id or drawable name from app_browse_local_icons (e.g., 'ic_settings' or 'settings')."),
                    "target_name" to appStr("Optional custom drawable resource filename without .xml (e.g., 'ic_nav_home')."),
                    "tint_color" to appStr("Optional hex fill color applied to vector paths (e.g., '#FFFFFF', '#FF6200EE')."),
                    "overwrite" to appBool("Whether to overwrite an existing drawable file (default true)."),
                    "icons" to JSONObject()
                        .put("type", "array")
                        .put(
                            "description",
                            "Optional batch list of icons to add at once. Items can be strings (icon_id) or objects {icon_id, target_name, tint_color}."
                        )
                        .put("items", JSONObject().put("type", "string"))
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.FILE_EXISTS_AND_SIZE
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val defaultTint = args.optString("tint_color").takeIf { it.isNotBlank() }
                val singleTargetName = args.optString("target_name").takeIf { it.isNotBlank() }
                val overwrite = args.optBoolean("overwrite", true)

                val requests = mutableListOf<Triple<String, String?, String?>>()
                val singleId = args.optString("icon_id").trim()
                    .ifEmpty { args.optString("icon_name").trim() }
                if (singleId.isNotEmpty()) {
                    requests.add(Triple(singleId, singleTargetName, defaultTint))
                }

                val iconsArr = args.optJSONArray("icons")
                if (iconsArr != null) {
                    for (i in 0 until iconsArr.length()) {
                        when (val item = iconsArr.opt(i)) {
                            is String -> {
                                val clean = item.trim()
                                if (clean.isNotEmpty()) requests.add(Triple(clean, null, defaultTint))
                            }
                            is JSONObject -> {
                                val id = item.optString("icon_id").ifBlank { item.optString("id") }
                                    .ifBlank { item.optString("icon_name") }.trim()
                                val target = item.optString("target_name").takeIf { it.isNotBlank() }
                                val tint = item.optString("tint_color").takeIf { it.isNotBlank() } ?: defaultTint
                                if (id.isNotEmpty()) requests.add(Triple(id, target, tint))
                            }
                        }
                    }
                } else if (args.has("icons") && requests.isEmpty()) {
                    args.optString("icons").split(',', ';', '\n')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { requests.add(Triple(it, null, defaultTint)) }
                }

                val (summary, addedList) = projectManager.addLocalIconsToProject(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() },
                    iconRequests = requests,
                    overwrite = overwrite
                )

                val addedArr = JSONArray().apply {
                    addedList.forEach { item ->
                        put(
                            JSONObject()
                                .put("icon_id", item.iconId)
                                .put("title", item.title)
                                .put("category", item.category)
                                .put("drawable_name", item.drawableName)
                                .put("relative_path", item.relativePath)
                                .put("xml_reference", item.xmlReference)
                                .put("java_reference", item.javaReference)
                                .put("size_bytes", item.sizeBytes)
                                .put("overwritten", item.overwritten)
                                .put("tint_color", item.tintColor ?: "")
                        )
                    }
                }
                val out = JSONObject()
                    .put("project_name", summary.projectName)
                    .put("added_count", addedList.size)
                    .put("added_icons", addedArr)
                val namesPreview = addedList.joinToString(", ") { it.xmlReference }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Added ${addedList.size} drawable icon(s): $namesPreview",
                    summaryForModel = out.toString(),
                    targetPathOrScope = addedList.firstOrNull()?.absolutePath ?: summary.rootDir.absolutePath
                )
            }.getOrElse { e -> appFail(context, "Add local icon failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_get_status",
            displayName = "Inspect App Project & Build Status",
            description = "Returns the exact current workspace situation: active project config, existing Java/layout/drawable/values files, readyForBuild flag, live build progress/phase, whether the last build succeeded, failed, or was cancelled by the user, and all existing projects. Call this first whenever checking what happened or resuming work so you never recreate an existing project unnecessarily.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional explicit project name to inspect (defaults to active project).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val snap = projectManager.getProjectStatusSnapshot(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() }
                )
                val fg = snap.buildState
                val liveBuildObj = JSONObject()
                    .put("is_building", fg.isBuilding)
                    .put("project_name", fg.projectName)
                    .put("current_phase", fg.currentPhase.name)
                    .put("current_phase_title", fg.currentPhase.title)
                    .put("progress_percent", (fg.progressFraction * 100).toInt())
                    .put("completed_steps", JSONArray(fg.steps.filter { it.status.name == "COMPLETED" }.map { "${it.phase.name}(${it.durationMs}ms)" }))
                    .put("failed_steps", JSONArray(fg.steps.filter { it.status.name == "FAILED" }.map { it.phase.name }))
                    .put("problems_count", fg.problems.size)
                    .put("recent_logs", JSONArray(fg.logs.takeLast(12).map { "[${it.phase.name}] ${it.message}" }))

                val activeProjObj = snap.activeProject?.let { s ->
                    JSONObject()
                        .put("project_name", s.projectName)
                        .put("root_path", s.rootDir.absolutePath)
                        .put("package_name", s.config.packageName)
                        .put("app_name", s.config.appName)
                        .put("min_sdk", s.config.minSdk)
                        .put("target_sdk", s.config.targetSdk)
                        .put("java_version", s.config.javaVersion.name)
                        .put("variant", s.config.variant.name)
                        .put("ready_for_build", s.config.readyForBuild)
                        .put("is_ready_for_build", s.isReadyForBuild)
                        .put("ready_for_build_note", s.config.readyForBuildNote ?: "")
                        .put("dependencies_count", s.config.dependencies.size)
                        .put("repositories_count", s.config.repositories.size)
                } ?: JSONObject.NULL

                val filesObj = JSONObject()
                    .put("total_files", snap.totalProjectFilesCount)
                    .put("has_manifest", snap.hasManifest)
                    .put("has_main_activity", snap.hasMainActivity)
                    .put("java_files", JSONArray(snap.javaFiles))
                    .put("layout_files", JSONArray(snap.layoutFiles))
                    .put("drawable_files", JSONArray(snap.drawableFiles))
                    .put("values_files", JSONArray(snap.valuesFiles))
                    .put("raw_files", JSONArray(snap.rawFiles))
                    .put("asset_files", JSONArray(snap.assetFiles))

                val lastBuildObj = snap.activeProject?.let { s ->
                    JSONObject()
                        .put("last_build_success", s.lastBuildSuccess ?: JSONObject.NULL)
                        .put("cancelled_by_user", s.lastBuildCancelledByUser)
                        .put("cancelled_at_ms", s.lastBuildCancelledAtMs ?: 0L)
                        .put("apk_path", s.lastBuildApkPath ?: "")
                        .put("apk_size_bytes", s.lastBuildApkSizeBytes ?: 0L)
                        .put("failed_phase", s.lastBuildFailedPhase ?: "")
                        .put("error_message", s.lastBuildErrorMessage ?: "")
                        .put("has_last_build_log", snap.hasLastBuildLog)
                        .put("last_build_log_tail", JSONArray(snap.lastBuildLogTail))
                } ?: JSONObject.NULL

                val allProjectsArr = JSONArray().apply {
                    snap.allProjects.forEach { p ->
                        put(
                            JSONObject()
                                .put("project_name", p.projectName)
                                .put("package_name", p.config.packageName)
                                .put("is_ready_for_build", p.isReadyForBuild)
                                .put("last_build_success", p.lastBuildSuccess ?: JSONObject.NULL)
                                .put("cancelled_by_user", p.lastBuildCancelledByUser)
                        )
                    }
                }

                val out = JSONObject()
                    .put("has_active_project", snap.hasActiveProject)
                    .put("active_project", activeProjObj)
                    .put("project_files", filesObj)
                    .put("live_build_state", liveBuildObj)
                    .put("last_build", lastBuildObj)
                    .put("all_projects", allProjectsArr)

                val summaryText = buildString {
                    if (snap.activeProject != null) {
                        append("Project '${snap.activeProject.projectName}' (${snap.javaFiles.size} Java, ${snap.layoutFiles.size} layouts, readyForBuild=${snap.activeProject.isReadyForBuild})")
                        if (fg.isBuilding) {
                            append(" — Building: ${fg.currentPhase.title} (${(fg.progressFraction * 100).toInt()}%)")
                        } else if (snap.activeProject.lastBuildCancelledByUser) {
                            append(" — Last build cancelled by user")
                        } else if (snap.activeProject.lastBuildSuccess == true) {
                            append(" — Last build succeeded")
                        } else if (snap.activeProject.lastBuildSuccess == false) {
                            append(" — Last build failed")
                        }
                    } else {
                        append("No active project (${snap.allProjects.size} existing project(s) on disk)")
                    }
                }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = summaryText,
                    summaryForModel = out.toString(),
                    targetPathOrScope = snap.activeProject?.rootDir?.absolutePath ?: ""
                )
            }.getOrElse { e -> appFail(context, "Status check failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_preflight_check",
            displayName = "Pre-Build Sanity Check",
            description = "Fast static check (<50ms) verifying all @drawable/@string/@color/@layout/@style/@mipmap and R.* references exist, all concrete Activity classes are registered in AndroidManifest.xml, all XML files parse cleanly with zero syntax errors, and all Java package declarations & subpackage R imports align with the project packageName.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "project_name" to appStr("Optional project name (defaults to active project).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val (summary, report) = projectManager.runPreflightCheck(
                    sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION },
                    explicitProjectName = args.optString("project_name").takeIf { it.isNotBlank() }
                )
                val out = report.toJson(summary.projectName)
                val userMsg = if (report.passed) {
                    "Pre-build check passed (${report.stats.xmlFilesScanned} XML, ${report.stats.javaFilesScanned} Java in ${report.stats.durationMs}ms; ${report.warningCount} warning(s))"
                } else {
                    "Pre-build check found ${report.errorCount} error(s), ${report.warningCount} warning(s)"
                }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = report.passed,
                    structuredJson = out,
                    summaryForUser = userMsg,
                    summaryForModel = out.toString(),
                    targetPathOrScope = summary.rootDir.absolutePath,
                    errorMessage = if (report.passed) null else userMsg
                )
            }.getOrElse { e -> appFail(context, "Preflight check failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_mark_ready_for_build",
            displayName = "Confirm App Ready For Build",
            description = "Runs the automatic Pre-Build Sanity Check and, if zero blocking errors exist, marks the active Android project as complete and ready for APK compilation (unlocks the user's Build APK button). If XML syntax errors, missing resources, unregistered Activities, or Java package mismatches are found, ready=true is rejected with exact diagnostics to fix first.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "ready" to appBool("True when the project is complete and ready to build; false while editing/incomplete (default true)."),
                    "summary" to appStr("Optional brief summary of what is complete/ready."),
                    "project_name" to appStr("Optional project name (defaults to active project).")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
                val explicitProject = args.optString("project_name").takeIf { it.isNotBlank() }
                val ready = args.optBoolean("ready", true)
                val note = args.optString("summary").takeIf { it.isNotBlank() }

                if (ready) {
                    val (projSummary, preflight) = projectManager.runPreflightCheck(
                        sessionKey = sessionKey,
                        explicitProjectName = explicitProject
                    )
                    if (!preflight.passed) {
                        projectManager.setReadyForBuild(
                            sessionKey = sessionKey,
                            explicitProjectName = explicitProject,
                            ready = false,
                            summaryNote = null
                        )
                        val out = JSONObject()
                            .put("project_name", projSummary.projectName)
                            .put("ready_for_build", false)
                            .put("is_ready_for_build", false)
                            .put("preflight_passed", false)
                            .put("preflight_report", preflight.toJson(projSummary.projectName))
                            .put("instruction", "Cannot mark ready_for_build=true while preflight errors exist. Fix each error in 'preflight_report.issues' and call app_mark_ready_for_build again.")
                        val errMsg = "Blocked ready_for_build: ${preflight.errorCount} preflight error(s) found."
                        return@runCatching ToolExecutionOutput(
                            callId = context.executionId,
                            executionId = context.executionId,
                            success = false,
                            structuredJson = out,
                            summaryForUser = errMsg,
                            summaryForModel = out.toString(),
                            targetPathOrScope = projSummary.rootDir.absolutePath,
                            errorMessage = errMsg
                        )
                    }
                    val updated = projectManager.setReadyForBuild(
                        sessionKey = sessionKey,
                        explicitProjectName = explicitProject,
                        ready = true,
                        summaryNote = note
                    )
                    val out = JSONObject()
                        .put("project_name", updated.projectName)
                        .put("ready_for_build", updated.config.readyForBuild)
                        .put("is_ready_for_build", updated.isReadyForBuild)
                        .put("summary", updated.config.readyForBuildNote ?: "")
                        .put("preflight_passed", true)
                        .put("preflight_report", preflight.toJson(updated.projectName))
                    return@runCatching ToolExecutionOutput(
                        callId = context.executionId,
                        executionId = context.executionId,
                        success = true,
                        structuredJson = out,
                        summaryForUser = "Pre-build check passed & marked '${updated.projectName}' ready for build",
                        summaryForModel = out.toString(),
                        targetPathOrScope = updated.rootDir.absolutePath
                    )
                }

                val updated = projectManager.setReadyForBuild(
                    sessionKey = sessionKey,
                    explicitProjectName = explicitProject,
                    ready = false,
                    summaryNote = note
                )
                val out = JSONObject()
                    .put("project_name", updated.projectName)
                    .put("ready_for_build", updated.config.readyForBuild)
                    .put("is_ready_for_build", updated.isReadyForBuild)
                    .put("summary", updated.config.readyForBuildNote ?: "")
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Locked '${updated.projectName}' build readiness while editing",
                    summaryForModel = out.toString(),
                    targetPathOrScope = updated.rootDir.absolutePath
                )
            }.getOrElse { e -> appFail(context, "Ready state update failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_get_ui_design_guide",
            displayName = "Consult Local UI Design Guide",
            description = "Optional English local UI/UX design repository for any Android Java+XML app: palettes, typography, ripples & cards, complete animation recipes (spring press, staggered entrance, count-up, circular reveal, pulse, shake, 3D flip, XML transitions), custom Canvas charts/gauges, loading skeletons & empty states, grouped forms & sliders, adaptive phone/tablet grids, iconography badges, RTL/accessibility, and domain blueprints.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = appSchema(
                mapOf(
                    "topic_id" to appStr("Optional topic id or category (e.g., 'motion_and_microinteractions', 'custom_canvas_charts_and_gauges', 'states_skeletons_and_empty_views', 'forms_pickers_sliders_and_toggles', 'adaptive_grids_tablets_and_scrolling', 'iconography_badges_and_visual_assets', 'color_systems_and_themes', 'buttons_ripples_and_inputs', 'domain_ui_blueprints', 'rtl_and_accessibility')."),
                    "query" to appStr("Optional keyword search (e.g., 'animation', 'pulse', 'shake', 'chart', 'gauge', 'skeleton', 'stepper', 'tablet', 'ripple', 'bottom sheet')."),
                    "app_type" to appStr("Optional app domain hint (e.g., 'calculator', 'notes', 'habit tracker', 'finance', 'media player', 'quiz')."),
                    "include_snippets" to appBool("Include copy-ready XML/Java code snippets (default true)."),
                    "limit" to appInt("Max topics to return (1..15, default 4).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            return runCatching {
                val res = projectManager.getUiDesignGuide(
                    topicId = args.optString("topic_id").takeIf { it.isNotBlank() },
                    query = args.optString("query").takeIf { it.isNotBlank() },
                    appType = args.optString("app_type").takeIf { it.isNotBlank() },
                    includeSnippets = args.optBoolean("include_snippets", true),
                    limit = args.optInt("limit", 4).coerceIn(1, 15)
                )
                val indexArr = JSONArray().apply {
                    res.topicIndex.forEach { (id, summary) ->
                        put(JSONObject().put("id", id).put("summary", summary))
                    }
                }
                val topicsArr = JSONArray().apply {
                    res.topics.forEach { t ->
                        val snippetsArr = JSONArray().apply {
                            t.snippets.forEach { s ->
                                put(
                                    JSONObject()
                                        .put("title", s.title)
                                        .put("language", s.language)
                                        .put("code", s.code)
                                )
                            }
                        }
                        put(
                            JSONObject()
                                .put("id", t.id)
                                .put("title", t.title)
                                .put("category", t.category)
                                .put("summary", t.summary)
                                .put("principles", JSONArray(t.principles))
                                .put("snippets", snippetsArr)
                        )
                    }
                }
                val out = JSONObject()
                    .put("total_topics_count", res.totalTopicsCount)
                    .put("matched_count", res.matchedCount)
                    .put("available_topics", indexArr)
                    .put("topics", topicsArr)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Loaded ${res.matchedCount} UI design guide topic(s)",
                    summaryForModel = out.toString()
                )
            }.getOrElse { e -> appFail(context, "UI design guide lookup failed: ${e.message}", e.message ?: "Error") }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_generate_app_icon",
            displayName = "Generate App Icon (AI Image)",
            description = "Generates a bespoke Android launcher icon (or custom in-app drawable PNG) for the active App Agent project using the configured Image Generation Service in Settings -> App Agent Studio (or Pollinations.ai free fallback). Automatically writes API 26+ adaptive icon XML/foreground/background and legacy mdpi..xxxhdpi ic_launcher + ic_launcher_round PNGs.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.AI_MODEL,
            inputSchema = appSchema(
                mapOf(
                    "prompt" to appStr("Detailed visual description of the app icon or artwork to generate (subject, colors, style, motif)."),
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "target_mode" to appStr("Output target: 'launcher' (default — writes adaptive + legacy mipmap ic_launcher & ic_launcher_round) or 'drawable' (writes res/drawable-nodpi/<drawable_name>.png)."),
                    "drawable_name" to appStr("Optional lowercase resource name when target_mode='drawable' (e.g. 'img_hero_banner')."),
                    "background_hex" to appStr("Optional adaptive icon background color '#RRGGBB' (sampled automatically from artwork corners if omitted)."),
                    "service_id" to appStr("Optional override for image service ID/name or 'pollinations_free'. Defaults to App Agent Studio settings."),
                    "model_id" to appStr("Optional override for image model ID. Defaults to App Agent Studio settings."),
                    "include_style_hint" to appBool("Whether to append the user's configured default icon style prompt from App Agent Studio settings (default true).")
                ),
                required = listOf("prompt")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            networkRequirement = true,
            offlineCapable = false,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED,
            timeoutMs = 95_000L
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput = withContext(Dispatchers.IO) {
            val prompt = args.optString("prompt", "").trim()
            if (prompt.isEmpty()) {
                return@withContext appFail(context, "Icon prompt cannot be empty.", "prompt cannot be empty")
            }

            val settings = runCatching { settingsRepo?.settingsFlow?.firstOrNull() }.getOrNull() ?: AgentSettingsState()
            if (!settings.appAgentIconGenEnabled) {
                return@withContext appFail(
                    context,
                    "AI app icon generation is disabled in App Agent Studio settings.",
                    "app_generate_app_icon is disabled by user preference in Settings -> App Agent Studio."
                )
            }

            val sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
            val explicitProject = args.optString("project_name").takeIf { it.isNotBlank() }
            val targetMode = args.optString("target_mode", "launcher").trim().ifBlank { "launcher" }
            val drawableName = args.optString("drawable_name").takeIf { it.isNotBlank() }
            val backgroundHex = args.optString("background_hex").takeIf { it.isNotBlank() }
            val includeStyleHint = args.optBoolean("include_style_hint", true)

            val serviceIdArg = args.optString("service_id", "").trim().takeIf { it.isNotBlank() }
                ?: settings.appAgentIconGenServiceId.trim().takeIf { it.isNotBlank() }
            val modelIdArg = args.optString("model_id", "").trim().takeIf { it.isNotBlank() }
                ?: settings.appAgentIconGenModelId.trim().takeIf { it.isNotBlank() }

            val configuredStyleHint = if (includeStyleHint) settings.appAgentIconGenStyleHint.trim() else ""
            val composedPrompt = buildString {
                append(prompt)
                if (configuredStyleHint.isNotBlank()) {
                    append(", ")
                    append(configuredStyleHint)
                }
                if (!targetMode.equals("drawable", ignoreCase = true)) {
                    append(", centered minimalist Android app launcher icon emblem, clean silhouette, high contrast, no words or watermarks, crisp vector graphic composition, uniform edge background")
                }
            }

            try {
                // Ensure active project exists before hitting remote image service
                projectManager.getActiveConfig(sessionKey = sessionKey, explicitProjectName = explicitProject)

                val payload: GeneratedImagePayload = withTimeout(90_000L) {
                    if (imageGenRepository != null) {
                        imageGenRepository.generateImage(
                            prompt = composedPrompt,
                            serviceId = serviceIdArg,
                            modelId = modelIdArg,
                            width = 1024,
                            height = 1024
                        ).getOrThrow()
                    } else {
                        val repo = providerRepository
                            ?: throw IllegalStateException("Image generation service is unavailable.")
                        val (bytes, usedModel) = repo.generateGeminiImage(composedPrompt).getOrThrow()
                        GeneratedImagePayload(
                            bytes = bytes,
                            serviceId = "gemini_legacy",
                            serviceName = "Gemini",
                            modelId = usedModel,
                            isFreeFallback = false
                        )
                    }
                }

                val decoded = BitmapFactory.decodeByteArray(payload.bytes, 0, payload.bytes.size)
                    ?: throw IllegalStateException("Image service did not return a valid PNG/JPEG image.")

                val applied = projectManager.applyGeneratedIconAssets(
                    sessionKey = sessionKey,
                    explicitProjectName = explicitProject,
                    bitmap = decoded,
                    targetMode = targetMode,
                    drawableName = drawableName,
                    backgroundHex = backgroundHex
                )

                val out = JSONObject()
                    .put("project_name", applied.projectName)
                    .put("target_mode", applied.targetMode)
                    .put("xml_reference", applied.xmlReference)
                    .put("java_reference", applied.javaReference)
                    .put("background_hex", applied.backgroundHex)
                    .put("width", applied.iconWidth)
                    .put("height", applied.iconHeight)
                    .put("files_written", JSONArray(applied.filesWritten))
                    .put("service_id", payload.serviceId)
                    .put("service_name", payload.serviceName)
                    .put("model", payload.modelId)
                    .put("is_free_fallback", payload.isFreeFallback)

                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Generated ${applied.targetMode} icon (${payload.serviceName} / ${payload.modelId}) -> ${applied.xmlReference} (${applied.filesWritten.size} file(s))",
                    summaryForModel = out.toString(),
                    targetPathOrScope = applied.filesWritten.firstOrNull().orEmpty(),
                    evidenceJson = out
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appFail(
                    context,
                    "App icon generation failed: ${e.message}",
                    e.message ?: "App icon generation failed"
                )
            }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_generate_image",
            displayName = "Generate In-App Image (AI Artwork)",
            description = "Generates bespoke in-app visual assets (hero banners, backgrounds, illustrations, onboarding graphics, avatars, game sprites, photos) using the configured Image Generation Service (or Pollinations.ai free fallback), without launcher icon styling. Saves directly to res/drawable-nodpi/<drawable_name>.(png|jpg) or assets/<asset_path>.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.AI_MODEL,
            inputSchema = appSchema(
                mapOf(
                    "prompt" to appStr("Detailed description of the in-app image to generate (scene, subject, lighting, art style, composition, colors)."),
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "target_location" to appStr("Where to save: 'drawable' (default -> res/drawable-nodpi/<drawable_name>.(png|jpg)) or 'assets' (-> app/src/main/assets/<asset_path>)."),
                    "drawable_name" to appStr("Lowercase Android drawable resource name when target_location='drawable' (e.g. 'img_hero_banner', 'bg_splash')."),
                    "asset_path" to appStr("Relative path under app/src/main/assets/ when target_location='assets' (e.g. 'images/hero_bg.jpg')."),
                    "aspect_ratio" to appStr("Optional aspect ratio preset: '1:1' (default), '16:9', '9:16', '4:3', '3:4', '3:2', or '2:3'."),
                    "width" to appInt("Optional explicit generation width in pixels (256..2048). Overrides aspect_ratio when paired with height."),
                    "height" to appInt("Optional explicit generation height in pixels (256..2048). Overrides aspect_ratio when paired with width."),
                    "max_side_px" to appInt("Optional max bounding side in pixels when saving (128..2048, default 1536)."),
                    "format" to appStr("Output image encoding: 'png' (default, lossless) or 'jpeg' (smaller APK size for photos/backgrounds)."),
                    "overwrite" to appBool("Whether to replace an existing resource/asset with the same name (default true)."),
                    "service_id" to appStr("Optional override for image service ID/name or 'pollinations_free'. Defaults to App Agent Studio settings."),
                    "model_id" to appStr("Optional override for image model ID. Defaults to App Agent Studio settings.")
                ),
                required = listOf("prompt")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            networkRequirement = true,
            offlineCapable = false,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED,
            timeoutMs = 95_000L
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput = withContext(Dispatchers.IO) {
            val prompt = args.optString("prompt", "").trim()
            if (prompt.isEmpty()) {
                return@withContext appFail(context, "Image prompt cannot be empty.", "prompt cannot be empty")
            }

            val settings = runCatching { settingsRepo?.settingsFlow?.firstOrNull() }.getOrNull() ?: AgentSettingsState()
            if (!settings.appAgentIconGenEnabled) {
                return@withContext appFail(
                    context,
                    "AI image generation is disabled in App Agent Studio settings.",
                    "app_generate_image is disabled because Image Generation in Settings -> App Agent Studio is turned off."
                )
            }

            val sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
            val explicitProject = args.optString("project_name").takeIf { it.isNotBlank() }
            val targetLocation = args.optString("target_location", "drawable").trim().ifBlank { "drawable" }
            val drawableName = args.optString("drawable_name").takeIf { it.isNotBlank() }
            val assetPath = args.optString("asset_path").takeIf { it.isNotBlank() }
            val aspectRatio = args.optString("aspect_ratio").takeIf { it.isNotBlank() }
            val reqWidth = if (args.has("width")) args.optInt("width", 0).takeIf { it > 0 } else null
            val reqHeight = if (args.has("height")) args.optInt("height", 0).takeIf { it > 0 } else null
            val (genW, genH) = resolveInAppImageDimensions(aspectRatio, reqWidth, reqHeight)
            val maxSidePx = args.optInt("max_side_px", 1536).coerceIn(128, 2048)
            val format = args.optString("format", "png").trim().ifBlank { "png" }
            val overwrite = args.optBoolean("overwrite", true)

            val serviceIdArg = args.optString("service_id", "").trim().takeIf { it.isNotBlank() }
                ?: settings.appAgentIconGenServiceId.trim().takeIf { it.isNotBlank() }
            val modelIdArg = args.optString("model_id", "").trim().takeIf { it.isNotBlank() }
                ?: settings.appAgentIconGenModelId.trim().takeIf { it.isNotBlank() }

            try {
                // Ensure active project exists before hitting remote image service
                projectManager.getActiveConfig(sessionKey = sessionKey, explicitProjectName = explicitProject)

                val payload: GeneratedImagePayload = withTimeout(90_000L) {
                    if (imageGenRepository != null) {
                        imageGenRepository.generateImage(
                            prompt = prompt,
                            serviceId = serviceIdArg,
                            modelId = modelIdArg,
                            width = genW,
                            height = genH
                        ).getOrThrow()
                    } else {
                        val repo = providerRepository
                            ?: throw IllegalStateException("Image generation service is unavailable.")
                        val (bytes, usedModel) = repo.generateGeminiImage(prompt).getOrThrow()
                        GeneratedImagePayload(
                            bytes = bytes,
                            serviceId = "gemini_legacy",
                            serviceName = "Gemini",
                            modelId = usedModel,
                            isFreeFallback = false
                        )
                    }
                }

                val decoded = BitmapFactory.decodeByteArray(payload.bytes, 0, payload.bytes.size)
                    ?: throw IllegalStateException("Image service did not return a valid PNG/JPEG image.")

                val saved = projectManager.applyGeneratedInAppImage(
                    sessionKey = sessionKey,
                    explicitProjectName = explicitProject,
                    bitmap = decoded,
                    targetLocation = targetLocation,
                    drawableName = drawableName,
                    assetPath = assetPath,
                    format = format,
                    maxSidePx = maxSidePx,
                    overwrite = overwrite
                )

                val out = JSONObject()
                    .put("project_name", saved.projectName)
                    .put("target_location", saved.targetLocation)
                    .put("resource_name", saved.resourceName)
                    .put("relative_path", saved.relativePath)
                    .put("xml_reference", saved.xmlReference)
                    .put("java_reference", saved.javaReference)
                    .put("format", saved.format)
                    .put("width", saved.width)
                    .put("height", saved.height)
                    .put("file_size_bytes", saved.fileSizeBytes)
                    .put("overwritten", saved.overwritten)
                    .put("service_id", payload.serviceId)
                    .put("service_name", payload.serviceName)
                    .put("model", payload.modelId)
                    .put("is_free_fallback", payload.isFreeFallback)

                val refLabel = saved.xmlReference.ifBlank { saved.javaReference }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Generated ${saved.width}x${saved.height} ${saved.format.uppercase()} image (${payload.serviceName} / ${payload.modelId}) -> $refLabel (${saved.relativePath})",
                    summaryForModel = out.toString(),
                    targetPathOrScope = saved.relativePath,
                    evidenceJson = out
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appFail(
                    context,
                    "In-app image generation failed: ${e.message}",
                    e.message ?: "In-app image generation failed"
                )
            }
        }
    },

    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "app_download_asset",
            displayName = "Download Project Asset (HTTPS)",
            description = "Safely downloads a public HTTPS file (audio .mp3/.ogg/.wav, video .mp4, image .png/.jpg/.webp, font .ttf/.otf, JSON, text, etc.) directly into the active Android project (res/raw/, res/drawable-nodpi/, res/font/, or app/src/main/assets/). Validates URL/DNS SSRF on every redirect hop, rejects HTML error pages, enforces size caps, and avoids AAPT2 duplicate resource names.",
            category = ToolCategory.APP_AGENT,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            inputSchema = appSchema(
                mapOf(
                    "url" to appStr("Public HTTPS URL of the asset file to download."),
                    "project_name" to appStr("Optional project name (defaults to active project)."),
                    "target_location" to appStr("Destination in project: 'raw' (default -> res/raw/<resource_name>.<ext>), 'assets' (-> app/src/main/assets/<asset_path>), 'drawable' (-> res/drawable-nodpi/<resource_name>.<ext>), or 'font' (-> res/font/<resource_name>.<ttf|otf>)."),
                    "resource_name" to appStr("Lowercase Android resource name (e.g. 'rain_sound', 'bg_forest', 'vazir_regular') used for res/raw, res/drawable, or res/font (or fallback filename in assets)."),
                    "asset_path" to appStr("Relative path under app/src/main/assets/ when target_location='assets' (e.g. 'audio/theme.mp3', 'data/levels.json')."),
                    "overwrite" to appBool("Whether to overwrite an existing resource/asset with the same name (default true)."),
                    "max_size_mb" to appInt("Optional download size limit in MB (1..25, default 20).")
                ),
                required = listOf("url")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            networkRequirement = true,
            offlineCapable = false,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED,
            timeoutMs = 75_000L
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput = withContext(Dispatchers.IO) {
            val rawUrl = args.optString("url", "").trim()
            if (rawUrl.isEmpty()) {
                return@withContext appFail(context, "Asset URL cannot be empty.", "url cannot be empty")
            }

            val sessionKey = context.conversationId.ifBlank { AppAgentProjectManager.DEFAULT_SESSION }
            val explicitProject = args.optString("project_name").takeIf { it.isNotBlank() }
            val targetLocation = args.optString("target_location", "raw").trim().lowercase().ifBlank { "raw" }
            if (targetLocation !in setOf("raw", "drawable", "font", "assets", "asset")) {
                return@withContext appFail(
                    context,
                    "Unsupported target_location '$targetLocation'.",
                    "Unsupported target_location '$targetLocation'. Use 'raw', 'assets', 'drawable', or 'font'."
                )
            }
            val normalizedLocation = if (targetLocation == "asset") "assets" else targetLocation
            val resourceName = args.optString("resource_name").takeIf { it.isNotBlank() }
            val assetPath = args.optString("asset_path").takeIf { it.isNotBlank() }
            val overwrite = args.optBoolean("overwrite", true)
            val maxSizeMb = args.optInt("max_size_mb", 20).coerceIn(1, 25)
            val maxBytes = maxSizeMb.toLong() * 1024L * 1024L

            try {
                // Verify active project exists before making outbound requests
                projectManager.getActiveConfig(sessionKey = sessionKey, explicitProjectName = explicitProject)

                val downloaded = withTimeout(70_000L) {
                    downloadPublicAppAssetSafely(
                        rawUrl = rawUrl,
                        maxBytes = maxBytes
                    )
                }

                val allowHtmlInAssets = normalizedLocation == "assets" &&
                    assetPath?.lowercase(Locale.US)?.let { it.endsWith(".html") || it.endsWith(".htm") } == true
                val lowerMime = downloaded.mimeType.lowercase(Locale.US)
                if (!allowHtmlInAssets && (lowerMime == "text/html" || lowerMime == "application/xhtml+xml")) {
                    return@withContext appFail(
                        context,
                        "URL returned an HTML webpage instead of a downloadable asset.",
                        "URL returned Content-Type '${downloaded.mimeType}' instead of an asset file. Provide a direct asset download URL (e.g., raw file/CDN URL)."
                    )
                }

                val resolvedExt = resolveDownloadedAssetExtension(
                    normalizedLocation = normalizedLocation,
                    assetPath = assetPath,
                    contentDispositionFilename = downloaded.dispositionFilename,
                    finalUrl = downloaded.finalUrl,
                    mimeType = lowerMime,
                    bytes = downloaded.bytes
                )

                // Guard against disguised HTML error bodies when server mislabeled Content-Type
                if (!allowHtmlInAssets && looksLikeHtmlDocument(downloaded.bytes)) {
                    return@withContext appFail(
                        context,
                        "Downloaded content appears to be an HTML page, not an asset file.",
                        "Downloaded payload starts with HTML markup instead of '$resolvedExt' binary/data."
                    )
                }

                // Content integrity check for raster drawables & fonts
                var imgW = 0
                var imgH = 0
                if (normalizedLocation == "drawable" && resolvedExt != "xml") {
                    val bmp = BitmapFactory.decodeByteArray(downloaded.bytes, 0, downloaded.bytes.size)
                        ?: return@withContext appFail(
                            context,
                            "Downloaded drawable is not a valid Android raster image.",
                            "Downloaded file (.$resolvedExt, mime='${downloaded.mimeType}') could not be decoded as a valid PNG/JPEG/WebP image."
                        )
                    imgW = bmp.width
                    imgH = bmp.height
                } else if (normalizedLocation == "font" && resolvedExt != "xml" && !hasValidFontHeader(downloaded.bytes)) {
                    return@withContext appFail(
                        context,
                        "Downloaded file is not a valid TTF/OTF font.",
                        "Downloaded payload does not have a valid TTF/OTF/TTC font header."
                    )
                }

                val saved = projectManager.saveDownloadedAssetFile(
                    sessionKey = sessionKey,
                    explicitProjectName = explicitProject,
                    bytes = downloaded.bytes,
                    targetLocation = normalizedLocation,
                    resourceName = resourceName,
                    assetPath = assetPath,
                    fileExtension = resolvedExt,
                    overwrite = overwrite
                )

                val sha256 = MessageDigest.getInstance("SHA-256")
                    .digest(downloaded.bytes)
                    .joinToString("") { "%02x".format(it) }

                val out = JSONObject()
                    .put("project_name", saved.projectName)
                    .put("target_location", saved.targetLocation)
                    .put("resource_name", saved.resourceName)
                    .put("relative_path", saved.relativePath)
                    .put("xml_reference", saved.xmlReference)
                    .put("java_reference", saved.javaReference)
                    .put("extension", resolvedExt)
                    .put("mime_type", downloaded.mimeType)
                    .put("file_size_bytes", saved.fileSizeBytes)
                    .put("sha256", sha256)
                    .put("overwritten", saved.overwritten)
                    .put("final_url", downloaded.finalUrl)
                if (imgW > 0 && imgH > 0) {
                    out.put("width", imgW).put("height", imgH)
                }

                val refLabel = saved.xmlReference.ifBlank { saved.javaReference }
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Downloaded .$resolvedExt (${saved.fileSizeBytes / 1024} KB) -> $refLabel (${saved.relativePath})",
                    summaryForModel = out.toString(),
                    targetPathOrScope = saved.relativePath,
                    evidenceJson = out
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appFail(
                    context,
                    "Asset download failed: ${e.message}",
                    e.message ?: "Asset download failed"
                )
            }
        }
    }
)

private fun resolveInAppImageDimensions(
    aspectRatio: String?,
    widthArg: Int?,
    heightArg: Int?
): Pair<Int, Int> {
    if (widthArg != null && heightArg != null) {
        return widthArg.coerceIn(256, 2048) to heightArg.coerceIn(256, 2048)
    }
    return when (aspectRatio?.trim()) {
        "16:9" -> 1344 to 768
        "9:16" -> 768 to 1344
        "4:3" -> 1152 to 864
        "3:4" -> 864 to 1152
        "3:2" -> 1248 to 832
        "2:3" -> 832 to 1248
        else -> 1024 to 1024
    }
}

private data class DownloadedAssetHttpPayload(
    val bytes: ByteArray,
    val finalUrl: String,
    val mimeType: String,
    val dispositionFilename: String?
)

private suspend fun downloadPublicAppAssetSafely(
    rawUrl: String,
    maxBytes: Long,
    maxRedirects: Int = 5
): DownloadedAssetHttpPayload = withContext(Dispatchers.IO) {
    val safeDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val check = SecurityGuards.validatePublicResolvedIps(hostname)
            if (check is SecurityGuards.UrlValidationResult.Invalid) {
                throw SecurityException(check.reason)
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }
    val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(safeDns)
        .build()

    var currentUrl = rawUrl.trim()
    for (hop in 0..maxRedirects) {
        coroutineContext.ensureActive()
        val safeUrl = when (val urlCheck = SecurityGuards.validateWebUrl(currentUrl)) {
            is SecurityGuards.UrlValidationResult.Valid -> urlCheck.normalizedUrl
            is SecurityGuards.UrlValidationResult.Invalid -> throw SecurityException(urlCheck.reason)
        }
        val parsedUri = runCatching { URI(safeUrl) }.getOrElse {
            throw IllegalArgumentException("Malformed URL: $currentUrl")
        }
        val host = parsedUri.host?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("URL missing host: $currentUrl")
        val dnsCheck = SecurityGuards.validatePublicResolvedIps(host)
        if (dnsCheck is SecurityGuards.UrlValidationResult.Invalid) {
            throw SecurityException(dnsCheck.reason)
        }

        val req = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "Mozilla/5.0 (Android; AppAgent-AssetDownloader)")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val code = resp.code
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = resp.header("Location")?.trim().orEmpty()
                if (loc.isBlank()) {
                    throw IllegalStateException("Redirect HTTP $code missing Location header.")
                }
                if (hop >= maxRedirects) {
                    throw IllegalStateException("Too many HTTP redirects (>$maxRedirects).")
                }
                currentUrl = parsedUri.resolve(loc).toString()
                return@use
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP $code downloading asset from ${parsedUri.host}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty HTTP response body.")
            val contentLen = body.contentLength()
            if (contentLen > maxBytes) {
                throw IllegalStateException("File size (${contentLen / (1024 * 1024)} MB) exceeds max_size_mb (${maxBytes / (1024 * 1024)} MB).")
            }
            val mime = resp.header("Content-Type")
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.US)
                .orEmpty()
            val dispositionFilename = parseContentDispositionFilename(resp.header("Content-Disposition"))

            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var totalRead = 0L
            body.byteStream().use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf)
                    if (n == -1) break
                    totalRead += n
                    if (totalRead > maxBytes) {
                        throw IllegalStateException("Downloaded stream exceeded limit of ${maxBytes / (1024 * 1024)} MB.")
                    }
                    out.write(buf, 0, n)
                }
            }
            return@withContext DownloadedAssetHttpPayload(
                bytes = out.toByteArray(),
                finalUrl = safeUrl,
                mimeType = mime,
                dispositionFilename = dispositionFilename
            )
        }
    }
    throw IllegalStateException("Too many HTTP redirects.")
}

private fun parseContentDispositionFilename(header: String?): String? {
    if (header.isNullOrBlank()) return null
    val starMatch = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')?([^;]+)""", RegexOption.IGNORE_CASE)
        .find(header)
        ?.groupValues?.getOrNull(1)
        ?.trim()
        ?.trim('"')
    if (!starMatch.isNullOrBlank()) return starMatch
    return Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
        .find(header)
        ?.groupValues?.getOrNull(1)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
}

private fun resolveDownloadedAssetExtension(
    normalizedLocation: String,
    assetPath: String?,
    contentDispositionFilename: String?,
    finalUrl: String,
    mimeType: String,
    bytes: ByteArray
): String {
    fun extractExt(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val noQuery = path.substringBefore('?').substringBefore('#')
        val name = noQuery.substringAfterLast('/')
        if (!name.contains('.')) return null
        val ext = name.substringAfterLast('.').lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        return ext.takeIf { it.length in 2..5 }
    }

    val candidates = buildList {
        if (normalizedLocation == "assets") extractExt(assetPath)?.let { add(it) }
        extractExt(contentDispositionFilename)?.let { add(it) }
        extractExt(finalUrl)?.let { add(it) }
        mimeTypeToAssetExt(mimeType)?.let { add(it) }
        sniffAssetExtFromBytes(bytes)?.let { add(it) }
    }

    val picked = candidates.firstOrNull { it.isNotBlank() } ?: when (normalizedLocation) {
        "drawable" -> "png"
        "font" -> "ttf"
        "raw" -> "bin"
        else -> "bin"
    }
    return picked
}

private fun mimeTypeToAssetExt(mime: String): String? = when (mime.lowercase(Locale.US)) {
    "audio/mpeg", "audio/mp3" -> "mp3"
    "audio/ogg", "application/ogg" -> "ogg"
    "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
    "audio/aac" -> "aac"
    "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
    "audio/flac", "audio/x-flac" -> "flac"
    "video/mp4" -> "mp4"
    "video/webm" -> "webm"
    "image/png" -> "png"
    "image/jpeg", "image/jpg" -> "jpg"
    "image/webp" -> "webp"
    "image/gif" -> "gif"
    "font/ttf", "application/x-font-ttf", "application/font-sfnt" -> "ttf"
    "font/otf", "application/x-font-opentype" -> "otf"
    "font/collection" -> "ttc"
    "application/json", "text/json" -> "json"
    "text/plain" -> "txt"
    "text/csv", "application/csv" -> "csv"
    "application/xml", "text/xml" -> "xml"
    "application/pdf" -> "pdf"
    "application/zip", "application/x-zip-compressed" -> "zip"
    else -> null
}

private fun sniffAssetExtFromBytes(bytes: ByteArray): String? {
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
    ) return "png"
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    ) return "jpg"
    if (bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
    ) {
        val subtype = String(bytes, 8, 4, Charsets.US_ASCII)
        if (subtype == "WEBP") return "webp"
        if (subtype == "WAVE") return "wav"
    }
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "GIF8") return "gif"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "OggS") return "ogg"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "fLaC") return "flac"
    if (bytes.size >= 3 && String(bytes, 0, 3, Charsets.US_ASCII) == "ID3") return "mp3"
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0) return "mp3"
    if (bytes.size >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") return "mp4"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF") return "pdf"
    if (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
        bytes[2] == 3.toByte() && bytes[3] == 4.toByte()
    ) return "zip"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "OTTO") return "otf"
    if (bytes.size >= 4 && bytes[0] == 0.toByte() && bytes[1] == 1.toByte() &&
        bytes[2] == 0.toByte() && bytes[3] == 0.toByte()
    ) return "ttf"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "ttcf") return "ttc"
    return null
}

private fun looksLikeHtmlDocument(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.UTF_8)
        .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        .lowercase(Locale.US)
    return head.startsWith("<!doctype html") || head.startsWith("<html")
}

private fun hasValidFontHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    val tag = String(bytes, 0, 4, Charsets.US_ASCII)
    val isTtf = bytes[0] == 0.toByte() && bytes[1] == 1.toByte() && bytes[2] == 0.toByte() && bytes[3] == 0.toByte()
    return isTtf || tag == "OTTO" || tag == "true" || tag == "ttcf"
}
