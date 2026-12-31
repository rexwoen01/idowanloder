package com.example.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.extractor.MediaSniffer
import com.example.data.model.FormatUtils
import com.example.data.model.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Represents a single playable video/stream quality variant inside Video Assistant.
 */
data class VideoQualityVariant(
    val id: String,
    val label: String,
    val url: String,
    val height: Int = 0,
    val bitrateBps: Long = 0L,
    val isHls: Boolean = false,
    val audioUrl: String? = null
) {
    val shortLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height > 0 -> "${height}p"
            label.isNotBlank() -> label.substringBefore(" (").trim()
            else -> "HD"
        }

    val effectiveBitrateBps: Long
        get() = if (bitrateBps > 0L) bitrateBps else FormatUtils.referenceBitrateForHeight(height)
}

/**
 * Estimated internet throughput and transport info used for Auto quality selection.
 */
data class NetworkSpeedProfile(
    val estimatedKbps: Int,
    val transportLabel: String,
    val speedText: String
)

data class QualityDiscoveryResult(
    val variants: List<VideoQualityVariant>,
    val measuredThroughputKbps: Int
)

private val qualityHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

private val attrRegexCache = mutableMapOf<String, Pattern>()

private fun extractHlsAttrString(attrs: String, name: String): String? {
    val pattern = synchronized(attrRegexCache) {
        attrRegexCache.getOrPut(name) {
            Pattern.compile("""(?:^|,)\s*$name=("([^"]*)"|([^,]*))""")
        }
    }
    val matcher = pattern.matcher(attrs)
    if (!matcher.find()) return null
    return matcher.group(2) ?: matcher.group(3)
}

private fun extractHlsAttrLong(attrs: String, name: String): Long {
    return extractHlsAttrString(attrs, name)?.trim()?.toLongOrNull() ?: 0L
}

private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
    return runCatching {
        URL(URL(baseUrl), relative).toString()
    }.getOrDefault(relative)
}

fun formatQualityLabel(height: Int, explicitLabel: String = "", bitrateBps: Long = 0L): String {
    val cleaned = explicitLabel.trim()
    return when {
        cleaned.isNotBlank() &&
            !cleaned.equals("auto", true) &&
            !cleaned.equals("unknown", true) &&
            !cleaned.equals("video", true) &&
            !cleaned.equals("stream", true) -> cleaned
        height >= 2160 -> "2160p (4K)"
        height >= 1440 -> "1440p (2K)"
        height >= 1080 -> "1080p (Full HD)"
        height >= 720 -> "720p (HD)"
        height >= 480 -> "480p (SD)"
        height > 0 -> "${height}p"
        bitrateBps > 0L -> FormatUtils.formatBitrate(bitrateBps)
        else -> "Standard"
    }
}

const val DEFAULT_STREAM_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private fun originOf(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val u = URL(url)
        if (u.protocol.startsWith("http", true) && u.host.isNotBlank()) "${u.protocol}://${u.host}" else null
    }.getOrNull()
}

fun qualityHeadersForUrl(url: String, baseHeaders: Map<String, String>): Map<String, String> {
    val ua = baseHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        ?.takeIf { it.isNotBlank() } ?: DEFAULT_STREAM_UA
    val lower = url.lowercase(Locale.US)
    if (lower.contains("twimg.com")) {
        return mapOf(
            "User-Agent" to ua,
            "Referer" to "https://x.com/",
            "Origin" to "https://x.com",
            "Accept" to "*/*"
        )
    }
    return buildMap {
        baseHeaders.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) }
        if (keys.none { it.equals("User-Agent", ignoreCase = true) }) put("User-Agent", ua)
        if (keys.none { it.equals("Accept", ignoreCase = true) }) put("Accept", "*/*")
        val ref = entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
        if (!ref.isNullOrBlank() && keys.none { it.equals("Origin", ignoreCase = true) }) {
            originOf(ref)?.let { put("Origin", it) }
        }
    }
}

fun VideoQualityOption.toAssistantVariant(): VideoQualityVariant? {
    val cleanUrl = url.trim()
    if (isAudioOnly) return null
    if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return null
    val inferredHeight = if (height > 0) height else FormatUtils.guessQualityLabelFromUrl(cleanUrl).second
    val finalLabel = formatQualityLabel(inferredHeight, label, bitrateBps)
    return VideoQualityVariant(
        id = cleanUrl,
        label = finalLabel,
        url = cleanUrl,
        height = inferredHeight,
        bitrateBps = bitrateBps,
        isHls = isHlsPlaylist || MediaSniffer.isHlsUrl(cleanUrl),
        audioUrl = audioUrl?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    )
}

/**
 * Estimates current usable download bandwidth using Android's NetworkCapabilities
 * blended with any real HTTP probe throughput captured during playlist discovery.
 */
fun measureNetworkSpeed(
    context: Context,
    measuredThroughputKbps: Int = 0
): NetworkSpeedProfile {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val activeNetwork = cm?.activeNetwork
    val caps = activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }

    val transport = when {
        caps == null -> "Offline"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Network"
    }

    val reportedKbps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 } ?: 0
    val effectiveKbps = when {
        measuredThroughputKbps > 0 && reportedKbps > 0 ->
            minOf(reportedKbps, (measuredThroughputKbps * 1.15f).toInt()).coerceAtLeast(350)
        measuredThroughputKbps > 0 -> measuredThroughputKbps.coerceAtLeast(350)
        reportedKbps > 0 -> reportedKbps
        caps == null -> 0
        else -> 3_500
    }

    val speedText = when {
        effectiveKbps <= 0 -> "—"
        effectiveKbps >= 1000 -> String.format(Locale.US, "%.1f Mbps", effectiveKbps / 1000f)
        else -> "$effectiveKbps Kbps"
    }

    return NetworkSpeedProfile(
        estimatedKbps = effectiveKbps,
        transportLabel = transport,
        speedText = speedText
    )
}

/**
 * Picks the highest quality variant that fits comfortably within ~70% of the
 * estimated download bandwidth to prevent buffering stalls.
 */
fun selectAutoQualityVariant(
    variants: List<VideoQualityVariant>,
    estimatedKbps: Int
): VideoQualityVariant? {
    if (variants.isEmpty()) return null
    if (variants.size == 1) return variants.first()

    val sortedAsc = variants.sortedWith(
        compareBy<VideoQualityVariant> { it.effectiveBitrateBps }.thenBy { it.height }
    )
    if (estimatedKbps <= 0) {
        return sortedAsc.firstOrNull { it.height in 360..480 } ?: sortedAsc.first()
    }
    val safeBudgetBps = (estimatedKbps.toLong() * 1000L * 70L) / 100L
    return sortedAsc.lastOrNull { it.effectiveBitrateBps <= safeBudgetBps } ?: sortedAsc.first()
}

/**
 * Expands any HLS master `.m3u8` playlists linked to [media] and merges them with
 * qualities already captured from the webpage into a clean, deduplicated list ordered
 * from highest resolution to lowest.
 */
suspend fun discoverAllQualityVariants(media: VideoAssistantMedia): QualityDiscoveryResult =
    withContext(Dispatchers.IO) {
        val rawMap = LinkedHashMap<String, VideoQualityVariant>()

        // Seed with qualities already collected from the browser page
        media.qualities.forEach { q ->
            val u = q.url.trim()
            if (u.startsWith("http://", true) || u.startsWith("https://", true)) {
                rawMap[u] = q
            }
        }

        // Ensure the currently playing URI is always present as a baseline candidate
        val activeUrl = media.uriString.trim()
        if (activeUrl.startsWith("http://", true) || activeUrl.startsWith("https://", true)) {
            if (!rawMap.containsKey(activeUrl)) {
                val guessed = FormatUtils.guessQualityLabelFromUrl(activeUrl)
                val h = guessed.second
                rawMap[activeUrl] = VideoQualityVariant(
                    id = activeUrl,
                    label = formatQualityLabel(h, guessed.first, 0L),
                    url = activeUrl,
                    height = h,
                    bitrateBps = FormatUtils.referenceBitrateForHeight(h),
                    isHls = MediaSniffer.isHlsUrl(activeUrl)
                )
            }
        }

        // Identify HLS playlists that could be master manifests containing multiple resolutions
        val hlsCandidates = rawMap.values
            .filter { it.isHls || MediaSniffer.isHlsUrl(it.url) }
            .sortedByDescending { v ->
                val l = v.url.lowercase(Locale.US)
                var score = 0
                if (l.contains("master") || l.contains("playlist") || l.contains("index")) score += 4
                if (v.url == activeUrl) score += 2
                if (v.height == 0) score += 3 // master playlists usually have unknown height
                score
            }
            .take(3)

        val expandedParents = mutableSetOf<String>()
        var measuredThroughputKbps = 0

        for (candidate in hlsCandidates) {
            val headers = qualityHeadersForUrl(candidate.url, media.headers)
            val requestBuilder = Request.Builder().url(candidate.url).get()
            headers.forEach { (k, v) -> requestBuilder.header(k, v) }

            runCatching {
                val startNs = System.nanoTime()
                qualityHttpClient.newCall(requestBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body ?: return@use
                    val bytes = body.bytes()
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    if (bytes.size >= 4096) {
                        val kbps = ((bytes.size.toLong() * 8L) / elapsedMs).toInt()
                        if (kbps in 100..250_000) {
                            measuredThroughputKbps = maxOf(measuredThroughputKbps, kbps)
                        }
                    }
                    val text = bytes.toString(Charsets.UTF_8)
                    if (!text.contains("#EXT-X-STREAM-INF", ignoreCase = true)) return@use

                    val parsedChildren = parseHlsMasterVariants(candidate.url, text)
                    if (parsedChildren.isNotEmpty()) {
                        expandedParents += candidate.url
                        parsedChildren.forEach { child ->
                            val existing = rawMap[child.url]
                            if (existing == null || child.height > existing.height || child.bitrateBps > existing.bitrateBps || (existing.audioUrl.isNullOrBlank() && !child.audioUrl.isNullOrBlank())) {
                                rawMap[child.url] = child
                            }
                        }
                    }
                }
            }
        }

        // Remove parent master manifests once expanded into concrete resolution options
        val filtered = rawMap.values.filterNot { it.url in expandedParents }

        // Deduplicate by resolution height (keeping highest bitrate stream per height)
        val byKey = LinkedHashMap<String, VideoQualityVariant>()
        filtered.sortedWith(
            compareByDescending<VideoQualityVariant> { it.height }
                .thenByDescending { it.bitrateBps }
        ).forEach { variant ->
            val dedupKey = if (variant.height > 0) "h_${variant.height}" else variant.url
            val existing = byKey[dedupKey]
            if (existing == null) {
                byKey[dedupKey] = variant
            }
        }

        val finalList = byKey.values.sortedWith(
            compareByDescending<VideoQualityVariant> { it.height }
                .thenByDescending { it.bitrateBps }
        )

        QualityDiscoveryResult(
            variants = finalList,
            measuredThroughputKbps = measuredThroughputKbps
        )
    }

private fun parseHlsMasterVariants(playlistUrl: String, content: String): List<VideoQualityVariant> {
    val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val audioGroups = mutableMapOf<String, String>()
    var fallbackAudio: String? = null
    lines.forEach { line ->
        if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) {
            val attrs = line.substringAfter(":")
            val type = extractHlsAttrString(attrs, "TYPE").orEmpty()
            if (type.equals("AUDIO", ignoreCase = true)) {
                val groupId = extractHlsAttrString(attrs, "GROUP-ID").orEmpty()
                val uri = extractHlsAttrString(attrs, "URI")?.takeIf { it.isNotBlank() }
                if (uri != null) {
                    val absUri = resolveRelativeUrl(playlistUrl, uri)
                    if (groupId.isNotBlank() && (!audioGroups.containsKey(groupId) || extractHlsAttrString(attrs, "DEFAULT").equals("YES", true))) {
                        audioGroups[groupId] = absUri
                    }
                    if (fallbackAudio == null || extractHlsAttrString(attrs, "DEFAULT").equals("YES", true)) {
                        fallbackAudio = absUri
                    }
                }
            }
        }
    }

    val out = mutableListOf<VideoQualityVariant>()
    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx]
        if (line.startsWith("#EXT-X-STREAM-INF:")) {
            val attrs = line.removePrefix("#EXT-X-STREAM-INF:")
            val nextUrlLine = lines.drop(idx + 1).firstOrNull { !it.startsWith("#") }
            if (nextUrlLine != null) {
                val resolvedUrl = resolveRelativeUrl(playlistUrl, nextUrlLine)
                val avgBw = extractHlsAttrLong(attrs, "AVERAGE-BANDWIDTH")
                val bw = extractHlsAttrLong(attrs, "BANDWIDTH")
                val bitrate = if (avgBw > 0L) avgBw else bw
                val resolution = extractHlsAttrString(attrs, "RESOLUTION").orEmpty()
                val height = resolution.substringAfter("x", "").substringBefore(" ").toIntOrNull()
                    ?: FormatUtils.guessQualityLabelFromUrl(resolvedUrl).second
                val nameAttr = extractHlsAttrString(attrs, "NAME").orEmpty()
                val audioGroup = extractHlsAttrString(attrs, "AUDIO")
                val matchedAudio = audioGroup?.let { audioGroups[it] } ?: fallbackAudio
                val label = formatQualityLabel(height, nameAttr, bitrate)
                out += VideoQualityVariant(
                    id = resolvedUrl,
                    label = label,
                    url = resolvedUrl,
                    height = height,
                    bitrateBps = bitrate,
                    isHls = true,
                    audioUrl = matchedAudio
                )
            }
        }
        idx++
    }
    return out
}
