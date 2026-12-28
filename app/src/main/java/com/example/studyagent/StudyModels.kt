package com.example.studyagent

import org.json.JSONArray
import org.json.JSONObject

const val STUDY_AGENT_VERSION = "1.0"

val STUDY_ALLOWED_EXTENSIONS: Set<String> = setOf("pdf", "txt", "text")

enum class StudyThemeStyle(
    val id: String,
    val bgHex: Long,
    val surfaceHex: Long,
    val primaryHex: Long,
    val accentHex: Long,
    val textPrimaryHex: Long,
    val textMutedHex: Long,
    val borderHex: Long,
    val isDark: Boolean = false
) {
    ACADEMIC(
        id = "ACADEMIC",
        bgHex = 0xFFF7F9FC,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF1E3A8A,
        accentHex = 0xFF0EA5E9,
        textPrimaryHex = 0xFF0F172A,
        textMutedHex = 0xFF475569,
        borderHex = 0xFFDCE4F0
    ),
    PASTEL(
        id = "PASTEL",
        bgHex = 0xFFFDF7FA,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF7C3AED,
        accentHex = 0xFFEC4899,
        textPrimaryHex = 0xFF1F2937,
        textMutedHex = 0xFF6B7280,
        borderHex = 0xFFEDE0F5
    ),
    NOTEBOOK(
        id = "NOTEBOOK",
        bgHex = 0xFFFEFBF3,
        surfaceHex = 0xFFFFFDF8,
        primaryHex = 0xFFB45309,
        accentHex = 0xFFD97706,
        textPrimaryHex = 0xFF292524,
        textMutedHex = 0xFF57534E,
        borderHex = 0xFFECE2CC
    ),
    MIDNIGHT(
        id = "MIDNIGHT",
        bgHex = 0xFF0F172A,
        surfaceHex = 0xFF1E293B,
        primaryHex = 0xFF38BDF8,
        accentHex = 0xFFA78BFA,
        textPrimaryHex = 0xFFF8FAFC,
        textMutedHex = 0xFFCBD5E1,
        borderHex = 0xFF334155,
        isDark = true
    ),
    EMERALD(
        id = "EMERALD",
        bgHex = 0xFFF2FBF7,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF047857,
        accentHex = 0xFF10B981,
        textPrimaryHex = 0xFF064E3B,
        textMutedHex = 0xFF3F6258,
        borderHex = 0xFFCDECE0
    ),
    SUNSET(
        id = "SUNSET",
        bgHex = 0xFFFFF7F2,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFFC2410C,
        accentHex = 0xFFF97316,
        textPrimaryHex = 0xFF2D1B14,
        textMutedHex = 0xFF6E4E40,
        borderHex = 0xFFF6DBC8
    );

    companion object {
        fun fromId(raw: String?): StudyThemeStyle =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: ACADEMIC
    }
}

data class StudyAssetPage(
    val pageNumber: Int,
    val text: String
)

data class StudyAssetItem(
    val id: String,
    val conversationId: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val totalChars: Int,
    val isScannedOrEmpty: Boolean,
    val uploadedAt: Long,
    val localFilePath: String,
    val pagesJsonPath: String,
    val previewSnippet: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("conversationId", conversationId)
        .put("fileName", fileName)
        .put("extension", extension)
        .put("sizeBytes", sizeBytes)
        .put("pageCount", pageCount)
        .put("totalChars", totalChars)
        .put("isScannedOrEmpty", isScannedOrEmpty)
        .put("uploadedAt", uploadedAt)
        .put("localFilePath", localFilePath)
        .put("pagesJsonPath", pagesJsonPath)
        .put("previewSnippet", previewSnippet)

    fun toCompactModelJson(): JSONObject = JSONObject()
        .put("asset_id", id)
        .put("file_name", fileName)
        .put("extension", extension)
        .put("size_bytes", sizeBytes)
        .put("page_count", pageCount)
        .put("total_chars", totalChars)
        .put("is_scanned_or_empty", isScannedOrEmpty)
        .put("preview", previewSnippet.take(180))

    companion object {
        fun fromJson(obj: JSONObject): StudyAssetItem = StudyAssetItem(
            id = obj.optString("id"),
            conversationId = obj.optString("conversationId"),
            fileName = obj.optString("fileName"),
            extension = obj.optString("extension"),
            sizeBytes = obj.optLong("sizeBytes"),
            pageCount = obj.optInt("pageCount"),
            totalChars = obj.optInt("totalChars"),
            isScannedOrEmpty = obj.optBoolean("isScannedOrEmpty"),
            uploadedAt = obj.optLong("uploadedAt"),
            localFilePath = obj.optString("localFilePath"),
            pagesJsonPath = obj.optString("pagesJsonPath"),
            previewSnippet = obj.optString("previewSnippet")
        )
    }
}

data class StudySearchHit(
    val assetId: String,
    val fileName: String,
    val pageNumber: Int,
    val score: Int,
    val snippet: String
) {
    fun toModelJson(): JSONObject = JSONObject()
        .put("asset_id", assetId)
        .put("file_name", fileName)
        .put("page_number", pageNumber)
        .put("relevance_score", score)
        .put("snippet", snippet)
}

enum class StudyArtifactKind {
    PDF_NOTES,
    GRAPHIC_CARDS,
    QUIZ_PDF
}

data class StudyOutputArtifact(
    val id: String,
    val conversationId: String,
    val kind: StudyArtifactKind,
    val title: String,
    val subtitle: String,
    val themeId: String,
    val filePaths: List<String>,
    val pageCount: Int,
    val createdAt: Long,
    val quizId: String? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("conversationId", conversationId)
        .put("kind", kind.name)
        .put("title", title)
        .put("subtitle", subtitle)
        .put("themeId", themeId)
        .put("filePaths", JSONArray(filePaths))
        .put("pageCount", pageCount)
        .put("createdAt", createdAt)
        .put("quizId", quizId ?: "")

    companion object {
        fun fromJson(obj: JSONObject): StudyOutputArtifact {
            val arr = obj.optJSONArray("filePaths") ?: JSONArray()
            val paths = (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
            val kind = runCatching { StudyArtifactKind.valueOf(obj.optString("kind")) }
                .getOrDefault(StudyArtifactKind.PDF_NOTES)
            return StudyOutputArtifact(
                id = obj.optString("id"),
                conversationId = obj.optString("conversationId"),
                kind = kind,
                title = obj.optString("title"),
                subtitle = obj.optString("subtitle"),
                themeId = obj.optString("themeId", "ACADEMIC"),
                filePaths = paths,
                pageCount = obj.optInt("pageCount", paths.size.coerceAtLeast(1)),
                createdAt = obj.optLong("createdAt"),
                quizId = obj.optString("quizId").takeIf { it.isNotBlank() }
            )
        }
    }
}

enum class StudyQuestionType {
    MULTIPLE_CHOICE,
    TRUE_FALSE,
    DESCRIPTIVE
}

data class StudyQuizQuestion(
    val id: String,
    val type: StudyQuestionType,
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctOptionIndex: Int = -1,
    val modelAnswer: String = "",
    val explanation: String = "",
    val sourceRef: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("prompt", prompt)
        .put("options", JSONArray(options))
        .put("correctOptionIndex", correctOptionIndex)
        .put("modelAnswer", modelAnswer)
        .put("explanation", explanation)
        .put("sourceRef", sourceRef)

    companion object {
        fun fromJson(obj: JSONObject, fallbackIdx: Int): StudyQuizQuestion {
            val rawType = obj.optString("type", "MULTIPLE_CHOICE").uppercase()
            val type = when {
                rawType.contains("TRUE") || rawType.contains("FALSE") -> StudyQuestionType.TRUE_FALSE
                rawType.contains("DESC") || rawType.contains("OPEN") || rawType.contains("ESSAY") || rawType.contains("SHORT") -> StudyQuestionType.DESCRIPTIVE
                else -> StudyQuestionType.MULTIPLE_CHOICE
            }
            val optArr = obj.optJSONArray("options") ?: JSONArray()
            val options = (0 until optArr.length()).map { optArr.optString(it) }.filter { it.isNotBlank() }
            return StudyQuizQuestion(
                id = obj.optString("id").ifBlank { "q_${fallbackIdx + 1}" },
                type = type,
                prompt = obj.optString("prompt", obj.optString("question")),
                options = options,
                correctOptionIndex = obj.optInt("correctOptionIndex", obj.optInt("correct_option_index", -1)),
                modelAnswer = obj.optString("modelAnswer", obj.optString("model_answer", obj.optString("answer"))),
                explanation = obj.optString("explanation"),
                sourceRef = obj.optString("sourceRef", obj.optString("source_ref"))
            )
        }
    }
}

data class StudyQuiz(
    val id: String,
    val conversationId: String,
    val title: String,
    val subject: String,
    val themeId: String,
    val questions: List<StudyQuizQuestion>,
    val pdfPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastScorePercent: Int? = null,
    val lastAttemptAt: Long? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("conversationId", conversationId)
        .put("title", title)
        .put("subject", subject)
        .put("themeId", themeId)
        .put("questions", JSONArray().apply { questions.forEach { put(it.toJson()) } })
        .put("pdfPath", pdfPath ?: "")
        .put("createdAt", createdAt)
        .put("lastScorePercent", lastScorePercent ?: -1)
        .put("lastAttemptAt", lastAttemptAt ?: 0L)

    companion object {
        fun fromJson(obj: JSONObject): StudyQuiz {
            val qArr = obj.optJSONArray("questions") ?: JSONArray()
            val questions = (0 until qArr.length()).mapNotNull { i ->
                qArr.optJSONObject(i)?.let { StudyQuizQuestion.fromJson(it, i) }
            }
            val rawScore = obj.optInt("lastScorePercent", -1)
            val rawAttempt = obj.optLong("lastAttemptAt", 0L)
            return StudyQuiz(
                id = obj.optString("id"),
                conversationId = obj.optString("conversationId"),
                title = obj.optString("title"),
                subject = obj.optString("subject"),
                themeId = obj.optString("themeId", "ACADEMIC"),
                questions = questions,
                pdfPath = obj.optString("pdfPath").takeIf { it.isNotBlank() },
                createdAt = obj.optLong("createdAt"),
                lastScorePercent = rawScore.takeIf { it >= 0 },
                lastAttemptAt = rawAttempt.takeIf { it > 0L }
            )
        }
    }
}

data class StudyNoteSection(
    val heading: String,
    val summary: String = "",
    val bullets: List<String> = emptyList(),
    val highlightLabel: String = "",
    val highlightText: String = "",
    val exampleText: String = "",
    val tipText: String = "",
    val tableRows: List<List<String>> = emptyList()
)

data class StudyGraphicCardSpec(
    val badge: String = "",
    val title: String,
    val subtitle: String = "",
    val bullets: List<String> = emptyList(),
    val formulaOrRule: String = "",
    val example: String = "",
    val takeaway: String = ""
)

data class StudyAgentWorkspaceSummary(
    val assetCount: Int = 0,
    val outputCount: Int = 0,
    val quizCount: Int = 0
)
