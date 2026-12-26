package com.example.videoagent

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.ai.providers.SttTranscriptResult
import com.example.ai.providers.SttWord
import com.example.settings.AgentSettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class VideoAgentProjectManager(
    private val context: Context,
    private val analysisEngine: VideoAnalysisEngine = VideoAnalysisEngine()
) {
    private val assetsRootDir: File by lazy {
        File(context.filesDir, "video_agent_assets").apply { mkdirs() }
    }
    val musicAssetsDir: File by lazy {
        File(assetsRootDir, "music").apply { mkdirs() }
    }
    val overlayAssetsDir: File by lazy {
        File(assetsRootDir, "overlays").apply { mkdirs() }
    }
    val projectsRootDir: File by lazy {
        File(assetsRootDir, "projects").apply { mkdirs() }
    }

    private val _activeConversationId = MutableStateFlow("")
    val activeConversationId: StateFlow<String> = _activeConversationId.asStateFlow()

    private val _activeWorkspaceSummary = MutableStateFlow(VideoWorkspaceSummary())
    val activeWorkspaceSummary: StateFlow<VideoWorkspaceSummary> = _activeWorkspaceSummary.asStateFlow()

    private val _renderState = MutableStateFlow<VideoRenderState>(VideoRenderState.Idle)
    val renderState: StateFlow<VideoRenderState> = _renderState.asStateFlow()

    private val _offlineAssets = MutableStateFlow<List<OfflineVideoAsset>>(emptyList())
    val offlineAssets: StateFlow<List<OfflineVideoAsset>> = _offlineAssets.asStateFlow()

    private var lastSavedGalleryPath: String? = null
    private var lastPreviewFramePath: String? = null

    fun setRenderState(state: VideoRenderState) {
        _renderState.value = state
    }

    fun updatePreviewFramePath(path: String) {
        lastPreviewFramePath = path
        val current = _activeWorkspaceSummary.value
        _activeWorkspaceSummary.value = current.copy(latestPreviewFramePath = path)
    }

    fun projectDir(conversationId: String): File {
        val safeId = sanitizeId(conversationId.ifBlank { "default" })
        return File(projectsRootDir, safeId).apply { mkdirs() }
    }

    fun previewsDir(conversationId: String): File =
        File(projectDir(conversationId), "previews").apply { mkdirs() }

    fun exportsDir(conversationId: String): File =
        File(projectDir(conversationId), "exports").apply { mkdirs() }

    fun tempWavFile(conversationId: String, name: String): File =
        File(projectDir(conversationId), name)

    suspend fun bindConversation(conversationId: String, settings: AgentSettingsState? = null) {
        val clean = conversationId.trim()
        _activeConversationId.value = clean
        refreshOfflineAssets()
        if (clean.isBlank()) {
            _activeWorkspaceSummary.value = VideoWorkspaceSummary()
            _renderState.value = VideoRenderState.Idle
            return
        }
        val project = loadOrCreateProject(clean, settings)
        lastPreviewFramePath = findLatestPreviewFrame(clean)
        publishSummary(project)
    }

    suspend fun loadOrCreateProject(
        conversationId: String,
        settings: AgentSettingsState? = null
    ): VideoTimelineProject = withContext(Dispatchers.IO) {
        val dir = projectDir(conversationId)
        val file = File(dir, "timeline.json")
        if (file.exists()) {
            val parsed = runCatching { VideoTimelineProject.fromJsonString(file.readText()) }.getOrNull()
            if (parsed != null) return@withContext parsed
        }
        val initial = VideoTimelineProject(
            projectId = "vp_${UUID.randomUUID().toString().take(8)}",
            conversationId = conversationId,
            exportResolution = settings?.videoAgentDefaultResolution ?: "1080p",
            subtitleStyle = SubtitleStylePreset.fromString(settings?.videoAgentDefaultSubtitleStyle),
            audioMix = AudioMixConfig(
                autoDuckOnSpeech = settings?.videoAgentDefaultAutoDucking ?: true
            )
        )
        saveProjectInternal(initial)
        initial
    }

    suspend fun saveProject(project: VideoTimelineProject): VideoTimelineProject = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        saveProjectInternal(updated)
        if (updated.conversationId == _activeConversationId.value) {
            publishSummary(updated)
        }
        updated
    }

    private fun saveProjectInternal(project: VideoTimelineProject) {
        val file = File(projectDir(project.conversationId), "timeline.json")
        file.parentFile?.mkdirs()
        file.writeText(project.toJsonString())
    }

    suspend fun deleteProjectData(conversationId: String) = withContext(Dispatchers.IO) {
        runCatching { projectDir(conversationId).deleteRecursively() }
        if (_activeConversationId.value == conversationId) {
            _activeWorkspaceSummary.value = VideoWorkspaceSummary()
            _renderState.value = VideoRenderState.Idle
        }
    }

    suspend fun importVideoFromUri(
        conversationId: String,
        uri: Uri,
        settings: AgentSettingsState? = null
    ): Result<VideoTimelineProject> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(projectDir(conversationId), "sources").apply { mkdirs() }
            val displayName = queryDisplayName(uri) ?: "source_${System.currentTimeMillis()}.mp4"
            val ext = displayName.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
            val safeName = "src_${System.currentTimeMillis()}.$ext"
            val destFile = File(dir, safeName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Cannot read selected video stream.")

            if (!destFile.exists() || destFile.length() == 0L) {
                error("Imported video file is empty.")
            }
            val probe = analysisEngine.probeVideoMetadata(destFile)
            if (probe.durationMs <= 0L) {
                destFile.delete()
                error("Selected file has zero or unsupported video duration.")
            }

            // Remove old transcript & previews when replacing primary source video
            File(projectDir(conversationId), "transcript.json").delete()
            lastSavedGalleryPath = null
            lastPreviewFramePath = null

            val base = loadOrCreateProject(conversationId, settings)
            val clip = VideoSourceClip(
                fileName = displayName,
                filePath = destFile.absolutePath,
                durationMs = probe.durationMs,
                width = probe.width,
                height = probe.height,
                rotationDegrees = probe.rotationDegrees,
                hasAudio = probe.hasAudio,
                trimStartMs = 0L,
                trimEndMs = probe.durationMs
            )
            val resetProject = VideoTimelineProject(
                projectId = base.projectId,
                conversationId = conversationId,
                sourceClip = clip,
                exportResolution = settings?.videoAgentDefaultResolution ?: base.exportResolution,
                subtitleStyle = settings?.videoAgentDefaultSubtitleStyle?.let {
                    SubtitleStylePreset.fromString(it)
                } ?: base.subtitleStyle,
                audioMix = AudioMixConfig(
                    autoDuckOnSpeech = settings?.videoAgentDefaultAutoDucking ?: base.audioMix.autoDuckOnSpeech
                )
            )
            saveProjectInternal(resetProject)
            _renderState.value = VideoRenderState.Idle
            if (conversationId == _activeConversationId.value) {
                publishSummary(resetProject)
            }
            resetProject
        }
    }

    suspend fun importAudioAssetFromUri(
        uri: Uri,
        titleOverride: String? = null
    ): Result<OfflineVideoAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "track_${System.currentTimeMillis()}.mp3"
            val ext = originalName.substringAfterLast('.', "mp3").lowercase().ifBlank { "mp3" }
            val assetId = "aud_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = "${assetId}.${ext}"
            val destFile = File(musicAssetsDir, safeFileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Cannot read selected audio stream.")
            if (!destFile.exists() || destFile.length() == 0L) error("Selected audio file is empty.")

            val durationMs = analysisEngine.probeAudioDurationMs(destFile)
            val mime = context.contentResolver.getType(uri) ?: guessAudioMime(ext)
            val title = titleOverride?.trim()?.takeIf { it.isNotBlank() }
                ?: originalName.substringBeforeLast('.').ifBlank { "Music Track" }
            val asset = OfflineVideoAsset(
                id = assetId,
                type = OfflineAssetType.MUSIC,
                title = title,
                fileName = safeFileName,
                filePath = destFile.absolutePath,
                mimeType = mime,
                sizeBytes = destFile.length(),
                durationMs = durationMs
            )
            saveAssetMetadata(asset)
            refreshOfflineAssets()
            asset
        }
    }

    suspend fun saveDownloadedAudioAsset(
        bytes: ByteArray,
        extension: String,
        title: String,
        sourceUrl: String
    ): OfflineVideoAsset = withContext(Dispatchers.IO) {
        val ext = extension.lowercase().trimStart('.').ifBlank { "mp3" }
        val assetId = "aud_${UUID.randomUUID().toString().take(8)}"
        val safeFileName = "${assetId}.$ext"
        val destFile = File(musicAssetsDir, safeFileName)
        destFile.writeBytes(bytes)
        val durationMs = analysisEngine.probeAudioDurationMs(destFile)
        val asset = OfflineVideoAsset(
            id = assetId,
            type = OfflineAssetType.MUSIC,
            title = title.trim().ifBlank { "Downloaded Audio" },
            fileName = safeFileName,
            filePath = destFile.absolutePath,
            mimeType = guessAudioMime(ext),
            sizeBytes = destFile.length(),
            durationMs = durationMs,
            sourceUrl = sourceUrl
        )
        saveAssetMetadata(asset)
        refreshOfflineAssets()
        asset
    }

    suspend fun saveGeneratedOverlayAsset(
        bytes: ByteArray,
        title: String,
        promptUsed: String
    ): OfflineVideoAsset = withContext(Dispatchers.IO) {
        val assetId = "ovl_${UUID.randomUUID().toString().take(8)}"
        val safeFileName = "${assetId}.png"
        val destFile = File(overlayAssetsDir, safeFileName)
        destFile.writeBytes(bytes)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(destFile.absolutePath, bounds)
        val asset = OfflineVideoAsset(
            id = assetId,
            type = OfflineAssetType.OVERLAY_IMAGE,
            title = title.trim().ifBlank { "Generated Graphic" },
            fileName = safeFileName,
            filePath = destFile.absolutePath,
            mimeType = "image/png",
            sizeBytes = destFile.length(),
            width = bounds.outWidth.coerceAtLeast(0),
            height = bounds.outHeight.coerceAtLeast(0),
            promptUsed = promptUsed
        )
        saveAssetMetadata(asset)
        refreshOfflineAssets()
        asset
    }

    suspend fun saveDownloadedOverlayImageAsset(
        bytes: ByteArray,
        extension: String,
        title: String,
        sourceUrl: String,
        attribution: String = ""
    ): OfflineVideoAsset = withContext(Dispatchers.IO) {
        val safeExt = extension.lowercase().trim().let {
            if (it in setOf("png", "jpg", "jpeg", "webp")) if (it == "jpeg") "jpg" else it else "png"
        }
        val assetId = "img_${UUID.randomUUID().toString().take(8)}"
        val safeFileName = "${assetId}.$safeExt"
        val destFile = File(overlayAssetsDir, safeFileName)
        destFile.writeBytes(bytes)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(destFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            runCatching { destFile.delete() }
            throw IllegalArgumentException("Downloaded bytes could not be decoded as a valid image (.$safeExt).")
        }
        val mime = when (safeExt) {
            "jpg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "image/png"
        }
        val asset = OfflineVideoAsset(
            id = assetId,
            type = OfflineAssetType.OVERLAY_IMAGE,
            title = title.trim().ifBlank { "Web Image" },
            fileName = safeFileName,
            filePath = destFile.absolutePath,
            mimeType = mime,
            sizeBytes = destFile.length(),
            width = bounds.outWidth.coerceAtLeast(0),
            height = bounds.outHeight.coerceAtLeast(0),
            sourceUrl = sourceUrl,
            promptUsed = attribution.trim()
        )
        saveAssetMetadata(asset)
        refreshOfflineAssets()
        asset
    }

    suspend fun listOfflineAssets(typeFilter: OfflineAssetType? = null): List<OfflineVideoAsset> =
        withContext(Dispatchers.IO) {
            val all = loadAllAssetsFromDisk()
            _offlineAssets.value = all
            if (typeFilter == null) all else all.filter { it.type == typeFilter }
        }

    suspend fun findOfflineAsset(assetIdOrName: String, expectedType: OfflineAssetType? = null): OfflineVideoAsset? {
        val needle = assetIdOrName.trim()
        if (needle.isBlank()) return null
        val all = listOfflineAssets(expectedType)
        return all.firstOrNull { it.id == needle }
            ?: all.firstOrNull { it.fileName.equals(needle, ignoreCase = true) }
            ?: all.firstOrNull { it.title.equals(needle, ignoreCase = true) }
            ?: all.firstOrNull { it.title.contains(needle, ignoreCase = true) }
    }

    suspend fun deleteOfflineAsset(assetId: String) = withContext(Dispatchers.IO) {
        val target = loadAllAssetsFromDisk().firstOrNull { it.id == assetId } ?: return@withContext
        val file = File(target.filePath)
        runCatching { file.delete() }
        runCatching { File("${file.absolutePath}.meta.json").delete() }
        refreshOfflineAssets()
    }

    suspend fun saveTranscript(conversationId: String, transcript: SttTranscriptResult) = withContext(Dispatchers.IO) {
        val root = JSONObject()
            .put("language", transcript.language)
            .put("fullText", transcript.fullText)
            .put("durationMs", transcript.durationMs)
            .put("serviceId", transcript.serviceId)
            .put("serviceName", transcript.serviceName)
            .put("modelId", transcript.modelId)
            .put("segments", JSONArray().apply {
                transcript.segments.forEach { seg ->
                    put(
                        JSONObject()
                            .put("index", seg.index)
                            .put("startMs", seg.startMs)
                            .put("endMs", seg.endMs)
                            .put("text", seg.text)
                            .put("words", JSONArray().apply {
                                seg.words.forEach { w ->
                                    put(JSONObject().put("word", w.word).put("startMs", w.startMs).put("endMs", w.endMs))
                                }
                            })
                    )
                }
            })
        File(projectDir(conversationId), "transcript.json").writeText(root.toString(2))
        val project = loadOrCreateProject(conversationId)
        if (conversationId == _activeConversationId.value) {
            publishSummary(project)
        }
    }

    suspend fun loadTranscript(conversationId: String): SttTranscriptResult? = withContext(Dispatchers.IO) {
        val file = File(projectDir(conversationId), "transcript.json")
        if (!file.exists()) return@withContext null
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return@withContext null
        val segArr = root.optJSONArray("segments") ?: JSONArray()
        val segments = buildList {
            for (i in 0 until segArr.length()) {
                val obj = segArr.optJSONObject(i) ?: continue
                val wArr = obj.optJSONArray("words")
                val words = buildList {
                    if (wArr != null) {
                        for (j in 0 until wArr.length()) {
                            val w = wArr.optJSONObject(j) ?: continue
                            add(
                                SttWord(
                                    word = w.optString("word", ""),
                                    startMs = w.optLong("startMs", 0L),
                                    endMs = w.optLong("endMs", 0L)
                                )
                            )
                        }
                    }
                }
                add(
                    com.example.ai.providers.SttSegment(
                        index = obj.optInt("index", i),
                        startMs = obj.optLong("startMs", 0L),
                        endMs = obj.optLong("endMs", 0L),
                        text = obj.optString("text", ""),
                        words = words
                    )
                )
            }
        }
        SttTranscriptResult(
            language = root.optString("language", "auto"),
            fullText = root.optString("fullText", ""),
            durationMs = root.optLong("durationMs", 0L),
            segments = segments,
            serviceId = root.optString("serviceId", ""),
            serviceName = root.optString("serviceName", ""),
            modelId = root.optString("modelId", "")
        )
    }

    suspend fun saveRenderedVideoToGallery(renderedFile: File, displayNamePrefix: String = "AgentVideo"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!renderedFile.exists() || renderedFile.length() == 0L) {
                    error("Rendered video file not found.")
                }
                val fileName = "${displayNamePrefix}_${System.currentTimeMillis()}.mp4"
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MyPersonalAgent")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create MediaStore video entry.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(renderedFile).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: error("Failed to open gallery output stream.")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val publish = ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        resolver.update(uri, publish, null, null)
                    }
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                val pathLabel = "Movies/MyPersonalAgent/$fileName"
                lastSavedGalleryPath = pathLabel
                val convId = _activeConversationId.value
                if (convId.isNotBlank()) {
                    publishSummary(loadOrCreateProject(convId))
                }
                pathLabel
            }
        }

    fun buildShareIntent(renderedFile: File): Intent? {
        if (!renderedFile.exists()) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            renderedFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun refreshOfflineAssets() = withContext(Dispatchers.IO) {
        _offlineAssets.value = loadAllAssetsFromDisk()
    }

    private fun saveAssetMetadata(asset: OfflineVideoAsset) {
        val metaFile = File("${asset.filePath}.meta.json")
        metaFile.writeText(asset.toJson().toString(2))
    }

    private fun loadAllAssetsFromDisk(): List<OfflineVideoAsset> {
        val list = mutableListOf<OfflineVideoAsset>()
        list += loadDirAssets(musicAssetsDir, OfflineAssetType.MUSIC)
        list += loadDirAssets(overlayAssetsDir, OfflineAssetType.OVERLAY_IMAGE)
        return list.sortedByDescending { it.createdAt }
    }

    private fun loadDirAssets(dir: File, defaultType: OfflineAssetType): List<OfflineVideoAsset> {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".meta.json") }.orEmpty()
        return files.mapNotNull { f ->
            val metaFile = File("${f.absolutePath}.meta.json")
            val parsed = if (metaFile.exists()) {
                runCatching { OfflineVideoAsset.fromJson(JSONObject(metaFile.readText())) }.getOrNull()
            } else null
            parsed ?: OfflineVideoAsset(
                id = f.nameWithoutExtension,
                type = defaultType,
                title = f.nameWithoutExtension,
                fileName = f.name,
                filePath = f.absolutePath,
                mimeType = if (defaultType == OfflineAssetType.MUSIC) guessAudioMime(f.extension) else "image/png",
                sizeBytes = f.length(),
                createdAt = f.lastModified()
            )
        }
    }

    private fun publishSummary(project: VideoTimelineProject) {
        val hasTranscript = File(projectDir(project.conversationId), "transcript.json").exists()
        val renderedExists = project.lastRenderedPath?.let { File(it).exists() } == true
        val outputDur = project.computeOutputDurationMs()
        _activeWorkspaceSummary.value = VideoWorkspaceSummary(
            conversationId = project.conversationId,
            hasSourceVideo = project.sourceClip != null && File(project.sourceClip.filePath).exists(),
            sourceFileName = project.sourceClip?.fileName.orEmpty(),
            sourceFilePath = project.sourceClip?.filePath.orEmpty(),
            sourceDurationMs = project.sourceClip?.durationMs ?: 0L,
            outputDurationMs = outputDur,
            sourceWidth = project.sourceClip?.width ?: 0,
            sourceHeight = project.sourceClip?.height ?: 0,
            cutsCount = project.cuts.size,
            speedSegmentsCount = project.speedSegments.size,
            subtitlesCount = project.subtitles.size,
            imageOverlaysCount = project.imageOverlays.size,
            textCalloutsCount = project.textCallouts.size,
            iconOverlaysCount = project.iconOverlays.size,
            vfxOverlaysCount = project.vfxOverlays.size,
            sfxCuesCount = project.sfxCues.size,
            cameraMovesCount = project.cameraMoves.size,
            transitionsCount = project.transitions.size,
            countersCount = project.counters.size,
            chartsCount = project.charts.size,
            shapesCount = project.shapes.size,
            kineticTextsCount = project.kineticTexts.size,
            colorTheme = project.colorTheme,
            aspectRatio = project.aspectRatio,
            autoReframeEnabled = project.autoReframe.enabled,
            reframeKeyframesCount = project.reframeKeyframes.size,
            colorPreset = project.colorGrade.preset,
            musicTitle = project.audioMix.musicTitle,
            renderedOutputPath = if (renderedExists) project.lastRenderedPath else null,
            latestPreviewFramePath = lastPreviewFramePath?.takeIf { File(it).exists() },
            transcriptAvailable = hasTranscript,
            savedToGalleryPath = lastSavedGalleryPath,
            agentVersion = project.agentVersion,
            contentKind = project.contentKind,
            sceneModeSegmentsCount = project.sceneModeSegments.size,
            freezeFramesCount = project.freezeFrames.size,
            spotlightsCount = project.spotlights.size
        )
    }

    private fun findLatestPreviewFrame(conversationId: String): String? {
        return previewsDir(conversationId).listFiles()
            ?.filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
            ?.maxByOrNull { it.lastModified() }
            ?.absolutePath
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)

    private fun guessAudioMime(ext: String): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        else -> "audio/mpeg"
    }
}
