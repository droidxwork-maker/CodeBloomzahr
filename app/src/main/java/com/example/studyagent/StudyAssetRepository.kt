package com.example.studyagent

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class StudyAssetRepository(private val context: Context) {

    private val rootDir = File(context.filesDir, "study_agent").apply { mkdirs() }
    private val mutex = Mutex()
    private val pdfBoxReady = AtomicBoolean(false)

    private val _assetsByConv = MutableStateFlow<Map<String, List<StudyAssetItem>>>(emptyMap())
    val assetsByConv: StateFlow<Map<String, List<StudyAssetItem>>> = _assetsByConv.asStateFlow()

    private val _artifactsByConv = MutableStateFlow<Map<String, List<StudyOutputArtifact>>>(emptyMap())
    val artifactsByConv: StateFlow<Map<String, List<StudyOutputArtifact>>> = _artifactsByConv.asStateFlow()

    private val _quizzesByConv = MutableStateFlow<Map<String, List<StudyQuiz>>>(emptyMap())
    val quizzesByConv: StateFlow<Map<String, List<StudyQuiz>>> = _quizzesByConv.asStateFlow()

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxReady.compareAndSet(false, true)) {
            runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        }
    }

    private fun convDir(convId: String): File {
        val safe = convId.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        return File(rootDir, safe).apply { mkdirs() }
    }

    private fun assetsDir(convId: String): File = File(convDir(convId), "assets").apply { mkdirs() }
    fun outputsDir(convId: String): File = File(convDir(convId), "outputs").apply { mkdirs() }
    private fun assetsManifestFile(convId: String): File = File(convDir(convId), "assets.json")
    private fun artifactsManifestFile(convId: String): File = File(convDir(convId), "artifacts.json")
    private fun quizzesManifestFile(convId: String): File = File(convDir(convId), "quizzes.json")

    suspend fun loadConversationWorkspace(convId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadAssetsLocked(convId)
            loadArtifactsLocked(convId)
            loadQuizzesLocked(convId)
        }
    }

    private fun loadAssetsLocked(convId: String): List<StudyAssetItem> {
        val file = assetsManifestFile(convId)
        val items = if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { StudyAssetItem.fromJson(it) }
                }.filter { File(it.localFilePath).exists() }
            }.getOrDefault(emptyList())
        } else emptyList()
        _assetsByConv.value = _assetsByConv.value + (convId to items)
        return items
    }

    private fun saveAssetsLocked(convId: String, items: List<StudyAssetItem>) {
        val arr = JSONArray().apply { items.forEach { put(it.toJson()) } }
        assetsManifestFile(convId).writeText(arr.toString())
        _assetsByConv.value = _assetsByConv.value + (convId to items)
    }

    private fun loadArtifactsLocked(convId: String): List<StudyOutputArtifact> {
        val file = artifactsManifestFile(convId)
        val items = if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { StudyOutputArtifact.fromJson(it) }
                }
            }.getOrDefault(emptyList())
        } else emptyList()
        _artifactsByConv.value = _artifactsByConv.value + (convId to items)
        return items
    }

    private fun saveArtifactsLocked(convId: String, items: List<StudyOutputArtifact>) {
        val arr = JSONArray().apply { items.forEach { put(it.toJson()) } }
        artifactsManifestFile(convId).writeText(arr.toString())
        _artifactsByConv.value = _artifactsByConv.value + (convId to items)
    }

    private fun loadQuizzesLocked(convId: String): List<StudyQuiz> {
        val file = quizzesManifestFile(convId)
        val items = if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { StudyQuiz.fromJson(it) }
                }
            }.getOrDefault(emptyList())
        } else emptyList()
        _quizzesByConv.value = _quizzesByConv.value + (convId to items)
        return items
    }

    private fun saveQuizzesLocked(convId: String, items: List<StudyQuiz>) {
        val arr = JSONArray().apply { items.forEach { put(it.toJson()) } }
        quizzesManifestFile(convId).writeText(arr.toString())
        _quizzesByConv.value = _quizzesByConv.value + (convId to items)
    }

    private fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val raw = queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "document.pdf"
        return raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F]"), "_")
            .trim()
    }

    private fun extractExtension(fileName: String, mimeType: String?): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (fromName.isNotBlank()) return fromName
        return when (mimeType?.lowercase(Locale.US)) {
            "application/pdf" -> "pdf"
            "text/plain" -> "txt"
            else -> ""
        }
    }

    suspend fun importAssetFromUri(convId: String, uri: Uri): Result<StudyAssetItem> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val displayName = resolveDisplayName(uri)
            val ext = extractExtension(displayName, mime)
            if (ext !in STUDY_ALLOWED_EXTENSIONS) {
                throw IllegalArgumentException("UNSUPPORTED_EXT:$ext")
            }

            val assetId = "asset_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = displayName.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF]"), "_").take(90)
                .ifBlank { "$assetId.$ext" }
            val destFile = File(assetsDir(convId), "${assetId}_$safeFileName")

            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { out ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Could not open selected file.")

            val maxBytes = 60L * 1024L * 1024L
            if (destFile.length() <= 0L) {
                destFile.delete()
                throw IllegalStateException("Selected file is empty.")
            }
            if (destFile.length() > maxBytes) {
                destFile.delete()
                throw IllegalStateException("File exceeds 60 MB limit.")
            }

            val pages = if (ext == "pdf") {
                extractPdfPagesWithPdfBox(destFile)
            } else {
                extractTextPages(destFile)
            }

            val pagesFile = File(assetsDir(convId), "${assetId}_pages.json")
            val pagesJsonArr = JSONArray().apply {
                pages.forEach { p ->
                    put(
                        JSONObject()
                            .put("page", p.pageNumber)
                            .put("text", p.text)
                    )
                }
            }
            pagesFile.writeText(pagesJsonArr.toString())

            val totalChars = pages.sumOf { it.text.length }
            val isScanned = pages.isEmpty() || totalChars < 20
            val preview = pages.firstOrNull { it.text.isNotBlank() }?.text
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(220)
                .orEmpty()

            val item = StudyAssetItem(
                id = assetId,
                conversationId = convId,
                fileName = displayName,
                extension = ext,
                sizeBytes = destFile.length(),
                pageCount = pages.size.coerceAtLeast(if (ext == "pdf") 1 else 0),
                totalChars = totalChars,
                isScannedOrEmpty = isScanned,
                uploadedAt = System.currentTimeMillis(),
                localFilePath = destFile.absolutePath,
                pagesJsonPath = pagesFile.absolutePath,
                previewSnippet = preview
            )

            mutex.withLock {
                val existing = loadAssetsLocked(convId)
                saveAssetsLocked(convId, listOf(item) + existing)
            }
            item
        }
    }

    private fun extractPdfPagesWithPdfBox(file: File): List<StudyAssetPage> {
        ensurePdfBoxInitialized()
        return PDDocument.load(file).use { document ->
            val totalPages = document.numberOfPages.coerceAtLeast(0)
            if (totalPages == 0) return emptyList()
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            val result = ArrayList<StudyAssetPage>(totalPages)
            for (pageNum in 1..totalPages) {
                stripper.startPage = pageNum
                stripper.endPage = pageNum
                val raw = runCatching { stripper.getText(document) }.getOrDefault("")
                val cleaned = raw
                    .replace("\r\n", "\n")
                    .replace(Regex("[ \\t]+"), " ")
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
                result.add(StudyAssetPage(pageNum, cleaned))
            }
            result
        }
    }

    private fun extractTextPages(file: File): List<StudyAssetPage> {
        val raw = file.readBytes().toString(Charsets.UTF_8)
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (raw.isEmpty()) return emptyList()
        val chunkSize = 2_200
        val pages = mutableListOf<StudyAssetPage>()
        var cursor = 0
        var pageNum = 1
        while (cursor < raw.length) {
            var end = (cursor + chunkSize).coerceAtMost(raw.length)
            if (end < raw.length) {
                val newlineBreak = raw.lastIndexOf('\n', end)
                if (newlineBreak > cursor + chunkSize / 2) {
                    end = newlineBreak
                } else {
                    val spaceBreak = raw.lastIndexOf(' ', end)
                    if (spaceBreak > cursor + chunkSize / 2) end = spaceBreak
                }
            }
            val chunk = raw.substring(cursor, end).trim()
            if (chunk.isNotEmpty()) {
                pages.add(StudyAssetPage(pageNum, chunk))
                pageNum++
            }
            cursor = end
            while (cursor < raw.length && (raw[cursor] == '\n' || raw[cursor] == ' ')) cursor++
        }
        return pages
    }

    suspend fun listAssets(convId: String): List<StudyAssetItem> = withContext(Dispatchers.IO) {
        mutex.withLock { loadAssetsLocked(convId) }
    }

    suspend fun deleteAsset(convId: String, assetId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = loadAssetsLocked(convId)
            val target = current.firstOrNull { it.id == assetId }
            if (target != null) {
                runCatching { File(target.localFilePath).delete() }
                runCatching { File(target.pagesJsonPath).delete() }
            }
            saveAssetsLocked(convId, current.filterNot { it.id == assetId })
        }
    }

    private fun readCachedPages(item: StudyAssetItem): List<StudyAssetPage> {
        val f = File(item.pagesJsonPath)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                StudyAssetPage(
                    pageNumber = obj.optInt("page", i + 1),
                    text = obj.optString("text")
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchAssets(
        convId: String,
        query: String,
        assetId: String? = null,
        maxHits: Int = 8
    ): List<StudySearchHit> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
        if (cleanQuery.isEmpty()) return@withContext emptyList()
        val terms = cleanQuery.split(Regex("\\s+")).filter { it.length >= 2 }.distinct().ifEmpty { listOf(cleanQuery) }

        val assets = mutex.withLock { loadAssetsLocked(convId) }
            .filter { assetId.isNullOrBlank() || it.id == assetId }

        val hits = mutableListOf<StudySearchHit>()
        assets.forEach { asset ->
            if (asset.isScannedOrEmpty) return@forEach
            val pages = readCachedPages(asset)
            pages.forEach { page ->
                val hay = page.text.lowercase(Locale.ROOT)
                var score = 0
                if (hay.contains(cleanQuery)) score += 10
                terms.forEach { term ->
                    var from = 0
                    var count = 0
                    while (count < 5) {
                        val idx = hay.indexOf(term, from)
                        if (idx < 0) break
                        count++
                        from = idx + term.length
                    }
                    if (count > 0) score += 2 + count
                }
                if (score > 0) {
                    val anchorIdx = hay.indexOf(cleanQuery).takeIf { it >= 0 }
                        ?: terms.firstNotNullOfOrNull { t -> hay.indexOf(t).takeIf { it >= 0 } }
                        ?: 0
                    val start = (anchorIdx - 120).coerceAtLeast(0)
                    val end = (anchorIdx + 260).coerceAtMost(page.text.length)
                    val snippet = page.text.substring(start, end)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    hits.add(
                        StudySearchHit(
                            assetId = asset.id,
                            fileName = asset.fileName,
                            pageNumber = page.pageNumber,
                            score = score,
                            snippet = buildString {
                                if (start > 0) append("…")
                                append(snippet)
                                if (end < page.text.length) append("…")
                            }
                        )
                    )
                }
            }
        }
        hits.sortedByDescending { it.score }.take(maxHits.coerceIn(1, 20))
    }

    suspend fun readAssetPages(
        convId: String,
        assetId: String,
        startPage: Int = 1,
        endPage: Int = startPage,
        maxChars: Int = 8_000
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val assets = mutex.withLock { loadAssetsLocked(convId) }
            val asset = assets.firstOrNull { it.id == assetId }
                ?: throw IllegalArgumentException("Asset '$assetId' not found in this Study Agent chat.")
            if (asset.isScannedOrEmpty) {
                return@runCatching JSONObject()
                    .put("asset_id", asset.id)
                    .put("file_name", asset.fileName)
                    .put("is_scanned_or_empty", true)
                    .put("message", "No selectable text was found in this file. It appears to be scanned/image-only or empty.")
                    .put("pages", JSONArray())
            }

            val pages = readCachedPages(asset)
            val safeStart = startPage.coerceIn(1, pages.size.coerceAtLeast(1))
            val safeEnd = endPage.coerceIn(safeStart, pages.size.coerceAtLeast(safeStart))
            val budget = maxChars.coerceIn(1_000, 16_000)
            var used = 0
            var truncated = false
            val outArr = JSONArray()
            for (p in pages) {
                if (p.pageNumber !in safeStart..safeEnd) continue
                val remaining = budget - used
                if (remaining <= 0) {
                    truncated = true
                    break
                }
                val chunk = if (p.text.length > remaining) {
                    truncated = true
                    p.text.take(remaining) + "\n…[TRUNCATED]"
                } else p.text
                used += chunk.length
                outArr.put(
                    JSONObject()
                        .put("page_number", p.pageNumber)
                        .put("text", chunk)
                )
            }

            JSONObject()
                .put("asset_id", asset.id)
                .put("file_name", asset.fileName)
                .put("total_pages", asset.pageCount)
                .put("requested_range", "$safeStart-$safeEnd")
                .put("truncated", truncated)
                .put("pages", outArr)
        }
    }

    suspend fun addArtifact(convId: String, artifact: StudyOutputArtifact) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = loadArtifactsLocked(convId)
            saveArtifactsLocked(convId, listOf(artifact) + current)
        }
    }

    suspend fun listArtifacts(convId: String): List<StudyOutputArtifact> = withContext(Dispatchers.IO) {
        mutex.withLock { loadArtifactsLocked(convId) }
    }

    suspend fun addQuiz(convId: String, quiz: StudyQuiz) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = loadQuizzesLocked(convId)
            saveQuizzesLocked(convId, listOf(quiz) + current)
        }
    }

    suspend fun listQuizzes(convId: String): List<StudyQuiz> = withContext(Dispatchers.IO) {
        mutex.withLock { loadQuizzesLocked(convId) }
    }

    suspend fun updateQuizScore(convId: String, quizId: String, scorePercent: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = loadQuizzesLocked(convId)
            val updated = current.map {
                if (it.id == quizId) it.copy(
                    lastScorePercent = scorePercent.coerceIn(0, 100),
                    lastAttemptAt = System.currentTimeMillis()
                ) else it
            }
            saveQuizzesLocked(convId, updated)
        }
    }

    suspend fun deleteConversationWorkspace(convId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { convDir(convId).deleteRecursively() }
            _assetsByConv.value = _assetsByConv.value - convId
            _artifactsByConv.value = _artifactsByConv.value - convId
            _quizzesByConv.value = _quizzesByConv.value - convId
        }
    }

    fun buildShareIntent(filePaths: List<String>, chooserTitle: String): Intent? {
        val validFiles = filePaths.map { File(it) }.filter { it.exists() }
        if (validFiles.isEmpty()) return null
        val uris = validFiles.mapNotNull { file ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
        }
        if (uris.isEmpty()) return null
        val isPdf = validFiles.first().extension.equals("pdf", ignoreCase = true)
        val mime = if (isPdf) "application/pdf" else "image/png"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return Intent.createChooser(intent, chooserTitle)
    }

    suspend fun saveArtifactToDevice(artifact: StudyOutputArtifact): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val files = artifact.filePaths.map { File(it) }.filter { it.exists() }
            if (files.isEmpty()) throw IllegalStateException("Output file not found.")
            var saved = 0
            files.forEachIndexed { idx, src ->
                val isPdf = src.extension.equals("pdf", ignoreCase = true)
                val safeTitle = artifact.title.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_").trim().take(48)
                    .ifBlank { "study_output" }
                val fileName = if (files.size > 1) "${safeTitle}_${idx + 1}.${src.extension}" else "${safeTitle}.${src.extension}"
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, if (isPdf) "application/pdf" else "image/png")
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isPdf) Environment.DIRECTORY_DOWNLOADS + "/StudyAgent"
                        else Environment.DIRECTORY_PICTURES + "/StudyAgent"
                    )
                }
                val collection = if (isPdf) {
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val uri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry.")
                resolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { inp -> inp.copyTo(out) }
                }
                saved++
            }
            saved
        }
    }
}
