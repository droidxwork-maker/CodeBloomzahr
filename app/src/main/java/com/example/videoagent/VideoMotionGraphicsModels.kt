package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max

/**
 * 14 animated data visualization / chart types rendered smoothly frame-by-frame via Canvas + PathMeasure.
 */
enum class ChartType(val label: String) {
    LINE_TREND("Animated Line Trend Chart"),
    LINE_DECLINE("Declining Market Curve + Down Arrow"),
    LINE_RISE("Rising Growth Curve + Up Arrow"),
    BAR_VERTICAL("Staggered Vertical Bar Chart"),
    BAR_HORIZONTAL("Horizontal Ranking Bars"),
    AREA_SPARKLINE("Compact Glowing Area Sparkline"),
    DONUT_PROGRESS("Animated Circular Donut Progress"),
    SEMI_GAUGE("Semi-Circle Gauge / Dial Meter"),
    COMPARE_DUAL_BAR("Dual A vs B Metric Comparison Bars"),
    CANDLE_PULSE("Market Candlestick Pulse + Arrow"),
    FUNNEL_CHART("Conversion / Stage Funnel Chart"),
    PIE_BREAKDOWN("Multi-Slice Pie Breakdown"),
    HORIZONTAL_TIMELINE("Horizontal Milestone Timeline"),
    SCORECARD_TABLE("Multi-Row Comparison Scorecard"),
    RADAR_SPIDER("Multi-Axis Radar / Spider Chart"),
    DELTA_BADGE("KPI Metric + Growth Delta Pill"),
    STOPWATCH_RING("Animated Countdown / Timer Ring"),
    AUDIO_SPECTRUM("Audio Equalizer Spectrum Bars"),
    HEAT_MATRIX("2x2 Strategic Quadrant Matrix");

    companion object {
        fun fromString(raw: String?): ChartType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "LINE", "TREND", "GRAPH", "CURVE" -> LINE_TREND
                    "DECLINE", "DROP", "FALL", "DOWN", "CRASH", "BEAR", "DOLLAR_DROP", "INFLATION_DOWN" -> LINE_DECLINE
                    "RISE", "GROWTH", "UP", "SURGE", "BULL", "PROFIT", "SPIKE" -> LINE_RISE
                    "BAR", "BARS", "COLUMN", "HISTOGRAM" -> BAR_VERTICAL
                    "HBAR", "RANK", "RANKING", "LIST_BAR" -> BAR_HORIZONTAL
                    "SPARKLINE", "AREA", "MINI_CHART" -> AREA_SPARKLINE
                    "DONUT", "RING", "CIRCLE_CHART", "PERCENT_RING" -> DONUT_PROGRESS
                    "GAUGE", "DIAL", "SPEEDOMETER", "METER", "RISK_METER" -> SEMI_GAUGE
                    "DUAL", "VS_BAR", "COMPARE_BAR", "BEFORE_AFTER" -> COMPARE_DUAL_BAR
                    "CANDLE", "CANDLESTICK", "STOCK", "CRYPTO", "FOREX" -> CANDLE_PULSE
                    "FUNNEL", "PIPELINE", "CONVERSION", "STAGES" -> FUNNEL_CHART
                    "PIE", "PIE_CHART", "BREAKDOWN", "SHARE", "SLICE", "SLICES" -> PIE_BREAKDOWN
                    "TIMELINE", "ROADMAP", "MILESTONE", "MILESTONES", "HISTORY_LINE" -> HORIZONTAL_TIMELINE
                    "SCORECARD", "TABLE", "SCORE_TABLE", "SPECS", "MATRIX", "COMPARE_TABLE" -> SCORECARD_TABLE
                    "RADAR", "SPIDER", "SKILLS", "POLYGON" -> RADAR_SPIDER
                    "DELTA", "KPI_DELTA", "GROWTH_BADGE", "CHANGE" -> DELTA_BADGE
                    "STOPWATCH", "TIMER", "COUNTDOWN_RING", "CLOCK" -> STOPWATCH_RING
                    "SPECTRUM", "EQUALIZER", "EQ_BARS", "AUDIO_BARS" -> AUDIO_SPECTRUM
                    "HEAT", "HEATMAP", "QUADRANT", "GRID_2X2" -> HEAT_MATRIX
                    else -> LINE_TREND
                }
        }
    }
}

enum class ChartCardStyle(val label: String) {
    GLASS("Frosted Glass Panel"),
    DARK("Studio Dark Slate"),
    NEON("Cyber Neon Frame"),
    MINIMAL("Transparent Minimal");

    companion object {
        fun fromString(raw: String?): ChartCardStyle {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "FROSTED", "GLASS_CARD" -> GLASS
                    "CYBER", "GLOW" -> NEON
                    "NONE", "CLEAN", "TRANSPARENT" -> MINIMAL
                    else -> GLASS
                }
        }
    }
}

enum class ChartArrowDirection {
    AUTO,
    UP,
    DOWN,
    NONE;

    companion object {
        fun fromString(raw: String?): ChartArrowDirection =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

/**
 * Animated vector chart / data visualization overlay synchronized to the video timeline.
 * Supports rising/falling market curves with animated arrowheads, bars, gauges, donuts, and candlesticks.
 */
data class AnimatedChartItem(
    val id: String = "cht_${UUID.randomUUID().toString().take(6)}",
    val chartType: ChartType = ChartType.LINE_TREND,
    val title: String = "",
    val subtitle: String = "",
    val values: List<Double> = emptyList(),
    val labels: List<String> = emptyList(),
    val unitPrefix: String = "",
    val unitSuffix: String = "",
    val highlightText: String = "",
    val arrowDirection: ChartArrowDirection = ChartArrowDirection.AUTO,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.72f,
    val yFraction: Float = 0.36f,
    val widthFraction: Float = 0.38f,
    val heightFraction: Float = 0.24f,
    val accentColorHex: String = "#00E5A3",
    val secondaryColorHex: String = "#FF4757",
    val showGrid: Boolean = true,
    val showValues: Boolean = true,
    val cardStyle: ChartCardStyle = ChartCardStyle.GLASS,
    val drawEndFraction: Float = 0.65f,
    val animation: AnimationPreset = AnimationPreset.POP,
    val keyframes: List<OverlayKeyframe> = emptyList(),
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun effectiveValues(): List<Double> {
        if (values.isNotEmpty()) return values
        return when (chartType) {
            ChartType.LINE_DECLINE -> listOf(100.0, 92.0, 95.0, 74.0, 68.0, 46.0, 32.0)
            ChartType.LINE_RISE -> listOf(22.0, 34.0, 29.0, 52.0, 64.0, 81.0, 98.0)
            ChartType.DONUT_PROGRESS -> listOf(78.0, 100.0)
            ChartType.SEMI_GAUGE -> listOf(72.0, 100.0)
            ChartType.COMPARE_DUAL_BAR -> listOf(38.0, 89.0)
            ChartType.CANDLE_PULSE -> listOf(58.0, 66.0, 52.0, 44.0, 48.0, 31.0, 26.0)
            ChartType.FUNNEL_CHART -> listOf(100.0, 68.0, 42.0, 19.0)
            ChartType.PIE_BREAKDOWN -> listOf(42.0, 28.0, 18.0, 12.0)
            ChartType.HORIZONTAL_TIMELINE -> listOf(1.0, 2.0, 3.0, 4.0)
            ChartType.SCORECARD_TABLE -> listOf(92.0, 78.0, 64.0, 88.0)
            else -> listOf(24.0, 42.0, 36.0, 58.0, 74.0, 69.0, 92.0)
        }
    }

    fun resolvedArrowDirection(): ChartArrowDirection {
        if (arrowDirection != ChartArrowDirection.AUTO) return arrowDirection
        return when (chartType) {
            ChartType.LINE_DECLINE -> ChartArrowDirection.DOWN
            ChartType.LINE_RISE -> ChartArrowDirection.UP
            ChartType.LINE_TREND, ChartType.AREA_SPARKLINE, ChartType.CANDLE_PULSE -> {
                val vals = effectiveValues()
                if (vals.size >= 2) {
                    when {
                        vals.last() > vals.first() * 1.02 -> ChartArrowDirection.UP
                        vals.last() < vals.first() * 0.98 -> ChartArrowDirection.DOWN
                        else -> ChartArrowDirection.NONE
                    }
                } else ChartArrowDirection.NONE
            }
            else -> ChartArrowDirection.NONE
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("chartType", chartType.name)
        .put("title", title)
        .put("subtitle", subtitle)
        .put("values", JSONArray().apply { values.forEach { put(it) } })
        .put("labels", JSONArray().apply { labels.forEach { put(it) } })
        .put("unitPrefix", unitPrefix)
        .put("unitSuffix", unitSuffix)
        .put("highlightText", highlightText)
        .put("arrowDirection", arrowDirection.name)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("widthFraction", widthFraction.toDouble())
        .put("heightFraction", heightFraction.toDouble())
        .put("accentColorHex", accentColorHex)
        .put("secondaryColorHex", secondaryColorHex)
        .put("showGrid", showGrid)
        .put("showValues", showValues)
        .put("cardStyle", cardStyle.name)
        .put("drawEndFraction", drawEndFraction.toDouble())
        .put("animation", animation.name)
        .put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): AnimatedChartItem {
            val valsArr = obj.optJSONArray("values")
            val parsedVals = buildList {
                if (valsArr != null) {
                    for (i in 0 until valsArr.length()) {
                        val v = valsArr.optDouble(i, Double.NaN)
                        if (!v.isNaN() && v.isFinite()) add(v)
                    }
                }
            }
            val lblsArr = obj.optJSONArray("labels")
            val parsedLabels = buildList {
                if (lblsArr != null) {
                    for (i in 0 until lblsArr.length()) {
                        add(lblsArr.optString(i, ""))
                    }
                }
            }
            val s = obj.optLong("startMs", obj.optLong("start_ms", 0L)).coerceAtLeast(0L)
            val e = max(s + 500L, obj.optLong("endMs", obj.optLong("end_ms", s + 3200L)))
            return AnimatedChartItem(
                id = obj.optString("id", "cht_${UUID.randomUUID().toString().take(6)}"),
                chartType = ChartType.fromString(obj.optString("chartType", obj.optString("chart_type", "LINE_TREND"))),
                title = obj.optString("title", ""),
                subtitle = obj.optString("subtitle", ""),
                values = parsedVals,
                labels = parsedLabels,
                unitPrefix = obj.optString("unitPrefix", obj.optString("unit_prefix", "")),
                unitSuffix = obj.optString("unitSuffix", obj.optString("unit_suffix", "")),
                highlightText = obj.optString("highlightText", obj.optString("highlight_text", "")),
                arrowDirection = ChartArrowDirection.fromString(obj.optString("arrowDirection", obj.optString("arrow_direction", "AUTO"))),
                startMs = s,
                endMs = e,
                xFraction = obj.optDouble("xFraction", obj.optDouble("x_fraction", 0.72)).toFloat().coerceIn(0.10f, 0.90f),
                yFraction = obj.optDouble("yFraction", obj.optDouble("y_fraction", 0.36)).toFloat().coerceIn(0.10f, 0.88f),
                widthFraction = obj.optDouble("widthFraction", obj.optDouble("width_fraction", 0.38)).toFloat().coerceIn(0.18f, 0.88f),
                heightFraction = obj.optDouble("heightFraction", obj.optDouble("height_fraction", 0.24)).toFloat().coerceIn(0.12f, 0.62f),
                accentColorHex = obj.optString("accentColorHex", obj.optString("accent_color_hex", "#00E5A3")),
                secondaryColorHex = obj.optString("secondaryColorHex", obj.optString("secondary_color_hex", "#FF4757")),
                showGrid = obj.optBoolean("showGrid", obj.optBoolean("show_grid", true)),
                showValues = obj.optBoolean("showValues", obj.optBoolean("show_values", true)),
                cardStyle = ChartCardStyle.fromString(obj.optString("cardStyle", obj.optString("card_style", "GLASS"))),
                drawEndFraction = obj.optDouble("drawEndFraction", obj.optDouble("draw_end_fraction", 0.65)).toFloat().coerceIn(0.20f, 0.92f),
                animation = AnimationPreset.fromString(obj.optString("animation", "POP")),
                keyframes = OverlayKeyframe.parseList(obj.optJSONArray("keyframes")),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", obj.optString("anchor_space", "SOURCE_TIME")))
            )
        }
    }
}

/**
 * 16 PathMeasure-animated draw-on shapes, arrows, stamps, and tutorial annotations.
 */
enum class DrawOnShapeType(val label: String) {
    CROSS_OUT_X("Hand-Drawn Animated X Cross-Out"),
    CHECKMARK("Animated Checkmark Stroke"),
    CIRCLE_LOOP("Animated Highlight Circle Loop"),
    UNDERLINE_SWEEP("Sweeping Underline Brush"),
    STRIKETHROUGH("Animated Strikethrough Line"),
    ARROW_CURVED("Curved Bezier Connector Arrow"),
    ARROW_STRAIGHT("Straight Directional Arrow"),
    ARROW_DECLINE("Crashing Downward Trend Arrow"),
    ARROW_RISE("Skyrocketing Upward Trend Arrow"),
    BRACKET_HIGHLIGHT("Editorial Bracket Highlight"),
    RECTANGLE_BOX("Animated Outline Box Frame"),
    PLUS_BURST("Accent Plus / Sparkle Ticks"),
    WARNING_TRIANGLE("Drawn Warning Alert Triangle"),
    HEARTBEAT_PULSE("Animated Pulse / EKG Wave"),
    TAP_RIPPLE("Touch / Tap Ripple Rings"),
    POINTER_CLICK_ARROW("Animated Cursor & Click Pointer"),
    SWIPE_GESTURE("Mobile Swipe Gesture Trail"),
    DOUBLE_TAP_HEART("Double-Tap Heart Burst"),
    MAGNIFIER_LOUPE("Magnifying Glass Detail Loupe"),
    HAND_DRAWN_STAR("Hand-Drawn Animated Star"),
    STEP_CONNECTOR("Dashed Step Connector Curve"),
    BRACKET_CURLY("Editorial Curly Brace Highlight");

    companion object {
        fun fromString(raw: String?): DrawOnShapeType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "X", "CROSS", "REJECT", "NO", "WRONG", "CROSS_X" -> CROSS_OUT_X
                    "CHECK", "TICK", "YES", "OK", "APPROVE", "CORRECT" -> CHECKMARK
                    "CIRCLE", "OVAL", "LOOP", "RING_DRAW", "HIGHLIGHT_CIRCLE" -> CIRCLE_LOOP
                    "UNDERLINE", "SWEEP", "LINE_UNDER" -> UNDERLINE_SWEEP
                    "STRIKE", "LINE_THROUGH", "CANCEL" -> STRIKETHROUGH
                    "CURVED_ARROW", "BEZIER_ARROW", "CONNECTOR" -> ARROW_CURVED
                    "ARROW", "POINTER", "STRAIGHT_ARROW" -> ARROW_STRAIGHT
                    "DOWN_ARROW", "CRASH_ARROW", "FALL_ARROW", "DROP_ARROW" -> ARROW_DECLINE
                    "UP_ARROW", "RISE_ARROW", "GROWTH_ARROW", "SURGE_ARROW" -> ARROW_RISE
                    "BRACKET", "BRACE" -> BRACKET_HIGHLIGHT
                    "RECT", "BOX", "OUTLINE", "FRAME_DRAW" -> RECTANGLE_BOX
                    "PLUS", "BURST", "TICKS" -> PLUS_BURST
                    "WARNING", "ALERT", "TRIANGLE" -> WARNING_TRIANGLE
                    "PULSE", "EKG", "HEARTBEAT", "WAVE" -> HEARTBEAT_PULSE
                    "TAP", "RIPPLE", "TOUCH", "CLICK_RING", "TOUCH_RIPPLE" -> TAP_RIPPLE
                    "CURSOR", "CLICK", "POINTER_ARROW", "CLICK_ARROW", "HAND_POINTER" -> POINTER_CLICK_ARROW
                    "SWIPE", "DRAG_GESTURE", "GESTURE" -> SWIPE_GESTURE
                    "HEART", "LIKE", "DOUBLE_TAP" -> DOUBLE_TAP_HEART
                    "MAGNIFIER", "LOUPE", "ZOOM_RING" -> MAGNIFIER_LOUPE
                    "STAR", "FAVORITE_DRAW" -> HAND_DRAWN_STAR
                    "STEP_LINE", "FLOW_LINE" -> STEP_CONNECTOR
                    "CURLY", "CURLY_BRACE" -> BRACKET_CURLY
                    else -> CROSS_OUT_X
                }
        }
    }
}

data class DrawOnShapeItem(
    val id: String = "shp_${UUID.randomUUID().toString().take(6)}",
    val shapeType: DrawOnShapeType = DrawOnShapeType.CROSS_OUT_X,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val targetXFraction: Float = 0.5f,
    val targetYFraction: Float = 0.5f,
    val widthFraction: Float = 0.18f,
    val heightFraction: Float = 0.14f,
    val colorHex: String = "#FF4757",
    val strokeWidthFraction: Float = 0.014f,
    val drawDurationMs: Long = 420L,
    val rotationDegrees: Float = 0f,
    val filled: Boolean = false,
    val glowEnabled: Boolean = true,
    val label: String = "",
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val depthLayer: OverlayDepthLayer = OverlayDepthLayer.FOREGROUND
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("shapeType", shapeType.name)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("targetXFraction", targetXFraction.toDouble())
        .put("targetYFraction", targetYFraction.toDouble())
        .put("widthFraction", widthFraction.toDouble())
        .put("heightFraction", heightFraction.toDouble())
        .put("colorHex", colorHex)
        .put("strokeWidthFraction", strokeWidthFraction.toDouble())
        .put("drawDurationMs", drawDurationMs)
        .put("rotationDegrees", rotationDegrees.toDouble())
        .put("filled", filled)
        .put("glowEnabled", glowEnabled)
        .put("label", label)
        .put("anchorSpace", anchorSpace.name)
        .put("depthLayer", depthLayer.name)

    companion object {
        fun fromJson(obj: JSONObject): DrawOnShapeItem {
            val s = obj.optLong("startMs", obj.optLong("start_ms", 0L)).coerceAtLeast(0L)
            val e = max(s + 250L, obj.optLong("endMs", obj.optLong("end_ms", s + 1800L)))
            val x = obj.optDouble("xFraction", obj.optDouble("x_fraction", 0.5)).toFloat().coerceIn(0.04f, 0.96f)
            val y = obj.optDouble("yFraction", obj.optDouble("y_fraction", 0.5)).toFloat().coerceIn(0.04f, 0.96f)
            return DrawOnShapeItem(
                id = obj.optString("id", "shp_${UUID.randomUUID().toString().take(6)}"),
                shapeType = DrawOnShapeType.fromString(obj.optString("shapeType", obj.optString("shape_type", "CROSS_OUT_X"))),
                startMs = s,
                endMs = e,
                xFraction = x,
                yFraction = y,
                targetXFraction = obj.optDouble("targetXFraction", obj.optDouble("target_x_fraction", x.toDouble())).toFloat().coerceIn(0.04f, 0.96f),
                targetYFraction = obj.optDouble("targetYFraction", obj.optDouble("target_y_fraction", y.toDouble())).toFloat().coerceIn(0.04f, 0.96f),
                widthFraction = obj.optDouble("widthFraction", obj.optDouble("width_fraction", 0.18)).toFloat().coerceIn(0.04f, 0.90f),
                heightFraction = obj.optDouble("heightFraction", obj.optDouble("height_fraction", 0.14)).toFloat().coerceIn(0.03f, 0.80f),
                colorHex = obj.optString("colorHex", obj.optString("color_hex", "#FF4757")),
                strokeWidthFraction = obj.optDouble("strokeWidthFraction", obj.optDouble("stroke_width_fraction", 0.014)).toFloat().coerceIn(0.004f, 0.045f),
                drawDurationMs = obj.optLong("drawDurationMs", obj.optLong("draw_duration_ms", 420L)).coerceIn(120L, 2500L),
                rotationDegrees = obj.optDouble("rotationDegrees", obj.optDouble("rotation_degrees", 0.0)).toFloat().coerceIn(-180f, 180f),
                filled = obj.optBoolean("filled", false),
                glowEnabled = obj.optBoolean("glowEnabled", obj.optBoolean("glow_enabled", true)),
                label = obj.optString("label", ""),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", obj.optString("anchor_space", "SOURCE_TIME"))),
                depthLayer = OverlayDepthLayer.fromString(obj.optString("depthLayer", obj.optString("depth_layer", "FOREGROUND")))
            )
        }
    }
}

/**
 * 11 true kinetic typography modes including liquid-glass behind-subject hero titles,
 * torn-paper cutout collages, and stop-motion editorial boil.
 */
enum class KineticTextMode(val label: String) {
    WORD_BY_WORD_POP("Word-by-Word Elastic Pop"),
    WORD_BY_WORD_SOLO("Solo Flash One Word at a Time"),
    WORD_SLIDE_UP("Words Slide Up Sequentially"),
    WORD_BLUR_IN("Soft Focus Cinematic Word Reveal"),
    STACKED_IMPACT("Stacked Poster Impact Build"),
    GLITCH_REVEAL("Cyber Glitch Word Reveal"),
    HIGHLIGHT_WIPE("Marker Highlight Swipe Build"),
    WAVE_STAGGER("Playful Bounce Wave Stagger"),
    LIQUID_GLASS_HERO("Liquid Glass Hero with Shimmer Sweep"),
    TORN_PAPER_CUTOUT("Torn Paper Collage Cutout Card"),
    STOP_MOTION_BOIL("Stop-Motion Hand-Cut Editorial Boil"),
    TYPEWRITER_CURSOR("Typewriter Reveal + Blinking Cursor"),
    TRACKING_EXPAND("Cinematic Letter-Spacing Expand"),
    GRADIENT_SWEEP("Smooth Karaoke Gradient Sweep"),
    DUAL_LANG_STACK("Bilingual Two-Line Stacked Title");

    companion object {
        fun fromString(raw: String?): KineticTextMode {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "WORD_POP", "POP", "WORDS" -> WORD_BY_WORD_POP
                    "SOLO", "SINGLE", "FLASH_WORD", "ONE_BY_ONE" -> WORD_BY_WORD_SOLO
                    "SLIDE_UP", "RISE", "SLIDE" -> WORD_SLIDE_UP
                    "BLUR", "SOFT", "CINEMA", "FADE" -> WORD_BLUR_IN
                    "STACK", "STACKED", "POSTER", "HORMOZI" -> STACKED_IMPACT
                    "GLITCH", "CYBER" -> GLITCH_REVEAL
                    "HIGHLIGHT", "MARKER", "WIPE" -> HIGHLIGHT_WIPE
                    "WAVE", "COMEDY", "BOUNCE" -> WAVE_STAGGER
                    "GLASS", "LIQUID_GLASS", "GLASS_HERO", "SHIMMER", "CRYSTAL", "FROSTED_HERO" -> LIQUID_GLASS_HERO
                    "PAPER", "TORN_PAPER", "CUTOUT", "COLLAGE", "RANSOM", "PAPER_CUTOUT", "NEWSPAPER" -> TORN_PAPER_CUTOUT
                    "BOIL", "STOP_MOTION", "HANDMADE", "JITTER", "PAPER_BOIL" -> STOP_MOTION_BOIL
                    "TYPEWRITER", "TYPING_CURSOR", "CURSOR_TYPE" -> TYPEWRITER_CURSOR
                    "TRACKING", "EXPAND", "CINEMA_TRACK" -> TRACKING_EXPAND
                    "SWEEP", "GRADIENT", "KARAOKE_SWEEP" -> GRADIENT_SWEEP
                    "DUAL_LANG", "BILINGUAL", "TWO_LANG" -> DUAL_LANG_STACK
                    else -> WORD_BY_WORD_POP
                }
        }
    }
}

enum class KineticBackdropMode {
    NONE,
    SOFT_SCRIM,
    GLASS_PILL,
    NEON_GLOW;

    companion object {
        fun fromString(raw: String?): KineticBackdropMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

data class KineticTextItem(
    val id: String = "kin_${UUID.randomUUID().toString().take(6)}",
    val text: String,
    val mode: KineticTextMode = KineticTextMode.WORD_BY_WORD_POP,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.42f,
    val fontScale: Float = 1.0f,
    val primaryColorHex: String = "#FFFFFF",
    val accentColorHex: String = "#FFD43B",
    val highlightWords: List<String> = emptyList(),
    val backdrop: KineticBackdropMode = KineticBackdropMode.NONE,
    val wordStaggerFraction: Float = 0.62f,
    val maxWidthFraction: Float = 0.82f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME,
    val depthLayer: OverlayDepthLayer = OverlayDepthLayer.FOREGROUND,
    val rotationDegrees: Float = 0f,
    val paperColorHex: String = "#F6F1E5",
    val tapeEnabled: Boolean = true,
    val stopMotionBoil: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("text", text)
        .put("mode", mode.name)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("fontScale", fontScale.toDouble())
        .put("primaryColorHex", primaryColorHex)
        .put("accentColorHex", accentColorHex)
        .put("highlightWords", JSONArray().apply { highlightWords.forEach { put(it) } })
        .put("backdrop", backdrop.name)
        .put("wordStaggerFraction", wordStaggerFraction.toDouble())
        .put("maxWidthFraction", maxWidthFraction.toDouble())
        .put("anchorSpace", anchorSpace.name)
        .put("depthLayer", depthLayer.name)
        .put("rotationDegrees", rotationDegrees.toDouble())
        .put("paperColorHex", paperColorHex)
        .put("tapeEnabled", tapeEnabled)
        .put("stopMotionBoil", stopMotionBoil)

    companion object {
        fun fromJson(obj: JSONObject): KineticTextItem? {
            val txt = obj.optString("text", "").trim()
            if (txt.isEmpty()) return null
            val hwArr = obj.optJSONArray("highlightWords") ?: obj.optJSONArray("highlight_words")
            val hw = buildList {
                if (hwArr != null) {
                    for (i in 0 until hwArr.length()) {
                        hwArr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
            val s = obj.optLong("startMs", obj.optLong("start_ms", 0L)).coerceAtLeast(0L)
            val e = max(s + 350L, obj.optLong("endMs", obj.optLong("end_ms", s + 2800L)))
            return KineticTextItem(
                id = obj.optString("id", "kin_${UUID.randomUUID().toString().take(6)}"),
                text = txt,
                mode = KineticTextMode.fromString(obj.optString("mode", "WORD_BY_WORD_POP")),
                startMs = s,
                endMs = e,
                xFraction = obj.optDouble("xFraction", obj.optDouble("x_fraction", 0.5)).toFloat().coerceIn(0.10f, 0.90f),
                yFraction = obj.optDouble("yFraction", obj.optDouble("y_fraction", 0.42)).toFloat().coerceIn(0.10f, 0.88f),
                fontScale = obj.optDouble("fontScale", obj.optDouble("font_scale", 1.0)).toFloat().coerceIn(0.55f, 2.2f),
                primaryColorHex = obj.optString("primaryColorHex", obj.optString("primary_color_hex", "#FFFFFF")),
                accentColorHex = obj.optString("accentColorHex", obj.optString("accent_color_hex", "#FFD43B")),
                highlightWords = hw,
                backdrop = KineticBackdropMode.fromString(obj.optString("backdrop", "NONE")),
                wordStaggerFraction = obj.optDouble("wordStaggerFraction", obj.optDouble("word_stagger_fraction", 0.62)).toFloat().coerceIn(0.20f, 0.90f),
                maxWidthFraction = obj.optDouble("maxWidthFraction", obj.optDouble("max_width_fraction", 0.82)).toFloat().coerceIn(0.35f, 0.94f),
                anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", obj.optString("anchor_space", "SOURCE_TIME"))),
                depthLayer = OverlayDepthLayer.fromString(obj.optString("depthLayer", obj.optString("depth_layer", "FOREGROUND"))),
                rotationDegrees = obj.optDouble("rotationDegrees", obj.optDouble("rotation_degrees", 0.0)).toFloat().coerceIn(-35f, 35f),
                paperColorHex = obj.optString("paperColorHex", obj.optString("paper_color_hex", "#F6F1E5")).ifBlank { "#F6F1E5" },
                tapeEnabled = obj.optBoolean("tapeEnabled", obj.optBoolean("tape_enabled", true)),
                stopMotionBoil = obj.optBoolean("stopMotionBoil", obj.optBoolean("stop_motion_boil", false))
            )
        }
    }
}

/**
 * Multi-stage state stamps directly attached to a TextCalloutItem for zero-drift choreography:
 * e.g. card enters -> holds 1.5s -> dims slightly -> animated X draws directly over it -> fades out together!
 */
enum class CalloutStateStamp(val label: String) {
    NONE("No Stamp"),
    REJECT_X("Animated Red X Cross-Out"),
    APPROVE_CHECK("Animated Checkmark Badge"),
    STRIKETHROUGH("Animated Diagonal/Horizontal Strike"),
    HIGHLIGHT_PULSE("Luminous Border Pulse"),
    DIM_OUT("Smooth Dim / Deprioritize");

    companion object {
        fun fromString(raw: String?): CalloutStateStamp {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean }
                ?: when (clean) {
                    "X", "CROSS", "CROSS_OUT", "REJECT", "NO", "WRONG" -> REJECT_X
                    "CHECK", "CHECKMARK", "TICK", "YES", "OK", "APPROVE" -> APPROVE_CHECK
                    "STRIKE", "LINE_THROUGH", "CANCEL" -> STRIKETHROUGH
                    "PULSE", "GLOW", "HIGHLIGHT" -> HIGHLIGHT_PULSE
                    "DIM", "FADE_DOWN", "MUTE" -> DIM_OUT
                    else -> NONE
                }
        }
    }
}
