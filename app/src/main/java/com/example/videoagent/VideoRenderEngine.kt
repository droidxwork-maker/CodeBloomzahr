package com.example.videoagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.appagent.icons.LocalIconRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(UnstableApi::class)
class VideoRenderEngine(
    private val context: Context,
    private val analysisEngine: VideoAnalysisEngine = VideoAnalysisEngine(),
    val iconRepository: LocalIconRepository = LocalIconRepository(assets = context.assets)
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val graphicsRenderer = VideoGraphicsRenderer(iconRepository)

    private fun loadVazirmatnBold(): Typeface {
        return runCatching {
            ResourcesCompat.getFont(context, R.font.vazirmatn_bold)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    data class ResolvedSubtitle(
        val item: SubtitleSegment,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedImageOverlay(
        val item: ImageOverlayItem,
        val startMs: Long,
        val endMs: Long,
        val file: File
    )

    data class ResolvedTextCallout(
        val item: TextCalloutItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedIconOverlay(
        val item: IconOverlayItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedVfxOverlay(
        val item: VfxOverlayItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedCameraMove(
        val item: CameraMoveItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedTransition(
        val item: TransitionCueItem,
        val atMs: Long
    )

    data class ResolvedCounter(
        val item: AnimatedCounterItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedChart(
        val item: AnimatedChartItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedShape(
        val item: DrawOnShapeItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedKineticText(
        val item: KineticTextItem,
        val startMs: Long,
        val endMs: Long
    )

    /**
     * Lazy bounded LRU bitmap cache for image overlays so 16+ overlays never sit in RAM at once.
     */
    private class OverlayBitmapCache(private val maxEntries: Int = 4) {
        private val map = LinkedHashMap<String, Bitmap>(maxEntries + 1, 0.75f, true)

        @Synchronized
        fun getOrLoad(file: File, targetWidthPx: Int): Bitmap? {
            val safeTargetW = targetWidthPx.coerceIn(64, 1440)
            val key = "${file.absolutePath}#$safeTargetW"
            map[key]?.takeIf { !it.isRecycled }?.let { return it }
            if (!file.exists()) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSample = 1
            while (bounds.outWidth / (inSample * 2) >= safeTargetW) {
                inSample *= 2
            }
            val decoded = runCatching {
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = inSample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
            }.getOrNull() ?: return null

            map[key] = decoded
            while (map.size > maxEntries) {
                val eldestKey = map.entries.firstOrNull()?.key ?: break
                val evicted = map.remove(eldestKey)
                if (evicted != null && !evicted.isRecycled) evicted.recycle()
            }
            return decoded
        }

        @Synchronized
        fun recycleAll() {
            map.values.forEach { if (!it.isRecycled) it.recycle() }
            map.clear()
        }
    }

    private data class ResolvedOverlayBundle(
        val outputWidth: Int,
        val outputHeight: Int,
        val outputDurationMs: Long,
        val subtitles: List<ResolvedSubtitle>,
        val images: List<ResolvedImageOverlay>,
        val callouts: List<ResolvedTextCallout>,
        val icons: List<ResolvedIconOverlay>,
        val vfxOverlays: List<ResolvedVfxOverlay>,
        val cameraMoves: List<ResolvedCameraMove>,
        val transitions: List<ResolvedTransition>,
        val counters: List<ResolvedCounter>,
        val charts: List<ResolvedChart>,
        val shapes: List<ResolvedShape>,
        val kineticTexts: List<ResolvedKineticText>,
        val spotlights: List<ResolvedSpotlight>,
        val sfxCues: List<Pair<Long, SfxCueItem>>,
        val subtitleStyle: SubtitleStylePreset,
        val progressBar: ProgressBarConfig,
        val slices: List<TimelineSegmentSlice> = emptyList(),
        val sourceDurationMs: Long = 0L,
        val colorGrade: ColorGradeSpec = ColorGradeSpec(),
        val autoReframe: AutoReframeConfig = AutoReframeConfig(),
        val reframeKeyframes: List<ReframeKeyframe> = emptyList(),
        val pauseFreezeWindows: List<ResolvedInterval> = emptyList(),
        val imageCache: OverlayBitmapCache = OverlayBitmapCache(maxEntries = 4),
        val transitionSnapshotCache: VideoTransitionSnapshotCache = VideoTransitionSnapshotCache(),
        val subjectSegmenter: VideoSubjectSegmentationEngine? = null
    ) {
        fun release() {
            imageCache.recycleAll()
            transitionSnapshotCache.release()
            subjectSegmenter?.release()
        }
    }

    data class ResolvedSpotlight(
        val startMs: Long,
        val endMs: Long,
        val targetRect: NormalizedFaceBox,
        val dimAlpha: Float,
        val cornerRadiusFraction: Float,
        val pulseBorder: Boolean,
        val borderHex: String
    )

    private fun buildResolvedBundle(project: VideoTimelineProject): ResolvedOverlayBundle {
        val (outW, outH) = project.resolveOutputDimensions()
        val slices = project.buildPlaybackSlices()
        val outDur = slices.lastOrNull()?.outputEndMs ?: 0L

        val subs = project.subtitles.mapNotNull { seg ->
            if (seg.text.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(seg.startMs, seg.endMs, seg.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedSubtitle(seg, interval.startMs, interval.endMs)
        }
        val callouts = project.textCallouts.mapNotNull { c ->
            if (c.text.isBlank() && c.iconId.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(c.startMs, c.endMs, c.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedTextCallout(c, interval.startMs, interval.endMs)
        }
        val icons = project.iconOverlays.mapNotNull { ico ->
            if (ico.iconId.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(ico.startMs, ico.endMs, ico.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedIconOverlay(ico, interval.startMs, interval.endMs)
        }
        val images = project.imageOverlays.mapNotNull { img ->
            val f = File(img.imagePath)
            if (!f.exists()) return@mapNotNull null
            val interval = project.resolveInterval(img.startMs, img.endMs, img.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedImageOverlay(img, interval.startMs, interval.endMs, f)
        }
        val vfx = project.vfxOverlays.mapNotNull { item ->
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedVfxOverlay(item, interval.startMs, interval.endMs)
        }
        val cameraMoves = project.cameraMoves.mapNotNull { item ->
            if (item.type == CameraMoveType.NONE) return@mapNotNull null
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedCameraMove(item, interval.startMs, interval.endMs)
        }
        val transitions = project.transitions.mapNotNull { cue ->
            if (cue.type == TransitionType.NONE) return@mapNotNull null
            val half = max(if (cue.type.isDualFrame) 120L else 90L, cue.durationMs.toLong() / 2L)
            val interval = project.resolveInterval(
                (cue.atMs - half).coerceAtLeast(0L),
                cue.atMs + half,
                cue.anchorSpace,
                slices
            ) ?: return@mapNotNull null
            ResolvedTransition(cue, (interval.startMs + interval.endMs) / 2L)
        }
        val counters = project.counters.mapNotNull { item ->
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedCounter(item, interval.startMs, interval.endMs)
        }
        val charts = project.charts.mapNotNull { item ->
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedChart(item, interval.startMs, interval.endMs)
        }
        val shapes = project.shapes.mapNotNull { item ->
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedShape(item, interval.startMs, interval.endMs)
        }
        val kineticTexts = project.kineticTexts.mapNotNull { item ->
            if (item.text.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(item.startMs, item.endMs, item.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedKineticText(item, interval.startMs, interval.endMs)
        }
        val explicitSpotlights = project.spotlights.mapNotNull { sp ->
            val interval = project.resolveInterval(sp.startMs, sp.endMs, sp.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedSpotlight(
                startMs = interval.startMs,
                endMs = interval.endMs,
                targetRect = sp.targetRect,
                dimAlpha = sp.dimAlpha,
                cornerRadiusFraction = sp.cornerRadiusFraction,
                pulseBorder = sp.pulseBorder,
                borderHex = sp.borderHex
            )
        }
        val freezeSpotlights = slices.mapNotNull { sl ->
            val ff = sl.freezeFrame ?: return@mapNotNull null
            val rect = ff.spotlightRect ?: return@mapNotNull null
            ResolvedSpotlight(
                startMs = sl.outputStartMs,
                endMs = sl.outputEndMs,
                targetRect = rect,
                dimAlpha = ff.spotlightDimAlpha,
                cornerRadiusFraction = ff.spotlightCornerRadiusFraction,
                pulseBorder = true,
                borderHex = "#FFD43B"
            )
        }
        val spotlights = explicitSpotlights + freezeSpotlights
        val sfx = project.sfxCues.mapNotNull { cue ->
            val mapped = project.resolveInterval(
                cue.startMs,
                cue.startMs + cue.type.defaultDurationMs.toLong().coerceAtLeast(100L),
                cue.anchorSpace,
                slices
            ) ?: return@mapNotNull null
            mapped.startMs to cue
        }
        val syncedProgressBar = project.progressBar.copy(
            colorHex = VideoColorHarmony.resolveProgressBarColor(project)
        )
        val snapshotCache = VideoTransitionSnapshotCache()
        val srcClipFile = project.sourceClip?.filePath?.let { File(it) }
        if (srcClipFile != null && srcClipFile.exists() && transitions.any { it.item.type.isDualFrame }) {
            snapshotCache.preload(
                project = project,
                sourceFile = srcClipFile,
                slices = slices,
                transitions = transitions.map { it.item to it.atMs },
                outputWidth = outW,
                outputHeight = outH
            )
        }
        val subjectSegmenter = if (srcClipFile != null && srcClipFile.exists() && project.hasAnyBehindSubjectOverlay()) {
            VideoSubjectSegmentationEngine(
                sourceVideoFile = srcClipFile,
                targetWidth = outW,
                targetHeight = outH,
                rotationDegrees = project.sourceClip?.rotationDegrees ?: 0
            )
        } else null
        return ResolvedOverlayBundle(
            outputWidth = outW,
            outputHeight = outH,
            outputDurationMs = outDur,
            subtitles = subs,
            images = images,
            callouts = callouts,
            icons = icons,
            vfxOverlays = vfx,
            cameraMoves = cameraMoves,
            transitions = transitions,
            counters = counters,
            charts = charts,
            shapes = shapes,
            kineticTexts = kineticTexts,
            spotlights = spotlights,
            sfxCues = sfx,
            subtitleStyle = project.subtitleStyle,
            progressBar = syncedProgressBar,
            slices = slices,
            sourceDurationMs = project.sourceClip?.durationMs ?: 0L,
            colorGrade = project.colorGrade,
            autoReframe = project.autoReframe,
            reframeKeyframes = project.reframeKeyframes,
            pauseFreezeWindows = project.pauseFreezeOutputWindows(slices),
            transitionSnapshotCache = snapshotCache,
            subjectSegmenter = subjectSegmenter
        )
    }

    /**
     * Renders a single preview frame PNG at [outputTimestampMs] showing exact crop, color filter,
     * animated subtitles, graphic frames, bundled vector icons, progress bar, and image overlays.
     */
    suspend fun renderPreviewFrame(
        project: VideoTimelineProject,
        outputTimestampMs: Long,
        outputPngFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val clip = project.sourceClip ?: error("No source video attached to this project.")
            val srcFile = File(clip.filePath)
            if (!srcFile.exists()) error("Source video file not found.")

            val slices = project.buildPlaybackSlices()
            if (slices.isEmpty()) error("Timeline has zero playable duration after cuts.")

            val clampedOutMs = outputTimestampMs.coerceIn(0L, slices.last().outputEndMs.coerceAtLeast(1L) - 1L)
            val slice = slices.firstOrNull { clampedOutMs in it.outputStartMs until it.outputEndMs } ?: slices.last()
            val localOutMs = if (slice.isFreezeFrame) 0L else (clampedOutMs - slice.outputStartMs)
            val sourceMs = (slice.sourceStartMs + (localOutMs * slice.speed).roundToLong())
                .coerceIn(0L, clip.durationMs.coerceAtLeast(1L))

            val retriever = MediaMetadataRetriever()
            val rawFrame = try {
                retriever.setDataSource(srcFile.absolutePath)
                retriever.getFrameAtTime(sourceMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(sourceMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: error("Failed to decode preview frame at ${sourceMs}ms.")
            } finally {
                runCatching { retriever.release() }
            }

            val bundle = buildResolvedBundle(project)
            val outBitmap = Bitmap.createBitmap(bundle.outputWidth, bundle.outputHeight, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(outBitmap)
                canvas.drawColor(Color.BLACK)

                val (focalX, focalY) = VideoAutoReframeSolver.evaluateCenterAt(
                    keyframes = project.reframeKeyframes,
                    config = project.autoReframe,
                    timestampMs = sourceMs
                )
                val crop = VideoAutoReframeSolver.computeCropTransform(
                    srcWidth = rawFrame.width,
                    srcHeight = rawFrame.height,
                    outWidth = bundle.outputWidth,
                    outHeight = bundle.outputHeight,
                    centerXFraction = focalX,
                    centerYFraction = focalY
                )
                val camPose = resolveActiveCameraPose(clampedOutMs, bundle)
                val matrix = Matrix().apply {
                    setScale(crop.canvasScale, crop.canvasScale)
                    postTranslate(crop.canvasDx, crop.canvasDy)
                    if (camPose != null) {
                        val cx = bundle.outputWidth * 0.5f
                        val cy = bundle.outputHeight * 0.5f
                        postScale(camPose.scale, camPose.scale, cx, cy)
                        if (abs(camPose.rotationDegrees) > 0.05f) {
                            postRotate(camPose.rotationDegrees, cx, cy)
                        }
                        postTranslate(
                            camPose.offsetXFraction * bundle.outputWidth,
                            camPose.offsetYFraction * bundle.outputHeight
                        )
                    }
                }

                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                buildColorMatrix(project.colorGrade)?.let { cm ->
                    framePaint.colorFilter = ColorMatrixColorFilter(cm)
                }
                canvas.drawBitmap(rawFrame, matrix, framePaint)

                val typeface = loadVazirmatnBold()
                drawOverlaysOntoCanvas(canvas, clampedOutMs, bundle, typeface)

                outputPngFile.parentFile?.mkdirs()
                FileOutputStream(outputPngFile).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                outputPngFile
            } finally {
                outBitmap.recycle()
                rawFrame.recycle()
                bundle.release()
            }
        }
    }

    /**
     * Full hardware-accelerated MP4 render via Jetpack Media3 Transformer with disk-streaming
     * audio mixing (low constant RAM even on 10+ minute videos) and ping-pong overlay bitmaps.
     */
    suspend fun renderProjectToMp4(
        project: VideoTimelineProject,
        outputMp4File: File,
        tempDir: File,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val clip = project.sourceClip
            ?: return@withContext Result.failure(IllegalStateException("No source video attached."))
        val srcFile = File(clip.filePath)
        if (!srcFile.exists()) {
            return@withContext Result.failure(IllegalStateException("Source video file is missing."))
        }
        val slices = project.buildPlaybackSlices()
        if (slices.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Timeline produces zero duration after cuts."))
        }

        val bundle = buildResolvedBundle(project)
        val ts = System.currentTimeMillis()
        val origPcmFile = File(tempDir, "orig_pcm_$ts.raw")
        val musicPcmFile = File(tempDir, "music_pcm_$ts.raw")
        val mixedWavFile = File(tempDir, "mixed_audio_$ts.wav")
        val tmpOutputFile = File(outputMp4File.parentFile ?: tempDir, "render_tmp_$ts.mp4")
        tmpOutputFile.parentFile?.mkdirs()
        outputMp4File.parentFile?.mkdirs()

        try {
            onProgress(0.04f, "Streaming & mixing audio...")
            val hasMixedAudio = mixAudioStreaming(
                project = project,
                slices = slices,
                resolvedSubtitles = bundle.subtitles,
                resolvedSfxCues = bundle.sfxCues,
                origPcmFile = origPcmFile,
                musicPcmFile = musicPcmFile,
                outputWavFile = mixedWavFile
            )
            // Delete raw scratch PCM immediately once mixed WAV is written to save storage
            runCatching { origPcmFile.delete() }
            runCatching { musicPcmFile.delete() }

            onProgress(0.16f, "Building video composition...")
            val typeface = loadVazirmatnBold()
            val colorEffects = buildMedia3ColorEffects(project.colorGrade)
            val presentation = Presentation.createForWidthAndHeight(
                bundle.outputWidth,
                bundle.outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )

            // Share a single ping-pong bitmap overlay buffer across slices when possible
            val sharedPool = PingPongBitmapPool(bundle.outputWidth, bundle.outputHeight)
            val tempFreezeFiles = mutableListOf<File>()
            try {
                val finalVideoItems = slices.mapIndexed { sliceIdx, slice ->
                    val itemOverlay = TimelineCompositeBitmapOverlay(
                        bundle = bundle,
                        typeface = typeface,
                        pool = sharedPool,
                        baseOffsetMs = slice.outputStartMs
                    )
                    val sliceEffects = mutableListOf<Effect>()
                    val mediaItem = if (slice.isFreezeFrame) {
                        val freezePng = File(tempDir, "freeze_${ts}_${sliceIdx}.png")
                        extractFreezeFramePng(srcFile, slice.sourceStartMs, freezePng)
                        tempFreezeFiles += freezePng
                        MediaItem.Builder()
                            .setUri(Uri.fromFile(freezePng))
                            .setImageDurationMs(slice.outputDurationMs.coerceAtLeast(450L))
                            .build()
                    } else {
                        val clipConfig = MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(slice.sourceStartMs)
                            .setEndPositionMs(slice.sourceEndMs)
                            .build()
                        MediaItem.Builder()
                            .setUri(Uri.fromFile(srcFile))
                            .setClippingConfiguration(clipConfig)
                            .build()
                    }
                    if (!slice.isFreezeFrame && abs(slice.speed - 1.0f) > 0.01f) {
                        sliceEffects += SpeedChangeEffect(slice.speed)
                    }
                    sliceEffects.addAll(colorEffects)
                    // Pre-Presentation Auto-Reframe pan: MUST run before LAYOUT_SCALE_TO_FIT_WITH_CROP
                    // so off-center speaker pixels are translated inside the crop window with zero black bars.
                    val (dispW, dispH) = VideoAutoReframeSolver.resolveDisplayDimensions(clip)
                    if (project.autoReframe.enabled &&
                        project.reframeKeyframes.isNotEmpty() &&
                        VideoAutoReframeSolver.isCropRequired(dispW, dispH, bundle.outputWidth, bundle.outputHeight)
                    ) {
                        val sliceSrcStartMs = slice.sourceStartMs
                        val sliceSpeed = slice.speed
                        val isHold = slice.isFreezeFrame
                        val reframeFrames = project.reframeKeyframes
                        val reframeCfg = project.autoReframe
                        val outW = bundle.outputWidth
                        val outH = bundle.outputHeight
                        sliceEffects += MatrixTransformation { presentationTimeUs ->
                            val localMs = if (isHold) 0L else (presentationTimeUs / 1000L).coerceAtLeast(0L)
                            val sourceMs = sliceSrcStartMs + (localMs * sliceSpeed).roundToLong()
                            val (fx, fy) = VideoAutoReframeSolver.evaluateCenterAt(reframeFrames, reframeCfg, sourceMs)
                            val crop = VideoAutoReframeSolver.computeCropTransform(dispW, dispH, outW, outH, fx, fy)
                            Matrix().apply {
                                if (abs(crop.prePresentationNdcTx) > 0.0005f || abs(crop.prePresentationNdcTy) > 0.0005f) {
                                    postTranslate(crop.prePresentationNdcTx, crop.prePresentationNdcTy)
                                }
                            }
                        }
                    }
                    sliceEffects += presentation
                    // Optional smooth zoom-to-element during tutorial freeze frames (shared math with preview & overlays)
                    val freezeZoomRect = slice.freezeFrame?.zoomToRect
                    if (slice.isFreezeFrame && freezeZoomRect != null) {
                        val fDur = slice.outputDurationMs.coerceAtLeast(450L)
                        sliceEffects += MatrixTransformation { presentationTimeUs ->
                            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
                            val pose = evaluateFreezeZoomPose(freezeZoomRect, localMs, fDur)
                            Matrix().apply {
                                postScale(pose.scale, pose.scale)
                                postTranslate(pose.offsetXFraction * 2f, -pose.offsetYFraction * 2f)
                            }
                        }
                    } else if (bundle.cameraMoves.isNotEmpty()) {
                        val sliceBaseMs = slice.outputStartMs
                        sliceEffects += MatrixTransformation { presentationTimeUs ->
                            val timelineMs = sliceBaseMs + (presentationTimeUs / 1000L)
                            val activeCam = bundle.cameraMoves.lastOrNull { timelineMs in it.startMs..it.endMs }
                            val m = Matrix()
                            if (activeCam != null) {
                                val pose = evaluateCameraMoveAt(activeCam.item, timelineMs, activeCam.startMs, activeCam.endMs)
                                m.postScale(pose.scale, pose.scale)
                                if (abs(pose.rotationDegrees) > 0.05f) {
                                    m.postRotate(-pose.rotationDegrees)
                                }
                                m.postTranslate(pose.offsetXFraction * 2f, -pose.offsetYFraction * 2f)
                            }
                            m
                        }
                    }
                    sliceEffects += OverlayEffect(listOf(itemOverlay))
                    EditedMediaItem.Builder(mediaItem)
                        .setRemoveAudio(true)
                        .setEffects(androidx.media3.transformer.Effects(emptyList(), sliceEffects))
                        .build()
                }

                val sequences = mutableListOf<EditedMediaItemSequence>()
                sequences += EditedMediaItemSequence(finalVideoItems)
                if (hasMixedAudio && mixedWavFile.exists() && mixedWavFile.length() > 44L) {
                    val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(mixedWavFile)))
                        .setRemoveVideo(true)
                        .build()
                    sequences += EditedMediaItemSequence(listOf(audioItem))
                }

                val composition = Composition.Builder(sequences).build()
                executeTransformerOnMain(composition, tmpOutputFile) { pct ->
                    val mapped = (0.18f + pct * 0.80f).coerceIn(0.18f, 0.98f)
                    onProgress(mapped, "Rendering MP4 (${(pct * 100).roundToInt()}%)...")
                }
            } finally {
                tempFreezeFiles.forEach { runCatching { it.delete() } }
                sharedPool.recycle()
            }

            if (!tmpOutputFile.exists() || tmpOutputFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Transformer finished with empty output file."))
            }
            if (outputMp4File.exists()) outputMp4File.delete()
            if (!tmpOutputFile.renameTo(outputMp4File)) {
                tmpOutputFile.copyTo(outputMp4File, overwrite = true)
                tmpOutputFile.delete()
            }
            onProgress(1.0f, "Export complete")
            Result.success(outputMp4File)
        } catch (t: Throwable) {
            runCatching { tmpOutputFile.delete() }
            Result.failure(t)
        } finally {
            runCatching { origPcmFile.delete() }
            runCatching { musicPcmFile.delete() }
            runCatching { mixedWavFile.delete() }
            bundle.release()
        }
    }

    private suspend fun mixAudioStreaming(
        project: VideoTimelineProject,
        slices: List<TimelineSegmentSlice>,
        resolvedSubtitles: List<ResolvedSubtitle>,
        resolvedSfxCues: List<Pair<Long, SfxCueItem>>,
        origPcmFile: File,
        musicPcmFile: File,
        outputWavFile: File
    ): Boolean {
        val mix = project.audioMix
        val clip = project.sourceClip ?: return false
        val targetRate = 44_100
        val channels = 2

        val wantsOrig = clip.hasAudio && mix.originalVolume > 0.01f
        val musicFile = mix.musicFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val wantsMusic = musicFile != null && mix.musicVolume > 0.01f
        val wantsSfx = resolvedSfxCues.isNotEmpty()
        if (!wantsOrig && !wantsMusic && !wantsSfx) return false

        val origFrames = if (wantsOrig) {
            VideoAudioStreaming.decodeAudioToRawPcmFile(
                mediaFile = File(clip.filePath),
                outputPcmFile = origPcmFile,
                targetSampleRateHz = targetRate,
                targetChannels = channels
            )
        } else 0L

        val musicFrames = if (wantsMusic && musicFile != null) {
            VideoAudioStreaming.decodeAudioToRawPcmFile(
                mediaFile = musicFile,
                outputPcmFile = musicPcmFile,
                targetSampleRateHz = targetRate,
                targetChannels = channels
            )
        } else 0L

        if (origFrames <= 0L && musicFrames <= 0L && !wantsSfx) return false

        val duckIntervals = resolvedSubtitles.map { it.startMs to it.endMs }
        return VideoAudioStreaming.mixAudioStreamingToWav(
            origRawPcmFile = if (origFrames > 0L) origPcmFile else null,
            origFramesCount = origFrames,
            musicRawPcmFile = if (musicFrames > 0L) musicPcmFile else null,
            musicFramesCount = musicFrames,
            slices = slices,
            duckIntervals = duckIntervals,
            mix = mix,
            outputWavFile = outputWavFile,
            sampleRateHz = targetRate,
            channels = channels,
            sfxCues = resolvedSfxCues
        )
    }

    private suspend fun executeTransformerOnMain(
        composition: Composition,
        outFile: File,
        onProgressFraction: (Float) -> Unit
    ) = suspendCancellableCoroutine<Unit> { cont ->
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        var progressJob: Job? = null
        var transformer: Transformer? = null

        mainHandler.post {
            try {
                val instance = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            progressJob?.cancel()
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            progressJob?.cancel()
                            if (cont.isActive) {
                                cont.resumeWithException(exportException)
                            }
                        }
                    })
                    .build()
                transformer = instance
                instance.start(composition, outFile.absolutePath)

                val holder = ProgressHolder()
                progressJob = scope.launch {
                    while (isActive && cont.isActive) {
                        val state = instance.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgressFraction((holder.progress / 100f).coerceIn(0f, 1f))
                        }
                        delay(200L)
                    }
                }
            } catch (e: Exception) {
                progressJob?.cancel()
                if (cont.isActive) cont.resumeWithException(e)
            }
        }

        cont.invokeOnCancellation {
            progressJob?.cancel()
            mainHandler.post {
                runCatching { transformer?.cancel() }
            }
        }
    }

    private fun buildMedia3ColorEffects(spec: ColorGradeSpec): List<Effect> {
        if (spec.isNeutral()) return emptyList()
        val list = mutableListOf<Effect>()
        val p = spec.preset
        val rScale = (p.redScale + spec.brightness).coerceIn(0.4f, 1.8f)
        val gScale = (p.greenScale + spec.brightness).coerceIn(0.4f, 1.8f)
        val bScale = (p.blueScale + spec.brightness).coerceIn(0.4f, 1.8f)
        if (abs(rScale - 1f) > 0.01f || abs(gScale - 1f) > 0.01f || abs(bScale - 1f) > 0.01f) {
            list += RgbAdjustment.Builder()
                .setRedScale(rScale)
                .setGreenScale(gScale)
                .setBlueScale(bScale)
                .build()
        }
        val contrastDelta = (p.contrastDelta + (spec.contrast - 1f)).coerceIn(-0.9f, 0.9f)
        if (abs(contrastDelta) > 0.01f) {
            list += Contrast(contrastDelta)
        }
        val satDelta = (p.saturationDelta + (spec.saturation - 1f) * 60f).coerceIn(-100f, 100f)
        if (abs(satDelta) > 1f) {
            list += HslAdjustment.Builder()
                .adjustSaturation(satDelta)
                .build()
        }
        return list
    }

    private fun buildColorMatrix(spec: ColorGradeSpec): ColorMatrix? {
        if (spec.isNeutral()) return null
        val p = spec.preset
        val cm = ColorMatrix()
        val satMult = (spec.saturation + p.saturationDelta / 100f).coerceIn(0f, 2.2f)
        cm.setSaturation(satMult)
        val contrast = (spec.contrast + p.contrastDelta).coerceIn(0.4f, 2.0f)
        val translate = (-0.5f * contrast + 0.5f + spec.brightness) * 255f
        val scaleMatrix = ColorMatrix(
            floatArrayOf(
                p.redScale * contrast, 0f, 0f, 0f, translate,
                0f, p.greenScale * contrast, 0f, 0f, translate,
                0f, 0f, p.blueScale * contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(scaleMatrix)
        return cm
    }

    /**
     * Reuses a pair of mutable ARGB_8888 Bitmaps (ping-pong) so Media3 re-uploads changed frames
     * cleanly without allocating dozens of 4–8 MB bitmaps per second of animated video.
     */
    private class PingPongBitmapPool(private val width: Int, private val height: Int) {
        private var slotA: Bitmap? = null
        private var slotB: Bitmap? = null
        private var useSlotA = true

        @Synchronized
        fun nextBitmap(): Bitmap {
            val target = if (useSlotA) {
                slotA?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { slotA = it }
            } else {
                slotB?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { slotB = it }
            }
            useSlotA = !useSlotA
            return target
        }

        @Synchronized
        fun recycle() {
            slotA?.let { if (!it.isRecycled) it.recycle() }
            slotB?.let { if (!it.isRecycled) it.recycle() }
            slotA = null
            slotB = null
        }
    }

    private inner class TimelineCompositeBitmapOverlay(
        private val bundle: ResolvedOverlayBundle,
        private val typeface: Typeface,
        private val pool: PingPongBitmapPool,
        private val baseOffsetMs: Long = 0L
    ) : BitmapOverlay() {
        private var cachedStateKey: String? = null
        private var currentBitmap: Bitmap? = null

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val timelineMs = baseOffsetMs + (presentationTimeUs / 1000L)
            val key = computeFrameVisualKey(timelineMs, bundle)
            val existing = currentBitmap
            if (existing != null && !existing.isRecycled && key == cachedStateKey) {
                return existing
            }
            val nextBitmap = pool.nextBitmap()
            val canvas = Canvas(nextBitmap)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            drawOverlaysOntoCanvas(canvas, timelineMs, bundle, typeface)
            currentBitmap = nextBitmap
            cachedStateKey = key
            return nextBitmap
        }
    }

    private fun computeFrameVisualKey(ms: Long, bundle: ResolvedOverlayBundle): String {
        val activeImgs = bundle.images.filter { ms in it.startMs..it.endMs }
        val activeCalls = bundle.callouts.filter { ms in it.startMs..it.endMs }
        val activeIcons = bundle.icons.filter { ms in it.startMs..it.endMs }
        val activeVfx = bundle.vfxOverlays.filter { ms in it.startMs..it.endMs }
        val activeCounters = bundle.counters.filter { ms in it.startMs..it.endMs }
        val activeCharts = bundle.charts.filter { ms in it.startMs..it.endMs }
        val activeShapes = bundle.shapes.filter { ms in it.startMs..it.endMs }
        val activeKinetics = bundle.kineticTexts.filter { ms in it.startMs..it.endMs }
        val activeTransitions = bundle.transitions.filter { trn ->
            val half = max(if (trn.item.type.isDualFrame) 120L else 90L, trn.item.durationMs.toLong() / 2L)
            ms in (trn.atMs - half)..(trn.atMs + half)
        }
        val activeSubs = bundle.subtitles.filter { ms in it.startMs..it.endMs }
        val activeSpotlights = bundle.spotlights.filter { ms in it.startMs..it.endMs }

        val activeFreezeZoom = resolveActiveFreezeZoomPose(ms, bundle) != null
        val anyAnimating = activeVfx.isNotEmpty() ||
            activeCounters.isNotEmpty() ||
            activeCharts.isNotEmpty() ||
            activeShapes.isNotEmpty() ||
            activeKinetics.isNotEmpty() ||
            activeTransitions.isNotEmpty() ||
            activeSpotlights.isNotEmpty() ||
            activeFreezeZoom ||
            activeImgs.any { it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT || it.item.kenBurnsEnabled || it.item.keyframes.size > 1 || graphicsRenderer.isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation) } ||
            activeCalls.any {
                it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT ||
                    it.item.stopMotionBoil ||
                    it.item.frameStyle == CalloutFrameStyle.TORN_PAPER_NOTE ||
                    it.item.frameStyle == CalloutFrameStyle.LIQUID_GLASS_HERO ||
                    it.item.frameStyle == CalloutFrameStyle.WAVEFORM_QUOTE ||
                    it.item.frameStyle == CalloutFrameStyle.NEWS_TICKER ||
                    it.item.keyframes.size > 1 ||
                    it.item.stampType != CalloutStateStamp.NONE ||
                    graphicsRenderer.isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation)
            } ||
            activeIcons.any { it.item.keyframes.size > 1 || graphicsRenderer.isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation) } ||
            activeSubs.any { graphicsRenderer.isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation) }

        val animBucket = if (anyAnimating) (ms / 33L) else 0L
        val progressBucket = if (bundle.progressBar.enabled && bundle.outputDurationMs > 0L) {
            ((ms * 300L) / bundle.outputDurationMs).toInt().coerceIn(0, 300)
        } else -1

        return buildString {
            append(animBucket).append('|').append(progressBucket).append('|')
            activeImgs.forEach { append('i').append(it.item.id).append(',') }
            activeIcons.forEach { append('v').append(it.item.id).append(',') }
            activeCharts.forEach { append('g').append(it.item.id).append(',') }
            activeCalls.forEach { append('c').append(it.item.id).append(',') }
            activeShapes.forEach { append('d').append(it.item.id).append(',') }
            activeKinetics.forEach { append('k').append(it.item.id).append(',') }
            activeSpotlights.forEach { append('p').append(it.startMs).append(',') }
            activeVfx.forEach { append('x').append(it.item.id).append(',') }
            activeCounters.forEach { append('n').append(it.item.id).append(',') }
            activeTransitions.forEach { append('t').append(it.item.id).append(',') }
            activeSubs.forEach { sub ->
                val wordIdx = graphicsRenderer.activeWordIndexAt(sub.item, sub.startMs, sub.endMs, ms)
                append('s').append(sub.item.id).append(':').append(wordIdx).append(',')
            }
        }
    }

    private fun extractFreezeFramePng(srcFile: File, atMs: Long, dstPng: File) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(srcFile.absolutePath)
            val bmp = retriever.getFrameAtTime(atMs.coerceAtLeast(0L) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(atMs.coerceAtLeast(0L) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: error("Could not extract freeze frame at ${atMs}ms")
            try {
                dstPng.outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolveActiveFreezeZoomPose(timelineMs: Long, bundle: ResolvedOverlayBundle): CameraPose? {
        val slice = bundle.slices.firstOrNull { timelineMs in it.outputStartMs until it.outputEndMs } ?: return null
        val rect = slice.freezeFrame?.zoomToRect ?: return null
        if (!slice.isFreezeFrame) return null
        return evaluateFreezeZoomPose(rect, timelineMs - slice.outputStartMs, slice.outputDurationMs)
    }

    private fun resolveActiveCameraPose(timelineMs: Long, bundle: ResolvedOverlayBundle): CameraPose? {
        resolveActiveFreezeZoomPose(timelineMs, bundle)?.let { return it }
        val activeCam = bundle.cameraMoves.lastOrNull { timelineMs in it.startMs..it.endMs } ?: return null
        return evaluateCameraMoveAt(activeCam.item, timelineMs, activeCam.startMs, activeCam.endMs)
    }

    private fun mapBundleOutputMsToSourceMs(outputMs: Long, bundle: ResolvedOverlayBundle): Long? {
        val slices = bundle.slices
        if (slices.isEmpty()) return null
        val totalOut = slices.last().outputEndMs
        val clamped = outputMs.coerceIn(0L, max(0L, totalOut - 1L))
        val slice = slices.firstOrNull { clamped in it.outputStartMs until it.outputEndMs } ?: slices.last()
        if (slice.isFreezeFrame) {
            return if (bundle.sourceDurationMs > 0L) slice.sourceStartMs.coerceIn(0L, bundle.sourceDurationMs) else slice.sourceStartMs.coerceAtLeast(0L)
        }
        val mapped = slice.sourceStartMs + ((clamped - slice.outputStartMs) * slice.speed).roundToLong()
        return if (bundle.sourceDurationMs > 0L) mapped.coerceIn(0L, bundle.sourceDurationMs) else mapped.coerceAtLeast(0L)
    }

    private fun drawOverlaysOntoCanvas(
        canvas: Canvas,
        timelineMs: Long,
        bundle: ResolvedOverlayBundle,
        typeface: Typeface
    ) {
        val w = bundle.outputWidth.toFloat()
        val h = bundle.outputHeight.toFloat()

        // 0. Background / atmospheric VFX drawn beneath behind-subject text & foreground cutout
        val behindCutoutVfxTypes = setOf(
            VfxEffectType.SCANLINE_HUD,
            VfxEffectType.EMBERS_RISE,
            VfxEffectType.LIGHT_LEAK_WARM,
            VfxEffectType.RAIN_STREAKS,
            VfxEffectType.SPOTLIGHT_DIM,
            VfxEffectType.RADIAL_BLUR_FOCUS
        )
        // Frame-level film/mask VFX drawn ABOVE the cutout so the speaker never pokes over letterbox bars
        val topFrameVfxTypes = setOf(
            VfxEffectType.CINEMA_LETTERBOX,
            VfxEffectType.VIGNETTE_PULSE,
            VfxEffectType.FILM_GRAIN,
            VfxEffectType.FILM_SCRATCH_DUST
        )
        for (vfx in bundle.vfxOverlays) {
            if (timelineMs !in vfx.startMs..vfx.endMs) continue
            if (vfx.item.effectType in behindCutoutVfxTypes) {
                graphicsRenderer.drawVfxOverlay(canvas, w, h, vfx.item, timelineMs, vfx.startMs, vfx.endMs)
            }
        }

        // 0b. BEHIND_SUBJECT depth pass (drawn BEFORE the ML Kit foreground person cutout)
        val hasBehindNow = bundle.images.any { timelineMs in it.startMs..it.endMs && it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            bundle.callouts.any { timelineMs in it.startMs..it.endMs && it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            bundle.shapes.any { timelineMs in it.startMs..it.endMs && it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            bundle.kineticTexts.any { timelineMs in it.startMs..it.endMs && it.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT }

        val freezeZoomPose = resolveActiveFreezeZoomPose(timelineMs, bundle)

        if (hasBehindNow) {
            for (img in bundle.images) {
                if (timelineMs !in img.startMs..img.endMs || img.item.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT) continue
                drawSingleImageOverlay(canvas, w, h, timelineMs, img, bundle)
            }
            for (callout in bundle.callouts) {
                if (timelineMs !in callout.startMs..callout.endMs || callout.item.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT) continue
                drawSingleCallout(canvas, w, h, timelineMs, callout, typeface)
            }
            for (shp in bundle.shapes) {
                if (timelineMs !in shp.startMs..shp.endMs || shp.item.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT) continue
                VideoMotionGraphicsRenderer.drawAnimatedShape(canvas, w, h, shp.item, timelineMs, shp.startMs, shp.endMs)
            }
            for (kin in bundle.kineticTexts) {
                if (timelineMs !in kin.startMs..kin.endMs || kin.item.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT) continue
                VideoMotionGraphicsRenderer.drawKineticText(canvas, w, h, kin.item, timelineMs, kin.startMs, kin.endMs, typeface)
            }

            // Composite smoothed ML Kit foreground person cutout synced to crop, auto-reframe, camera move & color grade
            val segClient = bundle.subjectSegmenter
            val srcMs = mapBundleOutputMsToSourceMs(timelineMs, bundle)
            if (segClient != null && srcMs != null) {
                val (focalX, focalY) = VideoAutoReframeSolver.evaluateCenterAt(
                    keyframes = bundle.reframeKeyframes,
                    config = bundle.autoReframe,
                    timestampMs = srcMs
                )
                val cutout = segClient.getForegroundCutout(srcMs, focalX, focalY)
                if (cutout != null && !cutout.isRecycled) {
                    val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    buildColorMatrix(bundle.colorGrade)?.let { cm ->
                        cutoutPaint.colorFilter = ColorMatrixColorFilter(cm)
                    }
                    val activeCamPose = freezeZoomPose ?: resolveActiveCameraPose(timelineMs, bundle)
                    canvas.save()
                    if (activeCamPose != null) {
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        canvas.translate(activeCamPose.offsetXFraction * w, activeCamPose.offsetYFraction * h)
                        if (abs(activeCamPose.rotationDegrees) > 0.05f) {
                            canvas.rotate(activeCamPose.rotationDegrees, cx, cy)
                        }
                        canvas.scale(activeCamPose.scale, activeCamPose.scale, cx, cy)
                    }
                    canvas.drawBitmap(cutout, null, RectF(0f, 0f, w, h), cutoutPaint)
                    canvas.restore()
                }
            }
        }

        // 0b2. Frame-level atmospheric masks (letterbox, vignette, grain, film dust) drawn above cutout
        for (vfx in bundle.vfxOverlays) {
            if (timelineMs !in vfx.startMs..vfx.endMs) continue
            if (vfx.item.effectType in topFrameVfxTypes) {
                graphicsRenderer.drawVfxOverlay(canvas, w, h, vfx.item, timelineMs, vfx.startMs, vfx.endMs)
            }
        }

        // 0c. Spotlight cutout dim mask (locks transform to freeze zoomToRect so hole tracks button 1:1)
        val hasSpotlightsNow = bundle.spotlights.any { timelineMs in it.startMs..it.endMs }
        if (hasSpotlightsNow) {
            canvas.save()
            if (freezeZoomPose != null) {
                canvas.translate(freezeZoomPose.offsetXFraction * w, freezeZoomPose.offsetYFraction * h)
                canvas.scale(freezeZoomPose.scale, freezeZoomPose.scale, w * 0.5f, h * 0.5f)
            }
            for (spot in bundle.spotlights) {
                if (timelineMs !in spot.startMs..spot.endMs) continue
                VideoCore15EffectsRenderer.drawSpotlightCutout(
                    canvas = canvas,
                    w = w,
                    h = h,
                    targetRect = spot.targetRect,
                    dimAlpha = spot.dimAlpha,
                    cornerRadiusFraction = spot.cornerRadiusFraction,
                    pulseBorder = spot.pulseBorder,
                    borderHex = spot.borderHex,
                    timelineMs = timelineMs,
                    startMs = spot.startMs,
                    endMs = spot.endMs
                )
            }
            canvas.restore()
        }

        // 1. Foreground Image Overlays (decoded lazily via bounded LRU cache + motion keyframes)
        for (img in bundle.images) {
            if (timelineMs !in img.startMs..img.endMs || img.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT) continue
            drawSingleImageOverlay(canvas, w, h, timelineMs, img, bundle)
        }

        // 2. Standalone Bundled Vector Icons (with optional motion keyframes)
        for (ico in bundle.icons) {
            if (timelineMs !in ico.startMs..ico.endMs) continue
            val progress01 = ((timelineMs - ico.startMs).toFloat() / max(1L, ico.endMs - ico.startMs).toFloat()).coerceIn(0f, 1f)
            val pose = interpolateKeyframes(
                keyframes = ico.item.keyframes,
                progress01 = progress01,
                baseX = ico.item.xFraction,
                baseY = ico.item.yFraction,
                baseScale = 1f,
                baseRotation = ico.item.rotationDegrees,
                baseOpacity = ico.item.opacity
            )
            val effectiveIcon = if (ico.item.keyframes.isNotEmpty()) {
                ico.item.copy(
                    xFraction = pose.xFraction,
                    yFraction = pose.yFraction,
                    sizeFraction = (ico.item.sizeFraction * pose.scale).coerceIn(0.04f, 0.55f),
                    rotationDegrees = pose.rotationDegrees,
                    opacity = pose.opacity
                )
            } else ico.item
            val anim = graphicsRenderer.computeAnimationTransform(timelineMs, ico.startMs, ico.endMs, ico.item.animation)
            graphicsRenderer.drawIconOverlay(canvas, w, h, effectiveIcon, anim)
        }

        // 2b. Animated Vector Data Charts & Market Curves
        for (ch in bundle.charts) {
            if (timelineMs !in ch.startMs..ch.endMs) continue
            val progress01 = ((timelineMs - ch.startMs).toFloat() / max(1L, ch.endMs - ch.startMs).toFloat()).coerceIn(0f, 1f)
            val pose = interpolateKeyframes(
                keyframes = ch.item.keyframes,
                progress01 = progress01,
                baseX = ch.item.xFraction,
                baseY = ch.item.yFraction,
                baseScale = 1f,
                baseRotation = 0f,
                baseOpacity = 1f
            )
            val effectiveChart = if (ch.item.keyframes.isNotEmpty()) {
                ch.item.copy(xFraction = pose.xFraction, yFraction = pose.yFraction)
            } else ch.item
            val baseAnim = graphicsRenderer.computeAnimationTransform(timelineMs, ch.startMs, ch.endMs, ch.item.animation)
            val finalAnim = if (ch.item.keyframes.isNotEmpty()) {
                baseAnim.copy(
                    alpha = (baseAnim.alpha * pose.opacity).coerceIn(0f, 1f),
                    scale = baseAnim.scale * pose.scale
                )
            } else baseAnim
            VideoMotionGraphicsRenderer.drawAnimatedChart(
                canvas = canvas,
                w = w,
                h = h,
                chart = effectiveChart,
                timelineMs = timelineMs,
                resolvedStartMs = ch.startMs,
                resolvedEndMs = ch.endMs,
                typeface = typeface,
                anim = finalAnim
            )
        }

        // 3. Modern Animated Graphic Callout Frames (foreground)
        for (callout in bundle.callouts) {
            if (timelineMs !in callout.startMs..callout.endMs || callout.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT) continue
            drawSingleCallout(canvas, w, h, timelineMs, callout, typeface)
        }

        // 3a. PathMeasure Draw-On Animated Shapes, Arrows, Ripples & Cursor Pointers (locked to freeze zoomToRect)
        val hasFgShapesNow = bundle.shapes.any { timelineMs in it.startMs..it.endMs && it.item.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT }
        if (hasFgShapesNow) {
            canvas.save()
            if (freezeZoomPose != null) {
                canvas.translate(freezeZoomPose.offsetXFraction * w, freezeZoomPose.offsetYFraction * h)
                canvas.scale(freezeZoomPose.scale, freezeZoomPose.scale, w * 0.5f, h * 0.5f)
            }
            for (shp in bundle.shapes) {
                if (timelineMs !in shp.startMs..shp.endMs || shp.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT) continue
                VideoMotionGraphicsRenderer.drawAnimatedShape(
                    canvas = canvas,
                    w = w,
                    h = h,
                    shape = shp.item,
                    timelineMs = timelineMs,
                    resolvedStartMs = shp.startMs,
                    resolvedEndMs = shp.endMs
                )
            }
            canvas.restore()
        }

        // 3b. Animated Counters (e.g. "0 -> 95%", "$0 -> $499")
        for (cnt in bundle.counters) {
            if (timelineMs !in cnt.startMs..cnt.endMs) continue
            val anim = graphicsRenderer.computeAnimationTransform(timelineMs, cnt.startMs, cnt.endMs, cnt.item.animation)
            VideoVfxRendererExtras.drawAnimatedCounter(
                canvas = canvas,
                w = w,
                h = h,
                item = cnt.item,
                timelineMs = timelineMs,
                resolvedStartMs = cnt.startMs,
                resolvedEndMs = cnt.endMs,
                typeface = typeface,
                animTransformAlpha = anim.alpha,
                animTransformScale = anim.scale,
                animTranslateY = anim.translateY
            )
        }

        // 3c. True Kinetic Word-by-Word & Paper Cutout Typography (foreground)
        for (kin in bundle.kineticTexts) {
            if (timelineMs !in kin.startMs..kin.endMs || kin.item.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT) continue
            VideoMotionGraphicsRenderer.drawKineticText(
                canvas = canvas,
                w = w,
                h = h,
                item = kin.item,
                timelineMs = timelineMs,
                resolvedStartMs = kin.startMs,
                resolvedEndMs = kin.endMs,
                typeface = typeface
            )
        }

        // 4. Animated RTL/LTR Subtitles (suppressed during PAUSE_AUDIO tutorial freezes when voice is silent)
        val inPauseFreeze = bundle.pauseFreezeWindows.any { timelineMs in it.startMs until it.endMs }
        if (!inPauseFreeze) {
            for (sub in bundle.subtitles) {
                if (timelineMs !in sub.startMs..sub.endMs) continue
                graphicsRenderer.drawSubtitle(
                    canvas = canvas,
                    w = w,
                    h = h,
                    sub = sub.item,
                    defaultStyle = bundle.subtitleStyle,
                    typeface = typeface,
                    timelineMs = timelineMs,
                    resolvedStartMs = sub.startMs,
                    resolvedEndMs = sub.endMs
                )
            }
        }

        // 5. Foreground Luminous Glints / Sparkles / Speed Lines / Confetti VFX
        for (vfx in bundle.vfxOverlays) {
            if (timelineMs !in vfx.startMs..vfx.endMs) continue
            if (vfx.item.effectType !in behindCutoutVfxTypes && vfx.item.effectType !in topFrameVfxTypes) {
                graphicsRenderer.drawVfxOverlay(canvas, w, h, vfx.item, timelineMs, vfx.startMs, vfx.endMs)
            }
        }

        // 5b. Full-Frame Scene Transitions (dual-frame card morphs + classic overlays)
        for (trn in bundle.transitions) {
            if (trn.item.type.isDualFrame) {
                VideoDualFrameTransitionRenderer.drawDualFrameTransition(
                    canvas = canvas,
                    w = w,
                    h = h,
                    cue = trn.item,
                    pair = bundle.transitionSnapshotCache.getPair(trn.item.id),
                    timelineMs = timelineMs,
                    resolvedAtMs = trn.atMs
                )
            } else {
                VideoTransitionRenderer.drawTransition(canvas, w, h, trn.item, timelineMs, trn.atMs)
            }
        }

        // 6. Optional Sleek Video Progress Bar (auto-synced with theme/subtitle accent color)
        if (bundle.progressBar.enabled && bundle.outputDurationMs > 0L) {
            val pct = (timelineMs.toFloat() / bundle.outputDurationMs.toFloat()).coerceIn(0f, 1f)
            graphicsRenderer.drawProgressBar(canvas, w, h, bundle.progressBar, pct)
        }
    }

    private fun drawSingleImageOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        timelineMs: Long,
        img: ResolvedImageOverlay,
        bundle: ResolvedOverlayBundle
    ) {
        val progress01 = ((timelineMs - img.startMs).toFloat() / max(1L, img.endMs - img.startMs).toFloat()).coerceIn(0f, 1f)
        val pose = interpolateKeyframes(
            keyframes = img.item.keyframes,
            progress01 = progress01,
            baseX = img.item.xFraction,
            baseY = img.item.yFraction,
            baseScale = 1f,
            baseRotation = img.item.rotationDegrees,
            baseOpacity = img.item.opacity
        )
        val anim = graphicsRenderer.computeAnimationTransform(timelineMs, img.startMs, img.endMs, img.item.animation)
        val targetW = w * img.item.widthFraction
        val kenBurnsScale = if (img.item.kenBurnsEnabled) 1f + 0.08f * progress01 else 1f
        val bmp = bundle.imageCache.getOrLoad(img.file, (targetW * pose.scale * kenBurnsScale).roundToInt()) ?: return
        val aspect = if (img.item.circleCrop) 1f else bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
        val targetH = targetW * aspect
        val cx = w * pose.xFraction + anim.translateX * w
        val cy = h * pose.yFraction + anim.translateY * h
        val drawW = targetW * anim.scale * pose.scale
        val drawH = targetH * anim.scale * pose.scale

        val dst = RectF(cx - drawW * 0.5f, cy - drawH * 0.5f, cx + drawW * 0.5f, cy + drawH * 0.5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (pose.opacity * anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        }
        val radius = if (img.item.circleCrop) min(drawW, drawH) * 0.5f else max(0f, min(drawW, drawH) * img.item.cornerRadiusFraction)
        val borderW = if (img.item.borderHex.isNotBlank() && img.item.borderWidthFraction > 0f) {
            max(2f, min(w, h) * img.item.borderWidthFraction)
        } else 0f
        val borderColor = if (borderW > 0f) {
            runCatching { Color.parseColor(img.item.borderHex.trim()) }.getOrDefault(Color.WHITE)
        } else Color.TRANSPARENT

        canvas.save()
        if (abs(pose.rotationDegrees) > 0.1f) canvas.rotate(pose.rotationDegrees, cx, cy)
        if (img.item.shadowEnabled) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((80 * anim.alpha * pose.opacity).roundToInt().coerceIn(0, 255), 0, 0, 0)
            }
            if (img.item.circleCrop) {
                canvas.drawCircle(cx + 4f, cy + 6f, min(drawW, drawH) * 0.5f, shadowPaint)
            } else {
                canvas.drawRoundRect(RectF(dst.left + 4f, dst.top + 6f, dst.right + 4f, dst.bottom + 6f), radius, radius, shadowPaint)
            }
        }
        canvas.save()
        if (img.item.circleCrop) {
            canvas.clipPath(Path().apply { addCircle(cx, cy, min(drawW, drawH) * 0.5f, Path.Direction.CW) })
        } else if (radius > 1f) {
            canvas.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
        }
        if (img.item.kenBurnsEnabled) {
            val driftX = (progress01 - 0.5f) * drawW * 0.04f
            val kRect = RectF(
                cx - drawW * 0.5f * kenBurnsScale + driftX,
                cy - drawH * 0.5f * kenBurnsScale,
                cx + drawW * 0.5f * kenBurnsScale + driftX,
                cy + drawH * 0.5f * kenBurnsScale
            )
            canvas.drawBitmap(bmp, null, kRect, paint)
        } else {
            canvas.drawBitmap(bmp, null, dst, paint)
        }
        canvas.restore()
        if (borderW > 0f) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = borderW
                color = Color.argb(
                    (pose.opacity * anim.alpha * 255f).roundToInt().coerceIn(0, 255),
                    Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor)
                )
            }
            if (img.item.circleCrop) {
                canvas.drawCircle(cx, cy, min(drawW, drawH) * 0.5f - borderW * 0.5f, borderPaint)
            } else {
                canvas.drawRoundRect(dst, radius, radius, borderPaint)
            }
        }
        canvas.restore()
    }

    private fun drawSingleCallout(
        canvas: Canvas,
        w: Float,
        h: Float,
        timelineMs: Long,
        callout: ResolvedTextCallout,
        typeface: Typeface
    ) {
        val progress01 = ((timelineMs - callout.startMs).toFloat() / max(1L, callout.endMs - callout.startMs).toFloat()).coerceIn(0f, 1f)
        val pose = interpolateKeyframes(
            keyframes = callout.item.keyframes,
            progress01 = progress01,
            baseX = callout.item.xFraction,
            baseY = callout.item.yFraction,
            baseScale = callout.item.scale,
            baseRotation = 0f,
            baseOpacity = 1f
        )
        val effectiveCallout = if (callout.item.keyframes.isNotEmpty()) {
            callout.item.copy(
                xFraction = pose.xFraction,
                yFraction = pose.yFraction,
                scale = pose.scale.coerceIn(0.4f, 2.2f)
            )
        } else callout.item
        val baseAnim = graphicsRenderer.computeAnimationTransform(timelineMs, callout.startMs, callout.endMs, callout.item.animation)
        val finalAnim = if (callout.item.keyframes.isNotEmpty()) {
            baseAnim.copy(alpha = (baseAnim.alpha * pose.opacity).coerceIn(0f, 1f))
        } else baseAnim
        graphicsRenderer.drawTextCallout(canvas, w, h, effectiveCallout, typeface, finalAnim, timelineMs)
    }
}
