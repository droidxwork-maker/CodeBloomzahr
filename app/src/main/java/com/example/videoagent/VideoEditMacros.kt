package com.example.videoagent

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

data class MacroApplicationResult(
    val macroId: String,
    val callouts: List<TextCalloutItem> = emptyList(),
    val icons: List<IconOverlayItem> = emptyList(),
    val counters: List<AnimatedCounterItem> = emptyList(),
    val charts: List<AnimatedChartItem> = emptyList(),
    val shapes: List<DrawOnShapeItem> = emptyList(),
    val kineticTexts: List<KineticTextItem> = emptyList(),
    val vfx: List<VfxOverlayItem> = emptyList(),
    val sfx: List<SfxCueItem> = emptyList(),
    val cameraMoves: List<CameraMoveItem> = emptyList(),
    val transitions: List<TransitionCueItem> = emptyList(),
    val omitSubtitleRanges: List<Pair<Long, Long>> = emptyList(),
    val freezeFrames: List<FreezeFrameSegment> = emptyList(),
    val spotlights: List<SpotlightOverlayItem> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList()
)

/**
 * High-level studio edit macros expanding a single AI director instruction into cohesive,
 * synchronized multi-layer graphics (callouts, charts, shapes, kinetic typography, VFX, SFX, camera moves, transitions, counters).
 * Pure Kotlin for deterministic JVM unit testing.
 */
object VideoEditMacros {

    val AVAILABLE_MACRO_IDS = listOf(
        "hook_slam",
        "vs_battle_card",
        "star_rating_meter",
        "chapter_title_card",
        "number_counter_pop",
        "shock_emphasis",
        "pip_spotlight"
    ) + VideoEditMacrosExtended.EXTENDED_MACRO_IDS + VideoEditMacrosPro.PRO_MACRO_IDS + VideoEditMacrosCore15.CORE15_MACRO_IDS + VideoEditMacrosStudio.STUDIO_MACRO_IDS + VideoEditMacrosMedia.MEDIA_MACRO_IDS

    fun describeMacros(): List<Pair<String, String>> = listOf(
        "hook_slam" to "Bold top headline + punch-in zoom + glow flash + soft boom + optional subtitle suppression. Args: {macro, start_ms, end_ms, title, subtitle?, accent_hex?, omit_subtitles?}",
        "vs_battle_card" to "Split left/right comparison cards with VS badge + speed flash + whoosh/ding SFX. Args: {macro, start_ms, end_ms, left_label, right_label, left_icon?, right_icon?, y_fraction?, accent_hex?, secondary_hex?}",
        "star_rating_meter" to "Animated score/rating card with glowing border + sparkle + success chord. Args: {macro, start_ms, end_ms, score(0..10), max_score?(10), title?, x_fraction?, y_fraction?, accent_hex?}",
        "chapter_title_card" to "Clean topic shift transition + numbered ribbon chapter card + whoosh SFX. Args: {macro, start_ms, end_ms, chapter_number?, title, subtitle?, transition_type?, accent_hex?}",
        "number_counter_pop" to "Animated counting metric pill + focus ring + ding/cash chime SFX. Args: {macro, start_ms, end_ms, target_value, start_value?(0), prefix?, suffix?, label?, decimals?, x_fraction?, y_fraction?, accent_hex?}",
        "shock_emphasis" to "Micro camera shake + radial speed lines + dramatic thud + optional caption badge. Args: {macro, start_ms, end_ms, title?, accent_hex?}",
        "pip_spotlight" to "Glowing focus ring + pointer callout aimed at an embedded screen/gameplay/product region. Args: {macro, start_ms, end_ms, title, x_fraction, y_fraction, pointer_direction?(UP/DOWN/LEFT/RIGHT), accent_hex?}"
    ) + VideoEditMacrosExtended.describeExtendedMacros() + VideoEditMacrosPro.describeProMacros() + VideoEditMacrosCore15.describeCore15Macros() + VideoEditMacrosStudio.describeStudioMacros() + VideoEditMacrosMedia.describeMediaMacros()

    fun applyMacro(
        macroObj: JSONObject,
        defaultAccent: String = "#00E5A3",
        defaultHighlight: String = "#FFD43B",
        defaultSecondary: String = "#38BDF8"
    ): MacroApplicationResult? {
        val macroId = macroObj.optString("macro", macroObj.optString("type", "")).trim().lowercase()
        if (macroId.isEmpty()) return null
        val startMs = macroObj.optLong("start_ms", 0L).coerceAtLeast(0L)
        val endMs = max(startMs + 600L, macroObj.optLong("end_ms", startMs + 2400L))
        val accent = macroObj.optString("accent_hex", defaultAccent).ifBlank { defaultAccent }
        val secondary = macroObj.optString("secondary_hex", defaultSecondary).ifBlank { defaultSecondary }
        val anchor = TimelineAnchorSpace.fromString(macroObj.optString("anchor_space", "SOURCE_TIME"))

        return when (macroId) {
            "hook_slam" -> {
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim()
                if (title.isEmpty()) return null
                val subtitle = macroObj.optString("subtitle", "").trim()
                val yFrac = macroObj.optDouble("y_fraction", 0.17).toFloat().coerceIn(0.08f, 0.85f)
                val omitSubs = macroObj.optBoolean("omit_subtitles", true)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = subtitle,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = 0.5f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.NEON_FRAME.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.ZOOM_OUT,
                            scale = 1.15f,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.GLOW_FLASH,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 650L),
                            xFraction = 0.5f,
                            yFraction = yFrac,
                            radiusFraction = 0.34f,
                            colorHex = defaultHighlight,
                            intensity = 0.78f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.BOOM_SOFT, startMs = startMs, volume = 0.62f, anchorSpace = anchor)
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(
                            type = CameraMoveType.PUNCH_IN_ZOOM,
                            startMs = startMs,
                            endMs = endMs,
                            zoomAmount = 1.13f,
                            focusX = 0.5f,
                            focusY = 0.42f,
                            intensity = 0.8f,
                            anchorSpace = anchor
                        )
                    ),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            "vs_battle_card" -> {
                val leftLabel = macroObj.optString("left_label", "A").trim().ifBlank { "A" }
                val rightLabel = macroObj.optString("right_label", "B").trim().ifBlank { "B" }
                val leftIcon = macroObj.optString("left_icon", "").trim()
                val rightIcon = macroObj.optString("right_icon", "").trim()
                val yFrac = macroObj.optDouble("y_fraction", 0.24).toFloat().coerceIn(0.10f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = leftLabel,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = 0.24f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.GRADIENT_PILL.name,
                            accentColorHex = accent,
                            iconId = leftIcon,
                            animation = AnimationPreset.SLIDE_RIGHT,
                            scale = 0.94f,
                            anchorSpace = anchor
                        ),
                        TextCalloutItem(
                            text = "VS",
                            startMs = startMs + 140L,
                            endMs = endMs,
                            xFraction = 0.50f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.STAT_KPI.name,
                            accentColorHex = defaultHighlight,
                            animation = AnimationPreset.BOUNCE,
                            scale = 0.86f,
                            anchorSpace = anchor
                        ),
                        TextCalloutItem(
                            text = rightLabel,
                            startMs = startMs + 220L,
                            endMs = endMs,
                            xFraction = 0.76f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.GRADIENT_PILL.name,
                            accentColorHex = secondary,
                            iconId = rightIcon,
                            animation = AnimationPreset.SLIDE_LEFT,
                            scale = 0.94f,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPARKLE_BURST,
                            startMs = startMs + 120L,
                            endMs = min(endMs, startMs + 820L),
                            xFraction = 0.50f,
                            yFraction = yFrac,
                            radiusFraction = 0.22f,
                            colorHex = defaultHighlight,
                            intensity = 0.72f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.WHOOSH, startMs = startMs, volume = 0.48f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.DING, startMs = startMs + 180L, volume = 0.46f, anchorSpace = anchor)
                    )
                )
            }

            "star_rating_meter" -> {
                val score = macroObj.optDouble("score", 8.5).coerceIn(0.0, 100.0)
                val maxScore = macroObj.optDouble("max_score", 10.0).coerceAtLeast(1.0)
                val title = macroObj.optString("title", "Score / $maxScore").trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.14f, 0.86f)
                val yFrac = macroObj.optDouble("y_fraction", 0.25).toFloat().coerceIn(0.10f, 0.82f)
                val decimals = if (score % 1.0 == 0.0) 0 else 1
                MacroApplicationResult(
                    macroId = macroId,
                    counters = listOf(
                        AnimatedCounterItem(
                            startValue = 0.0,
                            targetValue = score,
                            decimals = decimals,
                            suffix = "/${if (maxScore % 1.0 == 0.0) maxScore.toInt() else maxScore}",
                            label = title,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            accentColorHex = accent,
                            animation = AnimationPreset.BOUNCE,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPARKLE_BURST,
                            startMs = startMs + 300L,
                            endMs = min(endMs, startMs + 1100L),
                            xFraction = xFrac,
                            yFraction = yFrac,
                            radiusFraction = 0.24f,
                            colorHex = defaultHighlight,
                            intensity = 0.8f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SUCCESS_CHORD, startMs = startMs + 120L, volume = 0.52f, anchorSpace = anchor)
                    )
                )
            }

            "chapter_title_card" -> {
                val title = macroObj.optString("title", "").trim()
                if (title.isEmpty()) return null
                val num = macroObj.optString("chapter_number", "01").trim().ifBlank { "01" }
                val sub = macroObj.optString("subtitle", "").trim()
                val trnType = TransitionType.fromString(macroObj.optString("transition_type", "SLIDE_WIPE_LEFT"))
                    .let { if (it == TransitionType.NONE) TransitionType.SLIDE_WIPE_LEFT else it }
                MacroApplicationResult(
                    macroId = macroId,
                    transitions = listOf(
                        TransitionCueItem(
                            type = trnType,
                            atMs = startMs,
                            durationMs = trnType.defaultDurationMs.coerceAtLeast(320),
                            colorHex = accent,
                            anchorSpace = anchor
                        )
                    ),
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = sub,
                            badgeNumber = num,
                            startMs = startMs + 80L,
                            endMs = endMs,
                            xFraction = 0.5f,
                            yFraction = macroObj.optDouble("y_fraction", 0.20).toFloat().coerceIn(0.10f, 0.80f),
                            style = CalloutFrameStyle.NUMBER_STEP.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_DOWN,
                            scale = 1.06f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.WHOOSH, startMs = startMs, volume = 0.55f, anchorSpace = anchor)
                    )
                )
            }

            "number_counter_pop" -> {
                val target = macroObj.optDouble("target_value", 100.0)
                val startVal = macroObj.optDouble("start_value", 0.0)
                val prefix = macroObj.optString("prefix", "")
                val suffix = macroObj.optString("suffix", "%")
                val label = macroObj.optString("label", "")
                val decimals = macroObj.optInt("decimals", 0).coerceIn(0, 2)
                val xFrac = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.14f, 0.86f)
                val yFrac = macroObj.optDouble("y_fraction", 0.24).toFloat().coerceIn(0.10f, 0.82f)
                val sfxType = if (prefix.contains("$") || suffix.contains("$") || suffix.contains("€") || suffix.contains("تومان")) {
                    SfxType.CASH_CHIME
                } else SfxType.DING
                MacroApplicationResult(
                    macroId = macroId,
                    counters = listOf(
                        AnimatedCounterItem(
                            startValue = startVal,
                            targetValue = target,
                            decimals = decimals,
                            prefix = prefix,
                            suffix = suffix,
                            label = label,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            accentColorHex = accent,
                            animation = AnimationPreset.POP,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.FOCUS_RING,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 700L),
                            xFraction = xFrac,
                            yFraction = yFrac,
                            radiusFraction = 0.24f,
                            colorHex = accent,
                            intensity = 0.7f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = sfxType, startMs = startMs + 100L, volume = 0.52f, anchorSpace = anchor)
                    )
                )
            }

            "shock_emphasis" -> {
                val title = macroObj.optString("title", "").trim()
                val calls = if (title.isNotEmpty()) {
                    listOf(
                        TextCalloutItem(
                            text = title,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = 0.5f,
                            yFraction = macroObj.optDouble("y_fraction", 0.18).toFloat().coerceIn(0.10f, 0.80f),
                            style = CalloutFrameStyle.RIBBON_TAG.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.BOUNCE,
                            scale = 1.12f,
                            anchorSpace = anchor
                        )
                    )
                } else emptyList()
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = calls,
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPEED_LINES,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 950L),
                            xFraction = 0.5f,
                            yFraction = 0.45f,
                            radiusFraction = 0.45f,
                            colorHex = accent,
                            intensity = 0.8f,
                            anchorSpace = anchor
                        )
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(
                            type = CameraMoveType.MICRO_SHAKE,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 650L),
                            zoomAmount = 1.08f,
                            intensity = 0.85f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.DRAMATIC_THUD, startMs = startMs, volume = 0.65f, anchorSpace = anchor)
                    )
                )
            }

            "pip_spotlight" -> {
                val title = macroObj.optString("title", "").trim().ifBlank { "Look Here" }
                val xFrac = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.12f, 0.88f)
                val yFrac = macroObj.optDouble("y_fraction", 0.48).toFloat().coerceIn(0.12f, 0.82f)
                val dir = macroObj.optString("pointer_direction", "DOWN").uppercase()
                val labelY = when (dir) {
                    "UP" -> (yFrac + 0.14f).coerceAtMost(0.84f)
                    "DOWN" -> (yFrac - 0.14f).coerceAtLeast(0.12f)
                    else -> yFrac
                }
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = labelY,
                            style = CalloutFrameStyle.POINTER_CALLOUT.name,
                            pointerDirection = dir,
                            accentColorHex = accent,
                            animation = AnimationPreset.POP,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.FOCUS_RING,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 1100L),
                            xFraction = xFrac,
                            yFraction = yFrac,
                            radiusFraction = 0.22f,
                            colorHex = accent,
                            intensity = 0.82f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.POP, startMs = startMs, volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            else -> VideoEditMacrosExtended.applyExtendedMacro(
                macroId = macroId,
                macroObj = macroObj,
                startMs = startMs,
                endMs = endMs,
                accent = accent,
                highlight = defaultHighlight,
                secondary = secondary,
                anchor = anchor
            ) ?: VideoEditMacrosPro.applyProMacro(
                macroId = macroId,
                macroObj = macroObj,
                startMs = startMs,
                endMs = endMs,
                accent = accent,
                highlight = defaultHighlight,
                secondary = secondary,
                anchor = anchor
            ) ?: VideoEditMacrosCore15.applyCore15Macro(
                macroId = macroId,
                macroObj = macroObj,
                startMs = startMs,
                endMs = endMs,
                accent = accent,
                highlight = defaultHighlight,
                secondary = secondary,
                anchor = anchor
            ) ?: VideoEditMacrosStudio.applyStudioMacro(
                macroId = macroId,
                macroObj = macroObj,
                startMs = startMs,
                endMs = endMs,
                accent = accent,
                highlight = defaultHighlight,
                secondary = secondary,
                anchor = anchor
            ) ?: VideoEditMacrosMedia.applyMediaMacro(
                macroId = macroId,
                macroObj = macroObj,
                startMs = startMs,
                endMs = endMs,
                accent = accent,
                highlight = defaultHighlight,
                secondary = secondary,
                anchor = anchor
            )
        }
    }
}
