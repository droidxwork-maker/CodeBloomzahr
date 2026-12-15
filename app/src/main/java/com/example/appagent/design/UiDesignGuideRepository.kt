package com.example.appagent.design

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UiDesignSnippet(
    val title: String,
    val language: String,
    val code: String
)

data class UiDesignTopic(
    val id: String,
    val title: String,
    val category: String,
    val tags: List<String>,
    val summary: String,
    val principles: List<String>,
    val snippets: List<UiDesignSnippet>
)

data class UiDesignGuideResult(
    val totalTopicsCount: Int,
    val matchedCount: Int,
    val availableTopicIds: List<String>,
    val topics: List<UiDesignTopic>,
    val topicIndex: List<Pair<String, String>>
)

/**
 * Built-in local UI design & polish guide repository backed by `assets/design_guide/catalog.json`
 * (or a local directory / lightweight fallback for unit tests). Helps the AI design cohesive,
 * modern, responsive Android Java+XML UIs on demand.
 */
class UiDesignGuideRepository(
    private val assets: AssetManager? = null,
    private val localGuideDir: File? = null
) {
    @Volatile
    private var cachedTopics: List<UiDesignTopic>? = null

    fun loadAll(): List<UiDesignTopic> {
        cachedTopics?.let { return it }
        val raw = readCatalogJson()
        val parsed = if (raw != null) parseCatalog(raw) else FALLBACK_TOPICS
        cachedTopics = parsed
        return parsed
    }

    fun getGuide(
        topicId: String? = null,
        query: String? = null,
        appType: String? = null,
        includeSnippets: Boolean = true,
        limit: Int = 4
    ): UiDesignGuideResult {
        val all = loadAll()
        val index = all.map { it.id to "${it.title} — ${it.summary}" }
        val cleanTopic = topicId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanQuery = query?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAppType = appType?.trim()?.takeIf { it.isNotEmpty() }

        val matched: List<UiDesignTopic> = when {
            cleanTopic != null -> {
                val exact = all.filter {
                    it.id.equals(cleanTopic, ignoreCase = true) ||
                        it.category.equals(cleanTopic, ignoreCase = true)
                }
                if (exact.isNotEmpty()) {
                    exact
                } else {
                    scoreAndFilter(all, cleanTopic, limit)
                }
            }
            cleanQuery != null || cleanAppType != null -> {
                val combinedQuery = listOfNotNull(cleanAppType, cleanQuery).joinToString(" ")
                val ranked = scoreAndFilter(all, combinedQuery, limit.coerceIn(1, 15))
                if (ranked.isNotEmpty()) ranked else all.take(limit.coerceIn(1, 15))
            }
            else -> {
                // Default overview returns concise core guidance + domain blueprints
                all.take(limit.coerceIn(1, 15))
            }
        }

        val finalTopics = if (includeSnippets) {
            matched
        } else {
            matched.map { it.copy(snippets = emptyList()) }
        }

        return UiDesignGuideResult(
            totalTopicsCount = all.size,
            matchedCount = finalTopics.size,
            availableTopicIds = all.map { it.id },
            topics = finalTopics,
            topicIndex = index
        )
    }

    private fun scoreAndFilter(
        all: List<UiDesignTopic>,
        rawQuery: String,
        limit: Int
    ): List<UiDesignTopic> {
        val baseTokens = rawQuery.lowercase()
            .split(Regex("[\\s,;_/]+"))
            .filter { it.length >= 2 }
            .distinct()
        if (baseTokens.isEmpty()) return all.take(limit.coerceIn(1, 15))

        val expandedTokens = buildSet {
            baseTokens.forEach { tok ->
                add(tok)
                SYNONYM_MAP[tok]?.forEach { add(it) }
            }
        }.toList()

        return all.map { topic ->
            val idL = topic.id.lowercase()
            val titleL = topic.title.lowercase()
            val catL = topic.category.lowercase()
            val summaryL = topic.summary.lowercase()
            val tagsL = topic.tags.map { it.lowercase() }
            val bodyL = topic.principles.joinToString(" ").lowercase()

            var score = 0
            for (tok in expandedTokens) {
                val weight = if (tok in baseTokens) 1 else 1
                if (idL.contains(tok)) score += 6 * weight
                if (catL == tok || catL.contains(tok)) score += 5 * weight
                if (tagsL.any { it == tok || it.contains(tok) }) score += 5 * weight
                if (titleL.contains(tok)) score += 4 * weight
                if (summaryL.contains(tok)) score += 2 * weight
                if (bodyL.contains(tok)) score += 1 * weight
            }
            // Boost domain blueprints when app_type-like words appear
            if (score > 0 && topic.id == "domain_ui_blueprints") score += 2
            topic to score
        }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit.coerceIn(1, 15))
            .map { it.first }
    }

    private fun readCatalogJson(): String? {
        localGuideDir?.let { dir ->
            val f = File(dir, "catalog.json")
            if (f.exists() && f.isFile) {
                return runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
            }
        }
        assets?.let { am ->
            val fromAsset = runCatching {
                am.open("design_guide/catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
            if (!fromAsset.isNullOrBlank()) return fromAsset
        }
        // Fallback check relative to project assets during local JVM unit tests
        val testAsset = File("src/main/assets/design_guide/catalog.json")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/design_guide/catalog.json").takeIf { it.exists() }
        return testAsset?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
    }

    private fun parseCatalog(jsonText: String): List<UiDesignTopic> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("topics") ?: JSONArray()
        val out = ArrayList<UiDesignTopic>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val title = o.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) continue

            val tags = mutableListOf<String>()
            val tagsArr = o.optJSONArray("tags") ?: JSONArray()
            for (j in 0 until tagsArr.length()) {
                tagsArr.optString(j).trim().takeIf { it.isNotEmpty() }?.let { tags.add(it) }
            }

            val principles = mutableListOf<String>()
            val pArr = o.optJSONArray("principles") ?: JSONArray()
            for (j in 0 until pArr.length()) {
                pArr.optString(j).trim().takeIf { it.isNotEmpty() }?.let { principles.add(it) }
            }

            val snippets = mutableListOf<UiDesignSnippet>()
            val sArr = o.optJSONArray("snippets") ?: JSONArray()
            for (j in 0 until sArr.length()) {
                val sObj = sArr.optJSONObject(j) ?: continue
                val sTitle = sObj.optString("title").trim()
                val sCode = sObj.optString("code")
                if (sTitle.isNotEmpty() && sCode.isNotBlank()) {
                    snippets.add(
                        UiDesignSnippet(
                            title = sTitle,
                            language = sObj.optString("language", "xml"),
                            code = sCode
                        )
                    )
                }
            }

            out.add(
                UiDesignTopic(
                    id = id,
                    title = title,
                    category = o.optString("category", "general").trim().lowercase(),
                    tags = tags,
                    summary = o.optString("summary", "").trim(),
                    principles = principles,
                    snippets = snippets
                )
            )
        }
        return if (out.isEmpty()) FALLBACK_TOPICS else out
    }

    companion object {
        private val SYNONYM_MAP: Map<String, List<String>> = mapOf(
            "anim" to listOf("animation", "motion", "transition", "animator"),
            "animation" to listOf("motion", "transition", "animator", "scale", "fade", "shimmer"),
            "animations" to listOf("motion", "transition", "animator", "scale", "fade", "shimmer"),
            "motion" to listOf("animation", "transition", "scale", "spring"),
            "chart" to listOf("canvas", "graph", "gauge", "sparkline", "bar", "ring"),
            "charts" to listOf("canvas", "graph", "gauge", "sparkline", "bar", "ring"),
            "graph" to listOf("chart", "canvas", "sparkline", "bar"),
            "progress" to listOf("gauge", "ring", "canvas", "skeleton", "loading"),
            "loading" to listOf("skeleton", "shimmer", "state", "progress"),
            "skeleton" to listOf("shimmer", "loading", "placeholder", "state"),
            "form" to listOf("input", "stepper", "slider", "seekbar", "switch", "validation"),
            "settings" to listOf("preferences", "switch", "toggle", "form"),
            "tablet" to listOf("adaptive", "responsive", "grid", "scroll"),
            "responsive" to listOf("adaptive", "tablet", "grid", "layout"),
            "icon" to listOf("drawable", "badge", "asset", "launcher"),
            "icons" to listOf("drawable", "badge", "asset", "launcher")
        )

        private val FALLBACK_TOPICS = listOf(
            UiDesignTopic(
                id = "overview_and_visual_hierarchy",
                title = "Visual Hierarchy, Layout Rhythm & Anti-Slop Rules",
                category = "foundations",
                tags = listOf("hierarchy", "spacing", "modern", "polish"),
                summary = "Pick one focal hero zone, use 16dp outer margins and 16dp-20dp bordered cards, and style buttons with ripple drawables.",
                principles = listOf(
                    "Use 16dp-20dp horizontal screen padding and 12dp-16dp section spacing.",
                    "Style all interactive buttons with XML <ripple> + <shape> drawables (minHeight >= 48dp).",
                    "Use 1dp subtle border strokes and cohesive dark/light surface elevation steps."
                ),
                snippets = emptyList()
            )
        )
    }
}
