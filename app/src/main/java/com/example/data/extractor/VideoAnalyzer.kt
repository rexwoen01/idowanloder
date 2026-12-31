package com.example.data.extractor

import android.net.Uri
import com.example.data.model.DetectedVideo
import com.example.data.model.FormatUtils
import com.example.data.model.StreamSourceType
import com.example.data.model.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import android.webkit.CookieManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Real HTTP/HTTPS video & playlist analyzer powered by OkHttp.
 * - Probes direct video URLs for exact Content-Length via HEAD / Range requests
 * - Parses HLS master `.m3u8` playlists into ALL quality variants + bitrates + total duration
 * - Scans HTML pages for `<video>`, `<source>`, `og:video`, JSON-LD, and embedded media URLs
 */
class VideoAnalyzer {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 256
                maxRequestsPerHost = 64
            }
        )
        .connectionPool(okhttp3.ConnectionPool(64, 5, TimeUnit.MINUTES))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val defaultUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private fun cookiesFor(url: String, referer: String? = null): String? {
        return SessionAndCaptchaGuard.cookiesFor(url, referer)
    }

    private fun defaultOriginForHost(host: String): String? = when {
        host.contains("twimg.com") || host.contains("twitter.com") || host.contains("x.com") -> "https://x.com"
        host.contains("cdninstagram.com") || host.contains("instagram.com") -> "https://www.instagram.com"
        host.contains("fbcdn.net") || host.contains("facebook.com") -> "https://www.facebook.com"
        host.contains("tiktokcdn") || host.contains("tiktok.com") -> "https://www.tiktok.com"
        else -> null
    }

    private fun originFromUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val parsed = URL(url)
            if (parsed.protocol.startsWith("http") && parsed.host.isNotBlank()) {
                "${parsed.protocol}://${parsed.host}"
            } else null
        }.getOrNull()
    }

    fun applySmartHeaders(
        builder: Request.Builder,
        url: String,
        referer: String?,
        includeRefererAndOrigin: Boolean = true
    ): Request.Builder {
        val matchedUa = SessionAndCaptchaGuard.userAgentFor(url, referer, defaultUserAgent)
        builder.header("User-Agent", matchedUa)
        builder.header("Accept", "*/*")
        builder.header("Accept-Language", "en-US,en;q=0.9")

        if (includeRefererAndOrigin) {
            val targetHost = FormatUtils.extractHost(url).lowercase(Locale.US)
            val savedRef = referer?.takeIf { it.isNotBlank() } ?: SessionAndCaptchaGuard.refererFor(url)
            val refererHost = savedRef?.let { FormatUtils.extractHost(it).lowercase(Locale.US) }.orEmpty()
            val domainOrigin = defaultOriginForHost(targetHost)

            val effectiveReferer = when {
                domainOrigin != null && (savedRef.isNullOrBlank() || refererHost.contains("twimg.com") || refererHost.contains("cdninstagram.com") || refererHost.contains("fbcdn.net")) -> "$domainOrigin/"
                !savedRef.isNullOrBlank() -> savedRef
                domainOrigin != null -> "$domainOrigin/"
                else -> null
            }
            if (!effectiveReferer.isNullOrBlank()) {
                builder.header("Referer", effectiveReferer)
                val origin = domainOrigin ?: originFromUrl(effectiveReferer)
                if (!origin.isNullOrBlank()) builder.header("Origin", origin)
            }
        }

        val cookie = cookiesFor(url, referer)
        if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
        return builder
    }

    private fun Request.Builder.withSessionHeaders(url: String, referer: String?): Request.Builder =
        applySmartHeaders(this, url, referer, includeRefererAndOrigin = true)

    /** Executes an OkHttp GET with full headers, retrying once without Referer/Origin on HTTP 401/403. */
    fun executeGetWithFallback(
        url: String,
        referer: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): okhttp3.Response {
        val req1 = Request.Builder().url(url).apply {
            applySmartHeaders(this, url, referer, includeRefererAndOrigin = true)
            extraHeaders.forEach { (k, v) -> header(k, v) }
        }.build()
        val resp1 = httpClient.newCall(req1).execute()
        val isCfChallenge = resp1.header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true
        if (resp1.isSuccessful || resp1.code == 206 || isCfChallenge || (resp1.code != 401 && resp1.code != 403)) {
            return resp1
        }
        resp1.close()
        val req2 = Request.Builder().url(url).apply {
            applySmartHeaders(this, url, referer, includeRefererAndOrigin = false)
            extraHeaders.forEach { (k, v) -> header(k, v) }
        }.build()
        return httpClient.newCall(req2).execute()
    }

    /**
     * Same as [executeGetWithFallback], while keeping the active OkHttp [okhttp3.Call] registered
     * throughout both header negotiation AND response body streaming so Pause/Cancel aborts
     * blocking socket reads immediately.
     */
    inline fun <T> useGetWithFallbackTracked(
        url: String,
        referer: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        onCallCreated: (okhttp3.Call) -> Unit,
        onCallFinished: (okhttp3.Call) -> Unit,
        block: (okhttp3.Response) -> T
    ): T {
        val req1 = Request.Builder().url(url).apply {
            applySmartHeaders(this, url, referer, includeRefererAndOrigin = true)
            extraHeaders.forEach { (k, v) -> header(k, v) }
        }.build()
        val call1 = httpClient.newCall(req1)
        onCallCreated(call1)
        val resp1 = try {
            call1.execute()
        } catch (t: Throwable) {
            onCallFinished(call1)
            throw t
        }
        if (resp1.isSuccessful || resp1.code == 206 || (resp1.code != 401 && resp1.code != 403)) {
            return try {
                resp1.use(block)
            } finally {
                onCallFinished(call1)
            }
        }
        try {
            resp1.close()
        } finally {
            onCallFinished(call1)
        }
        val req2 = Request.Builder().url(url).apply {
            applySmartHeaders(this, url, referer, includeRefererAndOrigin = false)
            extraHeaders.forEach { (k, v) -> header(k, v) }
        }.build()
        val call2 = httpClient.newCall(req2)
        onCallCreated(call2)
        return try {
            call2.execute().use(block)
        } finally {
            onCallFinished(call2)
        }
    }

    /**
     * Analyzes either a direct media URL (`.mp4`, `.m3u8`, etc.) or an HTML webpage URL.
     */
    suspend fun analyzeUrl(
        rawUrl: String,
        fallbackTitle: String? = null,
        referer: String? = null
    ): Result<List<DetectedVideo>> = withContext(Dispatchers.IO) {
        val url = FormatUtils.normalizeUserUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("invalid_url"))

        runCatching {
            val host = FormatUtils.extractHost(url)
            if (MediaSniffer.isHlsUrl(url)) {
                val hlsVideo = analyzeHlsPlaylist(
                    playlistUrl = url,
                    title = fallbackTitle?.takeIf { it.isNotBlank() } ?: titleFromUrl(url, host),
                    pageUrl = referer ?: url,
                    posterUrl = null,
                    referer = referer
                )
                return@runCatching listOf(hlsVideo)
            }

            if (MediaSniffer.isLikelyVideoUrl(url)) {
                val sizeBytes = probeContentLength(url, referer)
                val (label, height) = FormatUtils.guessQualityLabelFromUrl(url)
                val ext = MediaSniffer.detectExtension(url)
                val option = VideoQualityOption(
                    label = label,
                    resolution = resolutionForHeight(height),
                    height = height,
                    url = url,
                    format = ext,
                    bitrateBps = if (height > 0) FormatUtils.referenceBitrateForHeight(height) else 0L,
                    sizeBytes = sizeBytes,
                    isExactSize = sizeBytes != null && sizeBytes > 0L,
                    isHlsPlaylist = false
                )
                return@runCatching listOf(
                    DetectedVideo(
                        title = fallbackTitle?.takeIf { it.isNotBlank() } ?: titleFromUrl(url, host),
                        pageUrl = referer ?: url,
                        hostDomain = host,
                        sourceType = if (MediaSniffer.isDashUrl(url)) StreamSourceType.DASH else StreamSourceType.DIRECT,
                        primaryUrl = url,
                        qualities = listOf(option)
                    )
                )
            }

            // Otherwise treat as a webpage and probe response Content-Type first (with cookies + 401/403 fallback)
            executeGetWithFallback(
                url = url,
                referer = referer,
                extraHeaders = mapOf(
                    "Accept" to "text/html,application/xhtml+xml,video/*,application/vnd.apple.mpegurl,*/*;q=0.8"
                )
            ).use { response ->
                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                val finalUrl = response.request.url.toString()
                val finalHost = FormatUtils.extractHost(finalUrl)

                if (contentType.contains("mpegurl")) {
                    val body = readBodyBounded(response, 512 * 1024)
                    return@runCatching listOf(
                        parseHlsContent(
                            playlistUrl = finalUrl,
                            content = body,
                            title = fallbackTitle ?: titleFromUrl(finalUrl, finalHost),
                            pageUrl = referer ?: finalUrl,
                            posterUrl = null,
                            referer = referer
                        )
                    )
                }

                if (contentType.startsWith("video/") || contentType.contains("octet-stream")) {
                    val len = response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    val (label, height) = FormatUtils.guessQualityLabelFromUrl(finalUrl)
                    val ext = when {
                        contentType.contains("webm") -> "webm"
                        contentType.contains("matroska") -> "mkv"
                        contentType.contains("quicktime") -> "mov"
                        else -> MediaSniffer.detectExtension(finalUrl)
                    }
                    return@runCatching listOf(
                        DetectedVideo(
                            title = fallbackTitle ?: titleFromUrl(finalUrl, finalHost),
                            pageUrl = referer ?: finalUrl,
                            hostDomain = finalHost,
                            sourceType = StreamSourceType.DIRECT,
                            primaryUrl = finalUrl,
                            qualities = listOf(
                                VideoQualityOption(
                                    label = label,
                                    resolution = resolutionForHeight(height),
                                    height = height,
                                    url = finalUrl,
                                    format = ext,
                                    bitrateBps = if (height > 0) FormatUtils.referenceBitrateForHeight(height) else 0L,
                                    sizeBytes = len,
                                    isExactSize = len != null
                                )
                            )
                        )
                    )
                }

                if (!contentType.contains("html") && !contentType.contains("text") && contentType.isNotBlank()) {
                    return@runCatching emptyList()
                }

                val html = readBodyBounded(response, 1536 * 1024)
                val hdrMap = mapOf(
                    "cf-mitigated" to response.header("cf-mitigated").orEmpty(),
                    "server" to response.header("server").orEmpty()
                )
                if (SessionAndCaptchaGuard.isCaptchaUrl(finalUrl) ||
                    SessionAndCaptchaGuard.isHttpCaptchaChallenge(
                        code = response.code,
                        contentType = contentType,
                        bodySnippet = html.take(12_000),
                        headers = hdrMap
                    )
                ) {
                    SessionAndCaptchaGuard.setHostCaptchaPaused(finalUrl, true)
                    error("این صفحه نیازمند حل دستی کپچا است؛ لطفاً ابتدا در مرورگر آن را حل کنید.")
                }
                extractFromHtml(html, finalUrl, fallbackTitle)
            }
        }
    }

    private fun readBodyBounded(response: okhttp3.Response, maxBytes: Int): String {
        val body = response.body ?: return ""
        return runCatching {
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (total < maxBytes) {
                    val toRead = minOf(buffer.size, maxBytes - total)
                    val read = input.read(buffer, 0, toRead)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    total += read
                }
                out.toString("UTF-8")
            }
        }.getOrDefault("")
    }

    /**
     * Enriches a single stream URL captured by WebView `shouldInterceptRequest` or JS DOM scanner.
     */
    suspend fun enrichCapturedStream(
        streamUrl: String,
        pageUrl: String,
        pageTitle: String,
        posterUrl: String? = null,
        knownDurationSeconds: Long? = null,
        knownHeight: Int = 0,
        knownWidth: Int = 0,
        qualityHint: String = "",
        hasDrmHint: Boolean = false
    ): DetectedVideo = withContext(Dispatchers.IO) {
        val host = FormatUtils.extractHost(pageUrl.ifBlank { streamUrl })
        val title = pageTitle.ifBlank { titleFromUrl(streamUrl, host) }

        if (MediaSniffer.isHlsUrl(streamUrl)) {
            return@withContext runCatching {
                analyzeHlsPlaylist(
                    playlistUrl = streamUrl,
                    title = title,
                    pageUrl = pageUrl,
                    posterUrl = posterUrl,
                    referer = pageUrl,
                    fallbackDuration = knownDurationSeconds,
                    hasDrmHint = hasDrmHint
                )
            }.getOrElse {
                DetectedVideo(
                    title = title,
                    pageUrl = pageUrl,
                    hostDomain = host,
                    posterUrl = posterUrl,
                    durationSeconds = knownDurationSeconds,
                    sourceType = StreamSourceType.HLS,
                    primaryUrl = streamUrl,
                    isDrmHint = hasDrmHint,
                    qualities = run {
                        val guessed = FormatUtils.guessQualityLabelFromUrl(streamUrl)
                        val h = if (knownHeight > 0) knownHeight else guessed.second
                        val cleanLabel = when {
                            qualityHint.isNotBlank() && !qualityHint.equals("HLS", true) && !qualityHint.equals("HLS Auto", true) -> qualityHint
                            h > 0 -> "${h}p"
                            else -> "MP4"
                        }
                        listOf(
                            VideoQualityOption(
                                label = cleanLabel,
                                resolution = if (knownWidth > 0 && knownHeight > 0) "${knownWidth}×${knownHeight}" else resolutionForHeight(h),
                                height = h,
                                url = streamUrl,
                                format = "mp4",
                                bitrateBps = FormatUtils.referenceBitrateForHeight(h),
                                sizeBytes = FormatUtils.estimateBytesFromBitrate(
                                    FormatUtils.referenceBitrateForHeight(h),
                                    knownDurationSeconds
                                ),
                                isExactSize = false,
                                isHlsPlaylist = true
                            )
                        )
                    }
                )
            }
        }

        // Resolve JSON media-definition endpoints that return an array of quality URLs
        if (MediaSniffer.isLikelyMediaConfigUrl(streamUrl)) {
            val fromJson = runCatching {
                fetchJsonMediaDefinitions(
                    jsonUrl = streamUrl,
                    pageUrl = pageUrl,
                    title = title,
                    posterUrl = posterUrl,
                    knownDurationSeconds = knownDurationSeconds,
                    hasDrmHint = hasDrmHint
                )
            }.getOrNull()
            if (fromJson != null && fromJson.qualities.isNotEmpty()) {
                return@withContext fromJson
            }
        }

        val contentLength = probeContentLength(streamUrl, pageUrl)
        val guessed = FormatUtils.guessQualityLabelFromUrl(streamUrl)
        val height = if (knownHeight > 0) knownHeight else guessed.second
        val label = when {
            qualityHint.isNotBlank() -> qualityHint
            height > 0 -> "${height}p"
            else -> guessed.first
        }
        val resolution = when {
            knownWidth > 0 && knownHeight > 0 -> "${knownWidth}×${knownHeight}"
            else -> resolutionForHeight(height)
        }
        val bitrate = if (contentLength != null && knownDurationSeconds != null && knownDurationSeconds > 0) {
            ((contentLength * 8L) / knownDurationSeconds)
        } else {
            FormatUtils.referenceBitrateForHeight(height)
        }
        val estBytes = contentLength ?: FormatUtils.estimateBytesFromBitrate(bitrate, knownDurationSeconds)

        DetectedVideo(
            title = title,
            pageUrl = pageUrl,
            hostDomain = host,
            posterUrl = posterUrl,
            durationSeconds = knownDurationSeconds,
            sourceType = if (MediaSniffer.isDashUrl(streamUrl)) StreamSourceType.DASH else StreamSourceType.DIRECT,
            primaryUrl = streamUrl,
            isDrmHint = hasDrmHint,
            qualities = listOf(
                VideoQualityOption(
                    label = label,
                    resolution = resolution,
                    height = height,
                    url = streamUrl,
                    format = MediaSniffer.detectExtension(streamUrl),
                    bitrateBps = bitrate,
                    sizeBytes = estBytes,
                    isExactSize = contentLength != null && contentLength > 0L,
                    isHlsPlaylist = false
                )
            )
        )
    }

    /**
     * Parses the JSON string returned by [MediaSniffer.domExtractorScript] and probes all qualities in parallel.
     */
    suspend fun enrichFromDomJson(jsonRaw: String, pageUrl: String): List<DetectedVideo> =
        withContext(Dispatchers.IO) {
            val obj = runCatching {
                val parsed = org.json.JSONTokener(jsonRaw).nextValue()
                when (parsed) {
                    is JSONObject -> parsed
                    is String -> JSONObject(parsed)
                    else -> null
                }
            }.getOrNull() ?: return@withContext emptyList()

            val title = obj.optString("title", "")
            val defaultPoster = obj.optString("poster", "").ifBlank { null }
            val hasDrm = obj.optBoolean("hasDrm", false)
            val items = obj.optJSONArray("items") ?: return@withContext emptyList()

            val rawItems = buildList {
                val limit = minOf(items.length(), 18)
                for (i in 0 until limit) {
                    val item = items.optJSONObject(i) ?: continue
                    val url = item.optString("url", "")
                    if (url.isBlank() || url.startsWith("blob:") || url.startsWith("data:")) continue
                    add(item)
                }
            }

            coroutineScope {
                rawItems.map { item ->
                    async(Dispatchers.IO) {
                        val url = item.optString("url", "")
                        val poster = item.optString("poster", "").ifBlank { defaultPoster }
                        val duration = item.optLong("duration", 0L).takeIf { it > 0L }
                        val width = item.optInt("width", 0)
                        val height = item.optInt("height", 0)
                        val label = item.optString("label", "")
                        val drm = item.optBoolean("drm", hasDrm)
                        runCatching {
                            enrichCapturedStream(
                                streamUrl = url,
                                pageUrl = pageUrl,
                                pageTitle = title,
                                posterUrl = poster,
                                knownDurationSeconds = duration,
                                knownHeight = height,
                                knownWidth = width,
                                qualityHint = label,
                                hasDrmHint = drm
                            )
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
        }

    /**
     * Fetches a JSON media-definition endpoint returning a list of `{videoUrl/url, quality/label, format}` objects.
     */
    private suspend fun fetchJsonMediaDefinitions(
        jsonUrl: String,
        pageUrl: String,
        title: String,
        posterUrl: String?,
        knownDurationSeconds: Long?,
        hasDrmHint: Boolean
    ): DetectedVideo? = withContext(Dispatchers.IO) {
        val body = executeGetWithFallback(
            url = jsonUrl,
            referer = pageUrl,
            extraHeaders = mapOf("Accept" to "application/json,*/*;q=0.8")
        ).use { resp ->
            if (!resp.isSuccessful) return@withContext null
            readBodyBounded(resp, 512 * 1024)
        }.trim()
        if (!body.startsWith("[") && !body.startsWith("{")) return@withContext null

        val arr: JSONArray = when {
            body.startsWith("[") -> runCatching { JSONArray(body) }.getOrNull() ?: return@withContext null
            else -> {
                val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
                root.optJSONArray("mediaDefinitions")
                    ?: root.optJSONArray("sources")
                    ?: root.optJSONArray("qualities")
                    ?: return@withContext null
            }
        }

        val parsedEntries = buildList {
            for (i in 0 until minOf(arr.length(), 14)) {
                val o = arr.optJSONObject(i) ?: continue
                val u = (o.optString("videoUrl").ifBlank {
                    o.optString("url").ifBlank { o.optString("src").ifBlank { o.optString("file") } }
                }).replace("\\/", "/").trim()
                if (!u.startsWith("http", ignoreCase = true)) continue
                if (MediaSniffer.isAdOrPreviewUrl(u)) continue
                val qRaw = o.optString("quality", o.optString("label", o.optString("height", "")))
                val h = Regex("""(2160|1440|1080|720|480|360|240)""").find(qRaw)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: FormatUtils.guessQualityLabelFromUrl(u).second
                add(Triple(u, h, qRaw))
            }
        }
        if (parsedEntries.isEmpty()) return@withContext null

        val opts = coroutineScope {
            parsedEntries.map { (u, h, qRaw) ->
                async(Dispatchers.IO) {
                    val len = if (!MediaSniffer.isHlsUrl(u)) probeContentLength(u, pageUrl) else null
                    val finalLabel = if (h > 0) "${h}p" else qRaw.ifBlank { FormatUtils.guessQualityLabelFromUrl(u).first }
                    VideoQualityOption(
                        label = finalLabel,
                        resolution = resolutionForHeight(h),
                        height = h,
                        url = u,
                        format = MediaSniffer.detectExtension(u),
                        bitrateBps = if (h > 0) FormatUtils.referenceBitrateForHeight(h) else 0L,
                        sizeBytes = len ?: FormatUtils.estimateBytesFromBitrate(
                            FormatUtils.referenceBitrateForHeight(h),
                            knownDurationSeconds
                        ),
                        isExactSize = len != null && len > 0L,
                        isHlsPlaylist = MediaSniffer.isHlsUrl(u)
                    )
                }
            }.awaitAll()
        }.let { FormatUtils.cleanDisplayQualities(it) }

        DetectedVideo(
            title = title,
            pageUrl = pageUrl,
            hostDomain = FormatUtils.extractHost(pageUrl.ifBlank { jsonUrl }),
            posterUrl = posterUrl,
            durationSeconds = knownDurationSeconds,
            sourceType = if (opts.any { it.isHlsPlaylist }) StreamSourceType.HLS else StreamSourceType.DIRECT,
            primaryUrl = opts.first().url,
            isDrmHint = hasDrmHint,
            qualities = opts
        )
    }

    suspend fun probeContentLength(url: String, referer: String? = null): Long? =
        withContext(Dispatchers.IO) {
            for (useRef in listOf(true, false)) {
                // Try HEAD first
                var needFallback = false
                runCatching {
                    val headReq = Request.Builder()
                        .url(url)
                        .head()
                        .apply { applySmartHeaders(this, url, referer, includeRefererAndOrigin = useRef) }
                        .build()
                    httpClient.newCall(headReq).execute().use { resp ->
                        if (resp.code == 401 || resp.code == 403) {
                            needFallback = true
                        }
                        val len = resp.header("Content-Length")?.toLongOrNull()
                        if (resp.isSuccessful && len != null && len > 0L) return@withContext len
                    }
                }
                // Fallback: Range bytes=0-0 (many CDNs return Content-Range: bytes 0-0/TOTAL)
                runCatching {
                    val rangeReq = Request.Builder()
                        .url(url)
                        .apply { applySmartHeaders(this, url, referer, includeRefererAndOrigin = useRef) }
                        .header("Range", "bytes=0-0")
                        .build()
                    httpClient.newCall(rangeReq).execute().use { resp ->
                        if (resp.code == 401 || resp.code == 403) {
                            needFallback = true
                        }
                        val contentRange = resp.header("Content-Range")
                        val totalFromRange = contentRange?.substringAfterLast("/")?.trim()?.toLongOrNull()
                        if (totalFromRange != null && totalFromRange > 0L) return@withContext totalFromRange
                        val len = resp.header("Content-Length")?.toLongOrNull()
                        if ((resp.isSuccessful || resp.code == 206) && len != null && len > 1L) return@withContext len
                    }
                }
                if (!needFallback) break
            }
            null
        }

    private fun analyzeHlsPlaylist(
        playlistUrl: String,
        title: String,
        pageUrl: String,
        posterUrl: String?,
        referer: String?,
        fallbackDuration: Long? = null,
        hasDrmHint: Boolean = false
    ): DetectedVideo {
        val content = executeGetWithFallback(playlistUrl, referer).use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        return parseHlsContent(
            playlistUrl = playlistUrl,
            content = content,
            title = title,
            pageUrl = pageUrl,
            posterUrl = posterUrl,
            referer = referer,
            fallbackDuration = fallbackDuration,
            hasDrmHint = hasDrmHint
        )
    }

    private data class AudioRendition(
        val groupId: String,
        val uri: String,
        val isDefault: Boolean,
        val score: Long
    )

    private fun parseAudioRenditions(playlistUrl: String, lines: List<String>): Map<String, AudioRendition> {
        val byGroup = linkedMapOf<String, AudioRendition>()
        for (line in lines) {
            if (!line.startsWith("#EXT-X-MEDIA:")) continue
            val attrs = line.removePrefix("#EXT-X-MEDIA:")
            val type = extractStringAttr(attrs, "TYPE")?.uppercase(Locale.US) ?: continue
            if (type != "AUDIO") continue
            val rawUri = extractStringAttr(attrs, "URI") ?: continue
            val groupId = extractStringAttr(attrs, "GROUP-ID") ?: "default"
            val isDefault = extractStringAttr(attrs, "DEFAULT").equals("YES", ignoreCase = true)
            val resolvedUri = resolveUrl(playlistUrl, rawUri)
            // Prefer higher audio bitrate encoded in group-id or path (e.g., audio-128000 / mp4a/0/0/128000)
            val bitrateHint = Regex("""(\d{5,6})""").findAll("$groupId $rawUri")
                .mapNotNull { it.groupValues[1].toLongOrNull() }
                .maxOrNull() ?: 0L
            val score = (if (isDefault) 10_000_000L else 0L) + bitrateHint
            val candidate = AudioRendition(groupId, resolvedUri, isDefault, score)
            val prev = byGroup[groupId]
            if (prev == null || candidate.score > prev.score) {
                byGroup[groupId] = candidate
            }
        }
        return byGroup
    }

    private fun parseHlsContent(
        playlistUrl: String,
        content: String,
        title: String,
        pageUrl: String,
        posterUrl: String?,
        referer: String?,
        fallbackDuration: Long? = null,
        hasDrmHint: Boolean = false
    ): DetectedVideo {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val drmDetected = hasDrmHint || lines.any {
            it.startsWith("#EXT-X-KEY") &&
                (it.contains("SAMPLE-AES", true) || it.contains("widevine", true) || it.contains("fairplay", true))
        }
        val audioGroups = parseAudioRenditions(playlistUrl, lines)
        val bestFallbackAudio = audioGroups.values.maxByOrNull { it.score }?.uri
        val hasMapTag = lines.any { it.startsWith("#EXT-X-MAP:") }

        val variants = mutableListOf<VideoQualityOption>()
        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val attrs = line.removePrefix("#EXT-X-STREAM-INF:")
                val nextUrlLine = lines.drop(idx + 1).firstOrNull { !it.startsWith("#") }
                if (nextUrlLine != null) {
                    val resolvedUrl = resolveUrl(playlistUrl, nextUrlLine)
                    val avgBw = extractLongAttr(attrs, "AVERAGE-BANDWIDTH")
                    val bw = extractLongAttr(attrs, "BANDWIDTH")
                    val bitrate = if (avgBw > 0L) avgBw else bw
                    val resolution = extractStringAttr(attrs, "RESOLUTION") ?: ""
                    val height = resolution.substringAfter("x", "").toIntOrNull()
                        ?: FormatUtils.guessQualityLabelFromUrl(resolvedUrl).second
                    val nameAttr = extractStringAttr(attrs, "NAME")
                    val fps = extractStringAttr(attrs, "FRAME-RATE")?.toDoubleOrNull()?.toInt() ?: 30
                    val codecsAttr = extractStringAttr(attrs, "CODECS") ?: "H.264"
                    val audioGroupAttr = extractStringAttr(attrs, "AUDIO")
                    val matchedAudioUrl = audioGroupAttr?.let { audioGroups[it]?.uri } ?: bestFallbackAudio
                    val friendlyCodec = when {
                        codecsAttr.contains("hev", true) || codecsAttr.contains("hvc", true) -> "H.265"
                        codecsAttr.contains("vp09", true) || codecsAttr.contains("vp9", true) -> "VP9"
                        codecsAttr.contains("vp08", true) || codecsAttr.contains("vp8", true) -> "VP8"
                        codecsAttr.contains("av01", true) -> "AV1"
                        else -> "H.264"
                    }
                    val label = when {
                        !nameAttr.isNullOrBlank() -> nameAttr
                        height >= 2160 -> "2160p (4K)"
                        height >= 1440 -> "1440p (2K)"
                        height >= 1080 -> "1080p (Full HD)"
                        height >= 720 -> "720p (HD)"
                        height >= 480 -> "480p (SD)"
                        height > 0 -> "${height}p"
                        bitrate > 0 -> FormatUtils.formatBitrate(bitrate)
                        else -> "Auto"
                    }
                    val looksFmp4 = hasMapTag ||
                        matchedAudioUrl != null ||
                        resolvedUrl.contains("/avc1/", true) ||
                        resolvedUrl.contains("/hvc1/", true) ||
                        resolvedUrl.contains("/vp09/", true) ||
                        resolvedUrl.contains(".m4s", true)

                    variants += VideoQualityOption(
                        label = label,
                        resolution = if (resolution.isNotBlank()) resolution.replace("x", "×") else resolutionForHeight(height),
                        height = height,
                        url = resolvedUrl,
                        format = "mp4",
                        bitrateBps = bitrate,
                        fps = fps,
                        codec = friendlyCodec,
                        sizeBytes = null,
                        isExactSize = false,
                        isHlsPlaylist = true,
                        audioUrl = matchedAudioUrl,
                        isFmp4 = looksFmp4
                    )
                }
            }
            idx++
        }

        // Compute total duration from media playlist directly or from first variant
        val directDuration = parseExtInfDuration(lines)
        val totalDuration = when {
            directDuration > 0L -> directDuration
            variants.isNotEmpty() -> {
                val sampleUrl = variants.first().url
                fetchHlsDuration(sampleUrl, referer) ?: fallbackDuration
            }
            else -> fallbackDuration
        }

        val finalQualities = if (variants.isNotEmpty()) {
            val estimated = variants.map { q ->
                val effectiveBitrate = if (q.bitrateBps > 0L) q.bitrateBps else FormatUtils.referenceBitrateForHeight(q.height)
                q.copy(
                    sizeBytes = FormatUtils.estimateBytesFromBitrate(effectiveBitrate, totalDuration),
                    isExactSize = false
                )
            }
            FormatUtils.cleanDisplayQualities(estimated)
        } else {
            val guessed = FormatUtils.guessQualityLabelFromUrl(playlistUrl)
            val inferredHeight = guessed.second
            val estRate = FormatUtils.referenceBitrateForHeight(inferredHeight)
            val inferredLabel = if (inferredHeight > 0) "${inferredHeight}p" else ""
            listOf(
                VideoQualityOption(
                    label = inferredLabel,
                    resolution = resolutionForHeight(inferredHeight),
                    height = inferredHeight,
                    url = playlistUrl,
                    format = "mp4",
                    bitrateBps = estRate,
                    sizeBytes = FormatUtils.estimateBytesFromBitrate(estRate, totalDuration),
                    isExactSize = false,
                    isHlsPlaylist = true,
                    audioUrl = bestFallbackAudio,
                    isFmp4 = hasMapTag
                )
            )
        }

        return DetectedVideo(
            title = title,
            pageUrl = pageUrl,
            hostDomain = FormatUtils.extractHost(pageUrl.ifBlank { playlistUrl }),
            posterUrl = posterUrl,
            durationSeconds = totalDuration,
            sourceType = StreamSourceType.HLS,
            primaryUrl = playlistUrl,
            qualities = finalQualities,
            isDrmHint = drmDetected
        )
    }

    private fun fetchHlsDuration(variantUrl: String, referer: String?): Long? {
        return runCatching {
            executeGetWithFallback(variantUrl, referer).use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val lines = resp.body?.string().orEmpty().lines()
                parseExtInfDuration(lines).takeIf { it > 0L }
            }
        }.getOrNull()
    }

    private fun parseExtInfDuration(lines: List<String>): Long {
        var total = 0.0
        for (line in lines) {
            if (line.startsWith("#EXTINF:")) {
                val sec = line.removePrefix("#EXTINF:").substringBefore(",").trim().toDoubleOrNull()
                if (sec != null && sec > 0) total += sec
            }
        }
        return total.toLong()
    }

    private suspend fun extractFromHtml(
        html: String,
        pageUrl: String,
        fallbackTitle: String?
    ): List<DetectedVideo> {
        val host = FormatUtils.extractHost(pageUrl)
        val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("<[^>]+>"), "")
            ?.replace("&amp;", "&")
            ?.trim()
        val pageTitle = fallbackTitle?.takeIf { it.isNotBlank() }
            ?: titleMatch?.takeIf { it.isNotBlank() }
            ?: host

        val ogImage = Regex(
            """property=["']og:image["'][^>]*content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.let { resolveUrl(pageUrl, it) }

        val candidates = linkedSetOf<String>()
        val normalizedHtml = html.replace("\\/", "/").replace("&amp;", "&")
        val mediaRegex = Pattern.compile(
            """https?://[^"'\s<>\\]+?\.(?:m3u8|mp4|webm|mkv|mov)(?:\?[^"'\s<>\\]*)?""",
            Pattern.CASE_INSENSITIVE
        )
        val matcher = mediaRegex.matcher(normalizedHtml)
        while (matcher.find() && candidates.size < 20) {
            val found = matcher.group()?.trim() ?: continue
            if (MediaSniffer.isLikelyVideoUrl(found)) {
                candidates += found
            }
        }

        // Also catch relative src attributes inside <source> or <video>
        val srcRegex = Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        srcRegex.findAll(html).take(12).forEach { match ->
            val raw = match.groupValues.getOrNull(1)?.replace("&amp;", "&") ?: return@forEach
            val resolved = resolveUrl(pageUrl, raw)
            if (MediaSniffer.isLikelyVideoUrl(resolved)) {
                candidates += resolved
            }
        }

        if (candidates.isEmpty()) return emptyList()

        // If an HLS master playlist exists, analyze it to expose all qualities
        val hlsUrls = candidates.filter { MediaSniffer.isHlsUrl(it) }
        val directUrls = candidates.filterNot { MediaSniffer.isHlsUrl(it) }
        val out = mutableListOf<DetectedVideo>()

        hlsUrls.take(3).forEach { hls ->
            runCatching {
                out += analyzeHlsPlaylist(
                    playlistUrl = hls,
                    title = pageTitle,
                    pageUrl = pageUrl,
                    posterUrl = ogImage,
                    referer = pageUrl
                )
            }
        }

        if (directUrls.isNotEmpty()) {
            val qualityOpts = coroutineScope {
                directUrls.take(8).map { mediaUrl ->
                    async(Dispatchers.IO) {
                        val len = probeContentLength(mediaUrl, pageUrl)
                        val (label, height) = FormatUtils.guessQualityLabelFromUrl(mediaUrl)
                        VideoQualityOption(
                            label = label,
                            resolution = resolutionForHeight(height),
                            height = height,
                            url = mediaUrl,
                            format = MediaSniffer.detectExtension(mediaUrl),
                            bitrateBps = if (height > 0) FormatUtils.referenceBitrateForHeight(height) else 0L,
                            sizeBytes = len,
                            isExactSize = len != null && len > 0L
                        )
                    }
                }.awaitAll()
            }.sortedByDescending { it.height }

            out += DetectedVideo(
                title = pageTitle,
                pageUrl = pageUrl,
                hostDomain = host,
                posterUrl = ogImage,
                sourceType = StreamSourceType.DIRECT,
                primaryUrl = qualityOpts.first().url,
                qualities = qualityOpts
            )
        }

        return out
    }

    data class HlsEncryptionKey(
        val method: String,
        val uri: String? = null,
        val ivHex: String? = null
    )

    data class HlsSegmentSpec(
        val url: String,
        val rangeLength: Long? = null,
        val rangeOffset: Long? = null,
        val key: HlsEncryptionKey? = null,
        val mediaSequence: Long = 0L
    )

    data class HlsMediaPlaylist(
        val isFmp4: Boolean,
        val initSegment: HlsSegmentSpec? = null,
        val segments: List<HlsSegmentSpec>,
        val audioPlaylistUrl: String? = null,
        val hasUnsupportedDrm: Boolean = false
    )

    /**
     * Parses a master or media HLS playlist supporting:
     * - fMP4 / CMAF (`.m4s` + `#EXT-X-MAP` initialization segment)
     * - Separate `#EXT-X-MEDIA:TYPE=AUDIO` renditions (e.g. X/Twitter `video.twimg.com`)
     * - `#EXT-X-BYTERANGE` sub-range segments
     * - `#EXT-X-KEY` (`AES-128` + sequence-based or explicit IV)
     * - Standard MPEG-TS (`.ts`) streams
     */
    fun fetchHlsMediaPlaylist(
        playlistUrl: String,
        referer: String? = null,
        explicitAudioUrl: String? = null
    ): HlsMediaPlaylist {
        val body = executeGetWithFallback(playlistUrl, referer).use { resp ->
            if (!resp.isSuccessful) error("خطای سرور HLS: HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val drmUnsupported = lines.any {
            it.startsWith("#EXT-X-KEY") &&
                (it.contains("SAMPLE-AES", true) || it.contains("widevine", true) || it.contains("fairplay", true))
        }
        if (drmUnsupported) {
            return HlsMediaPlaylist(
                isFmp4 = false,
                initSegment = null,
                segments = emptyList(),
                audioPlaylistUrl = null,
                hasUnsupportedDrm = true
            )
        }

        // If this is still a master playlist, pick the best video variant AND its matching audio rendition
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF:") }) {
            val audioGroups = parseAudioRenditions(playlistUrl, lines)
            var bestVariantUrl: String? = null
            var bestAudioUrl: String? = explicitAudioUrl
            var bestScore = -1L

            var idx = 0
            while (idx < lines.size) {
                val line = lines[idx]
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val attrs = line.removePrefix("#EXT-X-STREAM-INF:")
                    val nextUrl = lines.drop(idx + 1).firstOrNull { !it.startsWith("#") }
                    if (nextUrl != null) {
                        val bw = extractLongAttr(attrs, "AVERAGE-BANDWIDTH").takeIf { it > 0L }
                            ?: extractLongAttr(attrs, "BANDWIDTH")
                        val h = extractStringAttr(attrs, "RESOLUTION")?.substringAfter("x", "")?.toLongOrNull() ?: 0L
                        val score = h * 100_000_000L + bw
                        if (score > bestScore) {
                            bestScore = score
                            bestVariantUrl = resolveUrl(playlistUrl, nextUrl)
                            val audioGrp = extractStringAttr(attrs, "AUDIO")
                            bestAudioUrl = explicitAudioUrl
                                ?: audioGrp?.let { audioGroups[it]?.uri }
                                ?: audioGroups.values.maxByOrNull { it.score }?.uri
                        }
                    }
                }
                idx++
            }
            if (bestVariantUrl != null) {
                return fetchHlsMediaPlaylist(bestVariantUrl, referer, bestAudioUrl)
            }
        }

        // Parse media playlist tags
        var mediaSeq = 0L
        var currentKey: HlsEncryptionKey? = null
        var initSegment: HlsSegmentSpec? = null
        var pendingRangeLen: Long? = null
        var pendingRangeOffset: Long? = null
        var runningOffset = 0L
        val segments = mutableListOf<HlsSegmentSpec>()

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.removePrefix("#EXT-X-MEDIA-SEQUENCE:").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = line.removePrefix("#EXT-X-KEY:")
                    val method = extractStringAttr(attrs, "METHOD")?.uppercase(Locale.US) ?: "NONE"
                    if (method == "NONE") {
                        currentKey = null
                    } else {
                        val rawUri = extractStringAttr(attrs, "URI")
                        val iv = extractStringAttr(attrs, "IV")
                        currentKey = HlsEncryptionKey(
                            method = method,
                            uri = rawUri?.let { resolveUrl(playlistUrl, it) },
                            ivHex = iv
                        )
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = line.removePrefix("#EXT-X-MAP:")
                    val rawUri = extractStringAttr(attrs, "URI")
                    if (!rawUri.isNullOrBlank()) {
                        val br = extractStringAttr(attrs, "BYTERANGE")
                        val len = br?.substringBefore("@")?.toLongOrNull()
                        val off = br?.substringAfter("@", "")?.takeIf { it.isNotBlank() }?.toLongOrNull()
                        initSegment = HlsSegmentSpec(
                            url = resolveUrl(playlistUrl, rawUri),
                            rangeLength = len,
                            rangeOffset = off ?: if (len != null) 0L else null,
                            key = currentKey,
                            mediaSequence = mediaSeq
                        )
                    }
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val spec = line.removePrefix("#EXT-X-BYTERANGE:").trim()
                    pendingRangeLen = spec.substringBefore("@").toLongOrNull()
                    pendingRangeOffset = spec.substringAfter("@", "")
                        .takeIf { it.isNotBlank() }?.toLongOrNull() ?: runningOffset
                    if (pendingRangeLen != null) {
                        runningOffset = pendingRangeOffset + pendingRangeLen
                    }
                }
                !line.startsWith("#") -> {
                    val resolved = resolveUrl(playlistUrl, line)
                    segments += HlsSegmentSpec(
                        url = resolved,
                        rangeLength = pendingRangeLen,
                        rangeOffset = pendingRangeOffset,
                        key = currentKey,
                        mediaSequence = mediaSeq + segments.size
                    )
                    pendingRangeLen = null
                    pendingRangeOffset = null
                }
            }
        }

        val isFmp4 = initSegment != null || segments.any { seg ->
            val p = seg.url.lowercase(Locale.US).substringBefore('?')
            p.endsWith(".m4s") || p.endsWith(".mp4") || p.endsWith(".cmfv") || p.endsWith(".cmfa")
        }

        return HlsMediaPlaylist(
            isFmp4 = isFmp4,
            initSegment = initSegment,
            segments = segments,
            audioPlaylistUrl = explicitAudioUrl,
            hasUnsupportedDrm = false
        )
    }

    /** Convenience wrapper returning flat segment URLs. */
    fun fetchHlsSegments(playlistUrl: String, referer: String? = null): List<String> =
        fetchHlsMediaPlaylist(playlistUrl, referer).segments.map { it.url }

    private fun extractStringAttr(attrs: String, key: String): String? {
        val pattern = Regex("""$key=("([^"]+)"|([^,]+))""", RegexOption.IGNORE_CASE)
        val match = pattern.find(attrs) ?: return null
        return match.groupValues[2].ifBlank { match.groupValues[3] }.trim().ifBlank { null }
    }

    private fun extractLongAttr(attrs: String, key: String): Long {
        return extractStringAttr(attrs, key)?.toLongOrNull() ?: 0L
    }

    fun resolveUrl(base: String, relative: String): String {
        return try {
            URL(URL(base), relative).toString()
        } catch (_: Exception) {
            relative
        }
    }

    private fun resolutionForHeight(height: Int): String = when {
        height >= 2160 -> "3840×2160"
        height >= 1440 -> "2560×1440"
        height >= 1080 -> "1920×1080"
        height >= 720 -> "1280×720"
        height >= 480 -> "854×480"
        height >= 360 -> "640×360"
        height >= 240 -> "426×240"
        else -> "Auto"
    }

    private fun titleFromUrl(url: String, fallback: String): String {
        return try {
            val seg = Uri.parse(url).lastPathSegment?.substringBeforeLast('.')
            if (!seg.isNullOrBlank() && seg.length > 2) {
                seg.replace('_', ' ').replace('-', ' ')
            } else fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
