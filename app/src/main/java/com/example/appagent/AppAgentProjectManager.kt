package com.example.appagent

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF

import com.example.appagent.dependency.GraphCacheStore
import com.example.appagent.dependency.PackageRenamer
import com.example.appagent.dependency.Repository
import com.example.appagent.dependency.RepositoryManager
import com.example.appagent.dependency.StringsXmlEditor
import com.example.appagent.dependency.XmlDomHelper
import com.example.appagent.design.UiDesignGuideRepository
import com.example.appagent.design.UiDesignGuideResult
import com.example.appagent.icons.AddedIconResult
import com.example.appagent.icons.LocalIconBrowsePage
import com.example.appagent.icons.LocalIconRepository
import com.example.file.CodingProjectRepository
import com.example.appagent.logger.AppAgentLogger
import com.example.appagent.model.AppProjectConfig
import com.example.appagent.model.AppProjectSummary
import com.example.appagent.model.BuildCancellationToken
import com.example.appagent.model.BuildError
import com.example.appagent.model.BuildPhase
import com.example.appagent.model.BuildResult
import com.example.appagent.model.BuildStep
import com.example.appagent.model.BuildVariant
import com.example.appagent.model.DependencySpec
import com.example.appagent.model.JavaVersion
import com.example.appagent.model.LogEntry
import com.example.appagent.model.ProblemItem
import com.example.appagent.model.ProjectTemplate
import com.example.appagent.model.StepStatus
import com.example.appagent.toolchain.ApkInstallerV2
import com.example.appagent.toolchain.InstallOutcome
import com.example.appagent.toolchain.TemplateManager
import com.example.tool.impl.AgentTerminalEngine
import com.example.security.SecurityGuards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class GeneratedIconApplyResult(
    val projectName: String,
    val targetMode: String,
    val backgroundHex: String,
    val filesWritten: List<String>,
    val xmlReference: String,
    val javaReference: String,
    val iconWidth: Int,
    val iconHeight: Int
)

data class GeneratedInAppImageResult(
    val projectName: String,
    val targetLocation: String,
    val resourceName: String,
    val relativePath: String,
    val xmlReference: String,
    val javaReference: String,
    val format: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val overwritten: Boolean
)

data class DownloadedAssetResult(
    val projectName: String,
    val targetLocation: String,
    val resourceName: String,
    val relativePath: String,
    val xmlReference: String,
    val javaReference: String,
    val fileSizeBytes: Long,
    val overwritten: Boolean
)

data class RepoManageResult(
    val summary: AppProjectSummary,
    val message: String,
    val changed: Boolean,
    val affectedRepo: Repository? = null
)

data class AppProjectStatusSnapshot(
    val hasActiveProject: Boolean,
    val activeProject: AppProjectSummary?,
    val allProjects: List<AppProjectSummary>,
    val buildState: BuildForegroundState,
    val javaFiles: List<String> = emptyList(),
    val layoutFiles: List<String> = emptyList(),
    val drawableFiles: List<String> = emptyList(),
    val valuesFiles: List<String> = emptyList(),
    val rawFiles: List<String> = emptyList(),
    val assetFiles: List<String> = emptyList(),
    val totalProjectFilesCount: Int = 0,
    val hasManifest: Boolean = false,
    val hasMainActivity: Boolean = false,
    val hasLastBuildLog: Boolean = false,
    val lastBuildLogTail: List<String> = emptyList()
)

class AppAgentProjectManager(
    private val appContext: Context,
    private val codingProjectRepo: CodingProjectRepository,
    private val terminalEngine: AgentTerminalEngine
) {
    private val mutex = Mutex()
    private val buildMutex = Mutex()
    private val buildScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val templateManager = TemplateManager(appContext)
    private val apkInstaller = ApkInstallerV2(appContext)
    private val iconRepository = LocalIconRepository(appContext.assets)
    private val uiDesignGuideRepository = UiDesignGuideRepository(appContext.assets)

    private val activeProjectsBySession = mutableMapOf<String, String>()
    private val buildLock = Any()
    @Volatile
    private var currentBuildJob: Job? = null
    @Volatile
    private var currentBuildToken: BuildCancellationToken? = null
    @Volatile
    private var currentBuildProjectDir: File? = null

    private val _activeProjectSummary = MutableStateFlow<AppProjectSummary?>(null)
    val activeProjectSummary: StateFlow<AppProjectSummary?> = _activeProjectSummary.asStateFlow()

    private val _buildState = MutableStateFlow(BuildForegroundState())
    val buildState: StateFlow<BuildForegroundState> = _buildState.asStateFlow()

    suspend fun listAppProjects(): List<AppProjectSummary> = withContext(Dispatchers.IO) {
        val root = codingProjectRepo.ensureProjectsRoot()
        root.listFiles()
            ?.filter { it.isDirectory && File(it, ".ide/project.json").exists() }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { dir -> runCatching { loadSummary(dir) }.getOrNull() }
            .orEmpty()
    }

    suspend fun createOrOpenProject(
        projectName: String,
        packageName: String? = null,
        appName: String? = null,
        defaultMinSdk: Int = 24,
        defaultTargetSdk: Int = 34,
        defaultJavaVersion: JavaVersion = JavaVersion.JAVA_17,
        defaultVariant: BuildVariant = BuildVariant.DEBUG,
        sessionKey: String = DEFAULT_SESSION
    ): Pair<AppProjectSummary, Boolean> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cleanName = codingProjectRepo.sanitizeProjectName(projectName)
            val (_, isNew) = codingProjectRepo.createOrOpenProject(cleanName, createIfMissing = true, sessionKey = sessionKey)
            val projectDir = File(codingProjectRepo.ensureProjectsRoot(), cleanName)
            val ideDir = File(projectDir, ".ide").apply { mkdirs() }
            val cfgFile = File(ideDir, "project.json")

            val effectiveAppName = appName?.trim()?.takeIf { it.isNotEmpty() } ?: cleanName
            val effectivePkg = sanitizePackageName(packageName, cleanName)

            if (!cfgFile.exists()) {
                // Copy java_empty template if project has no AndroidManifest yet
                val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
                if (!manifest.exists()) {
                    val copied = runCatching {
                        templateManager.copyTemplate(
                            ProjectTemplate.JAVA_EMPTY.assetFolder,
                            projectDir,
                            mapOf(
                                "PKG_NAME" to effectivePkg,
                                "PACKAGE_NAME" to effectivePkg,
                                "APP_NAME" to effectiveAppName,
                                "MIN_SDK" to defaultMinSdk.toString(),
                                "TARGET_SDK" to defaultTargetSdk.toString()
                            )
                        )
                        true
                    }.getOrDefault(false)

                    if (!copied || !manifest.exists()) {
                        scaffoldFallbackAndroidProject(projectDir, effectivePkg, effectiveAppName, defaultMinSdk, defaultTargetSdk)
                    } else {
                        normalizeTemplatePackageAndStrings(projectDir, effectivePkg, effectiveAppName)
                    }
                }
                val config = AppProjectConfig(
                    name = cleanName,
                    packageName = effectivePkg,
                    appName = effectiveAppName,
                    minSdk = defaultMinSdk,
                    targetSdk = defaultTargetSdk,
                    compileSdk = defaultTargetSdk.coerceIn(33, 36),
                    javaVersion = defaultJavaVersion,
                    variant = defaultVariant
                )
                saveConfigFile(cfgFile, config)
            } else {
                // Ensure coding repo and terminal follow active project
                codingProjectRepo.setActiveProject(sessionKey, cleanName)
            }

            syncSessionWorkspace(sessionKey, cleanName, projectDir)
            val summary = loadSummary(projectDir)
            _activeProjectSummary.value = summary
            summary to isNew
        }
    }

    fun getActiveProjectName(sessionKey: String = DEFAULT_SESSION): String? {
        return activeProjectsBySession[sessionKey.ifBlank { DEFAULT_SESSION }]
            ?: codingProjectRepo.getActiveProject(sessionKey)
            ?: _activeProjectSummary.value?.projectName
    }

    suspend fun getActiveConfig(sessionKey: String = DEFAULT_SESSION, explicitProjectName: String? = null): AppProjectSummary {
        val name = explicitProjectName?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { codingProjectRepo.sanitizeProjectName(it) }
            ?: getActiveProjectName(sessionKey)
            ?: throw IllegalStateException("No active App Agent project. Call `app_project_create_or_open` first.")
        val projectDir = File(codingProjectRepo.ensureProjectsRoot(), name)
        if (!projectDir.exists() || !File(projectDir, ".ide/project.json").exists()) {
            throw IllegalStateException("App Agent project '$name' not found. Call `app_project_create_or_open` first.")
        }
        return loadSummary(projectDir).also { _activeProjectSummary.value = it }
    }

    suspend fun syncDefaultProjectToSession(sessionKey: String) = mutex.withLock {
        val cleanSession = sessionKey.trim()
        if (cleanSession.isEmpty() || cleanSession == DEFAULT_SESSION) return@withLock
        if (!activeProjectsBySession[cleanSession].isNullOrBlank()) return@withLock
        val candidate = activeProjectsBySession[DEFAULT_SESSION]
            ?: codingProjectRepo.getActiveProject(DEFAULT_SESSION)
            ?: _activeProjectSummary.value?.projectName
            ?: return@withLock
        withContext(Dispatchers.IO) {
            val projectDir = File(codingProjectRepo.ensureProjectsRoot(), candidate)
            if (projectDir.exists() && File(projectDir, ".ide/project.json").exists()) {
                syncSessionWorkspace(cleanSession, candidate, projectDir)
                _activeProjectSummary.value = loadSummary(projectDir)
            }
        }
    }

    suspend fun updateConfig(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        packageName: String? = null,
        appName: String? = null,
        minSdk: Int? = null,
        targetSdk: Int? = null,
        javaVersion: JavaVersion? = null,
        variant: BuildVariant? = null,
        versionCode: Int? = null,
        versionName: String? = null,
        viewBindingEnabled: Boolean? = null,
        useLegacyPackaging: Boolean? = null,
        minifyEnabled: Boolean? = null
    ): AppProjectSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val oldCfg = summary.config
            val newPkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: oldCfg.packageName
            val newAppName = appName?.trim()?.takeIf { it.isNotEmpty() } ?: oldCfg.appName

            if (newPkg != oldCfg.packageName) {
                PackageRenamer.renamePackageInDirectory(
                    File(summary.rootDir, "app/src/main/java"),
                    oldCfg.packageName,
                    newPkg
                )
                updateManifestPackage(File(summary.rootDir, "app/src/main/AndroidManifest.xml"), newPkg)
            }
            if (newAppName != oldCfg.appName) {
                StringsXmlEditor.updateAppName(File(summary.rootDir, "app/src/main/res/values/strings.xml"), newAppName)
            }

            val effTarget = (targetSdk ?: oldCfg.targetSdk).coerceIn(24, 36)
            val effMin = (minSdk ?: oldCfg.minSdk).coerceIn(21, effTarget)
            val updated = oldCfg.copy(
                packageName = newPkg,
                appName = newAppName,
                minSdk = effMin,
                targetSdk = effTarget,
                compileSdk = effTarget.coerceIn(33, 36),
                javaVersion = javaVersion ?: oldCfg.javaVersion,
                variant = variant ?: oldCfg.variant,
                versionCode = (versionCode ?: oldCfg.versionCode).coerceAtLeast(1),
                versionName = versionName?.takeIf { it.isNotBlank() } ?: oldCfg.versionName,
                viewBindingEnabled = viewBindingEnabled ?: oldCfg.viewBindingEnabled,
                useLegacyPackaging = useLegacyPackaging ?: oldCfg.useLegacyPackaging,
                minifyEnabled = minifyEnabled ?: oldCfg.minifyEnabled,
                updatedAtMs = System.currentTimeMillis()
            )
            saveConfigFile(File(summary.rootDir, ".ide/project.json"), updated)
            loadSummary(summary.rootDir).also { _activeProjectSummary.value = it }
        }
    }

    suspend fun setReadyForBuild(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        ready: Boolean,
        summaryNote: String? = null
    ): AppProjectSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val updated = summary.config.copy(
                readyForBuild = ready,
                readyForBuildNote = summaryNote?.trim()?.takeIf { it.isNotEmpty() }
                    ?: if (!ready) null else summary.config.readyForBuildNote,
                updatedAtMs = System.currentTimeMillis()
            )
            saveConfigFile(File(summary.rootDir, ".ide/project.json"), updated)
            loadSummary(summary.rootDir).also { _activeProjectSummary.value = it }
        }
    }

    suspend fun addDependency(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        groupId: String,
        artifactId: String,
        version: String,
        scope: String = "compile"
    ): AppProjectSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val cleanG = groupId.trim()
            val cleanA = artifactId.trim()
            val cleanV = version.trim()
            val cleanScope = scope.trim().lowercase().ifBlank { "compile" }
            val filtered = summary.config.dependencies.filterNot {
                it.groupId == cleanG && it.artifactId == cleanA
            }
            val updated = summary.config.copy(
                dependencies = filtered + DependencySpec(cleanG, cleanA, cleanV, cleanScope),
                updatedAtMs = System.currentTimeMillis()
            )
            saveConfigFile(File(summary.rootDir, ".ide/project.json"), updated)
            loadSummary(summary.rootDir).also { _activeProjectSummary.value = it }
        }
    }

    suspend fun removeDependency(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        groupId: String,
        artifactId: String
    ): AppProjectSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val updated = summary.config.copy(
                dependencies = summary.config.dependencies.filterNot {
                    it.groupId == groupId.trim() && it.artifactId == artifactId.trim()
                },
                updatedAtMs = System.currentTimeMillis()
            )
            saveConfigFile(File(summary.rootDir, ".ide/project.json"), updated)
            loadSummary(summary.rootDir).also { _activeProjectSummary.value = it }
        }
    }

    suspend fun listDependencies(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null
    ): List<DependencySpec> = getActiveConfig(sessionKey, explicitProjectName).config.dependencies

    suspend fun listRepositories(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null
    ): List<Repository> = getActiveConfig(sessionKey, explicitProjectName).config.repositories

    suspend fun manageRepositories(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        action: String,
        repoId: String? = null,
        name: String? = null,
        url: String? = null,
        priority: Int? = null,
        enabled: Boolean? = null
    ): RepoManageResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val mgr = RepositoryManager.fromRepositories(summary.config.repositories)
            val normalizedAction = action.trim().lowercase()

            fun resolveTargetId(): String {
                val explicitId = repoId?.trim().orEmpty()
                if (explicitId.isNotEmpty()) return explicitId
                val cleanUrl = url?.trim()?.trimEnd('/').orEmpty()
                if (cleanUrl.isNotEmpty()) {
                    mgr.all().firstOrNull { it.normalizedBaseUrl().equals(cleanUrl, ignoreCase = true) }?.let {
                        return it.id
                    }
                }
                throw IllegalArgumentException("repo_id is required for action '$normalizedAction'.")
            }

            var changed = false
            var affected: Repository? = null
            val message: String

            when (normalizedAction) {
                "list" -> {
                    message = "Listed ${mgr.all().size} repository(s) (${mgr.active().size} active)."
                }
                "add" -> {
                    val cleanUrl = url?.trim()?.trimEnd('/')
                        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                        ?: throw IllegalArgumentException("A valid http:// or https:// repository url is required.")
                    val explicitId = repoId?.trim().orEmpty()
                    val created = if (explicitId.isNotEmpty()) {
                        val candidate = Repository(
                            id = explicitId,
                            name = name?.trim()?.takeIf { it.isNotEmpty() } ?: explicitId,
                            baseUrl = cleanUrl,
                            type = Repository.inferType(explicitId, cleanUrl),
                            priority = priority ?: 50,
                            enabled = enabled ?: true
                        )
                        if (!mgr.add(candidate)) {
                            throw IllegalArgumentException("Repository with id '$explicitId' or url '$cleanUrl' already exists.")
                        }
                        candidate
                    } else {
                        val added = mgr.addCustom(
                            name = name?.trim()?.takeIf { it.isNotEmpty() } ?: cleanUrl,
                            url = cleanUrl,
                            priority = priority ?: 50
                        ) ?: throw IllegalArgumentException("Repository '$cleanUrl' could not be added (duplicate URL or invalid scheme).")
                        if (enabled == false) {
                            mgr.setEnabled(added.id, false)
                            mgr.get(added.id) ?: added
                        } else {
                            added
                        }
                    }
                    affected = created
                    changed = true
                    message = "Added repository '${created.name}' (${created.id}: ${created.normalizedBaseUrl()})."
                }
                "update" -> {
                    val id = resolveTargetId()
                    val cleanUrl = url?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
                    if (cleanUrl != null && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                        throw IllegalArgumentException("Repository url must start with http:// or https://.")
                    }
                    val updatedRepo = mgr.update(
                        id = id,
                        name = name,
                        url = cleanUrl,
                        priority = priority,
                        enabled = enabled
                    ) ?: throw IllegalArgumentException("Repository '$id' not found or invalid URL.")
                    affected = updatedRepo
                    changed = true
                    message = "Updated repository '${updatedRepo.name}' (${updatedRepo.id})."
                }
                "remove", "delete" -> {
                    val id = resolveTargetId()
                    val existing = mgr.get(id)
                    if (!mgr.remove(id)) {
                        throw IllegalArgumentException("Repository '$id' not found.")
                    }
                    affected = existing
                    changed = true
                    message = "Removed repository '${existing?.name ?: id}' ($id)."
                }
                "enable" -> {
                    val id = resolveTargetId()
                    if (!mgr.setEnabled(id, true)) {
                        throw IllegalArgumentException("Repository '$id' not found.")
                    }
                    affected = mgr.get(id)
                    changed = true
                    message = "Enabled repository '$id'."
                }
                "disable" -> {
                    val id = resolveTargetId()
                    if (!mgr.setEnabled(id, false)) {
                        throw IllegalArgumentException("Repository '$id' not found.")
                    }
                    affected = mgr.get(id)
                    changed = true
                    message = "Disabled repository '$id'."
                }
                "move_up" -> {
                    val id = resolveTargetId()
                    if (mgr.get(id) == null) throw IllegalArgumentException("Repository '$id' not found.")
                    changed = mgr.moveUp(id)
                    affected = mgr.get(id)
                    message = if (changed) "Moved repository '$id' higher in priority." else "Repository '$id' is already highest priority."
                }
                "move_down" -> {
                    val id = resolveTargetId()
                    if (mgr.get(id) == null) throw IllegalArgumentException("Repository '$id' not found.")
                    changed = mgr.moveDown(id)
                    affected = mgr.get(id)
                    message = if (changed) "Moved repository '$id' lower in priority." else "Repository '$id' is already lowest priority."
                }
                "reset_defaults" -> {
                    mgr.resetToDefaults()
                    changed = true
                    message = "Reset repositories to defaults (Google Maven, Maven Central, JitPack)."
                }
                else -> throw IllegalArgumentException(
                    "Unknown repository action '$action'. Use: list, add, update, remove, enable, disable, move_up, move_down, reset_defaults."
                )
            }

            val latestSummary = if (changed) {
                val updatedCfg = summary.config.copy(
                    repositories = mgr.all(),
                    updatedAtMs = System.currentTimeMillis()
                )
                saveConfigFile(File(summary.rootDir, ".ide/project.json"), updatedCfg)
                GraphCacheStore(File(summary.rootDir, ".ide/graph_cache")).clearAll()
                loadSummary(summary.rootDir).also { _activeProjectSummary.value = it }
            } else {
                summary
            }

            RepoManageResult(
                summary = latestSummary,
                message = message,
                changed = changed,
                affectedRepo = affected
            )
        }
    }

    suspend fun browseLocalIcons(
        query: String = "",
        category: String? = null,
        offset: Int = 0,
        limit: Int = 40
    ): LocalIconBrowsePage = withContext(Dispatchers.IO) {
        iconRepository.browse(query = query, category = category, offset = offset, limit = limit)
    }

    suspend fun getUiDesignGuide(
        topicId: String? = null,
        query: String? = null,
        appType: String? = null,
        includeSnippets: Boolean = true,
        limit: Int = 4
    ): UiDesignGuideResult = withContext(Dispatchers.IO) {
        uiDesignGuideRepository.getGuide(
            topicId = topicId,
            query = query,
            appType = appType,
            includeSnippets = includeSnippets,
            limit = limit
        )
    }

    suspend fun runPreflightCheck(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null
    ): Pair<AppProjectSummary, PreflightReport> = withContext(Dispatchers.IO) {
        val summary = getActiveConfig(sessionKey, explicitProjectName)
        codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
        val mavenCacheDir = File(appContext.filesDir, "app_agent_maven_cache")
        val report = AppAgentPreflightChecker.analyze(
            projectDir = summary.rootDir,
            config = summary.config,
            mavenCacheDir = mavenCacheDir
        )
        summary to report
    }

    suspend fun addLocalIconsToProject(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        iconRequests: List<Triple<String, String?, String?>>,
        overwrite: Boolean = true
    ): Pair<AppProjectSummary, List<AddedIconResult>> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (iconRequests.isEmpty()) {
                throw IllegalArgumentException("At least one icon id/name is required.")
            }
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val added = iconRepository.addIconsToProject(
                projectDir = summary.rootDir,
                iconRequests = iconRequests,
                overwrite = overwrite
            )
            summary to added
        }
    }

    suspend fun buildApk(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        variantOverride: BuildVariant? = null
    ): BuildResult = buildMutex.withLock {
        val summary = getActiveConfig(sessionKey, explicitProjectName)
        codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
        val effConfig = if (variantOverride != null) summary.config.copy(variant = variantOverride) else summary.config

        val env = BuildEnvironment.create(appContext, summary.rootDir, effConfig)
        val initialSteps = BuildPhase.entries
            .filter { it != BuildPhase.COMPLETED && it != BuildPhase.FAILED && it != BuildPhase.CANCELLED }
            .map { BuildStep(it, StepStatus.PENDING) }
        val stepMap = initialSteps.associateBy { it.phase }.toMutableMap()
        val liveLogs = mutableListOf<LogEntry>()
        val liveProblems = mutableListOf<ProblemItem>()

        val token = BuildCancellationToken()
        val buildStartMs = System.currentTimeMillis()

        val listener = object : BuildProgressListener {
            override fun onPhaseStarted(phase: BuildPhase, detail: String) {
                if (token.isCancelled) return
                synchronized(stepMap) {
                    stepMap[phase] = BuildStep(phase, StepStatus.RUNNING, detail)
                    val completedCount = stepMap.values.count { it.status == StepStatus.COMPLETED }
                    val frac = ((completedCount + 0.3f) / stepMap.size.toFloat()).coerceIn(0.05f, 0.96f)
                    _buildState.value = _buildState.value.copy(
                        currentPhase = phase,
                        progressFraction = frac,
                        steps = stepMap.values.toList()
                    )
                }
            }

            override fun onPhaseCompleted(phase: BuildPhase, durationMs: Long, detail: String) {
                if (token.isCancelled) return
                synchronized(stepMap) {
                    stepMap[phase] = BuildStep(phase, StepStatus.COMPLETED, detail, durationMs)
                    val completedCount = stepMap.values.count { it.status == StepStatus.COMPLETED }
                    val frac = (completedCount.toFloat() / stepMap.size.toFloat()).coerceIn(0.1f, 0.99f)
                    _buildState.value = _buildState.value.copy(
                        progressFraction = frac,
                        steps = stepMap.values.toList()
                    )
                }
            }

            override fun onLog(entry: LogEntry) {
                synchronized(liveLogs) {
                    liveLogs.add(entry)
                    if (liveLogs.size > 400) liveLogs.removeAt(0)
                    if (!token.isCancelled) {
                        _buildState.value = _buildState.value.copy(logs = liveLogs.toList())
                    }
                }
            }

            override fun onProblem(problem: ProblemItem) {
                synchronized(liveProblems) {
                    liveProblems.add(problem)
                    if (!token.isCancelled) {
                        _buildState.value = _buildState.value.copy(problems = liveProblems.toList())
                    }
                }
            }
        }

        _buildState.value = BuildForegroundState(
            isBuilding = true,
            projectName = summary.projectName,
            currentPhase = BuildPhase.PREFLIGHT,
            progressFraction = 0.05f,
            steps = initialSteps
        )

        var deferredBuild: kotlinx.coroutines.Deferred<BuildResult>? = null
        var parentHook: kotlinx.coroutines.DisposableHandle? = null
        var callerCancelled = false

        val result: BuildResult = try {
            val pipeline = BuildPipelineV2(appContext, env, listener, cancellationToken = token)
            val deferred = buildScope.async {
                pipeline.execute()
            }
            deferredBuild = deferred
            synchronized(buildLock) {
                currentBuildJob = deferred
                currentBuildToken = token
                currentBuildProjectDir = summary.rootDir
            }

            val callerJob = currentCoroutineContext()[Job]
            parentHook = callerJob?.invokeOnCompletion { cause ->
                if (cause != null && deferred.isActive) {
                    callerCancelled = true
                    token.cancel(byUser = false)
                    deferred.cancel(CancellationException("Parent coroutine cancelled"))
                }
            }

            try {
                deferred.await()
            } catch (ce: CancellationException) {
                val cancelledByUser = token.isCancelledByUser && !callerCancelled
                val formattedLogs = synchronized(liveLogs) { ErrorConsoleV3.formatLog(liveLogs.toList()) }
                val currentSteps = synchronized(stepMap) { stepMap.values.toList() }
                val currentProblems = synchronized(liveProblems) { liveProblems.toList() }
                val cancelMsg = if (cancelledByUser) {
                    "Build cancelled by user."
                } else {
                    ce.message ?: "Build cancelled."
                }
                BuildResult(
                    success = false,
                    variant = effConfig.variant,
                    packageName = effConfig.packageName,
                    durationMs = System.currentTimeMillis() - buildStartMs,
                    steps = currentSteps,
                    problems = currentProblems,
                    fullLogText = formattedLogs + "\n[BUILD CANCELLED${if (cancelledByUser) " BY USER" else ""}]",
                    error = BuildError(
                        BuildPhase.CANCELLED,
                        cancelMsg
                    ),
                    diagnosticsSummary = cancelMsg
                )
            }
        } catch (t: Throwable) {
            val formattedLogs = synchronized(liveLogs) { ErrorConsoleV3.formatLog(liveLogs.toList()) }
            val currentSteps = synchronized(stepMap) { stepMap.values.toList() }
            val currentProblems = synchronized(liveProblems) { liveProblems.toList() }
            BuildResult(
                success = false,
                variant = effConfig.variant,
                packageName = effConfig.packageName,
                durationMs = System.currentTimeMillis() - buildStartMs,
                steps = currentSteps,
                problems = currentProblems,
                fullLogText = formattedLogs + "\n[BUILD ERROR] ${t.message}",
                error = BuildError(
                    phase = _buildState.value.currentPhase,
                    message = t.message ?: t.javaClass.simpleName
                ),
                diagnosticsSummary = "Build failed: ${t.message ?: t.javaClass.simpleName}"
            )
        } finally {
            withContext(NonCancellable) {
                runCatching { parentHook?.dispose() }
                synchronized(buildLock) {
                    if (currentBuildJob === deferredBuild) {
                        currentBuildJob = null
                    }
                    if (currentBuildToken === token) {
                        currentBuildToken = null
                    }
                    currentBuildProjectDir = null
                }
            }
        }

        val cancelledByUser = result.error?.phase == BuildPhase.CANCELLED && token.isCancelledByUser && !callerCancelled
        val completedAt = System.currentTimeMillis()

        withContext(NonCancellable) {
            runCatching {
                val logFile = File(summary.rootDir, ".ide/last-build.log")
                logFile.parentFile?.mkdirs()
                logFile.writeText(result.fullLogText, Charsets.UTF_8)

                val metaFile = File(summary.rootDir, ".ide/last-build.json")
                metaFile.writeText(
                    JSONObject()
                        .put("success", result.success)
                        .put("variant", result.variant.name)
                        .put("apkPath", result.apkFile?.absolutePath ?: "")
                        .put("apkSizeBytes", result.apkSizeBytes)
                        .put("timestampMs", completedAt)
                        .put("cancelledByUser", cancelledByUser)
                        .put("cancelledAtMs", if (cancelledByUser) completedAt else 0L)
                        .put("failedPhase", result.error?.phase?.name ?: "")
                        .put("errorMessage", result.error?.message ?: "")
                        .toString(),
                    Charsets.UTF_8
                )

                if (result.success && !summary.config.readyForBuild) {
                    val latestCfg = loadConfigFile(File(summary.rootDir, ".ide/project.json"), summary.projectName)
                    if (!latestCfg.readyForBuild) {
                        saveConfigFile(
                            File(summary.rootDir, ".ide/project.json"),
                            latestCfg.copy(
                                readyForBuild = true,
                                updatedAtMs = completedAt
                            )
                        )
                    }
                }
            }

            val terminalPhase = when {
                result.success -> BuildPhase.COMPLETED
                result.error?.phase == BuildPhase.CANCELLED -> BuildPhase.CANCELLED
                else -> BuildPhase.FAILED
            }
            _buildState.value = _buildState.value.copy(
                isBuilding = false,
                currentPhase = terminalPhase,
                progressFraction = if (result.success) 1f else _buildState.value.progressFraction,
                steps = result.steps,
                problems = result.problems,
                lastResult = result
            )
            _activeProjectSummary.value = runCatching { loadSummary(summary.rootDir) }.getOrNull()
        }

        if (callerCancelled || (!currentCoroutineContext().isActive && !cancelledByUser)) {
            throw CancellationException("Build cancelled by parent task cancellation.")
        }
        result
    }

    fun cancelBuild(byUser: Boolean = true) {
        val job: Job?
        val token: BuildCancellationToken?
        val projectDir: File?
        synchronized(buildLock) {
            job = currentBuildJob
            token = currentBuildToken
            projectDir = currentBuildProjectDir
        }
        token?.cancel(byUser = byUser)
        job?.cancel(CancellationException(if (byUser) "Build cancelled by user." else "Build cancelled."))

        // Immediate responsive UI safeguard: if job is already null or stale while UI shows building, clear immediately
        if (job == null && _buildState.value.isBuilding) {
            val now = System.currentTimeMillis()
            if (byUser && projectDir != null) {
                runCatching {
                    val metaFile = File(projectDir, ".ide/last-build.json")
                    metaFile.parentFile?.mkdirs()
                    metaFile.writeText(
                        JSONObject()
                            .put("success", false)
                            .put("cancelledByUser", true)
                            .put("cancelledAtMs", now)
                            .put("failedPhase", BuildPhase.CANCELLED.name)
                            .put("errorMessage", "Build cancelled by user.")
                            .put("timestampMs", now)
                            .toString(),
                        Charsets.UTF_8
                    )
                }
            }
            _buildState.value = _buildState.value.copy(
                isBuilding = false,
                currentPhase = BuildPhase.CANCELLED
            )
        }
    }

    suspend fun getProjectStatusSnapshot(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null
    ): AppProjectStatusSnapshot = withContext(Dispatchers.IO) {
        val allProjects = listAppProjects()
        val resolvedName = explicitProjectName?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { codingProjectRepo.sanitizeProjectName(it) }
            ?: getActiveProjectName(sessionKey)
        val projectDir = resolvedName?.let { File(codingProjectRepo.ensureProjectsRoot(), it) }
            ?.takeIf { it.exists() && File(it, ".ide/project.json").exists() }
        val activeSummary = projectDir?.let { runCatching { loadSummary(it) }.getOrNull() }
            ?.also { if (explicitProjectName.isNullOrBlank()) _activeProjectSummary.value = it }

        if (activeSummary == null) {
            return@withContext AppProjectStatusSnapshot(
                hasActiveProject = false,
                activeProject = null,
                allProjects = allProjects,
                buildState = _buildState.value
            )
        }

        val root = activeSummary.rootDir
        val appDir = File(root, "app/src/main")
        val javaDir = File(appDir, "java")
        val resDir = File(appDir, "res")

        val javaFiles = if (javaDir.exists()) {
            javaDir.walkTopDown()
                .filter { it.isFile && (it.extension.equals("java", true) || it.extension.equals("kt", true)) }
                .map { it.relativeTo(root).path.replace('\\', '/') }
                .sorted()
                .take(80)
                .toList()
        } else emptyList()

        val layoutFiles = if (resDir.exists()) {
            resDir.listFiles { f -> f.isDirectory && f.name.startsWith("layout") }
                ?.flatMap { dir -> dir.listFiles { f -> f.isFile }?.toList().orEmpty() }
                ?.map { it.relativeTo(root).path.replace('\\', '/') }
                ?.sorted()
                ?.take(60)
                .orEmpty()
        } else emptyList()

        val drawableFiles = if (resDir.exists()) {
            resDir.listFiles { f -> f.isDirectory && f.name.startsWith("drawable") }
                ?.flatMap { dir -> dir.listFiles { f -> f.isFile }?.toList().orEmpty() }
                ?.map { it.relativeTo(root).path.replace('\\', '/') }
                ?.sorted()
                ?.take(80)
                .orEmpty()
        } else emptyList()

        val valuesFiles = if (resDir.exists()) {
            resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }
                ?.flatMap { dir -> dir.listFiles { f -> f.isFile }?.toList().orEmpty() }
                ?.map { it.relativeTo(root).path.replace('\\', '/') }
                ?.sorted()
                ?.take(40)
                .orEmpty()
        } else emptyList()

        val rawFiles = if (resDir.exists()) {
            resDir.listFiles { f -> f.isDirectory && (f.name == "raw" || f.name.startsWith("raw-")) }
                ?.flatMap { dir -> dir.listFiles { f -> f.isFile }?.toList().orEmpty() }
                ?.map { it.relativeTo(root).path.replace('\\', '/') }
                ?.sorted()
                ?.take(80)
                .orEmpty()
        } else emptyList()

        val assetsDir = File(appDir, "assets")
        val assetFiles = if (assetsDir.exists()) {
            assetsDir.walkTopDown()
                .filter { it.isFile }
                .map { it.relativeTo(root).path.replace('\\', '/') }
                .sorted()
                .take(80)
                .toList()
        } else emptyList()

        val totalFiles = root.walkTopDown()
            .onEnter { dir ->
                val n = dir.name
                n != ".ide" && n != "build"
            }
            .count { it.isFile }

        val manifestExists = File(appDir, "AndroidManifest.xml").exists()
        val hasMainActivity = javaFiles.any { it.endsWith("MainActivity.java") }
        val logFile = File(root, ".ide/last-build.log")
        val logTail = if (logFile.exists()) {
            runCatching {
                logFile.readLines(Charsets.UTF_8)
                    .filter { it.isNotBlank() }
                    .takeLast(12)
            }.getOrDefault(emptyList())
        } else emptyList()

        AppProjectStatusSnapshot(
            hasActiveProject = true,
            activeProject = activeSummary,
            allProjects = allProjects,
            buildState = _buildState.value,
            javaFiles = javaFiles,
            layoutFiles = layoutFiles,
            drawableFiles = drawableFiles,
            valuesFiles = valuesFiles,
            rawFiles = rawFiles,
            assetFiles = assetFiles,
            totalProjectFilesCount = totalFiles,
            hasManifest = manifestExists,
            hasMainActivity = hasMainActivity,
            hasLastBuildLog = logFile.exists(),
            lastBuildLogTail = logTail
        )
    }

    fun getQuickPromptStatusContext(sessionKey: String = DEFAULT_SESSION): String {
        val projectsRoot = runCatching { codingProjectRepo.ensureProjectsRoot() }.getOrNull()
        val activeName = getActiveProjectName(sessionKey)
        val projectDir = if (activeName != null && projectsRoot != null) {
            File(projectsRoot, activeName).takeIf { it.exists() && File(it, ".ide/project.json").exists() }
        } else null
        val summary = projectDir?.let { runCatching { loadSummary(it) }.getOrNull() }
        val fgBuild = _buildState.value

        return buildString {
            appendLine("=== CURRENT APP AGENT WORKSPACE STATUS ===")
            if (fgBuild.isBuilding) {
                appendLine("- ACTIVE_BUILD_IN_PROGRESS: true (project='${fgBuild.projectName}', phase=${fgBuild.currentPhase.title}, progress=${(fgBuild.progressFraction * 100).toInt()}%)")
            } else {
                appendLine("- ACTIVE_BUILD_IN_PROGRESS: false")
            }
            if (summary != null) {
                val javaCount = File(summary.rootDir, "app/src/main/java").takeIf { it.exists() }
                    ?.walkTopDown()?.count { it.isFile && it.extension.equals("java", true) } ?: 0
                val resCount = File(summary.rootDir, "app/src/main/res").takeIf { it.exists() }
                    ?.walkTopDown()?.count { it.isFile } ?: 0
                appendLine("- ACTIVE_PROJECT: '${summary.projectName}' (package=${summary.config.packageName}, appName='${summary.config.appName}')")
                appendLine("- EXISTING_FILES_IN_ACTIVE_PROJECT: javaFiles=$javaCount, resourceFiles=$resCount (DO NOT wipe or recreate from scratch unless user explicitly asks!)")
                appendLine("- READY_FOR_BUILD: ${summary.isReadyForBuild}")
                when {
                    summary.lastBuildCancelledByUser -> {
                        appendLine("- LAST_BUILD_OUTCOME: CANCELLED_BY_USER (IMPORTANT: The user explicitly cancelled the build! Acknowledge this and do NOT automatically restart app_build_apk unless the user asks you to build.)")
                    }
                    summary.lastBuildSuccess == true -> {
                        appendLine("- LAST_BUILD_OUTCOME: SUCCEEDED (apk=${summary.lastBuildApkPath ?: "built"})")
                    }
                    summary.lastBuildSuccess == false -> {
                        appendLine("- LAST_BUILD_OUTCOME: FAILED at phase=${summary.lastBuildFailedPhase ?: "UNKNOWN"} (${summary.lastBuildErrorMessage ?: "see app_read_build_log"})")
                    }
                    else -> {
                        appendLine("- LAST_BUILD_OUTCOME: NOT_BUILT_YET")
                    }
                }
            } else {
                val existingDirs = projectsRoot?.listFiles()
                    ?.filter { it.isDirectory && File(it, ".ide/project.json").exists() }
                    ?.map { it.name }
                    .orEmpty()
                appendLine("- ACTIVE_PROJECT: none selected in session")
                if (existingDirs.isNotEmpty()) {
                    appendLine("- EXISTING_PROJECTS_ON_DISK: ${existingDirs.joinToString(", ")}")
                }
            }
        }.trim()
    }

    suspend fun readBuildLog(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        offsetLines: Int = 0,
        limitLines: Int = 200,
        onlyErrors: Boolean = false
    ): Triple<String, Int, Int> = withContext(Dispatchers.IO) {
        val summary = getActiveConfig(sessionKey, explicitProjectName)
        val logFile = File(summary.rootDir, ".ide/last-build.log")
        if (!logFile.exists()) return@withContext Triple("(No build log recorded yet.)", 0, 0)
        val raw = logFile.readText(Charsets.UTF_8)
        ErrorConsoleV3.paginateLog(raw, offsetLines, limitLines, onlyErrors)
    }

    suspend fun installApk(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        apkPathOverride: String? = null
    ): InstallOutcome = withContext(Dispatchers.IO) {
        val summary = getActiveConfig(sessionKey, explicitProjectName)
        val apkFile = when {
            !apkPathOverride.isNullOrBlank() -> File(apkPathOverride)
            !summary.lastBuildApkPath.isNullOrBlank() -> File(summary.lastBuildApkPath)
            else -> {
                val apkDir = File(summary.rootDir, "app/build/outputs/apk/${summary.config.variant.dirName}")
                val cfgApk = File(apkDir, "${summary.config.name}-${summary.config.variant.dirName}.apk")
                val folderApk = File(apkDir, "${summary.projectName}-${summary.config.variant.dirName}.apk")
                if (cfgApk.exists() || !folderApk.exists()) cfgApk else folderApk
            }
        }
        apkInstaller.installApk(apkFile, summary.config.packageName)
    }

    fun launchInstalledApp(packageName: String): Boolean {
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private suspend fun syncSessionWorkspace(sessionKey: String, cleanName: String, projectDir: File) {
        val key = sessionKey.ifBlank { DEFAULT_SESSION }
        activeProjectsBySession[key] = cleanName
        codingProjectRepo.setActiveProject(key, cleanName)
        runCatching {
            terminalEngine.executeCommand("cd \"${projectDir.absolutePath}\"", sessionKey = key)
        }
    }

    private fun loadSummary(projectDir: File): AppProjectSummary {
        val cfg = loadConfigFile(File(projectDir, ".ide/project.json"), projectDir.name)
        val metaFile = File(projectDir, ".ide/last-build.json")
        var apkPath: String? = null
        var apkSize: Long? = null
        var success: Boolean? = null
        var ts: Long? = null
        var cancelledByUser = false
        var cancelledAtMs: Long? = null
        var failedPhase: String? = null
        var errorMessage: String? = null
        if (metaFile.exists()) {
            runCatching {
                val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
                apkPath = obj.optString("apkPath").takeIf { it.isNotBlank() && File(it).exists() }
                apkSize = obj.optLong("apkSizeBytes").takeIf { it > 0 }
                success = if (obj.has("success")) obj.optBoolean("success") else null
                ts = obj.optLong("timestampMs").takeIf { it > 0 }
                cancelledByUser = obj.optBoolean("cancelledByUser", false)
                cancelledAtMs = obj.optLong("cancelledAtMs").takeIf { it > 0 }
                failedPhase = obj.optString("failedPhase").takeIf { it.isNotBlank() }
                errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() }
            }
        }
        return AppProjectSummary(
            projectName = projectDir.name,
            rootDir = projectDir,
            config = cfg,
            lastBuildApkPath = apkPath,
            lastBuildApkSizeBytes = apkSize,
            lastBuildSuccess = success,
            lastBuildTimestampMs = ts,
            lastBuildCancelledByUser = cancelledByUser,
            lastBuildCancelledAtMs = cancelledAtMs,
            lastBuildFailedPhase = failedPhase,
            lastBuildErrorMessage = errorMessage
        )
    }

    private fun loadConfigFile(file: File, fallbackName: String): AppProjectConfig {
        if (!file.exists()) {
            return AppProjectConfig(
                name = fallbackName,
                packageName = sanitizePackageName(null, fallbackName),
                appName = fallbackName
            )
        }
        val obj = JSONObject(file.readText(Charsets.UTF_8))
        val deps = mutableListOf<DependencySpec>()
        val depsArr = obj.optJSONArray("dependencies") ?: JSONArray()
        for (i in 0 until depsArr.length()) {
            val d = depsArr.getJSONObject(i)
            deps.add(
                DependencySpec(
                    groupId = d.getString("groupId"),
                    artifactId = d.getString("artifactId"),
                    version = d.getString("version"),
                    scope = d.optString("scope", "compile")
                )
            )
        }
        val repos: List<Repository> = if (obj.has("repositories")) {
            val repoArr = obj.optJSONArray("repositories")
            if (repoArr == null) {
                Repository.DEFAULTS
            } else {
                val parsed = mutableListOf<Repository>()
                for (i in 0 until repoArr.length()) {
                    val elem = repoArr.opt(i)
                    when (elem) {
                        is JSONObject -> Repository.fromJson(elem, i)?.let { parsed.add(it) }
                        is String -> Repository.fromLegacyString(elem, i)?.let { parsed.add(it) }
                    }
                }
                parsed
            }
        } else {
            Repository.DEFAULTS
        }
        val targetSdkVal = obj.optInt("targetSdk", 34).coerceIn(24, 36)
        return AppProjectConfig(
            name = obj.optString("name", fallbackName),
            packageName = obj.optString("packageName", sanitizePackageName(null, fallbackName)),
            appName = obj.optString("appName", fallbackName),
            minSdk = obj.optInt("minSdk", 24).coerceIn(21, targetSdkVal),
            targetSdk = targetSdkVal,
            compileSdk = obj.optInt("compileSdk", targetSdkVal.coerceIn(33, 36)).coerceIn(33, 36),
            javaVersion = JavaVersion.fromString(obj.optString("javaVersion", "JAVA_17")),
            variant = BuildVariant.fromString(obj.optString("variant", "DEBUG")),
            versionCode = obj.optInt("versionCode", 1),
            versionName = obj.optString("versionName", "1.0.0"),
            viewBindingEnabled = obj.optBoolean("viewBindingEnabled", false),
            useLegacyPackaging = obj.optBoolean("useLegacyPackaging", false),
            minifyEnabled = obj.optBoolean("minifyEnabled", false),
            readyForBuild = obj.optBoolean("readyForBuild", false),
            readyForBuildNote = obj.optString("readyForBuildNote").takeIf { it.isNotBlank() },
            dependencies = deps,
            repositories = repos,
            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
        )
    }

    private fun saveConfigFile(file: File, cfg: AppProjectConfig) {
        file.parentFile?.mkdirs()
        val reposArr = JSONArray().apply {
            cfg.repositories.forEach { put(it.toJson()) }
        }
        val root = JSONObject()
            .put("name", cfg.name)
            .put("packageName", cfg.packageName)
            .put("appName", cfg.appName)
            .put("minSdk", cfg.minSdk)
            .put("targetSdk", cfg.targetSdk)
            .put("compileSdk", cfg.compileSdk)
            .put("javaVersion", cfg.javaVersion.name)
            .put("variant", cfg.variant.name)
            .put("versionCode", cfg.versionCode)
            .put("versionName", cfg.versionName)
            .put("viewBindingEnabled", cfg.viewBindingEnabled)
            .put("useLegacyPackaging", cfg.useLegacyPackaging)
            .put("minifyEnabled", cfg.minifyEnabled)
            .put("readyForBuild", cfg.readyForBuild)
            .put("readyForBuildNote", cfg.readyForBuildNote ?: "")
            .put("repositories", reposArr)
            .put("createdAtMs", cfg.createdAtMs)
            .put("updatedAtMs", cfg.updatedAtMs)
        val depsArr = JSONArray()
        cfg.dependencies.forEach { d ->
            depsArr.put(
                JSONObject()
                    .put("groupId", d.groupId)
                    .put("artifactId", d.artifactId)
                    .put("version", d.version)
                    .put("scope", d.scope)
            )
        }
        root.put("dependencies", depsArr)
        file.writeText(root.toString(2), Charsets.UTF_8)
    }

    private fun normalizeTemplatePackageAndStrings(projectDir: File, targetPkg: String, appName: String) {
        val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
        val javaRoot = File(projectDir, "app/src/main/java").apply { mkdirs() }
        val pkgDir = File(javaRoot, targetPkg.replace('.', '/')).apply { mkdirs() }
        javaRoot.listFiles { f -> f.isFile && f.extension.equals("java", true) }?.forEach { rootJava ->
            val dest = File(pkgDir, rootJava.name)
            if (!dest.exists()) {
                rootJava.copyTo(dest, overwrite = true)
            }
            rootJava.delete()
        }
        val oldPkg = if (manifestFile.exists()) {
            runCatching { XmlDomHelper.parse(manifestFile).documentElement.getAttribute("package") }.getOrDefault("")
        } else ""
        if (oldPkg.isNotBlank() && oldPkg != targetPkg) {
            PackageRenamer.renamePackageInDirectory(javaRoot, oldPkg, targetPkg)
            updateManifestPackage(manifestFile, targetPkg)
        }
        StringsXmlEditor.updateAppName(File(projectDir, "app/src/main/res/values/strings.xml"), appName)
    }

    private fun updateManifestPackage(manifestFile: File, pkg: String) {
        if (!manifestFile.exists()) return
        val doc = XmlDomHelper.parse(manifestFile)
        doc.documentElement.setAttribute("package", pkg)
        XmlDomHelper.write(doc, manifestFile)
    }

    private fun scaffoldFallbackAndroidProject(
        projectDir: File,
        packageName: String,
        appName: String,
        minSdk: Int,
        targetSdk: Int
    ) {
        val javaDir = File(projectDir, "app/src/main/java/${packageName.replace('.', '/')}").apply { mkdirs() }
        val resValues = File(projectDir, "app/src/main/res/values").apply { mkdirs() }
        val resLayout = File(projectDir, "app/src/main/res/layout").apply { mkdirs() }

        File(projectDir, "app/src/main/AndroidManifest.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="$packageName">
    <uses-sdk android:minSdkVersion="$minSdk" android:targetSdkVersion="$targetSdk" />
    <application
        android:allowBackup="true"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.DeviceDefault.Light.NoActionBar">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""",
            Charsets.UTF_8
        )

        StringsXmlEditor.updateAppName(File(resValues, "strings.xml"), appName)

        File(resLayout, "activity_main.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center"
    android:orientation="vertical"
    android:padding="24dp">

    <TextView
        android:id="@+id/titleText"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textSize="22sp"
        android:textStyle="bold" />
</LinearLayout>
""",
            Charsets.UTF_8
        )

        File(javaDir, "MainActivity.java").writeText(
            """package $packageName;

import android.app.Activity;
import android.os.Bundle;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
    }
}
""",
            Charsets.UTF_8
        )
    }

    suspend fun applyGeneratedIconAssets(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        bitmap: Bitmap,
        targetMode: String = "launcher",
        drawableName: String? = null,
        backgroundHex: String? = null
    ): GeneratedIconApplyResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val resDir = File(summary.rootDir, "app/src/main/res").apply { mkdirs() }
            val mode = if (targetMode.trim().equals("drawable", ignoreCase = true)) "drawable" else "launcher"
            val written = mutableListOf<String>()

            if (mode == "drawable") {
                val cleanName = sanitizeGeneratedDrawableName(drawableName)
                val drawableNoDpi = File(resDir, "drawable-nodpi").apply { mkdirs() }
                val drawableDefault = File(resDir, "drawable")
                // Remove any colliding XML/PNG/JPG with same resource name so AAPT2 never reports duplicates
                listOf(drawableDefault, drawableNoDpi).forEach { dir ->
                    if (dir.exists()) {
                        listOf("xml", "png", "jpg", "jpeg", "webp").forEach { ext ->
                            File(dir, "$cleanName.$ext").takeIf { it.exists() }?.delete()
                        }
                    }
                }
                val scaled = scaleBitmapBounded(bitmap, maxSide = 1024)
                val outPng = File(drawableNoDpi, "$cleanName.png")
                FileOutputStream(outPng).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                written.add(outPng.relativeTo(summary.rootDir).path)
                return@withContext GeneratedIconApplyResult(
                    projectName = summary.projectName,
                    targetMode = "drawable",
                    backgroundHex = "",
                    filesWritten = written,
                    xmlReference = "@drawable/$cleanName",
                    javaReference = "R.drawable.$cleanName",
                    iconWidth = scaled.width,
                    iconHeight = scaled.height
                )
            }

            // Launcher mode: create square center-cropped artwork, adaptive v26 assets (without colliding
            // with template ic_launcher_foreground.xml), and legacy mdpi..xxxhdpi mipmaps.
            val side = minOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val xOff = ((bitmap.width - side) / 2).coerceAtLeast(0)
            val yOff = ((bitmap.height - side) / 2).coerceAtLeast(0)
            val squareSource = Bitmap.createBitmap(bitmap, xOff, yOff, side, side)
            val argbSquare = if (squareSource.config == Bitmap.Config.ARGB_8888) {
                squareSource
            } else {
                squareSource.copy(Bitmap.Config.ARGB_8888, false)
            }

            val resolvedBgInt = parseHexColorOrNull(backgroundHex) ?: sampleEdgeBackgroundColor(argbSquare)
            val resolvedBgHex = String.format("#%06X", resolvedBgInt and 0xFFFFFF)

            val mipmapSpecs = listOf(
                "mipmap-mdpi" to 48,
                "mipmap-hdpi" to 72,
                "mipmap-xhdpi" to 96,
                "mipmap-xxhdpi" to 144,
                "mipmap-xxxhdpi" to 192
            )
            mipmapSpecs.forEach { (dirName, px) ->
                val mipDir = File(resDir, dirName).apply { mkdirs() }
                // Clean conflicting extensions for ic_launcher / ic_launcher_round in this mipmap folder
                listOf("ic_launcher.webp", "ic_launcher_round.webp", "ic_launcher.jpg", "ic_launcher_round.jpg")
                    .forEach { old -> File(mipDir, old).takeIf { it.exists() }?.delete() }

                val legacySquare = renderRoundedSquareIcon(argbSquare, px, cornerFraction = 0.18f)
                val outLauncher = File(mipDir, "ic_launcher.png")
                FileOutputStream(outLauncher).use { fos ->
                    legacySquare.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                written.add(outLauncher.relativeTo(summary.rootDir).path)

                val roundBmp = renderCircleIcon(argbSquare, px)
                val outRound = File(mipDir, "ic_launcher_round.png")
                FileOutputStream(outRound).use { fos ->
                    roundBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                written.add(outRound.relativeTo(summary.rootDir).path)
            }

            // Adaptive icon assets (API 26+): distinct resource names avoid AAPT2 collision with template XMLs
            val drawableNoDpi = File(resDir, "drawable-nodpi").apply { mkdirs() }
            val drawableDir = File(resDir, "drawable").apply { mkdirs() }
            listOf("xml", "jpg", "jpeg", "webp").forEach { ext ->
                File(drawableNoDpi, "ic_launcher_generated_fg.$ext").takeIf { it.exists() }?.delete()
                File(drawableDir, "ic_launcher_generated_fg.$ext").takeIf { it.exists() }?.delete()
            }
            File(drawableDir, "ic_launcher_generated_fg.png").takeIf { it.exists() }?.delete()

            val adaptiveFg = renderAdaptiveForeground(argbSquare, canvasPx = 432, safeZonePx = 288)
            val fgFile = File(drawableNoDpi, "ic_launcher_generated_fg.png")
            FileOutputStream(fgFile).use { fos ->
                adaptiveFg.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            written.add(fgFile.relativeTo(summary.rootDir).path)

            val bgXmlFile = File(drawableDir, "ic_launcher_generated_bg.xml")
            bgXmlFile.writeText(
                """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="$resolvedBgHex" />
</shape>
""",
                Charsets.UTF_8
            )
            written.add(bgXmlFile.relativeTo(summary.rootDir).path)

            val anyDpiDir = File(resDir, "mipmap-anydpi-v26").apply { mkdirs() }
            val adaptiveXml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_generated_bg" />
    <foreground android:drawable="@drawable/ic_launcher_generated_fg" />
</adaptive-icon>
"""
            val launcherAnyDpi = File(anyDpiDir, "ic_launcher.xml").apply {
                writeText(adaptiveXml, Charsets.UTF_8)
            }
            val launcherRoundAnyDpi = File(anyDpiDir, "ic_launcher_round.xml").apply {
                writeText(adaptiveXml, Charsets.UTF_8)
            }
            written.add(launcherAnyDpi.relativeTo(summary.rootDir).path)
            written.add(launcherRoundAnyDpi.relativeTo(summary.rootDir).path)

            // Ensure AndroidManifest.xml declares @mipmap/ic_launcher and @mipmap/ic_launcher_round
            val manifestFile = File(summary.rootDir, "app/src/main/AndroidManifest.xml")
            if (manifestFile.exists()) {
                runCatching {
                    val doc = XmlDomHelper.parse(manifestFile)
                    val appNodes = doc.getElementsByTagName("application")
                    if (appNodes.length > 0) {
                        val appEl = appNodes.item(0) as? org.w3c.dom.Element
                        if (appEl != null) {
                            var changed = false
                            if (!appEl.hasAttribute("android:icon") || appEl.getAttribute("android:icon").isBlank()) {
                                appEl.setAttribute("android:icon", "@mipmap/ic_launcher")
                                changed = true
                            }
                            if (!appEl.hasAttribute("android:roundIcon") || appEl.getAttribute("android:roundIcon").isBlank()) {
                                appEl.setAttribute("android:roundIcon", "@mipmap/ic_launcher_round")
                                changed = true
                            }
                            if (changed) XmlDomHelper.write(doc, manifestFile)
                        }
                    }
                }
            }

            GeneratedIconApplyResult(
                projectName = summary.projectName,
                targetMode = "launcher",
                backgroundHex = resolvedBgHex,
                filesWritten = written,
                xmlReference = "@mipmap/ic_launcher",
                javaReference = "R.mipmap.ic_launcher",
                iconWidth = 432,
                iconHeight = 432
            )
        }
    }

    suspend fun applyGeneratedInAppImage(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        bitmap: Bitmap,
        targetLocation: String = "drawable",
        drawableName: String? = null,
        assetPath: String? = null,
        format: String = "png",
        maxSidePx: Int = 1536,
        overwrite: Boolean = true
    ): GeneratedInAppImageResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)
            val loc = when (targetLocation.trim().lowercase()) {
                "assets", "asset" -> "assets"
                "drawable", "res", "" -> "drawable"
                else -> throw IllegalArgumentException("Unsupported target_location '$targetLocation'. Use 'drawable' or 'assets'.")
            }
            val cleanFormat = when (format.trim().lowercase()) {
                "jpg", "jpeg" -> "jpeg"
                else -> "png"
            }
            val ext = if (cleanFormat == "jpeg") "jpg" else "png"
            val boundedSide = maxSidePx.coerceIn(128, 2048)
            val scaled = scaleBitmapBounded(bitmap, maxSide = boundedSide)

            if (loc == "assets") {
                val assetsDir = File(summary.rootDir, "app/src/main/assets").apply { mkdirs() }
                val fallbackName = sanitizeAndroidResourceName(drawableName, defaultName = "img_generated", prefixIfDigit = "img_")
                val rawAssetRel = assetPath?.trim()?.takeIf { it.isNotBlank() } ?: "images/$fallbackName.$ext"
                if (SecurityGuards.isDisallowedExecutableArtifact(rawAssetRel)) {
                    throw SecurityException("Disallowed executable extension in asset_path: $rawAssetRel")
                }
                val normalizedRel = if (rawAssetRel.substringAfterLast('/').contains('.')) {
                    rawAssetRel
                } else {
                    "$rawAssetRel.$ext"
                }
                val outFile = SecurityGuards.resolveSafeWorkspaceFile(assetsDir, normalizedRel)
                    ?: throw SecurityException("Invalid or escaping asset_path: $normalizedRel")
                val existed = outFile.exists()
                if (existed && !overwrite) {
                    throw IllegalStateException("Asset '${outFile.relativeTo(summary.rootDir).path}' already exists and overwrite=false.")
                }
                outFile.parentFile?.mkdirs()
                writeBitmapAtomically(outFile, scaled, cleanFormat)
                val relToRoot = outFile.relativeTo(summary.rootDir).path.replace('\\', '/')
                val relToAssets = outFile.relativeTo(assetsDir).path.replace('\\', '/')
                return@withContext GeneratedInAppImageResult(
                    projectName = summary.projectName,
                    targetLocation = "assets",
                    resourceName = "",
                    relativePath = relToRoot,
                    xmlReference = "",
                    javaReference = "assets://$relToAssets",
                    format = cleanFormat,
                    width = scaled.width,
                    height = scaled.height,
                    fileSizeBytes = outFile.length(),
                    overwritten = existed
                )
            }

            val resDir = File(summary.rootDir, "app/src/main/res").apply { mkdirs() }
            val cleanName = sanitizeAndroidResourceName(drawableName, defaultName = "img_generated", prefixIfDigit = "img_")
            val drawableNoDpi = File(resDir, "drawable-nodpi").apply { mkdirs() }
            val drawableDefault = File(resDir, "drawable")
            val colliding = listOf(drawableDefault, drawableNoDpi)
                .filter { it.exists() }
                .flatMap { dir ->
                    listOf("xml", "png", "jpg", "jpeg", "webp", "gif").mapNotNull { candidateExt ->
                        File(dir, "$cleanName.$candidateExt").takeIf { it.exists() }
                    }
                }
            if (colliding.isNotEmpty() && !overwrite) {
                throw IllegalStateException("Drawable '@drawable/$cleanName' already exists and overwrite=false.")
            }
            colliding.forEach { it.delete() }

            val outFile = File(drawableNoDpi, "$cleanName.$ext")
            writeBitmapAtomically(outFile, scaled, cleanFormat)
            val relToRoot = outFile.relativeTo(summary.rootDir).path.replace('\\', '/')
            GeneratedInAppImageResult(
                projectName = summary.projectName,
                targetLocation = "drawable",
                resourceName = cleanName,
                relativePath = relToRoot,
                xmlReference = "@drawable/$cleanName",
                javaReference = "R.drawable.$cleanName",
                format = cleanFormat,
                width = scaled.width,
                height = scaled.height,
                fileSizeBytes = outFile.length(),
                overwritten = colliding.isNotEmpty()
            )
        }
    }

    suspend fun saveDownloadedAssetFile(
        sessionKey: String = DEFAULT_SESSION,
        explicitProjectName: String? = null,
        bytes: ByteArray,
        targetLocation: String = "raw",
        resourceName: String? = null,
        assetPath: String? = null,
        fileExtension: String,
        overwrite: Boolean = true
    ): DownloadedAssetResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (bytes.isEmpty()) throw IllegalArgumentException("Downloaded payload is empty.")
            val summary = getActiveConfig(sessionKey, explicitProjectName)
            codingProjectRepo.setActiveProject(sessionKey, summary.projectName)

            val loc = when (targetLocation.trim().lowercase()) {
                "raw", "" -> "raw"
                "drawable" -> "drawable"
                "font" -> "font"
                "assets", "asset" -> "assets"
                else -> throw IllegalArgumentException("Unsupported target_location '$targetLocation'. Use 'raw', 'drawable', 'font', or 'assets'.")
            }

            val blockedExts = setOf("dex", "jar", "so", "odex", "vdex", "art", "apk", "sh", "bat", "exe", "dll", "msi", "cmd", "ps1")
            val cleanExt = fileExtension.trim().lowercase().trimStart('.').replace(Regex("[^a-z0-9]"), "")

            if (loc == "assets") {
                val assetsDir = File(summary.rootDir, "app/src/main/assets").apply { mkdirs() }
                val fallbackBase = sanitizeAndroidResourceName(resourceName, defaultName = "asset_file", prefixIfDigit = "res_")
                val fallbackRel = if (cleanExt.isNotBlank()) "$fallbackBase.$cleanExt" else "$fallbackBase.bin"
                val rawAssetRel = assetPath?.trim()?.takeIf { it.isNotBlank() } ?: fallbackRel
                val normalizedRel = if (rawAssetRel.substringAfterLast('/').contains('.')) {
                    rawAssetRel
                } else if (cleanExt.isNotBlank()) {
                    "$rawAssetRel.$cleanExt"
                } else {
                    rawAssetRel
                }
                val relExt = normalizedRel.substringAfterLast('.', "").lowercase()
                if (SecurityGuards.isDisallowedExecutableArtifact(normalizedRel) || relExt in blockedExts) {
                    throw SecurityException("Disallowed executable file type in assets: .$relExt")
                }
                val outFile = SecurityGuards.resolveSafeWorkspaceFile(assetsDir, normalizedRel)
                    ?: throw SecurityException("Invalid or escaping asset_path: $normalizedRel")
                val existed = outFile.exists()
                if (existed && !overwrite) {
                    throw IllegalStateException("Asset '${outFile.relativeTo(summary.rootDir).path}' already exists and overwrite=false.")
                }
                outFile.parentFile?.mkdirs()
                writeBytesAtomically(outFile, bytes)
                val relToRoot = outFile.relativeTo(summary.rootDir).path.replace('\\', '/')
                val relToAssets = outFile.relativeTo(assetsDir).path.replace('\\', '/')
                return@withContext DownloadedAssetResult(
                    projectName = summary.projectName,
                    targetLocation = "assets",
                    resourceName = "",
                    relativePath = relToRoot,
                    xmlReference = "",
                    javaReference = "assets://$relToAssets",
                    fileSizeBytes = outFile.length(),
                    overwritten = existed
                )
            }

            if (cleanExt.isBlank()) {
                throw IllegalArgumentException("Could not determine a valid file extension for res/$loc.")
            }
            if (cleanExt in blockedExts) {
                throw SecurityException("Disallowed executable file extension: .$cleanExt")
            }
            when (loc) {
                "drawable" -> if (cleanExt !in setOf("png", "jpg", "jpeg", "webp", "gif", "xml")) {
                    throw IllegalArgumentException("Unsupported drawable extension '.$cleanExt'. Use png, jpg, webp, or xml (or use target_location='raw'/'assets').")
                }
                "font" -> if (cleanExt !in setOf("ttf", "otf", "ttc", "xml")) {
                    throw IllegalArgumentException("Unsupported font extension '.$cleanExt'. Use ttf, otf, ttc, or xml.")
                }
            }

            val defaultBase = when (loc) {
                "drawable" -> "img_downloaded"
                "font" -> "font_custom"
                else -> "raw_asset"
            }
            val cleanResName = sanitizeAndroidResourceName(resourceName, defaultName = defaultBase, prefixIfDigit = "res_")
            val resDir = File(summary.rootDir, "app/src/main/res").apply { mkdirs() }
            val targetSubdir = when (loc) {
                "drawable" -> File(resDir, "drawable-nodpi").apply { mkdirs() }
                "font" -> File(resDir, "font").apply { mkdirs() }
                else -> File(resDir, "raw").apply { mkdirs() }
            }

            val dirsToCheckCollision = if (loc == "drawable") {
                listOf(File(resDir, "drawable"), targetSubdir)
            } else {
                listOf(targetSubdir)
            }
            val existingCollisions = dirsToCheckCollision
                .filter { it.exists() && it.isDirectory }
                .flatMap { dir ->
                    dir.listFiles { f -> f.isFile && f.nameWithoutExtension == cleanResName }?.toList().orEmpty()
                }
            if (existingCollisions.isNotEmpty() && !overwrite) {
                throw IllegalStateException("Resource '@$loc/$cleanResName' already exists and overwrite=false.")
            }
            existingCollisions.forEach { it.delete() }

            val outFile = File(targetSubdir, "$cleanResName.$cleanExt")
            writeBytesAtomically(outFile, bytes)
            val relToRoot = outFile.relativeTo(summary.rootDir).path.replace('\\', '/')
            DownloadedAssetResult(
                projectName = summary.projectName,
                targetLocation = loc,
                resourceName = cleanResName,
                relativePath = relToRoot,
                xmlReference = "@$loc/$cleanResName",
                javaReference = "R.$loc.$cleanResName",
                fileSizeBytes = outFile.length(),
                overwritten = existingCollisions.isNotEmpty()
            )
        }
    }

    private fun writeBitmapAtomically(target: File, bitmap: Bitmap, format: String) {
        val parent = target.parentFile ?: throw IllegalStateException("Missing parent directory")
        parent.mkdirs()
        val tmp = File(parent, ".tmp_${target.name}_${System.nanoTime()}")
        try {
            FileOutputStream(tmp).use { fos ->
                val fmt = if (format == "jpeg") Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                val quality = if (format == "jpeg") 92 else 100
                if (!bitmap.compress(fmt, quality, fos)) {
                    throw IllegalStateException("Failed to encode bitmap as $format")
                }
                fos.fd.sync()
            }
            if (target.exists() && !target.delete()) {
                throw IllegalStateException("Failed to replace existing file: ${target.name}")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: throw IllegalStateException("Missing parent directory")
        parent.mkdirs()
        val tmp = File(parent, ".tmp_${target.name}_${System.nanoTime()}")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.fd.sync()
            }
            if (target.exists() && !target.delete()) {
                throw IllegalStateException("Failed to replace existing file: ${target.name}")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun scaleBitmapBounded(src: Bitmap, maxSide: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        if (w <= maxSide && h <= maxSide) return src
        val ratio = maxSide.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    private fun renderRoundedSquareIcon(src: Bitmap, sizePx: Int, cornerFraction: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scaled = Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val radius = sizePx * cornerFraction
        val path = Path().apply {
            addRoundRect(rect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        canvas.restore()
        return out
    }

    private fun renderCircleIcon(src: Bitmap, sizePx: Int): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scaled = Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        return out
    }

    private fun renderAdaptiveForeground(src: Bitmap, canvasPx: Int, safeZonePx: Int): Bitmap {
        val out = Bitmap.createBitmap(canvasPx, canvasPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val inner = Bitmap.createScaledBitmap(src, safeZonePx, safeZonePx, true)
        val inset = (canvasPx - safeZonePx) / 2f
        val rect = RectF(inset, inset, inset + safeZonePx, inset + safeZonePx)
        val corner = safeZonePx * 0.16f
        val path = Path().apply {
            addRoundRect(rect, corner, corner, Path.Direction.CW)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(inner, inset, inset, paint)
        canvas.restore()
        return out
    }

    private fun parseHexColorOrNull(raw: String?): Int? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = if (clean.startsWith("#")) clean else "#$clean"
        return runCatching { Color.parseColor(normalized) }.getOrNull()
    }

    private fun sampleEdgeBackgroundColor(bmp: Bitmap): Int {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return Color.rgb(16, 24, 40)
        val samples = listOf(
            0 to 0,
            w - 1 to 0,
            0 to h - 1,
            w - 1 to h - 1,
            w / 2 to 0,
            w / 2 to h - 1,
            0 to h / 2,
            w - 1 to h / 2
        )
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for ((x, y) in samples) {
            val px = bmp.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            if (Color.alpha(px) >= 128) {
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        return if (count == 0) {
            Color.rgb(16, 24, 40)
        } else {
            Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        }
    }

    private fun sanitizeGeneratedDrawableName(raw: String?): String =
        sanitizeAndroidResourceName(raw, defaultName = "ic_app_artwork", prefixIfDigit = "ic_")

    private fun sanitizeAndroidResourceName(
        raw: String?,
        defaultName: String,
        prefixIfDigit: String
    ): String {
        val rawTrimmed = raw?.trim().orEmpty()
        val withoutExt = rawTrimmed
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .let { token ->
                val dotIdx = token.lastIndexOf('.')
                if (dotIdx > 0 && dotIdx < token.length - 1) {
                    val maybeExt = token.substring(dotIdx + 1).lowercase()
                    if (maybeExt.length in 2..5 && maybeExt.all { it.isLetterOrDigit() }) {
                        token.substring(0, dotIdx)
                    } else token
                } else token
            }
        val base = withoutExt
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        val prefixed = when {
            base.isEmpty() -> defaultName
            base[0].isDigit() -> "$prefixIfDigit$base"
            else -> base
        }
        val reservedJava = setOf(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
            "class", "const", "continue", "default", "do", "double", "else", "enum",
            "extends", "final", "finally", "float", "for", "goto", "if", "implements",
            "import", "instanceof", "int", "interface", "long", "native", "new", "package",
            "private", "protected", "public", "return", "short", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws", "transient",
            "try", "void", "volatile", "while", "true", "false", "null"
        )
        return if (prefixed in reservedJava) "${prefixIfDigit}$prefixed" else prefixed
    }

    private fun sanitizePackageName(explicit: String?, projectName: String): String {
        val candidate = explicit?.trim().orEmpty()
        val pkgRegex = Regex("""^[a-zA-Z_][a-zA-Z0-9_]*(\.[a-zA-Z_][a-zA-Z0-9_]*)+$""")
        if (pkgRegex.matches(candidate)) return candidate
        val cleanSuffix = projectName.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .let { if (it.isEmpty() || it[0].isDigit()) "app$it" else it }
            .take(24)
        return "com.appagent.$cleanSuffix"
    }

    companion object {
        const val DEFAULT_SESSION = "app_agent_default"
    }
}
