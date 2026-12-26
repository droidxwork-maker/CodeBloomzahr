package com.example.videoagent

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * 6 pro-tier director macros extending VideoEditMacros from 19 to 25 total macros:
 * - person_intro_card: verified speaker/famous person lower-third + soft swipe SFX + subtle camera breathe
 * - source_citation_pill: minimal translucent source/reference pill + paper flip SFX
 * - before_after_split: dual before/after comparison cards + VS divider + swoosh + check
 * - news_ticker_bar: broadcast bottom breaking strip + notification ping SFX
 * - podcast_waveform_quote: animated equalizer waveform quote card + soft swipe SFX
 * - chapter_step_indicator: sleek top chapter pill + notification ping + focus ring
 */
object VideoEditMacrosPro {

    val PRO_MACRO_IDS = listOf(
        "person_intro_card",
        "source_citation_pill",
        "before_after_split",
        "news_ticker_bar",
        "podcast_waveform_quote",
        "chapter_step_indicator"
    )

    fun describeProMacros(): List<Pair<String, String>> = listOf(
        "person_intro_card" to "Documentary-grade lower-third intro for a famous person or guest + soft swipe SFX + subtle focus zoom. Args: {macro, start_ms, end_ms, name(or title), role(or subtitle)?, icon_id?, x_fraction?, y_fraction?, accent_hex?, confidence?(>=0.75 recommended)}",
        "source_citation_pill" to "Translucent source/reference citation pill + paper flip SFX. Args: {macro, start_ms, end_ms, source(or title), year_or_detail(or subtitle)?, x_fraction?, y_fraction?, accent_hex?}",
        "before_after_split" to "Dual Before vs After comparison cards + animated checkmark & cross/arrow + swipe/ding SFX. Args: {macro, start_ms, end_ms, before_label, after_label, before_detail?, after_detail?, y_fraction?, accent_hex?, secondary_hex?}",
        "news_ticker_bar" to "Broadcast bottom ticker bar with pulsing live dot + notification ping SFX. Args: {macro, start_ms, end_ms, headline(or title), source(or subtitle)?, accent_hex?, y_fraction?}",
        "podcast_waveform_quote" to "Audio waveform quote card with live equalizer bars + soft swipe SFX. Args: {macro, start_ms, end_ms, quote(or text), speaker(or subtitle)?, x_fraction?, y_fraction?, accent_hex?}",
        "chapter_step_indicator" to "Sleek chapter step pill with step number + subtle chime + top glow pulse. Args: {macro, start_ms, end_ms, step_number, total_steps?, title, subtitle?, accent_hex?}"
    )

    fun applyProMacro(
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
            "person_intro_card" -> {
                val name = macroObj.optString("name", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (name.isEmpty()) return null
                val role = macroObj.optString("role", macroObj.optString("subtitle", "")).trim()
                val iconId = macroObj.optString("icon_id", "ic_verified").ifBlank { "ic_verified" }
                val xFrac = macroObj.optDouble("x_fraction", 0.34).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.72).toFloat().coerceIn(0.12f, 0.84f)
                val safeEnd = max(endMs, startMs + 2600L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = name,
                            subtitle = role,
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PERSON_INTRO.name,
                            accentColorHex = accent,
                            iconId = iconId,
                            animation = AnimationPreset.SLIDE_RIGHT,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.42f, anchorSpace = anchor)
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(
                            type = CameraMoveType.PUNCH_IN_ZOOM,
                            startMs = startMs,
                            endMs = min(safeEnd, startMs + 1600L),
                            zoomAmount = 1.06f,
                            focusX = 0.5f,
                            focusY = 0.36f,
                            intensity = 0.45f,
                            anchorSpace = anchor
                        )
                    )
                )
            }

            "source_citation_pill" -> {
                val source = macroObj.optString("source", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (source.isEmpty()) return null
                val detail = macroObj.optString("year_or_detail", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.28).toFloat().coerceIn(0.16f, 0.84f)
                val yFrac = macroObj.optDouble("y_fraction", 0.10).toFloat().coerceIn(0.06f, 0.90f)
                val safeEnd = max(endMs, startMs + 2200L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = source,
                            subtitle = detail,
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.SOURCE_CITATION.name,
                            accentColorHex = accent,
                            iconId = "ic_description",
                            animation = AnimationPreset.FADE,
                            scale = 0.84f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.PAPER_FLIP, startMs = startMs, volume = 0.36f, anchorSpace = anchor)
                    )
                )
            }

            "before_after_split" -> {
                val beforeLabel = macroObj.optString("before_label", "Before").trim().ifBlank { "Before" }
                val afterLabel = macroObj.optString("after_label", "After").trim().ifBlank { "After" }
                val beforeDetail = macroObj.optString("before_detail", "").trim()
                val afterDetail = macroObj.optString("after_detail", "").trim()
                val yFrac = macroObj.optDouble("y_fraction", 0.44).toFloat().coerceIn(0.18f, 0.72f)
                val safeEnd = max(endMs, startMs + 2600L)
                val afterStart = startMs + min(420L, (safeEnd - startMs) / 4L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = beforeLabel,
                            subtitle = beforeDetail,
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = 0.27f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PRO_CON_TAG.name,
                            accentColorHex = "#FF5A67",
                            animation = AnimationPreset.SLIDE_RIGHT,
                            scale = 0.90f,
                            stampType = CalloutStateStamp.DIM_OUT,
                            stampDelayMs = 1100L,
                            anchorSpace = anchor
                        ),
                        TextCalloutItem(
                            text = afterLabel,
                            subtitle = afterDetail,
                            startMs = afterStart,
                            endMs = safeEnd,
                            xFraction = 0.73f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PRO_CON_TAG.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_LEFT,
                            scale = 0.94f,
                            stampType = CalloutStateStamp.APPROVE_CHECK,
                            stampDelayMs = 650L,
                            stampColorHex = accent,
                            anchorSpace = anchor
                        )
                    ),
                    shapes = listOf(
                        DrawOnShapeItem(
                            shapeType = DrawOnShapeType.ARROW_STRAIGHT,
                            startMs = startMs + 240L,
                            endMs = safeEnd,
                            xFraction = 0.43f,
                            yFraction = yFrac,
                            targetXFraction = 0.57f,
                            targetYFraction = yFrac,
                            colorHex = highlight,
                            strokeWidthFraction = 0.011f,
                            drawDurationMs = 360L,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.42f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.DING, startMs = afterStart + 380L, volume = 0.45f, anchorSpace = anchor)
                    )
                )
            }

            "news_ticker_bar" -> {
                val headline = macroObj.optString("headline", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (headline.isEmpty()) return null
                val source = macroObj.optString("source", macroObj.optString("subtitle", "")).trim()
                val yFrac = macroObj.optDouble("y_fraction", 0.88).toFloat().coerceIn(0.70f, 0.93f)
                val safeEnd = max(endMs, startMs + 2800L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = headline,
                            subtitle = source,
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = 0.5f,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.NEWS_TICKER.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_UP,
                            scale = 0.88f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.NOTIFICATION_PING, startMs = startMs, volume = 0.42f, anchorSpace = anchor)
                    ),
                    omitSubtitleRanges = listOf(startMs to safeEnd)
                )
            }

            "podcast_waveform_quote" -> {
                val quote = macroObj.optString("quote", macroObj.optString("text", macroObj.optString("title", ""))).trim()
                if (quote.isEmpty()) return null
                val speaker = macroObj.optString("speaker", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.5).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.36).toFloat().coerceIn(0.14f, 0.78f)
                val safeEnd = max(endMs, startMs + 2800L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = quote,
                            subtitle = speaker,
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.WAVEFORM_QUOTE.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.BLUR_FADE,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.38f, anchorSpace = anchor)
                    )
                )
            }

            "chapter_step_indicator" -> {
                val step = macroObj.optString("step_number", macroObj.optString("chapter_number", "1")).trim().ifBlank { "1" }
                val total = macroObj.optString("total_steps", "").trim()
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim().ifBlank { "Step $step" }
                val subtitle = macroObj.optString("subtitle", if (total.isNotBlank()) "Step $step of $total" else "").trim()
                val badge = if (total.isNotBlank()) "$step/$total" else step
                val safeEnd = max(endMs, startMs + 2000L)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = subtitle,
                            badgeNumber = badge.take(3),
                            startMs = startMs,
                            endMs = safeEnd,
                            xFraction = 0.5f,
                            yFraction = 0.13f,
                            style = CalloutFrameStyle.CHAPTER_PILL.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SNAP_IN,
                            scale = 0.90f,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.EDGE_COLOR_FLASH,
                            startMs = startMs,
                            endMs = min(safeEnd, startMs + 520L),
                            colorHex = secondary,
                            intensity = 0.45f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.NOTIFICATION_PING, startMs = startMs, volume = 0.38f, anchorSpace = anchor)
                    )
                )
            }

            else -> null
        }
    }
}
