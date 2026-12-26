package com.example.videoagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class VideoMetadataProbe(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val hasAudio: Boolean,
    val bitrateBps: Long,
    val mimeType: String
)

data class SilenceInterval(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val averageRms: Float
)

data class AudioEnergyWindow(
    val startMs: Long,
    val endMs: Long,
    val averageRms: Float,
    val level: String // LOW, MEDIUM, HIGH
)

data class AudioAnalysisSummary(
    val sampleRateHz: Int,
    val totalDurationMs: Long,
    val silenceIntervals: List<SilenceInterval>,
    val peakMomentsMs: List<Long>,
    val estimatedBpm: Int = 0,
    val beatMomentsMs: List<Long> = emptyList(),
    val energySegments: List<AudioEnergyWindow> = emptyList()
)

data class NormalizedFaceBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

data class SafeOverlayZone(
    val name: String,
    val xFraction: Float,
    val yFraction: Float
)

data class NormalizedPoint(
    val x: Float,
    val y: Float,
    val likelihood: Float = 1f
)

data class HandGestureInterval(
    val side: String, // LEFT, RIGHT, BOTH
    val startMs: Long,
    val endMs: Long,
    val peakLeftWrist: NormalizedPoint? = null,
    val peakRightWrist: NormalizedPoint? = null
)

data class PoseFrameAnalysis(
    val timestampMs: Long,
    val leftWrist: NormalizedPoint? = null,
    val rightWrist: NormalizedPoint? = null,
    val leftShoulder: NormalizedPoint? = null,
    val rightShoulder: NormalizedPoint? = null,
    val nose: NormalizedPoint? = null,
    val isLeftHandRaised: Boolean = false,
    val isRightHandRaised: Boolean = false
)

data class KeyframeSceneAnalysis(
    val timestampMs: Long,
    val faces: List<NormalizedFaceBox>,
    val recommendedSubtitleYFraction: Float,
    val safeZones: List<SafeOverlayZone>,
    val sceneChangeScore: Float = 0f,
    val isSceneChange: Boolean = false,
    val leftWrist: NormalizedPoint? = null,
    val rightWrist: NormalizedPoint? = null,
    val isLeftHandRaised: Boolean = false,
    val isRightHandRaised: Boolean = false,
    val dominantColorHex: String = ""
)

object VideoAudioSignalHelpers {

    /**
     * Computes RMS-based silence intervals & high-energy peak timestamps from 16-bit mono PCM samples.
     * Pure Kotlin so it is 100% unit-testable on JVM.
     */
    fun analyzePcm16Mono(
        samples: ShortArray,
        sampleRateHz: Int,
        minSilenceDurationMs: Long = 550L,
        silenceRmsThresholdNorm: Float = 0.018f
    ): AudioAnalysisSummary {
        if (samples.isEmpty() || sampleRateHz <= 0) {
            return AudioAnalysisSummary(
                sampleRateHz = sampleRateHz,
                totalDurationMs = 0L,
                silenceIntervals = emptyList(),
                peakMomentsMs = emptyList()
            )
        }
        val windowSamples = max(160, (sampleRateHz * 50) / 1000) // 50ms windows
        val windowMs = (windowSamples * 1000L) / sampleRateHz
        val totalDurationMs = (samples.size * 1000L) / sampleRateHz

        val windowRmsList = mutableListOf<Pair<Long, Float>>()
        var offset = 0
        while (offset < samples.size) {
            val end = min(samples.size, offset + windowSamples)
            var sumSq = 0.0
            for (i in offset until end) {
                val norm = samples[i].toDouble() / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / max(1, end - offset)).toFloat()
            val startMs = (offset * 1000L) / sampleRateHz
            windowRmsList += startMs to rms
            offset = end
        }

        val silences = mutableListOf<SilenceInterval>()
        var silenceStartMs: Long? = null
        var rmsAccum = 0f
        var rmsCount = 0

        for ((wStartMs, rms) in windowRmsList) {
            if (rms < silenceRmsThresholdNorm) {
                if (silenceStartMs == null) {
                    silenceStartMs = wStartMs
                    rmsAccum = rms
                    rmsCount = 1
                } else {
                    rmsAccum += rms
                    rmsCount++
                }
            } else {
                val sStart = silenceStartMs
                if (sStart != null) {
                    val dur = wStartMs - sStart
                    if (dur >= minSilenceDurationMs) {
                        silences += SilenceInterval(
                            startMs = sStart,
                            endMs = wStartMs,
                            durationMs = dur,
                            averageRms = rmsAccum / max(1, rmsCount)
                        )
                    }
                    silenceStartMs = null
                }
            }
        }
        val trailingStart = silenceStartMs
        if (trailingStart != null) {
            val dur = totalDurationMs - trailingStart
            if (dur >= minSilenceDurationMs) {
                silences += SilenceInterval(
                    startMs = trailingStart,
                    endMs = totalDurationMs,
                    durationMs = dur,
                    averageRms = rmsAccum / max(1, rmsCount)
                )
            }
        }

        // Identify top distinct energy peaks spaced at least 1500ms apart for visual emphasis beats
        val avgRms = if (windowRmsList.isNotEmpty()) {
            windowRmsList.map { it.second }.average().toFloat()
        } else {
            0f
        }
        val peakThreshold = max(avgRms * 1.45f, silenceRmsThresholdNorm * 2.5f)
        val peaks = mutableListOf<Long>()
        for ((wStartMs, rms) in windowRmsList.sortedByDescending { it.second }) {
            if (rms < peakThreshold) break
            if (peaks.none { abs(it - wStartMs) < 1500L }) {
                peaks += (wStartMs + windowMs / 2L).coerceAtMost(totalDurationMs)
                if (peaks.size >= 8) break
            }
        }

        val (estimatedBpm, beatMomentsMs, energySegments) = computeEnergyProfileAndBpm(
            windowRmsList = windowRmsList,
            windowMs = windowMs,
            avgRms = avgRms,
            totalDurationMs = totalDurationMs
        )

        return AudioAnalysisSummary(
            sampleRateHz = sampleRateHz,
            totalDurationMs = totalDurationMs,
            silenceIntervals = silences,
            peakMomentsMs = peaks.sorted(),
            estimatedBpm = estimatedBpm,
            beatMomentsMs = beatMomentsMs,
            energySegments = energySegments
        )
    }

    /**
     * Computes coarse energy windows (LOW/MEDIUM/HIGH), rhythmic onset/beat timestamps,
     * and an approximate BPM estimate directly from 50ms RMS windows (zero external DSP libs).
     */
    fun computeEnergyProfileAndBpm(
        windowRmsList: List<Pair<Long, Float>>,
        windowMs: Long,
        avgRms: Float,
        totalDurationMs: Long
    ): Triple<Int, List<Long>, List<AudioEnergyWindow>> {
        if (windowRmsList.size < 4 || avgRms <= 0.002f) {
            return Triple(0, emptyList(), emptyList())
        }

        // 1. Energy profile grouped into ~2-second windows
        val bucketMs = 2000L
        val energySegments = mutableListOf<AudioEnergyWindow>()
        var idx = 0
        while (idx < windowRmsList.size) {
            val start = windowRmsList[idx].first
            var end = start + windowMs
            var sum = 0f
            var count = 0
            while (idx < windowRmsList.size && windowRmsList[idx].first < start + bucketMs) {
                sum += windowRmsList[idx].second
                end = min(totalDurationMs.coerceAtLeast(windowRmsList[idx].first + windowMs), windowRmsList[idx].first + windowMs)
                count++
                idx++
            }
            val bucketAvg = if (count > 0) sum / count else 0f
            val level = when {
                bucketAvg >= avgRms * 1.25f -> "HIGH"
                bucketAvg <= avgRms * 0.65f -> "LOW"
                else -> "MEDIUM"
            }
            energySegments += AudioEnergyWindow(start, end, bucketAvg, level)
        }

        // 2. Positive RMS onset detection spaced >= 260ms apart (caps at <= ~230 BPM)
        val fluxes = FloatArray(windowRmsList.size)
        var positiveSum = 0.0
        for (i in 1 until windowRmsList.size) {
            val delta = windowRmsList[i].second - windowRmsList[i - 1].second
            if (delta > 0f) {
                fluxes[i] = delta
                positiveSum += delta
            }
        }
        val avgFlux = (positiveSum / max(1, windowRmsList.size - 1)).toFloat()
        val fluxThreshold = max(avgFlux * 2.2f, avgRms * 0.28f)
        val beats = mutableListOf<Long>()
        for (i in 1 until windowRmsList.size - 1) {
            val f = fluxes[i]
            if (f >= fluxThreshold && f >= fluxes[i - 1] && f >= fluxes[i + 1] && windowRmsList[i].second >= avgRms * 0.72f) {
                val ts = (windowRmsList[i].first + windowMs / 2L).coerceAtMost(totalDurationMs)
                if (beats.isEmpty() || ts - beats.last() >= 260L) {
                    beats += ts
                }
            }
        }

        // 3. Median inter-onset interval -> robust BPM estimate (clamped 60..190 BPM)
        val intervals = mutableListOf<Long>()
        for (i in 1 until beats.size) {
            val dt = beats[i] - beats[i - 1]
            if (dt in 300L..1200L) intervals += dt
        }
        val bpm = if (intervals.size >= 3) {
            val sorted = intervals.sorted()
            val medianDt = sorted[sorted.size / 2].toFloat()
            val rawBpm = (60_000f / medianDt).roundToInt()
            if (rawBpm in 55..200) rawBpm else 0
        } else 0

        return Triple(bpm, beats.take(40), energySegments.take(60))
    }

    /**
     * Suggests non-overlapping overlay safe zones and subtitle baseline avoiding detected faces.
     */
    fun computeSafeZones(faces: List<NormalizedFaceBox>): Pair<Float, List<SafeOverlayZone>> {
        val candidateZones = listOf(
            SafeOverlayZone("TOP_CENTER", 0.50f, 0.16f),
            SafeOverlayZone("TOP_LEFT", 0.22f, 0.18f),
            SafeOverlayZone("TOP_RIGHT", 0.78f, 0.18f),
            SafeOverlayZone("MID_LEFT", 0.20f, 0.48f),
            SafeOverlayZone("MID_RIGHT", 0.80f, 0.48f),
            SafeOverlayZone("UPPER_THIRD", 0.50f, 0.28f)
        )
        val safeZones = candidateZones.filter { zone ->
            val zoneRect = RectFCompat(
                zone.xFraction - 0.16f,
                zone.yFraction - 0.10f,
                zone.xFraction + 0.16f,
                zone.yFraction + 0.10f
            )
            faces.none { f ->
                zoneRect.intersects(f.left - 0.04f, f.top - 0.04f, f.right + 0.04f, f.bottom + 0.04f)
            }
        }.ifEmpty {
            listOf(SafeOverlayZone("TOP_EDGE", 0.50f, 0.11f))
        }

        val lowFaceBottom = faces.maxOfOrNull { it.bottom } ?: 0f
        val subtitleY = when {
            lowFaceBottom in 0.72f..0.92f -> 0.14f // Face occupies bottom frame -> move subtitles near top
            else -> 0.84f
        }
        return subtitleY to safeZones
    }

    private data class RectFCompat(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun intersects(oLeft: Float, oTop: Float, oRight: Float, oBottom: Float): Boolean {
            return left < oRight && oLeft < right && top < oBottom && oTop < bottom
        }
    }

    fun writeWavFile(
        outputFile: File,
        samples: ShortArray,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        outputFile.parentFile?.mkdirs()
        val dataSizeBytes = samples.size * 2
        val header = VideoAudioStreaming.buildWavHeader(dataSizeBytes, sampleRateHz, channelCount)
        val chunkShorts = 4096
        val chunkBytes = ByteArray(chunkShorts * 2)
        val bb = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)

        java.io.BufferedOutputStream(FileOutputStream(outputFile), 32 * 1024).use { bos ->
            bos.write(header)
            var offset = 0
            while (offset < samples.size) {
                val count = min(chunkShorts, samples.size - offset)
                bb.clear()
                for (i in 0 until count) {
                    bb.putShort(samples[offset + i])
                }
                bos.write(chunkBytes, 0, count * 2)
                offset += count
            }
            bos.flush()
        }
    }

    /**
     * Groups sampled pose frames into contiguous left/right/both hand-raised intervals.
     * Pure Kotlin for direct JVM unit testing.
     */
    fun computeHandGestureWindows(
        frames: List<PoseFrameAnalysis>,
        maxGapMs: Long = 1600L
    ): List<HandGestureInterval> {
        if (frames.isEmpty()) return emptyList()
        val sorted = frames.sortedBy { it.timestampMs }
        val out = mutableListOf<HandGestureInterval>()

        var curSide: String? = null
        var curStart = 0L
        var curEnd = 0L
        var bestLeft: NormalizedPoint? = null
        var bestRight: NormalizedPoint? = null

        fun flush() {
            val side = curSide ?: return
            out += HandGestureInterval(
                side = side,
                startMs = curStart,
                endMs = max(curStart + 300L, curEnd),
                peakLeftWrist = bestLeft,
                peakRightWrist = bestRight
            )
            curSide = null
            bestLeft = null
            bestRight = null
        }

        for (f in sorted) {
            val side = when {
                f.isLeftHandRaised && f.isRightHandRaised -> "BOTH"
                f.isLeftHandRaised -> "LEFT"
                f.isRightHandRaised -> "RIGHT"
                else -> null
            }
            if (side == null) {
                flush()
                continue
            }
            if (curSide == null || curSide != side || f.timestampMs - curEnd > maxGapMs) {
                flush()
                curSide = side
                curStart = f.timestampMs
                curEnd = f.timestampMs
                bestLeft = if (f.isLeftHandRaised) f.leftWrist else null
                bestRight = if (f.isRightHandRaised) f.rightWrist else null
            } else {
                curEnd = f.timestampMs
                if (f.isLeftHandRaised && f.leftWrist != null && (bestLeft == null || f.leftWrist.y < bestLeft!!.y)) {
                    bestLeft = f.leftWrist
                }
                if (f.isRightHandRaised && f.rightWrist != null && (bestRight == null || f.rightWrist.y < bestRight!!.y)) {
                    bestRight = f.rightWrist
                }
            }
        }
        flush()
        return out
    }
}

class VideoAnalysisEngine {

    suspend fun probeVideoMetadata(videoFile: File): VideoMetadataProbe = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) ?: false
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                .orEmpty().ifBlank { "video/mp4" }
            VideoMetadataProbe(
                durationMs = durationMs,
                width = width,
                height = height,
                rotationDegrees = rotation,
                hasAudio = hasAudio,
                bitrateBps = bitrate,
                mimeType = mime
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun probeAudioDurationMs(audioFile: File): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(audioFile.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Decodes the first audio track of [mediaFile] into a normalized 16-bit PCM [ShortArray]
     * at the requested target [targetSampleRateHz] and [targetChannels] (1 or 2).
     */
    suspend fun decodeAudioToPcm(
        mediaFile: File,
        targetSampleRateHz: Int = 16_000,
        targetChannels: Int = 1,
        maxDurationMs: Long = 600_000L
    ): Pair<ShortArray, Int> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(mediaFile.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                return@withContext ShortArray(0) to targetSampleRateHz
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val pcmOut = ByteArrayOutputStream()
            var inputDone = false
            var outputDone = false
            val maxSamplesLimit = ((maxDurationMs / 1000.0) * srcSampleRate * srcChannels * 2).toLong()

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0 || pcmOut.size() >= maxSamplesLimit) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        // Check if float encoding (unlikely by default, 16-bit PCM is standard)
                        if (newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            val enc = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            if (enc != AudioFormat.ENCODING_PCM_16BIT && enc != AudioFormat.ENCODING_DEFAULT) {
                                // Handled gracefully as 16-bit unless explicitly float
                            }
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawBytes = pcmOut.toByteArray()
            if (rawBytes.size < 2) return@withContext ShortArray(0) to targetSampleRateHz
            val shortCount = rawBytes.size / 2
            val srcSamples = ShortArray(shortCount)
            ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(srcSamples)

            val resampled = resampleAndMixChannels(
                src = srcSamples,
                srcRate = srcSampleRate,
                srcChannels = srcChannels,
                dstRate = targetSampleRateHz,
                dstChannels = targetChannels
            )
            resampled to targetSampleRateHz
        } catch (_: Exception) {
            ShortArray(0) to targetSampleRateHz
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun extractAudioWavForStt(
        videoFile: File,
        outputWavFile: File
    ): Pair<Boolean, AudioAnalysisSummary> = withContext(Dispatchers.IO) {
        val rawPcmTmp = File(outputWavFile.parentFile ?: videoFile.parentFile, "${outputWavFile.nameWithoutExtension}_${System.currentTimeMillis()}.raw")
        try {
            val frames = VideoAudioStreaming.decodeAudioToRawPcmFile(
                mediaFile = videoFile,
                outputPcmFile = rawPcmTmp,
                targetSampleRateHz = 16_000,
                targetChannels = 1
            )
            if (frames <= 0L || !rawPcmTmp.exists()) {
                return@withContext false to AudioAnalysisSummary(16_000, 0L, emptyList(), emptyList())
            }
            val summary = VideoAudioStreaming.analyzeRawPcmFileMono(rawPcmTmp, 16_000)
            val wrapped = VideoAudioStreaming.wrapRawPcmAsWav(rawPcmTmp, outputWavFile, 16_000, 1)
            wrapped to summary
        } finally {
            runCatching { rawPcmTmp.delete() }
        }
    }

    /**
     * Streams mono 16kHz audio analysis without keeping PCM samples or writing a WAV file in RAM.
     */
    suspend fun analyzeAudioSummaryStreaming(
        videoFile: File,
        tempDir: File
    ): AudioAnalysisSummary? = withContext(Dispatchers.IO) {
        val rawTmp = File(tempDir, "analyze_pcm_${System.currentTimeMillis()}.raw")
        try {
            val frames = VideoAudioStreaming.decodeAudioToRawPcmFile(
                mediaFile = videoFile,
                outputPcmFile = rawTmp,
                targetSampleRateHz = 16_000,
                targetChannels = 1
            )
            if (frames <= 0L || !rawTmp.exists()) return@withContext null
            VideoAudioStreaming.analyzeRawPcmFileMono(rawTmp, 16_000)
        } finally {
            runCatching { rawTmp.delete() }
        }
    }

    /**
     * Extracts uniformly spaced keyframes and runs on-device ML Kit Face Detection (accurate mode)
     * plus lightweight luma histogram scene-change detection for shot-aware overlay placement.
     */
    suspend fun analyzeScenesWithMlKit(
        videoFile: File,
        sampleCount: Int = 6
    ): List<KeyframeSceneAnalysis> = withContext(Dispatchers.IO) {
        val probe = probeVideoMetadata(videoFile)
        val durationMs = probe.durationMs.coerceAtLeast(1000L)
        val count = sampleCount.coerceIn(1, 12)
        val timestamps = (0 until count).map { idx ->
            if (count == 1) durationMs / 2L
            else ((durationMs * (idx + 0.5)) / count).toLong().coerceIn(0L, durationMs - 50L)
        }

        val retriever = MediaMetadataRetriever()
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setMinFaceSize(0.08f)
            .build()
        val detector = FaceDetection.getClient(options)
        val poseDetector = PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
        )
        val results = mutableListOf<KeyframeSceneAnalysis>()
        var prevHist: FloatArray? = null

        try {
            retriever.setDataSource(videoFile.absolutePath)
            for (tsMs in timestamps) {
                val frame = retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val scaled = scaleBitmapForMlKit(frame, maxSide = 640)
                val hist = computeLumaHistogram(scaled)
                val sceneDiff = prevHist?.let { compareHistograms(it, hist) } ?: 0f
                prevHist = hist
                val dominantHex = VideoColorHarmony.extractDominantColorHexFromBitmap(scaled)

                val faces = runCatching { detectFacesOnBitmap(detector, scaled) }.getOrDefault(emptyList())
                val pose = runCatching { detectPoseOnBitmap(poseDetector, scaled, tsMs) }.getOrNull()
                if (scaled !== frame) scaled.recycle()
                frame.recycle()

                val (subY, safeZones) = VideoAudioSignalHelpers.computeSafeZones(faces)
                results += KeyframeSceneAnalysis(
                    timestampMs = tsMs,
                    faces = faces,
                    recommendedSubtitleYFraction = subY,
                    safeZones = safeZones,
                    sceneChangeScore = sceneDiff,
                    isSceneChange = sceneDiff >= 0.34f,
                    leftWrist = pose?.leftWrist,
                    rightWrist = pose?.rightWrist,
                    isLeftHandRaised = pose?.isLeftHandRaised == true,
                    isRightHandRaised = pose?.isRightHandRaised == true,
                    dominantColorHex = dominantHex
                )
            }
        } finally {
            runCatching { detector.close() }
            runCatching { poseDetector.close() }
            runCatching { retriever.release() }
        }
        results
    }

    suspend fun analyzePoseWindow(
        videoFile: File,
        startMs: Long,
        endMs: Long,
        sampleCount: Int = 6
    ): List<PoseFrameAnalysis> = withContext(Dispatchers.IO) {
        if (!videoFile.exists()) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val poseDetector = PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
        )
        val out = mutableListOf<PoseFrameAnalysis>()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(100L) ?: 1000L
            val safeStart = startMs.coerceIn(0L, max(0L, durMs - 50L))
            val safeEnd = endMs.coerceIn(safeStart, durMs)
            val n = sampleCount.coerceIn(1, 10)
            val timestamps = if (n == 1 || safeEnd - safeStart < 100L) {
                listOf((safeStart + safeEnd) / 2L)
            } else {
                val step = (safeEnd - safeStart).toDouble() / (n - 1).toDouble()
                (0 until n).map { i -> (safeStart + step * i).toLong().coerceIn(0L, durMs - 1L) }.distinct()
            }
            for (ts in timestamps) {
                val frame = retriever.getFrameAtTime(ts * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(ts * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val scaled = scaleBitmapForMlKit(frame, maxSide = 640)
                val pose = runCatching { detectPoseOnBitmap(poseDetector, scaled, ts) }.getOrNull()
                if (scaled !== frame) scaled.recycle()
                frame.recycle()
                if (pose != null) out += pose
            }
        } finally {
            runCatching { poseDetector.close() }
            runCatching { retriever.release() }
        }
        out
    }

    private suspend fun detectPoseOnBitmap(
        detector: com.google.mlkit.vision.pose.PoseDetector,
        bitmap: Bitmap,
        timestampMs: Long
    ): PoseFrameAnalysis = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()
        detector.process(image)
            .addOnSuccessListener { pose ->
                fun lm(type: Int): NormalizedPoint? {
                    val p = pose.getPoseLandmark(type) ?: return null
                    if (p.inFrameLikelihood < 0.45f) return null
                    return NormalizedPoint(
                        x = (p.position.x / w).coerceIn(0f, 1f),
                        y = (p.position.y / h).coerceIn(0f, 1f),
                        likelihood = p.inFrameLikelihood
                    )
                }
                val lw = lm(PoseLandmark.LEFT_WRIST)
                val rw = lm(PoseLandmark.RIGHT_WRIST)
                val ls = lm(PoseLandmark.LEFT_SHOULDER)
                val rs = lm(PoseLandmark.RIGHT_SHOULDER)
                val nose = lm(PoseLandmark.NOSE)
                val leftRaised = lw != null && ((ls != null && lw.y <= ls.y + 0.08f) || (nose != null && lw.y <= nose.y + 0.22f))
                val rightRaised = rw != null && ((rs != null && rw.y <= rs.y + 0.08f) || (nose != null && rw.y <= nose.y + 0.22f))
                if (cont.isActive) {
                    cont.resume(
                        PoseFrameAnalysis(
                            timestampMs = timestampMs,
                            leftWrist = lw,
                            rightWrist = rw,
                            leftShoulder = ls,
                            rightShoulder = rs,
                            nose = nose,
                            isLeftHandRaised = leftRaised,
                            isRightHandRaised = rightRaised
                        )
                    )
                }
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

    private fun computeLumaHistogram(bitmap: Bitmap): FloatArray {
        val bins = FloatArray(16)
        val stepX = max(1, bitmap.width / 24)
        val stepY = max(1, bitmap.height / 24)
        var total = 0f
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val luma = (0.299f * r + 0.587f * g + 0.114f * b)
                val bin = (luma / 16f).toInt().coerceIn(0, 15)
                bins[bin] += 1f
                total += 1f
                x += stepX
            }
            y += stepY
        }
        if (total > 0f) {
            for (i in bins.indices) bins[i] /= total
        }
        return bins
    }

    private fun compareHistograms(a: FloatArray, b: FloatArray): Float {
        var diff = 0f
        for (i in a.indices) diff += abs(a[i] - b[i])
        return (diff * 0.5f).coerceIn(0f, 1f)
    }

    private suspend fun detectFacesOnBitmap(
        detector: com.google.mlkit.vision.face.FaceDetector,
        bitmap: Bitmap
    ): List<NormalizedFaceBox> = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()
        detector.process(image)
            .addOnSuccessListener { faces ->
                val mapped = faces.map { face ->
                    val box: RectF = RectF(face.boundingBox)
                    NormalizedFaceBox(
                        left = (box.left / w).coerceIn(0f, 1f),
                        top = (box.top / h).coerceIn(0f, 1f),
                        right = (box.right / w).coerceIn(0f, 1f),
                        bottom = (box.bottom / h).coerceIn(0f, 1f)
                    )
                }
                if (cont.isActive) cont.resume(mapped)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

    private fun scaleBitmapForMlKit(src: Bitmap, maxSide: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxSide && h <= maxSide) return src
        val ratio = maxSide.toFloat() / max(w, h).toFloat()
        val newW = max(32, (w * ratio).roundToInt())
        val newH = max(32, (h * ratio).roundToInt())
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }

    companion object {
        fun resampleAndMixChannels(
            src: ShortArray,
            srcRate: Int,
            srcChannels: Int,
            dstRate: Int,
            dstChannels: Int
        ): ShortArray {
            if (src.isEmpty() || srcRate <= 0 || srcChannels <= 0 || dstRate <= 0 || dstChannels <= 0) {
                return ShortArray(0)
            }
            val srcFrames = src.size / srcChannels
            if (srcFrames == 0) return ShortArray(0)
            if (srcRate == dstRate && srcChannels == dstChannels) return src

            val dstFrames = max(1, ((srcFrames.toDouble() * dstRate) / srcRate).toInt())
            val out = ShortArray(dstFrames * dstChannels)
            val rateRatio = srcRate.toDouble() / dstRate.toDouble()

            for (df in 0 until dstFrames) {
                val srcPos = df * rateRatio
                val i0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
                val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
                val frac = (srcPos - i0).toFloat()

                if (dstChannels == 1) {
                    var sum0 = 0f
                    var sum1 = 0f
                    for (c in 0 until srcChannels) {
                        sum0 += src[i0 * srcChannels + c]
                        sum1 += src[i1 * srcChannels + c]
                    }
                    val v0 = sum0 / srcChannels
                    val v1 = sum1 / srcChannels
                    val interp = v0 + (v1 - v0) * frac
                    out[df] = interp.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                } else {
                    for (dc in 0 until dstChannels) {
                        val sc = if (srcChannels == 1) 0 else dc.coerceAtMost(srcChannels - 1)
                        val v0 = src[i0 * srcChannels + sc].toFloat()
                        val v1 = src[i1 * srcChannels + sc].toFloat()
                        val interp = v0 + (v1 - v0) * frac
                        out[df * dstChannels + dc] = interp.roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }
            }
            return out
        }
    }
}
