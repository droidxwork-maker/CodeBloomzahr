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
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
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
    private val analysisEngine: VideoAnalysisEngine = VideoAnalysisEngine()
) {
    private val mainHandler = Handler(Looper.getMainLooper())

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
        val bitmap: Bitmap
    )

    data class ResolvedTextCallout(
        val item: TextCalloutItem,
        val startMs: Long,
        val endMs: Long
    )

    data class ResolvedOverlayBundle(
        val outputWidth: Int,
        val outputHeight: Int,
        val subtitles: List<ResolvedSubtitle>,
        val images: List<ResolvedImageOverlay>,
        val callouts: List<ResolvedTextCallout>,
        val subtitleStyle: SubtitleStylePreset
    ) {
        fun recycleBitmaps() {
            images.forEach {
                if (!it.bitmap.isRecycled) it.bitmap.recycle()
            }
        }
    }

    private fun buildResolvedBundle(project: VideoTimelineProject): ResolvedOverlayBundle {
        val (outW, outH) = project.resolveOutputDimensions()
        val slices = project.buildPlaybackSlices()
        val subs = project.subtitles.mapNotNull { seg ->
            if (seg.text.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(seg.startMs, seg.endMs, seg.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedSubtitle(seg, interval.startMs, interval.endMs)
        }
        val callouts = project.textCallouts.mapNotNull { c ->
            if (c.text.isBlank()) return@mapNotNull null
            val interval = project.resolveInterval(c.startMs, c.endMs, c.anchorSpace, slices)
                ?: return@mapNotNull null
            ResolvedTextCallout(c, interval.startMs, interval.endMs)
        }
        val images = project.imageOverlays.mapNotNull { img ->
            val f = File(img.imagePath)
            if (!f.exists()) return@mapNotNull null
            val interval = project.resolveInterval(img.startMs, img.endMs, img.anchorSpace, slices)
                ?: return@mapNotNull null
            val bmp = decodeScaledOverlayBitmap(f, outW) ?: return@mapNotNull null
            ResolvedImageOverlay(img, interval.startMs, interval.endMs, bmp)
        }
        return ResolvedOverlayBundle(
            outputWidth = outW,
            outputHeight = outH,
            subtitles = subs,
            images = images,
            callouts = callouts,
            subtitleStyle = project.subtitleStyle
        )
    }

    private fun decodeScaledOverlayBitmap(file: File, outputWidth: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val targetMax = max(256, outputWidth)
        var inSample = 1
        while (opts.outWidth / inSample > targetMax * 2 || opts.outHeight / inSample > targetMax * 2) {
            inSample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    /**
     * Renders a single preview frame PNG at [outputTimestampMs] showing exact crop, color filter,
     * subtitles, animated callouts, and image overlays.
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
            val localOutMs = clampedOutMs - slice.outputStartMs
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
            try {
                val outBitmap = Bitmap.createBitmap(bundle.outputWidth, bundle.outputHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBitmap)
                canvas.drawColor(Color.BLACK)

                // Center-crop / scale source frame to target output aspect ratio
                val scale = max(
                    bundle.outputWidth.toFloat() / rawFrame.width.toFloat(),
                    bundle.outputHeight.toFloat() / rawFrame.height.toFloat()
                )
                val scaledW = rawFrame.width * scale
                val scaledH = rawFrame.height * scale
                val dx = (bundle.outputWidth - scaledW) * 0.5f
                val dy = (bundle.outputHeight - scaledH) * 0.5f
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(dx, dy)
                }

                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                buildColorMatrix(project.colorGrade)?.let { cm ->
                    framePaint.colorFilter = ColorMatrixColorFilter(cm)
                }
                canvas.drawBitmap(rawFrame, matrix, framePaint)

                // Draw overlays & subtitles identically to final MP4
                val typeface = loadVazirmatnBold()
                drawOverlaysOntoCanvas(canvas, clampedOutMs, bundle, typeface)

                outputPngFile.parentFile?.mkdirs()
                FileOutputStream(outputPngFile).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                outBitmap.recycle()
                outputPngFile
            } finally {
                rawFrame.recycle()
                bundle.recycleBitmaps()
            }
        }
    }

    /**
     * Full hardware-accelerated MP4 render via Jetpack Media3 Transformer.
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
        val mixedWavFile = File(tempDir, "mixed_audio_${System.currentTimeMillis()}.wav")
        val tmpOutputFile = File(outputMp4File.parentFile ?: tempDir, "render_tmp_${System.currentTimeMillis()}.mp4")
        tmpOutputFile.parentFile?.mkdirs()
        outputMp4File.parentFile?.mkdirs()

        try {
            onProgress(0.05f, "Mixing & ducking audio...")
            val hasMixedAudio = mixAudioTrackToWav(
                project = project,
                slices = slices,
                resolvedSubtitles = bundle.subtitles,
                outputWavFile = mixedWavFile
            )

            onProgress(0.15f, "Building video composition...")
            val typeface = loadVazirmatnBold()
            val compositeOverlay = TimelineCompositeBitmapOverlay(bundle, typeface)
            val colorEffects = buildMedia3ColorEffects(project.colorGrade)
            val presentation = Presentation.createForWidthAndHeight(
                bundle.outputWidth,
                bundle.outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )

            // Build video sequence across cut/speed slices
            val videoItems = slices.mapIndexed { idx, slice ->
                val clipConfig = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(slice.sourceStartMs)
                    .setEndPositionMs(slice.sourceEndMs)
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.fromFile(srcFile))
                    .setClippingConfiguration(clipConfig)
                    .build()

                val sliceVideoEffects = mutableListOf<Effect>()
                if (abs(slice.speed - 1.0f) > 0.01f) {
                    sliceVideoEffects += SpeedChangeEffect(slice.speed)
                }
                sliceVideoEffects.addAll(colorEffects)
                sliceVideoEffects += presentation
                // Attach composite overlay effect on single-slice directly or sequence-level
                if (slices.size == 1) {
                    sliceVideoEffects += OverlayEffect(listOf(compositeOverlay))
                }

                EditedMediaItem.Builder(mediaItem)
                    .setRemoveAudio(true)
                    .setEffects(androidx.media3.transformer.Effects(emptyList(), sliceVideoEffects))
                    .build()
            }

            // If multiple slices exist, apply compositeOverlay at Composition or item level:
            // Note: When multiple items are in a sequence, item-level OverlayEffect uses local item presentationTimeUs;
            // we adjust with slice.outputStartMs via TimelineCompositeBitmapOverlay wrapper if multi-slice!
            val finalVideoItems = if (slices.size <= 1) {
                videoItems
            } else {
                slices.map { slice ->
                    val clipConfig = MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(slice.sourceStartMs)
                        .setEndPositionMs(slice.sourceEndMs)
                        .build()
                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.fromFile(srcFile))
                        .setClippingConfiguration(clipConfig)
                        .build()
                    val itemOverlay = TimelineCompositeBitmapOverlay(
                        bundle = bundle,
                        typeface = typeface,
                        baseOffsetMs = slice.outputStartMs
                    )
                    val sliceEffects = mutableListOf<Effect>()
                    if (abs(slice.speed - 1.0f) > 0.01f) {
                        sliceEffects += SpeedChangeEffect(slice.speed)
                    }
                    sliceEffects.addAll(colorEffects)
                    sliceEffects += presentation
                    sliceEffects += OverlayEffect(listOf(itemOverlay))
                    EditedMediaItem.Builder(mediaItem)
                        .setRemoveAudio(true)
                        .setEffects(androidx.media3.transformer.Effects(emptyList(), sliceEffects))
                        .build()
                }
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
            runCatching { mixedWavFile.delete() }
            bundle.recycleBitmaps()
        }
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

    /**
     * Mixes trimmed/cut/sped original video audio + looping background music with speech-aware
     * auto-ducking (~0.26x music gain during speech with smooth 250ms ramps) + fade-in/out.
     */
    private suspend fun mixAudioTrackToWav(
        project: VideoTimelineProject,
        slices: List<TimelineSegmentSlice>,
        resolvedSubtitles: List<ResolvedSubtitle>,
        outputWavFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val mix = project.audioMix
        val clip = project.sourceClip ?: return@withContext false
        val totalOutMs = slices.lastOrNull()?.outputEndMs ?: return@withContext false
        if (totalOutMs <= 0L) return@withContext false

        val targetRate = 44_100
        val channels = 2
        val totalFrames = max(1, ((totalOutMs * targetRate) / 1000L).toInt())

        val musicFile = mix.musicFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val wantsOrigAudio = clip.hasAudio && mix.originalVolume > 0.01f
        val wantsMusic = musicFile != null && mix.musicVolume > 0.01f
        if (!wantsOrigAudio && !wantsMusic) return@withContext false

        val mixBuf = FloatArray(totalFrames * channels)

        if (wantsOrigAudio) {
            val (origPcm, _) = analysisEngine.decodeAudioToPcm(
                mediaFile = File(clip.filePath),
                targetSampleRateHz = targetRate,
                targetChannels = channels
            )
            if (origPcm.isNotEmpty()) {
                val origTotalFrames = origPcm.size / channels
                for (slice in slices) {
                    val outStartFrame = ((slice.outputStartMs * targetRate) / 1000L).toInt().coerceIn(0, totalFrames)
                    val outEndFrame = ((slice.outputEndMs * targetRate) / 1000L).toInt().coerceIn(outStartFrame, totalFrames)
                    val sliceOutFrames = outEndFrame - outStartFrame
                    if (sliceOutFrames <= 0) continue

                    val srcStartFrame = (slice.sourceStartMs * targetRate) / 1000.0
                    val srcEndFrame = (slice.sourceEndMs * targetRate) / 1000.0
                    val srcSpan = max(1.0, srcEndFrame - srcStartFrame)

                    for (i in 0 until sliceOutFrames) {
                        val srcFramePos = srcStartFrame + (i.toDouble() / sliceOutFrames) * srcSpan
                        val sf0 = srcFramePos.toInt().coerceIn(0, max(0, origTotalFrames - 1))
                        val sf1 = (sf0 + 1).coerceIn(0, max(0, origTotalFrames - 1))
                        val frac = (srcFramePos - sf0).toFloat()
                        val fadeEnv = sliceEdgeEnvelope(i, sliceOutFrames)

                        for (c in 0 until channels) {
                            val s0 = origPcm[sf0 * channels + c] / 32768f
                            val s1 = origPcm[sf1 * channels + c] / 32768f
                            val sample = (s0 + (s1 - s0) * frac) * mix.originalVolume * fadeEnv
                            mixBuf[(outStartFrame + i) * channels + c] += sample
                        }
                    }
                }
            }
        }

        if (wantsMusic && musicFile != null) {
            val (musicPcm, _) = analysisEngine.decodeAudioToPcm(
                mediaFile = musicFile,
                targetSampleRateHz = targetRate,
                targetChannels = channels
            )
            if (musicPcm.isNotEmpty()) {
                val musicFrames = max(1, musicPcm.size / channels)
                val startOffsetFrames = ((mix.musicStartOffsetMs * targetRate) / 1000L).toInt()
                    .coerceIn(0, max(0, musicFrames - 1))
                val fadeInFrames = ((mix.fadeInMs * targetRate) / 1000L).toInt().coerceAtLeast(0)
                val fadeOutFrames = ((mix.fadeOutMs * targetRate) / 1000L).toInt().coerceAtLeast(0)
                val rampSamples = (targetRate * 0.25f).coerceAtLeast(1f)
                var currentDuckGain = 1.0f

                for (f in 0 until totalFrames) {
                    val timeMs = (f * 1000L) / targetRate
                    val isSpeechActive = mix.autoDuckOnSpeech && resolvedSubtitles.any { sub ->
                        timeMs in (sub.startMs - 150L)..(sub.endMs + 150L)
                    }
                    val targetDuck = if (isSpeechActive) 0.26f else 1.0f
                    val step = 1.0f / rampSamples
                    currentDuckGain = when {
                        currentDuckGain < targetDuck -> min(targetDuck, currentDuckGain + step)
                        currentDuckGain > targetDuck -> max(targetDuck, currentDuckGain - step)
                        else -> targetDuck
                    }

                    var env = 1.0f
                    if (fadeInFrames > 0 && f < fadeInFrames) {
                        env *= f.toFloat() / fadeInFrames
                    }
                    if (fadeOutFrames > 0 && f > totalFrames - fadeOutFrames) {
                        env *= max(0f, (totalFrames - f).toFloat() / fadeOutFrames)
                    }

                    val mf = (startOffsetFrames + f) % musicFrames
                    val gain = mix.musicVolume * currentDuckGain * env
                    for (c in 0 until channels) {
                        val ms = musicPcm[mf * channels + c] / 32768f
                        mixBuf[f * channels + c] += ms * gain
                    }
                }
            }
        }

        // Soft limiter to prevent clipping when mixing voice + music
        val outShorts = ShortArray(mixBuf.size)
        for (i in mixBuf.indices) {
            val v = mixBuf[i]
            val limited = when {
                v > 0.92f -> 0.92f + (v - 0.92f) / (1f + abs(v - 0.92f) * 8f)
                v < -0.92f -> -0.92f + (v + 0.92f) / (1f + abs(v + 0.92f) * 8f)
                else -> v
            }.coerceIn(-0.99f, 0.99f)
            outShorts[i] = (limited * 32767f).roundToInt().toShort()
        }

        VideoAudioSignalHelpers.writeWavFile(outputWavFile, outShorts, targetRate, channels)
        true
    }

    private fun sliceEdgeEnvelope(frameIndex: Int, totalFrames: Int): Float {
        val ramp = min(400, totalFrames / 6).coerceAtLeast(1)
        return when {
            frameIndex < ramp -> frameIndex.toFloat() / ramp
            frameIndex > totalFrames - ramp -> max(0f, (totalFrames - frameIndex).toFloat() / ramp)
            else -> 1f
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

        // Saturation
        val satMult = (spec.saturation + p.saturationDelta / 100f).coerceIn(0f, 2.2f)
        cm.setSaturation(satMult)

        // Contrast + RGB scale + Brightness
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

    private inner class TimelineCompositeBitmapOverlay(
        private val bundle: ResolvedOverlayBundle,
        private val typeface: Typeface,
        private val baseOffsetMs: Long = 0L
    ) : BitmapOverlay() {
        private var cachedStateKey: String? = null
        private var cachedBitmap: Bitmap? = null

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val timelineMs = baseOffsetMs + (presentationTimeUs / 1000L)
            val key = computeFrameVisualKey(timelineMs, bundle)
            val existing = cachedBitmap
            if (existing != null && !existing.isRecycled && key == cachedStateKey) {
                return existing
            }
            val nextBitmap = Bitmap.createBitmap(
                bundle.outputWidth,
                bundle.outputHeight,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(nextBitmap)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            drawOverlaysOntoCanvas(canvas, timelineMs, bundle, typeface)
            cachedBitmap = nextBitmap
            cachedStateKey = key
            return nextBitmap
        }

        override fun release() {
            super.release()
            cachedBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedBitmap = null
        }
    }

    private fun computeFrameVisualKey(ms: Long, bundle: ResolvedOverlayBundle): String {
        val activeImgs = bundle.images.filter { ms in it.startMs..it.endMs }
        val activeCalls = bundle.callouts.filter { ms in it.startMs..it.endMs }
        val activeSubs = bundle.subtitles.filter { ms in it.startMs..it.endMs }
        val animAnimating = activeImgs.any { isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation) } ||
            activeCalls.any { isAnimatingAt(ms, it.startMs, it.endMs, it.item.animation) }
        val bucket = if (animAnimating) (ms / 33L) else 0L
        return buildString {
            append(bucket).append('|')
            activeImgs.forEach { append('i').append(it.item.id).append(',') }
            activeCalls.forEach { append('c').append(it.item.id).append(',') }
            activeSubs.forEach { append('s').append(it.item.id).append(',') }
        }
    }

    private fun isAnimatingAt(ms: Long, startMs: Long, endMs: Long, anim: AnimationPreset): Boolean {
        if (anim == AnimationPreset.NONE) return false
        val inWin = min(280L, (endMs - startMs) / 3L)
        return (ms - startMs) < inWin || (endMs - ms) < inWin
    }

    private fun drawOverlaysOntoCanvas(
        canvas: Canvas,
        timelineMs: Long,
        bundle: ResolvedOverlayBundle,
        typeface: Typeface
    ) {
        val w = bundle.outputWidth.toFloat()
        val h = bundle.outputHeight.toFloat()

        // 1. Image Overlays
        for (img in bundle.images) {
            if (timelineMs !in img.startMs..img.endMs) continue
            val progress = computeAnimationTransform(timelineMs, img.startMs, img.endMs, img.item.animation)
            val targetW = w * img.item.widthFraction
            val aspect = img.bitmap.height.toFloat() / img.bitmap.width.coerceAtLeast(1).toFloat()
            val targetH = targetW * aspect
            val cx = w * img.item.xFraction + progress.translateX * w
            val cy = h * img.item.yFraction + progress.translateY * h
            val drawW = targetW * progress.scale
            val drawH = targetH * progress.scale

            val dst = RectF(cx - drawW * 0.5f, cy - drawH * 0.5f, cx + drawW * 0.5f, cy + drawH * 0.5f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (img.item.opacity * progress.alpha * 255f).roundToInt().coerceIn(0, 255)
            }
            canvas.save()
            // Subtle shadow behind graphic card
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((80 * progress.alpha).roundToInt().coerceIn(0, 255), 0, 0, 0)
            }
            val radius = max(12f, w * 0.018f)
            canvas.drawRoundRect(
                RectF(dst.left + 4f, dst.top + 6f, dst.right + 4f, dst.bottom + 6f),
                radius,
                radius,
                shadowPaint
            )
            canvas.drawBitmap(img.bitmap, null, dst, paint)
            canvas.restore()
        }

        // 2. Animated Text Callout Badges / Titles
        for (callout in bundle.callouts) {
            if (timelineMs !in callout.startMs..callout.endMs) continue
            val progress = computeAnimationTransform(timelineMs, callout.startMs, callout.endMs, callout.item.animation)
            val accentColor = runCatching { Color.parseColor(callout.item.accentColorHex) }
                .getOrDefault(Color.rgb(0, 200, 150))

            val fontSize = max(24f, w * 0.036f)
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = fontSize
                this.typeface = typeface
            }
            val maxTextW = (w * 0.72f).roundToInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder.obtain(callout.item.text, 0, callout.item.text.length, textPaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()
            val textW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: fontSize * 2f
            val padH = w * 0.034f
            val padV = h * 0.014f
            val boxW = textW + padH * 2f
            val boxH = layout.height + padV * 2f

            val cx = w * callout.item.xFraction + progress.translateX * w
            val cy = h * callout.item.yFraction + progress.translateY * h
            val boxRect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
            val alphaInt = (progress.alpha * 255f).roundToInt().coerceIn(0, 255)

            canvas.save()
            canvas.scale(progress.scale, progress.scale, cx, cy)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alphaInt * 0.88f).roundToInt(), 18, 22, 30)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(3f, w * 0.004f)
                color = Color.argb(alphaInt, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            }
            val corner = max(18f, w * 0.024f)
            canvas.drawRoundRect(boxRect, corner, corner, bgPaint)
            canvas.drawRoundRect(boxRect, corner, corner, borderPaint)

            textPaint.alpha = alphaInt
            canvas.translate(cx - maxTextW * 0.5f, boxRect.top + padV)
            layout.draw(canvas)
            canvas.restore()
        }

        // 3. Crisp RTL-safe Subtitles
        for (sub in bundle.subtitles) {
            if (timelineMs !in sub.startMs..sub.endMs) continue
            drawSubtitle(canvas, w, h, sub.item, bundle.subtitleStyle, typeface)
        }
    }

    private fun drawSubtitle(
        canvas: Canvas,
        w: Float,
        h: Float,
        sub: SubtitleSegment,
        style: SubtitleStylePreset,
        typeface: Typeface
    ) {
        val baseSize = max(26f, w * 0.043f) * sub.fontScale
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseSize
            this.typeface = typeface
            color = when (style) {
                SubtitleStylePreset.YELLOW_CINEMA -> Color.rgb(255, 224, 66)
                else -> Color.WHITE
            }
            if (style == SubtitleStylePreset.MINIMAL_SHADOW || style == SubtitleStylePreset.YELLOW_CINEMA) {
                setShadowLayer(6f, 0f, 3f, Color.argb(230, 0, 0, 0))
            }
        }
        val maxTextW = (w * 0.84f).roundToInt().coerceAtLeast(160)
        val layout = StaticLayout.Builder.obtain(sub.text, 0, sub.text.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.05f)
            .setIncludePad(false)
            .build()

        val measuredW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: baseSize * 2f
        val padH = w * 0.038f
        val padV = h * 0.015f
        val boxW = measuredW + padH * 2f
        val boxH = layout.height + padV * 2f
        val cx = w * 0.5f
        val cy = (h * sub.yFraction).coerceIn(boxH * 0.6f, h - boxH * 0.6f)
        val boxRect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)

        canvas.save()
        when (style) {
            SubtitleStylePreset.VAZIRMATN_BOX -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 12, 14, 20) }
                val radius = max(16f, w * 0.022f)
                canvas.drawRoundRect(boxRect, radius, radius, bg)
            }
            SubtitleStylePreset.MODERN_CLEAN -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 24, 30, 44) }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0025f)
                    color = Color.argb(130, 255, 255, 255)
                }
                val radius = max(24f, boxH * 0.45f)
                canvas.drawRoundRect(boxRect, radius, radius, bg)
                canvas.drawRoundRect(boxRect, radius, radius, border)
            }
            SubtitleStylePreset.YELLOW_CINEMA,
            SubtitleStylePreset.MINIMAL_SHADOW -> {
                // Dark outline stroke behind text for maximum readability on bright video frames
                val strokePaint = TextPaint(textPaint).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(4f, baseSize * 0.14f)
                    color = Color.argb(215, 0, 0, 0)
                }
                val strokeLayout = StaticLayout.Builder.obtain(sub.text, 0, sub.text.length, strokePaint, maxTextW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(6f, 1.05f)
                    .setIncludePad(false)
                    .build()
                canvas.translate(cx - maxTextW * 0.5f, boxRect.top + padV)
                strokeLayout.draw(canvas)
                layout.draw(canvas)
                canvas.restore()
                return
            }
        }

        canvas.translate(cx - maxTextW * 0.5f, boxRect.top + padV)
        layout.draw(canvas)
        canvas.restore()
    }

    private data class AnimTransform(
        val alpha: Float = 1f,
        val scale: Float = 1f,
        val translateX: Float = 0f,
        val translateY: Float = 0f
    )

    private fun computeAnimationTransform(
        ms: Long,
        startMs: Long,
        endMs: Long,
        anim: AnimationPreset
    ): AnimTransform {
        if (anim == AnimationPreset.NONE) return AnimTransform()
        val dur = max(1L, endMs - startMs)
        val ramp = min(260L, dur / 3L).coerceAtLeast(40L)
        val enterT = ((ms - startMs).toFloat() / ramp.toFloat()).coerceIn(0f, 1f)
        val exitT = ((endMs - ms).toFloat() / ramp.toFloat()).coerceIn(0f, 1f)
        val ease = min(easeOutCubic(enterT), easeOutCubic(exitT))

        return when (anim) {
            AnimationPreset.NONE -> AnimTransform()
            AnimationPreset.FADE -> AnimTransform(alpha = ease)
            AnimationPreset.POP -> AnimTransform(alpha = ease, scale = 0.72f + 0.28f * ease)
            AnimationPreset.SLIDE_UP -> AnimTransform(alpha = ease, translateY = (1f - ease) * 0.06f)
            AnimationPreset.SLIDE_DOWN -> AnimTransform(alpha = ease, translateY = -(1f - ease) * 0.06f)
            AnimationPreset.SLIDE_LEFT -> AnimTransform(alpha = ease, translateX = (1f - ease) * 0.08f)
            AnimationPreset.SLIDE_RIGHT -> AnimTransform(alpha = ease, translateX = -(1f - ease) * 0.08f)
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }
}
