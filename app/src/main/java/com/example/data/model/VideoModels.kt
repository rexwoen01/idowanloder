package com.example.data.model

import java.util.UUID

enum class StreamSourceType(val labelFa: String) {
    DIRECT("مستقیم"),
    HLS("HLS / M3U8"),
    DASH("DASH / MPD"),
    EMBEDDED("تگ ویدیو")
}

enum class VideoCodec(val labelFa: String, val bitrateMultiplier: Double) {
    H264("H.264", 1.0),
    H265("H.265 / HEVC", 0.62)
}

enum class SaveLocationMode(val labelFa: String) {
    DOWNLOADS("پوشه Downloads"),
    MOVIES("پوشه Movies"),
    CUSTOM_SAF("پوشه سفارشی")
}

enum class DownloadStatus(val labelFa: String) {
    PENDING("در صف انتظار"),
    DOWNLOADING("در حال دانلود"),
    PAUSED("متوقف‌شده"),
    COMPLETED("تکمیل شده"),
    FAILED("ناموفق"),
    CANCELLED("لغو شده")
}

/**
 * Represents one downloadable quality variant of a detected video.
 * When [isRealStream] is true, [url] is an actual extracted media stream URL.
 * When [isEstimated] is true, [sizeBytes] is approximated from bitrate × duration.
 */
data class VideoQualityOption(
    val id: String = UUID.randomUUID().toString(),
    val label: String,              // e.g. "1080p", "720p", "480p", "2160p"
    val resolution: String,         // e.g. "1920×1080"
    val height: Int,                // e.g. 1080
    val url: String,
    val format: String = "mp4",     // "mp4", "m3u8", "webm"
    val bitrateBps: Long = 0L,      // real or reference bps
    val fps: Int = 30,
    val codec: String = "H.264",
    val sizeBytes: Long? = null,    // exact Content-Length or estimated bytes
    val isExactSize: Boolean = false,
    val isHlsPlaylist: Boolean = false,
    val isAudioOnly: Boolean = false,
    val audioUrl: String? = null,
    val isFmp4: Boolean = false
)

/**
 * Represents a video discovered on a website or entered directly by the user.
 */
data class DetectedVideo(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val pageUrl: String,
    val hostDomain: String,
    val posterUrl: String? = null,
    val durationSeconds: Long? = null,
    val sourceType: StreamSourceType = StreamSourceType.DIRECT,
    val primaryUrl: String,
    val qualities: List<VideoQualityOption> = emptyList(),
    val detectedAt: Long = System.currentTimeMillis(),
    val isDrmHint: Boolean = false
)

/**
 * Persisted settings powering both the Liquid Glass UI and the download engine.
 */
data class GlassSettings(
    val themePresetId: String = "sapphire",
    val useCustomHue: Boolean = false,
    val customHue: Float = 200f,
    val isDarkMode: Boolean = true,
    val glassOpacity: Float = 0.24f,
    val glowIntensity: Float = 0.50f,
    val saveLocationMode: SaveLocationMode = SaveLocationMode.DOWNLOADS,
    val customFolderUri: String? = null,
    val customFolderName: String? = null,
    val subfolderName: String = "idowanloder",
    val autoCategorize: Boolean = true,
    val wifiOnly: Boolean = false,
    val autoDetectClipboard: Boolean = true,
    val enableNotifications: Boolean = true,
    val defaultCodec: VideoCodec = VideoCodec.H264,
    val appLanguage: AppLanguage = AppLanguage.FA,
    val hasSelectedLanguage: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val adBlockerEnabled: Boolean = true,
    val turboDownloadEnabled: Boolean = true,
    val videoAssistantEnabled: Boolean = false,
    val updateFeedUrl: String = DEFAULT_UPDATE_FEED_URL
)

const val DEFAULT_UPDATE_FEED_URL = "https://github.com/rexwoen01/idowanloder/releases"

/**
 * Computed row for the variable-quality size estimator table.
 */
data class QualitySizeEstimate(
    val label: String,
    val resolution: String,
    val height: Int,
    val bitrateMbps: Double,
    val estimatedBytes: Long,
    val badge: String
)

enum class AppTab {
    BROWSER,
    DOWNLOADS,
    SETTINGS
}

enum class DownloadFilter(val labelFa: String) {
    ALL("همه"),
    ACTIVE("در حال دانلود"),
    COMPLETED("تکمیل‌شده"),
    FAILED("ناموفق")
}
