package com.example.videoagent

import com.example.security.SecurityGuards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min

data class DownloadedWebImage(
    val bytes: ByteArray,
    val finalUrl: String,
    val mimeType: String,
    val extension: String
)

data class WebImageSearchResult(
    val title: String,
    val imageUrl: String,
    val thumbUrl: String,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val sourcePage: String,
    val license: String,
    val attribution: String
) {
    val orientation: String
        get() = when {
            width <= 0 || height <= 0 -> "UNKNOWN"
            height > width * 1.12f -> "PORTRAIT"
            width > height * 1.12f -> "LANDSCAPE"
            else -> "SQUARE"
        }

    fun toJson(): JSONObject = JSONObject()
        .put("title", title)
        .put("image_url", imageUrl)
        .put("thumb_url", thumbUrl)
        .put("width", width)
        .put("height", height)
        .put("orientation", orientation)
        .put("mime_type", mimeType)
        .put("source_page", sourcePage)
        .put("license", license)
        .put("attribution", attribution)
}

/**
 * SSRF-safe public HTTPS media search, direct image downloader, and official brand/logo fetcher
 * for Video Agent. Zero third-party API keys required.
 */
object VideoWebMediaClient {

    const val DEFAULT_MAX_IMAGE_BYTES = 12L * 1024L * 1024L
    private const val USER_AGENT = "MyPersonalAgent-VideoStudio/1.0 (Android; editorial media fetcher)"

    private val BRAND_DOMAIN_MAP = mapOf(
        "gpt" to "openai.com",
        "chatgpt" to "openai.com",
        "openai" to "openai.com",
        "sora" to "sora.com",
        "claude" to "claude.ai",
        "anthropic" to "anthropic.com",
        "gemini" to "gemini.google.com",
        "google" to "google.com",
        "youtube" to "youtube.com",
        "gmail" to "mail.google.com",
        "android" to "android.com",
        "github" to "github.com",
        "gitlab" to "gitlab.com",
        "meta" to "meta.com",
        "facebook" to "facebook.com",
        "instagram" to "instagram.com",
        "threads" to "threads.net",
        "whatsapp" to "whatsapp.com",
        "tiktok" to "tiktok.com",
        "x" to "x.com",
        "twitter" to "x.com",
        "telegram" to "telegram.org",
        "discord" to "discord.com",
        "reddit" to "reddit.com",
        "linkedin" to "linkedin.com",
        "snapchat" to "snapchat.com",
        "pinterest" to "pinterest.com",
        "twitch" to "twitch.tv",
        "apple" to "apple.com",
        "iphone" to "apple.com",
        "macos" to "apple.com",
        "microsoft" to "microsoft.com",
        "windows" to "microsoft.com",
        "copilot" to "copilot.microsoft.com",
        "vscode" to "code.visualstudio.com",
        "nvidia" to "nvidia.com",
        "amd" to "amd.com",
        "intel" to "intel.com",
        "tesla" to "tesla.com",
        "spacex" to "spacex.com",
        "amazon" to "amazon.com",
        "aws" to "aws.amazon.com",
        "netflix" to "netflix.com",
        "spotify" to "spotify.com",
        "airbnb" to "airbnb.com",
        "uber" to "uber.com",
        "figma" to "figma.com",
        "notion" to "notion.so",
        "slack" to "slack.com",
        "linear" to "linear.app",
        "vercel" to "vercel.com",
        "stripe" to "stripe.com",
        "shopify" to "shopify.com",
        "docker" to "docker.com",
        "kubernetes" to "kubernetes.io",
        "python" to "python.org",
        "kotlin" to "kotlinlang.org",
        "rust" to "rust-lang.org",
        "react" to "react.dev",
        "nextjs" to "nextjs.org",
        "flutter" to "flutter.dev",
        "cursor" to "cursor.com",
        "midjourney" to "midjourney.com",
        "runway" to "runwayml.com",
        "runwayml" to "runwayml.com",
        "kling" to "klingai.com",
        "pika" to "pika.art",
        "luma" to "lumalabs.ai",
        "elevenlabs" to "elevenlabs.io",
        "perplexity" to "perplexity.ai",
        "deepseek" to "deepseek.com",
        "huggingface" to "huggingface.co",
        "mistral" to "mistral.ai",
        "grok" to "x.ai",
        "xai" to "x.ai",
        "canva" to "canva.com",
        "capcut" to "capcut.com",
        "adobe" to "adobe.com",
        "photoshop" to "adobe.com",
        "premiere" to "adobe.com",
        "blender" to "blender.org",
        "binance" to "binance.com",
        "coinbase" to "coinbase.com",
        "bitcoin" to "bitcoin.org",
        "ethereum" to "ethereum.org",
        "solana" to "solana.com",
        "wikipedia" to "wikipedia.org",
        "wordpress" to "wordpress.org",
        "playstation" to "playstation.com",
        "xbox" to "xbox.com",
        "steam" to "steampowered.com",
        "nintendo" to "nintendo.com",
        "samsung" to "samsung.com",
        "sony" to "sony.com"
    )

    private val SAFE_DNS = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val check = SecurityGuards.validatePublicResolvedIps(hostname)
            if (check is SecurityGuards.UrlValidationResult.Invalid) {
                throw SecurityException(check.reason)
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    private fun buildClient(readTimeoutSec: Long = 35L): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(SAFE_DNS)
        .build()

    /**
     * Resolves a human brand name (e.g., "ChatGPT", "Claude", "GitHub") or raw domain/URL
     * into a clean lowercase public hostname like "openai.com", or null if invalid.
     */
    fun resolveBrandDomain(rawBrandOrDomain: String): String? {
        val trimmed = rawBrandOrDomain.trim().lowercase(Locale.US)
        if (trimmed.isEmpty()) return null
        val cleanedUrl = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .trim()
        val key = cleanedUrl.replace(Regex("[^a-z0-9]"), "")
        BRAND_DOMAIN_MAP[key]?.let { return it }
        BRAND_DOMAIN_MAP[cleanedUrl]?.let { return it }
        val aliasHit = BRAND_DOMAIN_MAP.entries.firstOrNull { (alias, _) ->
            alias.length >= 4 && key.contains(alias)
        }?.value
        if (aliasHit != null) return aliasHit
        if (cleanedUrl.contains('.') && Regex("^[a-z0-9.-]+\\.[a-z]{2,}$").matches(cleanedUrl) && !cleanedUrl.contains("..")) {
            return cleanedUrl
        }
        return null
    }

    /**
     * Builds ordered public HTTPS logo/icon candidate URLs for a resolved domain.
     */
    fun buildBrandIconCandidateUrls(domain: String, sizePx: Int = 256): List<String> {
        val safeDomain = resolveBrandDomain(domain) ?: return emptyList()
        val enc = URLEncoder.encode(safeDomain, "UTF-8")
        val clamped = sizePx.coerceIn(64, 512)
        return listOf(
            "https://unavatar.io/$enc?fallback=false",
            "https://www.google.com/s2/favicons?domain=$enc&sz=$clamped",
            "https://logo.clearbit.com/$enc"
        )
    }

    /**
     * Searches Wikimedia Commons open-license raster photos (JPG/PNG/WebP).
     * Never returns HTML pages, SVGs, PDFs, or tiny icons.
     */
    suspend fun searchWikimediaImages(
        query: String,
        orientation: String = "ANY",
        limit: Int = 6
    ): List<WebImageSearchResult> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val fetchLimit = (limit.coerceIn(1, 12) * 3).coerceAtMost(24)
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search&gsrnamespace=6" +
            "&gsrsearch=$encoded&gsrlimit=$fetchLimit" +
            "&prop=imageinfo&iiprop=url|size|mime|extmetadata&iiurlwidth=1280&format=json"
        val bodyText = fetchUtf8Safely(url, maxBytes = 2L * 1024L * 1024L)
        parseWikimediaSearchResponse(bodyText, orientation = orientation, limit = limit.coerceIn(1, 12))
    }

    /**
     * Pure JSON parser for Wikimedia Commons search API responses (unit-testable offline).
     */
    fun parseWikimediaSearchResponse(
        rawJson: String,
        orientation: String = "ANY",
        limit: Int = 6
    ): List<WebImageSearchResult> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val pagesObj = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val wantedOrient = orientation.trim().uppercase(Locale.US)
        val allowedMimes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        val items = mutableListOf<WebImageSearchResult>()
        val keys = pagesObj.keys()
        while (keys.hasNext()) {
            val page = pagesObj.optJSONObject(keys.next()) ?: continue
            val rawTitle = page.optString("title", "").removePrefix("File:").trim()
            val infoArr = page.optJSONArray("imageinfo") ?: continue
            val info = infoArr.optJSONObject(0) ?: continue
            val mime = info.optString("mime", "").trim().lowercase(Locale.US)
            if (mime !in allowedMimes) continue
            val origUrl = info.optString("url", "").trim()
            val thumbUrl = info.optString("thumburl", origUrl).trim().ifBlank { origUrl }
            val chosenUrl = if (thumbUrl.startsWith("https://")) thumbUrl else origUrl
            if (!chosenUrl.startsWith("https://")) continue
            val width = info.optInt("thumbwidth", info.optInt("width", 0)).takeIf { it > 0 } ?: info.optInt("width", 0)
            val height = info.optInt("thumbheight", info.optInt("height", 0)).takeIf { it > 0 } ?: info.optInt("height", 0)
            if (width < 240 || height < 240) continue
            val extMeta = info.optJSONObject("extmetadata")
            val license = stripHtmlTags(extMeta?.optJSONObject("LicenseShortName")?.optString("value", "").orEmpty()).ifBlank { "Wikimedia Commons" }
            val artist = stripHtmlTags(extMeta?.optJSONObject("Artist")?.optString("value", "").orEmpty()).take(80)
            val attribution = if (artist.isNotBlank()) "$artist ($license)" else license
            items += WebImageSearchResult(
                title = rawTitle.ifBlank { "Photo" },
                imageUrl = chosenUrl,
                thumbUrl = thumbUrl,
                width = width,
                height = height,
                mimeType = mime,
                sourcePage = info.optString("descriptionurl", "").trim(),
                license = license,
                attribution = attribution
            )
        }
        val ranked = items.sortedByDescending { item ->
            var score = 0
            val ratio = if (item.height > 0) item.width.toFloat() / item.height.toFloat() else 1f
            when (wantedOrient) {
                "PORTRAIT", "VERTICAL" -> score += if (ratio < 0.92f) 40 else if (ratio <= 1.15f) 15 else 0
                "LANDSCAPE", "HORIZONTAL" -> score += if (ratio > 1.12f) 40 else if (ratio >= 0.88f) 15 else 0
                "SQUARE" -> score += if (abs(ratio - 1f) < 0.22f) 40 else 10
            }
            if (item.width in 700..1600) score += 12
            score
        }
        return ranked.take(limit.coerceIn(1, 12))
    }

    /**
     * Fetches a real public brand/website logo as validated PNG/JPEG/WebP bytes.
     */
    suspend fun fetchBrandLogoPayload(
        brandOrDomain: String,
        preferredSizePx: Int = 256
    ): Pair<String, DownloadedWebImage> {
        val domain = resolveBrandDomain(brandOrDomain)
            ?: throw IllegalArgumentException("Could not resolve a valid brand domain from '$brandOrDomain'. Pass a known brand (e.g. 'ChatGPT', 'Claude', 'GitHub') or a domain (e.g. 'linear.app').")
        val candidates = buildBrandIconCandidateUrls(domain, preferredSizePx)
        var lastError: Throwable? = null
        for (candidateUrl in candidates) {
            coroutineContext.ensureActive()
            val attempt = runCatching { downloadPublicImageSafely(candidateUrl, maxBytes = 4L * 1024L * 1024L) }
            if (attempt.isSuccess) {
                return domain to attempt.getOrThrow()
            }
            lastError = attempt.exceptionOrNull()
        }
        throw IllegalStateException("Could not fetch logo for '$domain': ${lastError?.message ?: "All sources unavailable"}")
    }

    /**
     * Safely downloads a public HTTPS image (PNG/JPEG/WebP), blocking private/local IPs on every hop
     * and validating binary image magic bytes (rejects HTML error pages & SVGs).
     */
    suspend fun downloadPublicImageSafely(
        rawUrl: String,
        maxBytes: Long = DEFAULT_MAX_IMAGE_BYTES,
        maxRedirects: Int = 5
    ): DownloadedWebImage = withContext(Dispatchers.IO) {
        val client = buildClient()
        var currentUrl = rawUrl.trim()
        for (hop in 0..maxRedirects) {
            coroutineContext.ensureActive()
            val safeUrl = when (val urlCheck = SecurityGuards.validateWebUrl(currentUrl)) {
                is SecurityGuards.UrlValidationResult.Valid -> urlCheck.normalizedUrl
                is SecurityGuards.UrlValidationResult.Invalid -> throw SecurityException(urlCheck.reason)
            }
            val parsedUri = runCatching { URI(safeUrl) }.getOrElse {
                throw IllegalArgumentException("Malformed URL: $currentUrl")
            }
            val host = parsedUri.host?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("URL missing host: $currentUrl")
            val dnsCheck = SecurityGuards.validatePublicResolvedIps(host)
            if (dnsCheck is SecurityGuards.UrlValidationResult.Invalid) {
                throw SecurityException(dnsCheck.reason)
            }
            val req = Request.Builder()
                .url(safeUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/jpeg,image/webp,image/*;q=0.8")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val code = resp.code
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val loc = resp.header("Location")?.trim().orEmpty()
                    if (loc.isBlank()) throw IllegalStateException("Redirect missing Location.")
                    if (hop >= maxRedirects) throw IllegalStateException("Too many redirects.")
                    currentUrl = parsedUri.resolve(loc).toString()
                    return@use
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP $code downloading image from ${parsedUri.host}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty image response body.")
                val len = body.contentLength()
                if (len > maxBytes) {
                    throw IllegalStateException("Image exceeds ${maxBytes / (1024 * 1024)} MB limit.")
                }
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n == -1) break
                        total += n
                        if (total > maxBytes) throw IllegalStateException("Downloaded image exceeds size limit.")
                        out.write(buf, 0, n)
                    }
                }
                val bytes = out.toByteArray()
                val detected = detectSupportedRasterImage(bytes)
                    ?: throw IllegalArgumentException("URL did not return a valid PNG/JPEG/WebP image (Content-Type='$mime').")
                return@withContext DownloadedWebImage(
                    bytes = bytes,
                    finalUrl = safeUrl,
                    mimeType = detected.first,
                    extension = detected.second
                )
            }
        }
        throw IllegalStateException("Too many redirects.")
    }

    /**
     * Checks magic bytes for PNG, JPEG, and WebP (rejects HTML/XML/SVG/executables).
     * Returns (mimeType, fileExtension) or null.
     */
    fun detectSupportedRasterImage(bytes: ByteArray): Pair<String, String>? {
        if (bytes.size < 12) return null
        // Reject HTML/XML/SVG text payloads early
        val head = String(bytes, 0, min(bytes.size, 64), Charsets.US_ASCII).trimStart().lowercase(Locale.US)
        if (head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("<svg") || head.startsWith("<?xml")) {
            return null
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
            return "image/png" to "png"
        }
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg" to "jpg"
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp" to "webp"
        }
        return null
    }

    private suspend fun fetchUtf8Safely(rawUrl: String, maxBytes: Long, maxRedirects: Int = 4): String = withContext(Dispatchers.IO) {
        val client = buildClient(readTimeoutSec = 25L)
        var currentUrl = rawUrl.trim()
        for (hop in 0..maxRedirects) {
            coroutineContext.ensureActive()
            val safeUrl = when (val urlCheck = SecurityGuards.validateWebUrl(currentUrl)) {
                is SecurityGuards.UrlValidationResult.Valid -> urlCheck.normalizedUrl
                is SecurityGuards.UrlValidationResult.Invalid -> throw SecurityException(urlCheck.reason)
            }
            val parsedUri = URI(safeUrl)
            val dnsCheck = SecurityGuards.validatePublicResolvedIps(parsedUri.host.orEmpty())
            if (dnsCheck is SecurityGuards.UrlValidationResult.Invalid) throw SecurityException(dnsCheck.reason)
            val req = Request.Builder()
                .url(safeUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code in setOf(301, 302, 303, 307, 308)) {
                    val loc = resp.header("Location")?.trim().orEmpty()
                    if (loc.isBlank() || hop >= maxRedirects) throw IllegalStateException("Invalid redirect.")
                    currentUrl = parsedUri.resolve(loc).toString()
                    return@use
                }
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} from ${parsedUri.host}")
                val body = resp.body ?: return@withContext ""
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0L
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n == -1) break
                        total += n
                        if (total > maxBytes) throw IllegalStateException("Response exceeds size limit.")
                        out.write(buf, 0, n)
                    }
                }
                return@withContext String(out.toByteArray(), Charsets.UTF_8)
            }
        }
        throw IllegalStateException("Too many redirects.")
    }

    private fun stripHtmlTags(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
}
