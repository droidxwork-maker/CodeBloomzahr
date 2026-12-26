package com.example.videoagent

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * 4 world-class studio macros introduced in Video Editing Agent v1.5 core (total 29 macros):
 * - behind_subject_glass_title: Liquid-glass hero word placed on BEHIND_SUBJECT depth layer
 * - paper_stack_dual: Two tilted torn-paper cutout cards slapping in staggered (e.g. "بهترین" / "در تاریخ")
 * - tutorial_freeze_spotlight: Pre-tap Freeze-Frame hold + spotlight cutout + draw-on box + curved click arrow + tap ripple
 * - editorial_callout_paper: Single tilted torn-paper collage note with tape & stop-motion boil
 */
object VideoEditMacrosCore15 {

    val CORE15_MACRO_IDS = listOf(
        "behind_subject_glass_title",
        "paper_stack_dual",
        "tutorial_freeze_spotlight",
        "editorial_callout_paper"
    )

    fun describeCore15Macros(): List<Pair<String, String>> = listOf(
        "behind_subject_glass_title" to "Hero liquid-glass title placed BEHIND the speaker's head/shoulders via ML Kit Selfie Segmentation + diagonal shimmer + soft rise SFX. Args: {macro, start_ms, end_ms, title(or text), y_fraction?(0.28), font_scale?(1.2), accent_hex?, primary_hex?}",
        "paper_stack_dual" to "Two tilted torn-paper cutout collage cards slapping in staggered ~160ms apart with masking tape, stop-motion boil & paper-flip SFX (Vox/MagnatesMedia style). Args: {macro, start_ms, end_ms, first_text, second_text, x_fraction?(0.72), y_fraction?(0.34), paper_hex?('#F6F1E5'), accent_hex?, secondary_hex?}",
        "tutorial_freeze_spotlight" to "Inserts a real pre-tap Freeze-Frame hold + EVEN_ODD spotlight cutout + optional zoom + draw-on outline box + animated curved pointer arrow + tap ripple + marker/ping SFX. Args: {macro, at_ms(or start_ms), tap_ms?, duration_ms?(1600), audio_mode?(PAUSE_AUDIO|KEEP_VOICE_RUNNING), target_rect:{left,top,right,bottom}, label?, accent_hex?, zoom_enabled?(true)}",
        "editorial_callout_paper" to "Tilted torn-paper note callout with masking tape & 3fps stop-motion boil + paper-flip SFX. Args: {macro, start_ms, end_ms, title(or text), subtitle?, x_fraction?(0.28), y_fraction?(0.32), rotation_deg?(-4.0), accent_hex?}"
    )

    fun applyCore15Macro(
        macroId: String,
        macroObj: JSONObject,
        startMs: Long,
        endMs: Long,
        accent: String,
        highlight: String,
        secondary: String,
        anchor: TimelineAnchorSpace
    ): MacroApplicationResult? {
        return when (macroId) {
            "behind_subject_glass_title" -> {
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim()
                if (title.isEmpty()) return null
                val yFrac = macroObj.optDouble("y_fraction", 0.27).toFloat().coerceIn(0.14f, 0.56f)
                val fontScale = macroObj.optDouble("font_scale", 1.18).toFloat().coerceIn(0.7f, 1.9f)
                val primaryHex = macroObj.optString("primary_hex", "#FFFFFF").ifBlank { "#FFFFFF" }
                val glassAccent = macroObj.optString("accent_hex", "#7DD3FC").ifBlank { "#7DD3FC" }
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = listOf(
                        KineticTextItem(
                            text = title,
                            mode = KineticTextMode.LIQUID_GLASS_HERO,
                            startMs = startMs,
                            endMs = max(startMs + 1400L, endMs),
                            xFraction = 0.5f,
                            yFraction = yFrac,
                            fontScale = fontScale,
                            primaryColorHex = primaryHex,
                            accentColorHex = glassAccent,
                            backdrop = KineticBackdropMode.NONE,
                            maxWidthFraction = 0.92f,
                            anchorSpace = anchor,
                            depthLayer = OverlayDepthLayer.BEHIND_SUBJECT
                        )
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(
                            type = CameraMoveType.PUNCH_IN_ZOOM,
                            startMs = startMs,
                            endMs = max(startMs + 1400L, endMs),
                            zoomAmount = 1.07f,
                            intensity = 0.28f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.36f, anchorSpace = anchor)
                    )
                )
            }

            "paper_stack_dual" -> {
                val firstText = macroObj.optString("first_text", macroObj.optString("title", "")).trim()
                val secondText = macroObj.optString("second_text", macroObj.optString("subtitle", "")).trim()
                if (firstText.isEmpty()) return null
                val secondSafe = secondText.ifEmpty { firstText }
                val hasTwo = secondText.isNotEmpty()
                val xFrac = macroObj.optDouble("x_fraction", 0.72).toFloat().coerceIn(0.18f, 0.84f)
                val yFrac = macroObj.optDouble("y_fraction", 0.34).toFloat().coerceIn(0.16f, 0.72f)
                val paperHex = macroObj.optString("paper_hex", "#F6F1E5").ifBlank { "#F6F1E5" }
                val secondStart = (startMs + 170L).coerceAtMost(max(startMs, endMs - 650L))
                val firstEnd = max(startMs + 1100L, endMs)

                val cards = mutableListOf(
                    KineticTextItem(
                        text = firstText,
                        mode = KineticTextMode.TORN_PAPER_CUTOUT,
                        startMs = startMs,
                        endMs = firstEnd,
                        xFraction = xFrac,
                        yFraction = if (hasTwo) (yFrac - 0.065f).coerceAtLeast(0.12f) else yFrac,
                        fontScale = 0.96f,
                        primaryColorHex = "#181614",
                        accentColorHex = accent,
                        paperColorHex = paperHex,
                        rotationDegrees = -4.5f,
                        tapeEnabled = true,
                        stopMotionBoil = true,
                        maxWidthFraction = 0.56f,
                        anchorSpace = anchor
                    )
                )
                val sfxList = mutableListOf(
                    SfxCueItem(type = SfxType.PAPER_FLIP, startMs = startMs, volume = 0.48f, anchorSpace = anchor)
                )
                if (hasTwo) {
                    cards += KineticTextItem(
                        text = secondSafe,
                        mode = KineticTextMode.TORN_PAPER_CUTOUT,
                        startMs = secondStart,
                        endMs = firstEnd,
                        xFraction = (xFrac - 0.03f).coerceIn(0.18f, 0.84f),
                        yFraction = (yFrac + 0.065f).coerceAtMost(0.82f),
                        fontScale = 0.92f,
                        primaryColorHex = "#181614",
                        accentColorHex = highlight,
                        paperColorHex = paperHex,
                        rotationDegrees = 3.8f,
                        tapeEnabled = true,
                        stopMotionBoil = true,
                        maxWidthFraction = 0.56f,
                        anchorSpace = anchor
                    )
                    sfxList += SfxCueItem(type = SfxType.SOFT_CLAP, startMs = secondStart, volume = 0.34f, anchorSpace = anchor)
                }
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = cards,
                    sfx = sfxList
                )
            }

            "tutorial_freeze_spotlight" -> {
                val atMs = macroObj.optLong("at_ms", startMs).coerceAtLeast(0L)
                val holdDur = macroObj.optLong("duration_ms", max(1400L, endMs - startMs)).coerceIn(800L, 5500L)
                val tapMsRaw = when {
                    macroObj.has("tap_ms") && !macroObj.isNull("tap_ms") -> macroObj.optLong("tap_ms", -1L)
                    else -> -1L
                }
                val audioMode = FreezeAudioMode.fromString(macroObj.optString("audio_mode", "PAUSE_AUDIO"))
                val targetRect = rectFromJson(macroObj.optJSONObject("target_rect"))
                    ?: rectFromJsonArray(macroObj.optJSONArray("target_rect_array"))
                    ?: NormalizedFaceBox(0.32f, 0.42f, 0.68f, 0.54f)
                val label = macroObj.optString("label", macroObj.optString("title", "")).trim()
                val zoomEnabled = macroObj.optBoolean("zoom_enabled", true)
                val freezeAccent = macroObj.optString("accent_hex", highlight).ifBlank { highlight }

                val freeze = FreezeFrameSegment(
                    atMs = atMs,
                    durationMs = holdDur,
                    audioMode = audioMode,
                    zoomToRect = if (zoomEnabled) targetRect else null,
                    spotlightRect = targetRect,
                    spotlightDimAlpha = macroObj.optDouble("dim_alpha", 0.56).toFloat().coerceIn(0.20f, 0.82f),
                    label = label,
                    tapMs = tapMsRaw.takeIf { it >= 0L }
                )

                val cx = (targetRect.left + targetRect.right) * 0.5f
                val cy = (targetRect.top + targetRect.bottom) * 0.5f
                val bw = (targetRect.right - targetRect.left).coerceIn(0.08f, 0.88f)
                val bh = (targetRect.bottom - targetRect.top).coerceIn(0.05f, 0.60f)
                val arrowStartX = if (cx > 0.52f) (cx - bw * 0.9f - 0.12f).coerceAtLeast(0.08f) else (cx + bw * 0.9f + 0.12f).coerceAtMost(0.92f)
                val arrowStartY = if (cy > 0.45f) (cy - bh * 0.9f - 0.10f).coerceAtLeast(0.10f) else (cy + bh * 0.9f + 0.10f).coerceAtMost(0.86f)
                val shapeEnd = atMs + holdDur

                val shapes = listOf(
                    DrawOnShapeItem(
                        shapeType = DrawOnShapeType.RECTANGLE_BOX,
                        startMs = atMs,
                        endMs = shapeEnd,
                        xFraction = cx,
                        yFraction = cy,
                        widthFraction = (bw + 0.03f).coerceAtMost(0.92f),
                        heightFraction = (bh + 0.025f).coerceAtMost(0.75f),
                        colorHex = freezeAccent,
                        strokeWidthFraction = 0.011f,
                        drawDurationMs = 360L,
                        glowEnabled = true,
                        label = label,
                        anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                    ),
                    DrawOnShapeItem(
                        shapeType = DrawOnShapeType.POINTER_CLICK_ARROW,
                        startMs = atMs + 220L,
                        endMs = shapeEnd,
                        xFraction = arrowStartX,
                        yFraction = arrowStartY,
                        targetXFraction = cx,
                        targetYFraction = cy,
                        colorHex = freezeAccent,
                        strokeWidthFraction = 0.010f,
                        drawDurationMs = 420L,
                        glowEnabled = true,
                        anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                    ),
                    DrawOnShapeItem(
                        shapeType = DrawOnShapeType.TAP_RIPPLE,
                        startMs = atMs + min(holdDur - 350L, 580L).coerceAtLeast(250L),
                        endMs = shapeEnd,
                        xFraction = cx,
                        yFraction = cy,
                        widthFraction = 0.14f,
                        heightFraction = 0.10f,
                        colorHex = freezeAccent,
                        anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                    )
                )
                val callouts = if (label.isNotEmpty()) {
                    listOf(
                        TextCalloutItem(
                            text = label,
                            startMs = atMs + 140L,
                            endMs = shapeEnd,
                            xFraction = arrowStartX.coerceIn(0.20f, 0.80f),
                            yFraction = (arrowStartY - 0.05f).coerceIn(0.10f, 0.82f),
                            style = CalloutFrameStyle.CHAPTER_PILL.name,
                            accentColorHex = freezeAccent,
                            animation = AnimationPreset.POP,
                            scale = 0.90f,
                            anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                        )
                    )
                } else emptyList()

                MacroApplicationResult(
                    macroId = macroId,
                    callouts = callouts,
                    shapes = shapes,
                    freezeFrames = listOf(freeze),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.MARKER_WRITE, startMs = atMs, volume = 0.44f, anchorSpace = TimelineAnchorSpace.OUTPUT_TIME),
                        SfxCueItem(type = SfxType.NOTIFICATION_PING, startMs = atMs + 520L, volume = 0.36f, anchorSpace = TimelineAnchorSpace.OUTPUT_TIME)
                    )
                )
            }

            "editorial_callout_paper" -> {
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim()
                if (title.isEmpty()) return null
                val subtitle = macroObj.optString("subtitle", "").trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.28).toFloat().coerceIn(0.16f, 0.84f)
                val yFrac = macroObj.optDouble("y_fraction", 0.32).toFloat().coerceIn(0.14f, 0.78f)
                val rot = macroObj.optDouble("rotation_deg", -3.8).toFloat().coerceIn(-18f, 18f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = subtitle,
                            startMs = startMs,
                            endMs = max(startMs + 1200L, endMs),
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.TORN_PAPER_NOTE.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.POP,
                            rotationDegrees = rot,
                            stopMotionBoil = true,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.PAPER_FLIP, startMs = startMs, volume = 0.44f, anchorSpace = anchor)
                    )
                )
            }

            else -> null
        }
    }
}
