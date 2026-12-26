package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * On-device rotoscoping engine backed by ML Kit Selfie Segmentation.
 * Only activates during windows where a BEHIND_SUBJECT overlay is visible, extracts the matching
 * source frame via a reusable MediaMetadataRetriever, applies temporal smoothing + feathered alpha
 * edges, and caches downscaled RGBA person cutouts in a bounded LRU map.
 */
class VideoSubjectSegmentationEngine(
    private val sourceVideoFile: File,
    private val targetWidth: Int,
    private val targetHeight: Int,
    private val rotationDegrees: Int = 0
) {
    companion object {
        private const val TAG = "VideoSubjectSeg"
        private const val MAX_CACHE_ENTRIES = 16
        private const val BUCKET_MS = 66L // ~15 fps smooth motion cutout
        private const val MAX_TEMPORAL_GAP_MS = 200L
        private const val MAX_CONSECUTIVE_FAILURES = 5
        private const val MASK_LOW_THRESHOLD = 0.36f
        private const val MASK_HIGH_THRESHOLD = 0.70f
        private const val MIN_COVERAGE = 0.03f
        private const val MAX_COVERAGE = 0.90f
        private const val TEMPORAL_BLEND_CURRENT = 0.70f
    }

    private data class CutoutCacheKey(
        val bucketMs: Long,
        val focalXQuant: Int,
        val focalYQuant: Int
    )

    private var retriever: MediaMetadataRetriever? = null
    private var segmenter: Segmenter? = null
    private var previousMaskW = 0
    private var previousMaskH = 0
    private var previousConf: FloatArray? = null
    private var previousBucketMs: Long = Long.MIN_VALUE
    private var consecutiveFailures = 0
    private var failedGlobally = false
    @Volatile
    var lastWarning: String? = null
        private set

    private val cutoutCache = object : LinkedHashMap<CutoutCacheKey, Bitmap?>(MAX_CACHE_ENTRIES + 4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CutoutCacheKey, Bitmap?>): Boolean {
            if (size > MAX_CACHE_ENTRIES) {
                eldest.value?.takeIf { !it.isRecycled }?.recycle()
                return true
            }
            return false
        }
    }

    /**
     * Returns an RGBA Bitmap containing ONLY the segmented person pixels (background transparent),
     * cropped identically to the export viewport using [focalXFraction]/[focalYFraction],
     * or null when segmentation confidence is unusable or unavailable (triggering safe fallback).
     */
    @Synchronized
    fun getForegroundCutout(
        sourceTimeMs: Long,
        focalXFraction: Float = 0.5f,
        focalYFraction: Float = 0.5f
    ): Bitmap? {
        if (failedGlobally || !sourceVideoFile.exists()) return null
        val bucketKey = (sourceTimeMs.coerceAtLeast(0L) / BUCKET_MS) * BUCKET_MS
        val safeFx = focalXFraction.coerceIn(0f, 1f)
        val safeFy = focalYFraction.coerceIn(0f, 1f)
        val cacheKey = CutoutCacheKey(
            bucketMs = bucketKey,
            focalXQuant = (safeFx * 200f).roundToInt(),
            focalYQuant = (safeFy * 200f).roundToInt()
        )
        if (cutoutCache.containsKey(cacheKey)) {
            return cutoutCache[cacheKey]?.takeIf { !it.isRecycled }
        }

        val frame = extractFrame(bucketKey, safeFx, safeFy) ?: run {
            cutoutCache[cacheKey] = null
            return null
        }

        val result = try {
            val segmented = runSegmentationOnFrame(frame, bucketKey)
            consecutiveFailures = 0
            segmented
        } catch (t: Throwable) {
            val isFatal = t is NoClassDefFoundError || t is UnsatisfiedLinkError || t is SecurityException
            consecutiveFailures++
            lastWarning = "Selfie segmentation failed at ${bucketKey}ms: ${t.message}"
            Log.w(TAG, "$lastWarning (attempt $consecutiveFailures/$MAX_CONSECUTIVE_FAILURES)")
            if (isFatal || consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                failedGlobally = true
            }
            null
        } finally {
            if (!frame.isRecycled) frame.recycle()
        }

        cutoutCache[cacheKey] = result
        return result
    }

    private fun ensureClients(): Segmenter? {
        if (failedGlobally) return null
        if (retriever == null) {
            retriever = runCatching {
                MediaMetadataRetriever().apply { setDataSource(sourceVideoFile.absolutePath) }
            }.getOrElse { err ->
                lastWarning = "Could not open source video for segmentation: ${err.message}"
                failedGlobally = true
                return null
            }
        }
        if (segmenter == null) {
            val opts = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .enableRawSizeMask()
                .build()
            segmenter = Segmentation.getClient(opts)
        }
        return segmenter
    }

    private fun extractFrame(timeMs: Long, focalXFraction: Float, focalYFraction: Float): Bitmap? {
        ensureClients() ?: return null
        val r = retriever ?: return null
        // Scale to max 640px longest side matching target aspect ratio for crisp, aligned ML Kit inference
        val longest = max(targetWidth, targetHeight).coerceAtLeast(1)
        val scale = min(1f, 640f / longest.toFloat())
        val reqW = max(128, (targetWidth * scale).roundToInt())
        val reqH = max(128, (targetHeight * scale).roundToInt())
        val rawDecoded = runCatching {
            r.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, reqW * 2, reqH * 2)
        }.getOrNull() ?: runCatching {
            r.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull() ?: return null

        // Only apply rotationDegrees if MediaMetadataRetriever returned an un-rotated bitmap
        // whose orientation conflicts with the target rotation metadata.
        val raw = maybeRotateIfOrientationMismatch(rawDecoded)

        val crop = VideoAutoReframeSolver.computeCropTransform(
            srcWidth = raw.width,
            srcHeight = raw.height,
            outWidth = reqW,
            outHeight = reqH,
            centerXFraction = focalXFraction,
            centerYFraction = focalYFraction
        )
        val normalized = Bitmap.createBitmap(reqW, reqH, Bitmap.Config.ARGB_8888)
        val c = Canvas(normalized)
        val m = Matrix().apply {
            setScale(crop.canvasScale, crop.canvasScale)
            postTranslate(crop.canvasDx, crop.canvasDy)
        }
        c.drawBitmap(raw, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (!raw.isRecycled) raw.recycle()
        return normalized
    }

    private fun maybeRotateIfOrientationMismatch(src: Bitmap): Bitmap {
        val normRot = ((rotationDegrees % 360) + 360) % 360
        if (normRot == 0) return src
        val r = retriever ?: return src
        val metaW = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return src
        val metaH = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return src
        val expectsSwapped = normRot == 90 || normRot == 270
        if (!expectsSwapped || metaW == metaH) return src
        val rawIsSwapped = (src.width > src.height) != (metaW > metaH)
        if (rawIsSwapped) return src // Retriever already applied rotation metadata
        val rotMatrix = Matrix().apply { postRotate(normRot.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, rotMatrix, true).also {
            if (it !== src && !src.isRecycled) src.recycle()
        }
    }

    private fun runSegmentationOnFrame(frame: Bitmap, bucketKeyMs: Long): Bitmap? {
        val client = ensureClients() ?: return null
        val input = InputImage.fromBitmap(frame, 0)
        val mask = Tasks.await(client.process(input), 1500L, TimeUnit.MILLISECONDS)
        val mw = mask.width
        val mh = mask.height
        val buf = mask.buffer
        buf.rewind()
        val count = mw * mh
        if (count <= 0) return null

        val smoothed = FloatArray(count)
        val prev = previousConf
        val gapMs = if (previousBucketMs == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(bucketKeyMs - previousBucketMs)
        val isAdjacent = gapMs in 1L..MAX_TEMPORAL_GAP_MS
        val canBlend = isAdjacent && prev != null && previousMaskW == mw && previousMaskH == mh && prev.size == count
        var activePixels = 0
        for (i in 0 until count) {
            val rawConf = buf.float.coerceIn(0f, 1f)
            val blended = if (canBlend) {
                TEMPORAL_BLEND_CURRENT * rawConf + (1f - TEMPORAL_BLEND_CURRENT) * prev!![i]
            } else {
                rawConf
            }
            smoothed[i] = blended
            if (blended >= 0.5f) activePixels++
        }
        val coverage = activePixels.toFloat() / count.toFloat()
        if (coverage < MIN_COVERAGE || coverage > MAX_COVERAGE) {
            // Reset temporal history so stale silhouettes cannot bleed across unrelated shots
            previousConf = null
            previousBucketMs = Long.MIN_VALUE
            return null
        }
        previousConf = smoothed
        previousMaskW = mw
        previousMaskH = mh
        previousBucketMs = bucketKeyMs

        // Convert smoothed float confidence into feathered ARGB mask bitmap
        val maskPixels = IntArray(count)
        val ramp = (MASK_HIGH_THRESHOLD - MASK_LOW_THRESHOLD).coerceAtLeast(0.05f)
        for (i in 0 until count) {
            val norm = ((smoothed[i] - MASK_LOW_THRESHOLD) / ramp).coerceIn(0f, 1f)
            // Smoothstep for silky hair/shoulder edge feathering
            val alpha = ((norm * norm * (3f - 2f * norm)) * 255f).roundToInt().coerceIn(0, 255)
            maskPixels[i] = Color.argb(alpha, 255, 255, 255)
        }
        val maskBitmap = Bitmap.createBitmap(maskPixels, mw, mh, Bitmap.Config.ARGB_8888)

        val fw = frame.width
        val fh = frame.height
        val scaledMask = if (mw != fw || mh != fh) {
            Bitmap.createScaledBitmap(maskBitmap, fw, fh, true).also { maskBitmap.recycle() }
        } else {
            maskBitmap
        }

        // Apply alpha mask directly to frame pixels for exact transparent cutout
        val framePx = IntArray(fw * fh)
        val mPx = IntArray(fw * fh)
        frame.getPixels(framePx, 0, fw, 0, 0, fw, fh)
        scaledMask.getPixels(mPx, 0, fw, 0, 0, fw, fh)
        for (i in framePx.indices) {
            val a = (mPx[i] ushr 24) and 0xFF
            if (a == 0) {
                framePx[i] = 0
            } else if (a < 255) {
                val rgb = framePx[i] and 0x00FFFFFF
                framePx[i] = (a shl 24) or rgb
            }
        }
        scaledMask.recycle()
        return Bitmap.createBitmap(framePx, fw, fh, Bitmap.Config.ARGB_8888)
    }

    @Synchronized
    fun release() {
        cutoutCache.values.forEach { it?.takeIf { !it.isRecycled }?.recycle() }
        cutoutCache.clear()
        runCatching { retriever?.release() }
        retriever = null
        runCatching { segmenter?.close() }
        segmenter = null
        previousConf = null
    }
}
