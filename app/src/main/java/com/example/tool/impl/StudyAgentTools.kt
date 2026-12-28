package com.example.tool.impl

import com.example.security.SecurityGuards
import com.example.settings.SettingsPreferencesRepository
import com.example.studyagent.STUDY_AGENT_VERSION
import com.example.studyagent.StudyArtifactKind
import com.example.studyagent.StudyAssetRepository
import com.example.studyagent.StudyGraphicCardSpec
import com.example.studyagent.StudyGraphicRenderer
import com.example.studyagent.StudyNoteSection
import com.example.studyagent.StudyOutputArtifact
import com.example.studyagent.StudyQuestionType
import com.example.studyagent.StudyQuiz
import com.example.studyagent.StudyQuizQuestion
import com.example.studyagent.StudyThemeStyle
import com.example.tool.engine.AgentTool
import com.example.tool.engine.RiskLevel
import com.example.tool.engine.ToolCategory
import com.example.tool.engine.ToolExecutionContext
import com.example.tool.engine.ToolExecutionOutput
import com.example.tool.engine.ToolExecutionType
import com.example.tool.engine.ToolManifest
import com.example.tool.engine.VerificationStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val STUDY_AGENT_ONLY_TOOL_IDS: Set<String> = setOf(
    "study_list_assets",
    "study_search_assets",
    "study_read_asset_pages",
    "study_generate_notes_pdf",
    "study_generate_graphic_cards",
    "study_create_quiz",
    "study_list_outputs"
)

val STUDY_AGENT_WEB_TOOL_IDS: Set<String> = setOf(
    "web_search",
    "extract_page_content",
    "search_within_page"
)

val STUDY_AGENT_ALLOWED_TOOL_IDS: Set<String> =
    STUDY_AGENT_ONLY_TOOL_IDS + STUDY_AGENT_WEB_TOOL_IDS

private fun studySchema(
    props: Map<String, JSONObject>,
    required: List<String> = emptyList()
): JSONObject {
    val p = JSONObject()
    props.forEach { (k, v) -> p.put(k, v) }
    return JSONObject()
        .put("type", "object")
        .put("properties", p)
        .put("required", JSONArray(required))
}

private fun studyStr(desc: String) = JSONObject().put("type", "string").put("description", desc)
private fun studyInt(desc: String) = JSONObject().put("type", "integer").put("description", desc)
private fun studyBool(desc: String) = JSONObject().put("type", "boolean").put("description", desc)
private fun studyArr(desc: String, itemObj: JSONObject) = JSONObject()
    .put("type", "array")
    .put("description", desc)
    .put("items", itemObj)

private fun studyFail(context: ToolExecutionContext, userMsg: String, err: String): ToolExecutionOutput =
    ToolExecutionOutput(
        callId = context.executionId,
        executionId = context.executionId,
        success = false,
        structuredJson = JSONObject().put("error", err),
        summaryForUser = userMsg,
        summaryForModel = err,
        errorMessage = err
    )

private fun parseForceRtl(directionRaw: String?): Boolean? = when (directionRaw?.trim()?.lowercase()) {
    "rtl" -> true
    "ltr" -> false
    else -> null
}

private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        arr.optString(i).trim().takeIf { it.isNotEmpty() }
    }
}

private fun parseTableRows(arr: JSONArray?): List<List<String>> {
    if (arr == null) return emptyList()
    val rows = mutableListOf<List<String>>()
    for (i in 0 until arr.length()) {
        val rowArr = arr.optJSONArray(i) ?: continue
        val cells = (0 until rowArr.length()).map { j -> rowArr.optString(j).trim() }
        if (cells.any { it.isNotEmpty() }) rows.add(cells)
    }
    return rows
}

fun buildStudyAgentTools(
    assetRepo: StudyAssetRepository,
    renderer: StudyGraphicRenderer,
    settingsRepo: SettingsPreferencesRepository
): List<AgentTool> {

    val listAssetsTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_list_assets",
            displayName = "List Study Assets",
            description = "List all PDF, TXT, and TEXT study files uploaded to this Study Agent chat with compact metadata only (asset_id, file_name, extension, page_count, total_chars, is_scanned_or_empty, short preview). Always call this first before searching or reading files.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.READ_ONLY,
            inputSchema = studySchema(emptyMap()),
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val assets = assetRepo.listAssets(context.conversationId)
            val arr = JSONArray().apply {
                assets.forEach { put(it.toCompactModelJson()) }
            }
            val json = JSONObject()
                .put("asset_count", assets.size)
                .put("assets", arr)
            val userMsg = if (assets.isEmpty()) {
                "No study assets uploaded in this chat yet."
            } else {
                "Listed ${assets.size} study asset(s)."
            }
            val modelPayload = SecurityGuards.wrapUntrustedContent("study_assets_list", json.toString(), 6_000)
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = json,
                summaryForUser = userMsg,
                summaryForModel = modelPayload
            )
        }
    }

    val searchAssetsTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_search_assets",
            displayName = "Search Study Assets",
            description = "Token-efficient keyword search across cached pages of uploaded PDF/TXT/TEXT study assets in this chat. Returns ranked snippets with exact asset_id and page_number so you only read relevant pages.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.READ_ONLY,
            inputSchema = studySchema(
                props = mapOf(
                    "query" to studyStr("Search terms or topic (e.g., 'lesson 3', 'grammar', 'present perfect', 'فرمول')."),
                    "asset_id" to studyStr("Optional asset_id to limit search to one file."),
                    "max_hits" to studyInt("Maximum number of page hits to return (1..20, default 8).")
                ),
                required = listOf("query")
            ),
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val query = args.optString("query").trim()
            if (query.isEmpty()) return studyFail(context, "Search query is required.", "Missing query")
            val assetId = args.optString("asset_id").takeIf { it.isNotBlank() }
            val maxHits = args.optInt("max_hits", 8).coerceIn(1, 20)
            val hits = assetRepo.searchAssets(context.conversationId, query, assetId, maxHits)
            val hitsArr = JSONArray().apply { hits.forEach { put(it.toModelJson()) } }
            val json = JSONObject()
                .put("query", query)
                .put("hit_count", hits.size)
                .put("hits", hitsArr)
            val modelPayload = SecurityGuards.wrapUntrustedContent("study_search:$query", json.toString(), 8_000)
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = json,
                summaryForUser = "Found ${hits.size} match(es) for \"$query\".",
                summaryForModel = modelPayload
            )
        }
    }

    val readAssetPagesTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_read_asset_pages",
            displayName = "Read Study Asset Pages",
            description = "Read extracted text from a specific page range of one uploaded PDF/TXT/TEXT asset. Bounded by max_chars to keep token usage minimal. Never read entire long books at once; use study_search_assets first to locate exact pages.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.READ_ONLY,
            inputSchema = studySchema(
                props = mapOf(
                    "asset_id" to studyStr("Exact asset_id returned by study_list_assets or study_search_assets."),
                    "start_page" to studyInt("First 1-based page number to read (default 1)."),
                    "end_page" to studyInt("Last 1-based page number to read (default start_page)."),
                    "max_chars" to studyInt("Maximum extracted characters to return (1000..16000, default 8000).")
                ),
                required = listOf("asset_id")
            ),
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val assetId = args.optString("asset_id").trim()
            if (assetId.isEmpty()) return studyFail(context, "asset_id is required.", "Missing asset_id")
            val startPage = args.optInt("start_page", 1).coerceAtLeast(1)
            val endPage = args.optInt("end_page", startPage).coerceAtLeast(startPage)
            val maxChars = args.optInt("max_chars", 8_000).coerceIn(1_000, 16_000)

            val res = assetRepo.readAssetPages(
                convId = context.conversationId,
                assetId = assetId,
                startPage = startPage,
                endPage = endPage,
                maxChars = maxChars
            )
            return res.fold(
                onSuccess = { json ->
                    val fileName = json.optString("file_name", assetId)
                    val isScanned = json.optBoolean("is_scanned_or_empty", false)
                    val msg = if (isScanned) {
                        "$fileName appears scanned or empty (no selectable text)."
                    } else {
                        "Read pages $startPage–$endPage of $fileName."
                    }
                    ToolExecutionOutput(
                        callId = context.executionId,
                        executionId = context.executionId,
                        success = true,
                        structuredJson = json,
                        summaryForUser = msg,
                        summaryForModel = SecurityGuards.wrapUntrustedContent("study_asset:$fileName", json.toString(), 16_500)
                    )
                },
                onFailure = { err ->
                    studyFail(context, "Failed to read study asset pages.", err.message ?: "Read error")
                }
            )
        }
    }

    val generateNotesPdfTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_generate_notes_pdf",
            displayName = "Generate Study Notes PDF",
            description = "Render a commercial-grade, visually styled multi-page A4 PDF handout/summary natively on-device (supports Persian/Arabic RTL and English LTR, tables, highlight boxes, examples, tips, and 6 selectable themes: ACADEMIC, PASTEL, NOTEBOOK, MIDNIGHT, EMERALD, SUNSET).",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.LOW_RISK,
            timeoutMs = 45_000L,
            isIdempotent = false,
            maxRetries = 1,
            inputSchema = studySchema(
                props = mapOf(
                    "title" to studyStr("Document title shown on the cover header."),
                    "subtitle" to studyStr("Optional subtitle (chapter, lesson, scope)."),
                    "subject" to studyStr("Subject pill label (e.g., 'English Grammar', 'فیزیک', 'Lesson 3')."),
                    "theme" to studyStr("Visual theme: ACADEMIC, PASTEL, NOTEBOOK, MIDNIGHT, EMERALD, or SUNSET."),
                    "direction" to studyStr("Text direction: 'auto', 'rtl', or 'ltr'."),
                    "sections" to studyArr(
                        "Ordered sections of the study handout.",
                        studySchema(
                            props = mapOf(
                                "heading" to studyStr("Section title."),
                                "summary" to studyStr("Concise explanation paragraph."),
                                "bullets" to studyArr("Key bullet points.", studyStr("Bullet text.")),
                                "highlight_label" to studyStr("Optional label for rule/formula box (e.g., 'Key Rule', 'فرمول')."),
                                "highlight_text" to studyStr("Important formula, grammar structure, or rule."),
                                "example_text" to studyStr("Worked example or sample sentence."),
                                "tip_text" to studyStr("Exam tip or memory trick."),
                                "table_rows" to studyArr(
                                    "Optional table rows (first row is header).",
                                    JSONObject().put("type", "array").put("items", studyStr("Cell text."))
                                )
                            ),
                            required = listOf("heading")
                        )
                    )
                ),
                required = listOf("title", "sections")
            ),
            verificationStrategy = VerificationStrategy.FILE_EXISTS_AND_SIZE
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val title = args.optString("title").trim()
            val secArr = args.optJSONArray("sections")
            if (title.isEmpty() || secArr == null || secArr.length() == 0) {
                return studyFail(context, "Title and at least one section are required.", "Missing title or sections")
            }

            val settings = settingsRepo.settingsFlow.firstOrNull()
            val themeRaw = args.optString("theme").ifBlank { settings?.studyAgentDefaultTheme ?: "ACADEMIC" }
            val theme = StudyThemeStyle.fromId(themeRaw)
            val subtitle = args.optString("subtitle").trim()
            val subject = args.optString("subject").trim().ifBlank { "Study Notes" }
            val forceRtl = parseForceRtl(args.optString("direction"))

            val sections = mutableListOf<StudyNoteSection>()
            for (i in 0 until secArr.length()) {
                val obj = secArr.optJSONObject(i) ?: continue
                val heading = obj.optString("heading").trim()
                if (heading.isEmpty()) continue
                sections.add(
                    StudyNoteSection(
                        heading = heading,
                        summary = obj.optString("summary").trim(),
                        bullets = jsonArrayToStrings(obj.optJSONArray("bullets")),
                        highlightLabel = obj.optString("highlight_label").trim(),
                        highlightText = obj.optString("highlight_text").trim(),
                        exampleText = obj.optString("example_text").trim(),
                        tipText = obj.optString("tip_text").trim(),
                        tableRows = parseTableRows(obj.optJSONArray("table_rows"))
                    )
                )
            }
            if (sections.isEmpty()) {
                return studyFail(context, "No valid sections provided.", "Empty sections after parsing")
            }

            return runCatching {
                val (file, pageCount) = withContext(Dispatchers.Default) {
                    renderer.renderStudyNotesPdf(
                        outputDir = assetRepo.outputsDir(context.conversationId),
                        title = title,
                        subtitle = subtitle,
                        subject = subject,
                        theme = theme,
                        sections = sections,
                        forceRtl = forceRtl
                    )
                }
                val artifact = StudyOutputArtifact(
                    id = "art_${UUID.randomUUID().toString().take(8)}",
                    conversationId = context.conversationId,
                    kind = StudyArtifactKind.PDF_NOTES,
                    title = title,
                    subtitle = subtitle.ifBlank { subject },
                    themeId = theme.id,
                    filePaths = listOf(file.absolutePath),
                    pageCount = pageCount,
                    createdAt = System.currentTimeMillis()
                )
                assetRepo.addArtifact(context.conversationId, artifact)
                val autoSaved = if (settings?.studyAgentAutoSaveGallery == true) {
                    assetRepo.saveArtifactToDevice(artifact).isSuccess
                } else false

                val json = JSONObject()
                    .put("artifact_id", artifact.id)
                    .put("kind", artifact.kind.name)
                    .put("title", title)
                    .put("theme", theme.id)
                    .put("page_count", pageCount)
                    .put("file_path", file.absolutePath)
                    .put("auto_saved_to_device", autoSaved)

                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = json,
                    summaryForUser = "Created PDF notes \"$title\" ($pageCount page(s), theme ${theme.id}).",
                    summaryForModel = json.toString(),
                    targetPathOrScope = file.absolutePath
                )
            }.getOrElse { err ->
                studyFail(context, "Failed to render PDF notes.", err.message ?: "PDF render error")
            }
        }
    }

    val generateGraphicCardsTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_generate_graphic_cards",
            displayName = "Generate Graphic Study Cards",
            description = "Render 1 or more high-resolution (1080x1350) graphic study/infographic PNG cards natively on-device (NO AI image model used!). Great for grammar summaries, key formulas, cheat-sheets, and flashcards with crisp Persian/Arabic/English typography and 6 selectable themes: ACADEMIC, PASTEL, NOTEBOOK, MIDNIGHT, EMERALD, SUNSET.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.LOW_RISK,
            timeoutMs = 45_000L,
            isIdempotent = false,
            maxRetries = 1,
            inputSchema = studySchema(
                props = mapOf(
                    "title" to studyStr("Deck title for the graphic card set."),
                    "theme" to studyStr("Visual theme: ACADEMIC, PASTEL, NOTEBOOK, MIDNIGHT, EMERALD, or SUNSET."),
                    "direction" to studyStr("Text direction: 'auto', 'rtl', or 'ltr'."),
                    "cards" to studyArr(
                        "One or more graphic infographic cards to render (1..15).",
                        studySchema(
                            props = mapOf(
                                "badge" to studyStr("Top pill label (e.g., 'Grammar', 'Rule 01', 'نکته مهم')."),
                                "title" to studyStr("Main headline of the card."),
                                "subtitle" to studyStr("Short clarifying subtitle."),
                                "formula_or_rule" to studyStr("Highlighted central formula, structure, or rule."),
                                "bullets" to studyArr("3..6 concise key points.", studyStr("Key point text.")),
                                "example" to studyStr("Concrete example sentence or solved step."),
                                "takeaway" to studyStr("Bottom summary/memory tip.")
                            ),
                            required = listOf("title")
                        )
                    )
                ),
                required = listOf("title", "cards")
            ),
            verificationStrategy = VerificationStrategy.FILE_EXISTS_AND_SIZE
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val title = args.optString("title").trim()
            val cardsArr = args.optJSONArray("cards")
            if (title.isEmpty() || cardsArr == null || cardsArr.length() == 0) {
                return studyFail(context, "Title and at least one card are required.", "Missing title or cards")
            }

            val settings = settingsRepo.settingsFlow.firstOrNull()
            val themeRaw = args.optString("theme").ifBlank { settings?.studyAgentDefaultTheme ?: "ACADEMIC" }
            val theme = StudyThemeStyle.fromId(themeRaw)
            val forceRtl = parseForceRtl(args.optString("direction"))

            val cards = mutableListOf<StudyGraphicCardSpec>()
            val limit = cardsArr.length().coerceAtMost(15)
            for (i in 0 until limit) {
                val obj = cardsArr.optJSONObject(i) ?: continue
                val cardTitle = obj.optString("title").trim()
                if (cardTitle.isEmpty()) continue
                cards.add(
                    StudyGraphicCardSpec(
                        badge = obj.optString("badge").trim(),
                        title = cardTitle,
                        subtitle = obj.optString("subtitle").trim(),
                        bullets = jsonArrayToStrings(obj.optJSONArray("bullets")),
                        formulaOrRule = obj.optString("formula_or_rule").trim(),
                        example = obj.optString("example").trim(),
                        takeaway = obj.optString("takeaway").trim()
                    )
                )
            }
            if (cards.isEmpty()) {
                return studyFail(context, "No valid graphic cards provided.", "Empty cards after parsing")
            }

            return runCatching {
                val files = withContext(Dispatchers.Default) {
                    renderer.renderGraphicCardsPng(
                        outputDir = assetRepo.outputsDir(context.conversationId),
                        deckTitle = title,
                        theme = theme,
                        cards = cards,
                        forceRtl = forceRtl
                    )
                }
                val artifact = StudyOutputArtifact(
                    id = "art_${UUID.randomUUID().toString().take(8)}",
                    conversationId = context.conversationId,
                    kind = StudyArtifactKind.GRAPHIC_CARDS,
                    title = title,
                    subtitle = "${files.size} graphic card(s)",
                    themeId = theme.id,
                    filePaths = files.map { it.absolutePath },
                    pageCount = files.size,
                    createdAt = System.currentTimeMillis()
                )
                assetRepo.addArtifact(context.conversationId, artifact)
                val autoSaved = if (settings?.studyAgentAutoSaveGallery == true) {
                    assetRepo.saveArtifactToDevice(artifact).isSuccess
                } else false

                val json = JSONObject()
                    .put("artifact_id", artifact.id)
                    .put("kind", artifact.kind.name)
                    .put("title", title)
                    .put("theme", theme.id)
                    .put("card_count", files.size)
                    .put("file_paths", JSONArray(files.map { it.absolutePath }))
                    .put("auto_saved_to_device", autoSaved)

                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = json,
                    summaryForUser = "Created ${files.size} graphic study card(s) for \"$title\" (theme ${theme.id}).",
                    summaryForModel = json.toString(),
                    targetPathOrScope = files.firstOrNull()?.absolutePath.orEmpty()
                )
            }.getOrElse { err ->
                studyFail(context, "Failed to render graphic cards.", err.message ?: "Card render error")
            }
        }
    }

    val createQuizTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_create_quiz",
            displayName = "Create Interactive Study Quiz",
            description = "Create a persistent, interactive quiz inside this Study Agent chat supporting MULTIPLE_CHOICE, TRUE_FALSE, and DESCRIPTIVE questions with explanations and source page citations. Optionally exports a printable PDF version with answer key.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.LOW_RISK,
            timeoutMs = 35_000L,
            isIdempotent = false,
            maxRetries = 1,
            inputSchema = studySchema(
                props = mapOf(
                    "title" to studyStr("Quiz title (e.g., 'Lesson 3 Grammar Test')."),
                    "subject" to studyStr("Subject or topic label."),
                    "theme" to studyStr("Visual theme for the quiz and PDF: ACADEMIC, PASTEL, NOTEBOOK, MIDNIGHT, EMERALD, or SUNSET."),
                    "generate_pdf" to studyBool("Also generate a printable PDF version of the quiz (default true)."),
                    "include_answer_key" to studyBool("Include answer key and explanations at the end of the PDF (default true)."),
                    "direction" to studyStr("Text direction for PDF: 'auto', 'rtl', or 'ltr'."),
                    "questions" to studyArr(
                        "Ordered quiz questions (1..40).",
                        studySchema(
                            props = mapOf(
                                "type" to studyStr("MULTIPLE_CHOICE, TRUE_FALSE, or DESCRIPTIVE."),
                                "prompt" to studyStr("Question text."),
                                "options" to studyArr("Options for MULTIPLE_CHOICE (usually 4) or TRUE_FALSE (2).", studyStr("Option text.")),
                                "correct_option_index" to studyInt("0-based index of correct option for MULTIPLE_CHOICE or TRUE_FALSE."),
                                "model_answer" to studyStr("Reference answer for DESCRIPTIVE questions (or text answer for objective questions)."),
                                "explanation" to studyStr("Short explanation shown after grading."),
                                "source_ref" to studyStr("Optional source citation (e.g., 'book.pdf p.14').")
                            ),
                            required = listOf("type", "prompt")
                        )
                    )
                ),
                required = listOf("title", "questions")
            ),
            verificationStrategy = VerificationStrategy.STATE_PERSISTED
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val title = args.optString("title").trim()
            val qArr = args.optJSONArray("questions")
            if (title.isEmpty() || qArr == null || qArr.length() == 0) {
                return studyFail(context, "Quiz title and questions are required.", "Missing title or questions")
            }

            val settings = settingsRepo.settingsFlow.firstOrNull()
            val theme = StudyThemeStyle.fromId(
                args.optString("theme").ifBlank { settings?.studyAgentDefaultTheme ?: "ACADEMIC" }
            )
            val subject = args.optString("subject").trim().ifBlank { "Study Quiz" }
            val generatePdf = args.optBoolean("generate_pdf", true)
            val includeAnswerKey = args.optBoolean("include_answer_key", true)
            val forceRtl = parseForceRtl(args.optString("direction"))

            val questions = mutableListOf<StudyQuizQuestion>()
            val limit = qArr.length().coerceAtMost(40)
            for (i in 0 until limit) {
                val obj = qArr.optJSONObject(i) ?: continue
                val prompt = obj.optString("prompt", obj.optString("question")).trim()
                if (prompt.isEmpty()) continue
                val rawType = obj.optString("type", "MULTIPLE_CHOICE").uppercase()
                val type = when {
                    rawType.contains("TRUE") || rawType.contains("FALSE") -> StudyQuestionType.TRUE_FALSE
                    rawType.contains("DESC") || rawType.contains("OPEN") || rawType.contains("ESSAY") || rawType.contains("SHORT") ->
                        StudyQuestionType.DESCRIPTIVE
                    else -> StudyQuestionType.MULTIPLE_CHOICE
                }
                val parsedOpts = jsonArrayToStrings(obj.optJSONArray("options"))
                val finalOpts = if (type == StudyQuestionType.TRUE_FALSE && parsedOpts.size < 2) {
                    val isRtlPrompt = prompt.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }
                    if (isRtlPrompt) listOf("درست", "نادرست") else listOf("True", "False")
                } else parsedOpts
                val correctIdx = obj.optInt("correct_option_index", obj.optInt("correctOptionIndex", -1))
                    .let { idx -> if (type != StudyQuestionType.DESCRIPTIVE && finalOpts.isNotEmpty() && idx in finalOpts.indices) idx else if (type != StudyQuestionType.DESCRIPTIVE && finalOpts.isNotEmpty()) 0 else -1 }
                questions.add(
                    StudyQuizQuestion(
                        id = "q_${i + 1}",
                        type = type,
                        prompt = prompt,
                        options = finalOpts,
                        correctOptionIndex = correctIdx,
                        modelAnswer = obj.optString("model_answer", obj.optString("modelAnswer", obj.optString("answer"))).trim(),
                        explanation = obj.optString("explanation").trim(),
                        sourceRef = obj.optString("source_ref", obj.optString("sourceRef")).trim()
                    )
                )
            }
            if (questions.isEmpty()) {
                return studyFail(context, "No valid quiz questions found.", "Empty questions after parsing")
            }

            return runCatching {
                val quizId = "quiz_${UUID.randomUUID().toString().take(8)}"
                val draftQuiz = StudyQuiz(
                    id = quizId,
                    conversationId = context.conversationId,
                    title = title,
                    subject = subject,
                    themeId = theme.id,
                    questions = questions,
                    createdAt = System.currentTimeMillis()
                )
                var pdfPath: String? = null
                var pdfArtifactId: String? = null
                if (generatePdf) {
                    val (pdfFile, pageCount) = withContext(Dispatchers.Default) {
                        renderer.renderQuizPdf(
                            outputDir = assetRepo.outputsDir(context.conversationId),
                            quiz = draftQuiz,
                            includeAnswerKey = includeAnswerKey,
                            forceRtl = forceRtl
                        )
                    }
                    pdfPath = pdfFile.absolutePath
                    val artifact = StudyOutputArtifact(
                        id = "art_${UUID.randomUUID().toString().take(8)}",
                        conversationId = context.conversationId,
                        kind = StudyArtifactKind.QUIZ_PDF,
                        title = title,
                        subtitle = "${questions.size} question(s)",
                        themeId = theme.id,
                        filePaths = listOf(pdfFile.absolutePath),
                        pageCount = pageCount,
                        createdAt = System.currentTimeMillis(),
                        quizId = quizId
                    )
                    pdfArtifactId = artifact.id
                    assetRepo.addArtifact(context.conversationId, artifact)
                    if (settings?.studyAgentAutoSaveGallery == true) {
                        assetRepo.saveArtifactToDevice(artifact)
                    }
                }
                val finalQuiz = draftQuiz.copy(pdfPath = pdfPath)
                assetRepo.addQuiz(context.conversationId, finalQuiz)

                val json = JSONObject()
                    .put("quiz_id", quizId)
                    .put("title", title)
                    .put("question_count", questions.size)
                    .put("theme", theme.id)
                    .put("pdf_generated", pdfPath != null)
                    .put("pdf_artifact_id", pdfArtifactId ?: "")
                ToolExecutionOutput(
                    callId = context.executionId,
                    executionId = context.executionId,
                    success = true,
                    structuredJson = json,
                    summaryForUser = "Created interactive quiz \"$title\" with ${questions.size} question(s).",
                    summaryForModel = json.toString()
                )
            }.getOrElse { err ->
                studyFail(context, "Failed to create study quiz.", err.message ?: "Quiz creation error")
            }
        }
    }

    val listOutputsTool = object : AgentTool {
        override val manifest = ToolManifest(
            toolId = "study_list_outputs",
            displayName = "List Study Outputs",
            description = "List all PDF handouts, graphic study card sets, and interactive quizzes generated in this Study Agent chat.",
            category = ToolCategory.STUDY_AGENT,
            implementationVersion = STUDY_AGENT_VERSION,
            executionType = ToolExecutionType.LOCAL_LIBRARY,
            riskLevel = RiskLevel.READ_ONLY,
            inputSchema = studySchema(emptyMap()),
            verificationStrategy = VerificationStrategy.NONE_READ_ONLY
        )

        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolExecutionOutput {
            val artifacts = assetRepo.listArtifacts(context.conversationId)
            val quizzes = assetRepo.listQuizzes(context.conversationId)
            val artArr = JSONArray().apply {
                artifacts.forEach { a ->
                    put(
                        JSONObject()
                            .put("artifact_id", a.id)
                            .put("kind", a.kind.name)
                            .put("title", a.title)
                            .put("theme", a.themeId)
                            .put("pages_or_cards", a.pageCount)
                    )
                }
            }
            val quizArr = JSONArray().apply {
                quizzes.forEach { q ->
                    put(
                        JSONObject()
                            .put("quiz_id", q.id)
                            .put("title", q.title)
                            .put("questions", q.questions.size)
                            .put("last_score_percent", q.lastScorePercent ?: -1)
                    )
                }
            }
            val json = JSONObject()
                .put("artifacts", artArr)
                .put("quizzes", quizArr)
            return ToolExecutionOutput(
                callId = context.executionId,
                executionId = context.executionId,
                success = true,
                structuredJson = json,
                summaryForUser = "Listed ${artifacts.size} output(s) and ${quizzes.size} quiz(zes).",
                summaryForModel = json.toString()
            )
        }
    }

    return listOf(
        listAssetsTool,
        searchAssetsTool,
        readAssetPagesTool,
        generateNotesPdfTool,
        generateGraphicCardsTool,
        createQuizTool,
        listOutputsTool
    )
}
