package com.example.videoagent

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject

data class EditingPlaybookEntry(
    val id: String,
    val title: String,
    val bestFor: String,
    val triggers: List<String>,
    val category: String = "general",
    val priority: Int = 50,
    val recommendedTheme: String = "",
    val recommendedPacing: String = "BALANCED",
    val pairsWith: List<String> = emptyList(),
    val avoidWith: List<String> = emptyList(),
    val antiTriggers: List<String> = emptyList(),
    val axis: String = "genre",
    val allowedMoods: List<String> = emptyList(),
    val maxOverlaysPer10s: Int = 3
)

data class ScoredPlaybook(
    val entry: EditingPlaybookEntry,
    val score: Int,
    val matchedTriggers: List<String>
)

data class MicroMomentRecipe(
    val id: String,
    val title: String,
    val triggers: List<String>,
    val recommendedMacros: List<String>,
    val recommendedSfx: List<String>,
    val recommendedVfx: List<String>,
    val recommendedTransition: String,
    val pacingNote: String,
    val minDurationMs: Long = 1200L
)

data class PlatformEditingProfile(
    val id: String,
    val title: String,
    val aspectRatio: String,
    val triggers: List<String>,
    val maxOverlayDensityPer10s: Int,
    val safeZoneTop: Float,
    val safeZoneBottom: Float,
    val safeZoneRight: Float,
    val hookWindowMs: Long,
    val preferredSubtitleStyle: String,
    val pacing: String
)

data class CultureEditingProfile(
    val id: String,
    val title: String,
    val triggers: List<String>,
    val isRtl: Boolean,
    val readingSpeedWps: Float,
    val preferredFontHint: String,
    val captionDensity: String,
    val styleNotes: String
)

data class PlaybookMatrixCatalog(
    val moments: List<MicroMomentRecipe> = emptyList(),
    val platforms: List<PlatformEditingProfile> = emptyList(),
    val cultures: List<CultureEditingProfile> = emptyList()
)

data class ScenarioBlueprint(
    val masterPlaybook: EditingPlaybookEntry?,
    val primaryGenre: ScoredPlaybook?,
    val secondaryGenres: List<ScoredPlaybook>,
    val matchedMoments: List<MicroMomentRecipe>,
    val platformProfile: PlatformEditingProfile?,
    val cultureProfile: CultureEditingProfile?,
    val recommendedTheme: String,
    val recommendedPacing: String,
    val maxOverlaysPer10s: Int,
    val estimatedScenarioCombinations: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("master_playbook_id", masterPlaybook?.id ?: "visual_harmony_and_pacing")
        .put("primary_genre", primaryGenre?.let {
            JSONObject()
                .put("id", it.entry.id)
                .put("title", it.entry.title)
                .put("score", it.score)
                .put("matched_triggers", JSONArray(it.matchedTriggers))
                .put("category", it.entry.category)
                .put("recommended_theme", it.entry.recommendedTheme)
        } ?: JSONObject.NULL)
        .put("secondary_genres", JSONArray().apply {
            secondaryGenres.forEach {
                put(JSONObject().put("id", it.entry.id).put("title", it.entry.title).put("score", it.score))
            }
        })
        .put("matched_moments", JSONArray().apply {
            matchedMoments.forEach { m ->
                put(
                    JSONObject()
                        .put("id", m.id)
                        .put("title", m.title)
                        .put("recommended_macros", JSONArray(m.recommendedMacros))
                        .put("recommended_sfx", JSONArray(m.recommendedSfx))
                        .put("recommended_vfx", JSONArray(m.recommendedVfx))
                        .put("recommended_transition", m.recommendedTransition)
                        .put("pacing_note", m.pacingNote)
                        .put("min_duration_ms", m.minDurationMs)
                )
            }
        })
        .put("platform_profile", platformProfile?.let { p ->
            JSONObject()
                .put("id", p.id)
                .put("title", p.title)
                .put("aspect_ratio", p.aspectRatio)
                .put("max_overlay_density_per_10s", p.maxOverlayDensityPer10s)
                .put("safe_zone_top", p.safeZoneTop.toDouble())
                .put("safe_zone_bottom", p.safeZoneBottom.toDouble())
                .put("safe_zone_right", p.safeZoneRight.toDouble())
                .put("hook_window_ms", p.hookWindowMs)
                .put("preferred_subtitle_style", p.preferredSubtitleStyle)
                .put("pacing", p.pacing)
        } ?: JSONObject.NULL)
        .put("culture_profile", cultureProfile?.let { c ->
            JSONObject()
                .put("id", c.id)
                .put("title", c.title)
                .put("is_rtl", c.isRtl)
                .put("reading_speed_wps", c.readingSpeedWps.toDouble())
                .put("preferred_font_hint", c.preferredFontHint)
                .put("caption_density", c.captionDensity)
                .put("style_notes", c.styleNotes)
        } ?: JSONObject.NULL)
        .put("recommended_theme", recommendedTheme)
        .put("recommended_pacing", recommendedPacing)
        .put("max_overlays_per_10s", maxOverlaysPer10s)
        .put("estimated_scenario_combinations", estimatedScenarioCombinations)
}

/**
 * Loads modular Video Editing Playbooks and the multi-axis Scenario Matrix
 * (Genres x Micro-Moments x Platforms x Cultural Styles x Color Themes) on-demand.
 */
class VideoEditingPlaybookRepository(private val assets: AssetManager) {

    @Volatile
    private var cachedPlaybooks: List<EditingPlaybookEntry>? = null

    @Volatile
    private var cachedMatrix: PlaybookMatrixCatalog? = null

    fun listPlaybooks(): List<EditingPlaybookEntry> {
        cachedPlaybooks?.let { return it }
        val raw = runCatching {
            assets.open("$PLAYBOOK_DIR/index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return parseIndexJson(raw).also { cachedPlaybooks = it }
    }

    fun loadMatrixCatalog(): PlaybookMatrixCatalog {
        cachedMatrix?.let { return it }
        val raw = runCatching {
            assets.open("$PLAYBOOK_DIR/moments_and_profiles.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return PlaybookMatrixCatalog()
        return parseMatrixJson(raw).also { cachedMatrix = it }
    }

    fun readPlaybookMarkdown(playbookId: String): String? {
        val safeId = playbookId.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "")
        if (safeId.isEmpty()) return null
        return runCatching {
            assets.open("$PLAYBOOK_DIR/$safeId.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    fun recommendPlaybooks(
        queryOrTranscript: String,
        detectedPeopleCount: Int = 0,
        hasChartsOrNumbers: Boolean = false,
        hasCodeOrScreen: Boolean = false,
        maxResults: Int = 4
    ): List<ScoredPlaybook> = scorePlaybooks(
        entries = listPlaybooks(),
        queryOrTranscript = queryOrTranscript,
        detectedPeopleCount = detectedPeopleCount,
        hasChartsOrNumbers = hasChartsOrNumbers,
        hasCodeOrScreen = hasCodeOrScreen,
        maxResults = maxResults
    )

    fun composeBlueprint(
        queryOrTranscript: String,
        aspectRatioHint: String = "",
        detectedPeopleCount: Int = 0,
        hasChartsOrNumbers: Boolean = false,
        hasCodeOrScreen: Boolean = false,
        maxMoments: Int = 5
    ): ScenarioBlueprint = composeScenarioBlueprint(
        entries = listPlaybooks(),
        matrix = loadMatrixCatalog(),
        queryOrTranscript = queryOrTranscript,
        aspectRatioHint = aspectRatioHint,
        detectedPeopleCount = detectedPeopleCount,
        hasChartsOrNumbers = hasChartsOrNumbers,
        hasCodeOrScreen = hasCodeOrScreen,
        maxMoments = maxMoments
    )

    companion object {
        private const val PLAYBOOK_DIR = "video_editing_playbooks"

        private val ARABIC_DIACRITICS = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
        private val MULTI_SPACE = Regex("\\s+")
        private val TOKEN_SPLIT = Regex("[^\\p{L}\\p{N}]+")

        /**
         * Normalizes Persian, Arabic, and Latin text so triggers match reliably across
         * Arabic vs Persian forms (`ي/ی`, `ك/ک`), ZWNJ half-spaces, diacritics, and punctuation.
         */
        fun normalizeForMatching(raw: String): String {
            if (raw.isBlank()) return ""
            return raw
                .lowercase()
                .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
                .replace('\u0649', '\u06CC') // Alef Maksura -> Persian Yeh
                .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
                .replace('\u0623', '\u0627') // Alef with Hamza above -> Alef
                .replace('\u0625', '\u0627') // Alef with Hamza below -> Alef
                .replace('\u0622', '\u0627') // Alef with Madda -> Alef
                .replace('\u0629', '\u0647') // Teh Marbuta -> Heh
                .replace('\u200C', ' ')      // ZWNJ half-space -> space
                .replace('\u200F', ' ')      // RLM
                .replace('\u200E', ' ')      // LRM
                .replace(ARABIC_DIACRITICS, "")
                .replace(MULTI_SPACE, " ")
                .trim()
        }

        private fun tokenizeNormalized(norm: String): Set<String> =
            norm.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()

        /**
         * Smart trigger match:
         * - Multi-word phrases match on normalized padded boundaries.
         * - Short single tokens (<= 3 chars) require exact token match to eliminate false positives
         *   like "ai" matching "train", "top" matching "stop", or "اپ" matching unrelated words.
         * - Longer tokens match exact token OR word-start prefix (handles Persian/Arabic suffixes).
         */
        fun triggerMatches(normText: String, tokens: Set<String>, rawTrigger: String): Boolean {
            val normTrig = normalizeForMatching(rawTrigger)
            if (normTrig.isEmpty()) return false
            if (normTrig.contains(' ')) {
                val paddedText = " $normText "
                return paddedText.contains(" $normTrig ")
            }
            if (normTrig in tokens) return true
            if (normTrig.length <= 3) return false
            return tokens.any { tok -> tok.length >= normTrig.length && tok.startsWith(normTrig) }
        }

        fun parseIndexJson(raw: String): List<EditingPlaybookEntry> {
            val arr = runCatching { JSONObject(raw).optJSONArray("playbooks") }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        EditingPlaybookEntry(
                            id = id,
                            title = obj.optString("title", id),
                            bestFor = obj.optString("best_for", ""),
                            triggers = parseStringArray(obj, "triggers"),
                            category = obj.optString("category", "general").trim().ifBlank { "general" },
                            priority = obj.optInt("priority", 50).coerceIn(1, 100),
                            recommendedTheme = obj.optString("recommended_theme", "").trim(),
                            recommendedPacing = obj.optString("recommended_pacing", "BALANCED").trim().ifBlank { "BALANCED" },
                            pairsWith = parseStringArray(obj, "pairs_with"),
                            avoidWith = parseStringArray(obj, "avoid_with"),
                            antiTriggers = parseStringArray(obj, "anti_triggers"),
                            axis = obj.optString("axis", if (id == "visual_harmony_and_pacing") "master" else "genre").trim().ifBlank { "genre" },
                            allowedMoods = parseStringArray(obj, "allowed_moods"),
                            maxOverlaysPer10s = obj.optInt("max_overlays_per_10s", 3).coerceIn(1, 8)
                        )
                    )
                }
            }
        }

        fun parseMatrixJson(raw: String): PlaybookMatrixCatalog {
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return PlaybookMatrixCatalog()
            val momentsArr = root.optJSONArray("moments") ?: JSONArray()
            val moments = buildList {
                for (i in 0 until momentsArr.length()) {
                    val o = momentsArr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        MicroMomentRecipe(
                            id = id,
                            title = o.optString("title", id),
                            triggers = parseStringArray(o, "triggers"),
                            recommendedMacros = parseStringArray(o, "recommended_macros"),
                            recommendedSfx = parseStringArray(o, "recommended_sfx"),
                            recommendedVfx = parseStringArray(o, "recommended_vfx"),
                            recommendedTransition = o.optString("recommended_transition", "NONE").trim(),
                            pacingNote = o.optString("pacing_note", "").trim(),
                            minDurationMs = o.optLong("min_duration_ms", 1200L).coerceIn(400L, 12000L)
                        )
                    )
                }
            }
            val platformsArr = root.optJSONArray("platforms") ?: JSONArray()
            val platforms = buildList {
                for (i in 0 until platformsArr.length()) {
                    val o = platformsArr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        PlatformEditingProfile(
                            id = id,
                            title = o.optString("title", id),
                            aspectRatio = o.optString("aspect_ratio", "ORIGINAL").trim(),
                            triggers = parseStringArray(o, "triggers"),
                            maxOverlayDensityPer10s = o.optInt("max_overlay_density_per_10s", 3).coerceIn(1, 8),
                            safeZoneTop = o.optDouble("safe_zone_top", 0.08).toFloat().coerceIn(0.02f, 0.25f),
                            safeZoneBottom = o.optDouble("safe_zone_bottom", 0.12).toFloat().coerceIn(0.05f, 0.30f),
                            safeZoneRight = o.optDouble("safe_zone_right", 0.06).toFloat().coerceIn(0.02f, 0.25f),
                            hookWindowMs = o.optLong("hook_window_ms", 3000L).coerceIn(1000L, 8000L),
                            preferredSubtitleStyle = o.optString("preferred_subtitle_style", "KARAOKE_POP").trim(),
                            pacing = o.optString("pacing", "BALANCED").trim()
                        )
                    )
                }
            }
            val culturesArr = root.optJSONArray("cultures") ?: JSONArray()
            val cultures = buildList {
                for (i in 0 until culturesArr.length()) {
                    val o = culturesArr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        CultureEditingProfile(
                            id = id,
                            title = o.optString("title", id),
                            triggers = parseStringArray(o, "triggers"),
                            isRtl = o.optBoolean("is_rtl", false),
                            readingSpeedWps = o.optDouble("reading_speed_wps", 2.8).toFloat().coerceIn(1.8f, 4.5f),
                            preferredFontHint = o.optString("preferred_font_hint", "DEFAULT").trim(),
                            captionDensity = o.optString("caption_density", "BALANCED").trim(),
                            styleNotes = o.optString("style_notes", "").trim()
                        )
                    )
                }
            }
            return PlaybookMatrixCatalog(moments = moments, platforms = platforms, cultures = cultures)
        }

        /**
         * Pure-Kotlin deterministic ranking function (100% JVM unit-testable).
         * Uses normalized word-boundary trigger matching + anti-trigger penalties + conflict avoidance.
         */
        fun scorePlaybooks(
            entries: List<EditingPlaybookEntry>,
            queryOrTranscript: String,
            detectedPeopleCount: Int = 0,
            hasChartsOrNumbers: Boolean = false,
            hasCodeOrScreen: Boolean = false,
            maxResults: Int = 4
        ): List<ScoredPlaybook> {
            if (entries.isEmpty()) return emptyList()
            val normText = normalizeForMatching(queryOrTranscript)
            val tokens = tokenizeNormalized(normText)

            val scored = entries.map { entry ->
                val matched = entry.triggers.filter { trig ->
                    triggerMatches(normText, tokens, trig)
                }
                val antiHits = entry.antiTriggers.count { trig ->
                    triggerMatches(normText, tokens, trig)
                }
                val uniqueWeight = matched.sumOf { trig ->
                    val normT = normalizeForMatching(trig)
                    when {
                        normT.contains(' ') -> 22
                        normT.length >= 6 -> 16
                        else -> 13
                    }
                }
                var score = (entry.priority / 10) + uniqueWeight - (antiHits * 26)
                if (entry.id == "visual_harmony_and_pacing") score += 18
                if (detectedPeopleCount >= 2 && entry.id == "multi_speaker_podcast") score += 26
                if (detectedPeopleCount >= 1 && entry.id == "celebrity_biography_interview") score += 14
                if (hasChartsOrNumbers && entry.id in setOf("finance_economy_data", "business_pitch_case_study", "fact_check_news_analysis", "crypto_trading_signals")) score += 18
                if (hasCodeOrScreen && entry.id in setOf("coding_ai_dev_tutorial", "screen_record_app_walkthrough", "saas_product_launch")) score += 20
                ScoredPlaybook(entry = entry, score = score, matchedTriggers = matched)
            }.sortedWith(compareByDescending<ScoredPlaybook> { it.score }.thenByDescending { it.entry.priority })

            val limit = maxResults.coerceIn(1, 10)
            val chosen = mutableListOf<ScoredPlaybook>()
            for (cand in scored) {
                if (chosen.size >= limit) break
                if (chosen.isNotEmpty() && cand.score < 0) continue
                val conflicts = chosen.any { existing ->
                    cand.entry.id in existing.entry.avoidWith || existing.entry.id in cand.entry.avoidWith
                }
                if (!conflicts) {
                    chosen += cand
                }
            }
            return chosen
        }

        /**
         * Composes a complete multi-axis ScenarioBlueprint:
         * Master + Primary Genre + Compatible Secondary Genres + Micro-Moments + Platform + Culture + Theme.
         */
        fun composeScenarioBlueprint(
            entries: List<EditingPlaybookEntry>,
            matrix: PlaybookMatrixCatalog,
            queryOrTranscript: String,
            aspectRatioHint: String = "",
            detectedPeopleCount: Int = 0,
            hasChartsOrNumbers: Boolean = false,
            hasCodeOrScreen: Boolean = false,
            maxMoments: Int = 5
        ): ScenarioBlueprint {
            val normText = normalizeForMatching(queryOrTranscript)
            val tokens = tokenizeNormalized(normText)
            val ranked = scorePlaybooks(
                entries = entries,
                queryOrTranscript = queryOrTranscript,
                detectedPeopleCount = detectedPeopleCount,
                hasChartsOrNumbers = hasChartsOrNumbers,
                hasCodeOrScreen = hasCodeOrScreen,
                maxResults = 6
            )
            val master = entries.firstOrNull { it.id == "visual_harmony_and_pacing" }
            val nonMaster = ranked.filter { it.entry.id != "visual_harmony_and_pacing" }
            val primary = nonMaster.firstOrNull()
            val secondaries = nonMaster.drop(1).take(2)

            val matchedMoments = matrix.moments
                .map { m -> m to m.triggers.count { triggerMatches(normText, tokens, it) } }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(maxMoments.coerceIn(1, 8))
                .map { it.first }
                .ifEmpty {
                    matrix.moments.filter { it.id in setOf("hook_3s", "pattern_interrupt", "cta_bridge") }.take(3)
                }

            val normAspect = aspectRatioHint.trim().uppercase()
            val platform = matrix.platforms
                .map { p ->
                    var score = p.triggers.count { triggerMatches(normText, tokens, it) } * 10
                    if (normAspect.isNotEmpty() && p.aspectRatio.equals(normAspect, ignoreCase = true)) score += 12
                    p to score
                }
                .sortedByDescending { it.second }
                .firstOrNull { it.second > 0 }?.first
                ?: matrix.platforms.firstOrNull {
                    if (normAspect.contains("9_16")) it.id == "reels_9_16" else it.id == "youtube_long_16_9"
                }
                ?: matrix.platforms.firstOrNull()

            val hasRtlChars = queryOrTranscript.any { ch ->
                ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
            }
            val culture = matrix.cultures
                .map { c ->
                    var score = c.triggers.count { triggerMatches(normText, tokens, it) } * 10
                    if (hasRtlChars && c.isRtl) score += 6
                    c to score
                }
                .sortedByDescending { it.second }
                .firstOrNull { it.second > 0 }?.first
                ?: matrix.cultures.firstOrNull { if (hasRtlChars) it.id == "persian_creator_rtl" else it.id == "western_fast_cut" }
                ?: matrix.cultures.firstOrNull()

            val theme = primary?.entry?.recommendedTheme?.takeIf { it.isNotBlank() }
                ?: master?.recommendedTheme?.ifBlank { "EMERALD_CREATOR" }
                ?: "EMERALD_CREATOR"
            val pacing = primary?.entry?.recommendedPacing ?: platform?.pacing ?: "BALANCED"
            val maxDensity = minOf(
                primary?.entry?.maxOverlaysPer10s ?: 4,
                platform?.maxOverlayDensityPer10s ?: 4
            ).coerceIn(1, 6)

            val themeCount = VideoColorThemePreset.entries.count { it != VideoColorThemePreset.NONE }.coerceAtLeast(1)
            val comboCount = entries.size.toLong().coerceAtLeast(1L) *
                matrix.moments.size.toLong().coerceAtLeast(1L) *
                matrix.platforms.size.toLong().coerceAtLeast(1L) *
                matrix.cultures.size.toLong().coerceAtLeast(1L) *
                themeCount.toLong()

            return ScenarioBlueprint(
                masterPlaybook = master,
                primaryGenre = primary,
                secondaryGenres = secondaries,
                matchedMoments = matchedMoments,
                platformProfile = platform,
                cultureProfile = culture,
                recommendedTheme = theme,
                recommendedPacing = pacing,
                maxOverlaysPer10s = maxDensity,
                estimatedScenarioCombinations = comboCount
            )
        }

        private fun parseStringArray(obj: JSONObject, key: String): List<String> {
            val arr = obj.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (j in 0 until arr.length()) {
                    arr.optString(j, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
        }
    }
}
