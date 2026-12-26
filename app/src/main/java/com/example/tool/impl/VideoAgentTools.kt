package com.example.tool.impl

import com.example.ai.providers.ImageGenerationRepository
import com.example.ai.providers.SttRepository
import com.example.ai.providers.VisionAnalysisRepository
import com.example.security.SecurityGuards
import com.example.settings.SettingsPreferencesRepository
import com.example.tool.engine.AgentTool
import com.example.tool.engine.RiskLevel
import com.example.tool.engine.ToolCategory
import com.example.tool.engine.ToolExecutionContext
import com.example.tool.engine.ToolExecutionOutput
import com.example.tool.engine.ToolExecutionType
import com.example.tool.engine.ToolManifest
import com.example.tool.engine.VerificationStrategy
import com.example.videoagent.AnimatedChartItem
import com.example.videoagent.AnimatedCounterItem
import com.example.videoagent.AnimationPreset
import com.example.videoagent.AspectRatioPreset
import com.example.videoagent.CalloutFrameStyle
import com.example.videoagent.CalloutStateStamp
import com.example.videoagent.CameraMoveItem
import com.example.videoagent.CameraMoveType
import com.example.videoagent.ChartCardStyle
import com.example.videoagent.ChartType
import com.example.videoagent.ColorFilterPreset
import com.example.videoagent.CutRange
import com.example.videoagent.DrawOnShapeItem
import com.example.videoagent.DrawOnShapeType
import com.example.videoagent.FreezeAudioMode
import com.example.videoagent.FreezeFrameSegment
import com.example.videoagent.GridFrameTileHint
import com.example.videoagent.KineticTextItem
import com.example.videoagent.KineticTextMode
import com.example.videoagent.IconBackdropShape
import com.example.videoagent.IconOverlayItem
import com.example.videoagent.ImageOverlayItem
import com.example.videoagent.OfflineAssetType
import com.example.videoagent.OverlayDepthLayer
import com.example.videoagent.OverlayKeyframe
import com.example.videoagent.PoseFrameAnalysis
import com.example.videoagent.ProgressBarConfig
import com.example.videoagent.ReframeKeyframe
import com.example.videoagent.SceneModeSegment
import com.example.videoagent.SfxCueItem
import com.example.videoagent.SfxType
import com.example.videoagent.SpeedSegment
import com.example.videoagent.SpotlightOverlayItem
import com.example.videoagent.SubtitleSegment
import com.example.videoagent.SubtitleStylePreset
import com.example.videoagent.SubtitleTimingHelpers
import com.example.videoagent.SubtitleWordTiming
import com.example.videoagent.TextCalloutItem
import com.example.videoagent.TimedFaceBox
import com.example.videoagent.TimelineAnchorSpace
import com.example.videoagent.TransitionBackdropStyle
import com.example.videoagent.TransitionCueItem
import com.example.videoagent.TransitionMood
import com.example.videoagent.TransitionType
import com.example.videoagent.VfxEffectType
import com.example.videoagent.VfxOverlayItem
import com.example.videoagent.VIDEO_AGENT_VERSION
import com.example.videoagent.VideoAgentProjectManager
import com.example.videoagent.VideoAnalysisEngine
import com.example.videoagent.VideoAudioSignalHelpers
import com.example.videoagent.VideoAutoReframeSolver
import com.example.videoagent.VideoColorHarmony
import com.example.videoagent.VideoColorThemePreset
import com.example.videoagent.ImageFitMode
import com.example.videoagent.ImageFramePreset
import com.example.videoagent.VideoWebMediaClient
import com.example.videoagent.VideoContentKind
import com.example.videoagent.VideoEditMacros
import com.example.videoagent.VideoEditingPlaybookRepository
import com.example.videoagent.VideoRenderEngine
import com.example.videoagent.VideoRenderState
import com.example.videoagent.VideoTimelineProject
import com.example.videoagent.VideoTimelineQualityChecks
import com.example.videoagent.VideoVisionGridHelpers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

val VIDEO_AGENT_ONLY_TOOL_IDS = setOf(
    "video_inspect_project",
    "video_transcribe_audio",
    "video_read_editing_playbook",
    "video_analyze_scenes",
    "video_analyze_frames_vision",
    "video_list_graphic_assets",
    "video_edit_timeline",
    "video_preview_frame",
    "video_generate_overlay_image",
    "video_search_images",
    "video_download_image_asset",
    "video_fetch_brand_icon",
    "video_download_audio_asset",
    "video_list_saved_assets",
    "video_render_export"
)

val VIDEO_AGENT_WEB_TOOL_IDS = setOf(
    "web_search",
    "extract_page_content",
    "search_within_page"
)

val VIDEO_AGENT_ALLOWED_TOOL_IDS: Set<String> =
    VIDEO_AGENT_ONLY_TOOL_IDS + VIDEO_AGENT_WEB_TOOL_IDS

private fun vidSchema(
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

private fun vidStr(desc: String) = JSONObject().put("type", "string").put("description", desc)
private fun vidInt(desc: String) = JSONObject().put("type", "integer").put("description", desc)
private fun vidNum(desc: String) = JSONObject().put("type", "number").put("description", desc)
private fun vidBool(desc: String) = JSONObject().put("type", "boolean").put("description", desc)
private fun vidArr(desc: String, itemObj: JSONObject) = JSONObject()
    .put("type", "array")
    .put("description", desc)
    .put("items", itemObj)

private fun vidFail(context: ToolExecutionContext, userMsg: String, err: String): ToolExecutionOutput =
    ToolExecutionOutput(
        callId = context.executionId,
        executionId = context.executionId,
        success = false,
        structuredJson = JSONObject().put("error", err),
        summaryForUser = userMsg,
        summaryForModel = err,
        errorMessage = err
    )

fun buildVideoAgentTools(
    projectManager: VideoAgentProjectManager,
    analysisEngine: VideoAnalysisEngine,
    renderEngine: VideoRenderEngine,
    sttRepository: SttRepository,
    imageGenRepository: ImageGenerationRepository? = null,
    settingsRepo: SettingsPreferencesRepository? = null,
    visionRepository: VisionAnalysisRepository? = null,
    playbookRepository: VideoEditingPlaybookRepository? = null
): List<AgentTool> = listOf(

    // 1. Inspect project metadata, timeline, silence peaks & transcript
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_inspect_project",
            displayName = "Inspect Video Project",
            description = "Inspects the active Video Agent project: source video metadata (duration, width, height, audio), current timeline edits (cuts, speeds, subtitles, overlays, callouts, color, music), cached transcript status, and optional audio silence/peak analysis.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "include_audio_analysis" to vidBool("If true, runs fast PCM RMS energy analysis to report silence intervals and beat/energy peak timestamps (default true).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val settings = settingsRepo?.settingsFlow?.firstOrNull()
            val project = projectManager.loadOrCreateProject(convId, settings)
            val clip = project.sourceClip
                ?: return vidFail(
                    context,
                    "No source video uploaded yet.",
                    "No video has been attached to this Video Agent chat yet. Ask the user to attach or upload a video using the Pick Video button."
                )
            val srcFile = File(clip.filePath)
            if (!srcFile.exists()) {
                return vidFail(context, "Source video missing on disk", "Source video file missing at ${clip.filePath}")
            }

            val includeAudio = args.optBoolean("include_audio_analysis", true)
            val audioSummary = if (includeAudio && clip.hasAudio) {
                analysisEngine.analyzeAudioSummaryStreaming(srcFile, projectManager.projectDir(convId))
            } else null

            val transcript = projectManager.loadTranscript(convId)
            val sttConfigured = sttRepository.hasConfiguredSttService()
            val visionConfigured = visionRepository?.hasConfiguredVisionService() == true
            val playbooks = playbookRepository?.listPlaybooks().orEmpty()
            val out = JSONObject()
                .put("conversation_id", convId)
                .put("stt_configured", sttConfigured)
                .put("vision_service_configured", visionConfigured)
                .put("available_playbooks", JSONArray().apply {
                    playbooks.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("best_for", it.bestFor)) }
                })
                .put("source_video", clip.toJson())
                .put("output_duration_ms", project.computeOutputDurationMs())
                .put("aspect_ratio", project.aspectRatio.name)
                .put("export_resolution", project.exportResolution)
                .put("subtitle_style", project.subtitleStyle.name)
                .put("color_theme", project.colorTheme.name)
                .put("progress_bar", project.progressBar.toJson().put("effective_color_hex", VideoColorHarmony.resolveProgressBarColor(project)))
                .put("color_grade", project.colorGrade.toJson())
                .put("audio_mix", project.audioMix.toJson())
                .put("cuts_count", project.cuts.size)
                .put("speed_segments_count", project.speedSegments.size)
                .put("subtitles_count", project.subtitles.size)
                .put("image_overlays_count", project.imageOverlays.size)
                .put("text_callouts_count", project.textCallouts.size)
                .put("icon_overlays_count", project.iconOverlays.size)
                .put("vfx_overlays_count", project.vfxOverlays.size)
                .put("sfx_cues_count", project.sfxCues.size)
                .put("camera_moves_count", project.cameraMoves.size)
                .put("transitions_count", project.transitions.size)
                .put("counters_count", project.counters.size)
                .put("charts_count", project.charts.size)
                .put("shapes_count", project.shapes.size)
                .put("kinetic_texts_count", project.kineticTexts.size)
                .put("entity_memory", project.entityMemory.toJson())
                .put("agent_version", VIDEO_AGENT_VERSION)
                .put("content_kind", project.contentKind.name)
                .put("scene_mode_segments", JSONArray().apply {
                    project.sceneModeSegments.forEach { put(it.toJson()) }
                })
                .put("freeze_frames_count", project.freezeFrames.size)
                .put("spotlights_count", project.spotlights.size)
                .put("has_behind_subject_overlay", project.hasAnyBehindSubjectOverlay())
                .put("known_face_boxes_count", project.knownFaceBoxes.size)
                .put("quality_issues", JSONArray().apply {
                    VideoTimelineQualityChecks.auditTimeline(project).forEach { put(it.toJson()) }
                })
                .put("has_transcript", transcript != null)
                .put("last_rendered_path", project.lastRenderedPath ?: JSONObject.NULL)

            if (transcript != null) {
                out.put("transcript_language", transcript.language)
                    .put("transcript_segments_count", transcript.segments.size)
                    .put("transcript_preview", transcript.fullText.take(400))
            }
            if (audioSummary != null) {
                val silArr = JSONArray().apply {
                    audioSummary.silenceIntervals.forEach { s ->
                        put(JSONObject().put("start_ms", s.startMs).put("end_ms", s.endMs).put("duration_ms", s.durationMs))
                    }
                }
                val peaksArr = JSONArray().apply { audioSummary.peakMomentsMs.forEach { put(it) } }
                val beatsArr = JSONArray().apply { audioSummary.beatMomentsMs.forEach { put(it) } }
                val energyArr = JSONArray().apply {
                    audioSummary.energySegments.forEach { seg ->
                        put(
                            JSONObject()
                                .put("start_ms", seg.startMs)
                                .put("end_ms", seg.endMs)
                                .put("average_rms", seg.averageRms.toDouble())
                                .put("level", seg.level)
                        )
                    }
                }
                out.put("silence_intervals", silArr)
                out.put("audio_peak_moments_ms", peaksArr)
                out.put("estimated_bpm", audioSummary.estimatedBpm)
                out.put("beat_moments_ms", beatsArr)
                out.put("energy_segments", energyArr)
            }

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Inspected '${clip.fileName}' (${clip.durationMs / 1000}s, ${clip.width}x${clip.height})",
                summaryForModel = out.toString(),
                targetPathOrScope = clip.filePath
            )
        }
    },

    // 2. Transcribe speech audio via configured STT provider (HARD-GATED)
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_transcribe_audio",
            displayName = "Transcribe Video Audio (STT)",
            description = "Extracts the video's spoken audio and transcribes it using the user's configured Speech-to-Text (STT) provider with exact millisecond timestamps and silence gaps for subtitles and jump-cuts.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.AI_MODEL,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 180_000L,
            inputSchema = vidSchema(
                mapOf(
                    "language_hint" to vidStr("Optional ISO language code (e.g., 'fa' for Persian, 'en' for English, 'ar' for Arabic) or empty for auto-detect."),
                    "prompt_hint" to vidStr("Optional domain terms or speaker names to improve transcription spelling."),
                    "force_refresh" to vidBool("If true, ignores cached transcript and re-runs STT (default false).")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            if (!sttRepository.hasConfiguredSttService()) {
                return vidFail(
                    context,
                    "Speech-to-Text provider not configured.",
                    "STT provider is required before video editing or transcription can run. Instruct the user to add an STT API key in Settings -> AI Providers -> Speech-to-Text."
                )
            }
            val project = projectManager.loadOrCreateProject(convId)
            val clip = project.sourceClip
                ?: return vidFail(context, "No video attached.", "No source video attached to this conversation.")
            val srcFile = File(clip.filePath)
            if (!srcFile.exists()) return vidFail(context, "Video missing on disk.", "Source video file missing.")
            if (!clip.hasAudio) return vidFail(context, "Video has no audio track.", "The uploaded video has no audio track to transcribe.")

            val forceRefresh = args.optBoolean("force_refresh", false)
            if (!forceRefresh) {
                val cached = projectManager.loadTranscript(convId)
                if (cached != null && cached.segments.isNotEmpty()) {
                    val cachedJson = transcriptToJson(cached, null)
                    return ToolExecutionOutput(
                        callId = context.executionId,
                        executionId = context.executionId,
                        success = true,
                        structuredJson = cachedJson,
                        summaryForUser = "Loaded cached STT transcript (${cached.segments.size} segments, ${cached.language})",
                        summaryForModel = cachedJson.toString(),
                        targetPathOrScope = convId,
                        evidenceJson = JSONObject().put("cached", true).put("segments", cached.segments.size)
                    )
                }
            }

            val wavFile = projectManager.tempWavFile(convId, "stt_extract.wav")
            return try {
                val (extractedOk, audioSummary) = analysisEngine.extractAudioWavForStt(srcFile, wavFile)
                if (!extractedOk || !wavFile.exists()) {
                    return vidFail(context, "Audio extraction failed.", "Could not decode audio track from video.")
                }
                val sttResult = sttRepository.transcribeAudioFile(
                    audioFile = wavFile,
                    languageHint = args.optString("language_hint").takeIf { it.isNotBlank() },
                    promptHint = args.optString("prompt_hint").takeIf { it.isNotBlank() },
                    fallbackDurationMs = clip.durationMs
                ).getOrElse { err ->
                    return vidFail(context, "STT failed: ${err.message}", err.message ?: "STT transcription failed")
                }

                projectManager.saveTranscript(convId, sttResult)
                val outJson = transcriptToJson(sttResult, audioSummary)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = outJson,
                    summaryForUser = "Transcribed ${sttResult.segments.size} timestamped segments (${sttResult.language}) via ${sttResult.serviceName}",
                    summaryForModel = outJson.toString(),
                    targetPathOrScope = convId,
                    evidenceJson = JSONObject()
                        .put("service", sttResult.serviceName)
                        .put("model", sttResult.modelId)
                        .put("segments", sttResult.segments.size)
                )
            } finally {
                runCatching { wavFile.delete() }
            }
        }

        private fun transcriptToJson(
            transcript: com.example.ai.providers.SttTranscriptResult,
            audioSummary: com.example.videoagent.AudioAnalysisSummary?
        ): JSONObject {
            val segArr = JSONArray().apply {
                transcript.segments.forEach { s ->
                    put(
                        JSONObject()
                            .put("index", s.index)
                            .put("start_ms", s.startMs)
                            .put("end_ms", s.endMs)
                            .put("text", s.text)
                            .put("word_count", s.words.size)
                    )
                }
            }
            val totalWordTimings = transcript.segments.sumOf { it.words.size }
            val out = JSONObject()
                .put("language", transcript.language)
                .put("duration_ms", transcript.durationMs)
                .put("service", transcript.serviceName)
                .put("model", transcript.modelId)
                .put("full_text", transcript.fullText)
                .put("segments_count", transcript.segments.size)
                .put("has_word_timestamps", totalWordTimings > 0)
                .put("word_timestamps_count", totalWordTimings)
                .put("segments", segArr)
            if (audioSummary != null) {
                val silArr = JSONArray().apply {
                    audioSummary.silenceIntervals.forEach { s ->
                        put(JSONObject().put("start_ms", s.startMs).put("end_ms", s.endMs).put("duration_ms", s.durationMs))
                    }
                }
                out.put("silence_intervals", silArr)
                out.put("audio_peak_moments_ms", JSONArray().apply { audioSummary.peakMomentsMs.forEach { put(it) } })
            }
            return out
        }
    },

    // 3. ML Kit Face Detection & Safe Overlay Zones
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_analyze_scenes",
            displayName = "Analyze Scenes & Faces (ML Kit)",
            description = "Runs on-device ML Kit Face Detection across sampled keyframes to return normalized speaker face bounding boxes, safe non-overlapping graphic zones (x_fraction, y_fraction), and recommended subtitle vertical position.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            inputSchema = vidSchema(
                mapOf(
                    "sample_count" to vidInt("Number of keyframes to sample evenly across the video (1..12, default 6)."),
                    "apply_auto_reframe" to vidBool("If true, builds smoothed cut-aware face-tracking reframe keyframes from detected faces and saves them to the project timeline with auto_reframe enabled.")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val project = projectManager.loadOrCreateProject(convId)
            val clip = project.sourceClip ?: return vidFail(context, "No source video.", "No source video attached.")
            val srcFile = File(clip.filePath)
            if (!srcFile.exists()) return vidFail(context, "Source video missing.", "Source video file missing.")

            val samples = args.optInt("sample_count", 6).coerceIn(1, 12)
            val applyAutoReframe = args.optBoolean("apply_auto_reframe", false)
            val analyses = analysisEngine.analyzeScenesWithMlKit(srcFile, samples)
            val reframeKeyframes = VideoAutoReframeSolver.buildKeyframesFromScenes(analyses)
            // Persist coarse face boxes on the timeline so quality audits catch FACE_OVERLAP reliably
            val halfSpanMs = ((clip.durationMs / max(1, analyses.size)) / 2L).coerceAtLeast(450L)
            val detectedFaceWindows = analyses.flatMap { kf ->
                kf.faces.map { box ->
                    TimedFaceBox(
                        startMs = (kf.timestampMs - halfSpanMs).coerceAtLeast(0L),
                        endMs = (kf.timestampMs + halfSpanMs).coerceAtMost(clip.durationMs.coerceAtLeast(kf.timestampMs + 250L)),
                        box = box
                    )
                }
            }
            val updatedSceneProject = if (applyAutoReframe && reframeKeyframes.isNotEmpty()) {
                project.copy(
                    autoReframe = project.autoReframe.copy(enabled = true),
                    reframeKeyframes = reframeKeyframes,
                    knownFaceBoxes = detectedFaceWindows
                )
            } else {
                project.copy(knownFaceBoxes = detectedFaceWindows)
            }
            projectManager.saveProject(updatedSceneProject)

            val keyframesJson = JSONArray().apply {
                analyses.forEach { kf ->
                    val kfObj = JSONObject()
                        .put("timestamp_ms", kf.timestampMs)
                        .put("recommended_subtitle_y_fraction", kf.recommendedSubtitleYFraction.toDouble())
                        .put("scene_change_score", kf.sceneChangeScore.toDouble())
                        .put("is_scene_change", kf.isSceneChange)
                        .put("is_left_hand_raised", kf.isLeftHandRaised)
                        .put("is_right_hand_raised", kf.isRightHandRaised)
                        .put("dominant_color_hex", kf.dominantColorHex)
                        .put("faces", JSONArray().apply {
                            kf.faces.forEach { f ->
                                put(
                                    JSONObject()
                                        .put("left", f.left.toDouble())
                                        .put("top", f.top.toDouble())
                                        .put("right", f.right.toDouble())
                                        .put("bottom", f.bottom.toDouble())
                                )
                            }
                        })
                        .put("safe_zones", JSONArray().apply {
                            kf.safeZones.forEach { z ->
                                put(
                                    JSONObject()
                                        .put("name", z.name)
                                        .put("x_fraction", z.xFraction.toDouble())
                                        .put("y_fraction", z.yFraction.toDouble())
                                )
                            }
                        })
                    kf.leftWrist?.let {
                        kfObj.put("left_wrist", JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()))
                    }
                    kf.rightWrist?.let {
                        kfObj.put("right_wrist", JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()))
                    }
                    put(kfObj)
                }
            }

            val handWindows = VideoAudioSignalHelpers.computeHandGestureWindows(
                analyses.map { kf ->
                    PoseFrameAnalysis(
                        timestampMs = kf.timestampMs,
                        leftWrist = kf.leftWrist,
                        rightWrist = kf.rightWrist,
                        isLeftHandRaised = kf.isLeftHandRaised,
                        isRightHandRaised = kf.isRightHandRaised
                    )
                }
            )
            val handWindowsJson = JSONArray().apply {
                handWindows.forEach { hw ->
                    val o = JSONObject()
                        .put("side", hw.side)
                        .put("start_ms", hw.startMs)
                        .put("end_ms", hw.endMs)
                    hw.peakLeftWrist?.let {
                        o.put("left_wrist_anchor", JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()))
                    }
                    hw.peakRightWrist?.let {
                        o.put("right_wrist_anchor", JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()))
                    }
                    put(o)
                }
            }

            // Compute consensus safe zone & subtitle Y across all keyframes
            val allSubY = analyses.map { it.recommendedSubtitleYFraction }
            val consensusSubtitleY = if (allSubY.any { it < 0.3f }) 0.14f else 0.84f
            val allZoneCounts = analyses.flatMap { it.safeZones }.groupingBy { it.name }.eachCount()
            val bestZoneName = allZoneCounts.maxByOrNull { it.value }?.key
            val bestZone = analyses.flatMap { it.safeZones }.firstOrNull { it.name == bestZoneName }

            val sampleDominantHex = analyses.firstOrNull { it.dominantColorHex.isNotBlank() }?.dominantColorHex ?: "#00E5A3"
            val suggestedTheme = VideoColorHarmony.suggestThemeForDominantHex(sampleDominantHex)
            val out = JSONObject()
                .put("keyframes_analyzed", analyses.size)
                .put("dominant_color_hex", sampleDominantHex)
                .put("suggested_theme", suggestedTheme.name)
                .put("suggested_theme_accent_hex", suggestedTheme.accentHex)
                .put("consensus_subtitle_y_fraction", consensusSubtitleY.toDouble())
                .put(
                    "top_recommended_overlay_zone",
                    bestZone?.let {
                        JSONObject()
                            .put("name", it.name)
                            .put("x_fraction", it.xFraction.toDouble())
                            .put("y_fraction", it.yFraction.toDouble())
                    } ?: JSONObject().put("name", "TOP_RIGHT").put("x_fraction", 0.78).put("y_fraction", 0.18)
                )
                .put("reframe_keyframes", JSONArray().apply { reframeKeyframes.forEach { put(it.toJson()) } })
                .put("auto_reframe_applied", applyAutoReframe && reframeKeyframes.isNotEmpty())
                .put("hands_raised_intervals", handWindowsJson)
                .put("keyframes", keyframesJson)

            val totalFaces = analyses.sumOf { it.faces.size }
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Analyzed ${analyses.size} keyframes via ML Kit ($totalFaces face(s), ${handWindows.size} hand-raise interval(s), ${reframeKeyframes.size} reframe kf${if (applyAutoReframe) " saved" else ""})",
                summaryForModel = out.toString(),
                targetPathOrScope = clip.filePath
            )
        }
    },

    // 3a. Read On-Demand English Editing Playbooks
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_read_editing_playbook",
            displayName = "Read Editing Playbook",
            description = "Lists or reads bundled English Video Editing Playbooks so the editor adapts pacing, visual hierarchy, subtitle suppression, VFX, SFX, and gesture rules to the video's actual story.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "action" to vidStr("'list' to browse all 62 playbooks, 'recommend' to score & pick conflict-free playbooks, 'blueprint' to compose a full multi-axis ScenarioBlueprint (master + genre + micro-moments + platform + culture + theme), or 'read' to load a playbook's markdown guide."),
                    "playbook_id" to vidStr("Playbook ID when action='read' (e.g., 'depth_layer_editorial', 'tutorial_freeze_frame_mastery', 'celebrity_biography_interview', 'screen_record_app_walkthrough', 'multi_speaker_podcast', 'fact_check_news_analysis')."),
                    "query" to vidStr("Transcript snippet or user prompt when action='recommend' or action='blueprint'."),
                    "aspect_ratio" to vidStr("Optional target aspect ratio hint for action='blueprint' (e.g., 'RATIO_9_16', 'RATIO_16_9', 'RATIO_1_1')."),
                    "detected_people_count" to vidInt("Optional detected people count for action='recommend'/'blueprint'."),
                    "has_charts_or_numbers" to vidBool("Optional hint if transcript discusses metrics/prices/charts."),
                    "has_code_or_screen" to vidBool("Optional hint if footage shows code/app UI/screen recording."),
                    "max_results" to vidInt("Max recommendations/moments to return (1..8, default 4).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val repo = playbookRepository
                ?: return vidFail(context, "Playbook library unavailable.", "VideoEditingPlaybookRepository is not attached.")
            val action = args.optString("action", "list").trim().lowercase()
            if (action == "read") {
                val id = args.optString("playbook_id", "").trim()
                if (id.isEmpty()) return vidFail(context, "playbook_id required.", "Provide playbook_id when action='read'.")
                val md = repo.readPlaybookMarkdown(id)
                    ?: return vidFail(context, "Playbook not found: $id", "Playbook '$id' does not exist. Call with action='list'.")
                val out = JSONObject().put("playbook_id", id).put("content", md)
                return ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Loaded editing playbook: $id",
                    summaryForModel = out.toString()
                )
            }
            if (action == "blueprint") {
                val convId = context.conversationId
                val project = if (convId.isNotBlank()) runCatching { projectManager.loadOrCreateProject(convId) }.getOrNull() else null
                val transcript = if (convId.isNotBlank()) runCatching { projectManager.loadTranscript(convId)?.fullText.orEmpty() }.getOrDefault("") else ""
                val query = args.optString("query", "").trim().ifBlank { transcript }
                val aspectHint = args.optString("aspect_ratio", project?.aspectRatio?.name.orEmpty()).trim()
                val peopleCount = if (args.has("detected_people_count")) {
                    args.optInt("detected_people_count", 0)
                } else {
                    project?.entityMemory?.confidentPeople()?.size ?: 0
                }
                val hasNumbers = args.optBoolean("has_charts_or_numbers", query.contains(Regex("\\d+%|\\$|€|تومان|دلار|درصد")))
                val hasScreen = args.optBoolean("has_code_or_screen", query.contains(Regex("(?i)code|api|app|screen|button|کد|اپلیکیشن|اسکرین")))
                val maxMoments = args.optInt("max_results", 5).coerceIn(1, 8)
                val blueprint = repo.composeBlueprint(
                    queryOrTranscript = query,
                    aspectRatioHint = aspectHint,
                    detectedPeopleCount = peopleCount,
                    hasChartsOrNumbers = hasNumbers,
                    hasCodeOrScreen = hasScreen,
                    maxMoments = maxMoments
                )
                val out = blueprint.toJson()
                return ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Composed blueprint: ${blueprint.primaryGenre?.entry?.id ?: "general"} / ${blueprint.platformProfile?.id ?: "default"} / ${blueprint.recommendedTheme} (${blueprint.estimatedScenarioCombinations} combinations)",
                    summaryForModel = out.toString()
                )
            }
            if (action == "recommend") {
                val convId = context.conversationId
                val project = if (convId.isNotBlank()) runCatching { projectManager.loadOrCreateProject(convId) }.getOrNull() else null
                val transcript = if (convId.isNotBlank()) runCatching { projectManager.loadTranscript(convId)?.fullText.orEmpty() }.getOrDefault("") else ""
                val query = args.optString("query", "").trim().ifBlank { transcript }
                val peopleCount = if (args.has("detected_people_count")) {
                    args.optInt("detected_people_count", 0)
                } else {
                    project?.entityMemory?.confidentPeople()?.size ?: 0
                }
                val hasNumbers = args.optBoolean("has_charts_or_numbers", query.contains(Regex("\\d+%|\\$|€|تومان|دلار|درصد")))
                val hasScreen = args.optBoolean("has_code_or_screen", query.contains(Regex("(?i)code|api|app|screen|button|کد|اپلیکیشن|اسکرین")))
                val maxResults = args.optInt("max_results", 4).coerceIn(1, 8)
                val ranked = repo.recommendPlaybooks(
                    queryOrTranscript = query,
                    detectedPeopleCount = peopleCount,
                    hasChartsOrNumbers = hasNumbers,
                    hasCodeOrScreen = hasScreen,
                    maxResults = maxResults
                )
                val out = JSONObject()
                    .put("count", ranked.size)
                    .put("recommendations", JSONArray().apply {
                        ranked.forEach { sp ->
                            put(
                                JSONObject()
                                    .put("id", sp.entry.id)
                                    .put("title", sp.entry.title)
                                    .put("score", sp.score)
                                    .put("category", sp.entry.category)
                                    .put("recommended_theme", sp.entry.recommendedTheme)
                                    .put("recommended_pacing", sp.entry.recommendedPacing)
                                    .put("matched_triggers", JSONArray(sp.matchedTriggers))
                                    .put("pairs_with", JSONArray(sp.entry.pairsWith))
                                    .put("best_for", sp.entry.bestFor)
                            )
                        }
                    })
                return ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Recommended ${ranked.size} playbook(s): ${ranked.joinToString(", ") { it.entry.id }}",
                    summaryForModel = out.toString()
                )
            }
            val list = repo.listPlaybooks()
            val out = JSONObject()
                .put("count", list.size)
                .put("playbooks", JSONArray().apply {
                    list.forEach { pb ->
                        put(
                            JSONObject()
                                .put("id", pb.id)
                                .put("title", pb.title)
                                .put("category", pb.category)
                                .put("priority", pb.priority)
                                .put("recommended_theme", pb.recommendedTheme)
                                .put("recommended_pacing", pb.recommendedPacing)
                                .put("pairs_with", JSONArray(pb.pairsWith))
                                .put("avoid_with", JSONArray(pb.avoidWith))
                                .put("best_for", pb.bestFor)
                                .put("triggers", JSONArray(pb.triggers))
                        )
                    }
                })
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Listed ${list.size} editing playbook(s)",
                summaryForModel = out.toString()
            )
        }
    },

    // 3b. Coordinate-Gridded Multi-Frame Vision Analysis & Preview QA
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_analyze_frames_vision",
            displayName = "Analyze Video Frames (Vision AI)",
            description = "Builds a temporary normalized 0.0..1.0 coordinate-gridded contact strip of 1-6 video frames (or a rendered preview frame) with optional ML Kit face/wrist markers, and sends it to the configured Vision Analysis service to judge edit worthiness, track gestures, locate exact anchors, or QA a preview frame.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.AI_MODEL,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 120_000L,
            inputSchema = vidSchema(
                mapOf(
                    "mode" to vidStr("'VIDEO_WINDOW' (default) to analyze source video frames across start_ms..end_ms, 'UI_TUTORIAL' to ground 2D screen-recording UI buttons/pre-tap freeze timestamps & hybrid scene modes, 'PREVIEW' to QA a single rendered composite preview frame at timestamp_ms, or 'BATCH_PREVIEW_QA' to pack up to 4 rendered preview frames from timestamps_ms onto one QA contact sheet."),
                    "start_ms" to vidInt("Window start in source ms for VIDEO_WINDOW / UI_TUTORIAL mode."),
                    "end_ms" to vidInt("Window end in source ms for VIDEO_WINDOW / UI_TUTORIAL mode."),
                    "frame_count" to vidInt("Number of tiles to pack in the contact strip (1..6, default 4)."),
                    "timestamp_ms" to vidInt("Output timestamp in ms when mode='PREVIEW'."),
                    "timestamps_ms" to vidArr("Array of 1..4 output timestamps in ms when mode='BATCH_PREVIEW_QA'.", JSONObject().put("type", "integer")),
                    "question" to vidStr("Focused visual question (e.g., 'Did speaker raise both hands during comparison? Exact anchor x,y for icons and headline?')."),
                    "include_mlkit_hints" to vidBool("Overlay dashed pink ML Kit face boxes and cyan L/R wrist dots onto the analysis grid (default true).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val repo = visionRepository
                ?: return vidFail(
                    context,
                    "Vision Analysis service not available.",
                    "VisionAnalysisRepository is not configured. Ask the user to add a Vision API key in Settings -> AI Providers -> Vision Analysis Services."
                )
            val settings = settingsRepo?.settingsFlow?.firstOrNull()
            if (settings != null && !settings.videoAgentVisionEnabled) {
                return vidFail(
                    context,
                    "Vision analysis is disabled in Video Agent settings.",
                    "Vision analysis is turned off in Settings -> Video Agent."
                )
            }
            if (!repo.hasConfiguredVisionService()) {
                return vidFail(
                    context,
                    "No Vision API key configured.",
                    "No Vision Analysis service is configured yet. Instruct the user to add a Vision API key in Settings -> AI Providers -> Vision Analysis Services."
                )
            }
            val project = projectManager.loadOrCreateProject(convId, settings)
            val clip = project.sourceClip ?: return vidFail(context, "No source video.", "Upload a video before running Vision analysis.")
            val srcFile = File(clip.filePath)
            if (!srcFile.exists()) return vidFail(context, "Source video missing.", "Source video file missing.")

            val mode = args.optString("mode", "VIDEO_WINDOW").trim().uppercase()
            val question = args.optString("question", "").trim()
            val includeHints = args.optBoolean("include_mlkit_hints", true)
            val transcript = projectManager.loadTranscript(convId)
            val tmpGrid = File(projectManager.previewsDir(convId), "vision_grid_${System.currentTimeMillis()}.jpg")
            val tmpPreview = if (mode == "PREVIEW") {
                File(projectManager.previewsDir(convId), "vision_qa_${System.currentTimeMillis()}.png")
            } else null
            val tmpBatchFiles = mutableListOf<File>()

            return try {
                val timestampsUsed: List<Long>
                val contextSnippet: String
                if (mode == "BATCH_PREVIEW_QA") {
                    val outDur = project.computeOutputDurationMs().coerceAtLeast(1000L)
                    val requestedTs = args.optJSONArray("timestamps_ms")?.let { arr ->
                        buildList {
                            for (i in 0 until arr.length()) {
                                val raw = arr.optLong(i, -1L)
                                if (raw >= 0L) add(raw.coerceIn(0L, outDur - 1L))
                            }
                        }
                    }.orEmpty().distinct().take(4).ifEmpty {
                        listOf(
                            min(1200L, outDur / 5L),
                            outDur / 2L,
                            (outDur * 4L) / 5L
                        ).distinct()
                    }
                    val renderedTiles = mutableListOf<Pair<Long, File>>()
                    for ((idx, ts) in requestedTs.withIndex()) {
                        val f = File(projectManager.previewsDir(convId), "vision_bqa_${idx}_${System.currentTimeMillis()}.png")
                        tmpBatchFiles += f
                        renderEngine.renderPreviewFrame(project, ts, f).getOrNull()?.let { rendered ->
                            renderedTiles += ts to rendered
                        }
                    }
                    timestampsUsed = VideoVisionGridHelpers.renderBatchPreviewContactSheet(renderedTiles, tmpGrid)
                        .getOrElse { err ->
                            return vidFail(context, "Batch preview QA failed: ${err.message}", err.message ?: "Batch QA failed")
                        }
                    contextSnippet = "Batch composite preview QA across ${timestampsUsed.size} key timestamps. Check color harmony (progress bar vs subtitles), overlap, RTL clipping, clutter, and Reels safe zones."
                } else if (mode == "PREVIEW" && tmpPreview != null) {
                    val outDur = project.computeOutputDurationMs().coerceAtLeast(1000L)
                    val ts = args.optLong("timestamp_ms", min(1500L, outDur / 2L)).coerceIn(0L, outDur - 1L)
                    renderEngine.renderPreviewFrame(project, ts, tmpPreview).getOrElse { err ->
                        return vidFail(context, "Preview render failed for QA: ${err.message}", err.message ?: "Preview QA failed")
                    }
                    VideoVisionGridHelpers.renderCoordinateGridFromImage(
                        imageFile = tmpPreview,
                        outputJpegFile = tmpGrid,
                        timestampMs = ts
                    ).getOrElse { err ->
                        return vidFail(context, "Failed to grid preview image: ${err.message}", err.message ?: "Grid error")
                    }
                    timestampsUsed = listOf(ts)
                    contextSnippet = "Rendered composite preview frame QA at ${ts}ms. Check face overlap, RTL alignment, legibility, and graphic balance."
                } else {
                    val startMs = args.optLong("start_ms", 0L).coerceIn(0L, clip.durationMs.coerceAtLeast(100L))
                    val endMs = args.optLong("end_ms", min(clip.durationMs, startMs + 4000L))
                        .coerceIn(startMs, clip.durationMs.coerceAtLeast(startMs))
                    val frameCount = args.optInt("frame_count", 4).coerceIn(1, 6)
                    val hintsMap = if (includeHints) {
                        val poses = analysisEngine.analyzePoseWindow(srcFile, startMs, endMs, frameCount)
                        poses.associate { p ->
                            p.timestampMs to GridFrameTileHint(
                                timestampMs = p.timestampMs,
                                leftWrist = p.leftWrist,
                                rightWrist = p.rightWrist
                            )
                        }
                    } else emptyMap()
                    timestampsUsed = VideoVisionGridHelpers.renderCoordinateGridFromVideoWindow(
                        videoFile = srcFile,
                        startMs = startMs,
                        endMs = endMs,
                        frameCount = frameCount,
                        outputJpegFile = tmpGrid,
                        hintsByTimestampMs = hintsMap
                    ).getOrElse { err ->
                        return vidFail(context, "Failed to render frame grid: ${err.message}", err.message ?: "Grid error")
                    }
                    contextSnippet = transcript?.segments
                        ?.filter { it.endMs >= startMs - 500L && it.startMs <= endMs + 500L }
                        ?.joinToString(" | ") { "[${it.startMs}-${it.endMs}ms] ${it.text}" }
                        ?.take(700).orEmpty()
                }

                val prompt = VideoVisionGridHelpers.buildStructuredVisionPrompt(
                    userFocusQuestion = question,
                    transcriptContext = contextSnippet,
                    timestampsMs = timestampsUsed,
                    mode = mode,
                    knownEntitiesContext = project.entityMemory.formatForPromptContext()
                )
                val res = repo.analyzeFrameGridImage(
                    imageFile = tmpGrid,
                    prompt = prompt,
                    preferredServiceId = settings?.videoAgentVisionServiceId.orEmpty(),
                    preferredModelId = settings?.videoAgentVisionModelId.orEmpty()
                ).getOrElse { err ->
                    return vidFail(context, "Vision analysis failed: ${err.message}", err.message ?: "Vision API failed")
                }

                // Persist merged cross-window entity memory (famous faces, brands, emotions, text, lighting)
                val winStart = timestampsUsed.minOrNull() ?: 0L
                val winEnd = timestampsUsed.maxOrNull() ?: winStart
                val mergedMemory = if ((mode == "VIDEO_WINDOW" || mode == "UI_TUTORIAL") && res.structuredJson != null) {
                    val sJson = res.structuredJson
                    val nextMemory = project.entityMemory.mergeFromVisionJson(sJson, winStart, winEnd)
                    val parsedKind = VideoContentKind.fromString(sJson.optString("content_kind", "AUTO"))
                    val nextKind = if (parsedKind != VideoContentKind.AUTO) parsedKind else project.contentKind
                    val parsedSegments = SceneModeSegment.parseList(sJson.optJSONArray("scene_mode_segments"))
                    val nextSegments = if (parsedSegments.isNotEmpty()) {
                        (project.sceneModeSegments + parsedSegments)
                            .distinctBy { "${it.startMs}_${it.endMs}_${it.mode.name}" }
                            .sortedBy { it.startMs }
                    } else project.sceneModeSegments
                    projectManager.saveProject(
                        project.copy(
                            entityMemory = nextMemory,
                            contentKind = nextKind,
                            sceneModeSegments = nextSegments
                        )
                    )
                    nextMemory
                } else {
                    project.entityMemory
                }
                val suggestedIntros = mergedMemory.peopleNeedingIntro(project.textCallouts)

                val out = JSONObject()
                    .put("mode", mode)
                    .put("service", res.serviceName)
                    .put("model", res.modelId)
                    .put("timestamps_ms", JSONArray(timestampsUsed))
                    .put("analysis", res.structuredJson ?: JSONObject().put("raw_text", res.rawText))
                    .put("entity_memory_summary", mergedMemory.toJson())
                    .put("suggested_person_intro_cards", JSONArray().apply {
                        suggestedIntros.forEach { p ->
                            put(
                                JSONObject()
                                    .put("name", p.name)
                                    .put("role", p.roleOrTitle)
                                    .put("is_famous", p.isFamous)
                                    .put("confidence", p.confidence.toDouble())
                                    .put("start_ms", p.firstSeenMs)
                                    .put("end_ms", p.firstSeenMs + 3400L)
                            )
                        }
                    })

                val worthy = res.structuredJson?.optBoolean("worthy_to_edit", true) ?: true
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Vision analyzed ${timestampsUsed.size} frame(s) via ${res.serviceName} (worthy=$worthy, people=${mergedMemory.recognizedPeople.size})",
                    summaryForModel = out.toString(),
                    evidenceJson = JSONObject().put("mode", mode).put("service", res.serviceName).put("model", res.modelId)
                )
            } finally {
                runCatching { tmpGrid.delete() }
                runCatching { tmpPreview?.delete() }
                tmpBatchFiles.forEach { runCatching { it.delete() } }
            }
        }
    },

    // 3c. Browse Pre-Made Subtitle Styles, Animations, Graphic Frames, VFX, SFX & 180 Bundled Vector Icons (Offline)
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_list_graphic_assets",
            displayName = "List Graphic Frames & Icons",
            description = "Lists all built-in offline subtitle styles, animations, modern graphic callout frame templates, luminous VFX overlays, procedural SFX cues, icon backdrop shapes, and searches the 180 bundled vector XML icons (zero internet required).",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "icon_query" to vidStr("Optional keyword to search bundled vector icons (e.g., 'fire', 'star', 'trend', 'check', 'arrow', 'sparkle', 'heart', 'gavel', 'rocket', 'pizza')."),
                    "icon_category" to vidStr("Optional category filter (e.g., 'action', 'media', 'navigation', 'communication', 'social', 'finance', 'medical', 'food', 'beauty', 'legal', 'realestate', 'science', 'ecommerce', 'auto')."),
                    "limit" to vidInt("Max number of icons to return (default 40, max 180).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val query = args.optString("icon_query", "")
            val cat = args.optString("icon_category", "").takeIf { it.isNotBlank() }
            val limit = args.optInt("limit", 40).coerceIn(1, 180)
            val page = renderEngine.iconRepository.browse(query = query, category = cat, offset = 0, limit = limit)

            val out = JSONObject()
                .put("subtitle_styles", JSONArray().apply {
                    SubtitleStylePreset.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("animations", JSONArray().apply {
                    AnimationPreset.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("callout_frame_styles", JSONArray().apply {
                    CalloutFrameStyle.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("icon_backdrop_shapes", JSONArray().apply {
                    IconBackdropShape.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("vfx_effect_types", JSONArray().apply {
                    VfxEffectType.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("sfx_types", JSONArray().apply {
                    SfxType.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label).put("duration_ms", it.defaultDurationMs)) }
                })
                .put("color_themes", JSONArray().apply {
                    VideoColorThemePreset.entries.forEach {
                        put(JSONObject().put("id", it.name).put("label", it.label).put("accent_hex", it.accentHex).put("secondary_hex", it.secondaryHex).put("highlight_hex", it.highlightHex))
                    }
                })
                .put("color_filter_presets", JSONArray().apply {
                    ColorFilterPreset.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("camera_move_types", JSONArray().apply {
                    CameraMoveType.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("transition_types", JSONArray().apply {
                    TransitionType.entries.forEach {
                        put(JSONObject().put("id", it.name).put("label", it.label).put("default_duration_ms", it.defaultDurationMs).put("is_dual_frame", it.isDualFrame))
                    }
                })
                .put("transition_moods", JSONArray().apply {
                    TransitionMood.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("transition_backdrop_styles", JSONArray().apply {
                    TransitionBackdropStyle.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("chart_types", JSONArray().apply {
                    ChartType.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("chart_card_styles", JSONArray().apply {
                    ChartCardStyle.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("draw_on_shape_types", JSONArray().apply {
                    DrawOnShapeType.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("kinetic_text_modes", JSONArray().apply {
                    KineticTextMode.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("callout_stamp_types", JSONArray().apply {
                    CalloutStateStamp.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
                })
                .put("edit_macros", JSONArray().apply {
                    VideoEditMacros.describeMacros().forEach { (id, desc) ->
                        put(JSONObject().put("id", id).put("description", desc))
                    }
                })
                .put("total_icons_in_catalog", page.totalCatalogCount)
                .put("matched_icons_count", page.totalMatchedCount)
                .put("icons", JSONArray().apply {
                    page.icons.forEach { ico ->
                        put(JSONObject().put("icon_id", ico.id).put("title", ico.title).put("category", ico.category))
                    }
                })

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Listed ${SubtitleStylePreset.entries.size} subtitle styles, ${CalloutFrameStyle.entries.size} frames, ${VfxEffectType.entries.size} VFX, ${SfxType.entries.size} SFX & ${page.icons.size}/${page.totalCatalogCount} vector icons",
                summaryForModel = out.toString()
            )
        }
    },

    // 4. Unified Non-Destructive Timeline Editor
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_edit_timeline",
            displayName = "Edit Video Timeline",
            description = "Applies non-destructive edits to the active video project timeline: trim, cut ranges or auto-cut silences, speed segments, aspect ratio (ORIGINAL/9:16/16:9/1:1), subtitles & style (or auto-fill from transcript), animated PNG image overlays, animated text callout cards, color filters, and background music with speech auto-ducking.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "trim_start_ms" to vidInt("Trim video start in source ms."),
                    "trim_end_ms" to vidInt("Trim video end in source ms."),
                    "clear_cuts" to vidBool("If true, clears existing cut ranges before adding new ones."),
                    "auto_cut_silences" to vidBool("If true, automatically cuts silence intervals longer than min_silence_cut_ms (word-safe when transcript exists)."),
                    "min_silence_cut_ms" to vidInt("Minimum silence duration to auto-cut when auto_cut_silences=true (default 700ms)."),
                    "add_cuts" to vidArr("Array of {start_ms, end_ms, reason} source intervals to remove.", JSONObject().put("type", "object")),
                    "remove_cut_ids" to vidArr("Array of cut IDs to remove.", JSONObject().put("type", "string")),
                    "clear_speed_segments" to vidBool("If true, clears existing speed segments."),
                    "add_speed_segments" to vidArr("Array of {start_ms, end_ms, speed} (0.25..4.0, pitch-preserved WSOLA audio).", JSONObject().put("type", "object")),
                    "aspect_ratio" to vidStr("ORIGINAL, 9:16, 16:9, or 1:1."),
                    "auto_reframe_enabled" to vidBool("Enable smooth, dead-zone damped, cut-aware face-tracking Auto Reframe when cropping (e.g. 16:9 -> 9:16)."),
                    "auto_build_reframe_from_faces" to vidBool("If true, runs ML Kit face/scene analysis on the source clip to auto-generate smoothed reframe keyframes and enables auto_reframe."),
                    "reframe_sample_count" to vidInt("Number of keyframes for auto_build_reframe_from_faces (4..12, default 8)."),
                    "clear_reframe_keyframes" to vidBool("If true, clears existing face-tracking reframe keyframes before adding new ones."),
                    "add_reframe_keyframes" to vidArr("Array of {timestamp_ms, center_x_fraction(0..1), center_y_fraction(0..1), is_scene_cut(bool)}.", JSONObject().put("type", "object")),
                    "export_resolution" to vidStr("720p or 1080p."),
                    "subtitle_style" to vidStr("15 styles: VAZIRMATN_BOX, MODERN_CLEAN, YELLOW_CINEMA, MINIMAL_SHADOW, KARAOKE_POP, MARKER_HIGHLIGHT, NEON_GLOW, GRADIENT_PILL, REELS_BOLD, UNDERLINE_ACCENT, EDITORIAL_CARD, TWO_TONE_DUO, BILINGUAL_STACK, KARAOKE_SWEEP, or BROADCAST_LOWER."),
                    "subtitle_animation" to vidStr("Default animation for auto-filled subtitles: NONE, FADE, POP, SLIDE_UP, SLIDE_DOWN, SLIDE_LEFT, SLIDE_RIGHT, BOUNCE, ZOOM_OUT, TYPEWRITER, BLUR_FADE, or WORD_POP."),
                    "subtitle_accent_color_hex" to vidStr("Optional accent color hex for auto-filled subtitles (e.g. '#00E5A3')."),
                    "subtitle_highlight_color_hex" to vidStr("Optional active/highlight word color hex (e.g. '#FFD43B')."),
                    "subtitle_words_per_chunk" to vidInt("Max words per subtitle chunk when auto-filling from transcript (1..12, default 5)."),
                    "clear_subtitles" to vidBool("If true, removes existing subtitles before applying new ones."),
                    "auto_fill_subtitles_from_transcript" to vidBool("If true, populates chunked word-timed subtitles automatically from the saved STT transcript."),
                    "omit_subtitle_ranges" to vidArr("Optional [{start_ms, end_ms}] ranges to suppress auto-filled subtitles when a kinetic graphic title replaces them.", JSONObject().put("type", "object")),
                    "subtitle_y_fraction" to vidNum("Optional vertical center fraction for auto-filled subtitles (0.10..0.92, default 0.84)."),
                    "add_subtitles" to vidArr("Array of {start_ms, end_ms, text, highlight_word, y_fraction, font_scale, animation, accent_color_hex, highlight_color_hex, style_override, speaker_label, anchor_space}.", JSONObject().put("type", "object")),
                    "clear_image_overlays" to vidBool("If true, removes existing image overlays before adding new ones."),
                    "add_image_overlays" to vidArr("Array of {asset_id, start_ms, end_ms, x_fraction, y_fraction, width_fraction, opacity, rotation_degrees, corner_radius_fraction, frame_preset(ORIGINAL|PORTRAIT_4_5|PORTRAIT_3_4|STORY_9_16|SQUARE_1_1|LANDSCAPE_16_9|CIRCLE|ICON_BADGE|POLAROID), fit_mode(CENTER_CROP|FIT_CENTER), frame_color_hex, padding_fraction(0..0.35), border_hex, border_width_fraction(0..0.05), circle_crop(bool), ken_burns_enabled(bool), shadow_enabled(bool), label, depth_layer(FOREGROUND|BEHIND_SUBJECT), animation, keyframes:[{t,x,y,scale,rot,opacity}], anchor_space}.", JSONObject().put("type", "object")),
                    "clear_text_callouts" to vidBool("If true, removes existing text callout cards before adding new ones."),
                    "add_text_callouts" to vidArr("Array of {text, subtitle, style(42 styles incl. SOCIAL_COMMENT/NOTIFICATION_TOAST/CHAT_BUBBLE_IN/CHAT_BUBBLE_OUT/SEARCH_BAR/PRICE_SLASH/COUPON_TICKET/STAR_REVIEW/POLL_CARD/POLAROID_FRAME/NEWSPAPER_CLIP/STAMP_VERDICT/REDACTED_BAR/LOCATION_PIN_CARD), icon_id, icon_color_hex, badge_number, pointer_direction(UP/DOWN/LEFT/RIGHT), scale, start_ms, end_ms, x_fraction, y_fraction, accent_color_hex, animation, depth_layer(FOREGROUND|BEHIND_SUBJECT), rotation_degrees, stop_motion_boil(bool), stamp_type(NONE/REJECT_X/APPROVE_CHECK/STRIKETHROUGH/HIGHLIGHT_PULSE/DIM_OUT), stamp_delay_ms, stamp_at_ms, stamp_color_hex, dim_on_stamp, keyframes:[{t,x,y,scale,rot,opacity}], anchor_space}.", JSONObject().put("type", "object")),
                    "clear_icon_overlays" to vidBool("If true, removes existing standalone vector icon overlays."),
                    "add_icon_overlays" to vidArr("Array of {icon_id (from 180 offline icons via video_list_graphic_assets), start_ms, end_ms, x_fraction, y_fraction, size_fraction(0.06..0.40), backdrop_shape(CIRCLE/SQUIRCLE/HEXAGON/GLOW/OUTLINE/NONE), accent_color_hex, icon_color_hex, rotation_degrees, opacity, animation, keyframes:[{t,x,y,scale,rot,opacity}], anchor_space}.", JSONObject().put("type", "object")),
                    "clear_vfx_overlays" to vidBool("If true, clears existing luminous VFX overlays."),
                    "add_vfx_overlays" to vidArr("Array of {effect_type(30 VFX incl. CAMERA_VIEWFINDER/VHS_CRT_NOISE/ANAMORPHIC_FLARE/SNOW_DRIFT/HALFTONE_COMIC/GRADIENT_MESH_GLOW/SPLIT_RGB_FLASH), start_ms, end_ms, x_fraction, y_fraction, radius_fraction(0.06..0.85), color_hex, intensity(0.1..1.0), anchor_space}.", JSONObject().put("type", "object")),
                    "clear_sfx_cues" to vidBool("If true, clears existing procedural SFX cues."),
                    "add_sfx_cues" to vidArr("Array of {type(44 procedural SFX incl. STAMP_THUMP/SONAR_PING/COIN_STACK/ENTER_KEY/DOUBLE_CLICK/ZOOM_MOTOR/VINYL_CRACKLE/CLOCK_TICK/MESSAGE_POP/MAGIC_SHIMMER/ELECTRIC_SPARK/PENCIL_SKETCH/BELL_SOFT/SWOOSH_LOW/PHONE_BUZZ), start_ms, volume(0.05..1.5), anchor_space}.", JSONObject().put("type", "object")),
                    "color_theme" to vidStr("18 harmony themes (+ NONE): CYBER_NEON, TECH_BLUE, GAMING_FIRE, EDITORIAL_WARM, LUXURY_GOLD, EMERALD_CREATOR, VIOLET_PULSE, MINIMAL_CLEAN, MEDICAL_CLEAN, FOOD_WARM, BEAUTY_PASTEL, REAL_ESTATE_SLATE, TRUE_CRIME_NOIR, LEGAL_CLASSIC, NATURE_ORGANIC, KIDS_PLAYFUL, RETRO_VHS, STUDY_PAPER."),
                    "clear_camera_moves" to vidBool("If true, clears existing digital camera moves."),
                    "add_camera_moves" to vidArr("Array of {type(PUNCH_IN_ZOOM/KEN_BURNS_DRIFT/MICRO_SHAKE/SLOW_PULL_OUT/SNAP_CRASH_ZOOM/HANDHELD_DRIFT/DUTCH_TILT), start_ms, end_ms, zoom_amount(1.0..1.55), focus_x(0.15..0.85), focus_y(0.15..0.85), intensity(0.1..1.0), anchor_space}.", JSONObject().put("type", "object")),
                    "clear_transitions" to vidBool("If true, clears existing scene transitions."),
                    "add_transitions" to vidArr("Array of {type(25 transitions incl. TORN_PAPER_RIP/SHUTTER_BLINDS/GLITCH_SLICE/WHIP_ZOOM_SPIN/LUMA_INK_WIPE), at_ms, duration_ms(180..1600), color_hex, secondary_color_hex, mood(CLEAN/EPIC/ENERGETIC/TECH/CINEMATIC/COMEDY), paired_fx(bool), backdrop_style(DARK_BLUR/GRADIENT_GLOW/SOLID_DARK), reason, anchor_space}.", JSONObject().put("type", "object")),
                    "clear_counters" to vidBool("If true, clears existing animated counters."),
                    "add_counters" to vidArr("Array of {start_value, target_value, decimals(0..2), prefix, suffix, label, start_ms, end_ms, x_fraction, y_fraction, accent_color_hex, scale, animation, anchor_space}.", JSONObject().put("type", "object")),
                    "clear_charts" to vidBool("If true, clears existing animated data charts."),
                    "add_charts" to vidArr("Array of {chart_type(19 charts incl. RADAR_SPIDER/DELTA_BADGE/STOPWATCH_RING/AUDIO_SPECTRUM/HEAT_MATRIX), title, subtitle, highlight_text, values:[...], labels:[...], unit_prefix, unit_suffix, arrow_direction(AUTO/UP/DOWN/NONE), start_ms, end_ms, x_fraction, y_fraction, width_fraction, height_fraction, accent_color_hex, secondary_color_hex, card_style(GLASS/DARK/NEON/MINIMAL), draw_end_fraction, animation, anchor_space}.", JSONObject().put("type", "object")),
                    "clear_shapes" to vidBool("If true, clears existing PathMeasure draw-on shapes."),
                    "add_shapes" to vidArr("Array of {shape_type(22 shapes incl. SWIPE_GESTURE/DOUBLE_TAP_HEART/MAGNIFIER_LOUPE/HAND_DRAWN_STAR/STEP_CONNECTOR/BRACKET_CURLY), start_ms, end_ms, x_fraction, y_fraction, target_x_fraction, target_y_fraction, width_fraction, height_fraction, color_hex, stroke_width_fraction, draw_duration_ms, rotation_degrees, filled, glow_enabled, depth_layer(FOREGROUND|BEHIND_SUBJECT), anchor_space}.", JSONObject().put("type", "object")),
                    "clear_kinetic_texts" to vidBool("If true, clears existing word-by-word kinetic typography blocks."),
                    "add_kinetic_texts" to vidArr("Array of {text, mode(15 modes incl. TYPEWRITER_CURSOR/TRACKING_EXPAND/GRADIENT_SWEEP/DUAL_LANG_STACK), start_ms, end_ms, x_fraction, y_fraction, font_scale, primary_color_hex, accent_color_hex, highlight_words:[...], backdrop(NONE/SOFT_SCRIM/GLASS_PILL/NEON_GLOW), word_stagger_fraction, max_width_fraction, depth_layer(FOREGROUND|BEHIND_SUBJECT), rotation_degrees, paper_color_hex, tape_enabled(bool), stop_motion_boil(bool), anchor_space}.", JSONObject().put("type", "object")),
                    "content_kind" to vidStr("AUTO, TALKING_HEAD, SCREEN_RECORD_2D, or HYBRID."),
                    "scene_mode_segments" to vidArr("Array of {start_ms, end_ms, mode(TALKING_HEAD|SCREEN_RECORD_2D|HYBRID), confidence, note} for hybrid videos.", JSONObject().put("type", "object")),
                    "clear_freeze_frames" to vidBool("If true, clears existing tutorial freeze-frame hold segments."),
                    "add_freeze_frames" to vidArr("Array of {at_ms, duration_ms(450..6500), audio_mode(PAUSE_AUDIO|KEEP_VOICE_RUNNING), zoom_to_rect:{left,top,right,bottom}, spotlight_rect:{left,top,right,bottom}, spotlight_dim_alpha, label, tap_ms}.", JSONObject().put("type", "object")),
                    "clear_spotlights" to vidBool("If true, clears existing standalone EVEN_ODD spotlight cutout overlays."),
                    "add_spotlights" to vidArr("Array of {start_ms, end_ms, target_rect:{left,top,right,bottom}, dim_alpha, corner_radius_fraction, pulse_border(bool), border_hex, anchor_space}.", JSONObject().put("type", "object")),
                    "apply_macros" to vidArr("45 high-level studio macros incl. social_comment_pop, notification_drop, chat_thread_reveal, search_bar_type, price_slash_offer, coupon_ticket_drop, star_review_badge, poll_quiz_card, polaroid_memory_drop, newspaper_headline_cutout, stamp_verdict, redacted_secret_reveal, location_pin_drop, stopwatch_challenge, radar_skill_chart, dual_lang_quote. See video_list_graphic_assets for all IDs & fields.", JSONObject().put("type", "object")),
                    "auto_attach_sfx" to vidBool("If true, automatically adds tasteful offline SFX aligned to newly added overlays and VFX."),
                    "progress_bar" to JSONObject().put("type", "object").put("description", "Optional sleek video progress bar: {enabled(bool), position('TOP'|'BOTTOM'), auto_sync_color(bool, default true), color_hex('#00E5A3'), height_fraction(0.002..0.02), segmented_chapters(0 or 2..12), show_step_label(bool)}."),
                    "color_preset" to vidStr("NONE, CINEMATIC_WARM, COOL_TEAL, VINTAGE_FILM, HIGH_CONTRAST_BW, VIBRANT_POP, TEAL_ORANGE_CINEMA, MOODY_DOC, CLEAN_PODCAST, CYBER_NIGHT, or MATTE_FADE."),
                    "brightness" to vidNum("Brightness adjustment (-0.4 to 0.4)."),
                    "contrast" to vidNum("Contrast multiplier (0.6 to 1.6)."),
                    "saturation" to vidNum("Saturation multiplier (0.0 to 1.8)."),
                    "original_volume" to vidNum("Original video audio gain (0.0 to 2.0)."),
                    "music_asset_id" to vidStr("Saved offline music asset ID or filename from video_list_saved_assets / video_download_audio_asset."),
                    "clear_music" to vidBool("If true, removes attached background music."),
                    "music_volume" to vidNum("Background music volume (0.0 to 1.2, default 0.35)."),
                    "music_start_offset_ms" to vidInt("Offset into music track in ms."),
                    "auto_duck_on_speech" to vidBool("Automatically lower music volume during speech/subtitles."),
                    "fade_in_ms" to vidInt("Music fade-in duration in ms."),
                    "fade_out_ms" to vidInt("Music fade-out duration in ms.")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val settings = settingsRepo?.settingsFlow?.firstOrNull()
            var project = projectManager.loadOrCreateProject(convId, settings)
            var clip = project.sourceClip
                ?: return vidFail(context, "No source video.", "Attach a video first before editing the timeline.")

            // Trim
            val nextTrimStart = if (args.has("trim_start_ms")) {
                args.optLong("trim_start_ms", clip.trimStartMs).coerceIn(0L, clip.durationMs)
            } else clip.trimStartMs
            val nextTrimEnd = if (args.has("trim_end_ms")) {
                args.optLong("trim_end_ms", clip.trimEndMs).coerceIn(nextTrimStart + 200L, clip.durationMs)
            } else clip.trimEndMs
            clip = clip.copy(trimStartMs = nextTrimStart, trimEndMs = nextTrimEnd)

            // Cuts
            val cuts = if (args.optBoolean("clear_cuts", false)) mutableListOf() else project.cuts.toMutableList()
            args.optJSONArray("remove_cut_ids")?.let { rmArr ->
                val toRemove = (0 until rmArr.length()).map { rmArr.optString(it) }.toSet()
                cuts.removeAll { it.id in toRemove }
            }
            if (args.optBoolean("auto_cut_silences", false) && clip.hasAudio) {
                val minSilMs = args.optLong("min_silence_cut_ms", 700L).coerceIn(350L, 5000L)
                val summary = analysisEngine.analyzeAudioSummaryStreaming(File(clip.filePath), projectManager.projectDir(convId))
                if (summary != null) {
                    val cachedWords = projectManager.loadTranscript(convId)
                        ?.segments
                        ?.flatMap { seg ->
                            seg.words.map { SubtitleWordTiming(it.word, it.startMs, it.endMs) }
                        }.orEmpty()
                    summary.silenceIntervals
                        .filter { it.durationMs >= minSilMs }
                        .forEach { sil ->
                            val safe = SubtitleTimingHelpers.clampSilenceCutAgainstWords(
                                silenceStartMs = sil.startMs,
                                silenceEndMs = sil.endMs,
                                words = cachedWords,
                                edgePaddingMs = 110L,
                                minCutDurationMs = 240L
                            )
                            if (safe != null) {
                                val cs = safe.first.coerceAtLeast(clip.trimStartMs)
                                val ce = safe.second.coerceAtMost(clip.trimEndMs)
                                if (ce - cs >= 240L) {
                                    cuts += CutRange(startMs = cs, endMs = ce, reason = "auto_silence")
                                }
                            }
                        }
                }
            }
            args.optJSONArray("add_cuts")?.let { addArr ->
                for (i in 0 until addArr.length()) {
                    val cObj = addArr.optJSONObject(i) ?: continue
                    val s = cObj.optLong("start_ms", -1L)
                    val e = cObj.optLong("end_ms", -1L)
                    if (s >= 0L && e > s + 60L) {
                        cuts += CutRange(
                            startMs = s.coerceIn(0L, clip.durationMs),
                            endMs = e.coerceIn(0L, clip.durationMs),
                            reason = cObj.optString("reason", "manual")
                        )
                    }
                }
            }

            // Speeds
            val speeds = if (args.optBoolean("clear_speed_segments", false)) mutableListOf() else project.speedSegments.toMutableList()
            args.optJSONArray("add_speed_segments")?.let { spdArr ->
                for (i in 0 until spdArr.length()) {
                    val sObj = spdArr.optJSONObject(i) ?: continue
                    val s = sObj.optLong("start_ms", -1L)
                    val e = sObj.optLong("end_ms", -1L)
                    val spd = sObj.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4.0f)
                    if (s >= 0L && e > s + 100L) {
                        speeds += SpeedSegment(startMs = s, endMs = e, speed = spd)
                    }
                }
            }

            // Format / Style
            val nextAspect = if (args.has("aspect_ratio")) {
                AspectRatioPreset.fromString(args.optString("aspect_ratio"))
            } else project.aspectRatio
            var nextAutoReframe = if (args.has("auto_reframe_enabled")) {
                project.autoReframe.copy(enabled = args.optBoolean("auto_reframe_enabled", project.autoReframe.enabled))
            } else project.autoReframe
            val reframeKeyframes = if (args.optBoolean("clear_reframe_keyframes", false)) {
                mutableListOf()
            } else project.reframeKeyframes.toMutableList()
            args.optJSONArray("add_reframe_keyframes")?.let { rfArr ->
                for (i in 0 until rfArr.length()) {
                    val o = rfArr.optJSONObject(i) ?: continue
                    reframeKeyframes += ReframeKeyframe.fromJson(o)
                }
            }
            if (args.optBoolean("auto_build_reframe_from_faces", false)) {
                val sampleCount = args.optInt("reframe_sample_count", 8).coerceIn(4, 12)
                val analyses = analysisEngine.analyzeScenesWithMlKit(File(clip.filePath), sampleCount)
                val generated = VideoAutoReframeSolver.buildKeyframesFromScenes(analyses, nextAutoReframe)
                if (generated.isNotEmpty()) {
                    reframeKeyframes.clear()
                    reframeKeyframes += generated
                    nextAutoReframe = nextAutoReframe.copy(enabled = true)
                }
            }
            val smoothedReframeKeyframes = if (reframeKeyframes.size > 1) {
                VideoAutoReframeSolver.smoothKeyframes(reframeKeyframes, nextAutoReframe)
            } else reframeKeyframes
            val nextRes = if (args.has("export_resolution")) {
                if (args.optString("export_resolution").contains("720")) "720p" else "1080p"
            } else project.exportResolution
            val nextSubStyle = if (args.has("subtitle_style")) {
                SubtitleStylePreset.fromString(args.optString("subtitle_style"))
            } else project.subtitleStyle

            // Color Theme (drives harmonious defaults for subtitles, progress bar, macros, and VFX)
            val nextColorTheme = if (args.has("color_theme")) {
                VideoColorThemePreset.fromString(args.optString("color_theme"))
            } else project.colorTheme
            val themeAccent = if (nextColorTheme != VideoColorThemePreset.NONE) nextColorTheme.accentHex else "#00E5A3"
            val themeSecondary = if (nextColorTheme != VideoColorThemePreset.NONE) nextColorTheme.secondaryHex else "#38BDF8"
            val themeHighlight = if (nextColorTheme != VideoColorThemePreset.NONE) nextColorTheme.highlightHex else "#FFD43B"

            // Subtitles
            val subs = if (args.optBoolean("clear_subtitles", false)) mutableListOf() else project.subtitles.toMutableList()
            val defaultSubAnim = if (args.has("subtitle_animation")) {
                AnimationPreset.fromString(args.optString("subtitle_animation"))
            } else AnimationPreset.WORD_POP
            val defaultSubAccent = args.optString("subtitle_accent_color_hex", "").ifBlank { themeAccent }
            val defaultSubHighlight = args.optString("subtitle_highlight_color_hex", "").ifBlank { themeHighlight }

            if (args.optBoolean("auto_fill_subtitles_from_transcript", false)) {
                val transcript = projectManager.loadTranscript(convId)
                    ?: return vidFail(
                        context,
                        "No transcript saved yet.",
                        "Cannot auto-fill subtitles because video_transcribe_audio has not been run yet."
                    )
                val yFrac = args.optDouble("subtitle_y_fraction", 0.84).toFloat().coerceIn(0.10f, 0.92f)
                val maxWords = args.optInt("subtitle_words_per_chunk", 5).coerceIn(1, 12)
                val omitRanges = args.optJSONArray("omit_subtitle_ranges")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val rs = o.optLong("start_ms", -1L)
                            val re = o.optLong("end_ms", -1L)
                            if (rs >= 0L && re > rs) add(rs to re)
                        }
                    }
                }.orEmpty()
                subs.clear()
                val generated = SubtitleTimingHelpers.chunkTranscriptToSubtitles(
                    segments = transcript.segments,
                    maxWordsPerChunk = maxWords,
                    yFraction = yFrac,
                    animation = defaultSubAnim,
                    accentColorHex = defaultSubAccent,
                    highlightColorHex = defaultSubHighlight
                )
                subs += if (omitRanges.isEmpty()) generated else generated.filter { seg ->
                    val mid = (seg.startMs + seg.endMs) / 2L
                    omitRanges.none { (rs, re) -> mid in rs..re }
                }
            }
            args.optJSONArray("add_subtitles")?.let { subArr ->
                for (i in 0 until subArr.length()) {
                    val sObj = subArr.optJSONObject(i) ?: continue
                    val txt = sObj.optString("text", "").trim()
                    val s = sObj.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = sObj.optLong("end_ms", s + 1800L)
                    if (txt.isNotEmpty() && e > s) {
                        val overrideRaw = sObj.optString("style_override", "").takeIf { it.isNotBlank() && it != "null" }
                        val words = sObj.optJSONArray("words")?.let { wa ->
                            buildList {
                                for (wi in 0 until wa.length()) {
                                    wa.optJSONObject(wi)?.let { SubtitleWordTiming.fromJson(it)?.let(::add) }
                                }
                            }
                        } ?: SubtitleTimingHelpers.interpolateWordTimings(txt, s, e)
                        subs += SubtitleSegment(
                            startMs = s,
                            endMs = e,
                            text = txt,
                            highlightWord = sObj.optString("highlight_word", ""),
                            yFraction = sObj.optDouble("y_fraction", 0.84).toFloat().coerceIn(0.1f, 0.94f),
                            fontScale = sObj.optDouble("font_scale", 1.0).toFloat().coerceIn(0.6f, 2.0f),
                            anchorSpace = TimelineAnchorSpace.fromString(sObj.optString("anchor_space", "SOURCE_TIME")),
                            words = words,
                            animation = if (sObj.has("animation")) AnimationPreset.fromString(sObj.optString("animation")) else defaultSubAnim,
                            accentColorHex = sObj.optString("accent_color_hex", defaultSubAccent).ifBlank { defaultSubAccent },
                            highlightColorHex = sObj.optString("highlight_color_hex", defaultSubHighlight).ifBlank { defaultSubHighlight },
                            styleOverride = overrideRaw?.let { SubtitleStylePreset.fromString(it) },
                            speakerLabel = sObj.optString("speaker_label", "")
                        )
                    }
                }
            }

            val autoAttachSfx = args.optBoolean("auto_attach_sfx", false)
            val autoSfxQueue = mutableListOf<SfxCueItem>()

            // Image Overlays
            val imgs = if (args.optBoolean("clear_image_overlays", false)) mutableListOf() else project.imageOverlays.toMutableList()
            args.optJSONArray("add_image_overlays")?.let { imgArr ->
                for (i in 0 until imgArr.length()) {
                    val iObj = imgArr.optJSONObject(i) ?: continue
                    val assetRef = iObj.optString("asset_id", "").ifBlank { iObj.optString("image_path", "") }
                    if (assetRef.isBlank()) continue
                    val asset = projectManager.findOfflineAsset(assetRef, OfflineAssetType.OVERLAY_IMAGE)
                    val resolvedPath = asset?.filePath ?: assetRef
                    if (!File(resolvedPath).exists()) {
                        return vidFail(context, "Overlay image not found: $assetRef", "Overlay asset '$assetRef' was not found on disk.")
                    }
                    val s = iObj.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 300L, iObj.optLong("end_ms", s + 3000L))
                    val anchor = TimelineAnchorSpace.fromString(iObj.optString("anchor_space", "SOURCE_TIME"))
                    val parsedFrame = ImageFramePreset.fromString(
                        iObj.optString("frame_preset", iObj.optString("framePreset", if (iObj.optBoolean("circle_crop", false)) "CIRCLE" else "ORIGINAL"))
                    )
                    val defaultFit = if (parsedFrame == ImageFramePreset.ICON_BADGE) "FIT_CENTER" else "CENTER_CROP"
                    val parsedFit = ImageFitMode.fromString(iObj.optString("fit_mode", iObj.optString("fitMode", defaultFit)))
                    val defaultPadding = if (parsedFrame == ImageFramePreset.ICON_BADGE) 0.14 else 0.0
                    imgs += ImageOverlayItem(
                        assetId = asset?.id.orEmpty(),
                        imagePath = resolvedPath,
                        label = iObj.optString("label", iObj.optString("caption", "")).ifBlank { asset?.title ?: "Sticker" },
                        startMs = s,
                        endMs = e,
                        xFraction = iObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.08f, 0.92f),
                        yFraction = iObj.optDouble("y_fraction", 0.22).toFloat().coerceIn(0.08f, 0.92f),
                        widthFraction = iObj.optDouble("width_fraction", 0.28).toFloat().coerceIn(0.08f, 0.85f),
                        opacity = iObj.optDouble("opacity", 1.0).toFloat().coerceIn(0.1f, 1.0f),
                        animation = AnimationPreset.fromString(iObj.optString("animation", "POP")),
                        anchorSpace = anchor,
                        rotationDegrees = iObj.optDouble("rotation_degrees", 0.0).toFloat().coerceIn(-180f, 180f),
                        cornerRadiusFraction = iObj.optDouble("corner_radius_fraction", if (parsedFrame == ImageFramePreset.ICON_BADGE) 0.22 else 0.08).toFloat().coerceIn(0f, 0.5f),
                        keyframes = OverlayKeyframe.parseList(iObj.optJSONArray("keyframes")),
                        borderHex = iObj.optString("border_hex", iObj.optString("borderHex", "")).trim(),
                        borderWidthFraction = iObj.optDouble("border_width_fraction", iObj.optDouble("borderWidthFraction", 0.0)).toFloat().coerceIn(0f, 0.05f),
                        circleCrop = iObj.optBoolean("circle_crop", iObj.optBoolean("circleCrop", false)) || parsedFrame == ImageFramePreset.CIRCLE,
                        kenBurnsEnabled = iObj.optBoolean("ken_burns_enabled", iObj.optBoolean("kenBurnsEnabled", false)),
                        shadowEnabled = iObj.optBoolean("shadow_enabled", iObj.optBoolean("shadowEnabled", true)),
                        depthLayer = OverlayDepthLayer.fromString(iObj.optString("depth_layer", iObj.optString("depthLayer", "FOREGROUND"))),
                        framePreset = parsedFrame,
                        fitMode = parsedFit,
                        frameColorHex = iObj.optString("frame_color_hex", iObj.optString("frameColorHex", "")).trim(),
                        paddingFraction = iObj.optDouble("padding_fraction", iObj.optDouble("paddingFraction", defaultPadding)).toFloat().coerceIn(0f, 0.35f)
                    )
                    if (autoAttachSfx) autoSfxQueue += SfxCueItem(type = SfxType.POP, startMs = s, volume = 0.45f, anchorSpace = anchor)
                }
            }

            // Text Callouts (12 modern graphic frame templates)
            val callouts = if (args.optBoolean("clear_text_callouts", false)) mutableListOf() else project.textCallouts.toMutableList()
            args.optJSONArray("add_text_callouts")?.let { cArr ->
                for (i in 0 until cArr.length()) {
                    val cObj = cArr.optJSONObject(i) ?: continue
                    val txt = cObj.optString("text", "").trim()
                    val iconId = cObj.optString("icon_id", "").trim()
                    if (txt.isEmpty() && iconId.isEmpty()) continue
                    val s = cObj.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 300L, cObj.optLong("end_ms", s + 2500L))
                    val anchor = TimelineAnchorSpace.fromString(cObj.optString("anchor_space", "SOURCE_TIME"))
                    val anim = AnimationPreset.fromString(cObj.optString("animation", "SLIDE_DOWN"))
                    callouts += TextCalloutItem(
                        text = txt,
                        startMs = s,
                        endMs = e,
                        xFraction = cObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.08f, 0.92f),
                        yFraction = cObj.optDouble("y_fraction", 0.16).toFloat().coerceIn(0.06f, 0.94f),
                        style = CalloutFrameStyle.fromString(cObj.optString("style", "BADGE")).name,
                        accentColorHex = cObj.optString("accent_color_hex", "#00C896"),
                        animation = anim,
                        anchorSpace = anchor,
                        subtitle = cObj.optString("subtitle", "").trim(),
                        iconId = iconId,
                        iconColorHex = cObj.optString("icon_color_hex", "").trim(),
                        badgeNumber = cObj.optString("badge_number", "").trim(),
                        scale = cObj.optDouble("scale", 1.0).toFloat().coerceIn(0.55f, 2.0f),
                        pointerDirection = cObj.optString("pointer_direction", "DOWN").uppercase(),
                        keyframes = OverlayKeyframe.parseList(cObj.optJSONArray("keyframes")),
                        stampType = CalloutStateStamp.fromString(cObj.optString("stamp_type", "NONE")),
                        stampDelayMs = cObj.optLong("stamp_delay_ms", 1200L).coerceIn(150L, 12000L),
                        stampAtMs = if (cObj.has("stamp_at_ms") && !cObj.isNull("stamp_at_ms")) cObj.optLong("stamp_at_ms", 0L).takeIf { it > 0L } else null,
                        stampColorHex = cObj.optString("stamp_color_hex", "#FF4757").ifBlank { "#FF4757" },
                        dimOnStamp = cObj.optBoolean("dim_on_stamp", true),
                        depthLayer = OverlayDepthLayer.fromString(cObj.optString("depth_layer", cObj.optString("depthLayer", "FOREGROUND"))),
                        rotationDegrees = cObj.optDouble("rotation_degrees", cObj.optDouble("rotationDegrees", 0.0)).toFloat().coerceIn(-24f, 24f),
                        stopMotionBoil = cObj.optBoolean("stop_motion_boil", cObj.optBoolean("stopMotionBoil", false))
                    )
                    if (autoAttachSfx) {
                        val stampType = CalloutStateStamp.fromString(cObj.optString("stamp_type", "NONE"))
                        val cueType = when (anim) {
                            AnimationPreset.SLIDE_LEFT, AnimationPreset.SLIDE_RIGHT, AnimationPreset.SLIDE_UP, AnimationPreset.SLIDE_DOWN -> SfxType.SWIPE_SOFT
                            AnimationPreset.TYPEWRITER -> SfxType.TYPING_BURST
                            AnimationPreset.STAMP_SLAM -> SfxType.DRAMATIC_THUD
                            AnimationPreset.DRAW_ON -> SfxType.MARKER_WRITE
                            else -> SfxType.DING
                        }
                        autoSfxQueue += SfxCueItem(type = cueType, startMs = s, volume = 0.42f, anchorSpace = anchor)
                        if (stampType == CalloutStateStamp.REJECT_X || stampType == CalloutStateStamp.STRIKETHROUGH) {
                            val stampAt = (if (cObj.has("stamp_at_ms") && !cObj.isNull("stamp_at_ms")) cObj.optLong("stamp_at_ms", 0L) else s + cObj.optLong("stamp_delay_ms", 1200L)).coerceAtLeast(s)
                            autoSfxQueue += SfxCueItem(type = SfxType.WRONG_BUZZER, startMs = stampAt, volume = 0.48f, anchorSpace = anchor)
                        } else if (stampType == CalloutStateStamp.APPROVE_CHECK) {
                            val stampAt = (if (cObj.has("stamp_at_ms") && !cObj.isNull("stamp_at_ms")) cObj.optLong("stamp_at_ms", 0L) else s + cObj.optLong("stamp_delay_ms", 1200L)).coerceAtLeast(s)
                            autoSfxQueue += SfxCueItem(type = SfxType.DING, startMs = stampAt, volume = 0.40f, anchorSpace = anchor)
                        }
                    }
                }
            }

            // Standalone Bundled Vector Icons
            val iconOverlays = if (args.optBoolean("clear_icon_overlays", false)) mutableListOf() else project.iconOverlays.toMutableList()
            args.optJSONArray("add_icon_overlays")?.let { icoArr ->
                for (i in 0 until icoArr.length()) {
                    val o = icoArr.optJSONObject(i) ?: continue
                    val rawIcon = o.optString("icon_id", "").trim()
                    if (rawIcon.isEmpty()) continue
                    val entry = renderEngine.iconRepository.findIcon(rawIcon)
                        ?: return vidFail(
                            context,
                            "Unknown icon_id: $rawIcon",
                            "Icon '$rawIcon' was not found in the local catalog. Call video_list_graphic_assets to browse valid icon_id values."
                        )
                    val s = o.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 300L, o.optLong("end_ms", s + 2500L))
                    val anchor = TimelineAnchorSpace.fromString(o.optString("anchor_space", "SOURCE_TIME"))
                    iconOverlays += IconOverlayItem(
                        iconId = entry.id,
                        startMs = s,
                        endMs = e,
                        xFraction = o.optDouble("x_fraction", 0.82).toFloat().coerceIn(0.06f, 0.94f),
                        yFraction = o.optDouble("y_fraction", 0.18).toFloat().coerceIn(0.06f, 0.94f),
                        sizeFraction = o.optDouble("size_fraction", 0.13).toFloat().coerceIn(0.05f, 0.45f),
                        accentColorHex = o.optString("accent_color_hex", "#00E5A3"),
                        iconColorHex = o.optString("icon_color_hex", "#FFFFFF"),
                        backdropShape = IconBackdropShape.fromString(o.optString("backdrop_shape", "CIRCLE")),
                        rotationDegrees = o.optDouble("rotation_degrees", 0.0).toFloat().coerceIn(-180f, 180f),
                        opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0.1f, 1.0f),
                        animation = AnimationPreset.fromString(o.optString("animation", "BOUNCE")),
                        anchorSpace = anchor,
                        keyframes = OverlayKeyframe.parseList(o.optJSONArray("keyframes"))
                    )
                    if (autoAttachSfx) autoSfxQueue += SfxCueItem(type = SfxType.POP, startMs = s, volume = 0.45f, anchorSpace = anchor)
                }
            }

            // Luminous VFX Overlays
            val vfxOverlays = if (args.optBoolean("clear_vfx_overlays", false)) mutableListOf() else project.vfxOverlays.toMutableList()
            args.optJSONArray("add_vfx_overlays")?.let { vArr ->
                for (i in 0 until vArr.length()) {
                    val v = vArr.optJSONObject(i) ?: continue
                    val s = v.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 200L, v.optLong("end_ms", s + 650L))
                    val type = VfxEffectType.fromString(v.optString("effect_type", "GLOW_FLASH"))
                    val anchor = TimelineAnchorSpace.fromString(v.optString("anchor_space", "SOURCE_TIME"))
                    vfxOverlays += VfxOverlayItem(
                        effectType = type,
                        startMs = s,
                        endMs = e,
                        xFraction = v.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                        yFraction = v.optDouble("y_fraction", 0.2).toFloat().coerceIn(0.02f, 0.98f),
                        radiusFraction = v.optDouble("radius_fraction", 0.24).toFloat().coerceIn(0.06f, 0.85f),
                        colorHex = v.optString("color_hex", "#FFD43B"),
                        intensity = v.optDouble("intensity", 0.85).toFloat().coerceIn(0.1f, 1.0f),
                        anchorSpace = anchor
                    )
                    if (autoAttachSfx) {
                        val sfxType = when (type) {
                            VfxEffectType.SPARKLE_BURST, VfxEffectType.GLOW_FLASH -> SfxType.SPARKLE
                            VfxEffectType.CONFETTI_BURST -> SfxType.LEVEL_UP_FANFARE
                            VfxEffectType.LIGHT_SWEEP, VfxEffectType.SPEED_LINES -> SfxType.WHOOSH
                            VfxEffectType.VIGNETTE_PULSE, VfxEffectType.CINEMA_LETTERBOX -> SfxType.HEARTBEAT
                            VfxEffectType.CHROMATIC_GLITCH, VfxEffectType.SCANLINE_HUD -> SfxType.GLITCH_ZAP
                            VfxEffectType.FOCUS_RING, VfxEffectType.NEON_BORDER_PULSE -> SfxType.DING
                            VfxEffectType.FLOATING_PARTICLES, VfxEffectType.FILM_GRAIN, VfxEffectType.RAIN_STREAKS, VfxEffectType.LIGHT_LEAK_WARM, VfxEffectType.EMBERS_RISE -> null
                            VfxEffectType.IMPACT_SHOCKWAVE -> SfxType.SUB_DROP
                            VfxEffectType.RADAR_SWEEP -> SfxType.COUNTDOWN_BEEP
                            VfxEffectType.SPOTLIGHT_DIM -> SfxType.REVERSE_WHOOSH
                            VfxEffectType.EDGE_COLOR_FLASH -> SfxType.SOFT_CLAP
                            VfxEffectType.FILM_SCRATCH_DUST -> null
                            VfxEffectType.PRISM_ABERRATION -> SfxType.GLITCH_ZAP
                            VfxEffectType.RADIAL_BLUR_FOCUS -> SfxType.WHOOSH
                            VfxEffectType.CAMERA_VIEWFINDER -> SfxType.CAMERA_FOCUS_BEEP
                            VfxEffectType.VHS_CRT_NOISE -> SfxType.VINYL_CRACKLE
                            VfxEffectType.ANAMORPHIC_FLARE -> SfxType.MAGIC_SHIMMER
                            VfxEffectType.SNOW_DRIFT, VfxEffectType.GRADIENT_MESH_GLOW -> null
                            VfxEffectType.HALFTONE_COMIC -> SfxType.STAMP_THUMP
                            VfxEffectType.SPLIT_RGB_FLASH -> SfxType.ELECTRIC_SPARK
                        }
                        if (sfxType != null) {
                            autoSfxQueue += SfxCueItem(type = sfxType, startMs = s, volume = 0.45f, anchorSpace = anchor)
                        }
                    }
                }
            }

            // Camera Framing Moves (digital punch-in zoom, Ken Burns drift, micro shake, slow pull-out)
            val cameraMoves = if (args.optBoolean("clear_camera_moves", false)) mutableListOf() else project.cameraMoves.toMutableList()
            args.optJSONArray("add_camera_moves")?.let { cArr ->
                for (i in 0 until cArr.length()) {
                    val o = cArr.optJSONObject(i) ?: continue
                    val s = o.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 250L, o.optLong("end_ms", s + 1200L))
                    cameraMoves += CameraMoveItem(
                        type = CameraMoveType.fromString(o.optString("type", "PUNCH_IN_ZOOM")),
                        startMs = s,
                        endMs = e,
                        zoomAmount = o.optDouble("zoom_amount", 1.14).toFloat().coerceIn(1.0f, 1.55f),
                        focusX = o.optDouble("focus_x", 0.5).toFloat().coerceIn(0.15f, 0.85f),
                        focusY = o.optDouble("focus_y", 0.42).toFloat().coerceIn(0.15f, 0.85f),
                        intensity = o.optDouble("intensity", 0.7).toFloat().coerceIn(0.1f, 1.0f),
                        anchorSpace = TimelineAnchorSpace.fromString(o.optString("anchor_space", "SOURCE_TIME"))
                    )
                }
            }

            // Scene Transitions (classic overlay + dual-frame morphs)
            val transitions = if (args.optBoolean("clear_transitions", false)) mutableListOf() else project.transitions.toMutableList()
            args.optJSONArray("add_transitions")?.let { tArr ->
                for (i in 0 until tArr.length()) {
                    val o = tArr.optJSONObject(i) ?: continue
                    val type = TransitionType.fromString(o.optString("type", "CIRCLE_CAROUSEL_LEFT"))
                    if (type == TransitionType.NONE) continue
                    val atMs = o.optLong("at_ms", 0L).coerceAtLeast(0L)
                    val durMs = o.optInt("duration_ms", type.defaultDurationMs.coerceAtLeast(240)).coerceIn(180, 1600)
                    val mood = TransitionMood.fromString(o.optString("mood", "CLEAN"))
                    val anchor = TimelineAnchorSpace.fromString(o.optString("anchor_space", "SOURCE_TIME"))
                    transitions += TransitionCueItem(
                        type = type,
                        atMs = atMs,
                        durationMs = durMs,
                        colorHex = o.optString("color_hex", themeAccent).ifBlank { themeAccent },
                        secondaryColorHex = o.optString("secondary_color_hex", themeHighlight).ifBlank { themeHighlight },
                        mood = mood,
                        pairedFx = o.optBoolean("paired_fx", true),
                        backdropStyle = TransitionBackdropStyle.fromString(o.optString("backdrop_style", "DARK_BLUR")),
                        reason = o.optString("reason", "").trim(),
                        anchorSpace = anchor
                    )
                    if (autoAttachSfx) {
                        autoSfxQueue += SfxCueItem(
                            type = if (mood == TransitionMood.CLEAN) SfxType.SWIPE_SOFT else SfxType.REVERSE_WHOOSH,
                            startMs = (atMs - durMs / 2L).coerceAtLeast(0L),
                            volume = 0.50f,
                            anchorSpace = anchor
                        )
                        when (mood) {
                            TransitionMood.EPIC -> autoSfxQueue += SfxCueItem(type = SfxType.SUB_DROP, startMs = atMs, volume = 0.64f, anchorSpace = anchor)
                            TransitionMood.ENERGETIC -> autoSfxQueue += SfxCueItem(type = SfxType.LEVEL_UP_FANFARE, startMs = atMs + 40L, volume = 0.40f, anchorSpace = anchor)
                            TransitionMood.TECH -> autoSfxQueue += SfxCueItem(type = SfxType.GLITCH_ZAP, startMs = atMs, volume = 0.44f, anchorSpace = anchor)
                            TransitionMood.COMEDY -> autoSfxQueue += SfxCueItem(type = SfxType.RECORD_SCRATCH, startMs = atMs, volume = 0.50f, anchorSpace = anchor)
                            TransitionMood.CINEMATIC -> autoSfxQueue += SfxCueItem(type = SfxType.RISER, startMs = (atMs - durMs / 2L - 100L).coerceAtLeast(0L), volume = 0.40f, anchorSpace = anchor)
                            TransitionMood.CLEAN -> Unit
                        }
                    }
                }
            }

            // Animated Counters
            val counters = if (args.optBoolean("clear_counters", false)) mutableListOf() else project.counters.toMutableList()
            args.optJSONArray("add_counters")?.let { nArr ->
                for (i in 0 until nArr.length()) {
                    val o = nArr.optJSONObject(i) ?: continue
                    val s = o.optLong("start_ms", 0L).coerceAtLeast(0L)
                    val e = max(s + 500L, o.optLong("end_ms", s + 2200L))
                    counters += AnimatedCounterItem(
                        startValue = o.optDouble("start_value", 0.0),
                        targetValue = o.optDouble("target_value", 100.0),
                        decimals = o.optInt("decimals", 0).coerceIn(0, 2),
                        prefix = o.optString("prefix", ""),
                        suffix = o.optString("suffix", ""),
                        label = o.optString("label", ""),
                        startMs = s,
                        endMs = e,
                        xFraction = o.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.10f, 0.90f),
                        yFraction = o.optDouble("y_fraction", 0.24).toFloat().coerceIn(0.08f, 0.90f),
                        accentColorHex = o.optString("accent_color_hex", themeAccent).ifBlank { themeAccent },
                        scale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 2.0f),
                        animation = AnimationPreset.fromString(o.optString("animation", "POP")),
                        anchorSpace = TimelineAnchorSpace.fromString(o.optString("anchor_space", "SOURCE_TIME"))
                    )
                }
            }

            // Animated Charts & Data Visualizations
            val charts = if (args.optBoolean("clear_charts", false)) mutableListOf() else project.charts.toMutableList()
            args.optJSONArray("add_charts")?.let { chArr ->
                for (i in 0 until chArr.length()) {
                    val o = chArr.optJSONObject(i) ?: continue
                    val parsed = AnimatedChartItem.fromJson(o)
                    charts += if (!o.has("accent_color_hex") && !o.has("accentColorHex")) {
                        parsed.copy(accentColorHex = themeAccent)
                    } else parsed
                }
            }

            // Draw-On Animated Shapes & Annotations
            val shapes = if (args.optBoolean("clear_shapes", false)) mutableListOf() else project.shapes.toMutableList()
            args.optJSONArray("add_shapes")?.let { shArr ->
                for (i in 0 until shArr.length()) {
                    val o = shArr.optJSONObject(i) ?: continue
                    val shape = DrawOnShapeItem.fromJson(o)
                    shapes += shape
                    if (autoAttachSfx) {
                        val sfxType = when (shape.shapeType) {
                            DrawOnShapeType.CROSS_OUT_X, DrawOnShapeType.STRIKETHROUGH -> SfxType.WRONG_BUZZER
                            DrawOnShapeType.HEARTBEAT_PULSE -> SfxType.HEARTBEAT
                            DrawOnShapeType.WARNING_TRIANGLE -> SfxType.COUNTDOWN_BEEP
                            DrawOnShapeType.CHECKMARK -> SfxType.DING
                            DrawOnShapeType.PLUS_BURST -> SfxType.SPARKLE
                            DrawOnShapeType.TAP_RIPPLE -> SfxType.NOTIFICATION_PING
                            DrawOnShapeType.POINTER_CLICK_ARROW -> SfxType.CLICK
                            else -> SfxType.MARKER_WRITE
                        }
                        autoSfxQueue += SfxCueItem(type = sfxType, startMs = shape.startMs, volume = 0.44f, anchorSpace = shape.anchorSpace)
                    }
                }
            }

            // True Kinetic Word-by-Word Typography
            val kineticTexts = if (args.optBoolean("clear_kinetic_texts", false)) mutableListOf() else project.kineticTexts.toMutableList()
            args.optJSONArray("add_kinetic_texts")?.let { kArr ->
                for (i in 0 until kArr.length()) {
                    val o = kArr.optJSONObject(i) ?: continue
                    KineticTextItem.fromJson(o)?.let { item ->
                        kineticTexts += if (!o.has("accent_color_hex") && !o.has("accentColorHex")) {
                            item.copy(accentColorHex = themeHighlight)
                        } else item
                    }
                }
            }

            // Content kind, hybrid scene modes, freeze frames & standalone spotlights (v1.5 core)
            val nextContentKind = if (args.has("content_kind")) {
                VideoContentKind.fromString(args.optString("content_kind"))
            } else project.contentKind
            val nextSceneModeSegments = if (args.has("scene_mode_segments")) {
                SceneModeSegment.parseList(args.optJSONArray("scene_mode_segments"))
            } else project.sceneModeSegments
            val freezeFrames = if (args.optBoolean("clear_freeze_frames", false)) {
                mutableListOf()
            } else project.freezeFrames.toMutableList()
            args.optJSONArray("add_freeze_frames")?.let { fArr ->
                for (i in 0 until fArr.length()) {
                    val o = fArr.optJSONObject(i) ?: continue
                    FreezeFrameSegment.fromJson(o)?.let { freezeFrames += it }
                }
            }
            val spotlights = if (args.optBoolean("clear_spotlights", false)) {
                mutableListOf()
            } else project.spotlights.toMutableList()
            args.optJSONArray("add_spotlights")?.let { spArr ->
                for (i in 0 until spArr.length()) {
                    val o = spArr.optJSONObject(i) ?: continue
                    SpotlightOverlayItem.fromJson(o)?.let { spotlights += it }
                }
            }

            // High-Level Studio Edit Macros (29 macros in v1.5 core)
            val macroOmitRanges = mutableListOf<Pair<Long, Long>>()
            val sfxCues = if (args.optBoolean("clear_sfx_cues", false)) mutableListOf() else project.sfxCues.toMutableList()
            val pendingFreezeAlignments = mutableListOf<com.example.videoagent.MacroApplicationResult>()
            args.optJSONArray("apply_macros")?.let { mArr ->
                for (i in 0 until mArr.length()) {
                    val mObj = mArr.optJSONObject(i) ?: continue
                    val res = VideoEditMacros.applyMacro(
                        macroObj = mObj,
                        defaultAccent = themeAccent,
                        defaultHighlight = themeHighlight,
                        defaultSecondary = themeSecondary
                    ) ?: continue
                    if (res.freezeFrames.isNotEmpty()) {
                        freezeFrames += res.freezeFrames
                        pendingFreezeAlignments += res
                    } else {
                        callouts += res.callouts
                        iconOverlays += res.icons
                        counters += res.counters
                        charts += res.charts
                        shapes += res.shapes
                        kineticTexts += res.kineticTexts
                        vfxOverlays += res.vfx
                        sfxCues += res.sfx
                        cameraMoves += res.cameraMoves
                        transitions += res.transitions
                        spotlights += res.spotlights
                        for (rawImg in res.imageOverlays) {
                            val assetRef = rawImg.assetId.ifBlank { rawImg.imagePath }
                            val asset = projectManager.findOfflineAsset(assetRef, OfflineAssetType.OVERLAY_IMAGE)
                            val resolvedPath = asset?.filePath ?: rawImg.imagePath
                            if (!File(resolvedPath).exists()) {
                                return vidFail(
                                    context,
                                    "Macro overlay image not found: $assetRef",
                                    "Macro '${res.macroId}' references overlay '$assetRef' which was not found in offline assets. Fetch it first with video_download_image_asset or video_fetch_brand_icon."
                                )
                            }
                            imgs += rawImg.copy(assetId = asset?.id ?: rawImg.assetId, imagePath = resolvedPath)
                        }
                    }
                    macroOmitRanges += res.omitSubtitleRanges
                }
            }
            // Align tutorial_freeze_spotlight OUTPUT_TIME overlays onto the actual inserted freeze slice window.
            // If a freeze was deduplicated (<80ms apart) or fell outside trim/cuts, drop its orphan overlays safely.
            val skippedFreezeWarnings = mutableListOf<String>()
            if (pendingFreezeAlignments.isNotEmpty()) {
                val previewForSlices = project.copy(
                    sourceClip = clip,
                    cuts = cuts,
                    speedSegments = speeds,
                    freezeFrames = freezeFrames
                )
                for (res in pendingFreezeAlignments) {
                    val ff = res.freezeFrames.first()
                    val win = previewForSlices.findFreezeOutputWindow(ff.id)
                    if (win == null) {
                        freezeFrames.removeAll { it.id == ff.id }
                        skippedFreezeWarnings += "Skipped freeze macro at ${ff.atMs}ms (outside kept trim/cuts or <80ms from another freeze)."
                        continue
                    }
                    val deltaMs = win.startMs - ff.atMs
                    val clampMin = win.startMs
                    val clampMax = win.endMs
                    fun shiftInterval(s: Long, e: Long): Pair<Long, Long> {
                        val ns = (s + deltaMs).coerceIn(clampMin, max(clampMin, clampMax - 60L))
                        val ne = (e + deltaMs).coerceIn(ns + 60L, max(ns + 60L, clampMax))
                        return ns to ne
                    }
                    callouts += res.callouts.map { item ->
                        if (item.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME) {
                            val (ns, ne) = shiftInterval(item.startMs, item.endMs)
                            item.copy(startMs = ns, endMs = ne)
                        } else item
                    }
                    shapes += res.shapes.map { item ->
                        if (item.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME) {
                            val (ns, ne) = shiftInterval(item.startMs, item.endMs)
                            item.copy(startMs = ns, endMs = ne)
                        } else item
                    }
                    spotlights += res.spotlights.map { item ->
                        if (item.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME) {
                            val (ns, ne) = shiftInterval(item.startMs, item.endMs)
                            item.copy(startMs = ns, endMs = ne)
                        } else item
                    }
                    sfxCues += res.sfx.map { item ->
                        if (item.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME) {
                            item.copy(startMs = (item.startMs + deltaMs).coerceIn(clampMin, clampMax))
                        } else item
                    }
                    iconOverlays += res.icons
                    counters += res.counters
                    charts += res.charts
                    kineticTexts += res.kineticTexts
                    vfxOverlays += res.vfx
                    cameraMoves += res.cameraMoves
                    transitions += res.transitions
                }
            }
            if (macroOmitRanges.isNotEmpty()) {
                subs.removeAll { seg ->
                    val mid = (seg.startMs + seg.endMs) / 2L
                    macroOmitRanges.any { (rs, re) -> mid in rs..re }
                }
            }

            // Procedural Offline SFX Cues
            args.optJSONArray("add_sfx_cues")?.let { sArr ->
                for (i in 0 until sArr.length()) {
                    val sc = sArr.optJSONObject(i) ?: continue
                    val s = sc.optLong("start_ms", 0L).coerceAtLeast(0L)
                    sfxCues += SfxCueItem(
                        type = SfxType.fromString(sc.optString("type", "POP")),
                        startMs = s,
                        volume = sc.optDouble("volume", 0.55).toFloat().coerceIn(0.05f, 1.5f),
                        anchorSpace = TimelineAnchorSpace.fromString(sc.optString("anchor_space", "SOURCE_TIME"))
                    )
                }
            }
            sfxCues += autoSfxQueue

            // Progress Bar (auto-synced to theme/subtitle accent color by default)
            val nextProgressBar = args.optJSONObject("progress_bar")?.let { pb ->
                val hasExplicitHex = pb.has("color_hex") && pb.optString("color_hex", "").isNotBlank()
                val autoSync = pb.optBoolean("auto_sync_color", if (hasExplicitHex) false else true)
                ProgressBarConfig(
                    enabled = pb.optBoolean("enabled", project.progressBar.enabled),
                    position = pb.optString("position", project.progressBar.position).uppercase().let { if (it == "TOP") "TOP" else "BOTTOM" },
                    colorHex = if (hasExplicitHex) pb.optString("color_hex") else themeAccent,
                    heightFraction = pb.optDouble("height_fraction", project.progressBar.heightFraction.toDouble()).toFloat().coerceIn(0.002f, 0.02f),
                    autoSyncColor = autoSync,
                    segmentedChapters = pb.optInt("segmented_chapters", pb.optInt("segmentedChapters", project.progressBar.segmentedChapters)).let { if (it in 2..12) it else 0 },
                    showStepLabel = pb.optBoolean("show_step_label", pb.optBoolean("showStepLabel", project.progressBar.showStepLabel))
                )
            } ?: project.progressBar

            // Color grade
            val nextColor = project.colorGrade.copy(
                preset = if (args.has("color_preset")) ColorFilterPreset.fromString(args.optString("color_preset")) else project.colorGrade.preset,
                brightness = if (args.has("brightness")) args.optDouble("brightness", 0.0).toFloat().coerceIn(-0.45f, 0.45f) else project.colorGrade.brightness,
                contrast = if (args.has("contrast")) args.optDouble("contrast", 1.0).toFloat().coerceIn(0.55f, 1.75f) else project.colorGrade.contrast,
                saturation = if (args.has("saturation")) args.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 1.9f) else project.colorGrade.saturation
            )

            // Audio mix
            var nextMix = project.audioMix
            if (args.optBoolean("clear_music", false)) {
                nextMix = nextMix.copy(musicAssetId = null, musicFilePath = null, musicTitle = "")
            }
            if (args.has("music_asset_id")) {
                val musicRef = args.optString("music_asset_id", "").trim()
                if (musicRef.isNotBlank()) {
                    val asset = projectManager.findOfflineAsset(musicRef, OfflineAssetType.MUSIC)
                        ?: return vidFail(context, "Music asset not found: $musicRef", "Music asset '$musicRef' not found in offline assets. Call video_list_saved_assets or video_download_audio_asset.")
                    nextMix = nextMix.copy(
                        musicAssetId = asset.id,
                        musicFilePath = asset.filePath,
                        musicTitle = asset.title
                    )
                }
            }
            nextMix = nextMix.copy(
                originalVolume = if (args.has("original_volume")) args.optDouble("original_volume", 1.0).toFloat().coerceIn(0f, 2f) else nextMix.originalVolume,
                musicVolume = if (args.has("music_volume")) args.optDouble("music_volume", 0.35).toFloat().coerceIn(0f, 1.5f) else nextMix.musicVolume,
                musicStartOffsetMs = if (args.has("music_start_offset_ms")) args.optLong("music_start_offset_ms", 0L).coerceAtLeast(0L) else nextMix.musicStartOffsetMs,
                autoDuckOnSpeech = if (args.has("auto_duck_on_speech")) args.optBoolean("auto_duck_on_speech", true) else nextMix.autoDuckOnSpeech,
                fadeInMs = if (args.has("fade_in_ms")) args.optLong("fade_in_ms", 500L).coerceIn(0L, 5000L) else nextMix.fadeInMs,
                fadeOutMs = if (args.has("fade_out_ms")) args.optLong("fade_out_ms", 800L).coerceIn(0L, 5000L) else nextMix.fadeOutMs
            )

            val updatedProject = project.copy(
                sourceClip = clip,
                cuts = cuts,
                speedSegments = speeds,
                aspectRatio = nextAspect,
                exportResolution = nextRes,
                subtitleStyle = nextSubStyle,
                subtitles = subs,
                imageOverlays = imgs,
                textCallouts = callouts,
                iconOverlays = iconOverlays,
                vfxOverlays = vfxOverlays,
                sfxCues = sfxCues,
                colorTheme = nextColorTheme,
                cameraMoves = cameraMoves,
                transitions = transitions,
                counters = counters,
                charts = charts,
                shapes = shapes,
                kineticTexts = kineticTexts,
                progressBar = nextProgressBar,
                colorGrade = nextColor,
                audioMix = nextMix,
                autoReframe = nextAutoReframe,
                reframeKeyframes = smoothedReframeKeyframes,
                agentVersion = VIDEO_AGENT_VERSION,
                contentKind = nextContentKind,
                sceneModeSegments = nextSceneModeSegments,
                freezeFrames = freezeFrames.sortedBy { it.atMs },
                spotlights = spotlights
            )
            projectManager.saveProject(updatedProject)

            val outDur = updatedProject.computeOutputDurationMs()
            val qualityIssues = VideoTimelineQualityChecks.auditTimeline(updatedProject)
            val summaryJson = JSONObject()
                .put("agent_version", VIDEO_AGENT_VERSION)
                .put("content_kind", nextContentKind.name)
                .put("output_duration_ms", outDur)
                .put("cuts_count", cuts.size)
                .put("speed_segments_count", speeds.size)
                .put("freeze_frames_count", freezeFrames.size)
                .put("spotlights_count", spotlights.size)
                .put("has_behind_subject_overlay", updatedProject.hasAnyBehindSubjectOverlay())
                .put("subtitles_count", subs.size)
                .put("subtitle_style", nextSubStyle.name)
                .put("color_theme", nextColorTheme.name)
                .put("image_overlays_count", imgs.size)
                .put("text_callouts_count", callouts.size)
                .put("icon_overlays_count", iconOverlays.size)
                .put("vfx_overlays_count", vfxOverlays.size)
                .put("sfx_cues_count", sfxCues.size)
                .put("camera_moves_count", cameraMoves.size)
                .put("transitions_count", transitions.size)
                .put("counters_count", counters.size)
                .put("charts_count", charts.size)
                .put("shapes_count", shapes.size)
                .put("kinetic_texts_count", kineticTexts.size)
                .put("progress_bar_enabled", nextProgressBar.enabled)
                .put("progress_bar_effective_color_hex", VideoColorHarmony.resolveProgressBarColor(updatedProject))
                .put("aspect_ratio", nextAspect.name)
                .put("auto_reframe_enabled", nextAutoReframe.enabled)
                .put("reframe_keyframes_count", smoothedReframeKeyframes.size)
                .put("color_preset", nextColor.preset.name)
                .put("music_title", nextMix.musicTitle)
                .put("auto_duck_on_speech", nextMix.autoDuckOnSpeech)
                .put("freeze_output_windows", JSONArray().apply {
                    updatedProject.buildPlaybackSlices().filter { it.isFreezeFrame }.forEach { sl ->
                        sl.freezeFrame?.let { ff ->
                            put(
                                JSONObject()
                                    .put("id", ff.id)
                                    .put("at_ms", ff.atMs)
                                    .put("output_start_ms", sl.outputStartMs)
                                    .put("output_end_ms", sl.outputEndMs)
                                    .put("audio_mode", ff.audioMode.name)
                            )
                        }
                    }
                })
                .put("skipped_freezes", JSONArray(skippedFreezeWarnings))
                .put("quality_issues", JSONArray().apply { qualityIssues.forEach { put(it.toJson()) } })

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = summaryJson,
                summaryForUser = "Updated timeline (${outDur / 1000}s, ${subs.size} subs, ${imgs.size + callouts.size + iconOverlays.size + vfxOverlays.size + charts.size + shapes.size + kineticTexts.size} fx/graphics, ${sfxCues.size} sfx, ${cuts.size} cuts)",
                summaryForModel = summaryJson.toString(),
                targetPathOrScope = convId,
                evidenceJson = summaryJson
            )
        }
    },

    // 5. Render Composited Preview Frame PNG
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_preview_frame",
            displayName = "Render Preview Frame",
            description = "Renders a composite PNG preview frame at the specified output timestamp showing exact aspect crop, color grading, subtitles, callout cards, and image overlays for verification.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "timestamp_ms" to vidInt("Output timeline timestamp in ms (default 1500ms).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val project = projectManager.loadOrCreateProject(convId)
            if (project.sourceClip == null) return vidFail(context, "No source video.", "No source video attached.")
            val outDur = project.computeOutputDurationMs().coerceAtLeast(1000L)
            val ts = args.optLong("timestamp_ms", min(1500L, outDur / 2L)).coerceIn(0L, outDur - 1L)
            val pngFile = File(projectManager.previewsDir(convId), "preview_${ts}_${System.currentTimeMillis()}.png")

            val resFile = renderEngine.renderPreviewFrame(project, ts, pngFile).getOrElse { err ->
                return vidFail(context, "Preview failed: ${err.message}", err.message ?: "Preview frame failed")
            }
            projectManager.updatePreviewFramePath(resFile.absolutePath)

            val slices = project.buildPlaybackSlices()
            val activeSubs = project.subtitles.count {
                val interval = project.resolveInterval(it.startMs, it.endMs, it.anchorSpace, slices)
                interval != null && ts in interval.startMs..interval.endMs
            }
            val activeOverlays = project.imageOverlays.count {
                val interval = project.resolveInterval(it.startMs, it.endMs, it.anchorSpace, slices)
                interval != null && ts in interval.startMs..interval.endMs
            } + project.textCallouts.count {
                val interval = project.resolveInterval(it.startMs, it.endMs, it.anchorSpace, slices)
                interval != null && ts in interval.startMs..interval.endMs
            } + project.iconOverlays.count {
                val interval = project.resolveInterval(it.startMs, it.endMs, it.anchorSpace, slices)
                interval != null && ts in interval.startMs..interval.endMs
            } + project.vfxOverlays.count {
                val interval = project.resolveInterval(it.startMs, it.endMs, it.anchorSpace, slices)
                interval != null && ts in interval.startMs..interval.endMs
            }
            val (outW, outH) = project.resolveOutputDimensions()

            val json = JSONObject()
                .put("preview_png_path", resFile.absolutePath)
                .put("timestamp_ms", ts)
                .put("output_width", outW)
                .put("output_height", outH)
                .put("active_subtitles_at_frame", activeSubs)
                .put("active_graphics_at_frame", activeOverlays)
                .put("file_size_bytes", resFile.length())

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = json,
                summaryForUser = "Preview frame rendered at ${ts}ms (${outW}x${outH})",
                summaryForModel = json.toString(),
                targetPathOrScope = resFile.absolutePath,
                evidenceJson = json
            )
        }
    },

    // 6. Generate AI Overlay Image into Persistent Offline Overlays Folder
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_generate_overlay_image",
            displayName = "Generate Video Overlay Graphic",
            description = "Generates an illustration, sticker, product badge, or visual scene card via the configured AI Image Service (or free Pollinations.ai fallback) and saves it into the persistent internal Video Agent overlays folder for immediate and offline reuse.",
            category = ToolCategory.IMAGE,
            executionType = ToolExecutionType.AI_MODEL,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 95_000L,
            inputSchema = vidSchema(
                mapOf(
                    "prompt" to vidStr("Detailed English visual prompt describing the overlay graphic, illustration, or icon."),
                    "title" to vidStr("Short readable asset title for offline library (e.g., 'Rocket Launch Sticker')."),
                    "width" to vidInt("Optional width in px (256..1536, default 768)."),
                    "height" to vidInt("Optional height in px (256..1536, default 768).")
                ),
                required = listOf("prompt", "title")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val repo = imageGenRepository
                ?: return vidFail(context, "Image service unavailable", "ImageGenerationRepository is not configured.")
            val settings = settingsRepo?.settingsFlow?.firstOrNull()
            if (settings != null && !settings.videoAgentImageGenEnabled) {
                return vidFail(
                    context,
                    "Video Agent image generation is disabled in Settings.",
                    "Image generation for Video Agent is disabled in Settings -> Video Agent."
                )
            }
            val prompt = args.optString("prompt").trim()
            if (prompt.isEmpty()) return vidFail(context, "Prompt required", "prompt cannot be empty.")
            val title = args.optString("title").trim().ifBlank { "Video Graphic" }
            val w = args.optInt("width", 768).coerceIn(256, 1536)
            val h = args.optInt("height", 768).coerceIn(256, 1536)

            val serviceId = settings?.videoAgentImageGenServiceId?.takeIf { it.isNotBlank() }
            val modelId = settings?.videoAgentImageGenModelId?.takeIf { it.isNotBlank() }

            val payload = repo.generateImage(
                prompt = prompt,
                serviceId = serviceId,
                modelId = modelId,
                width = w,
                height = h
            ).getOrElse { err ->
                return vidFail(context, "Image generation failed: ${err.message}", err.message ?: "Image generation failed")
            }

            val saved = projectManager.saveGeneratedOverlayAsset(
                bytes = payload.bytes,
                title = title,
                promptUsed = prompt
            )

            val out = JSONObject()
                .put("asset_id", saved.id)
                .put("type", saved.type.name)
                .put("title", saved.title)
                .put("file_path", saved.filePath)
                .put("width", saved.width)
                .put("height", saved.height)
                .put("size_bytes", saved.sizeBytes)
                .put("service_name", payload.serviceName)
                .put("model_id", payload.modelId)

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Generated overlay '${saved.title}' (${saved.id}) via ${payload.serviceName}",
                summaryForModel = out.toString(),
                targetPathOrScope = saved.filePath,
                evidenceJson = out
            )
        }
    },

    // 6b. Search Open-License Real Photos (Wikimedia Commons) with Orientation & Attribution
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_search_images",
            displayName = "Search Web Photos",
            description = "Searches open-license real raster photos on Wikimedia Commons (public figures, speeches, events, places, hardware, landmarks) and returns direct HTTPS image URLs, dimensions, orientation, license, and attribution so the editor never hallucinates URLs.",
            category = ToolCategory.IMAGE,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 35_000L,
            inputSchema = vidSchema(
                mapOf(
                    "query" to vidStr("Concise English search query (e.g., 'Donald Trump speech microphone', 'Golden Gate Bridge sunset', 'NASA rocket launch')."),
                    "orientation" to vidStr("Optional preferred orientation: 'ANY' (default), 'PORTRAIT', 'LANDSCAPE', or 'SQUARE'."),
                    "limit" to vidInt("Max photos to return (1..12, default 6).")
                ),
                required = listOf("query")
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val query = args.optString("query").trim()
            if (query.isEmpty()) return vidFail(context, "Query required", "query cannot be empty.")
            val orientation = args.optString("orientation", "ANY").trim().uppercase(Locale.US)
            val limit = args.optInt("limit", 6).coerceIn(1, 12)
            return try {
                val results = VideoWebMediaClient.searchWikimediaImages(query = query, orientation = orientation, limit = limit)
                val out = JSONObject()
                    .put("query", query)
                    .put("count", results.size)
                    .put("results", JSONArray().apply { results.forEach { put(it.toJson()) } })
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Found ${results.size} photo(s) for '$query'",
                    summaryForModel = out.toString()
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                vidFail(context, "Image search failed: ${e.message}", e.message ?: "Image search failed")
            }
        }
    },

    // 6c. Safely Download Public HTTPS Image into Persistent Offline Overlays Library
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_download_image_asset",
            displayName = "Download Web Photo / Image",
            description = "Safely downloads a direct public HTTPS raster image (PNG, JPEG, or WebP) into the persistent offline Video Agent OVERLAY_IMAGE library with SSRF protection, redirect validation, HTML/SVG rejection, and size caps.",
            category = ToolCategory.IMAGE,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 50_000L,
            inputSchema = vidSchema(
                mapOf(
                    "url" to vidStr("Direct public HTTPS image URL (typically returned by video_search_images)."),
                    "title" to vidStr("Short readable asset title for the offline library (e.g., 'Trump Speech Photo')."),
                    "attribution" to vidStr("Optional license/author credit from video_search_images.")
                ),
                required = listOf("url", "title")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val url = args.optString("url").trim()
            val title = args.optString("title").trim().ifBlank { "Web Photo" }
            val attribution = args.optString("attribution", "").trim()
            if (url.isEmpty()) return vidFail(context, "URL required", "url cannot be empty.")
            return try {
                val downloaded = VideoWebMediaClient.downloadPublicImageSafely(url)
                val saved = projectManager.saveDownloadedOverlayImageAsset(
                    bytes = downloaded.bytes,
                    extension = downloaded.extension,
                    title = title,
                    sourceUrl = downloaded.finalUrl,
                    attribution = attribution
                )
                val out = JSONObject()
                    .put("asset_id", saved.id)
                    .put("type", saved.type.name)
                    .put("title", saved.title)
                    .put("file_path", saved.filePath)
                    .put("width", saved.width)
                    .put("height", saved.height)
                    .put("size_bytes", saved.sizeBytes)
                    .put("final_url", downloaded.finalUrl)
                    .put("attribution", attribution)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Saved offline photo '${saved.title}' (${saved.width}x${saved.height}, ${saved.id})",
                    summaryForModel = out.toString(),
                    targetPathOrScope = saved.filePath,
                    evidenceJson = out
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                vidFail(context, "Image download failed: ${e.message}", e.message ?: "Image download failed")
            }
        }
    },

    // 6d. Fetch Official Brand / App Logo or Website Icon into Offline Overlays Library
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_fetch_brand_icon",
            displayName = "Fetch Brand / App Logo",
            description = "Fetches the real high-res official logo/icon for any brand, AI model, app, or domain (e.g., 'ChatGPT', 'OpenAI', 'Claude', 'GitHub', 'Gemini', 'Sora', 'Runway', 'linear.app') and saves it into the offline OVERLAY_IMAGE library ready for ICON_BADGE or logo_vs_compare.",
            category = ToolCategory.IMAGE,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 35_000L,
            inputSchema = vidSchema(
                mapOf(
                    "brand" to vidStr("Brand name or website domain (e.g., 'ChatGPT', 'Claude', 'GitHub', 'nvidia.com')."),
                    "title" to vidStr("Optional friendly title (defaults to brand name)."),
                    "size_px" to vidInt("Preferred icon resolution (64..512, default 256).")
                ),
                required = listOf("brand")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val brand = args.optString("brand").trim()
            if (brand.isEmpty()) return vidFail(context, "Brand required", "brand cannot be empty.")
            val title = args.optString("title", "").trim().ifBlank { "$brand Logo" }
            val sizePx = args.optInt("size_px", 256).coerceIn(64, 512)
            return try {
                val (domain, downloaded) = VideoWebMediaClient.fetchBrandLogoPayload(brand, preferredSizePx = sizePx)
                val saved = projectManager.saveDownloadedOverlayImageAsset(
                    bytes = downloaded.bytes,
                    extension = downloaded.extension,
                    title = title,
                    sourceUrl = downloaded.finalUrl,
                    attribution = "Brand logo ($domain)"
                )
                val out = JSONObject()
                    .put("asset_id", saved.id)
                    .put("type", saved.type.name)
                    .put("brand", brand)
                    .put("domain", domain)
                    .put("title", saved.title)
                    .put("file_path", saved.filePath)
                    .put("width", saved.width)
                    .put("height", saved.height)
                    .put("recommended_frame_preset", ImageFramePreset.ICON_BADGE.name)
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Fetched logo for '$brand' ($domain -> ${saved.id})",
                    summaryForModel = out.toString(),
                    targetPathOrScope = saved.filePath,
                    evidenceJson = out
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                vidFail(context, "Logo fetch failed: ${e.message}", e.message ?: "Logo fetch failed")
            }
        }
    },

    // 7. Download Royalty-Free Music / SFX from Public HTTPS into Persistent Offline Music Folder
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_download_audio_asset",
            displayName = "Download Audio / Music Asset",
            description = "Downloads a direct public HTTPS audio file (.mp3, .wav, .m4a, .ogg) into the persistent offline Video Agent music library so it can be attached to this edit and reused offline in future projects.",
            category = ToolCategory.AUDIO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            networkRequirement = true,
            offlineCapable = false,
            timeoutMs = 75_000L,
            inputSchema = vidSchema(
                mapOf(
                    "url" to vidStr("Direct public HTTPS URL pointing to an audio file (MP3, WAV, M4A, OGG). Do NOT pass HTML webpages."),
                    "title" to vidStr("Friendly track title for the offline library (e.g., 'Lo-Fi Ambient Beat').")
                ),
                required = listOf("url", "title")
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val url = args.optString("url").trim()
            val title = args.optString("title").trim().ifBlank { "Music Track" }
            if (url.isEmpty()) return vidFail(context, "URL required", "url cannot be empty.")

            return try {
                val downloaded = downloadPublicAudioSafely(url, maxBytes = 20L * 1024L * 1024L)
                if (looksLikeHtml(downloaded.bytes)) {
                    return vidFail(
                        context,
                        "URL returned an HTML webpage instead of an audio file.",
                        "The URL returned HTML instead of a binary audio stream. Find a direct .mp3/.wav/.m4a/.ogg link via web_search or extract_page_content."
                    )
                }
                val ext = resolveAudioExtension(downloaded.finalUrl, downloaded.mimeType, downloaded.bytes)
                val saved = projectManager.saveDownloadedAudioAsset(
                    bytes = downloaded.bytes,
                    extension = ext,
                    title = title,
                    sourceUrl = downloaded.finalUrl
                )
                val out = JSONObject()
                    .put("asset_id", saved.id)
                    .put("type", saved.type.name)
                    .put("title", saved.title)
                    .put("file_path", saved.filePath)
                    .put("extension", ext)
                    .put("duration_ms", saved.durationMs)
                    .put("size_bytes", saved.sizeBytes)
                    .put("final_url", downloaded.finalUrl)

                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = out,
                    summaryForUser = "Saved offline audio '${saved.title}' (${saved.durationMs / 1000}s, ${saved.sizeBytes / 1024} KB)",
                    summaryForModel = out.toString(),
                    targetPathOrScope = saved.filePath,
                    evidenceJson = out
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                vidFail(context, "Audio download failed: ${e.message}", e.message ?: "Audio download failed")
            }
        }
    },

    // 8. List Offline Music & Overlay Assets Saved in Device Internal Storage
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_list_saved_assets",
            displayName = "List Saved Video Assets",
            description = "Lists all music tracks and AI-generated overlay graphics saved offline in the Video Agent internal asset library for reuse without internet.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_NATIVE,
            inputSchema = vidSchema(
                mapOf(
                    "asset_type" to vidStr("Optional filter: ALL, MUSIC, or OVERLAY_IMAGE (default ALL).")
                )
            ),
            riskLevel = RiskLevel.READ_ONLY,
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val filterStr = args.optString("asset_type", "ALL").trim().uppercase()
            val filter = when (filterStr) {
                "MUSIC" -> OfflineAssetType.MUSIC
                "OVERLAY_IMAGE" -> OfflineAssetType.OVERLAY_IMAGE
                else -> null
            }
            val assets = projectManager.listOfflineAssets(filter)
            val arr = JSONArray().apply {
                assets.forEach { a ->
                    put(
                        JSONObject()
                            .put("asset_id", a.id)
                            .put("type", a.type.name)
                            .put("title", a.title)
                            .put("file_name", a.fileName)
                            .put("duration_ms", a.durationMs)
                            .put("width", a.width)
                            .put("height", a.height)
                            .put("size_bytes", a.sizeBytes)
                    )
                }
            }
            val out = JSONObject()
                .put("count", assets.size)
                .put("assets", arr)
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Found ${assets.size} saved offline asset(s)",
                summaryForModel = out.toString(),
                targetPathOrScope = projectManager.musicAssetsDir.parentFile?.absolutePath.orEmpty()
            )
        }
    },

    // 9. Final Hardware-Accelerated MP4 Export (Media3 Transformer)
    object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "video_render_export",
            displayName = "Render & Export Edited Video",
            description = "Renders the complete edited VideoTimelineProject (cuts, speeds, crop/aspect ratio, color grading, animated overlays, RTL subtitles, and speech-ducked music mix) into a playable H.264/AAC MP4 file and updates the live in-app player.",
            category = ToolCategory.VIDEO,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            timeoutMs = 600_000L,
            inputSchema = vidSchema(
                mapOf(
                    "save_to_gallery" to vidBool("If true, also exports a copy into the phone's Movies/MyPersonalAgent gallery folder."),
                    "output_name_prefix" to vidStr("Optional filename prefix (default 'edited_video').")
                )
            ),
            riskLevel = RiskLevel.LOW_RISK,
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val convId = context.conversationId.ifBlank { return vidFail(context, "Missing conversation ID", "conversationId is blank") }
            val settings = settingsRepo?.settingsFlow?.firstOrNull()
            val project = projectManager.loadOrCreateProject(convId, settings)
            if (project.sourceClip == null) {
                return vidFail(context, "No source video.", "Upload a video before exporting.")
            }

            val prefix = args.optString("output_name_prefix", "edited_video")
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .ifBlank { "edited_video" }
            val outFile = File(projectManager.exportsDir(convId), "${prefix}_${System.currentTimeMillis()}.mp4")
            projectManager.setRenderState(VideoRenderState.Preparing("Preparing video pipeline..."))

            val resultFile = renderEngine.renderProjectToMp4(
                project = project,
                outputMp4File = outFile,
                tempDir = projectManager.projectDir(convId)
            ) { pct, stage ->
                projectManager.setRenderState(VideoRenderState.Rendering(pct, stage))
            }.getOrElse { err ->
                projectManager.setRenderState(VideoRenderState.Failed(err.message ?: "Export failed"))
                return vidFail(context, "Export failed: ${err.message}", err.message ?: "Media3 Transformer render failed")
            }

            val outDurationMs = project.computeOutputDurationMs()
            val updated = project.copy(
                lastRenderedPath = resultFile.absolutePath,
                lastRenderedAt = System.currentTimeMillis()
            )
            projectManager.saveProject(updated)

            var galleryPath: String? = null
            val shouldSaveGallery = args.optBoolean("save_to_gallery", settings?.videoAgentAutoSaveToGallery == true)
            if (shouldSaveGallery) {
                galleryPath = projectManager.saveRenderedVideoToGallery(resultFile, prefix).getOrNull()
            }

            projectManager.setRenderState(
                VideoRenderState.Completed(
                    outputFilePath = resultFile.absolutePath,
                    durationMs = outDurationMs,
                    sizeBytes = resultFile.length()
                )
            )

            val out = JSONObject()
                .put("rendered_mp4_path", resultFile.absolutePath)
                .put("output_duration_ms", outDurationMs)
                .put("size_bytes", resultFile.length())
                .put("saved_to_gallery_path", galleryPath ?: JSONObject.NULL)

            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = out,
                summaryForUser = "Exported playable MP4 (${outDurationMs / 1000}s, ${resultFile.length() / 1024} KB)" +
                    (galleryPath?.let { " • Saved to $it" }.orEmpty()),
                summaryForModel = out.toString(),
                targetPathOrScope = resultFile.absolutePath,
                evidenceJson = out
            )
        }
    }
)

private data class DownloadedAudioPayload(
    val bytes: ByteArray,
    val finalUrl: String,
    val mimeType: String
)

private suspend fun downloadPublicAudioSafely(
    rawUrl: String,
    maxBytes: Long,
    maxRedirects: Int = 5
): DownloadedAudioPayload = withContext(Dispatchers.IO) {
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
            .header("User-Agent", "Mozilla/5.0 (Android; VideoAgent-AudioDownloader)")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val code = resp.code
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = resp.header("Location")?.trim().orEmpty()
                if (loc.isBlank()) throw IllegalStateException("Redirect missing Location.")
                if (hop >= maxRedirects) throw IllegalStateException("Too many redirects.")
                currentUrl = parsedUri.resolve(loc).toString()
                return@use
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP $code downloading audio from ${parsedUri.host}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty audio response body.")
            val len = body.contentLength()
            if (len > maxBytes) {
                throw IllegalStateException("Audio file exceeds ${maxBytes / (1024 * 1024)} MB limit.")
            }
            val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            body.byteStream().use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf)
                    if (n == -1) break
                    total += n
                    if (total > maxBytes) throw IllegalStateException("Downloaded audio exceeds size limit.")
                    out.write(buf, 0, n)
                }
            }
            return@withContext DownloadedAudioPayload(out.toByteArray(), safeUrl, mime)
        }
    }
    throw IllegalStateException("Too many redirects.")
}

private fun looksLikeHtml(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val head = String(bytes, 0, min(bytes.size, 256), Charsets.UTF_8)
        .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        .lowercase(Locale.US)
    return head.startsWith("<!doctype html") || head.startsWith("<html")
}

private fun resolveAudioExtension(url: String, mime: String, bytes: ByteArray): String {
    val cleanName = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    if (cleanName.contains('.')) {
        val ext = cleanName.substringAfterLast('.').lowercase(Locale.US)
        if (ext in setOf("mp3", "wav", "m4a", "ogg", "aac", "flac")) return ext
    }
    when (mime) {
        "audio/mpeg", "audio/mp3" -> return "mp3"
        "audio/wav", "audio/x-wav", "audio/wave" -> return "wav"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> return "m4a"
        "audio/ogg", "application/ogg" -> return "ogg"
        "audio/aac" -> return "aac"
        "audio/flac", "audio/x-flac" -> return "flac"
    }
    if (bytes.size >= 3 && String(bytes, 0, 3, Charsets.US_ASCII) == "ID3") return "mp3"
    if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") return "wav"
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "OggS") return "ogg"
    if (bytes.size >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") return "m4a"
    return "mp3"
}
