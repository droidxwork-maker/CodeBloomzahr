package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A single tracked focal-point sample (normalized 0..1 in source video frame coordinates)
 * used by [VideoAutoReframeSolver] to smoothly pan cropped exports (e.g. 16:9 -> 9:16).
 */
data class ReframeKeyframe(
    val timestampMs: Long,
    val centerXFraction: Float = 0.5f,
    val centerYFraction: Float = 0.5f,
    val confidence: Float = 1.0f,
    val isSceneCut: Boolean = false,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun toJson(): JSONObject = JSONObject()
        .put("timestampMs", timestampMs)
        .put("centerXFraction", centerXFraction.toDouble())
        .put("centerYFraction", centerYFraction.toDouble())
        .put("confidence", confidence.toDouble())
        .put("isSceneCut", isSceneCut)
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): ReframeKeyframe = ReframeKeyframe(
            timestampMs = obj.optLong("timestampMs", obj.optLong("timestamp_ms", 0L)).coerceAtLeast(0L),
            centerXFraction = obj.optDouble(
                "centerXFraction",
                obj.optDouble("center_x_fraction", obj.optDouble("x", 0.5))
            ).toFloat().coerceIn(0f, 1f),
            centerYFraction = obj.optDouble(
                "centerYFraction",
                obj.optDouble("center_y_fraction", obj.optDouble("y", 0.5))
            ).toFloat().coerceIn(0f, 1f),
            confidence = obj.optDouble("confidence", 1.0).toFloat().coerceIn(0f, 1f),
            isSceneCut = obj.optBoolean("isSceneCut", obj.optBoolean("is_scene_cut", false)),
            anchorSpace = TimelineAnchorSpace.fromString(
                obj.optString("anchorSpace", obj.optString("anchor_space", "SOURCE_TIME"))
            )
        )

        fun parseList(arr: JSONArray?): List<ReframeKeyframe> {
            if (arr == null || arr.length() == 0) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(fromJson(it)) }
                }
            }.sortedBy { it.timestampMs }
        }
    }
}

/**
 * Stabilization & tracking tuning for Smart Face-Tracking Auto Reframe.
 */
data class AutoReframeConfig(
    val enabled: Boolean = false,
    val smoothAlpha: Float = 0.28f,
    val deadZoneFraction: Float = 0.035f,
    val headroomYBias: Float = 0.03f,
    val fallbackCenterX: Float = 0.5f,
    val fallbackCenterY: Float = 0.46f
) {
    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("smoothAlpha", smoothAlpha.toDouble())
        .put("deadZoneFraction", deadZoneFraction.toDouble())
        .put("headroomYBias", headroomYBias.toDouble())
        .put("fallbackCenterX", fallbackCenterX.toDouble())
        .put("fallbackCenterY", fallbackCenterY.toDouble())

    companion object {
        fun fromJson(obj: JSONObject?): AutoReframeConfig {
            if (obj == null) return AutoReframeConfig()
            return AutoReframeConfig(
                enabled = obj.optBoolean("enabled", false),
                smoothAlpha = obj.optDouble("smoothAlpha", obj.optDouble("smooth_alpha", 0.28))
                    .toFloat().coerceIn(0.05f, 1.0f),
                deadZoneFraction = obj.optDouble("deadZoneFraction", obj.optDouble("dead_zone_fraction", 0.035))
                    .toFloat().coerceIn(0f, 0.20f),
                headroomYBias = obj.optDouble("headroomYBias", obj.optDouble("headroom_y_bias", 0.03))
                    .toFloat().coerceIn(-0.15f, 0.15f),
                fallbackCenterX = obj.optDouble("fallbackCenterX", 0.5).toFloat().coerceIn(0f, 1f),
                fallbackCenterY = obj.optDouble("fallbackCenterY", 0.46).toFloat().coerceIn(0f, 1f)
            )
        }
    }
}

/**
 * Resolved crop geometry guaranteed never to expose black bars on either Canvas or Media3 GL.
 *
 * - [clampedCenterX] / [clampedCenterY]: Focal point clamped to the valid overflow window.
 * - [canvasScale], [canvasDx], [canvasDy]: Direct Android Canvas matrix parameters (`setScale` + `postTranslate`).
 * - [prePresentationNdcTx], [prePresentationNdcTy]: OpenGL NDC translation applied strictly
 *   BEFORE Media3 `Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP`.
 */
data class ReframeCropTransform(
    val clampedCenterX: Float,
    val clampedCenterY: Float,
    val canvasScale: Float,
    val canvasDx: Float,
    val canvasDy: Float,
    val prePresentationNdcTx: Float,
    val prePresentationNdcTy: Float,
    val maxPanXFraction: Float,
    val maxPanYFraction: Float
)

/**
 * Pure-Kotlin stabilization, dead-zone damping, cut-aware tracking, and zero-black-bar crop solver.
 * Used identically across preview PNGs, dual-frame transition snapshots, and Media3 GPU MP4 export.
 */
object VideoAutoReframeSolver {

    /**
     * Returns true when source and destination aspect ratios differ meaningfully enough to pan.
     */
    fun isCropRequired(srcWidth: Int, srcHeight: Int, outWidth: Int, outHeight: Int): Boolean {
        if (srcWidth <= 0 || srcHeight <= 0 || outWidth <= 0 || outHeight <= 0) return false
        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        val dstAspect = outWidth.toFloat() / outHeight.toFloat()
        return abs(srcAspect - dstAspect) > 0.03f
    }

    /**
     * Converts raw ML Kit scene/face keyframes into cut-aware, smoothed tracking keyframes.
     * Picks the largest detected face (dominant speaker), applies subtle headroom bias for vertical
     * framing, holds gently across brief missing detections, and snaps cleanly across scene cuts.
     */
    fun buildKeyframesFromScenes(
        analyses: List<KeyframeSceneAnalysis>,
        config: AutoReframeConfig = AutoReframeConfig()
    ): List<ReframeKeyframe> {
        if (analyses.isEmpty()) return emptyList()
        val sorted = analyses.sortedBy { it.timestampMs }
        var lastValidX = config.fallbackCenterX
        var lastValidY = config.fallbackCenterY

        val raw = sorted.map { kf ->
            val dominantFace = kf.faces.maxByOrNull { f ->
                max(0f, f.right - f.left) * max(0f, f.bottom - f.top)
            }
            if (dominantFace != null) {
                val fx = ((dominantFace.left + dominantFace.right) * 0.5f).coerceIn(0f, 1f)
                val fy = (((dominantFace.top + dominantFace.bottom) * 0.5f) - config.headroomYBias).coerceIn(0f, 1f)
                lastValidX = fx
                lastValidY = fy
                ReframeKeyframe(
                    timestampMs = kf.timestampMs,
                    centerXFraction = fx,
                    centerYFraction = fy,
                    confidence = 1.0f,
                    isSceneCut = kf.isSceneChange,
                    anchorSpace = TimelineAnchorSpace.SOURCE_TIME
                )
            } else {
                // On a scene cut with no face, recenter cleanly; otherwise ease halfway toward center
                val targetX = if (kf.isSceneChange) config.fallbackCenterX else lastValidX + (config.fallbackCenterX - lastValidX) * 0.45f
                val targetY = if (kf.isSceneChange) config.fallbackCenterY else lastValidY + (config.fallbackCenterY - lastValidY) * 0.45f
                lastValidX = targetX
                lastValidY = targetY
                ReframeKeyframe(
                    timestampMs = kf.timestampMs,
                    centerXFraction = targetX.coerceIn(0f, 1f),
                    centerYFraction = targetY.coerceIn(0f, 1f),
                    confidence = 0.25f,
                    isSceneCut = kf.isSceneChange,
                    anchorSpace = TimelineAnchorSpace.SOURCE_TIME
                )
            }
        }
        return smoothKeyframes(raw, config)
    }

    /**
     * Applies dead-zone jitter suppression + EMA smoothing, snapping instantaneously on scene cuts
     * so the camera never slides awkwardly across shot boundaries.
     */
    fun smoothKeyframes(
        raw: List<ReframeKeyframe>,
        config: AutoReframeConfig = AutoReframeConfig()
    ): List<ReframeKeyframe> {
        if (raw.size <= 1) return raw
        val sorted = raw.sortedBy { it.timestampMs }
        val alpha = config.smoothAlpha.coerceIn(0.05f, 1.0f)
        val deadZone = config.deadZoneFraction.coerceIn(0f, 0.20f)

        val out = ArrayList<ReframeKeyframe>(sorted.size)
        var curX = sorted.first().centerXFraction.coerceIn(0f, 1f)
        var curY = sorted.first().centerYFraction.coerceIn(0f, 1f)
        out += sorted.first().copy(centerXFraction = curX, centerYFraction = curY)

        for (i in 1 until sorted.size) {
            val k = sorted[i]
            val targetX = k.centerXFraction.coerceIn(0f, 1f)
            val targetY = k.centerYFraction.coerceIn(0f, 1f)

            if (k.isSceneCut) {
                curX = targetX
                curY = targetY
            } else {
                val dx = targetX - curX
                val dy = targetY - curY
                if (abs(dx) > deadZone) {
                    // Blend smoothly only once outside the micro-jitter dead zone
                    val effectiveDelta = if (dx > 0f) dx - deadZone * 0.5f else dx + deadZone * 0.5f
                    curX = (curX + effectiveDelta * alpha).coerceIn(0f, 1f)
                }
                if (abs(dy) > deadZone) {
                    val effectiveDelta = if (dy > 0f) dy - deadZone * 0.5f else dy + deadZone * 0.5f
                    curY = (curY + effectiveDelta * alpha).coerceIn(0f, 1f)
                }
            }
            out += k.copy(centerXFraction = curX, centerYFraction = curY)
        }
        return out
    }

    /**
     * Evaluates the stabilized focal center `(x, y)` at [timestampMs] using smoothstep easing
     * between neighboring keyframes, holding cleanly across scene cuts (zero pan smear).
     */
    fun evaluateCenterAt(
        keyframes: List<ReframeKeyframe>,
        config: AutoReframeConfig,
        timestampMs: Long
    ): Pair<Float, Float> {
        if (!config.enabled || keyframes.isEmpty()) {
            return 0.5f to 0.5f
        }
        val sorted = if (keyframes.size > 1) keyframes.sortedBy { it.timestampMs } else keyframes
        if (sorted.size == 1 || timestampMs <= sorted.first().timestampMs) {
            val k = sorted.first()
            return k.centerXFraction.coerceIn(0f, 1f) to k.centerYFraction.coerceIn(0f, 1f)
        }
        if (timestampMs >= sorted.last().timestampMs) {
            val k = sorted.last()
            return k.centerXFraction.coerceIn(0f, 1f) to k.centerYFraction.coerceIn(0f, 1f)
        }
        var a = sorted.first()
        var b = sorted.last()
        for (i in 0 until sorted.lastIndex) {
            if (timestampMs in sorted[i].timestampMs..sorted[i + 1].timestampMs) {
                a = sorted[i]
                b = sorted[i + 1]
                break
            }
        }
        // Hold shot A framing right up until the cut frame, then snap cleanly to shot B
        if (b.isSceneCut) {
            return if (timestampMs < b.timestampMs) {
                a.centerXFraction.coerceIn(0f, 1f) to a.centerYFraction.coerceIn(0f, 1f)
            } else {
                b.centerXFraction.coerceIn(0f, 1f) to b.centerYFraction.coerceIn(0f, 1f)
            }
        }
        val span = (b.timestampMs - a.timestampMs).coerceAtLeast(1L).toFloat()
        val u = ((timestampMs - a.timestampMs).toFloat() / span).coerceIn(0f, 1f)
        // Smoothstep easing for cinematic tripod-like pan acceleration/deceleration
        val eased = u * u * (3f - 2f * u)
        val cx = (a.centerXFraction + (b.centerXFraction - a.centerXFraction) * eased).coerceIn(0f, 1f)
        val cy = (a.centerYFraction + (b.centerYFraction - a.centerYFraction) * eased).coerceIn(0f, 1f)
        return cx to cy
    }

    /**
     * Computes exact, zero-black-bar crop transforms for both Android Canvas and Media3 GL.
     * Input [srcWidth] x [srcHeight] should already reflect rotation (display orientation).
     */
    fun computeCropTransform(
        srcWidth: Int,
        srcHeight: Int,
        outWidth: Int,
        outHeight: Int,
        centerXFraction: Float,
        centerYFraction: Float
    ): ReframeCropTransform {
        val sw = srcWidth.coerceAtLeast(1).toFloat()
        val sh = srcHeight.coerceAtLeast(1).toFloat()
        val ow = outWidth.coerceAtLeast(1).toFloat()
        val oh = outHeight.coerceAtLeast(1).toFloat()

        val scale = max(ow / sw, oh / sh)
        val scaledW = sw * scale
        val scaledH = sh * scale
        val overflowX = max(0f, scaledW - ow)
        val overflowY = max(0f, scaledH - oh)

        val rawDx = ow * 0.5f - centerXFraction.coerceIn(0f, 1f) * scaledW
        val rawDy = oh * 0.5f - centerYFraction.coerceIn(0f, 1f) * scaledH
        val dx = rawDx.coerceIn(min(0f, ow - scaledW), 0f)
        val dy = rawDy.coerceIn(min(0f, oh - scaledH), 0f)

        val clampedCenterX = ((ow * 0.5f - dx) / scaledW).coerceIn(0f, 1f)
        val clampedCenterY = ((oh * 0.5f - dy) / scaledH).coerceIn(0f, 1f)

        // OpenGL NDC translation BEFORE Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP:
        // Only pan along the axis that actually overflows; keep exact 0 on the fitted axis.
        val srcAspect = sw / sh
        val dstAspect = ow / oh
        val ndcTx: Float
        val ndcTy: Float
        if (srcAspect > dstAspect + 0.001f) {
            val halfWinX = (dstAspect / srcAspect) * 0.5f
            val safeCx = clampedCenterX.coerceIn(halfWinX, 1f - halfWinX)
            ndcTx = 1f - 2f * safeCx
            ndcTy = 0f
        } else if (dstAspect > srcAspect + 0.001f) {
            val halfWinY = (srcAspect / dstAspect) * 0.5f
            val safeCy = clampedCenterY.coerceIn(halfWinY, 1f - halfWinY)
            ndcTx = 0f
            ndcTy = 2f * safeCy - 1f
        } else {
            ndcTx = 0f
            ndcTy = 0f
        }

        return ReframeCropTransform(
            clampedCenterX = clampedCenterX,
            clampedCenterY = clampedCenterY,
            canvasScale = scale,
            canvasDx = dx,
            canvasDy = dy,
            prePresentationNdcTx = ndcTx,
            prePresentationNdcTy = ndcTy,
            maxPanXFraction = overflowX / (2f * ow),
            maxPanYFraction = overflowY / (2f * oh)
        )
    }

    /**
     * Resolves display dimensions of a [VideoSourceClip] after honoring 90/270 rotation metadata.
     */
    fun resolveDisplayDimensions(clip: VideoSourceClip): Pair<Int, Int> {
        val swapped = clip.rotationDegrees == 90 || clip.rotationDegrees == 270
        return if (swapped) clip.height to clip.width else clip.width to clip.height
    }
}
