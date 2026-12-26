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
    MINIMAL_CLEAN("Minimal Clean (White + Ice)", "#F8FAFC", "#94A3B8", "#38BDF8", ColorFilterPreset.NONE),
    MEDICAL_CLEAN("Medical Clean (Clinical Teal + Sky)", "#0EA5A4", "#38BDF8", "#CCFBF1", ColorFilterPreset.CLEAN_PODCAST),
    FOOD_WARM("Food Warm (Terracotta + Honey)", "#EA580C", "#F59E0B", "#FEF08A", ColorFilterPreset.CINEMATIC_WARM),
    BEAUTY_PASTEL("Beauty Pastel (Blush + Champagne)", "#F472B6", "#FBCFE8", "#FEF3C7", ColorFilterPreset.MATTE_FADE),
    REAL_ESTATE_SLATE("Real Estate (Slate + Brass)", "#D4AF37", "#475569", "#F8FAFC", ColorFilterPreset.CINEMATIC_WARM),
    TRUE_CRIME_NOIR("True Crime Noir (Crimson + Steel)", "#DC2626", "#64748B", "#FCA5A5", ColorFilterPreset.MOODY_DOC),
    LEGAL_CLASSIC("Legal Classic (Navy + Antique Gold)", "#C5A059", "#1E3A8A", "#FEF3C7", ColorFilterPreset.CLEAN_PODCAST),
    NATURE_ORGANIC("Nature Organic (Sage + Earth)", "#4ADE80", "#84CC16", "#FDE68A", ColorFilterPreset.CINEMATIC_WARM),
    KIDS_PLAYFUL("Kids Playful (Coral + Sunny Cyan)", "#FB7185", "#22D3EE", "#FDE047", ColorFilterPreset.VIBRANT_POP),
    RETRO_VHS("Retro VHS (Magenta + CRT Amber)", "#E879F9", "#FB923C", "#67E8F9", ColorFilterPreset.VINTAGE_FILM),
    STUDY_PAPER("Study Paper (Indigo Ink + Parchment)", "#6366F1", "#F59E0B", "#FEF3C7", ColorFilterPreset.MATTE_FADE);

    companion object {
        fun fromString(raw: String?): VideoColorThemePreset {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: when {
                clean.contains("MEDICAL") || clean.contains("CLINIC") || clean.contains("HEALTH") -> MEDICAL_CLEAN
                clean.contains("FOOD") || clean.contains("COOK") || clean.contains("RECIPE") -> FOOD_WARM
                clean.contains("BEAUTY") || clean.contains("PASTEL") || clean.contains("MAKEUP") -> BEAUTY_PASTEL
                clean.contains("ESTATE") || clean.contains("SLATE") || clean.contains("ARCHITECT") -> REAL_ESTATE_SLATE
                clean.contains("CRIME") || clean.contains("NOIR") || clean.contains("MYSTERY") -> TRUE_CRIME_NOIR
                clean.contains("LEGAL") || clean.contains("LAW") || clean.contains("COURT") -> LEGAL_CLASSIC
                clean.contains("NATURE") || clean.contains("ORGANIC") || clean.contains("FOREST") -> NATURE_ORGANIC
                clean.contains("KID") || clean.contains("PLAYFUL") || clean.contains("TOY") -> KIDS_PLAYFUL
                clean.contains("RETRO") || clean.contains("VHS") || clean.contains("CRT") -> RETRO_VHS
                clean.contains("STUDY") || clean.contains("BOOK") || clean.contains("PAPER") -> STUDY_PAPER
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
     * Perceived luminance in 0..1 using ITU-R BT.709 coefficients (pure Kotlin, JVM-testable).
     */
    fun computeLuminance01(hex: String): Float {
        val (r, g, b) = parseRgb(hex) ?: return 0.5f
        return ((0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f).coerceIn(0f, 1f)
    }

    /**
     * Warns when an overlay accent color has poor luminance contrast against the scene's lighting mood.
     */
    fun estimateLumaContrastWarnings(
        accentHex: String,
        lightingProfile: LightingContrastProfile?
    ): String? {
        if (lightingProfile == null) return null
        val luma = computeLuminance01(accentHex)
        return when {
            lightingProfile.suggestedTextTone == "DARK" && luma > 0.78f ->
                "Bright accent $accentHex may blend into a bright scene (consider a darker accent or scrim)."
            lightingProfile.suggestedTextTone == "LIGHT" && luma < 0.22f ->
                "Dark accent $accentHex may lose legibility against a dark scene (consider a brighter accent or glow)."
            else -> null
        }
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

    fun auditTimeline(
        project: VideoTimelineProject,
        knownFaceBoxes: List<TimedFaceBox> = project.knownFaceBoxes
    ): List<TimelineQualityIssue> {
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

        val slicesForQa = project.buildPlaybackSlices()
        fun resolveOut(startMs: Long, endMs: Long, anchor: TimelineAnchorSpace): ResolvedInterval? =
            project.resolveInterval(startMs, endMs, anchor, slicesForQa) ?: if (slicesForQa.isEmpty()) ResolvedInterval(startMs, endMs) else null

        // 2. Overlapping callouts at similar Y/X region (compared in unified OUTPUT_TIME space)
        val resolvedCallouts = project.textCallouts.mapNotNull { c ->
            resolveOut(c.startMs, c.endMs, c.anchorSpace)?.let { c to it }
        }.sortedBy { it.second.startMs }
        for (i in 0 until resolvedCallouts.size) {
            for (j in i + 1 until resolvedCallouts.size) {
                val (a, aWin) = resolvedCallouts[i]
                val (b, bWin) = resolvedCallouts[j]
                if (bWin.startMs >= aWin.endMs - 150L) break
                if (abs(a.xFraction - b.xFraction) < 0.25f && abs(a.yFraction - b.yFraction) < 0.14f) {
                    issues += TimelineQualityIssue(
                        code = "CALLOUT_OVERLAP",
                        severity = "WARNING",
                        message = "Callouts '${a.text.take(18)}' and '${b.text.take(18)}' overlap near (${a.xFraction}, ${a.yFraction}) at ${bWin.startMs}ms.",
                        timestampMs = bWin.startMs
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

        // 5. Chart overlap against callouts in same output time window
        val resolvedCharts = project.charts.mapNotNull { ch ->
            resolveOut(ch.startMs, ch.endMs, ch.anchorSpace)?.let { ch to it }
        }
        resolvedCharts.forEach { (ch, chWin) ->
            resolvedCallouts.forEach { (c, cWin) ->
                if (cWin.startMs < chWin.endMs - 150L && chWin.startMs < cWin.endMs - 150L &&
                    abs(c.xFraction - ch.xFraction) < (ch.widthFraction * 0.55f + 0.08f) &&
                    abs(c.yFraction - ch.yFraction) < (ch.heightFraction * 0.55f + 0.08f)
                ) {
                    issues += TimelineQualityIssue(
                        code = "CHART_CALLOUT_OVERLAP",
                        severity = "WARNING",
                        message = "Chart '${ch.title.ifBlank { ch.chartType.name }}' overlaps callout '${c.text.take(18)}' near ${max(chWin.startMs, cWin.startMs)}ms.",
                        timestampMs = max(chWin.startMs, cWin.startMs)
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

        // 7. Reading-time comfort check (~2.6 words/sec + 450ms base for RTL/Persian & Latin clarity)
        project.textCallouts.forEach { c ->
            val words = countWords(c.text) + countWords(c.subtitle)
            val durMs = max(0L, c.endMs - c.startMs)
            val minComfortMs = (450L + (words * 385L)).coerceAtLeast(1000L)
            if (words >= 4 && durMs < minComfortMs) {
                issues += TimelineQualityIssue(
                    code = "READ_TIME_TOO_SHORT",
                    severity = "WARNING",
                    message = "Callout '${c.text.take(22)}' has $words words but only ${durMs}ms duration (recommended >= ${minComfortMs}ms for comfortable reading).",
                    timestampMs = c.startMs
                )
            }
        }
        project.kineticTexts.forEach { k ->
            val words = countWords(k.text)
            val durMs = max(0L, k.endMs - k.startMs)
            val minComfortMs = (400L + (words * 340L)).coerceAtLeast(900L)
            if (words >= 4 && durMs < minComfortMs) {
                issues += TimelineQualityIssue(
                    code = "READ_TIME_TOO_SHORT",
                    severity = "WARNING",
                    message = "Kinetic text '${k.text.take(22)}' has $words words but only ${durMs}ms duration (recommended >= ${minComfortMs}ms).",
                    timestampMs = k.startMs
                )
            }
        }

        // 8. Anti-repetition check (3+ identical consecutive transitions, camera moves, or VFX in sequence)
        val sortedTransitions = project.transitions.sortedBy { it.atMs }
        for (i in 0 until sortedTransitions.size - 2) {
            val t0 = sortedTransitions[i]
            val t1 = sortedTransitions[i + 1]
            val t2 = sortedTransitions[i + 2]
            if (t0.type != TransitionType.NONE && t0.type == t1.type && t1.type == t2.type) {
                issues += TimelineQualityIssue(
                    code = "REPETITIVE_EFFECT_OR_MACRO",
                    severity = "INFO",
                    message = "Transition '${t0.type.name}' repeats 3 times consecutively near ${t2.atMs}ms. Vary transitions for pro pacing.",
                    timestampMs = t2.atMs
                )
                break
            }
        }
        val sortedCams = project.cameraMoves.sortedBy { it.startMs }
        for (i in 0 until sortedCams.size - 2) {
            val c0 = sortedCams[i]
            val c1 = sortedCams[i + 1]
            val c2 = sortedCams[i + 2]
            if (c0.type != CameraMoveType.NONE && c0.type == c1.type && c1.type == c2.type && c2.startMs - c0.startMs <= 12_000L) {
                issues += TimelineQualityIssue(
                    code = "REPETITIVE_EFFECT_OR_MACRO",
                    severity = "INFO",
                    message = "Camera move '${c0.type.name}' repeats 3 times within 12s near ${c2.startMs}ms. Mix zoom/drift/static breathing room.",
                    timestampMs = c2.startMs
                )
                break
            }
        }
        val sortedSfx = project.sfxCues.sortedBy { it.startMs }
        for (i in 0 until sortedSfx.size - 2) {
            val s0 = sortedSfx[i]
            val s1 = sortedSfx[i + 1]
            val s2 = sortedSfx[i + 2]
            if (s0.type == s1.type && s1.type == s2.type && s2.startMs - s0.startMs <= 8_000L) {
                issues += TimelineQualityIssue(
                    code = "REPETITIVE_EFFECT_OR_MACRO",
                    severity = "INFO",
                    message = "SFX '${s0.type.name}' repeats 3 times within 8s near ${s2.startMs}ms. Alternate complementary sound cues.",
                    timestampMs = s2.startMs
                )
                break
            }
        }

        // 9. Face overlap protection against tracked/known ML Kit face boxes (unified OUTPUT_TIME space)
        val resolvedFaceBoxes = knownFaceBoxes.mapNotNull { fb ->
            resolveOut(fb.startMs, fb.endMs, TimelineAnchorSpace.SOURCE_TIME)?.let { fb to it }
        }
        if (resolvedFaceBoxes.isNotEmpty()) {
            resolvedCallouts.forEach { (c, cWin) ->
                val hit = resolvedFaceBoxes.firstOrNull { (fb, fbWin) ->
                    cWin.startMs < fbWin.endMs && fbWin.startMs < cWin.endMs &&
                        rectsOverlap(
                            c.xFraction - 0.16f, c.yFraction - 0.06f, c.xFraction + 0.16f, c.yFraction + 0.06f,
                            fb.box.left, fb.box.top, fb.box.right, fb.box.bottom
                        )
                }
                if (hit != null) {
                    issues += TimelineQualityIssue(
                        code = "FACE_OVERLAP",
                        severity = "WARNING",
                        message = "Callout '${c.text.take(18)}' overlaps a detected face near ${cWin.startMs}ms. Shift y_fraction above/below the face.",
                        timestampMs = cWin.startMs
                    )
                }
            }
            resolvedCharts.forEach { (ch, chWin) ->
                val hit = resolvedFaceBoxes.firstOrNull { (fb, fbWin) ->
                    chWin.startMs < fbWin.endMs && fbWin.startMs < chWin.endMs &&
                        rectsOverlap(
                            ch.xFraction - ch.widthFraction * 0.5f, ch.yFraction - ch.heightFraction * 0.5f,
                            ch.xFraction + ch.widthFraction * 0.5f, ch.yFraction + ch.heightFraction * 0.5f,
                            fb.box.left, fb.box.top, fb.box.right, fb.box.bottom
                        )
                }
                if (hit != null) {
                    issues += TimelineQualityIssue(
                        code = "FACE_OVERLAP",
                        severity = "WARNING",
                        message = "Chart '${ch.title.ifBlank { ch.chartType.name }}' overlaps a detected face near ${chWin.startMs}ms.",
                        timestampMs = chWin.startMs
                    )
                }
            }
        }

        // 10. Duplicate PERSON_INTRO lower-third guard
        val seenPeople = mutableSetOf<String>()
        project.textCallouts
            .filter { it.frameStyle == CalloutFrameStyle.PERSON_INTRO }
            .sortedBy { it.startMs }
            .forEach { c ->
                val key = c.text.trim().lowercase().replace(Regex("\\s+"), " ")
                if (key.isNotEmpty() && !seenPeople.add(key)) {
                    issues += TimelineQualityIssue(
                        code = "DUPLICATE_PERSON_INTRO",
                        severity = "WARNING",
                        message = "Duplicate PERSON_INTRO card for '${c.text}' at ${c.startMs}ms. Introduce each person only once.",
                        timestampMs = c.startMs
                    )
                }
            }

        // 11. Contrast check against lighting profile from Vision entity memory
        project.entityMemory.lightingProfile?.let { profile ->
            val accent = project.colorTheme.takeIf { it != VideoColorThemePreset.NONE }?.accentHex
                ?: project.subtitles.firstOrNull()?.accentColorHex
            if (!accent.isNullOrBlank()) {
                VideoColorHarmony.estimateLumaContrastWarnings(accent, profile)?.let { warn ->
                    issues += TimelineQualityIssue(
                        code = "LOW_LIGHTING_CONTRAST",
                        severity = "INFO",
                        message = warn
                    )
                }
            }
        }

        // 12. Freeze-frame without any spotlight/shape/callout indicator
        for (ff in project.freezeFrames) {
            val outWin = slicesForQa.firstOrNull { it.isFreezeFrame && it.freezeFrame?.id == ff.id }
            val hasSpotlight = ff.spotlightRect != null || project.spotlights.any { sp ->
                outWin != null && sp.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME && sp.startMs < outWin.outputEndMs && sp.endMs > outWin.outputStartMs
            }
            val hasShapeOrCallout = (project.shapes.any { s ->
                (s.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME && outWin != null && s.startMs < outWin.outputEndMs && s.endMs > outWin.outputStartMs) ||
                    (s.anchorSpace == TimelineAnchorSpace.SOURCE_TIME && ff.atMs in (s.startMs - 200L)..(s.endMs + 200L))
            }) || (project.textCallouts.any { c ->
                (c.anchorSpace == TimelineAnchorSpace.OUTPUT_TIME && outWin != null && c.startMs < outWin.outputEndMs && c.endMs > outWin.outputStartMs)
            })
            if (!hasSpotlight && !hasShapeOrCallout) {
                issues += TimelineQualityIssue(
                    code = "FREEZE_WITHOUT_CALLOUT",
                    severity = "WARNING",
                    message = "Freeze frame at ${ff.atMs}ms has no spotlight, outline box, arrow, or callout to explain why the video paused.",
                    timestampMs = ff.atMs
                )
            }
            // 13. Pre-tap timing rule: freeze frame should happen BEFORE the actual tap/click
            val tap = ff.tapMs
            if (tap != null && ff.atMs > tap - 80L) {
                issues += TimelineQualityIssue(
                    code = "CALLOUT_TOO_CLOSE_TO_TAP",
                    severity = "WARNING",
                    message = "Freeze frame at ${ff.atMs}ms occurs too close to or after tapMs=${tap}ms. Place it 200-350ms BEFORE the tap.",
                    timestampMs = ff.atMs
                )
            }
        }

        // 14. Behind-subject text readability heuristic (compared in unified OUTPUT_TIME space)
        for (kin in project.kineticTexts) {
            if (kin.depthLayer != OverlayDepthLayer.BEHIND_SUBJECT) continue
            val kinWin = resolveOut(kin.startMs, kin.endMs, kin.anchorSpace) ?: continue
            val overlapsFaceCenter = resolvedFaceBoxes.any { (fb, fbWin) ->
                kinWin.startMs < fbWin.endMs && kinWin.endMs > fbWin.startMs &&
                    kin.yFraction in (fb.box.top + 0.04f)..(fb.box.bottom - 0.04f)
            }
            if (overlapsFaceCenter && kin.fontScale < 1.05f) {
                issues += TimelineQualityIssue(
                    code = "BEHIND_TEXT_LOW_READABILITY",
                    severity = "WARNING",
                    message = "Behind-subject title '${kin.text.take(28)}' overlaps the speaker's face height with small fontScale (${kin.fontScale}). Raise yFraction slightly or increase fontScale >= 1.15.",
                    timestampMs = kinWin.startMs
                )
            }
        }

        // 15. Paper collage anti-overuse (measured against actual edited output duration)
        val paperCards = project.kineticTexts.count {
            it.mode == KineticTextMode.TORN_PAPER_CUTOUT || it.mode == KineticTextMode.STOP_MOTION_BOIL
        } + project.textCallouts.count { it.frameStyle == CalloutFrameStyle.TORN_PAPER_NOTE }
        val outputDurMs = slicesForQa.lastOrNull()?.outputEndMs ?: (project.sourceClip?.durationMs ?: 0L)
        val durationSec = max(1L, outputDurMs / 1000L)
        if (paperCards >= 5 && durationSec <= 45L) {
            issues += TimelineQualityIssue(
                code = "PAPER_STYLE_OVERUSE",
                severity = "INFO",
                message = "High torn-paper collage density ($paperCards cards in ${durationSec}s). Reserve paper cutouts for top punchlines so contrast stays impactful."
            )
        }

        // 16. Quality Engine v2: Theme-Mood Conflict Guard (keeps serious niches clean & respectful)
        val seriousThemes = setOf(
            VideoColorThemePreset.MEDICAL_CLEAN,
            VideoColorThemePreset.LEGAL_CLASSIC,
            VideoColorThemePreset.TRUE_CRIME_NOIR
        )
        if (project.colorTheme in seriousThemes) {
            val playfulSfx = setOf(SfxType.RECORD_SCRATCH, SfxType.WRONG_BUZZER, SfxType.LEVEL_UP_FANFARE)
            project.sfxCues.firstOrNull { it.type in playfulSfx }?.let { bad ->
                issues += TimelineQualityIssue(
                    code = "MOOD_STYLE_CONFLICT",
                    severity = "WARNING",
                    message = "Playful SFX '${bad.type.name}' conflicts with serious theme '${project.colorTheme.name}'. Swap to SWIPE_SOFT, STAMP_THUMP, or LOW_TENSION_DRONE.",
                    timestampMs = bad.startMs
                )
            }
            project.vfxOverlays.firstOrNull { it.effectType == VfxEffectType.CONFETTI_BURST || it.effectType == VfxEffectType.HALFTONE_COMIC }?.let { badVfx ->
                issues += TimelineQualityIssue(
                    code = "MOOD_STYLE_CONFLICT",
                    severity = "WARNING",
                    message = "Playful VFX '${badVfx.effectType.name}' conflicts with serious theme '${project.colorTheme.name}'.",
                    timestampMs = badVfx.startMs
                )
            }
        }

        // 17. Quality Engine v2: Calm/Authority Overlay Density Budget
        val totalPrimaryOverlays = project.textCallouts.size + project.charts.size + project.kineticTexts.size + project.shapes.size
        val densityPer10s = if (outputDurMs > 0L) (totalPrimaryOverlays * 10_000.0 / outputDurMs.toDouble()) else 0.0
        val densityCap = when (project.colorTheme) {
            VideoColorThemePreset.MEDICAL_CLEAN,
            VideoColorThemePreset.LEGAL_CLASSIC,
            VideoColorThemePreset.NATURE_ORGANIC,
            VideoColorThemePreset.STUDY_PAPER -> 3.2
            else -> 6.5
        }
        if (outputDurMs >= 10_000L && densityPer10s > densityCap) {
            issues += TimelineQualityIssue(
                code = "OVERLAY_DENSITY_HIGH",
                severity = "INFO",
                message = "Overlay density is ${String.format(Locale.US, "%.1f", densityPer10s)}/10s (recommended <= ${String.format(Locale.US, "%.1f", densityCap)}/10s for ${project.colorTheme.name}). Trim secondary cards for visual breathing room."
            )
        }

        // 18. Quality Engine v2: Bilingual Separator Check
        project.kineticTexts.firstOrNull {
            it.mode == KineticTextMode.DUAL_LANG_STACK && !it.text.contains('|')
        }?.let { kin ->
            issues += TimelineQualityIssue(
                code = "BILINGUAL_FORMAT_HINT",
                severity = "INFO",
                message = "DUAL_LANG_STACK kinetic text '${kin.text.take(24)}' is missing '|' separator between primary and translated lines.",
                timestampMs = kin.startMs
            )
        }

        return issues
    }

    private fun countWords(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    private fun rectsOverlap(
        aL: Float, aT: Float, aR: Float, aB: Float,
        bL: Float, bT: Float, bR: Float, bB: Float
    ): Boolean = aL < bR && bL < aR && aT < bB && bT < aB
}
