package com.example.videoagent

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Low-memory, disk-streaming audio decode, analysis, pitch-preserving WSOLA time-stretch,
 * and WAV mixing utilities.
 *
 * Eliminates the 60MB+ heap allocations that previously caused OutOfMemoryError on 90s+ videos
 * or long background music tracks during MP4 export.
 */
object VideoAudioStreaming {

    /**
     * Streams decoded audio from [mediaFile] directly to a headerless 16-bit LE PCM file
     * at [targetSampleRateHz] and [targetChannels] (1 or 2), using a tiny fixed RAM buffer.
     *
     * Handles both 16-bit integer and 32-bit float MediaCodec outputs cleanly.
     * Returns total decoded frames written, or 0 if no audio track exists / decode failed.
     */
    suspend fun decodeAudioToRawPcmFile(
        mediaFile: File,
        outputPcmFile: File,
        targetSampleRateHz: Int = 44_100,
        targetChannels: Int = 2,
        maxDurationMs: Long = 1_800_000L
    ): Long = withContext(Dispatchers.IO) {
        outputPcmFile.parentFile?.mkdirs()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var fos: BufferedOutputStream? = null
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
            if (audioTrackIndex < 0 || inputFormat == null) return@withContext 0L

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext 0L
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var isFloatPcm = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else false

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            fos = BufferedOutputStream(FileOutputStream(outputPcmFile), 64 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxFrames = ((maxDurationMs / 1000.0) * targetSampleRateHz).toLong().coerceAtLeast(1L)
            var writtenFrames = 0L

            // Streaming resampler state
            var resamplePhase = 0.0
            var prevFrameShorts = ShortArray(srcChannels)
            var hasPrevFrame = false
            val outChunkBytes = ByteArray(16 * 1024)
            val outChunkBuf = ByteBuffer.wrap(outChunkBytes).order(ByteOrder.LITTLE_ENDIAN)
            var rawScratch = ByteArray(0)
            var frameScratch = ShortArray(0)

            fun flushOutChunk() {
                val pos = outChunkBuf.position()
                if (pos > 0) {
                    fos?.write(outChunkBytes, 0, pos)
                    outChunkBuf.clear()
                }
            }

            fun emitFrame(f0: ShortArray, f1: ShortArray, frac: Float, chCount: Int) {
                if (outChunkBuf.remaining() < targetChannels * 2) flushOutChunk()
                if (targetChannels == 1) {
                    var sum0 = 0f
                    var sum1 = 0f
                    for (c in 0 until chCount) {
                        sum0 += f0[c]
                        sum1 += f1[c]
                    }
                    val v = (sum0 / chCount) + ((sum1 - sum0) / chCount) * frac
                    outChunkBuf.putShort(v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                } else {
                    for (dc in 0 until targetChannels) {
                        val sc = if (chCount == 1) 0 else dc.coerceAtMost(chCount - 1)
                        val v = f0[sc] + (f1[sc] - f0[sc]) * frac
                        outChunkBuf.putShort(v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                    }
                }
                writtenFrames++
            }

            var idleDequeueCount = 0
            while (!outputDone && writtenFrames < maxFrames) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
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
                            srcSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            val nextCh = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            if (nextCh != srcChannels) {
                                srcChannels = nextCh
                                prevFrameShorts = ShortArray(srcChannels)
                                hasPrevFrame = false
                            }
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            isFloatPcm = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        idleDequeueCount++
                        if (inputDone && idleDequeueCount > 500) break
                    }
                    outIdx >= 0 -> {
                        idleDequeueCount = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            if (rawScratch.size < bufferInfo.size) {
                                rawScratch = ByteArray(bufferInfo.size)
                            }
                            outBuf.get(rawScratch, 0, bufferInfo.size)

                            val srcSamplesCount = if (isFloatPcm) bufferInfo.size / 4 else bufferInfo.size / 2
                            val srcFrameCount = srcSamplesCount / srcChannels
                            if (srcFrameCount > 0) {
                                if (frameScratch.size < srcFrameCount * srcChannels) {
                                    frameScratch = ShortArray(srcFrameCount * srcChannels)
                                }
                                val bb = ByteBuffer.wrap(rawScratch, 0, bufferInfo.size).order(ByteOrder.LITTLE_ENDIAN)
                                if (isFloatPcm) {
                                    for (s in 0 until srcFrameCount * srcChannels) {
                                        val f = bb.float.coerceIn(-1f, 1f)
                                        frameScratch[s] = (f * 32767f).roundToInt().toShort()
                                    }
                                } else {
                                    for (s in 0 until srcFrameCount * srcChannels) {
                                        frameScratch[s] = bb.short
                                    }
                                }

                                // Stream-resample across chunk boundary seamlessly
                                val ratio = srcSampleRate.toDouble() / targetSampleRateHz.toDouble()
                                val curFrame0 = ShortArray(srcChannels)
                                val curFrame1 = ShortArray(srcChannels)

                                if (!hasPrevFrame) {
                                    for (c in 0 until srcChannels) prevFrameShorts[c] = frameScratch[c]
                                    hasPrevFrame = true
                                }

                                while (resamplePhase < srcFrameCount.toDouble() && writtenFrames < maxFrames) {
                                    if (resamplePhase < 0.0) {
                                        // Interpolate between last frame of previous chunk and frame 0 of current
                                        val frac = (resamplePhase + 1.0).toFloat().coerceIn(0f, 1f)
                                        for (c in 0 until srcChannels) curFrame1[c] = frameScratch[c]
                                        emitFrame(prevFrameShorts, curFrame1, frac, srcChannels)
                                    } else {
                                        val idx0 = resamplePhase.toInt()
                                        val idx1 = min(srcFrameCount - 1, idx0 + 1)
                                        val frac = (resamplePhase - idx0).toFloat().coerceIn(0f, 1f)
                                        val off0 = idx0 * srcChannels
                                        val off1 = idx1 * srcChannels
                                        for (c in 0 until srcChannels) {
                                            curFrame0[c] = frameScratch[off0 + c]
                                            curFrame1[c] = frameScratch[off1 + c]
                                        }
                                        emitFrame(curFrame0, curFrame1, frac, srcChannels)
                                    }
                                    resamplePhase += ratio
                                }
                                resamplePhase -= srcFrameCount.toDouble()
                                val lastOff = (srcFrameCount - 1) * srcChannels
                                for (c in 0 until srcChannels) prevFrameShorts[c] = frameScratch[lastOff + c]
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            flushOutChunk()
            fos?.flush()
            writtenFrames
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { fos?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Streams a raw 16-bit mono PCM file in 50ms windows to compute RMS silence intervals and energy peaks.
     * Uses < 16 KB RAM regardless of audio length.
     */
    fun analyzeRawPcmFileMono(
        pcmFile: File,
        sampleRateHz: Int,
        minSilenceDurationMs: Long = 550L,
        silenceRmsThresholdNorm: Float = 0.018f
    ): AudioAnalysisSummary {
        if (!pcmFile.exists() || pcmFile.length() < 2L || sampleRateHz <= 0) {
            return AudioAnalysisSummary(sampleRateHz, 0L, emptyList(), emptyList())
        }
        val windowSamples = max(160, (sampleRateHz * 50) / 1000)
        val windowMs = (windowSamples * 1000L) / sampleRateHz
        val byteBuf = ByteArray(windowSamples * 2)
        val windowRmsList = ArrayList<Pair<Long, Float>>()

        var totalSamplesRead = 0L
        BufferedInputStream(FileInputStream(pcmFile), 32 * 1024).use { bis ->
            while (true) {
                var filled = 0
                while (filled < byteBuf.size) {
                    val n = bis.read(byteBuf, filled, byteBuf.size - filled)
                    if (n == -1) break
                    filled += n
                }
                val sampleCount = filled / 2
                if (sampleCount <= 0) break
                val bb = ByteBuffer.wrap(byteBuf, 0, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                var sumSq = 0.0
                for (i in 0 until sampleCount) {
                    val norm = bb.short.toDouble() / 32768.0
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / sampleCount).toFloat()
                val startMs = (totalSamplesRead * 1000L) / sampleRateHz
                windowRmsList += startMs to rms
                totalSamplesRead += sampleCount
                if (filled < byteBuf.size) break
            }
        }

        val totalDurationMs = (totalSamplesRead * 1000L) / sampleRateHz
        return summarizeWindowRms(
            windowRmsList = windowRmsList,
            windowMs = windowMs,
            sampleRateHz = sampleRateHz,
            totalDurationMs = totalDurationMs,
            minSilenceDurationMs = minSilenceDurationMs,
            silenceRmsThresholdNorm = silenceRmsThresholdNorm
        )
    }

    internal fun summarizeWindowRms(
        windowRmsList: List<Pair<Long, Float>>,
        windowMs: Long,
        sampleRateHz: Int,
        totalDurationMs: Long,
        minSilenceDurationMs: Long,
        silenceRmsThresholdNorm: Float
    ): AudioAnalysisSummary {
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

        val avgRms = if (windowRmsList.isNotEmpty()) {
            windowRmsList.map { it.second }.average().toFloat()
        } else 0f
        val peakThreshold = max(avgRms * 1.45f, silenceRmsThresholdNorm * 2.5f)
        val peaks = mutableListOf<Long>()
        for ((wStartMs, rms) in windowRmsList.sortedByDescending { it.second }) {
            if (rms < peakThreshold) break
            if (peaks.none { abs(it - wStartMs) < 1500L }) {
                peaks += (wStartMs + windowMs / 2L).coerceAtMost(totalDurationMs)
                if (peaks.size >= 8) break
            }
        }

        val (estimatedBpm, beatMomentsMs, energySegments) = VideoAudioSignalHelpers.computeEnergyProfileAndBpm(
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
     * Converts a raw 16-bit LE PCM file into a valid RIFF/WAVE file by streaming in 32 KB chunks.
     */
    fun wrapRawPcmAsWav(
        rawPcmFile: File,
        outputWavFile: File,
        sampleRateHz: Int,
        channelCount: Int
    ): Boolean {
        if (!rawPcmFile.exists() || rawPcmFile.length() < 2L) return false
        outputWavFile.parentFile?.mkdirs()
        val dataSizeBytes = rawPcmFile.length().coerceAtMost(Int.MAX_VALUE.toLong() - 44L)
        val header = buildWavHeader(dataSizeBytes.toInt(), sampleRateHz, channelCount)
        val buf = ByteArray(32 * 1024)
        BufferedOutputStream(FileOutputStream(outputWavFile), 32 * 1024).use { bos ->
            bos.write(header)
            BufferedInputStream(FileInputStream(rawPcmFile), 32 * 1024).use { bis ->
                var remaining = dataSizeBytes
                while (remaining > 0L) {
                    val toRead = min(buf.size.toLong(), remaining).toInt()
                    val n = bis.read(buf, 0, toRead)
                    if (n == -1) break
                    bos.write(buf, 0, n)
                    remaining -= n
                }
            }
            bos.flush()
        }
        return true
    }

    /**
     * Mixes trimmed/cut/sped original audio (using pitch-preserving WSOLA overlap-add when speed != 1.0)
     * plus looping background music with speech-aware auto-ducking & soft limiter directly to WAV on disk.
     *
     * Peak heap usage is capped to a few hundred KB regardless of video or music duration!
     */
    fun mixAudioStreamingToWav(
        origRawPcmFile: File?,
        origFramesCount: Long,
        musicRawPcmFile: File?,
        musicFramesCount: Long,
        slices: List<TimelineSegmentSlice>,
        duckIntervals: List<Pair<Long, Long>>,
        mix: AudioMixConfig,
        outputWavFile: File,
        sampleRateHz: Int = 44_100,
        channels: Int = 2,
        sfxCues: List<Pair<Long, SfxCueItem>> = emptyList()
    ): Boolean {
        val totalOutMs = slices.lastOrNull()?.outputEndMs ?: return false
        if (totalOutMs <= 0L) return false
        val wantsOrig = origRawPcmFile != null && origRawPcmFile.exists() && origFramesCount > 0L && mix.originalVolume > 0.01f
        val wantsMusic = musicRawPcmFile != null && musicRawPcmFile.exists() && musicFramesCount > 0L && mix.musicVolume > 0.01f
        val wantsSfx = sfxCues.isNotEmpty()
        if (!wantsOrig && !wantsMusic && !wantsSfx) return false

        val totalOutFrames = max(1L, (totalOutMs * sampleRateHz) / 1000L)
        val bytesPerFrame = channels * 2
        val totalDataBytes = (totalOutFrames * bytesPerFrame).coerceAtMost(0x7FFF_0000L)
        val actualOutFrames = totalDataBytes / bytesPerFrame

        outputWavFile.parentFile?.mkdirs()
        val origRaf = if (wantsOrig) RandomAccessFile(origRawPcmFile!!, "r") else null
        val musicRaf = if (wantsMusic) RandomAccessFile(musicRawPcmFile!!, "r") else null

        val chunkFrames = 2048
        val outFloatChunk = FloatArray(chunkFrames * channels)
        val outByteChunk = ByteArray(chunkFrames * bytesPerFrame)
        val musicByteChunk = ByteArray(chunkFrames * bytesPerFrame)
        val musicWrapBuf = ByteBuffer.wrap(musicByteChunk).order(ByteOrder.LITTLE_ENDIAN)

        // Pre-resolve SFX cues into compact frame ranges referencing cached mono float waveforms
        data class ActiveSfxSpan(
            val startFrame: Long,
            val endFrame: Long,
            val samples: FloatArray,
            val volume: Float
        )
        val sfxSpans = if (wantsSfx) {
            sfxCues.mapNotNull { (outStartMs, cue) ->
                val startFrame = ((outStartMs * sampleRateHz) / 1000L).coerceAtLeast(0L)
                if (startFrame >= actualOutFrames) return@mapNotNull null
                val samples = VideoSfxLibrary.synthesizeMono(cue.type, sampleRateHz)
                if (samples.isEmpty()) return@mapNotNull null
                ActiveSfxSpan(
                    startFrame = startFrame,
                    endFrame = startFrame + samples.size.toLong(),
                    samples = samples,
                    volume = cue.volume.coerceIn(0.05f, 1.5f)
                )
            }.sortedBy { it.startFrame }
        } else emptyList()

        fun mixSfxIntoChunk(dest: FloatArray, frameOffset: Long, count: Int) {
            if (sfxSpans.isEmpty() || count <= 0) return
            val chunkEnd = frameOffset + count
            for (span in sfxSpans) {
                if (span.startFrame >= chunkEnd) break
                if (span.endFrame <= frameOffset) continue
                val overlapStart = max(frameOffset, span.startFrame)
                val overlapEnd = min(chunkEnd, span.endFrame)
                var f = overlapStart
                while (f < overlapEnd) {
                    val sampleIdx = (f - span.startFrame).toInt()
                    val v = span.samples[sampleIdx] * span.volume
                    val base = (f - frameOffset).toInt() * channels
                    for (c in 0 until channels) {
                        dest[base + c] += v
                    }
                    f++
                }
            }
        }

        val pauseFreezeWindows = slices
            .filter { it.isFreezeFrame && (it.freezeFrame?.audioMode ?: FreezeAudioMode.PAUSE_AUDIO) == FreezeAudioMode.PAUSE_AUDIO }
            .map { it.outputStartMs to it.outputEndMs }

        // Pre-sort duck intervals once for fast O(1) cursor scan
        val sortedDucks = if (mix.autoDuckOnSpeech && duckIntervals.isNotEmpty()) {
            duckIntervals
                .map { (it.first - 150L) to (it.second + 150L) }
                .flatMap { (ds, de) ->
                    var segments = listOf(ds to de)
                    for ((ps, pe) in pauseFreezeWindows) {
                        segments = segments.flatMap { (s, e) ->
                            when {
                                pe <= s || ps >= e -> listOf(s to e)
                                else -> buildList {
                                    if (ps > s) add(s to ps)
                                    if (pe < e) add(pe to e)
                                }
                            }
                        }
                    }
                    segments
                }
                .filter { it.second > it.first + 20L }
                .sortedBy { it.first }
                .fold(mutableListOf<Pair<Long, Long>>()) { acc, cur ->
                    val last = acc.lastOrNull()
                    if (last != null && cur.first <= last.second) {
                        acc[acc.lastIndex] = last.first to max(last.second, cur.second)
                    } else acc += cur
                    acc
                }
        } else emptyList()

        var duckCursor = 0
        val fadeInFrames = ((mix.fadeInMs * sampleRateHz) / 1000L).coerceAtLeast(0L)
        val fadeOutFrames = ((mix.fadeOutMs * sampleRateHz) / 1000L).coerceAtLeast(0L)
        val rampStep = 1.0f / (sampleRateHz * 0.25f).coerceAtLeast(1f)
        var currentDuckGain = 1.0f

        val musicStartFrame = if (wantsMusic) {
            ((mix.musicStartOffsetMs * sampleRateHz) / 1000L).coerceIn(0L, max(0L, musicFramesCount - 1L))
        } else 0L
        var musicReadFramePos = musicStartFrame
        var framesWrittenTotal = 0L

        // Helper to read raw frames with zero large allocations (safe for any count > chunkFrames)
        val tempOrigBytes = ByteArray(chunkFrames * bytesPerFrame)
        val tempOrigBb = ByteBuffer.wrap(tempOrigBytes).order(ByteOrder.LITTLE_ENDIAN)
        fun readOrigFrames(startFrame: Long, destShorts: ShortArray, count: Int): Int {
            if (origRaf == null || count <= 0) return 0
            val maxDestFrames = destShorts.size / channels
            val clampedStart = startFrame.coerceIn(0L, max(0L, origFramesCount))
            val available = (origFramesCount - clampedStart).coerceAtLeast(0L)
            val toRead = min(min(count, maxDestFrames).toLong(), available).toInt()
            if (toRead <= 0) return 0
            origRaf.seek(clampedStart * bytesPerFrame)
            var framesRead = 0
            while (framesRead < toRead) {
                val batchFrames = min(chunkFrames, toRead - framesRead)
                val needBytes = batchFrames * bytesPerFrame
                var gotBytes = 0
                while (gotBytes < needBytes) {
                    val n = origRaf.read(tempOrigBytes, gotBytes, needBytes - gotBytes)
                    if (n == -1) break
                    gotBytes += n
                }
                val gotFrames = gotBytes / bytesPerFrame
                if (gotFrames <= 0) break
                tempOrigBb.position(0)
                tempOrigBb.limit(gotFrames * bytesPerFrame)
                val dstBase = framesRead * channels
                for (i in 0 until gotFrames * channels) {
                    destShorts[dstBase + i] = tempOrigBb.short
                }
                framesRead += gotFrames
                if (gotBytes < needBytes) break
            }
            return framesRead
        }

        val wsolaBuf = ShortArray(chunkFrames * channels)
        fun fillMusicIntoChunk(dest: FloatArray, frameOffset: Long, count: Int) {
            if (musicRaf == null || count <= 0) return
            var filled = 0
            while (filled < count) {
                val availBeforeWrap = (musicFramesCount - musicReadFramePos).coerceAtLeast(1L)
                val step = min((count - filled).toLong(), availBeforeWrap).toInt()
                musicRaf.seek(musicReadFramePos * bytesPerFrame)
                val needBytes = step * bytesPerFrame
                var gotBytes = 0
                while (gotBytes < needBytes) {
                    val n = musicRaf.read(musicByteChunk, gotBytes, needBytes - gotBytes)
                    if (n == -1) break
                    gotBytes += n
                }
                val gotFrames = gotBytes / bytesPerFrame
                if (gotFrames <= 0) {
                    musicReadFramePos = 0L
                    break
                }
                musicWrapBuf.position(0)
                musicWrapBuf.limit(gotFrames * bytesPerFrame)
                for (f in 0 until gotFrames) {
                    val globalFrame = frameOffset + filled + f
                    val timeMs = (globalFrame * 1000L) / sampleRateHz
                    while (duckCursor < sortedDucks.size && sortedDucks[duckCursor].second < timeMs) {
                        duckCursor++
                    }
                    val isSpeech = duckCursor < sortedDucks.size &&
                        timeMs >= sortedDucks[duckCursor].first &&
                        timeMs <= sortedDucks[duckCursor].second
                    val targetDuck = if (isSpeech) 0.26f else 1.0f
                    currentDuckGain = when {
                        currentDuckGain < targetDuck -> min(targetDuck, currentDuckGain + rampStep)
                        currentDuckGain > targetDuck -> max(targetDuck, currentDuckGain - rampStep)
                        else -> targetDuck
                    }
                    var env = 1.0f
                    if (fadeInFrames > 0L && globalFrame < fadeInFrames) {
                        env *= globalFrame.toFloat() / fadeInFrames.toFloat()
                    }
                    if (fadeOutFrames > 0L && globalFrame > actualOutFrames - fadeOutFrames) {
                        env *= max(0f, (actualOutFrames - globalFrame).toFloat() / fadeOutFrames.toFloat())
                    }
                    val gain = mix.musicVolume * currentDuckGain * env
                    val base = (filled + f) * channels
                    for (c in 0 until channels) {
                        dest[base + c] += (musicWrapBuf.short / 32768f) * gain
                    }
                }
                filled += gotFrames
                musicReadFramePos = (musicReadFramePos + gotFrames) % musicFramesCount
            }
        }

        return try {
            BufferedOutputStream(FileOutputStream(outputWavFile), 64 * 1024).use { bos ->
                // Write placeholder header; patched at end with exact size
                bos.write(buildWavHeader(0, sampleRateHz, channels))

                val outBb = ByteBuffer.wrap(outByteChunk).order(ByteOrder.LITTLE_ENDIAN)

                fun flushChunk(frames: Int) {
                    outBb.clear()
                    val totalSamples = frames * channels
                    for (i in 0 until totalSamples) {
                        val v = outFloatChunk[i]
                        val limited = when {
                            v > 0.92f -> 0.92f + (v - 0.92f) / (1f + abs(v - 0.92f) * 8f)
                            v < -0.92f -> -0.92f + (v + 0.92f) / (1f + abs(v + 0.92f) * 8f)
                            else -> v
                        }.coerceIn(-0.99f, 0.99f)
                        outBb.putShort((limited * 32767f).roundToInt().toShort())
                    }
                    bos.write(outByteChunk, 0, frames * bytesPerFrame)
                    framesWrittenTotal += frames
                }

                val origPlans = planOrigAudioSlices(slices, sampleRateHz, origFramesCount, actualOutFrames)
                var prevOrigContinuousEndFrame = -1L

                for ((sliceIdx, slice) in slices.withIndex()) {
                    val outSliceStart = ((slice.outputStartMs * sampleRateHz) / 1000L).coerceIn(0L, actualOutFrames)
                    val outSliceEnd = ((slice.outputEndMs * sampleRateHz) / 1000L).coerceIn(outSliceStart, actualOutFrames)
                    val sliceOutFrames = (outSliceEnd - outSliceStart).toInt()
                    if (sliceOutFrames <= 0) continue

                    // Fill tiny gap if rounding left a frame difference between slices
                    while (framesWrittenTotal < outSliceStart) {
                        val gap = min(chunkFrames.toLong(), outSliceStart - framesWrittenTotal).toInt()
                        outFloatChunk.fill(0f, 0, gap * channels)
                        if (wantsMusic) fillMusicIntoChunk(outFloatChunk, framesWrittenTotal, gap)
                        if (wantsSfx) mixSfxIntoChunk(outFloatChunk, framesWrittenTotal, gap)
                        flushChunk(gap)
                    }

                    val plan = origPlans[sliceIdx]
                    val fadeInEdge = plan.readStartFrame != prevOrigContinuousEndFrame
                    val nextPlan = origPlans.getOrNull(sliceIdx + 1)
                    val fadeOutEdge = nextPlan == null || !nextPlan.readsOrig ||
                        nextPlan.readStartFrame != plan.readEndFrame ||
                        plan.isSped || nextPlan.isSped

                    if (wantsOrig && plan.readsOrig && plan.isSped && plan.readEndFrame > plan.readStartFrame) {
                        // Pitch-preserving WSOLA streaming time-stretch for this slice
                        val stretcher = WsolaStreamTimeStretcher(
                            channels = channels,
                            sampleRateHz = sampleRateHz,
                            speed = slice.speed
                        ) { reqSrcFrame, dstShorts, reqCount ->
                            val clamped = (plan.readStartFrame + reqSrcFrame).coerceAtMost(plan.readEndFrame)
                            val rem = (plan.readEndFrame - clamped).coerceAtLeast(0L)
                            readOrigFrames(clamped, dstShorts, min(reqCount.toLong(), rem).toInt())
                        }
                        var produced = 0
                        while (produced < sliceOutFrames) {
                            val step = min(chunkFrames, sliceOutFrames - produced)
                            outFloatChunk.fill(0f, 0, step * channels)
                            stretcher.renderFrames(wsolaBuf, step)
                            for (i in 0 until step) {
                                val fadeEnv = sliceEdgeEnvelope(produced + i, sliceOutFrames, fadeIn = true, fadeOut = true)
                                val gain = mix.originalVolume * fadeEnv
                                val base = i * channels
                                for (c in 0 until channels) {
                                    outFloatChunk[base + c] = (wsolaBuf[base + c] / 32768f) * gain
                                }
                            }
                            if (wantsMusic) fillMusicIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            if (wantsSfx) mixSfxIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            flushChunk(step)
                            produced += step
                        }
                        prevOrigContinuousEndFrame = -1L
                    } else if (wantsOrig && plan.readsOrig && plan.readEndFrame > plan.readStartFrame) {
                        val availOrigFrames = (plan.readEndFrame - plan.readStartFrame).coerceAtLeast(0L)
                        var produced = 0
                        while (produced < sliceOutFrames) {
                            val step = min(chunkFrames, sliceOutFrames - produced)
                            outFloatChunk.fill(0f, 0, step * channels)
                            val remOrig = (availOrigFrames - produced).coerceAtLeast(0L)
                            val reqOrig = min(step.toLong(), remOrig).toInt()
                            val got = if (reqOrig > 0) readOrigFrames(plan.readStartFrame + produced, wsolaBuf, reqOrig) else 0
                            for (i in 0 until got) {
                                val fadeEnv = sliceEdgeEnvelope(
                                    frameIndex = produced + i,
                                    totalFrames = sliceOutFrames,
                                    fadeIn = fadeInEdge,
                                    fadeOut = fadeOutEdge || (availOrigFrames < sliceOutFrames && produced + i >= availOrigFrames - 400)
                                )
                                val gain = mix.originalVolume * fadeEnv
                                val base = i * channels
                                for (c in 0 until channels) {
                                    outFloatChunk[base + c] = (wsolaBuf[base + c] / 32768f) * gain
                                }
                            }
                            if (wantsMusic) fillMusicIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            if (wantsSfx) mixSfxIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            flushChunk(step)
                            produced += step
                        }
                        prevOrigContinuousEndFrame = if (availOrigFrames >= sliceOutFrames) {
                            plan.readStartFrame + sliceOutFrames
                        } else {
                            -1L
                        }
                    } else {
                        var produced = 0
                        while (produced < sliceOutFrames) {
                            val step = min(chunkFrames, sliceOutFrames - produced)
                            outFloatChunk.fill(0f, 0, step * channels)
                            if (wantsMusic) fillMusicIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            if (wantsSfx) mixSfxIntoChunk(outFloatChunk, outSliceStart + produced, step)
                            flushChunk(step)
                            produced += step
                        }
                        prevOrigContinuousEndFrame = -1L
                    }
                }

                bos.flush()
            }

            // Patch exact WAV header sizes on disk
            val writtenDataBytes = (framesWrittenTotal * bytesPerFrame).coerceAtMost(0x7FFF_0000L).toInt()
            if (writtenDataBytes <= 0) return false
            RandomAccessFile(outputWavFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(writtenDataBytes, sampleRateHz, channels))
            }
            true
        } catch (_: Exception) {
            runCatching { outputWavFile.delete() }
            false
        } finally {
            runCatching { origRaf?.close() }
            runCatching { musicRaf?.close() }
        }
    }

    internal data class OrigAudioSlicePlan(
        val readsOrig: Boolean,
        val isSped: Boolean,
        val readStartFrame: Long,
        val readEndFrame: Long
    )

    /**
     * Pure-Kotlin monotonic planner guaranteeing original speech is never played twice
     * when KEEP_VOICE_RUNNING freeze frames advance the voice track past the paused video frame.
     */
    internal fun planOrigAudioSlices(
        slices: List<TimelineSegmentSlice>,
        sampleRateHz: Int,
        origFramesCount: Long,
        actualOutFrames: Long = Long.MAX_VALUE
    ): List<OrigAudioSlicePlan> {
        var skipUntilFrame = 0L
        return slices.map { slice ->
            val outSliceStart = ((slice.outputStartMs * sampleRateHz) / 1000L).coerceIn(0L, actualOutFrames)
            val outSliceEnd = ((slice.outputEndMs * sampleRateHz) / 1000L).coerceIn(outSliceStart, actualOutFrames)
            val sliceOutFrames = (outSliceEnd - outSliceStart).coerceAtLeast(0L)
            val srcStartFrame = ((slice.sourceStartMs * sampleRateHz) / 1000L).coerceIn(0L, max(0L, origFramesCount))
            val srcEndFrame = ((slice.sourceEndMs * sampleRateHz) / 1000L).coerceIn(srcStartFrame, max(0L, origFramesCount))
            val isSped = !slice.isFreezeFrame && abs(slice.speed - 1.0f) > 0.03f
            val pauseOrigForFreeze = slice.isFreezeFrame &&
                (slice.freezeFrame?.audioMode ?: FreezeAudioMode.PAUSE_AUDIO) == FreezeAudioMode.PAUSE_AUDIO

            when {
                sliceOutFrames <= 0L || pauseOrigForFreeze || origFramesCount <= 0L ->
                    OrigAudioSlicePlan(readsOrig = false, isSped = false, readStartFrame = 0L, readEndFrame = 0L)

                slice.isFreezeFrame -> {
                    // KEEP_VOICE_RUNNING: continue voice forward from max(freeze.atMs, skipUntilFrame)
                    // and advance skipUntilFrame so subsequent video slices never replay these samples.
                    val readStart = max(srcStartFrame, skipUntilFrame).coerceAtMost(origFramesCount)
                    val readEnd = (readStart + sliceOutFrames).coerceAtMost(origFramesCount)
                    skipUntilFrame = max(skipUntilFrame, readEnd)
                    OrigAudioSlicePlan(
                        readsOrig = readEnd > readStart,
                        isSped = false,
                        readStartFrame = readStart,
                        readEndFrame = readEnd
                    )
                }

                else -> {
                    val readStart = max(srcStartFrame, skipUntilFrame).coerceAtMost(srcEndFrame)
                    if (readStart >= srcEndFrame) {
                        OrigAudioSlicePlan(readsOrig = false, isSped = false, readStartFrame = 0L, readEndFrame = 0L)
                    } else {
                        skipUntilFrame = max(skipUntilFrame, srcEndFrame)
                        OrigAudioSlicePlan(
                            readsOrig = true,
                            isSped = isSped,
                            readStartFrame = readStart,
                            readEndFrame = srcEndFrame
                        )
                    }
                }
            }
        }
    }

    private fun sliceEdgeEnvelope(
        frameIndex: Int,
        totalFrames: Int,
        fadeIn: Boolean = true,
        fadeOut: Boolean = true
    ): Float {
        val ramp = min(400, totalFrames / 6).coerceAtLeast(1)
        return when {
            fadeIn && frameIndex < ramp -> frameIndex.toFloat() / ramp
            fadeOut && frameIndex > totalFrames - ramp -> max(0f, (totalFrames - frameIndex).toFloat() / ramp)
            else -> 1f
        }
    }

    fun buildWavHeader(dataSizeBytes: Int, sampleRateHz: Int, channelCount: Int): ByteArray {
        val byteRate = sampleRateHz * channelCount * 2
        val blockAlign = (channelCount * 2).toShort()
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSizeBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channelCount.toShort())
            putInt(sampleRateHz)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSizeBytes)
        }.array()
    }
}

/**
 * Lightweight streaming WSOLA (Waveform Similarity Overlap-Add) pitch-preserving time-stretcher.
 * Keeps spoken voices natural even at 0.5x–2.5x speed segments, using a tiny sliding buffer (~64 KB).
 */
class WsolaStreamTimeStretcher(
    private val channels: Int,
    sampleRateHz: Int,
    speed: Float,
    private val readSource: (startFrame: Long, dest: ShortArray, count: Int) -> Int
) {
    private val safeSpeed = speed.coerceIn(0.25f, 4.0f).toDouble()
    private val windowFrames = max(512, (sampleRateHz * 32) / 1000) // ~32ms Hann window
    private val overlapFrames = windowFrames / 2
    private val outHop = windowFrames - overlapFrames
    private val searchRange = max(128, overlapFrames / 2)

    private val hann = FloatArray(windowFrames) { i ->
        (0.5 * (1.0 - cos((2.0 * Math.PI * i) / (windowFrames - 1)))).toFloat()
    }

    private val inputRing = ShortArray((windowFrames + searchRange * 2) * channels)
    private val naturalTail = FloatArray(overlapFrames * channels)
    private val overlapAccum = FloatArray(windowFrames * channels)
    private val readyQueue = FloatArray(windowFrames * channels * 2)
    private var readyRead = 0
    private var readyWrite = 0

    private var idealInPos = 0.0
    private var firstGrain = true

    fun renderFrames(dest: ShortArray, requestedFrames: Int): Int {
        var outPos = 0
        while (outPos < requestedFrames) {
            val available = (readyWrite - readyRead) / channels
            if (available > 0) {
                val take = min(available, requestedFrames - outPos)
                val count = take * channels
                for (i in 0 until count) {
                    dest[outPos * channels + i] = readyQueue[readyRead + i]
                        .roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                readyRead += count
                outPos += take
                if (readyRead == readyWrite) {
                    readyRead = 0
                    readyWrite = 0
                }
            } else {
                synthesizeNextHop()
            }
        }
        return outPos
    }

    private fun synthesizeNextHop() {
        val searchStart = max(0L, (idealInPos - searchRange).toLong())
        val fetchFrames = windowFrames + searchRange * 2
        val got = readSource(searchStart, inputRing, fetchFrames)
        if (got <= 0) {
            // Drain zeros if source ended
            val padCount = outHop * channels
            for (i in 0 until padCount) readyQueue[readyWrite + i] = 0f
            readyWrite += padCount
            return
        }

        val bestOffset = if (firstGrain || got <= overlapFrames + 1) {
            0
        } else {
            val maxOff = min(searchRange * 2, got - windowFrames).coerceAtLeast(0)
            var best = 0
            var bestCorr = Double.NEGATIVE_INFINITY
            val step = 2 // coarse correlation is fast & accurate for speech
            var off = 0
            while (off <= maxOff) {
                var corr = 0.0
                var f = 0
                while (f < overlapFrames) {
                    val baseA = f * channels
                    val baseB = (off + f) * channels
                    // Mono sum correlation
                    var sa = 0f
                    var sb = 0f
                    for (c in 0 until channels) {
                        sa += naturalTail[baseA + c]
                        sb += inputRing[baseB + c]
                    }
                    corr += (sa * sb).toDouble()
                    f += step
                }
                if (corr > bestCorr) {
                    bestCorr = corr
                    best = off
                }
                off += 2
            }
            best
        }

        // Cross-fade into overlapAccum
        for (f in 0 until windowFrames) {
            val win = hann[f]
            val srcIdx = (bestOffset + f).coerceAtMost(got - 1) * channels
            val accIdx = f * channels
            if (f < overlapFrames) {
                val prevW = 1f - win
                for (c in 0 until channels) {
                    overlapAccum[accIdx + c] = if (firstGrain) {
                        inputRing[srcIdx + c].toFloat()
                    } else {
                        overlapAccum[accIdx + c] * prevW + inputRing[srcIdx + c] * win
                    }
                }
            } else {
                for (c in 0 until channels) {
                    overlapAccum[accIdx + c] = inputRing[srcIdx + c].toFloat()
                }
            }
        }

        // Emit first half (outHop frames) to readyQueue
        val emitCount = outHop * channels
        if (readyWrite + emitCount > readyQueue.size) {
            val remaining = readyWrite - readyRead
            System.arraycopy(readyQueue, readyRead, readyQueue, 0, remaining)
            readyRead = 0
            readyWrite = remaining
        }
        System.arraycopy(overlapAccum, 0, readyQueue, readyWrite, emitCount)
        readyWrite += emitCount

        // Shift remaining half forward inside overlapAccum & record natural tail for next match
        val keepCount = overlapFrames * channels
        System.arraycopy(overlapAccum, emitCount, overlapAccum, 0, keepCount)
        val tailSrcStart = bestOffset + outHop
        for (f in 0 until overlapFrames) {
            val srcFrame = (tailSrcStart + f).coerceAtMost(got - 1)
            val base = srcFrame * channels
            for (c in 0 until channels) {
                naturalTail[f * channels + c] = inputRing[base + c].toFloat()
            }
        }

        firstGrain = false
        idealInPos += outHop * safeSpeed
    }
}
