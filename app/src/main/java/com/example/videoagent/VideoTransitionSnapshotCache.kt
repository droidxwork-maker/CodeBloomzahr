package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class TransitionFramePair(
    val outgoingFrame: Bitmap?,
    val incomingFrame: Bitmap?,
    val backdropFrame: Bitmap?
) {
    fun recycle() {
        outgoingFrame?.let { if (!it.isRecycled) it.recycle() }
        incomingFrame?.let { if (!it.isRecycled) it.recycle() }
        backdropFrame?.let { if (!it.isRecycled) it.recycle() }
    }
}

/**
 * Memory-bounded snapshot cache for dual-frame scene transitions (e.g., rotating circular carousel,
 * 3D card flip, cube rotate, filmstrip, polaroid swipe, glass split curtain).
 * Uses a single MediaMetadataRetriever session, center-crops to the exact export aspect ratio,
 * caps RAM footprint per snapshot, and recycles every bitmap deterministically on release().
 */
class VideoTransitionSnapshotCache {

    private val pairs = HashMap<String, TransitionFramePair>()

    @Synchronized
    fun getPair(transitionId: String): TransitionFramePair? =
        pairs[transitionId]?.takeIf {
            (it.outgoingFrame != null && !it.outgoingFrame.isRecycled) ||
                (it.incomingFrame != null && !it.incomingFrame.isRecycled)
        }

    @Synchronized
    fun preload(
        project: VideoTimelineProject,
        sourceFile: File,
        slices: List<TimelineSegmentSlice>,
        transitions: List<Pair<TransitionCueItem, Long>>,
        outputWidth: Int,
        outputHeight: Int
    ) {
        val dualTransitions = transitions.filter { it.first.type.isDualFrame }
        if (dualTransitions.isEmpty() || !sourceFile.exists() || slices.isEmpty()) return

        // Cap snapshot resolution to keep RAM low & CPU Canvas rendering silky fast even on 10+ transitions
        val aspect = outputWidth.toFloat() / outputHeight.coerceAtLeast(1).toFloat()
        val (snapW, snapH) = if (aspect >= 1f) {
            val w = min(outputWidth, 640).coerceAtLeast(160)
            w to (w / aspect).toInt().coerceAtLeast(90)
        } else {
            val h = min(outputHeight, 640).coerceAtLeast(160)
            (h * aspect).toInt().coerceAtLeast(90) to h
        }

        val totalOut = slices.last().outputEndMs
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(sourceFile.absolutePath)
            for ((cue, resolvedAtMs) in dualTransitions) {
                if (pairs.containsKey(cue.id)) continue
                val half = max(120L, cue.durationMs.toLong() / 2L)
                // Grab slightly outside the midpoint so outgoing clearly represents Scene A and incoming represents Scene B
                val outMs = (resolvedAtMs - max(60L, (half * 0.55f).toLong())).coerceIn(0L, max(0L, totalOut - 1L))
                val inMs = (resolvedAtMs + max(60L, (half * 0.55f).toLong())).coerceIn(0L, max(0L, totalOut - 1L))

                val outSrcMs = project.mapOutputMsToSourceMs(outMs, slices) ?: continue
                val inSrcMs = project.mapOutputMsToSourceMs(inMs, slices) ?: continue

                val outRaw = decodeFrameSafe(retriever, outSrcMs)
                val inRaw = if (kotlin.math.abs(inSrcMs - outSrcMs) < 35L) null else decodeFrameSafe(retriever, inSrcMs)

                val outFocal = VideoAutoReframeSolver.evaluateCenterAt(
                    keyframes = project.reframeKeyframes,
                    config = project.autoReframe,
                    timestampMs = outSrcMs
                )
                val inFocal = VideoAutoReframeSolver.evaluateCenterAt(
                    keyframes = project.reframeKeyframes,
                    config = project.autoReframe,
                    timestampMs = inSrcMs
                )

                val outCropped = outRaw?.let { cropToTarget(it, snapW, snapH, outFocal.first, outFocal.second) }
                if (outRaw != null && outRaw !== outCropped && !outRaw.isRecycled) outRaw.recycle()

                val inCropped = when {
                    inRaw != null -> {
                        val c = cropToTarget(inRaw, snapW, snapH, inFocal.first, inFocal.second)
                        if (inRaw !== c && !inRaw.isRecycled) inRaw.recycle()
                        c
                    }
                    outCropped != null && !outCropped.isRecycled -> outCropped.copy(Bitmap.Config.ARGB_8888, false)
                    else -> null
                }

                val backdrop = if (cue.backdropStyle == TransitionBackdropStyle.DARK_BLUR && outCropped != null && !outCropped.isRecycled) {
                    buildSoftBackdrop(outCropped, max(40, snapW / 12), max(40, snapH / 12))
                } else null

                if (outCropped != null || inCropped != null) {
                    pairs[cue.id] = TransitionFramePair(outCropped, inCropped, backdrop)
                }
            }
        } catch (_: Throwable) {
            // Gracefully leave missing pairs empty; renderer falls back to clean overlay wipe
        } finally {
            runCatching { retriever.release() }
        }
    }

    @Synchronized
    fun release() {
        pairs.values.forEach { it.recycle() }
        pairs.clear()
    }

    private fun decodeFrameSafe(retriever: MediaMetadataRetriever, sourceMs: Long): Bitmap? {
        return runCatching {
            retriever.getFrameAtTime(sourceMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(sourceMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull()?.let { bmp ->
            if (bmp.config != Bitmap.Config.ARGB_8888) {
                bmp.copy(Bitmap.Config.ARGB_8888, false).also { if (!bmp.isRecycled) bmp.recycle() }
            } else bmp
        }
    }

    private fun cropToTarget(
        src: Bitmap,
        targetW: Int,
        targetH: Int,
        centerXFraction: Float = 0.5f,
        centerYFraction: Float = 0.5f
    ): Bitmap {
        if (src.width == targetW && src.height == targetH) return src
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val crop = VideoAutoReframeSolver.computeCropTransform(
            srcWidth = src.width,
            srcHeight = src.height,
            outWidth = targetW,
            outHeight = targetH,
            centerXFraction = centerXFraction,
            centerYFraction = centerYFraction
        )
        val matrix = Matrix().apply {
            setScale(crop.canvasScale, crop.canvasScale)
            postTranslate(crop.canvasDx, crop.canvasDy)
        }
        canvas.drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Generates a silky, zero-RenderScript blurred & dimmed studio backdrop from a video frame
     * by downscaling to a tiny buffer and upscaling back with bilinear filtering.
     */
    private fun buildSoftBackdrop(src: Bitmap, tinyW: Int, tinyH: Int): Bitmap {
        val tiny = Bitmap.createScaledBitmap(src, tinyW.coerceAtLeast(16), tinyH.coerceAtLeast(16), true)
        val darkened = Bitmap.createBitmap(tiny.width, tiny.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(darkened)
        canvas.drawBitmap(tiny, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawColor(Color.argb(170, 8, 12, 22))
        if (tiny !== darkened && !tiny.isRecycled) tiny.recycle()
        return darkened
    }
}
