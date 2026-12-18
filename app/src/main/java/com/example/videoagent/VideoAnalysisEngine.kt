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

data class AudioAnalysisSummary(
    val sampleRateHz: Int,
    val totalDurationMs: Long,
    val silenceIntervals: List<SilenceInterval>,
    val peakMomentsMs: List<Long>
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

data class KeyframeSceneAnalysis(
    val timestampMs: Long,
    val faces: List<NormalizedFaceBox>,
    val recommendedSubtitleYFraction: Float,
    val safeZones: List<SafeOverlayZone>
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

        return AudioAnalysisSummary(
            sampleRateHz = sampleRateHz,
            totalDurationMs = totalDurationMs,
            silenceIntervals = silences,
            peakMomentsMs = peaks.sorted()
        )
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
        val byteRate = sampleRateHz * channelCount * 2
        val blockAlign = (channelCount * 2).toShort()

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSizeBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1) // AudioFormat = 1 (PCM)
            putShort(channelCount.toShort())
            putInt(sampleRateHz)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSizeBytes)
        }.array()

        val sampleBuf = ByteBuffer.allocate(dataSizeBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            sampleBuf.putShort(s)
        }
        FileOutputStream(outputFile).use { fos ->
            fos.write(header)
            fos.write(sampleBuf.array())
            fos.flush()
        }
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
        val (samples, rate) = decodeAudioToPcm(
            mediaFile = videoFile,
            targetSampleRateHz = 16_000,
            targetChannels = 1
        )
        if (samples.isEmpty()) {
            return@withContext false to AudioAnalysisSummary(16_000, 0L, emptyList(), emptyList())
        }
        VideoAudioSignalHelpers.writeWavFile(outputWavFile, samples, rate, 1)
        val summary = VideoAudioSignalHelpers.analyzePcm16Mono(samples, rate)
        true to summary
    }

    /**
     * Extracts uniformly spaced keyframes and runs on-device ML Kit Face Detection
     * to provide accurate bounding boxes and safe non-occluding overlay zones.
     */
    suspend fun analyzeScenesWithMlKit(
        videoFile: File,
        sampleCount: Int = 5
    ): List<KeyframeSceneAnalysis> = withContext(Dispatchers.IO) {
        val probe = probeVideoMetadata(videoFile)
        val durationMs = probe.durationMs.coerceAtLeast(1000L)
        val count = sampleCount.coerceIn(1, 10)
        val timestamps = (0 until count).map { idx ->
            if (count == 1) durationMs / 2L
            else ((durationMs * (idx + 0.5)) / count).toLong().coerceIn(0L, durationMs - 50L)
        }

        val retriever = MediaMetadataRetriever()
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f)
            .build()
        val detector = FaceDetection.getClient(options)
        val results = mutableListOf<KeyframeSceneAnalysis>()

        try {
            retriever.setDataSource(videoFile.absolutePath)
            for (tsMs in timestamps) {
                val frame = retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val scaled = scaleBitmapForMlKit(frame, maxSide = 640)
                val faces = runCatching { detectFacesOnBitmap(detector, scaled) }.getOrDefault(emptyList())
                if (scaled !== frame) scaled.recycle()
                frame.recycle()

                val (subY, safeZones) = VideoAudioSignalHelpers.computeSafeZones(faces)
                results += KeyframeSceneAnalysis(
                    timestampMs = tsMs,
                    faces = faces,
                    recommendedSubtitleYFraction = subY,
                    safeZones = safeZones
                )
            }
        } finally {
            runCatching { detector.close() }
            runCatching { retriever.release() }
        }
        results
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
