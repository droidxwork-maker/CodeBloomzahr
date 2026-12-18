package com.example.videoagent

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
    MINIMAL_SHADOW("Clean White + Shadow");

    companion object {
        fun fromString(raw: String?): SubtitleStylePreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: VAZIRMATN_BOX
    }
}

enum class AnimationPreset(val label: String) {
    NONE("None"),
    FADE("Fade"),
    POP("Pop Scale"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right");

    companion object {
        fun fromString(raw: String?): AnimationPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FADE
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
    VIBRANT_POP("Vibrant Pop", redScale = 1.03f, greenScale = 1.03f, blueScale = 1.04f, contrastDelta = 0.16f, saturationDelta = 28f);

    companion object {
        fun fromString(raw: String?): ColorFilterPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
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

data class SubtitleSegment(
    val id: String = "sub_${UUID.randomUUID().toString().take(6)}",
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val highlightWord: String = "",
    val yFraction: Float = 0.84f,
    val fontScale: Float = 1.0f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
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

    companion object {
        fun fromJson(obj: JSONObject): SubtitleSegment = SubtitleSegment(
            id = obj.optString("id", "sub_${UUID.randomUUID().toString().take(6)}"),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 0L).coerceAtLeast(0L),
            text = obj.optString("text", ""),
            highlightWord = obj.optString("highlightWord", ""),
            yFraction = obj.optDouble("yFraction", 0.84).toFloat().coerceIn(0.1f, 0.95f),
            fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.6f, 2.0f),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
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
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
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

    companion object {
        fun fromJson(obj: JSONObject): ImageOverlayItem = ImageOverlayItem(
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
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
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
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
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
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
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
    val outputEndMs: Long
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
    val colorGrade: ColorGradeSpec = ColorGradeSpec(),
    val audioMix: AudioMixConfig = AudioMixConfig(),
    val lastRenderedPath: String? = null,
    val lastRenderedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun buildPlaybackSlices(): List<TimelineSegmentSlice> {
        val clip = sourceClip ?: return emptyList()
        val trimStart = clip.trimStartMs.coerceIn(0L, clip.durationMs)
        val trimEnd = clip.trimEndMs.coerceIn(trimStart, clip.durationMs)
        if (trimEnd <= trimStart) return emptyList()

        // Merge overlapping/adjacent cut intervals inside [trimStart, trimEnd]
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
            if (cutStart > cursor) {
                keptRanges += cursor to cutStart
            }
            cursor = max(cursor, cutEnd)
        }
        if (trimEnd > cursor) {
            keptRanges += cursor to trimEnd
        }
        if (keptRanges.isEmpty()) return emptyList()

        // Split kept ranges at speed segment boundaries so every slice has uniform speed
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
                val outDur = ((segEnd - segStart) / speed).roundToLong().coerceAtLeast(30L)
                val outEnd = outputCursor + outDur
                rawSlices += TimelineSegmentSlice(
                    sourceStartMs = segStart,
                    sourceEndMs = segEnd,
                    speed = speed,
                    outputStartMs = outputCursor,
                    outputEndMs = outEnd
                )
                outputCursor = outEnd
            }
        }
        return rawSlices
    }

    fun computeOutputDurationMs(): Long {
        val slices = buildPlaybackSlices()
        return slices.lastOrNull()?.outputEndMs ?: 0L
    }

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
            .put("colorGrade", colorGrade.toJson())
            .put("audioMix", audioMix.toJson())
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
                colorGrade = ColorGradeSpec.fromJson(root.optJSONObject("colorGrade")),
                audioMix = AudioMixConfig.fromJson(root.optJSONObject("audioMix")),
                lastRenderedPath = root.optString("lastRenderedPath", "").takeIf { it.isNotBlank() && it != "null" },
                lastRenderedAt = if (root.isNull("lastRenderedAt")) null else root.optLong("lastRenderedAt", 0L).takeIf { it > 0L },
                updatedAt = root.optLong("updatedAt", System.currentTimeMillis())
            )
        }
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
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val colorPreset: ColorFilterPreset = ColorFilterPreset.NONE,
    val musicTitle: String = "",
    val renderedOutputPath: String? = null,
    val latestPreviewFramePath: String? = null,
    val transcriptAvailable: Boolean = false,
    val savedToGalleryPath: String? = null
)
