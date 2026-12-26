package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * 16 commercial-grade studio macros extending VideoEditMacros from 29 -> 45 total macros.
 * Covers social/UGC popups, DM threads, search bars, e-commerce offers/coupons/reviews,
 * polls, Polaroid memories, newspaper cutouts, rubber stamp verdicts, redacted secrets,
 * map pins, stopwatch challenges, radar skill charts, and bilingual kinetic quotes.
 */
object VideoEditMacrosStudio {

    val STUDIO_MACRO_IDS = listOf(
        "social_comment_pop",
        "notification_drop",
        "chat_thread_reveal",
        "search_bar_type",
        "price_slash_offer",
        "coupon_ticket_drop",
        "star_review_badge",
        "poll_quiz_card",
        "polaroid_memory_drop",
        "newspaper_headline_cutout",
        "stamp_verdict",
        "redacted_secret_reveal",
        "location_pin_drop",
        "stopwatch_challenge",
        "radar_skill_chart",
        "dual_lang_quote"
    )

    fun describeStudioMacros(): List<Pair<String, String>> = listOf(
        "social_comment_pop" to "Floating light-mode social comment reply card + message pop SFX. Args: {macro, start_ms, end_ms, text(or comment), author?(subtitle), x_fraction?(0.5), y_fraction?(0.26), accent_hex?}",
        "notification_drop" to "Glass mobile push notification toast dropping from top + buzz/ping SFX. Args: {macro, start_ms, end_ms, title, subtitle?(body), x_fraction?(0.5), y_fraction?(0.15), accent_hex?}",
        "chat_thread_reveal" to "Staggered two-bubble DM chat exchange (incoming + outgoing) + dual message pop SFX. Args: {macro, start_ms, end_ms, incoming, outgoing, y_fraction?(0.30), accent_hex?}",
        "search_bar_type" to "Animated white search bar with blinking cursor + typewriter burst + enter key SFX. Args: {macro, start_ms, end_ms, query(or text), subtitle?, x_fraction?(0.5), y_fraction?(0.22), accent_hex?}",
        "price_slash_offer" to "E-commerce price drop deal card + cash chime + sparkle burst VFX. Args: {macro, start_ms, end_ms, title(price/offer), subtitle?(old price/discount), x_fraction?(0.5), y_fraction?(0.28), accent_hex?('#FF4757')}",
        "coupon_ticket_drop" to "Perforated promo coupon ticket with dashed border + coin stack SFX. Args: {macro, start_ms, end_ms, code(or title), subtitle?(discount note), x_fraction?(0.5), y_fraction?(0.28), accent_hex?}",
        "star_review_badge" to "5-star golden review testimonial card + success chord SFX. Args: {macro, start_ms, end_ms, quote(or title), reviewer?(subtitle), x_fraction?(0.5), y_fraction?(0.28), accent_hex?('#FACC15')}",
        "poll_quiz_card" to "Interactive audience poll/quiz card with animated vote bar + clock tick & pop SFX. Args: {macro, start_ms, end_ms, question(or title), options?(subtitle), x_fraction?(0.5), y_fraction?(0.30), accent_hex?}",
        "polaroid_memory_drop" to "Tilted cream Polaroid memory frame + camera shutter SFX. Args: {macro, start_ms, end_ms, caption(or title), date?(subtitle), x_fraction?(0.5), y_fraction?(0.34), rotation_deg?(-4.5), accent_hex?}",
        "newspaper_headline_cutout" to "Torn newspaper headline cutout with masking tape + paper flip SFX. Args: {macro, start_ms, end_ms, headline(or title), source?(subtitle), x_fraction?(0.5), y_fraction?(0.30), rotation_deg?(-2.2), accent_hex?}",
        "stamp_verdict" to "Rubber stamp verdict slam (e.g. TRUE/FAKE/APPROVED) + heavy stamp thump SFX + micro shake. Args: {macro, start_ms, end_ms, verdict(or title), subtitle?, x_fraction?(0.5), y_fraction?(0.34), rotation_deg?(-8.0), accent_hex?('#EF4444')}",
        "redacted_secret_reveal" to "Classified redacted black bar with scanning line + tension/sketch SFX. Args: {macro, start_ms, end_ms, title(secret/label), subtitle?, x_fraction?(0.5), y_fraction?(0.30), accent_hex?('#F59E0B')}",
        "location_pin_drop" to "Floating map location pin pill + sonar ping SFX. Args: {macro, start_ms, end_ms, place(or title), region?(subtitle), x_fraction?(0.5), y_fraction?(0.18), accent_hex?}",
        "stopwatch_challenge" to "Animated stopwatch countdown ring chart + clock tick & bell soft SFX. Args: {macro, start_ms, end_ms, title?, seconds?(30), x_fraction?(0.76), y_fraction?(0.26), accent_hex?}",
        "radar_skill_chart" to "Animated multi-axis radar spider comparison chart + swipe soft SFX. Args: {macro, start_ms, end_ms, title, values?:[...], labels?:[...], x_fraction?(0.72), y_fraction?(0.36), accent_hex?, secondary_hex?}",
        "dual_lang_quote" to "Bilingual stacked kinetic quote (use '|' to separate primary and secondary lines) + swipe SFX. Args: {macro, start_ms, end_ms, text('Primary | Translation'), x_fraction?(0.5), y_fraction?(0.40), accent_hex?, omit_subtitles?}"
    )

    fun applyStudioMacro(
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
            "social_comment_pop" -> {
                val text = macroObj.optString("text", macroObj.optString("comment", macroObj.optString("title", ""))).trim()
                if (text.isEmpty()) return null
                val author = macroObj.optString("author", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.16f, 0.84f)
                val yFrac = macroObj.optDouble("y_fraction", 0.26).toFloat().coerceIn(0.12f, 0.80f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = text,
                            subtitle = author,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.SOCIAL_COMMENT.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.POP,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.MESSAGE_POP, startMs = startMs, volume = 0.50f, anchorSpace = anchor)
                    )
                )
            }

            "notification_drop" -> {
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim()
                if (title.isEmpty()) return null
                val body = macroObj.optString("subtitle", macroObj.optString("body", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.15).toFloat().coerceIn(0.08f, 0.45f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = body,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.NOTIFICATION_TOAST.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_DOWN,
                            scale = 0.94f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.PHONE_BUZZ, startMs = startMs, volume = 0.42f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.NOTIFICATION_PING, startMs = startMs + 90L, volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            "chat_thread_reveal" -> {
                val incoming = macroObj.optString("incoming", macroObj.optString("first_text", "")).trim()
                val outgoing = macroObj.optString("outgoing", macroObj.optString("second_text", "")).trim()
                if (incoming.isEmpty() && outgoing.isEmpty()) return null
                val yFrac = macroObj.optDouble("y_fraction", 0.30).toFloat().coerceIn(0.14f, 0.68f)
                val calls = mutableListOf<TextCalloutItem>()
                val sfxList = mutableListOf<SfxCueItem>()
                if (incoming.isNotEmpty()) {
                    calls += TextCalloutItem(
                        text = incoming,
                        startMs = startMs,
                        endMs = endMs,
                        xFraction = 0.38f,
                        yFraction = yFrac - 0.055f,
                        style = CalloutFrameStyle.CHAT_BUBBLE_IN.name,
                        accentColorHex = secondary,
                        animation = AnimationPreset.SLIDE_RIGHT,
                        scale = 0.90f,
                        anchorSpace = anchor
                    )
                    sfxList += SfxCueItem(type = SfxType.MESSAGE_POP, startMs = startMs, volume = 0.46f, anchorSpace = anchor)
                }
                if (outgoing.isNotEmpty()) {
                    val outStart = if (incoming.isNotEmpty()) min(endMs - 300L, startMs + 550L) else startMs
                    calls += TextCalloutItem(
                        text = outgoing,
                        startMs = outStart,
                        endMs = endMs,
                        xFraction = 0.62f,
                        yFraction = if (incoming.isNotEmpty()) yFrac + 0.065f else yFrac,
                        style = CalloutFrameStyle.CHAT_BUBBLE_OUT.name,
                        accentColorHex = accent,
                        animation = AnimationPreset.SLIDE_LEFT,
                        scale = 0.90f,
                        anchorSpace = anchor
                    )
                    sfxList += SfxCueItem(type = SfxType.MESSAGE_POP, startMs = outStart, volume = 0.48f, anchorSpace = anchor)
                }
                MacroApplicationResult(macroId = macroId, callouts = calls, sfx = sfxList)
            }

            "search_bar_type" -> {
                val query = macroObj.optString("query", macroObj.optString("text", macroObj.optString("title", ""))).trim()
                if (query.isEmpty()) return null
                val subtitle = macroObj.optString("subtitle", "").trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.20f, 0.80f)
                val yFrac = macroObj.optDouble("y_fraction", 0.22).toFloat().coerceIn(0.10f, 0.72f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = query,
                            subtitle = subtitle,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.SEARCH_BAR.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.TYPEWRITER,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.TYPING_BURST, startMs = startMs, volume = 0.42f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.ENTER_KEY, startMs = min(endMs - 200L, startMs + 900L), volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            "price_slash_offer" -> {
                val title = macroObj.optString("title", macroObj.optString("price", macroObj.optString("text", ""))).trim()
                if (title.isEmpty()) return null
                val sub = macroObj.optString("subtitle", macroObj.optString("old_price", "")).trim()
                val offerAccent = macroObj.optString("accent_hex", "#FF4757").ifBlank { "#FF4757" }
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.28).toFloat().coerceIn(0.12f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = sub,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.PRICE_SLASH.name,
                            accentColorHex = offerAccent,
                            animation = AnimationPreset.BOUNCE,
                            scale = 1.04f,
                            anchorSpace = anchor
                        )
                    ),
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPARKLE_BURST,
                            startMs = startMs + 120L,
                            endMs = min(endMs, startMs + 920L),
                            xFraction = xFrac,
                            yFraction = yFrac,
                            radiusFraction = 0.24f,
                            colorHex = highlight,
                            intensity = 0.76f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.CASH_CHIME, startMs = startMs + 60L, volume = 0.54f, anchorSpace = anchor)
                    )
                )
            }

            "coupon_ticket_drop" -> {
                val code = macroObj.optString("code", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (code.isEmpty()) return null
                val sub = macroObj.optString("subtitle", "").trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.28).toFloat().coerceIn(0.12f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = code,
                            subtitle = sub,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.COUPON_TICKET.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.POP,
                            scale = 1.0f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.COIN_STACK, startMs = startMs + 80L, volume = 0.50f, anchorSpace = anchor)
                    )
                )
            }

            "star_review_badge" -> {
                val quote = macroObj.optString("quote", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (quote.isEmpty()) return null
                val reviewer = macroObj.optString("reviewer", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.28).toFloat().coerceIn(0.12f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = quote,
                            subtitle = reviewer,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.STAR_REVIEW.name,
                            accentColorHex = "#FACC15",
                            animation = AnimationPreset.POP,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SUCCESS_CHORD, startMs = startMs + 100L, volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            "poll_quiz_card" -> {
                val question = macroObj.optString("question", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (question.isEmpty()) return null
                val options = macroObj.optString("options", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.30).toFloat().coerceIn(0.12f, 0.76f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = question,
                            subtitle = options,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.POLL_CARD.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_UP,
                            scale = 0.98f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.POP, startMs = startMs, volume = 0.44f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.CLOCK_TICK, startMs = min(endMs - 200L, startMs + 420L), volume = 0.40f, anchorSpace = anchor)
                    )
                )
            }

            "polaroid_memory_drop" -> {
                val caption = macroObj.optString("caption", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (caption.isEmpty()) return null
                val date = macroObj.optString("date", macroObj.optString("subtitle", "")).trim()
                val rot = macroObj.optDouble("rotation_deg", -4.5).toFloat().coerceIn(-18f, 18f)
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.20f, 0.80f)
                val yFrac = macroObj.optDouble("y_fraction", 0.34).toFloat().coerceIn(0.14f, 0.76f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = caption,
                            subtitle = date,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.POLAROID_FRAME.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.ZOOM_OUT,
                            scale = 0.98f,
                            rotationDegrees = rot,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.CAMERA_SHUTTER, startMs = startMs, volume = 0.54f, anchorSpace = anchor)
                    )
                )
            }

            "newspaper_headline_cutout" -> {
                val headline = macroObj.optString("headline", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (headline.isEmpty()) return null
                val source = macroObj.optString("source", macroObj.optString("subtitle", "")).trim()
                val rot = macroObj.optDouble("rotation_deg", -2.2).toFloat().coerceIn(-14f, 14f)
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.20f, 0.80f)
                val yFrac = macroObj.optDouble("y_fraction", 0.30).toFloat().coerceIn(0.14f, 0.76f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = headline,
                            subtitle = source,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.NEWSPAPER_CLIP.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.STAMP_SLAM,
                            scale = 1.0f,
                            rotationDegrees = rot,
                            stopMotionBoil = true,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.PAPER_FLIP, startMs = startMs, volume = 0.52f, anchorSpace = anchor)
                    )
                )
            }

            "stamp_verdict" -> {
                val verdict = macroObj.optString("verdict", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (verdict.isEmpty()) return null
                val sub = macroObj.optString("subtitle", "").trim()
                val stampAccent = macroObj.optString("accent_hex", "#EF4444").ifBlank { "#EF4444" }
                val rot = macroObj.optDouble("rotation_deg", -8.0).toFloat().coerceIn(-24f, 24f)
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.34).toFloat().coerceIn(0.14f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = verdict,
                            subtitle = sub,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.STAMP_VERDICT.name,
                            accentColorHex = stampAccent,
                            animation = AnimationPreset.STAMP_SLAM,
                            scale = 1.12f,
                            rotationDegrees = rot,
                            anchorSpace = anchor
                        )
                    ),
                    cameraMoves = listOf(
                        CameraMoveItem(
                            type = CameraMoveType.MICRO_SHAKE,
                            startMs = startMs,
                            endMs = min(endMs, startMs + 420L),
                            zoomAmount = 1.04f,
                            intensity = 0.65f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.STAMP_THUMP, startMs = startMs, volume = 0.66f, anchorSpace = anchor)
                    )
                )
            }

            "redacted_secret_reveal" -> {
                val title = macroObj.optString("title", macroObj.optString("text", "")).trim()
                if (title.isEmpty()) return null
                val sub = macroObj.optString("subtitle", "").trim()
                val barAccent = macroObj.optString("accent_hex", "#F59E0B").ifBlank { "#F59E0B" }
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.30).toFloat().coerceIn(0.12f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = title,
                            subtitle = sub,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.REDACTED_BAR.name,
                            accentColorHex = barAccent,
                            animation = AnimationPreset.TYPEWRITER,
                            scale = 1.0f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.PENCIL_SKETCH, startMs = startMs, volume = 0.44f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.LOW_TENSION_DRONE, startMs = startMs, volume = 0.38f, anchorSpace = anchor)
                    )
                )
            }

            "location_pin_drop" -> {
                val place = macroObj.optString("place", macroObj.optString("title", macroObj.optString("text", ""))).trim()
                if (place.isEmpty()) return null
                val region = macroObj.optString("region", macroObj.optString("subtitle", "")).trim()
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.18f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.18).toFloat().coerceIn(0.08f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    callouts = listOf(
                        TextCalloutItem(
                            text = place,
                            subtitle = region,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            style = CalloutFrameStyle.LOCATION_PIN_CARD.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_DOWN,
                            scale = 0.96f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SONAR_PING, startMs = startMs, volume = 0.48f, anchorSpace = anchor)
                    )
                )
            }

            "stopwatch_challenge" -> {
                val title = macroObj.optString("title", "Timer").trim().ifBlank { "Timer" }
                val seconds = macroObj.optDouble("seconds", 30.0).coerceIn(1.0, 600.0)
                val xFrac = macroObj.optDouble("x_fraction", 0.76).toFloat().coerceIn(0.18f, 0.86f)
                val yFrac = macroObj.optDouble("y_fraction", 0.26).toFloat().coerceIn(0.14f, 0.78f)
                MacroApplicationResult(
                    macroId = macroId,
                    charts = listOf(
                        AnimatedChartItem(
                            chartType = ChartType.STOPWATCH_RING,
                            title = title,
                            values = listOf(seconds, seconds),
                            labels = listOf("${seconds.toInt()}s"),
                            unitSuffix = "s",
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            widthFraction = 0.28f,
                            heightFraction = 0.20f,
                            accentColorHex = accent,
                            secondaryColorHex = secondary,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.CLOCK_TICK, startMs = startMs, volume = 0.44f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.BELL_SOFT, startMs = max(startMs + 200L, endMs - 320L), volume = 0.50f, anchorSpace = anchor)
                    )
                )
            }

            "radar_skill_chart" -> {
                val title = macroObj.optString("title", "Profile").trim().ifBlank { "Profile" }
                val vals = parseDoubleArray(macroObj.optJSONArray("values")).ifEmpty { listOf(88.0, 74.0, 92.0, 68.0, 81.0) }
                val lbls = parseStringArray(macroObj.optJSONArray("labels")).ifEmpty { listOf("Speed", "Style", "Depth", "Hook", "Audio") }
                val xFrac = macroObj.optDouble("x_fraction", 0.70).toFloat().coerceIn(0.20f, 0.82f)
                val yFrac = macroObj.optDouble("y_fraction", 0.36).toFloat().coerceIn(0.16f, 0.76f)
                MacroApplicationResult(
                    macroId = macroId,
                    charts = listOf(
                        AnimatedChartItem(
                            chartType = ChartType.RADAR_SPIDER,
                            title = title,
                            values = vals,
                            labels = lbls,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            widthFraction = 0.40f,
                            heightFraction = 0.26f,
                            accentColorHex = accent,
                            secondaryColorHex = secondary,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.46f, anchorSpace = anchor)
                    )
                )
            }

            "dual_lang_quote" -> {
                val text = macroObj.optString("text", macroObj.optString("title", "")).trim()
                if (text.isEmpty()) return null
                val xFrac = macroObj.optDouble("x_fraction", 0.50).toFloat().coerceIn(0.20f, 0.80f)
                val yFrac = macroObj.optDouble("y_fraction", 0.40).toFloat().coerceIn(0.16f, 0.78f)
                val omitSubs = macroObj.optBoolean("omit_subtitles", true)
                MacroApplicationResult(
                    macroId = macroId,
                    kineticTexts = listOf(
                        KineticTextItem(
                            text = text,
                            mode = KineticTextMode.DUAL_LANG_STACK,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = xFrac,
                            yFraction = yFrac,
                            fontScale = macroObj.optDouble("font_scale", 1.0).toFloat().coerceIn(0.65f, 1.6f),
                            accentColorHex = accent,
                            backdrop = KineticBackdropMode.SOFT_SCRIM,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.42f, anchorSpace = anchor)
                    ),
                    omitSubtitleRanges = if (omitSubs) listOf(startMs to endMs) else emptyList()
                )
            }

            else -> null
        }
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i, "").trim()
                if (v.isNotEmpty()) add(v)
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
