package com.example.videoagent

import com.example.ai.providers.SttSegment
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class SubtitleStylePreset(val label: String) {
    VAZIRMATN_BOX("Bold Dark Box (Vazirmatn)"),
    MODERN_CLEAN("Modern Translucent Pill"),
    YELLOW_CINEMA("Yellow Cinema"),
    MINIMAL_SHADOW("Clean White + Shadow"),
    KARAOKE_POP("Karaoke Active Word Pop"),
    MARKER_HIGHLIGHT("Marker Highlight Swipe"),
    NEON_GLOW("Neon Glow Cyber"),
    GRADIENT_PILL("Modern Gradient Pill"),
    REELS_BOLD("Reels / TikTok Punchy"),
    UNDERLINE_ACCENT("Kinetic Underline"),
    EDITORIAL_CARD("Editorial Quote Card"),
    TWO_TONE_DUO("Two-Tone Dynamic"),
    BILINGUAL_STACK("Bilingual Two-Line Stack"),
    KARAOKE_SWEEP("Karaoke Luminous Pill Sweep"),
    BROADCAST_LOWER("Broadcast Clean Lower Bar");

    companion object {
        fun fromString(raw: String?): SubtitleStylePreset {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
                ?: when (clean.uppercase()) {
                    "KARAOKE", "WORD_POP" -> KARAOKE_POP
                    "MARKER", "HIGHLIGHT" -> MARKER_HIGHLIGHT
                    "NEON", "GLOW" -> NEON_GLOW
                    "GRADIENT" -> GRADIENT_PILL
                    "REELS", "TIKTOK", "HORMOZI" -> REELS_BOLD
                    "UNDERLINE" -> UNDERLINE_ACCENT
                    "EDITORIAL", "QUOTE" -> EDITORIAL_CARD
                    "TWO_TONE", "DUO" -> TWO_TONE_DUO
                    "BILINGUAL", "DUAL_LANG", "TRANSLATE" -> BILINGUAL_STACK
                    "SWEEP", "KARAOKE_PILL" -> KARAOKE_SWEEP
                    "BROADCAST", "NEWS_SUB", "LOWER_BAR" -> BROADCAST_LOWER
                    else -> VAZIRMATN_BOX
                }
        }
    }
}

enum class AnimationPreset(val label: String) {
    NONE("None"),
    FADE("Fade"),
    POP("Pop Scale"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    BOUNCE("Elastic Bounce"),
    ZOOM_OUT("Zoom Out Settle"),
    TYPEWRITER("Typewriter Reveal"),
    BLUR_FADE("Soft Focus Settle"),
    WORD_POP("Word-by-Word Pop"),
    SNAP_IN("Snappy Editorial Pop"),
    GLITCH_IN("Cyber Glitch Flicker In"),
    ROTATE_POP("Tilted Dynamic Pop"),
    ELASTIC_SLIDE("Spring Slide Settle"),
    STAMP_SLAM("Impact Stamp Slam"),
    DRAW_ON("Progressive Draw-On Reveal");

    companion object {
        fun fromString(raw: String?): AnimationPreset {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
                ?: when (clean.uppercase()) {
                    "ELASTIC", "SPRING" -> BOUNCE
                    "ZOOM", "SHRINK" -> ZOOM_OUT
                    "TYPE", "TYPING" -> TYPEWRITER
                    "SOFT", "BLUR" -> BLUR_FADE
                    "KARAOKE", "WORDS" -> WORD_POP
                    "SNAP", "FAST_POP" -> SNAP_IN
                    "GLITCH", "FLICKER" -> GLITCH_IN
                    "ROTATE", "TILT" -> ROTATE_POP
                    "SPRING_SLIDE" -> ELASTIC_SLIDE
                    "SLAM", "STAMP", "DROP_IN" -> STAMP_SLAM
                    "DRAW", "SKETCH", "STROKE" -> DRAW_ON
                    else -> FADE
                }
        }
    }
}

enum class CalloutFrameStyle(val label: String) {
    BADGE("Modern Accent Badge"),
    LOWER_THIRD("Broadcast Lower Third"),
    GLASS_CARD("Frosted Glass Card"),
    NEON_FRAME("Neon Cyber Frame"),
    SPEECH_BUBBLE("Speech Bubble Tail"),
    RIBBON_TAG("Notched Ribbon Banner"),
    NUMBER_STEP("Numbered Step Card"),
    QUOTE_FRAME("Editorial Quote Frame"),
    STAT_KPI("Stat / KPI Highlight"),
    POINTER_CALLOUT("Arrow Pointer Callout"),
    SUBSCRIBE_CTA("Social CTA Pill"),
    GRADIENT_PILL("Vibrant Gradient Pill"),
    MYTH_BADGE("Myth / Reject Card"),
    VS_SHIELD("VS Duel Shield Badge"),
    CODE_WINDOW("Dark IDE Code Window"),
    TERMINAL_CARD("Monospace Terminal Card"),
    CHAT_REPLY("Modern Comment / Reply Card"),
    ALERT_BANNER("Breaking Alert Banner"),
    CHECKLIST_ITEM("Checklist Row Card"),
    PRO_CON_TAG("Pro / Con Split Card"),
    TIMELINE_NODE("Documentary Timeline Node"),
    CHAPTER_PILL("Sleek Chapter Pill"),
    PERSON_INTRO("Famous Person / Guest Intro Card"),
    SOURCE_CITATION("Source / Reference Citation Pill"),
    NEWS_TICKER("Broadcast News Ticker Strip"),
    WAVEFORM_QUOTE("Audio Waveform Quote Card"),
    TORN_PAPER_NOTE("Torn Paper Collage Note"),
    LIQUID_GLASS_HERO("Liquid Glass Hero Shimmer Card"),
    SOCIAL_COMMENT("Social Comment Bubble Card"),
    NOTIFICATION_TOAST("Mobile Notification Toast"),
    CHAT_BUBBLE_IN("Incoming DM Chat Bubble"),
    CHAT_BUBBLE_OUT("Outgoing DM Chat Bubble"),
    SEARCH_BAR("Search Bar Typing Pill"),
    PRICE_SLASH("E-Commerce Price Slash Tag"),
    COUPON_TICKET("Perforated Coupon Ticket"),
    STAR_REVIEW("Verified 5-Star Review Card"),
    POLL_CARD("Interactive Poll / Quiz Card"),
    POLAROID_FRAME("Polaroid Keepsake Photo Card"),
    NEWSPAPER_CLIP("Vintage Newspaper Headline Clip"),
    STAMP_VERDICT("Rubber Stamp Verdict Seal"),
    REDACTED_BAR("Classified Redacted Reveal Bar"),
    LOCATION_PIN_CARD("Map Location Pin Badge");

    companion object {
        fun fromString(raw: String?): CalloutFrameStyle {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "GLASS", "FROSTED" -> GLASS_CARD
                    "NEON", "GLOW" -> NEON_FRAME
                    "BUBBLE", "CHAT" -> SPEECH_BUBBLE
                    "RIBBON", "TAG", "BANNER" -> RIBBON_TAG
                    "STEP", "NUMBER", "NUMBERED" -> NUMBER_STEP
                    "QUOTE" -> QUOTE_FRAME
                    "STAT", "KPI", "METRIC" -> STAT_KPI
                    "POINTER", "ARROW" -> POINTER_CALLOUT
                    "CTA", "SUBSCRIBE", "FOLLOW" -> SUBSCRIBE_CTA
                    "GRADIENT", "PILL" -> GRADIENT_PILL
                    "TITLE", "LOWER" -> LOWER_THIRD
                    "MYTH", "REJECT", "DEBUNK" -> MYTH_BADGE
                    "VS", "SHIELD" -> VS_SHIELD
                    "CODE", "IDE" -> CODE_WINDOW
                    "TERMINAL", "CLI", "CONSOLE" -> TERMINAL_CARD
                    "COMMENT", "REPLY", "SOCIAL" -> CHAT_REPLY
                    "ALERT", "BREAKING", "WARNING" -> ALERT_BANNER
                    "CHECKLIST", "TODO", "ITEM" -> CHECKLIST_ITEM
                    "PRO", "CON", "PRO_CON" -> PRO_CON_TAG
                    "TIMELINE", "NODE", "DATE", "YEAR" -> TIMELINE_NODE
                    "CHAPTER" -> CHAPTER_PILL
                    "PERSON", "CELEBRITY", "BIO", "GUEST", "NAME_CARD", "INTRO_CARD", "SPEAKER_INTRO" -> PERSON_INTRO
                    "SOURCE", "CITATION", "REF", "REFERENCE", "CREDIT", "FOOTNOTE" -> SOURCE_CITATION
                    "TICKER", "NEWS", "BREAKING_BAR", "CRAWL", "MARQUEE" -> NEWS_TICKER
                    "WAVEFORM", "PODCAST_QUOTE", "AUDIO_QUOTE", "VOICE_CARD", "EQUALIZER" -> WAVEFORM_QUOTE
                    "PAPER", "TORN_PAPER", "CUTOUT", "COLLAGE", "NOTE", "PAPER_NOTE" -> TORN_PAPER_NOTE
                    "LIQUID_GLASS", "GLASS_HERO", "SHIMMER_GLASS", "CRYSTAL_CARD" -> LIQUID_GLASS_HERO
                    "IG_COMMENT", "YT_COMMENT", "SOCIAL_PROOF_COMMENT" -> SOCIAL_COMMENT
                    "NOTIFICATION", "TOAST", "PUSH_ALERT" -> NOTIFICATION_TOAST
                    "DM_IN", "CHAT_IN", "MESSAGE_IN" -> CHAT_BUBBLE_IN
                    "DM_OUT", "CHAT_OUT", "MESSAGE_OUT" -> CHAT_BUBBLE_OUT
                    "SEARCH", "GOOGLE_BAR", "SEARCH_PILL" -> SEARCH_BAR
                    "PRICE", "DISCOUNT", "PRICE_TAG", "DEAL" -> PRICE_SLASH
                    "COUPON", "PROMO", "TICKET", "VOUCHER" -> COUPON_TICKET
                    "REVIEW", "STARS", "RATING_CARD" -> STAR_REVIEW
                    "POLL", "QUIZ", "VOTE" -> POLL_CARD
                    "POLAROID", "PHOTO_FRAME", "INSTANT_PHOTO" -> POLAROID_FRAME
                    "NEWSPAPER", "MAGAZINE", "HEADLINE_CLIP" -> NEWSPAPER_CLIP
                    "STAMP", "SEAL", "VERDICT", "RUBBER_STAMP" -> STAMP_VERDICT
                    "REDACTED", "CLASSIFIED", "CENSORED", "SECRET_BAR" -> REDACTED_BAR
                    "LOCATION", "PIN", "MAP_PIN", "PLACE" -> LOCATION_PIN_CARD
                    else -> BADGE
                }
        }
    }
}

enum class IconBackdropShape(val label: String) {
    CIRCLE("Circle Fill"),
    SQUIRCLE("Rounded Squircle"),
    HEXAGON("Hexagon Badge"),
    GLOW("Soft Neon Glow"),
    OUTLINE("Minimal Ring Outline"),
    NONE("Raw Vector Icon");

    companion object {
        fun fromString(raw: String?): IconBackdropShape =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CIRCLE
    }
}

enum class VfxEffectType(val label: String) {
    GLOW_FLASH("Luminous Glow Flash"),
    SPARKLE_BURST("4-Point Sparkle Glint"),
    LIGHT_SWEEP("Specular Light Sweep"),
    FOCUS_RING("Expanding Focus Ring"),
    VIGNETTE_PULSE("Subtle Beat Vignette"),
    SPEED_LINES("Radial Action Speed Lines"),
    CHROMATIC_GLITCH("RGB Chromatic Glitch"),
    SCANLINE_HUD("Cyber Scanline & HUD Brackets"),
    CONFETTI_BURST("Celebration Confetti Burst"),
    NEON_BORDER_PULSE("Glowing Neon Edge Frame"),
    FLOATING_PARTICLES("Ambient Bokeh / Dust Particles"),
    FILM_GRAIN("Subtle Vintage Film Grain"),
    CINEMA_LETTERBOX("Anamorphic Cinema Letterbox"),
    EMBERS_RISE("Rising Epic Fire Embers"),
    RADAR_SWEEP("Scanning Radar / Sonar Sweep"),
    LIGHT_LEAK_WARM("Warm Cinematic Light Leak"),
    IMPACT_SHOCKWAVE("Expanding Bass Shockwave Ring"),
    RAIN_STREAKS("Moody Atmospheric Rain Streaks"),
    SPOTLIGHT_DIM("Focus Spotlight Dimmer"),
    EDGE_COLOR_FLASH("Edge Color Pulse Flash"),
    FILM_SCRATCH_DUST("Vintage Film Dust & Scratches"),
    PRISM_ABERRATION("Prism RGB Edge Aberration"),
    RADIAL_BLUR_FOCUS("Radial Tunnel Focus Blur"),
    CAMERA_VIEWFINDER("Camera Viewfinder REC Frame"),
    VHS_CRT_NOISE("Analog VHS / CRT Scanline Noise"),
    ANAMORPHIC_FLARE("Horizontal Anamorphic Lens Flare"),
    SNOW_DRIFT("Gentle Atmospheric Snow Drift"),
    HALFTONE_COMIC("Pop Halftone Comic Corner Dots"),
    GRADIENT_MESH_GLOW("Ambient Corner Gradient Mesh"),
    SPLIT_RGB_FLASH("Split Red/Cyan Edge Flash");

    companion object {
        fun fromString(raw: String?): VfxEffectType =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: when (raw?.trim()?.uppercase()) {
                    "FLASH", "GLOW", "BLOOM" -> GLOW_FLASH
                    "SPARKLE", "GLINT", "STAR" -> SPARKLE_BURST
                    "SWEEP", "SHINE", "SHEEN" -> LIGHT_SWEEP
                    "RING", "RIPPLE", "FOCUS", "PULSE" -> FOCUS_RING
                    "VIGNETTE" -> VIGNETTE_PULSE
                    "SPEED", "ANIME_LINES", "ACTION_LINES" -> SPEED_LINES
                    "GLITCH", "RGB", "CHROMATIC" -> CHROMATIC_GLITCH
                    "SCANLINE", "HUD", "CYBER", "BRACKETS" -> SCANLINE_HUD
                    "CONFETTI", "CELEBRATE", "PARTY" -> CONFETTI_BURST
                    "NEON_BORDER", "BORDER_PULSE", "NEON_FRAME" -> NEON_BORDER_PULSE
                    "PARTICLES", "BOKEH", "DUST", "FLOATING" -> FLOATING_PARTICLES
                    "GRAIN", "NOISE", "FILM" -> FILM_GRAIN
                    "LETTERBOX", "BARS", "CINEMA_BARS", "ANAMORPHIC" -> CINEMA_LETTERBOX
                    "EMBERS", "FIRE", "SPARKS" -> EMBERS_RISE
                    "RADAR", "SONAR", "SCAN" -> RADAR_SWEEP
                    "LIGHT_LEAK", "LEAK", "WARM_FLARE", "FLARE" -> LIGHT_LEAK_WARM
                    "SHOCKWAVE", "WAVE", "BASS_RING", "IMPACT" -> IMPACT_SHOCKWAVE
                    "RAIN", "DRIZZLE", "STORM" -> RAIN_STREAKS
                    "SPOTLIGHT", "DIM", "FOCUS_DIM" -> SPOTLIGHT_DIM
                    "EDGE_FLASH", "BEAT_FLASH", "COLOR_FLASH" -> EDGE_COLOR_FLASH
                    "SCRATCH", "FILM_DUST", "SCRATCHES", "OLD_FILM", "VINTAGE_DUST" -> FILM_SCRATCH_DUST
                    "PRISM", "ABERRATION", "RGB_EDGE", "FRINGE", "SPLIT_COLOR" -> PRISM_ABERRATION
                    "RADIAL_BLUR", "TUNNEL_FOCUS", "ZOOM_FOCUS", "BLUR_EDGE" -> RADIAL_BLUR_FOCUS
                    "VIEWFINDER", "REC", "CAMERA_FRAME" -> CAMERA_VIEWFINDER
                    "VHS", "CRT", "RETRO_TV", "TAPE_NOISE" -> VHS_CRT_NOISE
                    "ANAMORPHIC_STREAK", "LENS_STREAK", "STREAK_FLARE" -> ANAMORPHIC_FLARE
                    "SNOW", "WINTER", "FLURRY" -> SNOW_DRIFT
                    "HALFTONE", "COMIC", "POP_DOTS" -> HALFTONE_COMIC
                    "MESH", "AMBIENT_GLOW", "COLOR_WASH" -> GRADIENT_MESH_GLOW
                    "RGB_FLASH", "SPLIT_FLASH" -> SPLIT_RGB_FLASH
                    else -> GLOW_FLASH
                }
    }
}

/**
 * Motion keyframe controlling an overlay's normalized position, scale, rotation, and opacity
 * over its active interval (timeOffsetFraction: 0.0 = start, 1.0 = end).
 */
data class OverlayKeyframe(
    val timeOffsetFraction: Float,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1.0f
) {
    fun toJson(): JSONObject = JSONObject()
        .put("t", timeOffsetFraction.toDouble())
        .put("x", xFraction.toDouble())
        .put("y", yFraction.toDouble())
        .put("scale", scale.toDouble())
        .put("rot", rotationDegrees.toDouble())
        .put("opacity", opacity.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): OverlayKeyframe = OverlayKeyframe(
            timeOffsetFraction = obj.optDouble("t", obj.optDouble("time_offset_fraction", 0.0))
                .toFloat().coerceIn(0f, 1f),
            xFraction = obj.optDouble("x", obj.optDouble("x_fraction", 0.5))
                .toFloat().coerceIn(0.02f, 0.98f),
            yFraction = obj.optDouble("y", obj.optDouble("y_fraction", 0.5))
                .toFloat().coerceIn(0.02f, 0.98f),
            scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.15f, 3.0f),
            rotationDegrees = obj.optDouble("rot", obj.optDouble("rotation_degrees", 0.0))
                .toFloat().coerceIn(-360f, 360f),
            opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f)
        )

        fun parseList(arr: JSONArray?): List<OverlayKeyframe> {
            if (arr == null || arr.length() == 0) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(fromJson(it)) }
                }
            }.sortedBy { it.timeOffsetFraction }
        }
    }
}

data class InterpolatedOverlayPose(
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float,
    val rotationDegrees: Float,
    val opacity: Float
)

fun interpolateKeyframes(
    keyframes: List<OverlayKeyframe>,
    progress01: Float,
    baseX: Float,
    baseY: Float,
    baseScale: Float = 1f,
    baseRotation: Float = 0f,
    baseOpacity: Float = 1f
): InterpolatedOverlayPose {
    if (keyframes.isEmpty()) {
        return InterpolatedOverlayPose(baseX, baseY, baseScale, baseRotation, baseOpacity)
    }
    val t = progress01.coerceIn(0f, 1f)
    val sorted = if (keyframes.size > 1) keyframes.sortedBy { it.timeOffsetFraction } else keyframes
    if (sorted.size == 1 || t <= sorted.first().timeOffsetFraction) {
        val k = sorted.first()
        return InterpolatedOverlayPose(k.xFraction, k.yFraction, k.scale, k.rotationDegrees, k.opacity)
    }
    if (t >= sorted.last().timeOffsetFraction) {
        val k = sorted.last()
        return InterpolatedOverlayPose(k.xFraction, k.yFraction, k.scale, k.rotationDegrees, k.opacity)
    }
    var a = sorted.first()
    var b = sorted.last()
    for (i in 0 until sorted.lastIndex) {
        if (t in sorted[i].timeOffsetFraction..sorted[i + 1].timeOffsetFraction) {
            a = sorted[i]
            b = sorted[i + 1]
            break
        }
    }
    val span = (b.timeOffsetFraction - a.timeOffsetFraction).coerceAtLeast(0.0001f)
    val linear = ((t - a.timeOffsetFraction) / span).coerceIn(0f, 1f)
    // Smooth cubic ease-in-out
    val eased = if (linear < 0.5f) 4f * linear * linear * linear else 1f - (-2f * linear + 2f).let { it * it * it } / 2f
    return InterpolatedOverlayPose(
        xFraction = a.xFraction + (b.xFraction - a.xFraction) * eased,
        yFraction = a.yFraction + (b.yFraction - a.yFraction) * eased,
        scale = a.scale + (b.scale - a.scale) * eased,
        rotationDegrees = a.rotationDegrees + (b.rotationDegrees - a.rotationDegrees) * eased,
        opacity = a.opacity + (b.opacity - a.opacity) * eased
    )
}

data class VfxOverlayItem(
    val id: String = "vfx_${UUID.randomUUID().toString().take(6)}",
    val effectType: VfxEffectType = VfxEffectType.GLOW_FLASH,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.2f,
    val radiusFraction: Float = 0.24f,
    val colorHex: String = "#FFD43B",
    val intensity: Float = 0.85f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("effectType", effectType.name)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("radiusFraction", radiusFraction.toDouble())
        .put("colorHex", colorHex)
        .put("intensity", intensity.toDouble())
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): VfxOverlayItem = VfxOverlayItem(
            id = obj.optString("id", "vfx_${UUID.randomUUID().toString().take(6)}"),
            effectType = VfxEffectType.fromString(obj.optString("effectType", "GLOW_FLASH")),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 600L).coerceAtLeast(0L),
            xFraction = obj.optDouble("xFraction", 0.5).toFloat().coerceIn(0.02f, 0.98f),
            yFraction = obj.optDouble("yFraction", 0.2).toFloat().coerceIn(0.02f, 0.98f),
            radiusFraction = obj.optDouble("radiusFraction", 0.24).toFloat().coerceIn(0.06f, 0.85f),
            colorHex = obj.optString("colorHex", "#FFD43B"),
            intensity = obj.optDouble("intensity", 0.85).toFloat().coerceIn(0.1f, 1.0f),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
    }
}

enum class AspectRatioPreset(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    ORIGINAL("Original", 0, 0),
    PORTRAIT_9_16("9:16 Vertical", 9, 16),
    LANDSCAPE_16_9("16:9 Widescreen", 16, 9),
    SQUARE_1_1("1:1 Square", 1, 1);

    companion object {
        fun fromString(raw: String?): AspectRatioPreset {
            val v = raw?.trim()?.uppercase().orEmpty()
            return when (v) {
                "9:16", "PORTRAIT_9_16", "VERTICAL" -> PORTRAIT_9_16
                "16:9", "LANDSCAPE_16_9", "WIDESCREEN", "HORIZONTAL" -> LANDSCAPE_16_9
                "1:1", "SQUARE_1_1", "SQUARE" -> SQUARE_1_1
                else -> entries.firstOrNull { it.name == v } ?: ORIGINAL
            }
        }
    }
}

enum class ColorFilterPreset(
    val label: String,
    val redScale: Float = 1f,
    val greenScale: Float = 1f,
    val blueScale: Float = 1f,
    val contrastDelta: Float = 0f,
    val saturationDelta: Float = 0f
) {
    NONE("Natural / Original"),
    CINEMATIC_WARM("Cinematic Warm", redScale = 1.12f, greenScale = 1.02f, blueScale = 0.88f, contrastDelta = 0.14f, saturationDelta = 12f),
    COOL_TEAL("Cool Teal", redScale = 0.90f, greenScale = 1.04f, blueScale = 1.15f, contrastDelta = 0.12f, saturationDelta = 8f),
    VINTAGE_FILM("Vintage Film", redScale = 1.08f, greenScale = 0.98f, blueScale = 0.84f, contrastDelta = -0.05f, saturationDelta = -22f),
    HIGH_CONTRAST_BW("B&W Cinema", redScale = 1f, greenScale = 1f, blueScale = 1f, contrastDelta = 0.25f, saturationDelta = -100f),
    VIBRANT_POP("Vibrant Pop", redScale = 1.03f, greenScale = 1.03f, blueScale = 1.04f, contrastDelta = 0.16f, saturationDelta = 28f),
    TEAL_ORANGE_CINEMA("Teal & Orange Cinema", redScale = 1.14f, greenScale = 1.01f, blueScale = 0.85f, contrastDelta = 0.20f, saturationDelta = 16f),
    MOODY_DOC("Moody Documentary", redScale = 0.96f, greenScale = 0.98f, blueScale = 1.05f, contrastDelta = 0.18f, saturationDelta = -18f),
    CLEAN_PODCAST("Clean Podcast Studio", redScale = 1.04f, greenScale = 1.02f, blueScale = 1.00f, contrastDelta = 0.08f, saturationDelta = 6f),
    CYBER_NIGHT("Cyber Night Neon", redScale = 0.90f, greenScale = 0.96f, blueScale = 1.18f, contrastDelta = 0.22f, saturationDelta = 24f),
    MATTE_FADE("Editorial Matte Fade", redScale = 1.05f, greenScale = 1.01f, blueScale = 0.94f, contrastDelta = -0.10f, saturationDelta = -14f);

    companion object {
        fun fromString(raw: String?): ColorFilterPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: when (raw?.trim()?.uppercase()) {
                    "TEAL_ORANGE", "BLOCKBUSTER", "CINEMA" -> TEAL_ORANGE_CINEMA
                    "MOODY", "DOCUMENTARY", "DOC" -> MOODY_DOC
                    "PODCAST", "STUDIO", "CLEAN" -> CLEAN_PODCAST
                    "CYBER", "NIGHT", "NEON" -> CYBER_NIGHT
                    "MATTE", "FADE", "EDITORIAL" -> MATTE_FADE
                    else -> NONE
                }
    }
}

enum class TimelineAnchorSpace {
    SOURCE_TIME,
    OUTPUT_TIME;

    companion object {
        fun fromString(raw: String?): TimelineAnchorSpace =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SOURCE_TIME
    }
}

data class VideoSourceClip(
    val id: String = UUID.randomUUID().toString().take(8),
    val fileName: String,
    val filePath: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int = 0,
    val hasAudio: Boolean = true,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("fileName", fileName)
        .put("filePath", filePath)
        .put("durationMs", durationMs)
        .put("width", width)
        .put("height", height)
        .put("rotationDegrees", rotationDegrees)
        .put("hasAudio", hasAudio)
        .put("trimStartMs", trimStartMs)
        .put("trimEndMs", trimEndMs)

    companion object {
        fun fromJson(obj: JSONObject): VideoSourceClip {
            val dur = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
            return VideoSourceClip(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                fileName = obj.optString("fileName", "video.mp4"),
                filePath = obj.optString("filePath", ""),
                durationMs = dur,
                width = obj.optInt("width", 1080),
                height = obj.optInt("height", 1920),
                rotationDegrees = obj.optInt("rotationDegrees", 0),
                hasAudio = obj.optBoolean("hasAudio", true),
                trimStartMs = obj.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                trimEndMs = obj.optLong("trimEndMs", dur).coerceAtLeast(0L)
            )
        }
    }
}

data class CutRange(
    val id: String = "cut_${UUID.randomUUID().toString().take(6)}",
    val startMs: Long,
    val endMs: Long,
    val reason: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("reason", reason)

    companion object {
        fun fromJson(obj: JSONObject): CutRange = CutRange(
            id = obj.optString("id", "cut_${UUID.randomUUID().toString().take(6)}"),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
            reason = obj.optString("reason", "")
        )
    }
}

data class SpeedSegment(
    val id: String = "spd_${UUID.randomUUID().toString().take(6)}",
    val startMs: Long,
    val endMs: Long,
    val speed: Float = 1.0f
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("speed", speed.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): SpeedSegment = SpeedSegment(
            id = obj.optString("id", "spd_${UUID.randomUUID().toString().take(6)}"),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
            speed = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4.0f)
        )
    }
}

data class SubtitleWordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("word", word)
        .put("startMs", startMs)
        .put("endMs", endMs)

    companion object {
        fun fromJson(obj: JSONObject): SubtitleWordTiming? {
            val w = obj.optString("word", "").trim()
            if (w.isEmpty()) return null
            val s = obj.optLong("startMs", 0L).coerceAtLeast(0L)
            val e = max(s + 30L, obj.optLong("endMs", s + 150L))
            return SubtitleWordTiming(word = w, startMs = s, endMs = e)
        }
    }
}

data class SubtitleSegment(
    val id: String = "sub_${UUID.randomUUID().toString().take(6)}",
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val highlightWord: String = "",
    val yFraction: Float = 0.84f,
    val fontScale: Float = 1.0f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val words: List<SubtitleWordTiming> = emptyList(),
    val animation: AnimationPreset = AnimationPreset.POP,
    val accentColorHex: String = "#00E5A3",
    val highlightColorHex: String = "#FFD43B",
    val styleOverride: SubtitleStylePreset? = null,
    val speakerLabel: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("text", text)
        .put("highlightWord", highlightWord)
        .put("yFraction", yFraction.toDouble())
        .put("fontScale", fontScale.toDouble())
        .put("anchorSpace", anchorSpace.name)
        .put("words", JSONArray().apply { words.forEach { put(it.toJson()) } })
        .put("animation", animation.name)
        .put("accentColorHex", accentColorHex)
        .put("highlightColorHex", highlightColorHex)
        .put("styleOverride", styleOverride?.name ?: JSONObject.NULL)
        .put("speakerLabel", speakerLabel)

    companion object {
        fun fromJson(obj: JSONObject): SubtitleSegment {
            val wordsArr = obj.optJSONArray("words")
            val parsedWords = buildList {
                if (wordsArr != null) {
                    for (i in 0 until wordsArr.length()) {
                        wordsArr.optJSONObject(i)?.let { SubtitleWordTiming.fromJson(it)?.let(::add) }
                    }
                }
            }
            val overrideRaw = obj.optString("styleOverride", "").takeIf { it.isNotBlank() && it != "null" }
            return SubtitleSegment(
                id = obj.optString("id", "sub_${UUID.randomUUID().toString().take(6)}"),
                startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
                text = obj.optString("text", ""),
                highlightWord = obj.optString("highlightWord", ""),
                yFraction = obj.optDouble("yFraction", 0.84).toFloat().coerceIn(0.1f, 0.95f),
                fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.6f, 2.0f),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME")),
                words = parsedWords,
                animation = AnimationPreset.fromString(obj.optString("animation", "POP")),
                accentColorHex = obj.optString("accentColorHex", "#00E5A3"),
                highlightColorHex = obj.optString("highlightColorHex", "#FFD43B"),
                styleOverride = overrideRaw?.let { SubtitleStylePreset.fromString(it) },
                speakerLabel = obj.optString("speakerLabel", "")
            )
        }
    }
}

enum class ImageFramePreset(val label: String, val targetAspectRatio: Float?) {
    ORIGINAL("Original Aspect Ratio", null),
    PORTRAIT_4_5("Portrait Editorial Card (4:5)", 4f / 5f),
    PORTRAIT_3_4("Tall Portrait Card (3:4)", 3f / 4f),
    STORY_9_16("Vertical Poster Card (9:16)", 9f / 16f),
    SQUARE_1_1("Square Card (1:1)", 1f),
    LANDSCAPE_16_9("Widescreen Cinema Card (16:9)", 16f / 9f),
    CIRCLE("Circle Avatar Crop", 1f),
    ICON_BADGE("Rounded Brand Icon Tile", 1f),
    POLAROID("Polaroid Frame with Caption", 1f);

    companion object {
        fun fromString(raw: String?): ImageFramePreset {
            val clean = raw?.trim()?.uppercase()?.replace('-', '_')?.replace(':', '_') ?: return ORIGINAL
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "4_5", "PORTRAIT", "VERTICAL", "VERTICAL_CARD" -> PORTRAIT_4_5
                    "3_4", "TALL_PORTRAIT" -> PORTRAIT_3_4
                    "9_16", "STORY", "REEL", "POSTER" -> STORY_9_16
                    "1_1", "SQUARE", "ROUNDED_SQUARE" -> SQUARE_1_1
                    "16_9", "LANDSCAPE", "WIDE", "CINEMA" -> LANDSCAPE_16_9
                    "AVATAR", "ROUND", "CIRCLE_CROP" -> CIRCLE
                    "ICON", "LOGO", "LOGO_BADGE", "SQUIRCLE", "BRAND_BADGE", "BRAND_ICON" -> ICON_BADGE
                    "PHOTO", "INSTANT", "MEMORY", "POLAROID_CARD" -> POLAROID
                    else -> ORIGINAL
                }
        }
    }
}

enum class ImageFitMode(val label: String) {
    CENTER_CROP("Center Crop (Fill Frame)"),
    FIT_CENTER("Fit Inside Frame (No Crop)");

    companion object {
        fun fromString(raw: String?): ImageFitMode {
            val clean = raw?.trim()?.uppercase() ?: return CENTER_CROP
            return when (clean) {
                "FIT_CENTER", "FIT", "CONTAIN", "INSIDE" -> FIT_CENTER
                else -> CENTER_CROP
            }
        }
    }
}

data class ImageOverlayItem(
    val id: String = "img_${UUID.randomUUID().toString().take(6)}",
    val assetId: String = "",
    val imagePath: String,
    val label: String = "",
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.25f,
    val widthFraction: Float = 0.28f,
    val opacity: Float = 1.0f,
    val animation: AnimationPreset = AnimationPreset.POP,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val rotationDegrees: Float = 0f,
    val cornerRadiusFraction: Float = 0.08f,
    val keyframes: List<OverlayKeyframe> = emptyList(),
    val borderHex: String = "",
    val borderWidthFraction: Float = 0f,
    val circleCrop: Boolean = false,
    val kenBurnsEnabled: Boolean = false,
    val shadowEnabled: Boolean = true,
    val depthLayer: OverlayDepthLayer = OverlayDepthLayer.FOREGROUND,
    val framePreset: ImageFramePreset = ImageFramePreset.ORIGINAL,
    val fitMode: ImageFitMode = ImageFitMode.CENTER_CROP,
    val frameColorHex: String = "",
    val paddingFraction: Float = 0f
) {
    val effectiveFramePreset: ImageFramePreset
        get() = if (framePreset == ImageFramePreset.ORIGINAL && circleCrop) ImageFramePreset.CIRCLE else framePreset

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("assetId", assetId)
        .put("imagePath", imagePath)
        .put("label", label)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("widthFraction", widthFraction.toDouble())
        .put("opacity", opacity.toDouble())
        .put("animation", animation.name)
        .put("anchorSpace", anchorSpace.name)
        .put("rotationDegrees", rotationDegrees.toDouble())
        .put("cornerRadiusFraction", cornerRadiusFraction.toDouble())
        .put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })
        .put("borderHex", borderHex)
        .put("borderWidthFraction", borderWidthFraction.toDouble())
        .put("circleCrop", circleCrop)
        .put("kenBurnsEnabled", kenBurnsEnabled)
        .put("shadowEnabled", shadowEnabled)
        .put("depthLayer", depthLayer.name)
        .put("framePreset", framePreset.name)
        .put("fitMode", fitMode.name)
        .put("frameColorHex", frameColorHex)
        .put("paddingFraction", paddingFraction.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): ImageOverlayItem {
            val circle = obj.optBoolean("circleCrop", obj.optBoolean("circle_crop", false))
            val rawFrame = obj.optString("framePreset", obj.optString("frame_preset", if (circle) "CIRCLE" else "ORIGINAL"))
            val parsedFrame = ImageFramePreset.fromString(rawFrame)
            val defaultFit = if (parsedFrame == ImageFramePreset.ICON_BADGE) "FIT_CENTER" else "CENTER_CROP"
            return ImageOverlayItem(
                id = obj.optString("id", "img_${UUID.randomUUID().toString().take(6)}"),
                assetId = obj.optString("assetId", ""),
                imagePath = obj.optString("imagePath", ""),
                label = obj.optString("label", ""),
                startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
                xFraction = obj.optDouble("xFraction", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                yFraction = obj.optDouble("yFraction", 0.25).toFloat().coerceIn(0.05f, 0.95f),
                widthFraction = obj.optDouble("widthFraction", 0.28).toFloat().coerceIn(0.08f, 0.9f),
                opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0.1f, 1.0f),
                animation = AnimationPreset.fromString(obj.optString("animation", "POP")),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME")),
                rotationDegrees = obj.optDouble("rotationDegrees", 0.0).toFloat().coerceIn(-180f, 180f),
                cornerRadiusFraction = obj.optDouble("cornerRadiusFraction", 0.08).toFloat().coerceIn(0f, 0.5f),
                keyframes = OverlayKeyframe.parseList(obj.optJSONArray("keyframes")),
                borderHex = obj.optString("borderHex", obj.optString("border_hex", "")).trim(),
                borderWidthFraction = obj.optDouble("borderWidthFraction", obj.optDouble("border_width_fraction", 0.0)).toFloat().coerceIn(0f, 0.05f),
                circleCrop = circle || parsedFrame == ImageFramePreset.CIRCLE,
                kenBurnsEnabled = obj.optBoolean("kenBurnsEnabled", obj.optBoolean("ken_burns_enabled", false)),
                shadowEnabled = obj.optBoolean("shadowEnabled", obj.optBoolean("shadow_enabled", true)),
                depthLayer = OverlayDepthLayer.fromString(obj.optString("depthLayer", obj.optString("depth_layer", "FOREGROUND"))),
                framePreset = parsedFrame,
                fitMode = ImageFitMode.fromString(obj.optString("fitMode", obj.optString("fit_mode", defaultFit))),
                frameColorHex = obj.optString("frameColorHex", obj.optString("frame_color_hex", "")).trim(),
                paddingFraction = obj.optDouble("paddingFraction", obj.optDouble("padding_fraction", if (parsedFrame == ImageFramePreset.ICON_BADGE) 0.14 else 0.0)).toFloat().coerceIn(0f, 0.35f)
            )
        }
    }
}

data class TextCalloutItem(
    val id: String = "txt_${UUID.randomUUID().toString().take(6)}",
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.16f,
    val style: String = "BADGE",
    val accentColorHex: String = "#00C896",
    val animation: AnimationPreset = AnimationPreset.SLIDE_DOWN,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val subtitle: String = "",
    val iconId: String = "",
    val iconColorHex: String = "",
    val badgeNumber: String = "",
    val scale: Float = 1.0f,
    val pointerDirection: String = "DOWN",
    val keyframes: List<OverlayKeyframe> = emptyList(),
    val stampType: CalloutStateStamp = CalloutStateStamp.NONE,
    val stampDelayMs: Long = 1200L,
    val stampAtMs: Long? = null,
    val stampColorHex: String = "#FF4757",
    val dimOnStamp: Boolean = true,
    val depthLayer: OverlayDepthLayer = OverlayDepthLayer.FOREGROUND,
    val rotationDegrees: Float = 0f,
    val stopMotionBoil: Boolean = false
) {
    val frameStyle: CalloutFrameStyle get() = CalloutFrameStyle.fromString(style)

    fun resolvedStampTimeMs(): Long = stampAtMs ?: (startMs + stampDelayMs.coerceAtLeast(150L))

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("text", text)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("style", style)
        .put("accentColorHex", accentColorHex)
        .put("animation", animation.name)
        .put("anchorSpace", anchorSpace.name)
        .put("subtitle", subtitle)
        .put("iconId", iconId)
        .put("iconColorHex", iconColorHex)
        .put("badgeNumber", badgeNumber)
        .put("scale", scale.toDouble())
        .put("pointerDirection", pointerDirection)
        .put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })
        .put("stampType", stampType.name)
        .put("stampDelayMs", stampDelayMs)
        .put("stampAtMs", stampAtMs ?: JSONObject.NULL)
        .put("stampColorHex", stampColorHex)
        .put("dimOnStamp", dimOnStamp)
        .put("depthLayer", depthLayer.name)
        .put("rotationDegrees", rotationDegrees.toDouble())
        .put("stopMotionBoil", stopMotionBoil)

    companion object {
        fun fromJson(obj: JSONObject): TextCalloutItem = TextCalloutItem(
            id = obj.optString("id", "txt_${UUID.randomUUID().toString().take(6)}"),
            text = obj.optString("text", ""),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
            xFraction = obj.optDouble("xFraction", 0.5).toFloat().coerceIn(0.08f, 0.92f),
            yFraction = obj.optDouble("yFraction", 0.16).toFloat().coerceIn(0.06f, 0.94f),
            style = obj.optString("style", "BADGE"),
            accentColorHex = obj.optString("accentColorHex", "#00C896"),
            animation = AnimationPreset.fromString(obj.optString("animation", "SLIDE_DOWN")),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME")),
            subtitle = obj.optString("subtitle", ""),
            iconId = obj.optString("iconId", ""),
            iconColorHex = obj.optString("iconColorHex", ""),
            badgeNumber = obj.optString("badgeNumber", ""),
            scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.55f, 2.0f),
            pointerDirection = obj.optString("pointerDirection", "DOWN"),
            keyframes = OverlayKeyframe.parseList(obj.optJSONArray("keyframes")),
            stampType = CalloutStateStamp.fromString(obj.optString("stampType", "NONE")),
            stampDelayMs = obj.optLong("stampDelayMs", 1200L).coerceIn(150L, 12000L),
            stampAtMs = if (obj.isNull("stampAtMs")) null else obj.optLong("stampAtMs", 0L).takeIf { it > 0L },
            stampColorHex = obj.optString("stampColorHex", "#FF4757"),
            dimOnStamp = obj.optBoolean("dimOnStamp", true),
            depthLayer = OverlayDepthLayer.fromString(obj.optString("depthLayer", obj.optString("depth_layer", "FOREGROUND"))),
            rotationDegrees = obj.optDouble("rotationDegrees", obj.optDouble("rotation_degrees", 0.0)).toFloat().coerceIn(-35f, 35f),
            stopMotionBoil = obj.optBoolean("stopMotionBoil", obj.optBoolean("stop_motion_boil", false))
        )
    }
}

data class IconOverlayItem(
    val id: String = "ico_${UUID.randomUUID().toString().take(6)}",
    val iconId: String,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.82f,
    val yFraction: Float = 0.18f,
    val sizeFraction: Float = 0.13f,
    val accentColorHex: String = "#00E5A3",
    val iconColorHex: String = "#FFFFFF",
    val backdropShape: IconBackdropShape = IconBackdropShape.CIRCLE,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1.0f,
    val animation: AnimationPreset = AnimationPreset.BOUNCE,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val keyframes: List<OverlayKeyframe> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("iconId", iconId)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("sizeFraction", sizeFraction.toDouble())
        .put("accentColorHex", accentColorHex)
        .put("iconColorHex", iconColorHex)
        .put("backdropShape", backdropShape.name)
        .put("rotationDegrees", rotationDegrees.toDouble())
        .put("opacity", opacity.toDouble())
        .put("animation", animation.name)
        .put("anchorSpace", anchorSpace.name)
        .put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(obj: JSONObject): IconOverlayItem? {
            val iconId = obj.optString("iconId", "").trim()
            if (iconId.isEmpty()) return null
            return IconOverlayItem(
                id = obj.optString("id", "ico_${UUID.randomUUID().toString().take(6)}"),
                iconId = iconId,
                startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
                xFraction = obj.optDouble("xFraction", 0.82).toFloat().coerceIn(0.06f, 0.94f),
                yFraction = obj.optDouble("yFraction", 0.18).toFloat().coerceIn(0.06f, 0.94f),
                sizeFraction = obj.optDouble("sizeFraction", 0.13).toFloat().coerceIn(0.05f, 0.45f),
                accentColorHex = obj.optString("accentColorHex", "#00E5A3"),
                iconColorHex = obj.optString("iconColorHex", "#FFFFFF"),
                backdropShape = IconBackdropShape.fromString(obj.optString("backdropShape", "CIRCLE")),
                rotationDegrees = obj.optDouble("rotationDegrees", 0.0).toFloat().coerceIn(-180f, 180f),
                opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0.1f, 1.0f),
                animation = AnimationPreset.fromString(obj.optString("animation", "BOUNCE")),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME")),
                keyframes = OverlayKeyframe.parseList(obj.optJSONArray("keyframes"))
            )
        }
    }
}

data class ProgressBarConfig(
    val enabled: Boolean = false,
    val position: String = "BOTTOM", // TOP or BOTTOM
    val colorHex: String = "#00E5A3",
    val heightFraction: Float = 0.006f,
    val autoSyncColor: Boolean = true,
    val segmentedChapters: Int = 0,
    val showStepLabel: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("position", position)
        .put("colorHex", colorHex)
        .put("heightFraction", heightFraction.toDouble())
        .put("autoSyncColor", autoSyncColor)
        .put("segmentedChapters", segmentedChapters)
        .put("showStepLabel", showStepLabel)

    companion object {
        fun fromJson(obj: JSONObject?): ProgressBarConfig {
            if (obj == null) return ProgressBarConfig()
            return ProgressBarConfig(
                enabled = obj.optBoolean("enabled", false),
                position = obj.optString("position", "BOTTOM").uppercase().let { if (it == "TOP") "TOP" else "BOTTOM" },
                colorHex = obj.optString("colorHex", "#00E5A3"),
                heightFraction = obj.optDouble("heightFraction", 0.006).toFloat().coerceIn(0.002f, 0.02f),
                autoSyncColor = obj.optBoolean("autoSyncColor", true),
                segmentedChapters = obj.optInt("segmentedChapters", obj.optInt("segmented_chapters", 0)).let { if (it in 2..12) it else 0 },
                showStepLabel = obj.optBoolean("showStepLabel", obj.optBoolean("show_step_label", false))
            )
        }
    }
}

data class ColorGradeSpec(
    val preset: ColorFilterPreset = ColorFilterPreset.NONE,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f
) {
    fun isNeutral(): Boolean =
        preset == ColorFilterPreset.NONE &&
            brightness in -0.02f..0.02f &&
            contrast in 0.98f..1.02f &&
            saturation in 0.98f..1.02f

    fun toJson(): JSONObject = JSONObject()
        .put("preset", preset.name)
        .put("brightness", brightness.toDouble())
        .put("contrast", contrast.toDouble())
        .put("saturation", saturation.toDouble())

    companion object {
        fun fromJson(obj: JSONObject?): ColorGradeSpec {
            if (obj == null) return ColorGradeSpec()
            return ColorGradeSpec(
                preset = ColorFilterPreset.fromString(obj.optString("preset", "NONE")),
                brightness = obj.optDouble("brightness", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                contrast = obj.optDouble("contrast", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                saturation = obj.optDouble("saturation", 1.0).toFloat().coerceIn(0.0f, 2.0f)
            )
        }
    }
}

data class AudioMixConfig(
    val originalVolume: Float = 1.0f,
    val musicAssetId: String? = null,
    val musicFilePath: String? = null,
    val musicTitle: String = "",
    val musicVolume: Float = 0.35f,
    val musicStartOffsetMs: Long = 0L,
    val autoDuckOnSpeech: Boolean = true,
    val fadeInMs: Long = 500L,
    val fadeOutMs: Long = 800L
) {
    fun toJson(): JSONObject = JSONObject()
        .put("originalVolume", originalVolume.toDouble())
        .put("musicAssetId", musicAssetId ?: JSONObject.NULL)
        .put("musicFilePath", musicFilePath ?: JSONObject.NULL)
        .put("musicTitle", musicTitle)
        .put("musicVolume", musicVolume.toDouble())
        .put("musicStartOffsetMs", musicStartOffsetMs)
        .put("autoDuckOnSpeech", autoDuckOnSpeech)
        .put("fadeInMs", fadeInMs)
        .put("fadeOutMs", fadeOutMs)

    companion object {
        fun fromJson(obj: JSONObject?): AudioMixConfig {
            if (obj == null) return AudioMixConfig()
            return AudioMixConfig(
                originalVolume = obj.optDouble("originalVolume", 1.0).toFloat().coerceIn(0f, 2.0f),
                musicAssetId = obj.optString("musicAssetId", "").takeIf { it.isNotBlank() && it != "null" },
                musicFilePath = obj.optString("musicFilePath", "").takeIf { it.isNotBlank() && it != "null" },
                musicTitle = obj.optString("musicTitle", ""),
                musicVolume = obj.optDouble("musicVolume", 0.35).toFloat().coerceIn(0f, 1.5f),
                musicStartOffsetMs = obj.optLong("musicStartOffsetMs", 0L).coerceAtLeast(0L),
                autoDuckOnSpeech = obj.optBoolean("autoDuckOnSpeech", true),
                fadeInMs = obj.optLong("fadeInMs", 500L).coerceIn(0L, 5000L),
                fadeOutMs = obj.optLong("fadeOutMs", 800L).coerceIn(0L, 5000L)
            )
        }
    }
}

data class TimelineSegmentSlice(
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val speed: Float,
    val outputStartMs: Long,
    val outputEndMs: Long,
    val isFreezeFrame: Boolean = false,
    val freezeFrame: FreezeFrameSegment? = null
) {
    val sourceDurationMs: Long get() = max(0L, sourceEndMs - sourceStartMs)
    val outputDurationMs: Long get() = max(0L, outputEndMs - outputStartMs)
}

data class ResolvedInterval(
    val startMs: Long,
    val endMs: Long
)

data class VideoTimelineProject(
    val projectId: String,
    val conversationId: String,
    val sourceClip: VideoSourceClip? = null,
    val cuts: List<CutRange> = emptyList(),
    val speedSegments: List<SpeedSegment> = emptyList(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val exportResolution: String = "1080p",
    val subtitleStyle: SubtitleStylePreset = SubtitleStylePreset.VAZIRMATN_BOX,
    val subtitles: List<SubtitleSegment> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val textCallouts: List<TextCalloutItem> = emptyList(),
    val iconOverlays: List<IconOverlayItem> = emptyList(),
    val vfxOverlays: List<VfxOverlayItem> = emptyList(),
    val sfxCues: List<SfxCueItem> = emptyList(),
    val colorTheme: VideoColorThemePreset = VideoColorThemePreset.NONE,
    val cameraMoves: List<CameraMoveItem> = emptyList(),
    val transitions: List<TransitionCueItem> = emptyList(),
    val counters: List<AnimatedCounterItem> = emptyList(),
    val charts: List<AnimatedChartItem> = emptyList(),
    val shapes: List<DrawOnShapeItem> = emptyList(),
    val kineticTexts: List<KineticTextItem> = emptyList(),
    val progressBar: ProgressBarConfig = ProgressBarConfig(),
    val colorGrade: ColorGradeSpec = ColorGradeSpec(),
    val audioMix: AudioMixConfig = AudioMixConfig(),
    val autoReframe: AutoReframeConfig = AutoReframeConfig(),
    val reframeKeyframes: List<ReframeKeyframe> = emptyList(),
    val entityMemory: VideoEntityMemory = VideoEntityMemory(),
    val knownFaceBoxes: List<TimedFaceBox> = emptyList(),
    val agentVersion: String = VIDEO_AGENT_VERSION,
    val contentKind: VideoContentKind = VideoContentKind.AUTO,
    val sceneModeSegments: List<SceneModeSegment> = emptyList(),
    val freezeFrames: List<FreezeFrameSegment> = emptyList(),
    val spotlights: List<SpotlightOverlayItem> = emptyList(),
    val lastRenderedPath: String? = null,
    val lastRenderedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun buildPlaybackSlices(): List<TimelineSegmentSlice> {
        val clip = sourceClip ?: return emptyList()
        val trimStart = clip.trimStartMs.coerceIn(0L, clip.durationMs)
        val trimEnd = clip.trimEndMs.coerceIn(trimStart, clip.durationMs)
        if (trimEnd <= trimStart) return emptyList()

        val mergedCuts = cuts
            .mapNotNull { cut ->
                val s = max(trimStart, cut.startMs)
                val e = min(trimEnd, cut.endMs)
                if (e - s >= 50L) s to e else null
            }
            .sortedBy { it.first }
            .fold(mutableListOf<Pair<Long, Long>>()) { acc, cur ->
                val last = acc.lastOrNull()
                if (last != null && cur.first <= last.second) {
                    acc[acc.lastIndex] = last.first to max(last.second, cur.second)
                } else {
                    acc += cur
                }
                acc
            }

        val keptRanges = mutableListOf<Pair<Long, Long>>()
        var cursor = trimStart
        for ((cutStart, cutEnd) in mergedCuts) {
            if (cutStart > cursor) keptRanges += cursor to cutStart
            cursor = max(cursor, cutEnd)
        }
        if (trimEnd > cursor) keptRanges += cursor to trimEnd
        if (keptRanges.isEmpty()) return emptyList()

        val boundaries = sortedSetOf<Long>()
        keptRanges.forEach { (s, e) ->
            boundaries += s
            boundaries += e
        }
        speedSegments.forEach { spd ->
            val s = spd.startMs.coerceIn(trimStart, trimEnd)
            val e = spd.endMs.coerceIn(trimStart, trimEnd)
            if (e > s) {
                boundaries += s
                boundaries += e
            }
        }

        val activeFreezes = freezeFrames
            .filter { it.atMs in trimStart..trimEnd && it.durationMs >= 450L }
            .sortedBy { it.atMs }
            .fold(mutableListOf<FreezeFrameSegment>()) { acc, ff ->
                val last = acc.lastOrNull()
                if (last == null || ff.atMs - last.atMs >= 80L) acc += ff
                acc
            }
        val emittedFreezeIds = mutableSetOf<String>()

        val rawSlices = mutableListOf<TimelineSegmentSlice>()
        var outputCursor = 0L
        for ((keptStart, keptEnd) in keptRanges) {
            val localBounds = boundaries.filter { it in keptStart..keptEnd }
            for (i in 0 until localBounds.size - 1) {
                val segStart = localBounds[i]
                val segEnd = localBounds[i + 1]
                if (segEnd - segStart < 30L) continue
                val mid = (segStart + segEnd) / 2L
                val speed = speedSegments.lastOrNull { mid >= it.startMs && mid < it.endMs }
                    ?.speed?.coerceIn(0.25f, 4.0f) ?: 1.0f

                val isLastSubInKeptRange = i == localBounds.lastIndex - 1
                val freezesInSeg = activeFreezes.filter {
                    it.id !in emittedFreezeIds &&
                        it.atMs >= segStart &&
                        if (isLastSubInKeptRange) it.atMs <= segEnd else it.atMs < segEnd
                }
                var subCursor = segStart
                for (ff in freezesInSeg) {
                    if (ff.atMs - subCursor >= 30L) {
                        val outDur = ((ff.atMs - subCursor) / speed).roundToLong().coerceAtLeast(30L)
                        val outEnd = outputCursor + outDur
                        rawSlices += TimelineSegmentSlice(
                            sourceStartMs = subCursor,
                            sourceEndMs = ff.atMs,
                            speed = speed,
                            outputStartMs = outputCursor,
                            outputEndMs = outEnd
                        )
                        outputCursor = outEnd
                    }
                    val freezeDur = ff.durationMs.coerceIn(450L, 6500L)
                    val freezeOutEnd = outputCursor + freezeDur
                    rawSlices += TimelineSegmentSlice(
                        sourceStartMs = ff.atMs,
                        sourceEndMs = ff.atMs,
                        speed = 1.0f,
                        outputStartMs = outputCursor,
                        outputEndMs = freezeOutEnd,
                        isFreezeFrame = true,
                        freezeFrame = ff
                    )
                    outputCursor = freezeOutEnd
                    emittedFreezeIds += ff.id
                    subCursor = ff.atMs
                }
                if (segEnd - subCursor >= 30L) {
                    val outDur = ((segEnd - subCursor) / speed).roundToLong().coerceAtLeast(30L)
                    val outEnd = outputCursor + outDur
                    rawSlices += TimelineSegmentSlice(
                        sourceStartMs = subCursor,
                        sourceEndMs = segEnd,
                        speed = speed,
                        outputStartMs = outputCursor,
                        outputEndMs = outEnd
                    )
                    outputCursor = outEnd
                }
            }
        }
        return rawSlices
    }

    fun findFreezeOutputWindow(freezeId: String): ResolvedInterval? {
        val slice = buildPlaybackSlices().firstOrNull { it.isFreezeFrame && it.freezeFrame?.id == freezeId }
            ?: return null
        return ResolvedInterval(slice.outputStartMs, slice.outputEndMs)
    }

    fun pauseFreezeOutputWindows(slices: List<TimelineSegmentSlice> = buildPlaybackSlices()): List<ResolvedInterval> =
        slices.filter {
            it.isFreezeFrame && (it.freezeFrame?.audioMode ?: FreezeAudioMode.PAUSE_AUDIO) == FreezeAudioMode.PAUSE_AUDIO
        }.map { ResolvedInterval(it.outputStartMs, it.outputEndMs) }

    fun hasAnyBehindSubjectOverlay(): Boolean =
        kineticTexts.any { it.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            textCallouts.any { it.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            imageOverlays.any { it.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT } ||
            shapes.any { it.depthLayer == OverlayDepthLayer.BEHIND_SUBJECT }

    fun computeOutputDurationMs(): Long = buildPlaybackSlices().lastOrNull()?.outputEndMs ?: 0L

    fun mapSourceIntervalToOutput(
        sourceStartMs: Long,
        sourceEndMs: Long,
        slices: List<TimelineSegmentSlice> = buildPlaybackSlices()
    ): ResolvedInterval? {
        if (sourceEndMs <= sourceStartMs || slices.isEmpty()) return null
        var mappedStart: Long? = null
        var mappedEnd: Long? = null
        for (slice in slices) {
            val overlapStart = max(sourceStartMs, slice.sourceStartMs)
            val overlapEnd = min(sourceEndMs, slice.sourceEndMs)
            if (overlapEnd > overlapStart) {
                val localOutStart = slice.outputStartMs + ((overlapStart - slice.sourceStartMs) / slice.speed).roundToLong()
                val localOutEnd = slice.outputStartMs + ((overlapEnd - slice.sourceStartMs) / slice.speed).roundToLong()
                mappedStart = if (mappedStart == null) localOutStart else min(mappedStart, localOutStart)
                mappedEnd = if (mappedEnd == null) localOutEnd else max(mappedEnd, localOutEnd)
            }
        }
        val s = mappedStart ?: return null
        val e = mappedEnd ?: return null
        return if (e > s + 40L) ResolvedInterval(s, e) else null
    }

    fun resolveInterval(
        startMs: Long,
        endMs: Long,
        anchorSpace: TimelineAnchorSpace,
        slices: List<TimelineSegmentSlice> = buildPlaybackSlices()
    ): ResolvedInterval? {
        val outputDur = slices.lastOrNull()?.outputEndMs ?: 0L
        if (outputDur <= 0L) return null
        return when (anchorSpace) {
            TimelineAnchorSpace.OUTPUT_TIME -> {
                val s = startMs.coerceIn(0L, outputDur)
                val e = endMs.coerceIn(0L, outputDur)
                if (e > s + 40L) ResolvedInterval(s, e) else null
            }
            TimelineAnchorSpace.SOURCE_TIME -> mapSourceIntervalToOutput(startMs, endMs, slices)
        }
    }

    /**
     * Inverse maps an output timeline timestamp (ms) back to the exact source clip timestamp (ms),
     * correctly honoring trims, cuts, and speed segments.
     */
    fun mapOutputMsToSourceMs(
        outputMs: Long,
        slices: List<TimelineSegmentSlice> = buildPlaybackSlices()
    ): Long? {
        if (slices.isEmpty()) return null
        val maxSrc = sourceClip?.durationMs?.coerceAtLeast(1L) ?: return null
        val totalOut = slices.last().outputEndMs
        val clamped = outputMs.coerceIn(0L, max(0L, totalOut - 1L))
        val slice = slices.firstOrNull { clamped in it.outputStartMs until it.outputEndMs } ?: slices.last()
        if (slice.isFreezeFrame) {
            return slice.sourceStartMs.coerceIn(0L, maxSrc)
        }
        val localOut = clamped - slice.outputStartMs
        val mapped = slice.sourceStartMs + (localOut * slice.speed).roundToLong()
        return mapped.coerceIn(0L, maxSrc)
    }

    fun resolveOutputDimensions(): Pair<Int, Int> {
        val clip = sourceClip ?: return 1080 to 1920
        val swapped = clip.rotationDegrees == 90 || clip.rotationDegrees == 270
        val srcW = if (swapped) clip.height else clip.width
        val srcH = if (swapped) clip.width else clip.height
        val targetMax = if (exportResolution == "720p") 720 else 1080

        val basePair = when (aspectRatio) {
            AspectRatioPreset.ORIGINAL -> {
                if (srcW <= 0 || srcH <= 0) 1080 to 1920
                else if (srcW <= srcH) {
                    val scale = targetMax.toFloat() / srcW.toFloat()
                    targetMax to makeEven((srcH * scale).roundToLong().toInt())
                } else {
                    val scale = targetMax.toFloat() / srcH.toFloat()
                    makeEven((srcW * scale).roundToLong().toInt()) to targetMax
                }
            }
            AspectRatioPreset.PORTRAIT_9_16 -> {
                val w = if (exportResolution == "720p") 720 else 1080
                w to ((w * 16) / 9)
            }
            AspectRatioPreset.LANDSCAPE_16_9 -> {
                val h = if (exportResolution == "720p") 720 else 1080
                ((h * 16) / 9) to h
            }
            AspectRatioPreset.SQUARE_1_1 -> {
                val side = if (exportResolution == "720p") 720 else 1080
                side to side
            }
        }
        return makeEven(basePair.first) to makeEven(basePair.second)
    }

    private fun makeEven(v: Int): Int {
        val clamped = v.coerceAtLeast(16)
        return if (clamped % 2 == 0) clamped else clamped + 1
    }

    fun toJsonString(): String {
        val root = JSONObject()
            .put("projectId", projectId)
            .put("conversationId", conversationId)
            .put("sourceClip", sourceClip?.toJson() ?: JSONObject.NULL)
            .put("cuts", JSONArray().apply { cuts.forEach { put(it.toJson()) } })
            .put("speedSegments", JSONArray().apply { speedSegments.forEach { put(it.toJson()) } })
            .put("aspectRatio", aspectRatio.name)
            .put("exportResolution", exportResolution)
            .put("subtitleStyle", subtitleStyle.name)
            .put("subtitles", JSONArray().apply { subtitles.forEach { put(it.toJson()) } })
            .put("imageOverlays", JSONArray().apply { imageOverlays.forEach { put(it.toJson()) } })
            .put("textCallouts", JSONArray().apply { textCallouts.forEach { put(it.toJson()) } })
            .put("iconOverlays", JSONArray().apply { iconOverlays.forEach { put(it.toJson()) } })
            .put("vfxOverlays", JSONArray().apply { vfxOverlays.forEach { put(it.toJson()) } })
            .put("sfxCues", JSONArray().apply { sfxCues.forEach { put(it.toJson()) } })
            .put("colorTheme", colorTheme.name)
            .put("cameraMoves", JSONArray().apply { cameraMoves.forEach { put(it.toJson()) } })
            .put("transitions", JSONArray().apply { transitions.forEach { put(it.toJson()) } })
            .put("counters", JSONArray().apply { counters.forEach { put(it.toJson()) } })
            .put("charts", JSONArray().apply { charts.forEach { put(it.toJson()) } })
            .put("shapes", JSONArray().apply { shapes.forEach { put(it.toJson()) } })
            .put("kineticTexts", JSONArray().apply { kineticTexts.forEach { put(it.toJson()) } })
            .put("progressBar", progressBar.toJson())
            .put("colorGrade", colorGrade.toJson())
            .put("audioMix", audioMix.toJson())
            .put("autoReframe", autoReframe.toJson())
            .put("reframeKeyframes", JSONArray().apply { reframeKeyframes.forEach { put(it.toJson()) } })
            .put("entityMemory", entityMemory.toJson())
            .put("knownFaceBoxes", JSONArray().apply { knownFaceBoxes.forEach { put(it.toJson()) } })
            .put("agentVersion", agentVersion)
            .put("contentKind", contentKind.name)
            .put("sceneModeSegments", JSONArray().apply { sceneModeSegments.forEach { put(it.toJson()) } })
            .put("freezeFrames", JSONArray().apply { freezeFrames.forEach { put(it.toJson()) } })
            .put("spotlights", JSONArray().apply { spotlights.forEach { put(it.toJson()) } })
            .put("lastRenderedPath", lastRenderedPath ?: JSONObject.NULL)
            .put("lastRenderedAt", lastRenderedAt ?: JSONObject.NULL)
            .put("updatedAt", updatedAt)
        return root.toString(2)
    }

    companion object {
        fun fromJsonString(raw: String): VideoTimelineProject? {
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
            val sourceObj = root.optJSONObject("sourceClip")
            val cutsArr = root.optJSONArray("cuts") ?: JSONArray()
            val speedsArr = root.optJSONArray("speedSegments") ?: JSONArray()
            val subsArr = root.optJSONArray("subtitles") ?: JSONArray()
            val imgsArr = root.optJSONArray("imageOverlays") ?: JSONArray()
            val txtsArr = root.optJSONArray("textCallouts") ?: JSONArray()
            val iconsArr = root.optJSONArray("iconOverlays") ?: JSONArray()
            val vfxArr = root.optJSONArray("vfxOverlays") ?: JSONArray()
            val sfxArr = root.optJSONArray("sfxCues") ?: JSONArray()
            val camArr = root.optJSONArray("cameraMoves") ?: JSONArray()
            val trnArr = root.optJSONArray("transitions") ?: JSONArray()
            val cntArr = root.optJSONArray("counters") ?: JSONArray()
            val chtArr = root.optJSONArray("charts") ?: JSONArray()
            val shpArr = root.optJSONArray("shapes") ?: JSONArray()
            val kinArr = root.optJSONArray("kineticTexts") ?: JSONArray()

            return VideoTimelineProject(
                projectId = root.optString("projectId", UUID.randomUUID().toString().take(8)),
                conversationId = root.optString("conversationId", ""),
                sourceClip = sourceObj?.let { VideoSourceClip.fromJson(it) },
                cuts = buildList {
                    for (i in 0 until cutsArr.length()) {
                        cutsArr.optJSONObject(i)?.let { add(CutRange.fromJson(it)) }
                    }
                },
                speedSegments = buildList {
                    for (i in 0 until speedsArr.length()) {
                        speedsArr.optJSONObject(i)?.let { add(SpeedSegment.fromJson(it)) }
                    }
                },
                aspectRatio = AspectRatioPreset.fromString(root.optString("aspectRatio", "ORIGINAL")),
                exportResolution = root.optString("exportResolution", "1080p"),
                subtitleStyle = SubtitleStylePreset.fromString(root.optString("subtitleStyle", "VAZIRMATN_BOX")),
                subtitles = buildList {
                    for (i in 0 until subsArr.length()) {
                        subsArr.optJSONObject(i)?.let { add(SubtitleSegment.fromJson(it)) }
                    }
                },
                imageOverlays = buildList {
                    for (i in 0 until imgsArr.length()) {
                        imgsArr.optJSONObject(i)?.let { add(ImageOverlayItem.fromJson(it)) }
                    }
                },
                textCallouts = buildList {
                    for (i in 0 until txtsArr.length()) {
                        txtsArr.optJSONObject(i)?.let { add(TextCalloutItem.fromJson(it)) }
                    }
                },
                iconOverlays = buildList {
                    for (i in 0 until iconsArr.length()) {
                        iconsArr.optJSONObject(i)?.let { IconOverlayItem.fromJson(it)?.let(::add) }
                    }
                },
                vfxOverlays = buildList {
                    for (i in 0 until vfxArr.length()) {
                        vfxArr.optJSONObject(i)?.let { add(VfxOverlayItem.fromJson(it)) }
                    }
                },
                sfxCues = buildList {
                    for (i in 0 until sfxArr.length()) {
                        sfxArr.optJSONObject(i)?.let { add(SfxCueItem.fromJson(it)) }
                    }
                },
                colorTheme = VideoColorThemePreset.fromString(root.optString("colorTheme", "NONE")),
                cameraMoves = buildList {
                    for (i in 0 until camArr.length()) {
                        camArr.optJSONObject(i)?.let { add(CameraMoveItem.fromJson(it)) }
                    }
                },
                transitions = buildList {
                    for (i in 0 until trnArr.length()) {
                        trnArr.optJSONObject(i)?.let { add(TransitionCueItem.fromJson(it)) }
                    }
                },
                counters = buildList {
                    for (i in 0 until cntArr.length()) {
                        cntArr.optJSONObject(i)?.let { add(AnimatedCounterItem.fromJson(it)) }
                    }
                },
                charts = buildList {
                    for (i in 0 until chtArr.length()) {
                        chtArr.optJSONObject(i)?.let { add(AnimatedChartItem.fromJson(it)) }
                    }
                },
                shapes = buildList {
                    for (i in 0 until shpArr.length()) {
                        shpArr.optJSONObject(i)?.let { add(DrawOnShapeItem.fromJson(it)) }
                    }
                },
                kineticTexts = buildList {
                    for (i in 0 until kinArr.length()) {
                        kinArr.optJSONObject(i)?.let { KineticTextItem.fromJson(it)?.let(::add) }
                    }
                },
                progressBar = ProgressBarConfig.fromJson(root.optJSONObject("progressBar")),
                colorGrade = ColorGradeSpec.fromJson(root.optJSONObject("colorGrade")),
                audioMix = AudioMixConfig.fromJson(root.optJSONObject("audioMix")),
                autoReframe = AutoReframeConfig.fromJson(root.optJSONObject("autoReframe")),
                reframeKeyframes = ReframeKeyframe.parseList(root.optJSONArray("reframeKeyframes")),
                entityMemory = VideoEntityMemory.fromJson(root.optJSONObject("entityMemory")),
                knownFaceBoxes = TimedFaceBox.parseList(root.optJSONArray("knownFaceBoxes")),
                agentVersion = root.optString("agentVersion", VIDEO_AGENT_VERSION).ifBlank { VIDEO_AGENT_VERSION },
                contentKind = VideoContentKind.fromString(root.optString("contentKind", "AUTO")),
                sceneModeSegments = SceneModeSegment.parseList(root.optJSONArray("sceneModeSegments")),
                freezeFrames = FreezeFrameSegment.parseList(root.optJSONArray("freezeFrames")),
                spotlights = SpotlightOverlayItem.parseList(root.optJSONArray("spotlights")),
                lastRenderedPath = root.optString("lastRenderedPath", "").takeIf { it.isNotBlank() && it != "null" },
                lastRenderedAt = if (root.isNull("lastRenderedAt")) null else root.optLong("lastRenderedAt", 0L).takeIf { it > 0L },
                updatedAt = root.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}

/**
 * Pure-Kotlin subtitle chunking, word-timing interpolation, and word-safe silence cut helpers.
 * 100% JVM unit-testable.
 */
object SubtitleTimingHelpers {

    private val sentencePunctuation = setOf('.', '!', '?', '؟', '؛', '۔')
    private val softPunctuation = setOf(',', '،', ':')

    fun chunkTranscriptToSubtitles(
        segments: List<SttSegment>,
        maxWordsPerChunk: Int = 5,
        yFraction: Float = 0.84f,
        animation: AnimationPreset = AnimationPreset.WORD_POP,
        accentColorHex: String = "#00E5A3",
        highlightColorHex: String = "#FFD43B",
        styleOverride: SubtitleStylePreset? = null
    ): List<SubtitleSegment> {
        val safeMaxWords = maxWordsPerChunk.coerceIn(1, 12)
        val out = mutableListOf<SubtitleSegment>()

        for (seg in segments) {
            val cleanText = seg.text.trim()
            if (cleanText.isEmpty()) continue
            val segStart = seg.startMs.coerceAtLeast(0L)
            val segEnd = max(segStart + 250L, seg.endMs)

            val wordTimings = if (seg.words.isNotEmpty()) {
                seg.words.mapNotNull { w ->
                    val wt = w.word.trim()
                    if (wt.isEmpty()) null
                    else SubtitleWordTiming(
                        word = wt,
                        startMs = w.startMs.coerceIn(segStart, segEnd),
                        endMs = max(w.startMs.coerceIn(segStart, segEnd) + 40L, w.endMs.coerceAtMost(segEnd + 150L))
                    )
                }
            } else {
                interpolateWordTimings(cleanText, segStart, segEnd)
            }

            if (wordTimings.size <= safeMaxWords) {
                out += SubtitleSegment(
                    startMs = segStart,
                    endMs = segEnd,
                    text = cleanText,
                    yFraction = yFraction,
                    anchorSpace = TimelineAnchorSpace.SOURCE_TIME,
                    words = wordTimings,
                    animation = animation,
                    accentColorHex = accentColorHex,
                    highlightColorHex = highlightColorHex,
                    styleOverride = styleOverride
                )
            } else {
                var chunk = mutableListOf<SubtitleWordTiming>()
                for (w in wordTimings) {
                    chunk += w
                    val lastChar = w.word.lastOrNull()
                    val span = w.endMs - chunk.first().startMs
                    val shouldBreak = chunk.size >= safeMaxWords ||
                        span >= 2800L ||
                        lastChar in sentencePunctuation ||
                        (chunk.size >= 3 && lastChar in softPunctuation)
                    if (shouldBreak) {
                        out += buildChunkSegment(chunk, yFraction, animation, accentColorHex, highlightColorHex, styleOverride)
                        chunk = mutableListOf()
                    }
                }
                if (chunk.isNotEmpty()) {
                    out += buildChunkSegment(chunk, yFraction, animation, accentColorHex, highlightColorHex, styleOverride)
                }
            }
        }
        return out
    }

    private fun buildChunkSegment(
        words: List<SubtitleWordTiming>,
        yFraction: Float,
        animation: AnimationPreset,
        accentColorHex: String,
        highlightColorHex: String,
        styleOverride: SubtitleStylePreset?
    ): SubtitleSegment {
        val start = words.first().startMs
        val end = max(start + 220L, words.last().endMs)
        return SubtitleSegment(
            startMs = start,
            endMs = end,
            text = words.joinToString(" ") { it.word },
            yFraction = yFraction,
            anchorSpace = TimelineAnchorSpace.SOURCE_TIME,
            words = words.toList(),
            animation = animation,
            accentColorHex = accentColorHex,
            highlightColorHex = highlightColorHex,
            styleOverride = styleOverride
        )
    }

    /**
     * Weighted character-length interpolation for STT providers that omit word timestamps.
     * Gives longer words proportionally longer display duration.
     */
    fun interpolateWordTimings(text: String, startMs: Long, endMs: Long): List<SubtitleWordTiming> {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val totalDur = max(200L, endMs - startMs)
        val weights = tokens.map { max(2, it.length) }
        val totalWeight = weights.sum().toDouble()
        var cursor = startMs
        return tokens.mapIndexed { idx, tok ->
            val wDur = if (idx == tokens.lastIndex) {
                max(40L, (startMs + totalDur) - cursor)
            } else {
                max(40L, ((weights[idx] / totalWeight) * totalDur).roundToLong())
            }
            val wStart = cursor
            val wEnd = min(startMs + totalDur, wStart + wDur).coerceAtLeast(wStart + 40L)
            cursor = wEnd
            SubtitleWordTiming(word = tok, startMs = wStart, endMs = wEnd)
        }
    }

    /**
     * Trims a candidate silence cut interval away from spoken word timings so jump-cuts never clip syllables.
     */
    fun clampSilenceCutAgainstWords(
        silenceStartMs: Long,
        silenceEndMs: Long,
        words: List<SubtitleWordTiming>,
        edgePaddingMs: Long = 100L,
        minCutDurationMs: Long = 220L
    ): Pair<Long, Long>? {
        var cs = silenceStartMs + edgePaddingMs
        var ce = silenceEndMs - edgePaddingMs
        if (ce - cs < minCutDurationMs) return null

        for (w in words) {
            if (w.endMs <= cs || w.startMs >= ce) continue
            // If word intrudes into start or end, trim cut range safely
            if (w.startMs <= cs && w.endMs > cs) {
                cs = w.endMs + edgePaddingMs / 2L
            } else if (w.startMs < ce && w.endMs >= ce) {
                ce = w.startMs - edgePaddingMs / 2L
            } else {
                // Word lies completely inside silence candidate -> reject cut to avoid deleting speech
                return null
            }
        }
        return if (ce - cs >= minCutDurationMs) cs to ce else null
    }

    fun containsRtlScript(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (code in 0x0590..0x08FF || code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFF) {
                return true
            }
        }
        return false
    }
}

enum class OfflineAssetType {
    MUSIC,
    OVERLAY_IMAGE
}

data class OfflineVideoAsset(
    val id: String,
    val type: OfflineAssetType,
    val title: String,
    val fileName: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sourceUrl: String? = null,
    val promptUsed: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("title", title)
        .put("fileName", fileName)
        .put("filePath", filePath)
        .put("mimeType", mimeType)
        .put("sizeBytes", sizeBytes)
        .put("durationMs", durationMs)
        .put("width", width)
        .put("height", height)
        .put("sourceUrl", sourceUrl ?: JSONObject.NULL)
        .put("promptUsed", promptUsed ?: JSONObject.NULL)
        .put("createdAt", createdAt)

    companion object {
        fun fromJson(obj: JSONObject): OfflineVideoAsset? {
            val path = obj.optString("filePath", "")
            if (path.isBlank()) return null
            val type = runCatching { OfflineAssetType.valueOf(obj.optString("type", "MUSIC")) }
                .getOrDefault(OfflineAssetType.MUSIC)
            return OfflineVideoAsset(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                type = type,
                title = obj.optString("title", "Asset"),
                fileName = obj.optString("fileName", "asset"),
                filePath = path,
                mimeType = obj.optString("mimeType", "application/octet-stream"),
                sizeBytes = obj.optLong("sizeBytes", 0L),
                durationMs = obj.optLong("durationMs", 0L),
                width = obj.optInt("width", 0),
                height = obj.optInt("height", 0),
                sourceUrl = obj.optString("sourceUrl", "").takeIf { it.isNotBlank() && it != "null" },
                promptUsed = obj.optString("promptUsed", "").takeIf { it.isNotBlank() && it != "null" },
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }
}

sealed interface VideoRenderState {
    data object Idle : VideoRenderState
    data class Preparing(val stageLabel: String) : VideoRenderState
    data class Rendering(val progress: Float, val stageLabel: String) : VideoRenderState
    data class Completed(val outputFilePath: String, val durationMs: Long, val sizeBytes: Long) : VideoRenderState
    data class Failed(val errorMessage: String) : VideoRenderState
}

data class VideoWorkspaceSummary(
    val conversationId: String = "",
    val hasSourceVideo: Boolean = false,
    val sourceFileName: String = "",
    val sourceFilePath: String = "",
    val sourceDurationMs: Long = 0L,
    val outputDurationMs: Long = 0L,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val cutsCount: Int = 0,
    val speedSegmentsCount: Int = 0,
    val subtitlesCount: Int = 0,
    val imageOverlaysCount: Int = 0,
    val textCalloutsCount: Int = 0,
    val iconOverlaysCount: Int = 0,
    val vfxOverlaysCount: Int = 0,
    val sfxCuesCount: Int = 0,
    val cameraMovesCount: Int = 0,
    val transitionsCount: Int = 0,
    val countersCount: Int = 0,
    val chartsCount: Int = 0,
    val shapesCount: Int = 0,
    val kineticTextsCount: Int = 0,
    val colorTheme: VideoColorThemePreset = VideoColorThemePreset.NONE,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val autoReframeEnabled: Boolean = false,
    val reframeKeyframesCount: Int = 0,
    val colorPreset: ColorFilterPreset = ColorFilterPreset.NONE,
    val musicTitle: String = "",
    val renderedOutputPath: String? = null,
    val latestPreviewFramePath: String? = null,
    val transcriptAvailable: Boolean = false,
    val savedToGalleryPath: String? = null,
    val agentVersion: String = VIDEO_AGENT_VERSION,
    val contentKind: VideoContentKind = VideoContentKind.AUTO,
    val sceneModeSegmentsCount: Int = 0,
    val freezeFramesCount: Int = 0,
    val spotlightsCount: Int = 0
)
