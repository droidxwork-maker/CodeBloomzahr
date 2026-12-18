package com.example.videoagent

import android.content.res.AssetManager
import org.json.JSONObject

data class EditingPlaybookEntry(
    val id: String,
    val title: String,
    val bestFor: String,
    val triggers: List<String>
)

/**
 * Loads modular English Video Editing Playbooks on-demand from bundled assets so Video Agent
 * adapts its creative direction to the actual story without wasting tokens upfront.
 */
class VideoEditingPlaybookRepository(private val assets: AssetManager) {

    fun listPlaybooks(): List<EditingPlaybookEntry> {
        val raw = runCatching {
            assets.open("$PLAYBOOK_DIR/index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        val arr = runCatching { JSONObject(raw).optJSONArray("playbooks") }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                val triggersArr = obj.optJSONArray("triggers")
                val triggers = buildList {
                    if (triggersArr != null) {
                        for (j in 0 until triggersArr.length()) {
                            triggersArr.optString(j, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                        }
                    }
                }
                add(
                    EditingPlaybookEntry(
                        id = id,
                        title = obj.optString("title", id),
                        bestFor = obj.optString("best_for", ""),
                        triggers = triggers
                    )
                )
            }
        }
    }

    fun readPlaybookMarkdown(playbookId: String): String? {
        val safeId = playbookId.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "")
        if (safeId.isEmpty()) return null
        return runCatching {
            assets.open("$PLAYBOOK_DIR/$safeId.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    companion object {
        private const val PLAYBOOK_DIR = "video_editing_playbooks"
    }
}
