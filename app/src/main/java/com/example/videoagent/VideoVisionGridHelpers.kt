package com.example.videoagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class GridFrameTileHint(
    val timestampMs: Long,
    val faces: List<NormalizedFaceBox> = emptyList(),
    val leftWrist: NormalizedPoint? = null,
    val rightWrist: NormalizedPoint? = null
)

/**
 * Generates temporary coordinate-gridded frame / multi-frame contact strip JPEGs sent solely to
 * the configured Vision Analysis model — never alters the user's video.
 */
object VideoVisionGridHelpers {

    suspend fun renderCoordinateGridFromVideoWindow(
        videoFile: File,
        startMs: Long,
        endMs: Long,
        frameCount: Int,
        outputJpegFile: File,
        hintsByTimestampMs: Map<Long, GridFrameTileHint> = emptyMap(),
        maxTileWidth: Int = 640
    ): Result<List<Long>> = withContext(Dispatchers.IO) {
        if (!videoFile.exists()) {
            return@withContext Result.failure(IllegalArgumentException("Source video missing."))
        }
        val retriever = MediaMetadataRetriever()
        val tiles = mutableListOf<Pair<Long, Bitmap>>()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(100L) ?: 1000L
            val safeStart = startMs.coerceIn(0L, max(0L, durMs - 50L))
            val safeEnd = endMs.coerceIn(safeStart, durMs)
            val count = frameCount.coerceIn(1, 6)
            val timestamps = if (count == 1 || safeEnd - safeStart < 120L) {
                listOf((safeStart + safeEnd) / 2L)
            } else {
                val step = (safeEnd - safeStart).toDouble() / (count - 1).toDouble()
                (0 until count).map { i -> (safeStart + (step * i)).toLong().coerceIn(0L, durMs - 1L) }.distinct()
            }

            for (ts in timestamps) {
                val raw = retriever.getFrameAtTime(ts * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(ts * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val scale = if (raw.width > maxTileWidth) maxTileWidth.toFloat() / raw.width.toFloat() else 1f
                val scaled = if (scale < 0.99f) {
                    Bitmap.createScaledBitmap(
                        raw,
                        max(120, (raw.width * scale).roundToInt()),
                        max(120, (raw.height * scale).roundToInt()),
                        true
                    ).also { if (it !== raw) raw.recycle() }
                } else raw
                tiles += ts to scaled
            }

            if (tiles.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not extract any video frames in the requested window."))
            }

            val composed = composeGridStripBitmap(tiles, hintsByTimestampMs)
            outputJpegFile.parentFile?.mkdirs()
            FileOutputStream(outputJpegFile).use { fos ->
                composed.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            composed.recycle()
            Result.success(tiles.map { it.first })
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tiles.forEach { runCatching { if (!it.second.isRecycled) it.second.recycle() } }
            runCatching { retriever.release() }
        }
    }

    suspend fun renderCoordinateGridFromImage(
        imageFile: File,
        outputJpegFile: File,
        timestampMs: Long,
        hint: GridFrameTileHint? = null,
        maxWidth: Int = 960
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = android.graphics.BitmapFactory.decodeFile(imageFile.absolutePath)
                ?: error("Could not decode image: ${imageFile.name}")
            val scale = if (raw.width > maxWidth) maxWidth.toFloat() / raw.width.toFloat() else 1f
            val scaled = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(
                    raw,
                    max(160, (raw.width * scale).roundToInt()),
                    max(160, (raw.height * scale).roundToInt()),
                    true
                ).also { if (it !== raw) raw.recycle() }
            } else raw
            val hints = if (hint != null) mapOf(timestampMs to hint) else emptyMap()
            val composed = composeGridStripBitmap(listOf(timestampMs to scaled), hints)
            scaled.recycle()
            outputJpegFile.parentFile?.mkdirs()
            FileOutputStream(outputJpegFile).use { fos ->
                composed.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            composed.recycle()
        }
    }

    /**
     * Packs up to 4 rendered composite preview frames onto a single gridded QA contact sheet JPEG
     * so the Vision AI can verify pacing, color harmony, overlap, and safe zones in one API call.
     */
    suspend fun renderBatchPreviewContactSheet(
        tilesWithTimestamps: List<Pair<Long, File>>,
        outputJpegFile: File,
        maxTileWidth: Int = 560
    ): Result<List<Long>> = withContext(Dispatchers.IO) {
        val loaded = mutableListOf<Pair<Long, Bitmap>>()
        try {
            for ((tsMs, file) in tilesWithTimestamps.take(4)) {
                if (!file.exists()) continue
                val raw = android.graphics.BitmapFactory.decodeFile(file.absolutePath) ?: continue
                val scale = if (raw.width > maxTileWidth) maxTileWidth.toFloat() / raw.width.toFloat() else 1f
                val scaled = if (scale < 0.99f) {
                    Bitmap.createScaledBitmap(
                        raw,
                        max(160, (raw.width * scale).roundToInt()),
                        max(160, (raw.height * scale).roundToInt()),
                        true
                    ).also { if (it !== raw) raw.recycle() }
                } else raw
                loaded += tsMs to scaled
            }
            if (loaded.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No preview frame files available for batch QA contact sheet."))
            }
            val composed = composeGridStripBitmap(loaded, emptyMap())
            outputJpegFile.parentFile?.mkdirs()
            FileOutputStream(outputJpegFile).use { fos ->
                composed.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            composed.recycle()
            Result.success(loaded.map { it.first })
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            loaded.forEach { runCatching { if (!it.second.isRecycled) it.second.recycle() } }
        }
    }

    private fun composeGridStripBitmap(
        tiles: List<Pair<Long, Bitmap>>,
        hintsByTimestampMs: Map<Long, GridFrameTileHint>
    ): Bitmap {
        val count = tiles.size
        val cols = when {
            count == 1 -> 1
            count == 2 -> 2
            count <= 4 -> 2
            else -> 3
        }
        val rows = ceil(count / cols.toFloat()).toInt()
        val tileW = tiles.maxOf { it.second.width }
        val tileH = tiles.maxOf { it.second.height }
        val gap = 12
        val totalW = cols * tileW + (cols + 1) * gap
        val totalH = rows * tileH + (rows + 1) * gap

        val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(12, 16, 22))

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 0, 235, 195)
            strokeWidth = max(1.2f, tileW / 380f)
            style = Paint.Style.STROKE
        }
        val majorGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 255, 212, 59)
            strokeWidth = max(2f, tileW / 280f)
            style = Paint.Style.STROKE
        }
        val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(15f, tileW / 28f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
        }
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 8, 12, 18)
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 240, 175)
            textSize = max(18f, tileW / 22f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val faceBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 92, 138)
            strokeWidth = max(2.2f, tileW / 220f)
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val wristPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 0, 229, 255)
            style = Paint.Style.FILL
        }

        tiles.forEachIndexed { idx, (tsMs, bmp) ->
            val col = idx % cols
            val row = idx / cols
            val left = gap + col * (tileW + gap)
            val top = gap + row * (tileH + gap)
            val dst = Rect(left, top, left + tileW, top + tileH)
            canvas.drawBitmap(bmp, null, dst, null)

            // Draw normalized 0.1..0.9 coordinate grid (major lines at 0.5)
            for (step in 1..9) {
                val frac = step / 10f
                val gx = left + tileW * frac
                val gy = top + tileH * frac
                val paint = if (step == 5) majorGridPaint else gridPaint
                canvas.drawLine(gx, top.toFloat(), gx, (top + tileH).toFloat(), paint)
                canvas.drawLine(left.toFloat(), gy, (left + tileW).toFloat(), gy, paint)
                if (step % 2 == 0) {
                    val lbl = String.format(Locale.US, "%.1f", frac)
                    canvas.drawText(lbl, gx - axisTextPaint.measureText(lbl) * 0.5f, top + axisTextPaint.textSize + 4f, axisTextPaint)
                    canvas.drawText(lbl, left + 5f, gy + axisTextPaint.textSize * 0.35f, axisTextPaint)
                }
            }

            // Optional ML Kit hints (nearest timestamp within 450ms)
            val hint = hintsByTimestampMs.entries
                .minByOrNull { kotlin.math.abs(it.key - tsMs) }
                ?.takeIf { kotlin.math.abs(it.key - tsMs) <= 450L }
                ?.value
            if (hint != null) {
                hint.faces.forEach { f ->
                    val r = RectF(
                        left + f.left * tileW,
                        top + f.top * tileH,
                        left + f.right * tileW,
                        top + f.bottom * tileH
                    )
                    canvas.drawRect(r, faceBoxPaint)
                }
                hint.leftWrist?.let { pt ->
                    val px = left + pt.x * tileW
                    val py = top + pt.y * tileH
                    canvas.drawCircle(px, py, max(7f, tileW / 55f), wristPaint)
                    canvas.drawText("L", px + 10f, py - 6f, axisTextPaint)
                }
                hint.rightWrist?.let { pt ->
                    val px = left + pt.x * tileW
                    val py = top + pt.y * tileH
                    canvas.drawCircle(px, py, max(7f, tileW / 55f), wristPaint)
                    canvas.drawText("R", px + 10f, py - 6f, axisTextPaint)
                }
            }

            // Crisp timestamp badge
            val sec = tsMs / 1000.0
            val tsLabel = String.format(Locale.US, "#%d %.2fs", idx + 1, sec)
            val tw = badgeTextPaint.measureText(tsLabel)
            val pad = 8f
            val br = RectF(
                left + 8f,
                top + tileH - badgeTextPaint.textSize - pad * 2.2f,
                left + 8f + tw + pad * 2f,
                top + tileH - 8f
            )
            canvas.drawRoundRect(br, 8f, 8f, badgeBgPaint)
            canvas.drawText(tsLabel, br.left + pad, br.bottom - pad * 0.9f, badgeTextPaint)
        }
        return out
    }

    fun buildStructuredVisionPrompt(
        userFocusQuestion: String,
        transcriptContext: String,
        timestampsMs: List<Long>,
        mode: String,
        knownEntitiesContext: String = ""
    ): String {
        val tsDesc = timestampsMs.mapIndexed { idx, ms ->
            "#${idx + 1}=${String.format(Locale.US, "%.2fs (%dms)", ms / 1000.0, ms)}"
        }.joinToString(", ")
        val continuityBlock = if (knownEntitiesContext.isNotBlank()) {
            "\n            Continuity memory from earlier frames: $knownEntitiesContext"
        } else ""
        val isQa = mode.contains("QA", ignoreCase = true) || mode.equals("PREVIEW", ignoreCase = true)
        val isUiTutorial = mode.contains("UI", ignoreCase = true) || mode.contains("TUTORIAL", ignoreCase = true) || mode.contains("SCREEN", ignoreCase = true)
        val uiTutorialBlock = if (isUiTutorial) {
            """
            UI_TUTORIAL & 2D SCREEN-RECORDING RULES (CRITICAL):
            - Classify each tile span into TALKING_HEAD, SCREEN_RECORD_2D, or HYBRID inside "scene_mode_segments".
            - Locate every clickable button, app icon, tab, menu item, toggle, or input referenced in the narration with exact normalized [left, top, right, bottom] coordinates in "ui_targets".
            - For fast-paced tutorials where the speaker taps right after speaking, set "pre_tap_ms" to ~200-350ms BEFORE the screen changes/tap happens so the editor can insert a Freeze-Frame hold and draw the spotlight box + animated arrow FIRST!
            - Recommend PAUSE_AUDIO when narration moves faster than visual steps; recommend KEEP_VOICE_RUNNING when the speaker is still finishing a sentence during the visual hold.
            """.trimIndent()
        } else {
            """
            CONTENT KIND & DEPTH LAYER RULE:
            - Classify the clip in "content_kind" (TALKING_HEAD | SCREEN_RECORD_2D | HYBRID) and list spans in "scene_mode_segments" if mixed.
            - If a talking-head speaker mentions an iconic hero keyword (movie, product, brand, city, core topic) with clean upper/mid background, set "behind_subject_candidate" so a liquid-glass hero title can sit BEHIND the speaker's head/shoulders!
            """.trimIndent()
        }
        return """
            You are an expert Video Editing Visual Director (v$VIDEO_AGENT_VERSION), Entity Identifier, UI Grounder & Coordinate Locator.
            Each image tile has a normalized 0.0..1.0 coordinate grid (X=left->right, Y=top->bottom; yellow line is 0.5 center).
            Dashed pink rectangles (if shown) are ML Kit face detections; cyan dots L/R are detected left/right wrists.
            Tiles in order: [$tsDesc].
            Mode: $mode.
            Transcript/Story context: ${transcriptContext.ifBlank { "(none)" }}$continuityBlock
            Specific director question: ${userFocusQuestion.ifBlank { "Analyze visible subject, content kind (talking head vs 2D screen record vs hybrid), famous/public figures, brands/logos/products, clickable UI buttons/icons, emotion/energy, gestures, on-screen text, lighting contrast, behind-subject hero word opportunities, and best overlay placement." }}
            ENTITY & FAMOUS FACE RULES (CRITICAL — ZERO HALLUCINATION):
            - If a clearly recognizable famous person / public figure (actor, athlete, CEO, scientist, politician, creator, musician) appears, list them in "recognized_people" with their exact name, concise role_or_title, is_famous=true, normalized face_box, and honest confidence (0.0..1.0).
            - NEVER guess a private individual's name or uncertain lookalike. If unsure, omit them or set confidence < 0.50. Only confidence >= 0.75 will trigger an intro card.
            - Report clearly visible brands, logos, products, software UIs, games, or devices in "visible_entities".
            - Report any existing legible on-screen text/captions/watermarks in "visible_text" so graphics never duplicate or overlap them.
            - Assess the speaker's facial emotion & energy level in "emotion_energy" and scene lighting/contrast in "lighting_and_contrast".
            $uiTutorialBlock
            ${if (isQa) "QA CHECKLIST: Flag any subtitle/callout overlap over the speaker's face, RTL alignment clipping, mismatched progress bar vs subtitle color harmony, excessive clutter, poor text contrast against background, unreadable behind-subject text, or graphics placed inside Reels/Shorts right-edge UI buttons (x > 0.86, y > 0.45) or bottom UI area (y > 0.87) inside preview_qa_issues." else ""}

            Return ONLY valid JSON with these exact keys:
            {
              "scene_summary": "concise factual description of what happens across the tiles",
              "content_kind": "TALKING_HEAD|SCREEN_RECORD_2D|HYBRID",
              "scene_mode_segments": [
                {"start_ms": 0, "end_ms": 0, "mode": "TALKING_HEAD|SCREEN_RECORD_2D|HYBRID", "confidence": 0.9, "note": ""}
              ],
              "worthy_to_edit": true,
              "worth_reason": "why this moment does or does not deserve a graphic edit",
              "behind_subject_candidate": {
                "worthy": false,
                "keyword": "",
                "y_fraction": 0.28,
                "reason": ""
              },
              "ui_targets": [
                {
                  "label": "App icon / Button / Menu option name",
                  "left": 0.0,
                  "top": 0.0,
                  "right": 0.0,
                  "bottom": 0.0,
                  "pre_tap_ms": 0,
                  "tap_ms": 0,
                  "recommended_action": "FREEZE_SPOTLIGHT|TAP_RIPPLE|ARROW_ONLY",
                  "confidence": 0.9
                }
              ],
              "recommended_freeze_frames": [
                {
                  "at_ms": 0,
                  "tap_ms": 0,
                  "duration_ms": 1600,
                  "audio_mode": "PAUSE_AUDIO|KEEP_VOICE_RUNNING",
                  "label": "target button label",
                  "spotlight_rect": {"left": 0.0, "top": 0.0, "right": 0.0, "bottom": 0.0}
                }
              ],
              "recognized_people": [
                {
                  "name": "Exact Name (only if confident; never guess)",
                  "role_or_title": "short profession/title",
                  "is_famous": true,
                  "confidence": 0.9,
                  "face_box": {"left": 0.3, "top": 0.15, "right": 0.6, "bottom": 0.55},
                  "notes": "optional brief context"
                }
              ],
              "visible_entities": [
                {
                  "name": "Brand, logo, product, app, device, or game name",
                  "category": "brand|logo|product|software|device|vehicle|game|object",
                  "confidence": 0.88,
                  "left": 0.0,
                  "top": 0.0,
                  "right": 0.0,
                  "bottom": 0.0
                }
              ],
              "emotion_energy": {
                "dominant_emotion": "explaining|excited|shock|serious|laughing|calm|urgent|dramatic",
                "energy_level": 0.65,
                "expression_note": "brief facial expression & body language cue"
              },
              "visible_text": [
                {
                  "text": "legible text already on screen",
                  "role": "title|caption|ui|watermark|sign",
                  "left": 0.0,
                  "top": 0.0,
                  "right": 0.0,
                  "bottom": 0.0
                }
              ],
              "lighting_and_contrast": {
                "mood": "bright|balanced|moody|dark|neon",
                "suggested_text_tone": "LIGHT|DARK",
                "needs_scrim": false
              },
              "gesture_tracking": {
                "hands_raised_detected": false,
                "gesture_start_ms": 0,
                "gesture_end_ms": 0,
                "left_hand_anchor": {"x": 0.0, "y": 0.0},
                "right_hand_anchor": {"x": 0.0, "y": 0.0},
                "note": "describe movement direction across tiles"
              },
              "detected_regions": [
                {
                  "label": "face|gameplay_pip|screen|product|hand_left|hand_right|empty_space|existing_graphic|ui_button",
                  "left": 0.0,
                  "top": 0.0,
                  "right": 0.0,
                  "bottom": 0.0,
                  "confidence": 0.9
                }
              ],
              "recommended_anchors": [
                {
                  "purpose": "headline_above_head|left_option|right_option|person_intro|gameplay_title|pointer_target|behind_subject_title",
                  "x_fraction": 0.5,
                  "y_fraction": 0.16,
                  "reason": "short placement justification avoiding faces and clutter"
                }
              ],
              "preview_qa_issues": []
            }
        """.trimIndent()
    }
}
