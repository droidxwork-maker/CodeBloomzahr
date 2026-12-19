package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Extended 11 pro studio multi-layer edit macros (expanding VideoEditMacros from 7 -> 18 total macros).
 * Handles myth-busting card pairs with delayed X stamps, animated rising/falling market charts,
 * true word-by-word kinetic typography, solo word slams, pro/con splits, code/terminal reveals,
 * epic bass drops, curved connector arrows, staggered checklists, comparison bars, and spotlight circles.
 */
object VideoEditMacrosExtended {

    val EXTENDED_MACRO_IDS = listOf(
        "myth_bust_cards",
        "market_trend_chart",
        "kinetic_statement",
        "solo_word_slam",
        "pro_con_split",
        "code_terminal_reveal",
        "epic_drop_impact",
        "callout_arrow_link",
        "checklist_reveal",
        "metric_comparison_bars",
        "circle_focus_callout",
        "scene_pivot_transition"
    )

    fun describeExtendedMacros(): List<Pair<String, String>> = listOf(
        "myth_bust_cards" to "Multi-stage myth-busting choreography: 1..3 GLASS_CARD items enter, hold (default 1500ms), dim + draw animated red X stamp directly over each card, and fade out together. Args: {macro, start_ms, end_ms, labels:[...], stamp_delay_ms?(1500), y_fraction?(0.36), card_style?(GLASS_CARD|MYTH_BADGE), stamp_type?(REJECT_X|STRIKETHROUGH), stamp_color_hex?('#FF4757'), omit_subtitles?}",
        "market_trend_chart" to "Animated rising/falling chart with dynamic arrowhead drawing smoothly + optional title/highlight + chime/thud SFX. Args: {macro, start_ms, end_ms, chart_type?(LINE_DECLINE|LINE_RISE|CANDLE_PULSE|LINE_TREND|AREA_SPARKLINE|DONUT_PROGRESS|SEMI_GAUGE), title, subtitle?, highlight_text?, values?:[...], labels?:[...], unit_prefix?, unit_suffix?, x_fraction?(0.72), y_fraction?(0.36), width_fraction?(0.38), height_fraction?(0.24), card_style?(GLASS|DARK|NEON)}",
        "kinetic_statement" to "True word-by-word animated typography (replaces clunky static quote boxes!) + optional subtitle suppression. Args: {macro, start_ms, end_ms, text, mode?(WORD_BY_WORD_POP|WORD_SLIDE_UP|WORD_BLUR_IN|STACKED_IMPACT|HIGHLIGHT_WIPE|GLITCH_REVEAL|WAVE_STAGGER), highlight_words?:[...], x_fraction?(0.5), y_fraction?(0.40), font_scale?(1.05), backdrop?(NONE|SOFT_SCRIM|GLASS_PILL|NEON_GLOW), omit_subtitles?}",
        "solo_word_slam" to "High-retention solo word flash: displays ONE punchy word at a time, fading smoothly between words (ideal for hooks & climaxes). Args: {macro, start_ms, end_ms, text, highlight_words?:[...], x_fraction?(0.5), y_fraction?(0.46), font_scale?(1.15), accent_hex?, omit_subtitles?}",
        "pro_con_split" to "Balanced green Pro (checkmark stamp) vs red Con (X stamp) side-by-side cards with synced fade out. Args: {macro, start_ms, end_ms, pro_label, con_label, stamp_delay_ms?(450), y_fraction?(0.34)}",
        "code_terminal_reveal" to "Dark IDE code window or terminal card with typing reveal, scanline glow, and typing burst SFX. Args: {macro, start_ms, end_ms, code_line, subtitle?, style?(CODE_WINDOW|TERMINAL_CARD), x_fraction?(0.5), y_fraction?(0.30), accent_hex?}",
        "epic_drop_impact" to "Trailer/hype beat drop: cinema letterbox + expanding shockwave + rising embers + punch-in zoom + deep boom + optional impact title. Args: {macro, start_ms, end_ms, title?, accent_hex?, omit_subtitles?}",
        "callout_arrow_link" to "Curved PathMeasure animated arrow drawing from (start_x, start_y) to (target_x, target_y) with optional floating label. Args: {macro, start_ms, end_ms, start_x, start_y, target_x, target_y, label?, color_hex?}",
        "checklist_reveal" to "Staggered 2..4 checklist row cards entering one-by-one, each drawing an animated green checkmark stamp! Args: {macro, start_ms, end_ms, items:[...], x_fraction?(0.5), start_y?(0.26), accent_hex?}",
        "metric_comparison_bars" to "Animated side-by-side bar chart comparing 2..5 items/values with staggered bounce growth and chime SFX. Args: {macro, start_ms, end_ms, title, values:[...], labels:[...], chart_type?(COMPARE_DUAL_BAR|BAR_VERTICAL|BAR_HORIZONTAL), unit_prefix?, unit_suffix?, x_fraction?(0.5), y_fraction?(0.34), accent_hex?, secondary_hex?}",
        "circle_focus_callout" to "Spotlights an exact target on screen by dimming background briefly + hand-drawn animated circle loop + pointer label. Args: {macro, start_ms, end_ms, title, x_fraction, y_fraction, radius_fraction?(0.14), accent_hex?}",
        "scene_pivot_transition" to "Semantic scene-pivot transition (e.g. 'Let's go!', 'بریم سراغ...'): runs a dual-frame card transition (CIRCLE_CAROUSEL_LEFT/RIGHT, CARD_FLIP_3D, CUBE_ROTATE, FILMSTRIP_SLIDE, SPLIT_CURTAIN, PORTAL_ZOOM_CARD, POLAROID_SWIPE, IRIS_CIRCLE_REVEAL, STACK_DECK_SLIDE) + mood-matched VFX/SFX + landing camera move + optional pivot pill. Args: {macro, at_ms?, start_ms, end_ms?, transition_type?(CIRCLE_CAROUSEL_LEFT), mood?(CLEAN|EPIC|ENERGETIC|TECH|CINEMATIC|COMEDY), duration_ms?(640), backdrop_style?(DARK_BLUR|GRADIENT_GLOW|SOLID_DARK), label?, accent_hex?, secondary_hex?, reason?}"
    )

    fun applyExtendedMacro(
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
            "myth_bust_cards" -> {
                val labels = parseStringArray(macroObj.optJSONArray("labels"))
                    .ifEmpty {
                        listOfNotNull(
                            macroObj.optString("left_label", "").trim().takeIf { it.isNotEmpty() },
                            macroObj.optString("right_label", "").trim().takeIf { it.isNotEmpty() }
                        )
                    }
                    .ifEmpty { listOf("Myth 1", "Myth 2") }
                    .take(3)
                val stampDelay = macroObj.optLong("stamp_delay_ms", 1500L).coerceIn(300L, max(400L, endMs - startMs - 300L))
                val yFrac = macroObj.optDouble("y_fraction", 0.36).toFloat().coerceIn(0.14f, 0.72f)
                val cardStyle = CalloutFrameStyle.fromString(macroObj.optString("card_style", "GLASS_CARD")).name
                val stampType = CalloutStateStamp.fromString(macroObj.optString("stamp_type", "REJECT_X"))
                    .let { if (it == CalloutStateStamp.NONE) CalloutStateStamp.REJECT_X else it }
                val stampColor = macroObj.optString("stamp_color_hex", "#FF4757").ifBlank { "#FF4757" }
                val omitSubs = macroObj.optBoolean("omit_subtitles", false)

                val xPositions = when (labels.size) {
                    1 -> listOf(0.50f)
                    2 -> listOf(0.24f, 0.76f)
                    else -> listOf(0.20f, 0.50f, 0.80f)
                }
                val calls = labels.mapIndexed { idx, lbl ->
                    val enterAnim = when {
                        labels.size >= 2 && idx == 0 -> AnimationPreset.SLIDE_RIGHT
                        labels.size >= 2 && idx == labels.lastIndex -> AnimationPreset.SLIDE_LEFT
                        else -> AnimationPreset.POP
                    }
                    TextCalloutItem(
                        text = lbl,
                        startMs = startMs + idx * 120L,
                        endMs = endMs,
                        xFraction = xPositions[idx],
                        yFraction = yFrac,
                        style = cardStyle,
                        accentColorHex = accent,
                        animation = enterAnim,
                        scale = if (labels.size == 3) 0.86f else 1.0f,
                        anchorSpace = anchor,
                        stampType = stampType,
                        stampAtMs = startMs + stampDelay + idx * 90L,
                        stampColorHex = stampColor,
                        dimOnStamp = true
                    )
                }
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = calls,
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.45f, anchorSpace = anchor),
                        SfxCueItem(
                            type = if (stampType == CalloutStateStamp.REJECT_X || stampType == CalloutStateStamp.STRIKETHROUGH) SfxType.WRONG_BUZZER else SfxType.MARKER_WRITE,
                            startMs = startMs + stampDelay,
                            volume = 0.52f,
                            anchorSpace = anchor
                        )
                    ),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            "market_trend_chart" -> {
                val cType = ChartType.fromString(macroObj.optString("chart_type", "LINE_DECLINE"))
                val title = macroObj.optString("title", "").trim()
                val sub = macroObj.optString("subtitle", "").trim()
                val hiText = macroObj.optString("highlight_text", "").trim()
                val vals = parseDoubleArray(macroObj.optJSONArray("values"))
                val lbls = parseStringArray(macroObj.optJSONArray("labels"))
                val isDecline = cType == ChartType.LINE_DECLINE || (vals.size >= 2 && vals.last() < vals.first())
                val chartAccent = if (isDecline) accent else accent
                val chartSecondary = macroObj.optString("secondary_color_hex", "#FF4757").ifBlank { "#FF4757" }
                val chart = AnimatedChartItem(
                    chartType = cType,
                    title = title,
                    subtitle = sub,
                    highlightText = hiText,
                    values = vals,
                    labels = lbls,
                    unitPrefix = macroObj.optString("unit_prefix", ""),
                    unitSuffix = macroObj.optString("unit_suffix", ""),
                    startMs = startMs,
                    endMs = max(startMs + 1600L, endMs),
                    xFraction = macroObj.optDouble("x_fraction", 0.72).toFloat().coerceIn(0.14f, 0.86f),
                    yFraction = macroObj.optDouble("y_fraction", 0.36).toFloat().coerceIn(0.14f, 0.78f),
                    widthFraction = macroObj.optDouble("width_fraction", 0.38).toFloat().coerceIn(0.22f, 0.86f),
                    heightFraction = macroObj.optDouble("height_fraction", 0.24).toFloat().coerceIn(0.14f, 0.56f),
                    accentColorHex = chartAccent,
                    secondaryColorHex = chartSecondary,
                    cardStyle = ChartCardStyle.fromString(macroObj.optString("card_style", "GLASS")),
                    animation = AnimationPreset.POP,
                    anchorSpace = anchor
                )
                MacroApplicationResult(
                    macroId = macroId,
                    charts = listOf(chart),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.MARKER_WRITE, startMs = startMs, volume = 0.42f, anchorSpace = anchor),
                        SfxCueItem(type = if (isDecline) SfxType.SUB_DROP else SfxType.CASH_CHIME, startMs = startMs + 350L, volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            "kinetic_statement" -> {
                val text = macroObj.optString("text", "").trim()
                if (text.isEmpty()) return null
                val mode = KineticTextMode.fromString(macroObj.optString("mode", "WORD_BY_WORD_POP"))
                val hiWords = parseStringArray(macroObj.optJSONArray("highlight_words"))
                val omitSubs = macroObj.optBoolean("omit_subtitles", true)
                val kin = KineticTextItem(
                    text = text,
                    mode = mode,
                    startMs = startMs,
                    endMs = endMs,
                    xFraction = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.14f, 0.86f),
                    yFraction = macroObj.optDouble("y_fraction", 0.40).toFloat().coerceIn(0.12f, 0.82f),
                    fontScale = macroObj.optDouble("font_scale", 1.05).toFloat().coerceIn(0.60f, 2.0f),
                    primaryColorHex = macroObj.optString("primary_color_hex", "#FFFFFF").ifBlank { "#FFFFFF" },
                    accentColorHex = macroObj.optString("accent_hex", highlight).ifBlank { highlight },
                    highlightWords = hiWords,
                    backdrop = KineticBackdropMode.fromString(macroObj.optString("backdrop", "NONE")),
                    anchorSpace = anchor
                )
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = listOf(kin),
                    sfx = listOf(SfxCueItem(type = SfxType.POP, startMs = startMs, volume = 0.36f, anchorSpace = anchor)),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            "solo_word_slam" -> {
                val text = macroObj.optString("text", "").trim()
                if (text.isEmpty()) return null
                val hiWords = parseStringArray(macroObj.optJSONArray("highlight_words"))
                val omitSubs = macroObj.optBoolean("omit_subtitles", true)
                val kin = KineticTextItem(
                    text = text,
                    mode = KineticTextMode.WORD_BY_WORD_SOLO,
                    startMs = startMs,
                    endMs = endMs,
                    xFraction = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.18f, 0.82f),
                    yFraction = macroObj.optDouble("y_fraction", 0.46).toFloat().coerceIn(0.16f, 0.78f),
                    fontScale = macroObj.optDouble("font_scale", 1.15).toFloat().coerceIn(0.70f, 2.2f),
                    primaryColorHex = "#FFFFFF",
                    accentColorHex = macroObj.optString("accent_hex", highlight).ifBlank { highlight },
                    highlightWords = hiWords,
                    backdrop = KineticBackdropMode.NONE,
                    anchorSpace = anchor
                )
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = listOf(kin),
                    sfx = listOf(SfxCueItem(type = SfxType.BOOM_SOFT, startMs = startMs, volume = 0.52f, anchorSpace = anchor)),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            "pro_con_split" -> {
                val pro = macroObj.optString("pro_label", "PRO").trim().ifBlank { "PRO" }
                val con = macroObj.optString("con_label", "CON").trim().ifBlank { "CON" }
                val delay = macroObj.optLong("stamp_delay_ms", 450L).coerceIn(200L, 2500L)
                val yFrac = macroObj.optDouble("y_fraction", 0.34).toFloat().coerceIn(0.14f, 0.72f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = pro,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = 0.25f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PRO_CON_TAG.name,
                            accentColorHex = "#00E5A3",
                            animation = AnimationPreset.SLIDE_RIGHT,
                            stampType = CalloutStateStamp.APPROVE_CHECK,
                            stampAtMs = startMs + delay,
                            stampColorHex = "#00E5A3",
                            dimOnStamp = false,
                            anchorSpace = anchor
                        ),
                        TextCalloutItem(
                            text = con,
                            startMs = startMs + 140L,
                            endMs = endMs,
                            xFraction = 0.75f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PRO_CON_TAG.name,
                            accentColorHex = "#FF4757",
                            animation = AnimationPreset.SLIDE_LEFT,
                            stampType = CalloutStateStamp.REJECT_X,
                            stampAtMs = startMs + delay + 140L,
                            stampColorHex = "#FF4757",
                            dimOnStamp = true,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.LEVEL_UP_FANFARE, startMs = startMs + delay, volume = 0.38f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.WRONG_BUZZER, startMs = startMs + delay + 140L, volume = 0.42f, anchorSpace = anchor)
                    )
                )
            }

            "code_terminal_reveal" -> {
                val code = macroObj.optString("code_line", macroObj.optString("text", "")).trim()
                if (code.isEmpty()) return null
                val style = CalloutFrameStyle.fromString(macroObj.optString("style", "CODE_WINDOW")).name
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = code,
                            subtitle = macroObj.optString("subtitle", "").trim(),
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.14f, 0.86f),
                            yFraction = macroObj.optDouble("y_fraction", 0.28).toFloat().coerceIn(0.12f, 0.78f),
                            style = style,
                            accentColorHex = accent,
                            animation = AnimationPreset.TYPEWRITER,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(SfxCueItem(type = SfxType.TYPING_BURST, startMs = startMs, volume = 0.44f, anchorSpace = anchor))
                )
            }

            "epic_drop_impact" -> {
                val title = macroObj.optString("title", "").trim()
                val omitSubs = macroObj.optBoolean("omit_subtitles", title.isNotEmpty())
                val kin = if (title.isNotEmpty()) listOf(
                    KineticTextItem(
                        text = title,
                        mode = KineticTextMode.STACKED_IMPACT,
                        startMs = startMs,
                        endMs = endMs,
                        xFraction = 0.5f,
                        yFraction = 0.46f,
                        fontScale = 1.12f,
                        primaryColorHex = "#FFFFFF",
                        accentColorHex = accent,
                        anchorSpace = anchor
                    )
                ) else emptyList()
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = kin,
                    vfx = listOf(
                        VfxOverlayItem(effectType = VfxEffectType.CINEMA_LETTERBOX, startMs = startMs, endMs = endMs, colorHex = "#000000", intensity = 0.9f, anchorSpace = anchor),
                        VfxOverlayItem(effectType = VfxEffectType.IMPACT_SHOCKWAVE, startMs = startMs, endMs = min(endMs, startMs + 750L), xFraction = 0.5f, yFraction = 0.5f, radiusFraction = 0.45f, colorHex = accent, intensity = 0.9f, anchorSpace = anchor),
                        VfxOverlayItem(effectType = VfxEffectType.EMBERS_RISE, startMs = startMs, endMs = endMs, colorHex = highlight, intensity = 0.75f, anchorSpace = anchor)
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(type = CameraMoveType.PUNCH_IN_ZOOM, startMs = startMs, endMs = endMs, zoomAmount = 1.15f, intensity = 0.85f, anchorSpace = anchor)
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.REVERSE_WHOOSH, startMs = (startMs - 380L).coerceAtLeast(0L), volume = 0.46f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.SUB_DROP, startMs = startMs, volume = 0.72f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.DRAMATIC_THUD, startMs = startMs + 45L, volume = 0.56f, anchorSpace = anchor)
                    ),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            "callout_arrow_link" -> {
                val sx = macroObj.optDouble("start_x", 0.30).toFloat().coerceIn(0.06f, 0.94f)
                val sy = macroObj.optDouble("start_y", 0.32).toFloat().coerceIn(0.06f, 0.90f)
                val tx = macroObj.optDouble("target_x", 0.70).toFloat().coerceIn(0.06f, 0.94f)
                val ty = macroObj.optDouble("target_y", 0.48).toFloat().coerceIn(0.06f, 0.90f)
                val label = macroObj.optString("label", "").trim()
                val col = macroObj.optString("color_hex", accent).ifBlank { accent }
                val calls = if (label.isNotEmpty()) listOf(
                    TextCalloutItem(
                        text = label,
                        startMs = startMs,
                        endMs = endMs,
                        xFraction = sx,
                        yFraction = (sy - 0.08f).coerceAtLeast(0.10f),
                        style = CalloutFrameStyle.GLASS_CARD.name,
                        accentColorHex = col,
                        animation = AnimationPreset.SNAP_IN,
                        scale = 0.9f,
                        anchorSpace = anchor
                    )
                ) else emptyList()
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = calls,
                    shapes = listOf(
                        DrawOnShapeItem(
                            shapeType = DrawOnShapeType.ARROW_CURVED,
                            startMs = startMs + 100L,
                            endMs = endMs,
                            xFraction = sx,
                            yFraction = sy,
                            targetXFraction = tx,
                            targetYFraction = ty,
                            colorHex = col,
                            drawDurationMs = 450L,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(SfxCueItem(type = SfxType.MARKER_WRITE, startMs = startMs + 100L, volume = 0.44f, anchorSpace = anchor))
                )
            }

            "checklist_reveal" -> {
                val items = parseStringArray(macroObj.optJSONArray("items")).take(4)
                if (items.isEmpty()) return null
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val startY = macroObj.optDouble("start_y", 0.24).toFloat().coerceIn(0.14f, 0.54f)
                val stepMs = ((endMs - startMs) * 0.55f / max(1, items.size)).toLong().coerceIn(220L, 680L)
                val calls = items.mapIndexed { idx, txt ->
                    val itemStart = startMs + idx * stepMs
                    TextCalloutItem(
                        text = txt,
                        startMs = itemStart,
                        endMs = endMs,
                        xFraction = xFrac,
                        yFraction = (startY + idx * 0.115f).coerceAtMost(0.82f),
                        style = CalloutFrameStyle.CHECKLIST_ITEM.name,
                        accentColorHex = accent,
                        animation = AnimationPreset.SLIDE_UP,
                        scale = 0.92f,
                        stampType = CalloutStateStamp.APPROVE_CHECK,
                        stampAtMs = itemStart + 260L,
                        stampColorHex = accent,
                        dimOnStamp = false,
                        anchorSpace = anchor
                    )
                }
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = calls,
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.42f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.MARKER_WRITE, startMs = startMs + 240L, volume = 0.38f, anchorSpace = anchor)
                    )
                )
            }

            "metric_comparison_bars" -> {
                val vals = parseDoubleArray(macroObj.optJSONArray("values")).ifEmpty { listOf(42.0, 91.0) }
                val lbls = parseStringArray(macroObj.optJSONArray("labels"))
                val cType = ChartType.fromString(macroObj.optString("chart_type", if (vals.size == 2) "COMPARE_DUAL_BAR" else "BAR_VERTICAL"))
                MacroApplicationResult(
                    macroId = macroId,
                    charts = listOf(
                        AnimatedChartItem(
                            chartType = cType,
                            title = macroObj.optString("title", "").trim(),
                            values = vals,
                            labels = lbls,
                            unitPrefix = macroObj.optString("unit_prefix", ""),
                            unitSuffix = macroObj.optString("unit_suffix", ""),
                            startMs = startMs,
                            endMs = max(startMs + 1600L, endMs),
                            xFraction = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f),
                            yFraction = macroObj.optDouble("y_fraction", 0.34).toFloat().coerceIn(0.14f, 0.76f),
                            widthFraction = macroObj.optDouble("width_fraction", 0.52).toFloat().coerceIn(0.28f, 0.86f),
                            heightFraction = macroObj.optDouble("height_fraction", 0.28).toFloat().coerceIn(0.16f, 0.56f),
                            accentColorHex = accent,
                            secondaryColorHex = secondary,
                            cardStyle = ChartCardStyle.GLASS,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(SfxCueItem(type = SfxType.DING, startMs = startMs + 220L, volume = 0.46f, anchorSpace = anchor))
                )
            }

            "circle_focus_callout" -> {
                val title = macroObj.optString("title", "").trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.12f, 0.88f)
                val yFrac = macroObj.optDouble("y_fraction", 0.48).toFloat().coerceIn(0.14f, 0.82f)
                val rFrac = macroObj.optDouble("radius_fraction", 0.14).toFloat().coerceIn(0.06f, 0.38f)
                val calls = if (title.isNotEmpty()) listOf(
                    TextCalloutItem(
                        text = title,
                        startMs = startMs + 120L,
                        endMs = endMs,
                        xFraction = xFrac,
                        yFraction = (yFrac - rFrac - 0.08f).coerceAtLeast(0.12f),
                        style = CalloutFrameStyle.POINTER_CALLOUT.name,
                        pointerDirection = "DOWN",
                        accentColorHex = accent,
                        animation = AnimationPreset.SNAP_IN,
                        anchorSpace = anchor
                    )
                ) else emptyList()
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = calls,
                    shapes = listOf(
                        DrawOnShapeItem(
                            shapeType = DrawOnShapeType.CIRCLE_LOOP,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            widthFraction = rFrac * 2.1f,
                            heightFraction = rFrac * 2.1f,
                            colorHex = accent,
                            drawDurationMs = 460L,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPOTLIGHT_DIM,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            radiusFraction = rFrac,
                            colorHex = accent,
                            intensity = 0.72f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(SfxCueItem(type = SfxType.MARKER_WRITE, startMs = startMs, volume = 0.48f, anchorSpace = anchor))
                )
            }

            "scene_pivot_transition" -> {
                val atMs = macroObj.optLong("at_ms", startMs).coerceAtLeast(0L)
                val trnType = TransitionType.fromString(macroObj.optString("transition_type", "CIRCLE_CAROUSEL_LEFT"))
                    .let { if (it == TransitionType.NONE) TransitionType.CIRCLE_CAROUSEL_LEFT else it }
                val mood = TransitionMood.fromString(macroObj.optString("mood", "CLEAN"))
                val backdrop = TransitionBackdropStyle.fromString(macroObj.optString("backdrop_style", "DARK_BLUR"))
                val durMs = macroObj.optInt("duration_ms", trnType.defaultDurationMs.coerceAtLeast(520)).coerceIn(280, 1600)
                val label = macroObj.optString("label", "").trim()
                val reason = macroObj.optString("reason", "").trim()

                val sfxList = mutableListOf(
                    SfxCueItem(
                        type = if (mood == TransitionMood.CLEAN) SfxType.SWIPE_SOFT else SfxType.REVERSE_WHOOSH,
                        startMs = (atMs - durMs / 2L).coerceAtLeast(0L),
                        volume = 0.54f,
                        anchorSpace = anchor
                    )
                )
                when (mood) {
                    TransitionMood.EPIC -> {
                        sfxList += SfxCueItem(type = SfxType.SUB_DROP, startMs = atMs, volume = 0.68f, anchorSpace = anchor)
                    }
                    TransitionMood.ENERGETIC -> {
                        sfxList += SfxCueItem(type = SfxType.LEVEL_UP_FANFARE, startMs = atMs + 60L, volume = 0.42f, anchorSpace = anchor)
                    }
                    TransitionMood.TECH -> {
                        sfxList += SfxCueItem(type = SfxType.GLITCH_ZAP, startMs = (atMs - 100L).coerceAtLeast(0L), volume = 0.46f, anchorSpace = anchor)
                    }
                    TransitionMood.COMEDY -> {
                        sfxList += SfxCueItem(type = SfxType.RECORD_SCRATCH, startMs = atMs, volume = 0.52f, anchorSpace = anchor)
                    }
                    TransitionMood.CINEMATIC -> {
                        sfxList += SfxCueItem(type = SfxType.RISER, startMs = (atMs - durMs / 2L - 120L).coerceAtLeast(0L), volume = 0.42f, anchorSpace = anchor)
                    }
                    TransitionMood.CLEAN -> Unit
                }

                val camMoves = when (mood) {
                    TransitionMood.EPIC -> listOf(
                        CameraMoveItem(type = CameraMoveType.MICRO_SHAKE, startMs = atMs + 60L, endMs = atMs + 580L, zoomAmount = 1.08f, intensity = 0.62f, anchorSpace = anchor)
                    )
                    TransitionMood.ENERGETIC, TransitionMood.COMEDY -> listOf(
                        CameraMoveItem(type = CameraMoveType.PUNCH_IN_ZOOM, startMs = atMs + 80L, endMs = atMs + 1150L, zoomAmount = 1.12f, intensity = 0.72f, anchorSpace = anchor)
                    )
                    else -> emptyList()
                }

                val callouts = if (label.isNotEmpty()) listOf(
                    TextCalloutItem(
                        text = label,
                        startMs = atMs + durMs / 3L,
                        endMs = max(atMs + durMs / 3L + 1600L, endMs),
                        xFraction = 0.50f,
                        yFraction = 0.16f,
                        style = CalloutFrameStyle.CHAPTER_PILL.name,
                        accentColorHex = accent,
                        animation = AnimationPreset.SNAP_IN,
                        anchorSpace = anchor
                    )
                ) else emptyList()

                MacroApplicationResult(
                    macroId = macroId,
                    callouts = callouts,
                    transitions = listOf(
                        TransitionCueItem(
                            type = trnType,
                            atMs = atMs,
                            durationMs = durMs,
                            colorHex = accent,
                            secondaryColorHex = highlight,
                            mood = mood,
                            pairedFx = true,
                            backdropStyle = backdrop,
                            reason = reason,
                            anchorSpace = anchor
                        )
                    ),
                    cameraMoves = camMoves,
                    sfx = sfxList
                )
            }

            else -> null
        }
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
    }

    private fun parseDoubleArray(arr: JSONArray?): List<Double> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optDouble(i, Double.NaN)
                if (!v.isNaN() && v.isFinite()) add(v)
            }
        }
    }
}
