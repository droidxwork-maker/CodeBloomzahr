package com.example.videoagent

import android.content.res.AssetManager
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
    val avoidWith: List<String> = emptyList()
)

data class ScoredPlaybook(
    val entry: EditingPlaybookEntry,
    val score: Int,
    val matchedTriggers: List<String>
)

/**
 * Loads modular English Video Editing Playbooks on-demand from bundled assets and ranks them
 * against transcript text and detected scene signals so Video Agent selects the best recipe cleanly.
 */
class VideoEditingPlaybookRepository(private val assets: AssetManager) {

    fun listPlaybooks(): List<EditingPlaybookEntry> {
        val raw = runCatching {
            assets.open("$PLAYBOOK_DIR/index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return parseIndexJson(raw)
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

    companion object {
        private const val PLAYBOOK_DIR = "video_editing_playbooks"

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
                            avoidWith = parseStringArray(obj, "avoid_with")
                        )
                    )
                }
            }
        }

        /**
         * Pure-Kotlin deterministic ranking function (100% JVM unit-testable).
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
            val normText = queryOrTranscript.trim().lowercase()
            val scored = entries.map { entry ->
                val matched = entry.triggers.filter { trig ->
                    trig.isNotBlank() && normText.contains(trig.lowercase())
                }
                var score = entry.priority / 10 + matched.size * 14
                if (entry.id == "visual_harmony_and_pacing") score += 18
                if (detectedPeopleCount >= 2 && entry.id == "multi_speaker_podcast") score += 26
                if (detectedPeopleCount >= 1 && entry.id == "celebrity_biography_interview") score += 14
                if (hasChartsOrNumbers && entry.id in setOf("finance_economy_data", "business_pitch_case_study", "fact_check_news_analysis")) score += 18
                if (hasCodeOrScreen && entry.id in setOf("coding_ai_dev_tutorial", "screen_record_app_walkthrough")) score += 20
                ScoredPlaybook(entry = entry, score = score, matchedTriggers = matched)
            }.sortedWith(compareByDescending<ScoredPlaybook> { it.score }.thenByDescending { it.entry.priority })

            val limit = maxResults.coerceIn(1, 10)
            val chosen = mutableListOf<ScoredPlaybook>()
            for (cand in scored) {
                if (chosen.size >= limit) break
                val conflicts = chosen.any { existing ->
                    cand.entry.id in existing.entry.avoidWith || existing.entry.id in cand.entry.avoidWith
                }
                if (!conflicts) {
                    chosen += cand
                }
            }
            return chosen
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
