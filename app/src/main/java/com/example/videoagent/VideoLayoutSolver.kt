package com.example.videoagent

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class LayoutAnchor(
    val xFraction: Float,
    val yFraction: Float,
    val maxWidthFraction: Float = 0.42f
)

data class SymmetricPairAnchors(
    val left: LayoutAnchor,
    val right: LayoutAnchor
)

/**
 * Pure-Kotlin deterministic layout & collision-avoidance solver.
 * Places charts, dual myth-bust/VS cards, and kinetic statements cleanly in empty space around
 * the speaker's face box while strictly honoring 9:16 Reels/Shorts and 16:9 YouTube UI safe zones.
 */
object VideoLayoutSolver {

    fun clampToSafeZone(
        xFraction: Float,
        yFraction: Float,
        aspectRatio: AspectRatioPreset
    ): Pair<Float, Float> {
        return when (aspectRatio) {
            AspectRatioPreset.PORTRAIT_9_16 -> {
                val safeY = yFraction.coerceIn(0.11f, 0.84f)
                val maxX = if (safeY > 0.45f) 0.82f else 0.88f
                xFraction.coerceIn(0.12f, maxX) to safeY
            }
            AspectRatioPreset.LANDSCAPE_16_9 -> {
                xFraction.coerceIn(0.11f, 0.89f) to yFraction.coerceIn(0.11f, 0.86f)
            }
            AspectRatioPreset.SQUARE_1_1,
            AspectRatioPreset.ORIGINAL -> {
                xFraction.coerceIn(0.12f, 0.88f) to yFraction.coerceIn(0.10f, 0.86f)
            }
        }
    }

    /**
     * Computes balanced, mirrored left/right coordinates flanking a speaker's face box.
     * Ideal for `myth_bust_cards`, `vs_battle_card`, and `pro_con_split`.
     */
    fun suggestSymmetricPair(
        faceBox: NormalizedFaceBox?,
        aspectRatio: AspectRatioPreset,
        preferredY: Float? = null
    ): SymmetricPairAnchors {
        val faceCenterX = faceBox?.let { (it.left + it.right) * 0.5f } ?: 0.5f
        val faceCenterY = faceBox?.let { (it.top + it.bottom) * 0.5f } ?: 0.42f
        val faceHalfW = faceBox?.let { (it.right - it.left) * 0.5f } ?: 0.14f

        val isPortrait = aspectRatio == AspectRatioPreset.PORTRAIT_9_16
        val y = when {
            preferredY != null -> preferredY
            isPortrait && faceBox != null && faceBox.top > 0.30f -> (faceBox.top - 0.13f).coerceIn(0.14f, 0.34f)
            isPortrait -> 0.24f
            else -> faceCenterY.coerceIn(0.28f, 0.54f)
        }

        val spread = if (isPortrait) {
            max(0.24f, min(0.27f, faceHalfW + 0.12f))
        } else {
            max(0.26f, min(0.32f, faceHalfW + 0.18f))
        }

        val leftX = (faceCenterX - spread).coerceIn(0.16f, 0.42f)
        val rightX = (faceCenterX + spread).coerceIn(0.58f, if (isPortrait && y > 0.45f) 0.81f else 0.85f)
        val (clx, cly) = clampToSafeZone(leftX, y, aspectRatio)
        val (crx, cry) = clampToSafeZone(rightX, y, aspectRatio)
        val maxW = if (isPortrait) 0.38f else 0.28f
        return SymmetricPairAnchors(
            left = LayoutAnchor(clx, cly, maxW),
            right = LayoutAnchor(crx, cry, maxW)
        )
    }

    /**
     * Picks the widest unobstructed space to the left or right of the speaker for an animated chart.
     */
    fun suggestSideChartAnchor(
        faceBox: NormalizedFaceBox?,
        aspectRatio: AspectRatioPreset,
        preferredSide: String = "AUTO"
    ): LayoutAnchor {
        val isPortrait = aspectRatio == AspectRatioPreset.PORTRAIT_9_16
        if (isPortrait) {
            val y = if (faceBox != null && faceBox.top > 0.36f) {
                (faceBox.top - 0.17f).coerceIn(0.17f, 0.32f)
            } else 0.22f
            val (sx, sy) = clampToSafeZone(0.50f, y, aspectRatio)
            return LayoutAnchor(sx, sy, maxWidthFraction = 0.78f)
        }

        val faceLeft = faceBox?.left ?: 0.36f
        val faceRight = faceBox?.right ?: 0.64f
        val leftSpace = faceLeft
        val rightSpace = 1f - faceRight
        val useRight = when (preferredSide.uppercase()) {
            "LEFT" -> false
            "RIGHT" -> true
            else -> rightSpace >= leftSpace
        }
        val rawX = if (useRight) {
            (faceRight + rightSpace * 0.52f).coerceIn(0.62f, 0.80f)
        } else {
            (leftSpace * 0.48f).coerceIn(0.20f, 0.38f)
        }
        val rawY = faceBox?.let { ((it.top + it.bottom) * 0.5f).coerceIn(0.28f, 0.54f) } ?: 0.38f
        val (sx, sy) = clampToSafeZone(rawX, rawY, aspectRatio)
        val availW = (if (useRight) rightSpace else leftSpace).coerceIn(0.24f, 0.44f)
        return LayoutAnchor(sx, sy, maxWidthFraction = (availW * 0.90f).coerceIn(0.26f, 0.42f))
    }

    /**
     * Nudges candidate overlay Y position if it collides with already-scheduled callouts/charts in the same time window.
     */
    fun resolveNonOverlappingY(
        candidateX: Float,
        candidateY: Float,
        startMs: Long,
        endMs: Long,
        existingCallouts: List<TextCalloutItem>,
        existingCharts: List<AnimatedChartItem>,
        aspectRatio: AspectRatioPreset
    ): Float {
        var y = candidateY
        val candidates = listOf(0f, -0.14f, 0.14f, -0.24f, 0.24f)
        for (delta in candidates) {
            val testY = clampToSafeZone(candidateX, candidateY + delta, aspectRatio).second
            val hitsCallout = existingCallouts.any { c ->
                timeOverlaps(startMs, endMs, c.startMs, c.endMs) &&
                    abs(c.xFraction - candidateX) < 0.26f &&
                    abs(c.yFraction - testY) < 0.13f
            }
            val hitsChart = existingCharts.any { ch ->
                timeOverlaps(startMs, endMs, ch.startMs, ch.endMs) &&
                    abs(ch.xFraction - candidateX) < (ch.widthFraction * 0.6f + 0.10f) &&
                    abs(ch.yFraction - testY) < (ch.heightFraction * 0.6f + 0.08f)
            }
            if (!hitsCallout && !hitsChart) {
                y = testY
                break
            }
        }
        return y
    }

    private fun timeOverlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        aStart < bEnd - 120L && bStart < aEnd - 120L
}
