package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max

/**
 * Single source of truth for the Video Editing Agent release identifier.
 */
const val VIDEO_AGENT_VERSION = "1.5 core"

/**
 * Depth plane used by the 3-layer studio compositor:
 * 1) Base video frame
 * 2) BEHIND_SUBJECT overlays (e.g., glossy liquid-glass titles behind a speaker)
 * 3) ML Kit Selfie-Segmentation foreground person cutout
 * 4) FOREGROUND overlays (subtitles, tilted torn-paper notes, UI spotlight arrows)
 */
enum class OverlayDepthLayer(val label: String) {
    FOREGROUND("Foreground (In Front of Subject)"),
    BEHIND_SUBJECT("Behind Subject (Rotoscoped Depth Layer)");

    companion object {
        fun fromString(raw: String?): OverlayDepthLayer {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "BEHIND", "BACK", "BACKGROUND", "DEPTH", "BEHIND_PERSON", "BEHIND_SPEAKER" -> BEHIND_SUBJECT
                    else -> FOREGROUND
                }
        }
    }
}

/**
 * High-level video classification driving automatic editing rules
 * (talking-head depth titles vs 2D screen-record freeze-frame tutorials vs hybrid mixes).
 */
enum class VideoContentKind(val label: String) {
    AUTO("Auto-Detect Content Kind"),
    TALKING_HEAD("Talking Head / Person on Camera"),
    SCREEN_RECORD_2D("2D Screen Recording / App Tutorial"),
    HYBRID("Hybrid (Talking Head + Screen / 2D)");

    companion object {
        fun fromString(raw: String?): VideoContentKind {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "PERSON", "VLOG", "SPEAKER", "INTERVIEW", "PODCAST" -> TALKING_HEAD
                    "SCREEN", "SCREEN_RECORD", "TUTORIAL", "APP", "UI", "2D", "WALKTHROUGH" -> SCREEN_RECORD_2D
                    "MIX", "MIXED", "BOTH", "COMBO" -> HYBRID
                    else -> AUTO
                }
        }
    }
}

/**
 * Per-range classification inside a hybrid video so the agent applies person-safe depth editing
 * on speaker spans and freeze-frame UI spotlighting on screen-record spans.
 */
data class SceneModeSegment(
    val startMs: Long,
    val endMs: Long,
    val mode: VideoContentKind = VideoContentKind.TALKING_HEAD,
    val confidence: Float = 0.8f,
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("mode", mode.name)
        .put("confidence", confidence.toDouble())
        .put("note", note)

    companion object {
        fun fromJson(obj: JSONObject): SceneModeSegment? {
            val s = obj.optLong("startMs", obj.optLong("start_ms", 0L)).coerceAtLeast(0L)
            val e = obj.optLong("endMs", obj.optLong("end_ms", s + 1000L))
            if (e <= s + 100L) return null
            return SceneModeSegment(
                startMs = s,
                endMs = e,
                mode = VideoContentKind.fromString(obj.optString("mode", obj.optString("kind", "TALKING_HEAD"))),
                confidence = obj.optDouble("confidence", 0.8).toFloat().coerceIn(0f, 1f),
                note = obj.optString("note", "").trim()
            )
        }

        fun parseList(arr: JSONArray?): List<SceneModeSegment> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { fromJson(it)?.let(::add) }
                }
            }.sortedBy { it.startMs }
        }
    }
}

/**
 * Controls original video audio behavior during a tutorial freeze-frame hold.
 */
enum class FreezeAudioMode(val label: String) {
    PAUSE_AUDIO("Pause Video Audio During Freeze (SFX Active)"),
    KEEP_VOICE_RUNNING("Keep Voiceover Flowing (J-Cut Frame Hold)");

    companion object {
        fun fromString(raw: String?): FreezeAudioMode {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "KEEP", "CONTINUE", "VOICE", "VO", "J_CUT", "JCUT", "FLOW" -> KEEP_VOICE_RUNNING
                    else -> PAUSE_AUDIO
                }
        }
    }
}

/**
 * Inserts a real still-frame hold (extracted from source at [atMs]) for [durationMs] right into
 * the exported Media3 sequence — ideal for pausing fast screen-record tutorials before a click so
 * an animated box, spotlight mask, and curved pointer arrow can highlight the target button first.
 */
data class FreezeFrameSegment(
    val id: String = "frz_${UUID.randomUUID().toString().take(6)}",
    val atMs: Long,
    val durationMs: Long = 1600L,
    val audioMode: FreezeAudioMode = FreezeAudioMode.PAUSE_AUDIO,
    val zoomToRect: NormalizedFaceBox? = null,
    val spotlightRect: NormalizedFaceBox? = null,
    val spotlightDimAlpha: Float = 0.56f,
    val spotlightCornerRadiusFraction: Float = 0.03f,
    val label: String = "",
    val tapMs: Long? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("atMs", atMs)
        .put("durationMs", durationMs)
        .put("audioMode", audioMode.name)
        .put("zoomToRect", zoomToRect?.let(::rectToJson) ?: JSONObject.NULL)
        .put("spotlightRect", spotlightRect?.let(::rectToJson) ?: JSONObject.NULL)
        .put("spotlightDimAlpha", spotlightDimAlpha.toDouble())
        .put("spotlightCornerRadiusFraction", spotlightCornerRadiusFraction.toDouble())
        .put("label", label)
        .put("tapMs", tapMs ?: JSONObject.NULL)

    companion object {
        fun fromJson(obj: JSONObject): FreezeFrameSegment? {
            val at = obj.optLong("atMs", obj.optLong("at_ms", -1L))
            if (at < 0L) return null
            val dur = obj.optLong("durationMs", obj.optLong("duration_ms", 1600L)).coerceIn(450L, 6500L)
            val tapRaw = when {
                obj.has("tapMs") && !obj.isNull("tapMs") -> obj.optLong("tapMs", -1L)
                obj.has("tap_ms") && !obj.isNull("tap_ms") -> obj.optLong("tap_ms", -1L)
                else -> -1L
            }
            return FreezeFrameSegment(
                id = obj.optString("id", "frz_${UUID.randomUUID().toString().take(6)}"),
                atMs = at,
                durationMs = dur,
                audioMode = FreezeAudioMode.fromString(obj.optString("audioMode", obj.optString("audio_mode", "PAUSE_AUDIO"))),
                zoomToRect = rectFromJson(obj.optJSONObject("zoomToRect") ?: obj.optJSONObject("zoom_to_rect")),
                spotlightRect = rectFromJson(obj.optJSONObject("spotlightRect") ?: obj.optJSONObject("spotlight_rect")),
                spotlightDimAlpha = obj.optDouble("spotlightDimAlpha", obj.optDouble("spotlight_dim_alpha", 0.56)).toFloat().coerceIn(0.15f, 0.85f),
                spotlightCornerRadiusFraction = obj.optDouble("spotlightCornerRadiusFraction", obj.optDouble("spotlight_corner_radius_fraction", 0.03)).toFloat().coerceIn(0.005f, 0.25f),
                label = obj.optString("label", "").trim(),
                tapMs = tapRaw.takeIf { it >= 0L }
            )
        }

        fun parseList(arr: JSONArray?): List<FreezeFrameSegment> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { fromJson(it)?.let(::add) }
                }
            }.sortedBy { it.atMs }
        }
    }
}

/**
 * Standalone spotlight cutout overlay that dims everything except [targetRect] using EVEN_ODD path
 * winding (artifact-free on both hardware and software Android Canvases).
 */
data class SpotlightOverlayItem(
    val id: String = "spt_${UUID.randomUUID().toString().take(6)}",
    val startMs: Long,
    val endMs: Long,
    val targetRect: NormalizedFaceBox,
    val dimAlpha: Float = 0.56f,
    val cornerRadiusFraction: Float = 0.03f,
    val pulseBorder: Boolean = true,
    val borderHex: String = "#FFD43B",
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.OUTPUT_TIME
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("targetRect", rectToJson(targetRect))
        .put("dimAlpha", dimAlpha.toDouble())
        .put("cornerRadiusFraction", cornerRadiusFraction.toDouble())
        .put("pulseBorder", pulseBorder)
        .put("borderHex", borderHex)
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): SpotlightOverlayItem? {
            val rect = rectFromJson(obj.optJSONObject("targetRect") ?: obj.optJSONObject("target_rect")) ?: return null
            val s = obj.optLong("startMs", obj.optLong("start_ms", 0L)).coerceAtLeast(0L)
            val e = max(s + 250L, obj.optLong("endMs", obj.optLong("end_ms", s + 1600L)))
            return SpotlightOverlayItem(
                id = obj.optString("id", "spt_${UUID.randomUUID().toString().take(6)}"),
                startMs = s,
                endMs = e,
                targetRect = rect,
                dimAlpha = obj.optDouble("dimAlpha", obj.optDouble("dim_alpha", 0.56)).toFloat().coerceIn(0.15f, 0.85f),
                cornerRadiusFraction = obj.optDouble("cornerRadiusFraction", obj.optDouble("corner_radius_fraction", 0.03)).toFloat().coerceIn(0.005f, 0.25f),
                pulseBorder = obj.optBoolean("pulseBorder", obj.optBoolean("pulse_border", true)),
                borderHex = obj.optString("borderHex", obj.optString("border_hex", "#FFD43B")).ifBlank { "#FFD43B" },
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", obj.optString("anchor_space", "OUTPUT_TIME")))
            )
        }

        fun parseList(arr: JSONArray?): List<SpotlightOverlayItem> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { fromJson(it)?.let(::add) }
                }
            }
        }
    }
}

private fun rectToJson(rect: NormalizedFaceBox): JSONObject = JSONObject()
    .put("left", rect.left.toDouble())
    .put("top", rect.top.toDouble())
    .put("right", rect.right.toDouble())
    .put("bottom", rect.bottom.toDouble())

internal fun rectFromJson(obj: JSONObject?): NormalizedFaceBox? {
    if (obj == null) return null
    val l = obj.optDouble("left", obj.optDouble("x1", Double.NaN)).toFloat()
    val t = obj.optDouble("top", obj.optDouble("y1", Double.NaN)).toFloat()
    val r = obj.optDouble("right", obj.optDouble("x2", Double.NaN)).toFloat()
    val b = obj.optDouble("bottom", obj.optDouble("y2", Double.NaN)).toFloat()
    if (l.isNaN() || t.isNaN() || r.isNaN() || b.isNaN()) return null
    val cl = l.coerceIn(0f, 0.96f)
    val ct = t.coerceIn(0f, 0.96f)
    val cr = r.coerceIn(cl + 0.02f, 1f)
    val cb = b.coerceIn(ct + 0.02f, 1f)
    return NormalizedFaceBox(cl, ct, cr, cb)
}

internal fun rectFromJsonArray(arr: JSONArray?): NormalizedFaceBox? {
    if (arr == null || arr.length() < 4) return null
    val l = arr.optDouble(0, Double.NaN).toFloat()
    val t = arr.optDouble(1, Double.NaN).toFloat()
    val r = arr.optDouble(2, Double.NaN).toFloat()
    val b = arr.optDouble(3, Double.NaN).toFloat()
    if (l.isNaN() || t.isNaN() || r.isNaN() || b.isNaN()) return null
    val cl = l.coerceIn(0f, 0.96f)
    val ct = t.coerceIn(0f, 0.96f)
    val cr = r.coerceIn(cl + 0.02f, 1f)
    val cb = b.coerceIn(ct + 0.02f, 1f)
    return NormalizedFaceBox(cl, ct, cr, cb)
}
