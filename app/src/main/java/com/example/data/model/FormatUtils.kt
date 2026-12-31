package com.example.data.model

import android.net.Uri
import android.webkit.URLUtil
import java.util.Locale
import kotlin.math.roundToLong

object FormatUtils {

    /**
     * Standard reference H.264 video+audio bitrates (Mbps) used for variable quality size estimates.
     */
    private val referencePresets = listOf(
        Triple("4K 2160p", "3840×2160", 18.0 to 2160),
        Triple("2K 1440p", "2560×1440", 9.5 to 1440),
        Triple("Full HD 1080p", "1920×1080", 4.8 to 1080),
        Triple("HD 720p", "1280×720", 2.6 to 720),
        Triple("SD 480p", "854×480", 1.3 to 480),
        Triple("Low 360p", "640×360", 0.75 to 360),
        Triple("Data Saver 240p", "426×240", 0.42 to 240)
    )

    fun estimateSizesForDuration(
        durationSeconds: Long,
        codec: VideoCodec = VideoCodec.H264,
        customMultiplier: Double = 1.0
    ): List<QualitySizeEstimate> {
        val safeDuration = durationSeconds.coerceAtLeast(1L)
        return referencePresets.map { (label, resolution, bitrateAndHeight) ->
            val (baseMbps, height) = bitrateAndHeight
            val effectiveMbps = (baseMbps * codec.bitrateMultiplier * customMultiplier)
                .coerceAtLeast(0.15)
            val bytes = ((effectiveMbps * 1_000_000.0 / 8.0) * safeDuration).roundToLong()
            val badge = when {
                height >= 2160 -> "UHD"
                height >= 1440 -> "QHD"
                height >= 1080 -> "FHD"
                height >= 720 -> "HD"
                height >= 480 -> "SD"
                else -> "اقتصادی"
            }
            QualitySizeEstimate(
                label = label,
                resolution = resolution,
                height = height,
                bitrateMbps = effectiveMbps,
                estimatedBytes = bytes,
                badge = badge
            )
        }
    }

    fun estimateBytesFromBitrate(bitrateBps: Long, durationSeconds: Long?): Long? {
        if (bitrateBps <= 0L || durationSeconds == null || durationSeconds <= 0L) return null
        return ((bitrateBps / 8.0) * durationSeconds).roundToLong()
    }

    fun formatBytes(bytes: Long?, approximate: Boolean = false): String {
        if (bytes == null || bytes <= 0L) return "نامشخص"
        val prefix = if (approximate) "~ " else ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> prefix + String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> prefix + String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> prefix + String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$prefix$bytes B"
        }
    }

    fun formatBitrate(bps: Long): String {
        if (bps <= 0L) return ""
        val mbps = bps / 1_000_000.0
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            String.format(Locale.US, "%.0f Kbps", bps / 1_000.0)
        }
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return "نامشخص"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun extractHost(url: String): String {
        return try {
            Uri.parse(url).host?.removePrefix("www.") ?: "website"
        } catch (_: Exception) {
            "website"
        }
    }

    fun normalizePageKey(url: String): String {
        val clean = url.trim().substringBefore('#').trimEnd('/')
        if (clean.isBlank()) return ""
        return runCatching {
            val uri = Uri.parse(clean)
            val host = uri.host?.lowercase(Locale.US)
                ?.removePrefix("www.")
                ?.removePrefix("m.")
                ?.removePrefix("mobile.")
                .orEmpty()
            val path = uri.path?.trimEnd('/').orEmpty()
            val query = uri.encodedQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
            if (host.isNotBlank()) "$host$path$query" else clean.lowercase(Locale.US)
        }.getOrElse { clean.lowercase(Locale.US) }
    }

    fun matchesCurrentPage(videoPageUrl: String, activePageUrl: String): Boolean {
        if (activePageUrl.isBlank()) return false
        if (videoPageUrl.isBlank()) return true
        val normActive = normalizePageKey(activePageUrl)
        val normVideo = normalizePageKey(videoPageUrl)
        if (normActive == normVideo) return true
        val hasSpecificQuery = normActive.contains("viewkey=") ||
            normActive.contains("?v=") ||
            normActive.contains("&v=") ||
            normActive.contains("video_id=") ||
            normActive.contains("?id=") ||
            normActive.contains("&id=")
        if (!hasSpecificQuery && normActive.substringBefore('?') == normVideo.substringBefore('?')) {
            return true
        }
        return false
    }

    fun normalizeUserUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return null
        }
        return if (URLUtil.isHttpUrl(candidate) || URLUtil.isHttpsUrl(candidate)) candidate else null
    }

    /** Returns a normalized URL or a safe search URL when the user enters keywords. */
    fun normalizeUrlOrSearch(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        normalizeUserUrl(trimmed)?.let { return it }
        return "https://www.google.com/search?q=${Uri.encode(trimmed)}"
    }

    fun sanitizeFileName(rawTitle: String, qualityLabel: String, extension: String): String {
        val cleanExt = extension.lowercase(Locale.US).trimStart('.').ifBlank { "mp4" }
        val cleanTitle = rawTitle
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .take(55)
            .ifBlank { "glassvideo_${System.currentTimeMillis()}" }
        val cleanQuality = qualityLabel
            .replace(Regex("[^a-zA-Z0-9]+"), "")
            .ifBlank { "video" }
        return "${cleanTitle}_${cleanQuality}.${cleanExt}"
    }

    fun guessQualityLabelFromUrl(url: String): Pair<String, Int> {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains("2160") || lower.contains("4k") || lower.contains("uhd") -> "2160p (4K)" to 2160
            lower.contains("1440") || lower.contains("2k") || lower.contains("qhd") -> "1440p (2K)" to 1440
            lower.contains("1080") || lower.contains("fhd") -> "1080p (Full HD)" to 1080
            lower.contains("720") -> "720p (HD)" to 720
            lower.contains("480") -> "480p (SD)" to 480
            lower.contains("360") -> "360p" to 360
            lower.contains("240") -> "240p" to 240
            lower.contains("144") -> "144p" to 144
            else -> "" to 0
        }
    }

    private val genericQualityTokens = setOf(
        "hls", "hls auto", "hls (کیفیت اصلی)", "hls کیفیت اصلی",
        "اصل", "اصلی", "اصل (auto)", "اصلی (auto)", "کیفیت اصلی",
        "auto", "adaptive", "source", "original", "unknown", "og", "ld",
        "default", "main", "video", "hd", "sd", "fhd", "uhd", "qhd"
    )

    /**
     * Returns true when a quality option only carries a generic/stream-type label
     * such as "HLS", "HLS Auto", "اصل", "اصلی", or "Auto" without a real resolution.
     */
    fun isGenericQuality(option: VideoQualityOption): Boolean {
        val raw = option.label.trim().lowercase(Locale.US)
        val firstWord = raw.substringBefore(" ").substringBefore("(").trim()
        val hasResolutionInLabel = Regex("""\b(2160|1440|1080|720|540|480|360|240|144)p?\b""").containsMatchIn(raw)
        if (hasResolutionInLabel) return false
        if (option.height > 0 && raw !in genericQualityTokens && firstWord !in genericQualityTokens) {
            return false
        }
        return raw.isBlank() || raw in genericQualityTokens || firstWord in genericQualityTokens
    }

    /**
     * Clean, concise label for quality grid tiles and rows (e.g. "1080p", "720p", "480p").
     * Never returns "HLS" or "اصلی" / "اصل".
     */
    fun displayQualityLabel(option: VideoQualityOption): String {
        if (option.height > 0) return "${option.height}p"
        val resMatch = Regex("""\b(2160|1440|1080|720|540|480|360|240|144)p?\b""", RegexOption.IGNORE_CASE)
            .find(option.label)
        if (resMatch != null) return "${resMatch.groupValues[1]}p"
        val ext = option.format.uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != "M3U8" && it != "MPD" }
        return ext ?: "MP4"
    }

    /**
     * Filters out generic "HLS"/"اصلی"/"Auto" entries whenever real resolution options exist
     * and strictly deduplicates options by resolution (preferring entries with audio track,
     * exact size, MP4/direct format, H.264 compatibility, and higher bitrate).
     */
    fun cleanDisplayQualities(qualities: List<VideoQualityOption>): List<VideoQualityOption> {
        if (qualities.isEmpty()) return emptyList()
        val withoutTiny = qualities.filterNot { q ->
            q.sizeBytes != null && q.sizeBytes in 1L..1_499_999L
        }.ifEmpty { qualities }

        val nonGeneric = withoutTiny.filterNot { isGenericQuality(it) }
        val pool = if (nonGeneric.isNotEmpty()) nonGeneric else withoutTiny

        val deduped = pool
            .groupBy { q ->
                when {
                    q.height > 0 -> "h_${q.height}"
                    else -> "f_${q.format.lowercase(Locale.US)}_${displayQualityLabel(q)}"
                }
            }
            .values
            .map { group ->
                group.maxByOrNull { q ->
                    var score = 0L
                    if (!q.audioUrl.isNullOrBlank()) score += 100_000L
                    if (!q.isHlsPlaylist) score += 40_000L
                    if (q.isExactSize) score += 20_000L
                    if (q.codec.contains("264", ignoreCase = true)) score += 10_000L
                    if ((q.sizeBytes ?: 0L) > 0L) score += 5_000L
                    score + (q.bitrateBps / 1_000_000L).coerceAtMost(999L)
                } ?: group.first()
            }
            .map { q ->
                if (isGenericQuality(q) && q.height > 0) {
                    q.copy(label = "${q.height}p")
                } else {
                    q
                }
            }
            .sortedByDescending { q ->
                q.height.toLong() * 100_000_000L + (q.sizeBytes ?: q.bitrateBps)
            }

        // If every single candidate was generic (no real heights), keep only the single best one
        return if (nonGeneric.isEmpty() && deduped.size > 1) {
            listOf(deduped.first())
        } else {
            deduped
        }
    }

    fun referenceBitrateForHeight(height: Int): Long {
        return when {
            height >= 2160 -> 18_000_000L
            height >= 1440 -> 9_500_000L
            height >= 1080 -> 4_800_000L
            height >= 720 -> 2_600_000L
            height >= 480 -> 1_300_000L
            height >= 360 -> 750_000L
            else -> 1_800_000L
        }
    }

    fun displayFolderPath(
        settings: GlassSettings,
        fileName: String? = null,
        mimeType: String? = null
    ): String {
        val base = settings.subfolderName.trim().ifBlank { "idowanloder" }
        val category = if (!fileName.isNullOrBlank() || !mimeType.isNullOrBlank()) {
            AdmCategory.detect(fileName.orEmpty(), mimeType)
        } else {
            AdmCategory.ALL
        }
        val folder = AdmCategory.relativeFolder(base, category, settings.autoCategorize)
        return when (settings.saveLocationMode) {
            SaveLocationMode.DOWNLOADS -> "Downloads/$folder"
            SaveLocationMode.MOVIES -> if (category == AdmCategory.VIDEO || category == AdmCategory.ALL) {
                "Movies/$folder"
            } else {
                "Downloads/$folder"
            }
            SaveLocationMode.CUSTOM_SAF -> settings.customFolderName?.let { "$it/$folder" } ?: "Downloads/$folder"
        }
    }
}
