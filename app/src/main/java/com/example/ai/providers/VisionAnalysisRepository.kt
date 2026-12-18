package com.example.ai.providers

import com.example.ai.models.ConnectionStatus
import com.example.data.db.VisionServiceDao
import com.example.data.db.VisionServiceEntity
import com.example.security.KeystoreSecretVault
import com.example.security.SecurityGuards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class VisionServiceType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultEndpointPath: String,
    val requiresApiKey: Boolean,
    val defaultModels: List<String>
) {
    GEMINI_VISION(
        displayName = "Google Gemini Vision",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultEndpointPath = "models/{model}:generateContent",
        requiresApiKey = true,
        defaultModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
    ),
    OPENAI_VISION(
        displayName = "OpenAI Vision (GPT-4o)",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultEndpointPath = "chat/completions",
        requiresApiKey = true,
        defaultModels = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini")
    ),
    OPENROUTER_VISION(
        displayName = "OpenRouter Vision",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultEndpointPath = "chat/completions",
        requiresApiKey = true,
        defaultModels = listOf("google/gemini-2.5-flash", "openai/gpt-4o-mini", "anthropic/claude-3.5-sonnet")
    ),
    CUSTOM_VISION_API(
        displayName = "Custom Vision API (OpenAI-Compatible)",
        defaultBaseUrl = "",
        defaultEndpointPath = "chat/completions",
        requiresApiKey = false,
        defaultModels = listOf("gpt-4o-mini")
    )
}

data class VisionTestResult(
    val status: ConnectionStatus,
    val message: String
)

data class VisionAnalysisResult(
    val rawText: String,
    val serviceId: String,
    val serviceName: String,
    val modelId: String,
    val structuredJson: JSONObject? = null
)

object VisionProtocolHelpers {

    fun buildGeminiVisionRequestJson(
        prompt: String,
        imageBase64: String,
        mimeType: String = "image/jpeg"
    ): String {
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", mimeType)
                        .put("data", imageBase64)
                )
            )
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.2)
                    .put("responseMimeType", "application/json")
            )
            .toString()
    }

    fun buildOpenAiVisionRequestJson(
        modelId: String,
        prompt: String,
        imageBase64: String,
        mimeType: String = "image/jpeg"
    ): String {
        val contentArr = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject()
                            .put("url", "data:$mimeType;base64,$imageBase64")
                            .put("detail", "high")
                    )
            )
        val messages = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("content", contentArr)
        )
        return JSONObject()
            .put("model", modelId)
            .put("temperature", 0.2)
            .put("max_tokens", 1200)
            .put("messages", messages)
            .toString()
    }

    fun extractGeminiResponseText(rawJson: String): String {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return rawJson.trim()
        val candidates = root.optJSONArray("candidates") ?: return rawJson.trim()
        val first = candidates.optJSONObject(0) ?: return rawJson.trim()
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return rawJson.trim()
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val txt = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (txt.isNotBlank()) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(txt)
            }
        }
        return sb.toString().trim()
    }

    fun extractOpenAiResponseText(rawJson: String): String {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return rawJson.trim()
        val choices = root.optJSONArray("choices") ?: return rawJson.trim()
        val first = choices.optJSONObject(0) ?: return rawJson.trim()
        val msg = first.optJSONObject("message") ?: return rawJson.trim()
        val content = msg.opt("content")
        return when (content) {
            is String -> content.trim()
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val obj = content.optJSONObject(i) ?: continue
                    val t = obj.optString("text", "")
                    if (t.isNotBlank()) append(t)
                }
            }.trim()
            else -> rawJson.trim()
        }
    }

    /**
     * Strips optional ```json ... ``` markdown fences and parses the JSON object if valid.
     */
    fun extractJsonObject(rawText: String): JSONObject? {
        val trimmed = rawText.trim()
        runCatching { return JSONObject(trimmed) }
        val fenceStart = trimmed.indexOf('{')
        val fenceEnd = trimmed.lastIndexOf('}')
        if (fenceStart >= 0 && fenceEnd > fenceStart) {
            runCatching { return JSONObject(trimmed.substring(fenceStart, fenceEnd + 1)) }
        }
        return null
    }

    fun resolveEndpointUrl(
        type: VisionServiceType,
        baseUrl: String,
        endpointPath: String,
        modelId: String
    ): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = endpointPath.trim().trimStart('/').ifBlank { type.defaultEndpointPath }
        val resolvedPath = cleanPath.replace("{model}", modelId.trim())
        return if (cleanBase.isEmpty()) resolvedPath else "$cleanBase/$resolvedPath"
    }
}

class VisionAnalysisRepository(
    private val visionServiceDao: VisionServiceDao,
    private val secretVault: KeystoreSecretVault
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    val visionServicesFlow: Flow<List<VisionServiceEntity>> = visionServiceDao.observeVisionServices()

    val hasConfiguredVisionFlow: Flow<Boolean> = visionServicesFlow.map { list ->
        list.any { isServiceUsable(it) }
    }

    private fun isServiceUsable(entity: VisionServiceEntity): Boolean {
        val type = runCatching { VisionServiceType.valueOf(entity.serviceType) }.getOrNull() ?: return false
        val hasUrl = entity.baseUrl.isNotBlank()
        val hasKey = !type.requiresApiKey || entity.encryptedApiKey.isNotBlank()
        return hasUrl && hasKey && entity.defaultModelId.isNotBlank()
    }

    suspend fun hasConfiguredVisionService(): Boolean =
        visionServiceDao.getAllSnapshot().any { isServiceUsable(it) }

    suspend fun saveVisionService(
        id: String?,
        type: VisionServiceType,
        displayName: String,
        rawApiKey: String?,
        baseUrl: String,
        endpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean
    ): Result<VisionServiceEntity> = withContext(Dispatchers.IO) {
        val existing = id?.let { visionServiceDao.getById(it) }
        val cleanBase = baseUrl.trim().ifBlank { type.defaultBaseUrl }
        if (cleanBase.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Base URL is required."))
        }
        val urlCheck = SecurityGuards.validateWebUrl(
            cleanBase,
            allowHttpForCustomApi = (type == VisionServiceType.CUSTOM_VISION_API)
        )
        if (urlCheck is SecurityGuards.UrlValidationResult.Invalid) {
            return@withContext Result.failure(IllegalArgumentException(urlCheck.reason))
        }
        val cleanPath = endpointPath.trim().ifBlank { type.defaultEndpointPath }
        val cleanModel = defaultModelId.trim().ifBlank { type.defaultModels.firstOrNull().orEmpty() }
        if (cleanModel.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Model ID is required."))
        }

        val encKey: String
        val maskKey: String
        if (!rawApiKey.isNullOrBlank()) {
            val trimmed = rawApiKey.trim()
            encKey = secretVault.encrypt(trimmed)
            maskKey = secretVault.maskKey(trimmed)
        } else {
            encKey = existing?.encryptedApiKey.orEmpty()
            maskKey = existing?.maskedApiKey.orEmpty()
        }

        if (type.requiresApiKey && encKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key is required for ${type.displayName}."))
        }

        val entity = VisionServiceEntity(
            id = existing?.id ?: "vis_${UUID.randomUUID().toString().take(8)}",
            serviceType = type.name,
            displayName = displayName.trim().ifBlank { type.displayName },
            encryptedApiKey = encKey,
            maskedApiKey = maskKey,
            baseUrl = cleanBase,
            customEndpointPath = cleanPath,
            defaultModelId = cleanModel,
            isDefault = setAsDefault || existing?.isDefault == true,
            connectionStatus = if (rawApiKey.isNullOrBlank() && existing != null) {
                existing.connectionStatus
            } else {
                ConnectionStatus.NOT_CONFIGURED.name
            },
            lastVerifiedAt = existing?.lastVerifiedAt,
            availableModelsJson = JSONArray(type.defaultModels).toString(),
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        visionServiceDao.upsert(entity)
        if (setAsDefault) {
            visionServiceDao.setDefaultVisionService(entity.id)
        }
        Result.success(entity)
    }

    suspend fun setDefaultVisionService(serviceId: String) = withContext(Dispatchers.IO) {
        visionServiceDao.setDefaultVisionService(serviceId)
    }

    suspend fun deleteVisionService(serviceId: String) = withContext(Dispatchers.IO) {
        visionServiceDao.deleteById(serviceId)
    }

    suspend fun resolveActiveService(
        preferredServiceId: String = "",
        preferredModelId: String = ""
    ): Pair<VisionServiceEntity, String>? = withContext(Dispatchers.IO) {
        val all = visionServiceDao.getAllSnapshot()
        val chosen = if (preferredServiceId.isNotBlank()) {
            all.firstOrNull { it.id == preferredServiceId && isServiceUsable(it) }
        } else {
            null
        } ?: all.firstOrNull { it.isDefault && isServiceUsable(it) }
            ?: all.firstOrNull { isServiceUsable(it) }
            ?: return@withContext null
        val model = preferredModelId.trim().ifBlank { chosen.defaultModelId }
        chosen to model
    }

    suspend fun testVisionService(serviceId: String): VisionTestResult = withContext(Dispatchers.IO) {
        val svc = visionServiceDao.getById(serviceId)
            ?: return@withContext VisionTestResult(ConnectionStatus.CONFIGURATION_ERROR, "Vision service not found.")
        val tinyPngBase64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val res = sendVisionRequest(
            svc = svc,
            modelId = svc.defaultModelId,
            prompt = "Reply with JSON: {\"ok\": true}",
            imageBase64 = tinyPngBase64,
            mimeType = "image/png"
        )
        if (res.isSuccess) {
            visionServiceDao.upsert(
                svc.copy(
                    connectionStatus = ConnectionStatus.CONNECTION_OK.name,
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )
            VisionTestResult(ConnectionStatus.CONNECTION_OK, "Vision API reachable (${svc.defaultModelId}).")
        } else {
            val msg = res.exceptionOrNull()?.message ?: "Vision connection failed."
            visionServiceDao.upsert(svc.copy(connectionStatus = ConnectionStatus.PROVIDER_UNAVAILABLE.name))
            VisionTestResult(ConnectionStatus.PROVIDER_UNAVAILABLE, msg)
        }
    }

    suspend fun analyzeFrameGridImage(
        imageFile: File,
        prompt: String,
        preferredServiceId: String = "",
        preferredModelId: String = ""
    ): Result<VisionAnalysisResult> = withContext(Dispatchers.IO) {
        if (!imageFile.exists() || imageFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Frame grid image file is missing."))
        }
        val (svc, modelId) = resolveActiveService(preferredServiceId, preferredModelId)
            ?: return@withContext Result.failure(
                IllegalStateException("No Vision Analysis service configured. Add one in Settings -> Vision Analysis Services.")
            )
        val mime = if (imageFile.name.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
        val base64 = Base64.getEncoder().encodeToString(imageFile.readBytes())
        sendVisionRequest(svc, modelId, prompt, base64, mime).map { text ->
            VisionAnalysisResult(
                rawText = text,
                serviceId = svc.id,
                serviceName = svc.displayName,
                modelId = modelId,
                structuredJson = VisionProtocolHelpers.extractJsonObject(text)
            )
        }
    }

    private fun sendVisionRequest(
        svc: VisionServiceEntity,
        modelId: String,
        prompt: String,
        imageBase64: String,
        mimeType: String
    ): Result<String> {
        val type = runCatching { VisionServiceType.valueOf(svc.serviceType) }.getOrNull()
            ?: return Result.failure(IllegalStateException("Unsupported vision service type: ${svc.serviceType}"))
        val apiKey = if (svc.encryptedApiKey.isNotBlank()) {
            secretVault.decrypt(svc.encryptedApiKey).orEmpty()
        } else ""
        if (type.requiresApiKey && apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Vision API key is missing or could not be decrypted."))
        }
        val fullUrl = VisionProtocolHelpers.resolveEndpointUrl(type, svc.baseUrl, svc.customEndpointPath, modelId)
        val urlCheck = SecurityGuards.validateWebUrl(
            fullUrl,
            allowHttpForCustomApi = (type == VisionServiceType.CUSTOM_VISION_API)
        )
        if (urlCheck is SecurityGuards.UrlValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(urlCheck.reason))
        }

        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val reqBuilder = Request.Builder().url(fullUrl)
        val bodyStr = when (type) {
            VisionServiceType.GEMINI_VISION -> {
                reqBuilder.addHeader("x-goog-api-key", apiKey)
                VisionProtocolHelpers.buildGeminiVisionRequestJson(prompt, imageBase64, mimeType)
            }
            VisionServiceType.OPENAI_VISION,
            VisionServiceType.OPENROUTER_VISION,
            VisionServiceType.CUSTOM_VISION_API -> {
                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                }
                VisionProtocolHelpers.buildOpenAiVisionRequestJson(modelId, prompt, imageBase64, mimeType)
            }
        }

        val request = reqBuilder.post(bodyStr.toRequestBody(jsonMedia)).build()
        return runCatching {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val snippet = SecurityGuards.redactSecrets(raw.take(320).replace(Regex("[\r\n]+"), " "))
                    throw IllegalStateException("Vision API HTTP ${resp.code}: $snippet")
                }
                when (type) {
                    VisionServiceType.GEMINI_VISION -> VisionProtocolHelpers.extractGeminiResponseText(raw)
                    else -> VisionProtocolHelpers.extractOpenAiResponseText(raw)
                }
            }
        }
    }
}
