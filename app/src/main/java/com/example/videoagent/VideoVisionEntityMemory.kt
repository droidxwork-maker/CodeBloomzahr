package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Persisted cross-window visual intelligence memory for a Video Agent project.
 * Prevents hallucinated/duplicate celebrity lower-thirds and keeps entity naming,
 * emotion cues, on-screen text awareness, and lighting contrast consistent across a long edit.
 */
data class RecognizedPersonEntity(
    val name: String,
    val roleOrTitle: String = "",
    val isFamous: Boolean = false,
    val confidence: Float = 0f,
    val firstSeenMs: Long = 0L,
    val lastSeenMs: Long = 0L,
    val faceBox: NormalizedFaceBox? = null,
    val notes: String = ""
) {
    fun normalizedKey(): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("role_or_title", roleOrTitle)
        .put("is_famous", isFamous)
        .put("confidence", confidence.toDouble())
        .put("first_seen_ms", firstSeenMs)
        .put("last_seen_ms", lastSeenMs)
        .put("face_box", faceBox?.let {
            JSONObject()
                .put("left", it.left.toDouble())
                .put("top", it.top.toDouble())
                .put("right", it.right.toDouble())
                .put("bottom", it.bottom.toDouble())
        } ?: JSONObject.NULL)
        .put("notes", notes)

    companion object {
        fun fromJson(obj: JSONObject, defaultStartMs: Long = 0L, defaultEndMs: Long = defaultStartMs): RecognizedPersonEntity? {
            val rawName = obj.optString("name", "").trim()
            if (rawName.isEmpty() || rawName.equals("unknown", ignoreCase = true) || rawName.equals("n/a", ignoreCase = true)) {
                return null
            }
            val boxObj = obj.optJSONObject("face_box") ?: obj.optJSONObject("box")
            val box = boxObj?.let { b ->
                val l = b.optDouble("left", Double.NaN).toFloat()
                val t = b.optDouble("top", Double.NaN).toFloat()
                val r = b.optDouble("right", Double.NaN).toFloat()
                val bt = b.optDouble("bottom", Double.NaN).toFloat()
                if (l.isFinite() && t.isFinite() && r.isFinite() && bt.isFinite() && r > l && bt > t) {
                    NormalizedFaceBox(
                        left = l.coerceIn(0f, 1f),
                        top = t.coerceIn(0f, 1f),
                        right = r.coerceIn(0f, 1f),
                        bottom = bt.coerceIn(0f, 1f)
                    )
                } else null
            }
            val first = obj.optLong("first_seen_ms", defaultStartMs).coerceAtLeast(0L)
            val last = max(first, obj.optLong("last_seen_ms", defaultEndMs))
            return RecognizedPersonEntity(
                name = rawName,
                roleOrTitle = obj.optString("role_or_title", obj.optString("role", "")).trim(),
                isFamous = obj.optBoolean("is_famous", false),
                confidence = obj.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f),
                firstSeenMs = first,
                lastSeenMs = last,
                faceBox = box,
                notes = obj.optString("notes", "").trim()
            )
        }
    }
}

data class VisibleBrandOrObjectEntity(
    val name: String,
    val category: String = "object",
    val confidence: Float = 0f,
    val timestampMs: Long = 0L,
    val box: NormalizedFaceBox? = null
) {
    fun normalizedKey(): String = "${category.trim().lowercase()}:${name.trim().lowercase()}"

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("category", category)
        .put("confidence", confidence.toDouble())
        .put("timestamp_ms", timestampMs)
        .put("box", box?.let {
            JSONObject()
                .put("left", it.left.toDouble())
                .put("top", it.top.toDouble())
                .put("right", it.right.toDouble())
                .put("bottom", it.bottom.toDouble())
        } ?: JSONObject.NULL)

    companion object {
        fun fromJson(obj: JSONObject, defaultTimestampMs: Long = 0L): VisibleBrandOrObjectEntity? {
            val rawName = obj.optString("name", "").trim()
            if (rawName.isEmpty() || rawName.equals("unknown", ignoreCase = true)) return null
            val bObj = obj.optJSONObject("box") ?: obj
            val l = bObj.optDouble("left", Double.NaN).toFloat()
            val t = bObj.optDouble("top", Double.NaN).toFloat()
            val r = bObj.optDouble("right", Double.NaN).toFloat()
            val bt = bObj.optDouble("bottom", Double.NaN).toFloat()
            val box = if (l.isFinite() && t.isFinite() && r.isFinite() && bt.isFinite() && r > l && bt > t) {
                NormalizedFaceBox(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), bt.coerceIn(0f, 1f))
            } else null
            return VisibleBrandOrObjectEntity(
                name = rawName,
                category = obj.optString("category", "object").trim().lowercase().ifBlank { "object" },
                confidence = obj.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f),
                timestampMs = obj.optLong("timestamp_ms", defaultTimestampMs).coerceAtLeast(0L),
                box = box
            )
        }
    }
}

data class SceneEmotionCue(
    val timestampMs: Long,
    val emotion: String,
    val energyLevel: Float,
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("timestamp_ms", timestampMs)
        .put("emotion", emotion)
        .put("energy_level", energyLevel.toDouble())
        .put("note", note)

    companion object {
        fun fromJson(obj: JSONObject, defaultTimestampMs: Long = 0L): SceneEmotionCue? {
            val emo = obj.optString("emotion", obj.optString("dominant_emotion", "")).trim().lowercase()
            if (emo.isEmpty()) return null
            return SceneEmotionCue(
                timestampMs = obj.optLong("timestamp_ms", defaultTimestampMs).coerceAtLeast(0L),
                emotion = emo,
                energyLevel = obj.optDouble("energy_level", 0.5).toFloat().coerceIn(0f, 1f),
                note = obj.optString("note", obj.optString("expression_note", "")).trim()
            )
        }
    }
}

data class VisibleTextCue(
    val text: String,
    val role: String = "caption",
    val timestampMs: Long = 0L,
    val box: NormalizedFaceBox? = null
) {
    fun normalizedKey(): String = text.trim().lowercase().replace(Regex("\\s+"), " ")

    fun toJson(): JSONObject = JSONObject()
        .put("text", text)
        .put("role", role)
        .put("timestamp_ms", timestampMs)
        .put("box", box?.let {
            JSONObject()
                .put("left", it.left.toDouble())
                .put("top", it.top.toDouble())
                .put("right", it.right.toDouble())
                .put("bottom", it.bottom.toDouble())
        } ?: JSONObject.NULL)

    companion object {
        fun fromJson(obj: JSONObject, defaultTimestampMs: Long = 0L): VisibleTextCue? {
            val txt = obj.optString("text", "").trim()
            if (txt.isEmpty()) return null
            val bObj = obj.optJSONObject("box") ?: obj
            val l = bObj.optDouble("left", Double.NaN).toFloat()
            val t = bObj.optDouble("top", Double.NaN).toFloat()
            val r = bObj.optDouble("right", Double.NaN).toFloat()
            val bt = bObj.optDouble("bottom", Double.NaN).toFloat()
            val box = if (l.isFinite() && t.isFinite() && r.isFinite() && bt.isFinite() && r > l && bt > t) {
                NormalizedFaceBox(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), bt.coerceIn(0f, 1f))
            } else null
            return VisibleTextCue(
                text = txt,
                role = obj.optString("role", "caption").trim().lowercase().ifBlank { "caption" },
                timestampMs = obj.optLong("timestamp_ms", defaultTimestampMs).coerceAtLeast(0L),
                box = box
            )
        }
    }
}

data class LightingContrastProfile(
    val mood: String = "balanced",
    val suggestedTextTone: String = "LIGHT", // LIGHT or DARK
    val needsScrim: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("mood", mood)
        .put("suggested_text_tone", suggestedTextTone)
        .put("needs_scrim", needsScrim)

    companion object {
        fun fromJson(obj: JSONObject?): LightingContrastProfile? {
            if (obj == null) return null
            val tone = obj.optString("suggested_text_tone", "LIGHT").trim().uppercase().let {
                if (it == "DARK") "DARK" else "LIGHT"
            }
            return LightingContrastProfile(
                mood = obj.optString("mood", "balanced").trim().lowercase().ifBlank { "balanced" },
                suggestedTextTone = tone,
                needsScrim = obj.optBoolean("needs_scrim", false)
            )
        }
    }
}

data class TimedFaceBox(
    val startMs: Long,
    val endMs: Long,
    val box: NormalizedFaceBox
) {
    fun toJson(): JSONObject = JSONObject()
        .put("start_ms", startMs)
        .put("end_ms", endMs)
        .put("left", box.left.toDouble())
        .put("top", box.top.toDouble())
        .put("right", box.right.toDouble())
        .put("bottom", box.bottom.toDouble())

    companion object {
        fun fromJson(obj: JSONObject): TimedFaceBox? {
            val l = obj.optDouble("left", Double.NaN).toFloat()
            val t = obj.optDouble("top", Double.NaN).toFloat()
            val r = obj.optDouble("right", Double.NaN).toFloat()
            val bt = obj.optDouble("bottom", Double.NaN).toFloat()
            if (!l.isFinite() || !t.isFinite() || !r.isFinite() || !bt.isFinite() || r <= l || bt <= t) return null
            val s = obj.optLong("start_ms", 0L).coerceAtLeast(0L)
            val e = max(s + 200L, obj.optLong("end_ms", s + 1500L))
            return TimedFaceBox(s, e, NormalizedFaceBox(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), bt.coerceIn(0f, 1f)))
        }

        fun parseList(arr: JSONArray?): List<TimedFaceBox> {
            if (arr == null || arr.length() == 0) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { fromJson(it)?.let(::add) }
                }
            }
        }
    }
}

data class VideoEntityMemory(
    val recognizedPeople: List<RecognizedPersonEntity> = emptyList(),
    val visibleEntities: List<VisibleBrandOrObjectEntity> = emptyList(),
    val emotionCues: List<SceneEmotionCue> = emptyList(),
    val visibleTexts: List<VisibleTextCue> = emptyList(),
    val lightingProfile: LightingContrastProfile? = null
) {
    fun isEmpty(): Boolean =
        recognizedPeople.isEmpty() && visibleEntities.isEmpty() && emotionCues.isEmpty() &&
            visibleTexts.isEmpty() && lightingProfile == null

    /**
     * Returns only high-confidence recognized people suitable for auto-generating `person_intro_card`
     * without hallucinating names on uncertain or blurry frames.
     */
    fun confidentPeople(minConfidence: Float = DEFAULT_PERSON_CONFIDENCE_THRESHOLD): List<RecognizedPersonEntity> =
        recognizedPeople.filter { it.confidence >= minConfidence }

    /**
     * Filters out anyone who already has a PERSON_INTRO callout so duplicate lower-thirds are never added.
     */
    fun peopleNeedingIntro(
        existingCallouts: List<TextCalloutItem>,
        minConfidence: Float = DEFAULT_PERSON_CONFIDENCE_THRESHOLD
    ): List<RecognizedPersonEntity> {
        val introducedNames = existingCallouts
            .filter { it.frameStyle == CalloutFrameStyle.PERSON_INTRO }
            .map { it.text.trim().lowercase().replace(Regex("\\s+"), " ") }
            .toSet()
        return confidentPeople(minConfidence).filter { it.normalizedKey() !in introducedNames }
    }

    /**
     * Merges a Vision JSON response from a time window [windowStartMs, windowEndMs] into this memory.
     */
    fun mergeFromVisionJson(
        visionJson: JSONObject?,
        windowStartMs: Long,
        windowEndMs: Long
    ): VideoEntityMemory {
        if (visionJson == null) return this
        val midMs = (windowStartMs + max(windowStartMs, windowEndMs)) / 2L

        // Merge recognized_people with name deduplication and max confidence retention
        val peopleMap = LinkedHashMap<String, RecognizedPersonEntity>()
        recognizedPeople.forEach { peopleMap[it.normalizedKey()] = it }
        visionJson.optJSONArray("recognized_people")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = RecognizedPersonEntity.fromJson(obj, windowStartMs, max(windowStartMs, windowEndMs))
                    ?: continue
                val key = parsed.normalizedKey()
                val existing = peopleMap[key]
                peopleMap[key] = if (existing == null) {
                    parsed
                } else {
                    existing.copy(
                        roleOrTitle = if (existing.roleOrTitle.isNotBlank()) existing.roleOrTitle else parsed.roleOrTitle,
                        isFamous = existing.isFamous || parsed.isFamous,
                        confidence = max(existing.confidence, parsed.confidence),
                        firstSeenMs = min(existing.firstSeenMs, parsed.firstSeenMs),
                        lastSeenMs = max(existing.lastSeenMs, parsed.lastSeenMs),
                        faceBox = parsed.faceBox ?: existing.faceBox,
                        notes = if (parsed.notes.length > existing.notes.length) parsed.notes else existing.notes
                    )
                }
            }
        }

        // Merge visible_entities
        val entityMap = LinkedHashMap<String, VisibleBrandOrObjectEntity>()
        visibleEntities.forEach { entityMap[it.normalizedKey()] = it }
        visionJson.optJSONArray("visible_entities")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = VisibleBrandOrObjectEntity.fromJson(obj, midMs) ?: continue
                val key = parsed.normalizedKey()
                val existing = entityMap[key]
                if (existing == null || parsed.confidence > existing.confidence) {
                    entityMap[key] = parsed
                }
            }
        }

        // Append emotion cue (deduplicate close timestamps with identical emotion)
        val nextEmotions = emotionCues.toMutableList()
        visionJson.optJSONObject("emotion_energy")?.let { emoObj ->
            SceneEmotionCue.fromJson(emoObj, midMs)?.let { cue ->
                val dup = nextEmotions.any { abs(it.timestampMs - cue.timestampMs) < 900L && it.emotion == cue.emotion }
                if (!dup) nextEmotions += cue
            }
        }

        // Merge visible_text
        val textMap = LinkedHashMap<String, VisibleTextCue>()
        visibleTexts.forEach { textMap[it.normalizedKey()] = it }
        visionJson.optJSONArray("visible_text")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = VisibleTextCue.fromJson(obj, midMs) ?: continue
                textMap.putIfAbsent(parsed.normalizedKey(), parsed)
            }
        }

        // Lighting profile (prefer latest explicit detection)
        val nextLighting = LightingContrastProfile.fromJson(visionJson.optJSONObject("lighting_and_contrast"))
            ?: lightingProfile

        return VideoEntityMemory(
            recognizedPeople = peopleMap.values.take(24),
            visibleEntities = entityMap.values.take(36),
            emotionCues = nextEmotions.sortedBy { it.timestampMs }.take(40),
            visibleTexts = textMap.values.take(32),
            lightingProfile = nextLighting
        )
    }

    fun formatForPromptContext(): String {
        if (recognizedPeople.isEmpty() && visibleEntities.isEmpty()) return ""
        val parts = mutableListOf<String>()
        if (recognizedPeople.isNotEmpty()) {
            val pStr = recognizedPeople.take(8).joinToString(", ") {
                "${it.name}${if (it.roleOrTitle.isNotBlank()) " (${it.roleOrTitle})" else ""} [conf=${"%.2f".format(java.util.Locale.US, it.confidence)}]"
            }
            parts += "Previously identified people: $pStr"
        }
        if (visibleEntities.isNotEmpty()) {
            val eStr = visibleEntities.take(10).joinToString(", ") { "${it.name}(${it.category})" }
            parts += "Previously seen brands/objects: $eStr"
        }
        return parts.joinToString(". ")
    }

    fun toJson(): JSONObject = JSONObject()
        .put("recognized_people", JSONArray().apply { recognizedPeople.forEach { put(it.toJson()) } })
        .put("visible_entities", JSONArray().apply { visibleEntities.forEach { put(it.toJson()) } })
        .put("emotion_cues", JSONArray().apply { emotionCues.forEach { put(it.toJson()) } })
        .put("visible_texts", JSONArray().apply { visibleTexts.forEach { put(it.toJson()) } })
        .put("lighting_profile", lightingProfile?.toJson() ?: JSONObject.NULL)

    companion object {
        const val DEFAULT_PERSON_CONFIDENCE_THRESHOLD = 0.75f

        fun fromJson(obj: JSONObject?): VideoEntityMemory {
            if (obj == null) return VideoEntityMemory()
            val pArr = obj.optJSONArray("recognized_people")
            val people = buildList {
                if (pArr != null) {
                    for (i in 0 until pArr.length()) {
                        pArr.optJSONObject(i)?.let { RecognizedPersonEntity.fromJson(it)?.let(::add) }
                    }
                }
            }
            val eArr = obj.optJSONArray("visible_entities")
            val entities = buildList {
                if (eArr != null) {
                    for (i in 0 until eArr.length()) {
                        eArr.optJSONObject(i)?.let { VisibleBrandOrObjectEntity.fromJson(it)?.let(::add) }
                    }
                }
            }
            val emoArr = obj.optJSONArray("emotion_cues")
            val emotions = buildList {
                if (emoArr != null) {
                    for (i in 0 until emoArr.length()) {
                        emoArr.optJSONObject(i)?.let { SceneEmotionCue.fromJson(it)?.let(::add) }
                    }
                }
            }
            val tArr = obj.optJSONArray("visible_texts")
            val texts = buildList {
                if (tArr != null) {
                    for (i in 0 until tArr.length()) {
                        tArr.optJSONObject(i)?.let { VisibleTextCue.fromJson(it)?.let(::add) }
                    }
                }
            }
            return VideoEntityMemory(
                recognizedPeople = people,
                visibleEntities = entities,
                emotionCues = emotions,
                visibleTexts = texts,
                lightingProfile = LightingContrastProfile.fromJson(obj.optJSONObject("lighting_profile"))
            )
        }
    }
}
