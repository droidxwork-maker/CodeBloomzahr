package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Color
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Curated color harmony themes keeping subtitles, callouts, icons, VFX glints,
 * and the video progress bar visually unified automatically.
 */
enum class VideoColorThemePreset(
    val label: String,
    val accentHex: String,
    val secondaryHex: String,
    val highlightHex: String,
    val suggestedColorPreset: ColorFilterPreset
) {
    NONE("Auto / Custom", "#00E5A3", "#38BDF8", "#FFD43B", ColorFilterPreset.NONE),
    CYBER_NEON("Cyber Neon (Cyan + Magenta)", "#00F5D4", "#FF4D94", "#FFE66D", ColorFilterPreset.COOL_TEAL),
    TECH_BLUE("Tech Review (Electric Blue)", "#38BDF8", "#6366F1", "#FACC15", ColorFilterPreset.COOL_TEAL),
    GAMING_FIRE("Gaming Hype (Flame + Amber)", "#FF5E3A", "#FF9500", "#FFE066", ColorFilterPreset.VIBRANT_POP),
    EDITORIAL_WARM("Editorial Warm (Amber + Cream)", "#F59E0B", "#FB7185", "#FEF08A", ColorFilterPreset.CINEMATIC_WARM),
    LUXURY_GOLD("Luxury Gold (Gold + Onyx)", "#F4C430", "#EAB308", "#FFF3B0", ColorFilterPreset.CINEMATIC_WARM),
    EMERALD_CREATOR("Emerald Creator (Mint + Gold)", "#00E5A3", "#10B981", "#FFD43B", ColorFilterPreset.VIBRANT_POP),
    VIOLET_PULSE("AI Studio (Violet + Cyan)", "#A855F7", "#22D3EE", "#FDE047", ColorFilterPreset.COOL_TEAL),
    MINIMAL_CLEAN("Minimal Clean (White + Ice)", "#F8FAFC", "#94A3B8", "#38BDF8", ColorFilterPreset.NONE);

    companion object {
        fun fromString(raw: String?): VideoColorThemePreset {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: when {
                clean.contains("CYBER") || clean.contains("NEON") -> CYBER_NEON
                clean.contains("TECH") || clean.contains("BLUE") -> TECH_BLUE
                clean.contains("GAME") || clean.contains("FIRE") || clean.contains("ORANGE") -> GAMING_FIRE
                clean.contains("WARM") || clean.contains("EDITORIAL") -> EDITORIAL_WARM
                clean.contains("GOLD") || clean.contains("LUXURY") -> LUXURY_GOLD
                clean.contains("EMERALD") || clean.contains("MINT") || clean.contains("GREEN") -> EMERALD_CREATOR
                clean.contains("VIOLET") || clean.contains("PURPLE") || clean.contains("AI") -> VIOLET_PULSE
                clean.contains("MINIMAL") || clean.contains("CLEAN") || clean.contains("WHITE") -> MINIMAL_CLEAN
                else -> NONE
            }
        }
    }
}

object VideoColorHarmony {

    /**
     * Resolves the effective progress bar hex color so it stays visually harmonious with
     * the subtitle accent / active theme whenever [autoSyncProgressBarColor] is enabled.
     */
    fun resolveProgressBarColor(project: VideoTimelineProject): String {
        val pb = project.progressBar
        if (!pb.autoSyncColor && pb.colorHex.isNotBlank()) return pb.colorHex
        if (project.colorTheme != VideoColorThemePreset.NONE) {
            return project.colorTheme.accentHex
        }
        val firstSubAccent = project.subtitles.firstOrNull { it.accentColorHex.isNotBlank() }?.accentColorHex
        if (!firstSubAccent.isNullOrBlank()) return firstSubAccent
        return pb.colorHex.ifBlank { "#00E5A3" }
    }

    /**
     * Lightweight color distance (0..1) on #RRGGBB strings so quality checks can flag
     * mismatched progress bar vs subtitle accent colors. Pure Kotlin, JVM-testable.
     */
    fun hexColorDistance01(hexA: String, hexB: String): Float {
        val a = parseRgb(hexA) ?: return 0f
        val b = parseRgb(hexB) ?: return 0f
        val dr = (a.first - b.first).toFloat()
        val dg = (a.second - b.second).toFloat()
        val db = (a.third - b.third).toFloat()
        return (sqrt(dr * dr + dg * dg + db * db) / 441.67f).coerceIn(0f, 1f)
    }

    fun parseRgb(hex: String): Triple<Int, Int, Int>? {
        val clean = hex.trim().removePrefix("#")
        val rgbHex = when (clean.length) {
            6 -> clean
            8 -> clean.substring(2)
            else -> return null
        }
        val v = rgbHex.toLongOrNull(16)?.toInt() ?: return null
        return Triple((v shr 16) and 0xFF, (v shr 8) and 0xFF, v and 0xFF)
    }

    /**
     * Suggests the best complementary creator theme given a sampled dominant hex color from the video.
     * Pure Kotlin, JVM-testable.
     */
    fun suggestThemeForDominantHex(dominantHex: String): VideoColorThemePreset {
        val (r, g, b) = parseRgb(dominantHex) ?: return VideoColorThemePreset.EMERALD_CREATOR
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        if (delta < 24) return VideoColorThemePreset.MINIMAL_CLEAN
        val hue = when {
            maxC == r -> 60f * (((g - b).toFloat() / delta) % 6f)
            maxC == g -> 60f * (((b - r).toFloat() / delta) + 2f)
            else -> 60f * (((r - g).toFloat() / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        return when {
            hue in 0f..35f || hue >= 335f -> VideoColorThemePreset.GAMING_FIRE
            hue in 35f..68f -> VideoColorThemePreset.LUXURY_GOLD
            hue in 68f..165f -> VideoColorThemePreset.EMERALD_CREATOR
            hue in 165f..210f -> VideoColorThemePreset.CYBER_NEON
            hue in 210f..260f -> VideoColorThemePreset.TECH_BLUE
            hue in 260f..335f -> VideoColorThemePreset.VIOLET_PULSE
            else -> VideoColorThemePreset.EDITORIAL_WARM
        }
    }

    /**
     * Samples a downscaled bitmap for a vibrant representative foreground/environment color.
     */
    fun extractDominantColorHexFromBitmap(bitmap: Bitmap): String {
        val stepX = max(1, bitmap.width / 20)
        val stepY = max(1, bitmap.height / 20)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        var y = stepY
        while (y < bitmap.height - stepY) {
            var x = stepX
            while (x < bitmap.width - stepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                if (luma in 38f..230f) {
                    val weight = if (max(r, max(g, b)) - min(r, min(g, b)) > 40) 3L else 1L
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    count += weight
                }
                x += stepX
            }
            y += stepY
        }
        if (count == 0L) return "#00E5A3"
        val rAvg = (rSum / count).toInt().coerceIn(0, 255)
        val gAvg = (gSum / count).toInt().coerceIn(0, 255)
        val bAvg = (bSum / count).toInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", rAvg, gAvg, bAvg)
    }
}

data class TimelineQualityIssue(
    val code: String,
    val severity: String, // INFO, WARNING
    val message: String,
    val timestampMs: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject()
        .put("code", code)
        .put("severity", severity)
        .put("message", message)
        .put("timestamp_ms", timestampMs)
}

/**
 * Pure-Kotlin anti-clutter, color-harmony, and Reels/Shorts UI safe-margin auditor.
 */
object VideoTimelineQualityChecks {

    fun auditTimeline(project: VideoTimelineProject): List<TimelineQualityIssue> {
        val issues = mutableListOf<TimelineQualityIssue>()

        // 1. Progress bar vs subtitle color harmony check
        if (project.progressBar.enabled && !project.progressBar.autoSyncColor && project.subtitles.isNotEmpty()) {
            val subAccent = project.subtitles.first().accentColorHex
            val dist = VideoColorHarmony.hexColorDistance01(project.progressBar.colorHex, subAccent)
            if (dist > 0.35f) {
                issues += TimelineQualityIssue(
                    code = "PROGRESS_BAR_COLOR_MISMATCH",
                    severity = "WARNING",
                    message = "Progress bar color (${project.progressBar.colorHex}) clashes with subtitle accent ($subAccent). Enable auto_sync_color=true or match the color."
                )
            }
        }

        // 2. Overlapping callouts at similar Y/X region
        val sortedCallouts = project.textCallouts.sortedBy { it.startMs }
        for (i in 0 until sortedCallouts.size) {
            for (j in i + 1 until sortedCallouts.size) {
                val a = sortedCallouts[i]
                val b = sortedCallouts[j]
                if (b.startMs >= a.endMs - 150L) break
                if (abs(a.xFraction - b.xFraction) < 0.25f && abs(a.yFraction - b.yFraction) < 0.14f) {
                    issues += TimelineQualityIssue(
                        code = "CALLOUT_OVERLAP",
                        severity = "WARNING",
                        message = "Callouts '${a.text.take(18)}' and '${b.text.take(18)}' overlap near (${a.xFraction}, ${a.yFraction}) at ${b.startMs}ms.",
                        timestampMs = b.startMs
                    )
                }
            }
        }

        // 3. Reels/Shorts 9:16 UI safe-zone warning (right-side icon rail & bottom caption area)
        if (project.aspectRatio == AspectRatioPreset.PORTRAIT_9_16) {
            project.textCallouts.forEach { c ->
                if (c.yFraction > 0.87f || (c.xFraction > 0.86f && c.yFraction > 0.45f)) {
                    issues += TimelineQualityIssue(
                        code = "REELS_UI_SAFE_ZONE",
                        severity = "INFO",
                        message = "Callout '${c.text.take(18)}' is close to Reels/Shorts platform UI buttons (keep y <= 0.86 and right edge x <= 0.85).",
                        timestampMs = c.startMs
                    )
                }
            }
        }

        // 4. Heavy VFX clutter density (> 3 VFX inside any 3-second window)
        val sortedVfx = project.vfxOverlays.sortedBy { it.startMs }
        var left = 0
        for (right in sortedVfx.indices) {
            while (left < right && sortedVfx[right].startMs - sortedVfx[left].startMs > 3000L) {
                left++
            }
            if (right - left + 1 >= 4) {
                issues += TimelineQualityIssue(
                    code = "VFX_CLUTTER",
                    severity = "INFO",
                    message = "High VFX density (${right - left + 1} effects within 3s near ${sortedVfx[right].startMs}ms). Space out heavy glints for cleaner pacing.",
                    timestampMs = sortedVfx[right].startMs
                )
                break
            }
        }

        // 5. Chart overlap against callouts in same time window
        project.charts.forEach { ch ->
            project.textCallouts.forEach { c ->
                if (c.startMs < ch.endMs - 150L && ch.startMs < c.endMs - 150L &&
                    abs(c.xFraction - ch.xFraction) < (ch.widthFraction * 0.55f + 0.08f) &&
                    abs(c.yFraction - ch.yFraction) < (ch.heightFraction * 0.55f + 0.08f)
                ) {
                    issues += TimelineQualityIssue(
                        code = "CHART_CALLOUT_OVERLAP",
                        severity = "WARNING",
                        message = "Chart '${ch.title.ifBlank { ch.chartType.name }}' overlaps callout '${c.text.take(18)}' near ${ch.startMs}ms.",
                        timestampMs = max(ch.startMs, c.startMs)
                    )
                }
            }
        }

        // 6. Anti-Static-Quote fatigue check
        val quoteFramesCount = project.textCallouts.count { it.frameStyle == CalloutFrameStyle.QUOTE_FRAME }
        if (quoteFramesCount >= 3 && project.kineticTexts.isEmpty()) {
            issues += TimelineQualityIssue(
                code = "STATIC_QUOTE_OVERUSE",
                severity = "INFO",
                message = "Found $quoteFramesCount static QUOTE_FRAME cards with zero kinetic_texts. Prefer `kinetic_statement` or `solo_word_slam` for dynamic word-by-word motion."
            )
        }

        return issues
    }
}
