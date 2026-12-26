package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.json.JSONObject
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CameraMoveType(val label: String) {
    NONE("Static"),
    PUNCH_IN_ZOOM("Punch-In Emphasis Zoom"),
    KEN_BURNS_DRIFT("Ken Burns Smooth Drift"),
    MICRO_SHAKE("Micro Impact Shake"),
    SLOW_PULL_OUT("Slow Reveal Pull-Out"),
    SNAP_CRASH_ZOOM("Snap Crash Zoom"),
    HANDHELD_DRIFT("Organic Handheld Drift"),
    DUTCH_TILT("Subtle Tension Dutch Tilt");

    companion object {
        fun fromString(raw: String?): CameraMoveType =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: when (raw?.trim()?.uppercase()) {
                "ZOOM", "ZOOM_IN", "PUNCH", "PUNCH_IN" -> PUNCH_IN_ZOOM
                "DRIFT", "PAN", "KEN_BURNS" -> KEN_BURNS_DRIFT
                "SHAKE", "IMPACT", "BUMP" -> MICRO_SHAKE
                "PULL_OUT", "ZOOM_OUT" -> SLOW_PULL_OUT
                "CRASH_ZOOM", "CRASH", "SNAP_ZOOM", "RAPID_ZOOM" -> SNAP_CRASH_ZOOM
                "HANDHELD", "ORGANIC", "FLOAT", "BREATHE" -> HANDHELD_DRIFT
                "DUTCH", "TILT", "CANTED", "SLANT" -> DUTCH_TILT
                else -> NONE
            }
    }
}

data class CameraMoveItem(
    val id: String = "cam_${UUID.randomUUID().toString().take(6)}",
    val type: CameraMoveType = CameraMoveType.PUNCH_IN_ZOOM,
    val startMs: Long,
    val endMs: Long,
    val zoomAmount: Float = 1.14f,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.42f,
    val intensity: Float = 0.7f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("zoomAmount", zoomAmount.toDouble())
        .put("focusX", focusX.toDouble())
        .put("focusY", focusY.toDouble())
        .put("intensity", intensity.toDouble())
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): CameraMoveItem = CameraMoveItem(
            id = obj.optString("id", "cam_${UUID.randomUUID().toString().take(6)}"),
            type = CameraMoveType.fromString(obj.optString("type", "PUNCH_IN_ZOOM")),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 1200L).coerceAtLeast(0L),
            zoomAmount = obj.optDouble("zoomAmount", 1.14).toFloat().coerceIn(1.0f, 1.55f),
            focusX = obj.optDouble("focusX", 0.5).toFloat().coerceIn(0.15f, 0.85f),
            focusY = obj.optDouble("focusY", 0.42).toFloat().coerceIn(0.15f, 0.85f),
            intensity = obj.optDouble("intensity", 0.7).toFloat().coerceIn(0.1f, 1.0f),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
    }
}

enum class TransitionMood(val label: String) {
    CLEAN("Clean Editorial / YouTuber"),
    EPIC("Epic Trailer / Hype Impact"),
    ENERGETIC("Fast Energetic / Reels"),
    TECH("Cyber Tech / AI / Coding"),
    CINEMATIC("Warm Cinematic / Story"),
    COMEDY("Playful Comedy / Meme");

    companion object {
        fun fromString(raw: String?): TransitionMood {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: when (clean) {
                "HYPE", "TRAILER", "DRAMATIC", "ACTION", "FIRE", "INTENSE" -> EPIC
                "FAST", "VIRAL", "SPORT", "FITNESS", "DYNAMIC", "PUNCHY" -> ENERGETIC
                "CYBER", "AI", "CODE", "DEV", "GLITCH", "GAMING" -> TECH
                "CINEMA", "WARM", "STORY", "VLOG", "FILM", "DOC", "DOCUMENTARY" -> CINEMATIC
                "FUNNY", "MEME", "PLAYFUL", "JOKE" -> COMEDY
                else -> CLEAN
            }
        }
    }
}

enum class TransitionBackdropStyle(val label: String) {
    DARK_BLUR("Blurred Frame Studio Backdrop"),
    GRADIENT_GLOW("Radial Accent Glow Backdrop"),
    SOLID_DARK("Deep Matte Studio Black");

    companion object {
        fun fromString(raw: String?): TransitionBackdropStyle {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: when (clean) {
                "BLUR", "DARK", "STUDIO" -> DARK_BLUR
                "GLOW", "GRADIENT", "NEON" -> GRADIENT_GLOW
                "SOLID", "BLACK", "MATTE" -> SOLID_DARK
                else -> DARK_BLUR
            }
        }
    }
}

enum class TransitionType(
    val label: String,
    val defaultDurationMs: Int,
    val isDualFrame: Boolean = false
) {
    // Classic full-frame overlay transitions (9)
    NONE("Hard Cut", 0, false),
    CROSS_DISSOLVE("Soft Dissolve", 420, false),
    WHIP_PAN_LEFT("Whip Pan Left", 360, false),
    WHIP_PAN_RIGHT("Whip Pan Right", 360, false),
    ZOOM_PUNCH_BLUR("Zoom Blur Punch", 380, false),
    FLASH_WHITE("Camera Flash Cut", 280, false),
    SLIDE_WIPE_LEFT("Color Wipe Left", 420, false),
    SLIDE_WIPE_RIGHT("Color Wipe Right", 420, false),
    GLITCH_CUT("RGB Glitch Cut", 300, false),
    DIP_TO_BLACK("Dip to Black", 480, false),

    // Dual-frame scene-morphing card transitions (10)
    CIRCLE_CAROUSEL_LEFT("Circular Frame Carousel Left", 640, true),
    CIRCLE_CAROUSEL_RIGHT("Circular Frame Carousel Right", 640, true),
    CARD_FLIP_3D("3D Perspective Card Flip", 560, true),
    CUBE_ROTATE("3D Cube Face Rotate", 600, true),
    FILMSTRIP_SLIDE("Cinema Filmstrip Slide", 620, true),
    SPLIT_CURTAIN("Glass Door Split Reveal", 540, true),
    PORTAL_ZOOM_CARD("Portal Zoom Through Card", 580, true),
    POLAROID_SWIPE("Polaroid Snap & Toss", 660, true),
    IRIS_CIRCLE_REVEAL("Iris Circle Portal Reveal", 520, true),
    STACK_DECK_SLIDE("Stacked Card Deck Push", 560, true),
    TORN_PAPER_RIP("Torn Paper Rip Reveal", 600, true),
    SHUTTER_BLINDS("Cinema Shutter Blinds", 540, true),
    GLITCH_SLICE("Cyber Glitch Slice Cut", 460, true),
    WHIP_ZOOM_SPIN("Whip Zoom Spin Swirl", 520, true),
    LUMA_INK_WIPE("Organic Ink Blob Wipe", 580, true);

    companion object {
        fun fromString(raw: String?): TransitionType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: when (clean) {
                "DISSOLVE", "FADE", "CROSSFADE" -> CROSS_DISSOLVE
                "WHIP", "WHIP_LEFT", "SWIPE_LEFT" -> WHIP_PAN_LEFT
                "WHIP_RIGHT", "SWIPE_RIGHT" -> WHIP_PAN_RIGHT
                "ZOOM_BLUR", "ZOOM_CUT" -> ZOOM_PUNCH_BLUR
                "FLASH", "WHITE_FLASH" -> FLASH_WHITE
                "WIPE_LEFT", "SLIDE_LEFT" -> SLIDE_WIPE_LEFT
                "WIPE_RIGHT", "SLIDE_RIGHT" -> SLIDE_WIPE_RIGHT
                "GLITCH", "CYBER_CUT" -> GLITCH_CUT
                "BLACK", "DIP", "DIP_BLACK" -> DIP_TO_BLACK
                "CIRCLE_CAROUSEL", "CAROUSEL", "CAROUSEL_LEFT", "WHEEL_LEFT", "ORBIT_LEFT", "SPIN_LEFT" -> CIRCLE_CAROUSEL_LEFT
                "CAROUSEL_RIGHT", "WHEEL_RIGHT", "ORBIT_RIGHT", "SPIN_RIGHT" -> CIRCLE_CAROUSEL_RIGHT
                "FLIP", "FLIP_3D", "CARD_FLIP" -> CARD_FLIP_3D
                "CUBE", "CUBE_3D", "CUBE_TURN", "BOX_ROTATE" -> CUBE_ROTATE
                "FILMSTRIP", "FILM_ROLL", "FILM_SLIDE", "REEL_SLIDE" -> FILMSTRIP_SLIDE
                "SPLIT", "DOOR", "CURTAIN", "GLASS_DOOR", "SPLIT_DOOR" -> SPLIT_CURTAIN
                "PORTAL", "ZOOM_CARD", "FRAME_ZOOM", "THROUGH_CARD" -> PORTAL_ZOOM_CARD
                "POLAROID", "PHOTO_TOSS", "CARD_TOSS", "SNAP_CARD" -> POLAROID_SWIPE
                "IRIS", "CIRCLE_REVEAL", "CIRCLE_WIPE", "APERTURE" -> IRIS_CIRCLE_REVEAL
                "STACK", "DECK", "CARD_DECK", "CARD_PUSH" -> STACK_DECK_SLIDE
                "PAPER_RIP", "RIP", "TEAR", "TORN_RIP" -> TORN_PAPER_RIP
                "BLINDS", "SHUTTER", "VENETIAN" -> SHUTTER_BLINDS
                "SLICE", "SLICE_GLITCH" -> GLITCH_SLICE
                "ZOOM_SPIN", "SPIN_ZOOM", "SWIRL" -> WHIP_ZOOM_SPIN
                "INK", "INK_WIPE", "LUMA_WIPE", "BLOB_WIPE" -> LUMA_INK_WIPE
                else -> NONE
            }
        }
    }
}

data class TransitionCueItem(
    val id: String = "trn_${UUID.randomUUID().toString().take(6)}",
    val type: TransitionType = TransitionType.WHIP_PAN_LEFT,
    val atMs: Long,
    val durationMs: Int = type.defaultDurationMs.coerceAtLeast(240),
    val colorHex: String = "#00E5A3",
    val secondaryColorHex: String = "#FFD43B",
    val mood: TransitionMood = TransitionMood.CLEAN,
    val pairedFx: Boolean = true,
    val backdropStyle: TransitionBackdropStyle = TransitionBackdropStyle.DARK_BLUR,
    val reason: String = "",
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("atMs", atMs)
        .put("durationMs", durationMs)
        .put("colorHex", colorHex)
        .put("secondaryColorHex", secondaryColorHex)
        .put("mood", mood.name)
        .put("pairedFx", pairedFx)
        .put("backdropStyle", backdropStyle.name)
        .put("reason", reason)
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): TransitionCueItem {
            val type = TransitionType.fromString(obj.optString("type", "WHIP_PAN_LEFT"))
            return TransitionCueItem(
                id = obj.optString("id", "trn_${UUID.randomUUID().toString().take(6)}"),
                type = type,
                atMs = obj.optLong("atMs", obj.optLong("at_ms", 0L)).coerceAtLeast(0L),
                durationMs = obj.optInt("durationMs", obj.optInt("duration_ms", type.defaultDurationMs.coerceAtLeast(240))).coerceIn(180, 1600),
                colorHex = obj.optString("colorHex", obj.optString("color_hex", "#00E5A3")).ifBlank { "#00E5A3" },
                secondaryColorHex = obj.optString("secondaryColorHex", obj.optString("secondary_color_hex", "#FFD43B")).ifBlank { "#FFD43B" },
                mood = TransitionMood.fromString(obj.optString("mood", "CLEAN")),
                pairedFx = obj.optBoolean("pairedFx", obj.optBoolean("paired_fx", true)),
                backdropStyle = TransitionBackdropStyle.fromString(obj.optString("backdropStyle", obj.optString("backdrop_style", "DARK_BLUR"))),
                reason = obj.optString("reason", ""),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", obj.optString("anchor_space", "SOURCE_TIME")))
            )
        }
    }
}

data class CameraPose(
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val rotationDegrees: Float = 0f
)

/**
 * Pure-Kotlin evaluator for tutorial freeze-frame zoom-to-element framing.
 * Clamps pan offsets strictly to [-0.5*(s-1), +0.5*(s-1)] so zoomed frames never expose black edges,
 * and returns identical coordinates for Canvas Preview, Media3 GL Export, and locked UI overlays.
 */
fun evaluateFreezeZoomPose(
    rect: NormalizedFaceBox,
    localMs: Long,
    durationMs: Long,
    maxZoomAdd: Float = 0.16f
): CameraPose {
    val safeDur = max(450L, durationMs).toFloat()
    val t = (localMs.toFloat() / safeDur).coerceIn(0f, 1f)
    val easeIn = 1f - (1f - min(1f, t / 0.28f)).let { it * it * it }
    val easeOut = if (t > 0.78f) ((1f - t) / 0.22f).coerceIn(0f, 1f) else 1f
    val zoomAmt = min(easeIn, easeOut) * maxZoomAdd.coerceIn(0f, 0.45f)
    if (zoomAmt <= 0.0005f) return CameraPose()
    val s = 1f + zoomAmt
    val maxOffset = (s - 1f) * 0.5f
    val targetCx = ((rect.left + rect.right) * 0.5f).coerceIn(0.05f, 0.95f)
    val targetCy = ((rect.top + rect.bottom) * 0.5f).coerceIn(0.05f, 0.95f)
    val dx = (-(targetCx - 0.5f) * s).coerceIn(-maxOffset, maxOffset)
    val dy = (-(targetCy - 0.5f) * s).coerceIn(-maxOffset, maxOffset)
    return CameraPose(
        scale = s,
        offsetXFraction = dx,
        offsetYFraction = dy,
        rotationDegrees = 0f
    )
}

/**
 * Pure-Kotlin evaluator for digital camera framing moves (shared between Preview and Media3 MatrixTransformation).
 */
fun evaluateCameraMoveAt(
    move: CameraMoveItem,
    timelineMs: Long,
    resolvedStartMs: Long,
    resolvedEndMs: Long
): CameraPose {
    val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
    val p = ((timelineMs - resolvedStartMs).toFloat() / dur).coerceIn(0f, 1f)
    val smoothIn = easeSmoothstep(min(1f, p / 0.22f))
    val smoothOut = easeSmoothstep(min(1f, (1f - p) / 0.22f))
    val envelope = min(smoothIn, smoothOut)
    val extraZoom = (move.zoomAmount - 1f).coerceIn(0f, 0.55f) * move.intensity.coerceIn(0.1f, 1f)

    return when (move.type) {
        CameraMoveType.NONE -> CameraPose()
        CameraMoveType.PUNCH_IN_ZOOM -> {
            val scale = 1f + extraZoom * envelope
            val panBiasX = (0.5f - move.focusX) * extraZoom * envelope * 0.7f
            val panBiasY = (0.5f - move.focusY) * extraZoom * envelope * 0.7f
            CameraPose(scale = scale, offsetXFraction = panBiasX, offsetYFraction = panBiasY)
        }
        CameraMoveType.KEN_BURNS_DRIFT -> {
            val scale = 1f + extraZoom * (0.35f + 0.65f * p)
            val driftX = (p - 0.5f) * 0.045f * move.intensity
            val driftY = (0.5f - p) * 0.03f * move.intensity
            CameraPose(scale = scale, offsetXFraction = driftX, offsetYFraction = driftY)
        }
        CameraMoveType.MICRO_SHAKE -> {
            val decay = (1f - p) * (1f - p) * move.intensity
            val ox = sin(p * 46f).toFloat() * 0.022f * decay
            val oy = cos(p * 37f).toFloat() * 0.018f * decay
            val rot = sin(p * 52f).toFloat() * 1.4f * decay
            val punchScale = 1f + 0.04f * decay
            CameraPose(scale = punchScale, offsetXFraction = ox, offsetYFraction = oy, rotationDegrees = rot)
        }
        CameraMoveType.SLOW_PULL_OUT -> {
            val eased = 1f - easeSmoothstep(p)
            val scale = 1f + extraZoom * eased
            CameraPose(scale = scale)
        }
        CameraMoveType.SNAP_CRASH_ZOOM -> {
            // Fast 12% exponential punch-in with micro overshoot, holds tight, then quick release
            val crashEnv = when {
                p < 0.14f -> {
                    val t = p / 0.14f
                    val overshoot = 1f + 0.16f * sin(t * PI.toFloat())
                    easeSmoothstep(t) * overshoot
                }
                p < 0.84f -> 1f
                else -> easeSmoothstep((1f - p) / 0.16f)
            }
            val boost = max(extraZoom, 0.18f * move.intensity.coerceIn(0.2f, 1f))
            val scale = 1f + boost * crashEnv
            val panBiasX = (0.5f - move.focusX) * boost * crashEnv * 0.72f
            val panBiasY = (0.5f - move.focusY) * boost * crashEnv * 0.72f
            CameraPose(scale = scale, offsetXFraction = panBiasX, offsetYFraction = panBiasY)
        }
        CameraMoveType.HANDHELD_DRIFT -> {
            // Multi-frequency organic breathing sway (safe zoom buffer prevents black edges)
            val amp = move.intensity.coerceIn(0.1f, 1f)
            val sec = p * (dur / 1000f).coerceAtLeast(1f)
            val ox = (sin(sec * 1.7f) * 0.65f + sin(sec * 3.1f + 0.9f) * 0.35f) * 0.014f * amp * envelope
            val oy = (cos(sec * 1.3f + 0.4f) * 0.6f + sin(sec * 2.6f) * 0.4f) * 0.011f * amp * envelope
            val rot = sin(sec * 1.1f + 0.7f) * 0.85f * amp * envelope
            val scale = 1f + max(extraZoom * 0.35f, 0.045f * amp) * envelope
            CameraPose(scale = scale, offsetXFraction = ox, offsetYFraction = oy, rotationDegrees = rot)
        }
        CameraMoveType.DUTCH_TILT -> {
            // Subtle dramatic canted angle with slight zoom so corners stay filled
            val amp = move.intensity.coerceIn(0.1f, 1f)
            val tiltDeg = (2.8f + 2.4f * amp) * envelope
            val scale = 1f + max(extraZoom * 0.5f, 0.09f + 0.04f * amp) * envelope
            CameraPose(scale = scale, rotationDegrees = tiltDeg)
        }
    }
}

private fun easeSmoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Deterministic, GPU-safe full-frame scene transition overlays centered around [resolvedAtMs].
 * Works identically in Preview PNG rendering and hardware Media3 Transformer export with zero custom GLSL risk.
 */
object VideoTransitionRenderer {

    fun drawTransition(
        canvas: Canvas,
        w: Float,
        h: Float,
        cue: TransitionCueItem,
        timelineMs: Long,
        resolvedAtMs: Long
    ) {
        val half = max(90L, cue.durationMs.toLong() / 2L)
        val start = resolvedAtMs - half
        val end = resolvedAtMs + half
        if (timelineMs !in start..end) return
        val p = ((timelineMs - start).toFloat() / max(1L, end - start).toFloat()).coerceIn(0f, 1f)
        val bell = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val accent = runCatching { Color.parseColor(cue.colorHex.trim()) }.getOrDefault(Color.rgb(0, 229, 163))

        when (cue.type) {
            TransitionType.NONE -> Unit
            TransitionType.CROSS_DISSOLVE -> {
                val a = (bell * 115f).roundToInt().coerceIn(0, 255)
                canvas.drawColor(Color.argb(a, 18, 22, 32))
            }
            TransitionType.DIP_TO_BLACK -> {
                val a = (bell * 245f).roundToInt().coerceIn(0, 255)
                canvas.drawColor(Color.argb(a, 0, 0, 0))
            }
            TransitionType.FLASH_WHITE -> {
                val flash = bell * bell
                val a = (flash * 245f).roundToInt().coerceIn(0, 255)
                canvas.drawColor(Color.argb(a, 255, 255, 255))
            }
            TransitionType.WHIP_PAN_LEFT,
            TransitionType.WHIP_PAN_RIGHT -> {
                val dir = if (cue.type == TransitionType.WHIP_PAN_LEFT) -1f else 1f
                val alpha = (bell * 215f).roundToInt().coerceIn(0, 255)
                canvas.drawColor(Color.argb((alpha * 0.42f).roundToInt(), 10, 14, 24))
                val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val bandCount = 10
                for (i in 0 until bandCount) {
                    val yTop = (h / bandCount) * i
                    val bandH = (h / bandCount) * 0.72f
                    val speedOffset = ((p * 2.2f) + i * 0.13f) % 1.4f - 0.2f
                    val centerX = if (dir < 0f) w * (1f - speedOffset) else w * speedOffset
                    val halfLen = w * (0.28f + (i % 3) * 0.08f)
                    val tint = if (i % 3 == 0) accent else Color.WHITE
                    streakPaint.shader = LinearGradient(
                        centerX - halfLen, yTop, centerX + halfLen, yTop,
                        intArrayOf(withAlpha(tint, 0), withAlpha(tint, (alpha * 0.65f).roundToInt()), withAlpha(tint, 0)),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(centerX - halfLen, yTop, centerX + halfLen, yTop + bandH, streakPaint)
                }
            }
            TransitionType.ZOOM_PUNCH_BLUR -> {
                val cx = w * 0.5f
                val cy = h * 0.5f
                val maxR = max(w, h) * 0.85f
                val grad = RadialGradient(
                    cx, cy, maxR,
                    intArrayOf(
                        withAlpha(Color.WHITE, (bell * 110f).roundToInt()),
                        withAlpha(accent, (bell * 95f).roundToInt()),
                        withAlpha(Color.BLACK, (bell * 180f).roundToInt())
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad })
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(6f, min(w, h) * 0.025f * bell)
                    color = withAlpha(Color.WHITE, (bell * 170f).roundToInt())
                    maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawCircle(cx, cy, min(w, h) * (0.25f + p * 0.55f), ringPaint)
            }
            TransitionType.SLIDE_WIPE_LEFT,
            TransitionType.SLIDE_WIPE_RIGHT -> {
                val xCenter = if (cue.type == TransitionType.SLIDE_WIPE_LEFT) {
                    w * (1.25f - 1.5f * p)
                } else {
                    w * (-0.25f + 1.5f * p)
                }
                val barW = w * 0.36f
                val skew = Path().apply {
                    moveTo(xCenter - barW * 0.5f + w * 0.08f, 0f)
                    lineTo(xCenter + barW * 0.5f + w * 0.08f, 0f)
                    lineTo(xCenter + barW * 0.5f - w * 0.08f, h)
                    lineTo(xCenter - barW * 0.5f - w * 0.08f, h)
                    close()
                }
                canvas.drawPath(skew, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (bell * 235f).roundToInt().coerceIn(0, 255))
                })
                val thinLine = Path().apply {
                    moveTo(xCenter + w * 0.08f - 8f, 0f)
                    lineTo(xCenter + w * 0.08f + 12f, 0f)
                    lineTo(xCenter - w * 0.08f + 12f, h)
                    lineTo(xCenter - w * 0.08f - 8f, h)
                    close()
                }
                canvas.drawPath(thinLine, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(Color.WHITE, (bell * 220f).roundToInt().coerceIn(0, 255))
                })
            }
            TransitionType.GLITCH_CUT -> {
                val a = (bell * 185f).roundToInt().coerceIn(0, 255)
                val rngStep = (p * 18f).toInt()
                val pPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 7) {
                    val bandY = h * (((i * 0.14f) + (rngStep % 3) * 0.025f).coerceIn(0f, 0.92f))
                    val bandH = h * (0.03f + ((i + rngStep) % 3) * 0.025f)
                    val color = when ((i + rngStep) % 3) {
                        0 -> Color.argb(a, 0, 245, 212)
                        1 -> Color.argb(a, 255, 50, 120)
                        else -> Color.argb((a * 0.85f).roundToInt(), 255, 255, 255)
                    }
                    pPaint.color = color
                    val shift = (((i * 37 + rngStep * 19) % 100) - 50) / 100f * w * 0.16f
                    canvas.drawRect(shift, bandY, w + shift, bandY + bandH, pPaint)
                }
            }
            else -> Unit // Dual-frame transitions are rendered by VideoDualFrameTransitionRenderer
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
