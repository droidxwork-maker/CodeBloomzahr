package com.example.ai.providers

import com.example.ai.models.ConnectionStatus
import com.example.data.db.SttServiceDao
import com.example.data.db.SttServiceEntity
import com.example.security.KeystoreSecretVault
import com.example.security.SecurityGuards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToLong

enum class SttServiceType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultEndpointPath: String,
    val requiresApiKey: Boolean,
    val defaultModels: List<String>
) {
    OPENAI_WHISPER(
        displayName = "OpenAI Whisper / Transcribe",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultEndpointPath = "audio/transcriptions",
        requiresApiKey = true,
        defaultModels = listOf("whisper-1", "gpt-4o-transcribe", "gpt-4o-mini-transcribe")
    ),
    GROQ_WHISPER(
        displayName = "Groq Whisper (Fast)",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultEndpointPath = "audio/transcriptions",
        requiresApiKey = true,
        defaultModels = listOf("whisper-large-v3-turbo", "whisper-large-v3")
    ),
    GEMINI_STT(
        displayName = "Google Gemini (Audio STT)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultEndpointPath = "models/{model}:generateContent",
        requiresApiKey = true,
        defaultModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
    ),
    CUSTOM_STT_API(
        displayName = "Custom STT API (Whisper-Compatible)",
        defaultBaseUrl = "",
        defaultEndpointPath = "audio/transcriptions",
        requiresApiKey = false,
        defaultModels = listOf("whisper-1")
    )
}

data class SttWord(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SttSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<SttWord> = emptyList()
)

data class SttTranscriptResult(
    val language: String,
    val fullText: String,
    val durationMs: Long,
    val segments: List<SttSegment>,
    val serviceId: String,
    val serviceName: String,
    val modelId: String
)

object SttProtocolHelpers {

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(key: String): String =
        (this[key]?.jsonPrimitive?.contentOrNull ?: "").trim()

    private fun JsonObject.dbl(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.lng(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull ?: dbl(key)?.roundToLong()

    fun parseModelsArrayJson(json: String): List<String> {
        val arr = runCatching { lenientJson.parseToJsonElement(json).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            el.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        }.distinct()
    }

    fun parseWhisperVerboseJson(
        rawJson: String,
        serviceId: String,
        serviceName: String,
        modelId: String,
        fallbackDurationMs: Long = 0L
    ): Result<SttTranscriptResult> {
        val obj = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return Result.failure(IllegalStateException("STT endpoint returned invalid JSON."))

        val language = obj.str("language").ifBlank { "auto" }
        val rawText = obj.str("text")
        val reportedDurationSec = obj.dbl("duration")
        val reportedDurationMs = if (reportedDurationSec != null && reportedDurationSec > 0.0) {
            (reportedDurationSec * 1000.0).roundToLong()
        } else {
            fallbackDurationMs
        }

        val allWords = mutableListOf<SttWord>()
        val wordsArr = obj["words"] as? JsonArray
        if (wordsArr != null) {
            for (el in wordsArr) {
                val wObj = el as? JsonObject ?: continue
                val wText = wObj.str("word")
                val s = ((wObj.dbl("start") ?: 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
                val e = ((wObj.dbl("end") ?: ((s + 200) / 1000.0)) * 1000.0).roundToLong().coerceAtLeast(s + 50L)
                if (wText.isNotEmpty()) {
                    allWords += SttWord(word = wText, startMs = s, endMs = e)
                }
            }
        }

        val segments = mutableListOf<SttSegment>()
        val segArr = obj["segments"] as? JsonArray
        if (segArr != null && segArr.isNotEmpty()) {
            for (el in segArr) {
                val sObj = el as? JsonObject ?: continue
                val txt = sObj.str("text")
                if (txt.isEmpty()) continue
                val startMs = ((sObj.dbl("start") ?: 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
                val rawEnd = ((sObj.dbl("end") ?: (startMs / 1000.0 + 1.5)) * 1000.0).roundToLong()
                val endMs = max(startMs + 250L, rawEnd)
                val segWords = mutableListOf<SttWord>()
                val localWordsArr = sObj["words"] as? JsonArray
                if (localWordsArr != null) {
                    for (wel in localWordsArr) {
                        val lw = wel as? JsonObject ?: continue
                        val wt = lw.str("word")
                        val ws = ((lw.dbl("start") ?: (startMs / 1000.0)) * 1000.0).roundToLong().coerceAtLeast(startMs)
                        val we = ((lw.dbl("end") ?: ((ws + 150) / 1000.0)) * 1000.0).roundToLong().coerceAtLeast(ws + 40L)
                        if (wt.isNotEmpty()) segWords += SttWord(wt, ws, we)
                    }
                } else if (allWords.isNotEmpty()) {
                    allWords.filterTo(segWords) { it.startMs >= startMs - 40L && it.endMs <= endMs + 40L }
                }
                segments += SttSegment(
                    index = segments.size,
                    startMs = startMs,
                    endMs = endMs,
                    text = txt,
                    words = segWords
                )
            }
        } else if (allWords.isNotEmpty()) {
            // Chunk words into natural subtitle lines of up to ~7 words or 2.8s
            var chunk = mutableListOf<SttWord>()
            for (w in allWords) {
                chunk.add(w)
                val span = w.endMs - chunk.first().startMs
                if (chunk.size >= 7 || span >= 2800L || w.word.endsWith(".") || w.word.endsWith("؟") || w.word.endsWith("!")) {
                    segments += SttSegment(
                        index = segments.size,
                        startMs = chunk.first().startMs,
                        endMs = max(chunk.first().startMs + 300L, chunk.last().endMs),
                        text = chunk.joinToString(" ") { it.word },
                        words = chunk.toList()
                    )
                    chunk = mutableListOf()
                }
            }
            if (chunk.isNotEmpty()) {
                segments += SttSegment(
                    index = segments.size,
                    startMs = chunk.first().startMs,
                    endMs = max(chunk.first().startMs + 300L, chunk.last().endMs),
                    text = chunk.joinToString(" ") { it.word },
                    words = chunk.toList()
                )
            }
        } else if (rawText.isNotEmpty()) {
            val dur = max(2000L, reportedDurationMs)
            segments += SttSegment(
                index = 0,
                startMs = 0L,
                endMs = dur,
                text = rawText
            )
        }

        val finalFullText = rawText.ifBlank { segments.joinToString(" ") { it.text } }
        if (finalFullText.isBlank() && segments.isEmpty()) {
            return Result.failure(IllegalStateException("STT response contained no speech transcript."))
        }
        val effectiveDuration = max(reportedDurationMs, segments.maxOfOrNull { it.endMs } ?: 0L)
        return Result.success(
            SttTranscriptResult(
                language = language,
                fullText = finalFullText,
                durationMs = effectiveDuration,
                segments = segments,
                serviceId = serviceId,
                serviceName = serviceName,
                modelId = modelId
            )
        )
    }

    fun parseGeminiSttJson(
        rawResponseJson: String,
        fallbackDurationMs: Long,
        serviceId: String,
        serviceName: String,
        modelId: String
    ): Result<SttTranscriptResult> {
        val outer = runCatching { lenientJson.parseToJsonElement(rawResponseJson).jsonObject }.getOrNull()
            ?: return Result.failure(IllegalStateException("Gemini STT returned invalid response JSON."))
        val candidates = outer["candidates"] as? JsonArray
            ?: return Result.failure(IllegalStateException("Gemini STT returned no candidates."))
        val first = candidates.firstOrNull() as? JsonObject
            ?: return Result.failure(IllegalStateException("Gemini STT returned empty candidate."))
        val parts = (first["content"] as? JsonObject)?.get("parts") as? JsonArray
            ?: return Result.failure(IllegalStateException("Gemini STT returned no content parts."))
        val rawText = buildString {
            for (el in parts) {
                val p = (el as? JsonObject)?.str("text").orEmpty()
                if (p.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(p)
                }
            }
        }.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (rawText.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini STT returned empty transcript."))
        }

        var detectedLanguage = "auto"
        val segments = mutableListOf<SttSegment>()
        val parsedEl = runCatching { lenientJson.parseToJsonElement(rawText) }.getOrNull()
        val parsedObj = parsedEl as? JsonObject
        val parsedArr = if (parsedObj != null) {
            detectedLanguage = parsedObj.str("language").ifBlank { "auto" }
            parsedObj["segments"] as? JsonArray
        } else {
            parsedEl as? JsonArray
        }

        if (parsedArr != null) {
            for (el in parsedArr) {
                val item = el as? JsonObject ?: continue
                val txt = item.str("text")
                if (txt.isEmpty()) continue
                val startMs = (item.lng("start_ms") ?: item.lng("startMs") ?: 0L).coerceAtLeast(0L)
                val endRaw = item.lng("end_ms") ?: item.lng("endMs") ?: (startMs + 2000L)
                val endMs = max(startMs + 250L, endRaw)
                val clampedEnd = if (fallbackDurationMs > 0L) endMs.coerceAtMost(fallbackDurationMs + 500L) else endMs
                val segWords = mutableListOf<SttWord>()
                val wArr = item["words"] as? JsonArray
                if (wArr != null) {
                    for (wel in wArr) {
                        val wObj = wel as? JsonObject ?: continue
                        val wt = wObj.str("word").ifBlank { wObj.str("text") }
                        if (wt.isEmpty()) continue
                        val ws = (wObj.lng("start_ms") ?: wObj.lng("startMs") ?: startMs).coerceAtLeast(startMs)
                        val we = max(ws + 40L, (wObj.lng("end_ms") ?: wObj.lng("endMs") ?: (ws + 180L)))
                        segWords += SttWord(word = wt, startMs = ws, endMs = we)
                    }
                }
                segments += SttSegment(
                    index = segments.size,
                    startMs = startMs,
                    endMs = max(startMs + 200L, clampedEnd),
                    text = txt,
                    words = segWords
                )
            }
        } else {
            // Plain text fallback if JSON structure wasn't returned
            val dur = max(2000L, fallbackDurationMs)
            segments += SttSegment(index = 0, startMs = 0L, endMs = dur, text = rawText)
        }

        val fullText = parsedObj?.str("full_text").orEmpty()
            .ifBlank { parsedObj?.str("text").orEmpty() }
            .ifBlank { segments.joinToString(" ") { it.text } }

        val effectiveDuration = max(fallbackDurationMs, segments.maxOfOrNull { it.endMs } ?: 0L)
        return Result.success(
            SttTranscriptResult(
                language = detectedLanguage,
                fullText = fullText,
                durationMs = effectiveDuration,
                segments = segments,
                serviceId = serviceId,
                serviceName = serviceName,
                modelId = modelId
            )
        )
    }

    fun formatSrtTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val mins = (safe % 3_600_000L) / 60_000L
        val secs = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, millis)
    }

    fun toSrt(segments: List<SttSegment>): String = buildString {
        segments.forEachIndexed { idx, seg ->
            append(idx + 1).append('\n')
            append(formatSrtTimestamp(seg.startMs))
                .append(" --> ")
                .append(formatSrtTimestamp(seg.endMs))
                .append('\n')
            append(seg.text.trim()).append("\n\n")
        }
    }.trim()
}

open class SttRepository(
    private val sttServiceDao: SttServiceDao,
    private val vault: KeystoreSecretVault,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
) {
    val sttServicesFlow: Flow<List<SttServiceEntity>> = sttServiceDao.observeSttServices()

    val hasConfiguredSttFlow: Flow<Boolean> = sttServicesFlow.map { services ->
        services.any { hasValidCredentials(it) }
    }

    suspend fun hasConfiguredSttService(): Boolean = withContext(Dispatchers.IO) {
        sttServiceDao.getAllSnapshot().any { hasValidCredentials(it) }
    }

    fun hasValidCredentials(service: SttServiceEntity?): Boolean {
        if (service == null) return false
        val type = runCatching { SttServiceType.valueOf(service.serviceType) }.getOrNull() ?: return false
        if (service.baseUrl.isBlank()) return false
        if (!type.requiresApiKey) return true
        return !vault.decrypt(service.encryptedApiKey).isNullOrBlank()
    }

    suspend fun getActiveSttService(): SttServiceEntity? = withContext(Dispatchers.IO) {
        val all = sttServiceDao.getAllSnapshot()
        val usable = all.filter { hasValidCredentials(it) }
        usable.firstOrNull { it.isDefault } ?: usable.firstOrNull()
    }

    suspend fun saveSttService(
        id: String?,
        serviceType: SttServiceType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        customEndpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ): SttServiceEntity {
        val existing = id?.let { sttServiceDao.getById(it) }
        val existingAll = sttServiceDao.getAllSnapshot()
        val finalId = existing?.id ?: "sttsvc_${UUID.randomUUID().toString().take(8)}"
        val typeChanged = existing != null && existing.serviceType != serviceType.name

        val encryptedKey: String
        val maskedKey: String
        if (!rawApiKey.isNullOrBlank()) {
            encryptedKey = vault.encrypt(rawApiKey.trim())
            maskedKey = vault.maskKey(rawApiKey.trim())
        } else if (existing != null && !typeChanged) {
            encryptedKey = existing.encryptedApiKey
            maskedKey = existing.maskedApiKey.ifBlank {
                if (serviceType.requiresApiKey) "API Key Required" else "No Key (Optional)"
            }
        } else {
            encryptedKey = ""
            maskedKey = if (serviceType.requiresApiKey) "API Key Required" else "No Key (Optional)"
        }

        val normalizedBaseUrl = baseUrl.trim().ifBlank { serviceType.defaultBaseUrl }
        val status = when {
            encryptedKey.isNotBlank() -> ConnectionStatus.CONFIGURED.name
            !serviceType.requiresApiKey && normalizedBaseUrl.isNotBlank() -> ConnectionStatus.CONFIGURED.name
            else -> ConnectionStatus.NOT_CONFIGURED.name
        }

        val normalizedModel = defaultModelId.trim().ifBlank { serviceType.defaultModels.first() }
        val normalizedEndpoint = customEndpointPath.trim().ifBlank { serviceType.defaultEndpointPath }

        val existingModels = if (existing != null && !typeChanged) {
            SttProtocolHelpers.parseModelsArrayJson(existing.availableModelsJson)
        } else {
            emptyList()
        }
        val modelsList = if (serviceType == SttServiceType.CUSTOM_STT_API) {
            (listOf(normalizedModel) + existingModels).distinct()
        } else {
            (listOf(normalizedModel) + existingModels + serviceType.defaultModels).distinct()
        }

        val shouldBeDefault = setAsDefault || existing?.isDefault == true || existingAll.isEmpty()
        val entity = SttServiceEntity(
            id = finalId,
            serviceType = serviceType.name,
            displayName = displayName.trim().ifBlank { serviceType.displayName },
            encryptedApiKey = encryptedKey,
            maskedApiKey = maskedKey,
            baseUrl = normalizedBaseUrl,
            customEndpointPath = normalizedEndpoint,
            defaultModelId = normalizedModel,
            isDefault = shouldBeDefault,
            connectionStatus = status,
            lastVerifiedAt = if (typeChanged) null else existing?.lastVerifiedAt,
            availableModelsJson = JSONArray(modelsList).toString(),
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        sttServiceDao.upsert(entity)
        if (shouldBeDefault) {
            sttServiceDao.setDefaultSttService(finalId)
        }
        return entity
    }

    suspend fun setDefault(serviceId: String) {
        val target = sttServiceDao.getById(serviceId) ?: return
        sttServiceDao.setDefaultSttService(target.id)
    }

    suspend fun deleteSttService(serviceId: String) {
        sttServiceDao.deleteById(serviceId)
        val remaining = sttServiceDao.getAllSnapshot()
        if (remaining.isNotEmpty() && remaining.none { it.isDefault }) {
            sttServiceDao.setDefaultSttService(remaining.first().id)
        }
    }

    suspend fun testSttService(serviceId: String): ConnectionTestResult = withContext(Dispatchers.IO) {
        val svc = sttServiceDao.getById(serviceId)
            ?: return@withContext ConnectionTestResult(ConnectionStatus.CONFIGURATION_ERROR, "STT service not found")
        val type = runCatching { SttServiceType.valueOf(svc.serviceType) }
            .getOrDefault(SttServiceType.CUSTOM_STT_API)
        val rawKey = vault.decrypt(svc.encryptedApiKey)?.trim().orEmpty()
        if (type.requiresApiKey && rawKey.isEmpty()) {
            return@withContext ConnectionTestResult(
                status = ConnectionStatus.NOT_CONFIGURED,
                message = "Missing API key"
            )
        }
        val allowHttp = type == SttServiceType.CUSTOM_STT_API
        val baseValidation = SecurityGuards.validateWebUrl(svc.baseUrl, allowHttpForCustomApi = allowHttp)
        if (baseValidation is SecurityGuards.UrlValidationResult.Invalid) {
            return@withContext ConnectionTestResult(ConnectionStatus.CONFIGURATION_ERROR, baseValidation.reason)
        }

        val models = fetchModelsForService(svc, type, rawKey)
        val result = if (models.isNotEmpty()) {
            ConnectionTestResult(
                status = ConnectionStatus.CONNECTION_OK,
                message = "Connected (${models.size} model(s) loaded)",
                discoveredModels = models
            )
        } else {
            probeAuthEndpoint(svc, type, rawKey)
        }

        val nextModelsJson = if (result.discoveredModels.isNotEmpty()) {
            JSONArray((listOf(svc.defaultModelId) + result.discoveredModels).distinct()).toString()
        } else {
            svc.availableModelsJson
        }
        sttServiceDao.upsert(
            svc.copy(
                connectionStatus = result.status.name,
                lastVerifiedAt = if (result.status == ConnectionStatus.CONNECTION_OK) System.currentTimeMillis() else svc.lastVerifiedAt,
                availableModelsJson = nextModelsJson
            )
        )
        result
    }

    suspend fun refreshModels(serviceId: String): List<String> = withContext(Dispatchers.IO) {
        val svc = sttServiceDao.getById(serviceId) ?: return@withContext emptyList()
        val type = runCatching { SttServiceType.valueOf(svc.serviceType) }
            .getOrDefault(SttServiceType.CUSTOM_STT_API)
        val rawKey = vault.decrypt(svc.encryptedApiKey)?.trim().orEmpty()
        val fetched = fetchModelsForService(svc, type, rawKey)
        if (fetched.isNotEmpty()) {
            val merged = (listOf(svc.defaultModelId) + fetched).distinct()
            sttServiceDao.upsert(svc.copy(availableModelsJson = JSONArray(merged).toString()))
            return@withContext merged
        }
        SttProtocolHelpers.parseModelsArrayJson(svc.availableModelsJson).ifEmpty { type.defaultModels }
    }

    suspend fun transcribeAudioFile(
        audioFile: File,
        languageHint: String? = null,
        promptHint: String? = null,
        serviceId: String? = null,
        modelId: String? = null,
        fallbackDurationMs: Long = 0L
    ): Result<SttTranscriptResult> = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Audio file is missing or empty."))
        }
        val all = sttServiceDao.getAllSnapshot()
        val target = if (!serviceId.isNullOrBlank()) {
            all.firstOrNull { it.id == serviceId || it.displayName.equals(serviceId, ignoreCase = true) }
        } else {
            all.filter { hasValidCredentials(it) }.let { usable ->
                usable.firstOrNull { it.isDefault } ?: usable.firstOrNull()
            }
        } ?: return@withContext Result.failure(
            IllegalStateException("No Speech-to-Text (STT) provider is configured. Add one in Settings -> AI Providers -> Speech-to-Text.")
        )

        val type = runCatching { SttServiceType.valueOf(target.serviceType) }
            .getOrDefault(SttServiceType.CUSTOM_STT_API)
        val rawKey = vault.decrypt(target.encryptedApiKey)?.trim().orEmpty()
        if (type.requiresApiKey && rawKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("STT service '${target.displayName}' is missing an API key.")
            )
        }
        val resolvedModel = modelId?.trim()?.takeIf { it.isNotBlank() } ?: target.defaultModelId

        when (type) {
            SttServiceType.GEMINI_STT -> transcribeWithGemini(
                svc = target,
                rawKey = rawKey,
                audioFile = audioFile,
                modelId = resolvedModel,
                languageHint = languageHint,
                promptHint = promptHint,
                fallbackDurationMs = fallbackDurationMs
            )
            SttServiceType.OPENAI_WHISPER,
            SttServiceType.GROQ_WHISPER,
            SttServiceType.CUSTOM_STT_API -> transcribeWithWhisperApi(
                svc = target,
                type = type,
                rawKey = rawKey,
                audioFile = audioFile,
                modelId = resolvedModel,
                languageHint = languageHint,
                promptHint = promptHint,
                fallbackDurationMs = fallbackDurationMs
            )
        }
    }

    private suspend fun transcribeWithWhisperApi(
        svc: SttServiceEntity,
        type: SttServiceType,
        rawKey: String,
        audioFile: File,
        modelId: String,
        languageHint: String?,
        promptHint: String?,
        fallbackDurationMs: Long
    ): Result<SttTranscriptResult> {
        val base = svc.baseUrl.ifBlank { type.defaultBaseUrl }.trimEnd('/')
        val path = svc.customEndpointPath.trimStart('/').ifBlank { "audio/transcriptions" }
        val url = when {
            path.isBlank() -> base
            base.endsWith(path) -> base
            else -> "$base/$path"
        }
        val allowHttp = type == SttServiceType.CUSTOM_STT_API
        val check = SecurityGuards.validateWebUrl(url, allowHttpForCustomApi = allowHttp)
        if (check is SecurityGuards.UrlValidationResult.Invalid) {
            return Result.failure(SecurityException(check.reason))
        }

        val mime = when (audioFile.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            else -> "audio/wav"
        }

        fun buildMultipartRequest(useVerboseJson: Boolean, includeGranularities: Boolean): Request {
            val builder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(mime.toMediaType()))
                .addFormDataPart("model", modelId)
                .addFormDataPart("response_format", if (useVerboseJson) "verbose_json" else "json")
            if (includeGranularities && useVerboseJson) {
                builder.addFormDataPart("timestamp_granularities[]", "segment")
                if (type == SttServiceType.OPENAI_WHISPER || type == SttServiceType.GROQ_WHISPER) {
                    builder.addFormDataPart("timestamp_granularities[]", "word")
                }
            }
            languageHint?.trim()?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }?.let {
                builder.addFormDataPart("language", it)
            }
            promptHint?.trim()?.takeIf { it.isNotBlank() }?.let {
                builder.addFormDataPart("prompt", it.take(400))
            }
            return Request.Builder()
                .url(url)
                .apply {
                    if (rawKey.isNotEmpty()) header("Authorization", "Bearer $rawKey")
                }
                .post(builder.build())
                .build()
        }

        return try {
            val primaryReq = buildMultipartRequest(
                useVerboseJson = !modelId.contains("gpt-4o", ignoreCase = true),
                includeGranularities = type != SttServiceType.CUSTOM_STT_API && !modelId.contains("gpt-4o", ignoreCase = true)
            )
            var rawJson = ""
            var responseCode = 0
            httpClient.executeCancellable(primaryReq) { resp ->
                responseCode = resp.code
                rawJson = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
            }
            // Retry with simple json if model rejects verbose_json/granularities (e.g., gpt-4o-transcribe or custom backend)
            if (responseCode in 400..499 && responseCode != 401 && responseCode != 403) {
                val fallbackReq = buildMultipartRequest(useVerboseJson = false, includeGranularities = false)
                httpClient.executeCancellable(fallbackReq) { resp ->
                    responseCode = resp.code
                    rawJson = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                }
            }
            if (responseCode !in 200..299) {
                return Result.failure(
                    IllegalStateException("STT HTTP $responseCode: ${SecurityGuards.redactSecrets(rawJson.take(260))}")
                )
            }
            SttProtocolHelpers.parseWhisperVerboseJson(
                rawJson = rawJson,
                serviceId = svc.id,
                serviceName = svc.displayName,
                modelId = modelId,
                fallbackDurationMs = fallbackDurationMs
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Result.failure(
                IllegalStateException(SecurityGuards.redactSecrets(e.localizedMessage ?: "STT request failed"))
            )
        }
    }

    private suspend fun transcribeWithGemini(
        svc: SttServiceEntity,
        rawKey: String,
        audioFile: File,
        modelId: String,
        languageHint: String?,
        promptHint: String?,
        fallbackDurationMs: Long
    ): Result<SttTranscriptResult> {
        // Limit inline base64 payload safely (~18 MB raw audio -> ~24 MB JSON)
        if (audioFile.length() > 18L * 1024L * 1024L) {
            return Result.failure(
                IllegalArgumentException("Audio exceeds 18MB inline Gemini STT limit. Trim the video or use Groq/OpenAI Whisper.")
            )
        }
        val base = svc.baseUrl.ifBlank { SttServiceType.GEMINI_STT.defaultBaseUrl }.trimEnd('/')
        val url = "$base/models/$modelId:generateContent"
        val check = SecurityGuards.validateWebUrl(url)
        if (check is SecurityGuards.UrlValidationResult.Invalid) {
            return Result.failure(SecurityException(check.reason))
        }

        val mime = when (audioFile.extension.lowercase()) {
            "mp3" -> "audio/mp3"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            else -> "audio/wav"
        }
        val audioB64 = Base64.getEncoder().encodeToString(audioFile.readBytes())
        val langNote = languageHint?.trim()?.takeIf { it.isNotBlank() }?.let { " Expected language: $it." }.orEmpty()
        val hintNote = promptHint?.trim()?.takeIf { it.isNotBlank() }?.let { " Context/vocabulary hint: ${it.take(200)}." }.orEmpty()

        val instruction = """
            Transcribe all spoken speech in this audio accurately in the original spoken language (for Persian/Arabic/etc., output proper native script).
            Return ONLY strict JSON matching this exact schema:
            {"language":"iso_code","full_text":"...","segments":[{"start_ms":0,"end_ms":1800,"text":"short punchy phrase","words":[{"word":"short","start_ms":0,"end_ms":450}]}]}
            Keep each segment crisp and short (2 to 5 words) with accurate millisecond timestamps aligned tightly to when the speaker starts and stops each phrase.$langNote$hintNote
        """.trimIndent()

        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray()
                                .put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject()
                                            .put("mimeType", mime)
                                            .put("data", audioB64)
                                    )
                                )
                                .put(JSONObject().put("text", instruction))
                        )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.1)
            )

        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", rawKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            var code = 0
            var rawJson = ""
            httpClient.executeCancellable(req) { resp ->
                code = resp.code
                rawJson = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
            }
            if (code !in 200..299) {
                return Result.failure(
                    IllegalStateException("Gemini STT HTTP $code: ${SecurityGuards.redactSecrets(rawJson.take(260))}")
                )
            }
            SttProtocolHelpers.parseGeminiSttJson(
                rawResponseJson = rawJson,
                fallbackDurationMs = fallbackDurationMs,
                serviceId = svc.id,
                serviceName = svc.displayName,
                modelId = modelId
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Result.failure(
                IllegalStateException(SecurityGuards.redactSecrets(e.localizedMessage ?: "Gemini STT request failed"))
            )
        }
    }

    private suspend fun probeAuthEndpoint(
        svc: SttServiceEntity,
        type: SttServiceType,
        rawKey: String
    ): ConnectionTestResult {
        val base = svc.baseUrl.trimEnd('/')
        val allowHttp = type == SttServiceType.CUSTOM_STT_API
        val probeUrl = when (type) {
            SttServiceType.GEMINI_STT -> "$base/models?pageSize=20"
            else -> "$base/models"
        }
        if (SecurityGuards.validateWebUrl(probeUrl, allowHttpForCustomApi = allowHttp) is SecurityGuards.UrlValidationResult.Invalid) {
            return ConnectionTestResult(ConnectionStatus.CONFIGURATION_ERROR, "Invalid endpoint URL")
        }
        val req = Request.Builder()
            .url(probeUrl)
            .get()
            .apply {
                if (rawKey.isNotEmpty()) {
                    if (type == SttServiceType.GEMINI_STT) header("x-goog-api-key", rawKey)
                    else header("Authorization", "Bearer $rawKey")
                }
            }
            .build()
        return try {
            httpClient.executeCancellable(req) { r ->
                when {
                    r.isSuccessful -> ConnectionTestResult(ConnectionStatus.CONNECTION_OK, "Endpoint reachable and authenticated")
                    r.code == 400 || r.code == 401 || r.code == 403 ->
                        ConnectionTestResult(ConnectionStatus.AUTHENTICATION_FAILED, "Authentication failed (HTTP ${r.code})")
                    r.code == 429 ->
                        ConnectionTestResult(ConnectionStatus.RATE_LIMITED, "Rate limited (HTTP 429)")
                    type == SttServiceType.CUSTOM_STT_API && (r.code == 404 || r.code == 405) ->
                        ConnectionTestResult(ConnectionStatus.CONFIGURED, "Custom endpoint reachable (/models not exposed)")
                    else ->
                        ConnectionTestResult(ConnectionStatus.PROVIDER_UNAVAILABLE, "HTTP ${r.code}")
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ConnectionTestResult(
                status = ConnectionStatus.PROVIDER_UNAVAILABLE,
                message = SecurityGuards.redactSecrets(e.localizedMessage ?: "Connection failed")
            )
        }
    }

    private suspend fun fetchModelsForService(
        svc: SttServiceEntity,
        type: SttServiceType,
        rawKey: String
    ): List<String> {
        val allowHttp = type == SttServiceType.CUSTOM_STT_API
        val base = svc.baseUrl.trimEnd('/')
        val url = when (type) {
            SttServiceType.GEMINI_STT -> "$base/models?pageSize=100"
            else -> "$base/models"
        }
        if (SecurityGuards.validateWebUrl(url, allowHttpForCustomApi = allowHttp) is SecurityGuards.UrlValidationResult.Invalid) {
            return emptyList()
        }
        if (type.requiresApiKey && rawKey.isEmpty()) return emptyList()

        val req = Request.Builder()
            .url(url)
            .get()
            .apply {
                if (rawKey.isNotEmpty()) {
                    if (type == SttServiceType.GEMINI_STT) header("x-goog-api-key", rawKey)
                    else header("Authorization", "Bearer $rawKey")
                }
            }
            .build()

        return runCatching {
            httpClient.executeCancellable(req) { resp ->
                if (!resp.isSuccessful) return@executeCancellable emptyList()
                val raw = resp.body?.string().orEmpty()
                when (type) {
                    SttServiceType.GEMINI_STT -> {
                        val arr = JSONObject(raw).optJSONArray("models") ?: return@executeCancellable emptyList()
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val name = arr.optJSONObject(i)?.optString("name", "")?.removePrefix("models/")?.trim().orEmpty()
                            if (name.contains("gemini-2", ignoreCase = true) || name.contains("gemini-1.5", ignoreCase = true)) {
                                if (!name.contains("image", ignoreCase = true) && !name.contains("embedding", ignoreCase = true)) {
                                    list.add(name)
                                }
                            }
                        }
                        (list + type.defaultModels).distinct().take(25)
                    }
                    SttServiceType.OPENAI_WHISPER,
                    SttServiceType.GROQ_WHISPER -> {
                        val arr = JSONObject(raw).optJSONArray("data") ?: return@executeCancellable emptyList()
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val id = arr.optJSONObject(i)?.optString("id", "").orEmpty().trim()
                            if (id.contains("whisper", ignoreCase = true) || id.contains("transcribe", ignoreCase = true)) {
                                list.add(id)
                            }
                        }
                        (list + type.defaultModels).distinct().take(25)
                    }
                    SttServiceType.CUSTOM_STT_API -> {
                        val root = JSONObject(raw)
                        val arr = root.optJSONArray("data") ?: root.optJSONArray("models")
                        val list = mutableListOf<String>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val item = arr.opt(i)
                                when (item) {
                                    is String -> if (item.isNotBlank()) list.add(item)
                                    is JSONObject -> {
                                        val id = item.optString("id").ifBlank { item.optString("name") }.trim()
                                        if (id.isNotBlank()) list.add(id)
                                    }
                                }
                            }
                        }
                        list.distinct().take(25)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
