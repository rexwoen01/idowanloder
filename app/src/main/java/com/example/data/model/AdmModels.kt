package com.example.data.model

import android.os.Environment
import android.os.StatFs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AdmCategory(val folderName: String) {
    ALL(""),
    OTHERS("Others"),
    ARCHIVES("Archives"),
    PROGRAMS("Programs"),
    VIDEO("Video"),
    MUSIC("Music"),
    IMAGES("Images"),
    DOCUMENTS("Documents");

    fun displayName(language: AppLanguage): String = when (language) {
        AppLanguage.FA -> when (this) {
            ALL -> "همه"
            VIDEO -> "ویدیو"
            MUSIC -> "صوت و موزیک"
            DOCUMENTS -> "اسناد"
            IMAGES -> "تصاویر"
            ARCHIVES -> "فشرده"
            PROGRAMS -> "برنامه‌ها"
            OTHERS -> "سایر"
        }
        AppLanguage.EN -> when (this) {
            ALL -> "All"
            VIDEO -> "Video"
            MUSIC -> "Music"
            DOCUMENTS -> "Documents"
            IMAGES -> "Images"
            ARCHIVES -> "Archives"
            PROGRAMS -> "Programs"
            OTHERS -> "Others"
        }
        AppLanguage.RU -> when (this) {
            ALL -> "Все"
            VIDEO -> "Видео"
            MUSIC -> "Музыка"
            DOCUMENTS -> "Документы"
            IMAGES -> "Изображения"
            ARCHIVES -> "Архивы"
            PROGRAMS -> "Программы"
            OTHERS -> "Другое"
        }
        AppLanguage.TR -> when (this) {
            ALL -> "Tümü"
            VIDEO -> "Video"
            MUSIC -> "Müzik"
            DOCUMENTS -> "Belgeler"
            IMAGES -> "Görseller"
            ARCHIVES -> "Arşivler"
            PROGRAMS -> "Programlar"
            OTHERS -> "Diğer"
        }
    }

    companion object {
        val selectableCategories: List<AdmCategory> = listOf(
            ARCHIVES, PROGRAMS, VIDEO, MUSIC, IMAGES, DOCUMENTS, OTHERS
        )

        fun detect(fileName: String, mimeType: String? = null): AdmCategory {
            val cleanName = fileName.substringBefore('#').substringBefore('?').lowercase(Locale.US)
            val ext = cleanName.substringAfterLast('.', "")
            val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            return when {
                ext in setOf(
                    "zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2",
                    "xz", "txz", "zst", "lz4", "iso", "img", "cab", "ace", "arj"
                ) ||
                    mime.contains("zip") || mime.contains("rar") || mime.contains("7z") ||
                    mime.contains("archive") || mime.contains("compressed") ||
                    mime.contains("gzip") || mime.contains("x-tar") -> ARCHIVES

                ext in setOf(
                    "apk", "xapk", "apks", "apkm", "obb", "exe", "msi", "msix",
                    "dmg", "pkg", "deb", "rpm", "appimage", "jar", "sh", "bat", "ps1", "bin"
                ) ||
                    mime.contains("android.package") || mime.contains("x-msdownload") ||
                    mime.contains("x-executable") || mime.contains("java-archive") ||
                    mime.contains("x-deb") || mime.contains("x-rpm") -> PROGRAMS

                ext in setOf(
                    "mp4", "mkv", "avi", "mov", "webm", "flv", "f4v", "wmv",
                    "m4v", "ts", "m2ts", "mts", "3gp", "3g2", "ogv", "vob",
                    "mpg", "mpeg", "rmvb", "m3u8", "mpd"
                ) ||
                    mime.startsWith("video/") -> VIDEO

                ext in setOf(
                    "mp3", "flac", "wav", "m4a", "aac", "ogg", "oga", "opus",
                    "wma", "alac", "aiff", "amr", "mid", "midi", "ape", "wv"
                ) ||
                    mime.startsWith("audio/") -> MUSIC

                ext in setOf(
                    "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg",
                    "heic", "heif", "avif", "tif", "tiff", "ico", "psd", "raw", "dng"
                ) ||
                    mime.startsWith("image/") -> IMAGES

                ext in setOf(
                    "pdf", "doc", "docx", "odt", "xls", "xlsx", "ods",
                    "ppt", "pptx", "odp", "txt", "csv", "tsv", "epub", "mobi",
                    "azw3", "djvu", "rtf", "md", "srt", "vtt", "ass", "sub",
                    "json", "xml", "yaml", "yml", "html", "htm", "log", "tex", "cbr", "cbz"
                ) ||
                    mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") ||
                    mime.contains("msword") || mime.contains("spreadsheet") ||
                    mime.contains("presentation") || mime.contains("epub") || mime.contains("rtf") -> DOCUMENTS

                else -> OTHERS
            }
        }

        fun relativeFolder(
            baseSubfolder: String,
            category: AdmCategory,
            autoCategorize: Boolean
        ): String {
            val safeBase = baseSubfolder
                .split('/')
                .map { seg -> seg.replace(Regex("[\\\\:*?\"<>|]+"), "").trim() }
                .filter { it.isNotBlank() && it != "." && it != ".." }
                .joinToString("/")
                .ifBlank { "idowanloder" }
            return if (autoCategorize && category != ALL && category.folderName.isNotBlank()) {
                "$safeBase/${category.folderName}"
            } else {
                safeBase
            }
        }
    }
}

enum class AdmViewTab {
    QUEUE,
    FINISHED,
    ALL
}

enum class AdmStatusFilter {
    ALL,
    FAILED,
    SUCCESSFUL
}

enum class AdmTimeFilter {
    ALL,
    TODAY,
    YESTERDAY,
    WEEK,
    MONTH,
    YEAR
}

enum class AdmSortOrder {
    ORDER_DATE,
    SIZE,
    NAME,
    TIME,
    TYPE
}

enum class AdmSortDirection {
    ASC,
    DESC
}

enum class AdmPostAction {
    NONE,
    NOTIFY_ONLY,
    OPEN_FILE
}

data class AdmSettings(
    val simultaneousDownloads: Int = 3,
    val threadsPerDownload: Int = 9,
    val speedLimitKbps: Int = 0, // 0 = unlimited
    val preallocateFile: Boolean = true,
    val autoResumeOnError: Boolean = true,
    val wifiOnly: Boolean = false,
    val stopOnLowBattery: Boolean = false,
    val lowBatteryPercent: Int = 15,
    val autoCategorize: Boolean = true,
    val enableSound: Boolean = true,
    val enableVibration: Boolean = true,
    val enableNotifications: Boolean = true,
    val autoPasteClipboard: Boolean = true,
    val defaultPostAction: AdmPostAction = AdmPostAction.NOTIFY_ONLY,
    val schedulerEnabled: Boolean = false,
    val scheduleStartTime: String = "02:00", // HH:mm
    val scheduleStopTime: String = "07:00",  // HH:mm
    val baseSubfolder: String = "idowanloder/ADM",
    val customFolderUri: String? = null,
    val customFolderName: String? = null
)

data class AdmProbeResult(
    val finalUrl: String,
    val fileName: String,
    val totalBytes: Long,
    val mimeType: String?,
    val supportsRange: Boolean,
    val category: AdmCategory
)

data class AdmLinkDraft(
    val existingId: Long? = null,
    val url: String = "",
    val fileName: String = "",
    val category: AdmCategory = AdmCategory.OTHERS,
    val totalBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val threads: Int = 9,
    val speedLimitKbps: Int = 0,
    val preallocate: Boolean = true,
    val userAgent: String = "",
    val referer: String = "",
    val scheduledTime: String = "", // optional HH:mm
    val postAction: AdmPostAction = AdmPostAction.NOTIFY_ONLY,
    val customFolderUri: String? = null,
    val isFromClipboard: Boolean = false
)

object AdmFormatters {

    fun sanitizeFileName(raw: String, fallback: String = "download.bin"): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]+"), "_")
            .trim()
            .trimStart('.')
            .take(140)
        return cleaned.ifBlank { fallback }
    }

    fun inferFileNameFromUrl(url: String): String {
        val withoutQuery = url.substringBefore('#').substringBefore('?')
        val last = withoutQuery.substringAfterLast('/', "").trim()
        val decoded = runCatching {
            java.net.URLDecoder.decode(last, "UTF-8")
        }.getOrDefault(last)
        return if (decoded.contains('.') && decoded.length in 3..140) {
            sanitizeFileName(decoded)
        } else if (decoded.isNotBlank()) {
            sanitizeFileName("${decoded}.bin")
        } else {
            "download_${System.currentTimeMillis() / 1000}.bin"
        }
    }

    fun isDirectFileUrl(url: String): Boolean {
        val path = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        val ext = path.substringAfterLast('.', "")
        return ext in setOf(
            "zip", "7z", "rar", "tar", "gz", "bz2", "xz", "iso", "img", "cab",
            "apk", "xapk", "apks", "obb", "exe", "msi", "dmg", "deb", "rpm", "appimage", "bin",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "epub", "rtf",
            "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma",
            "txt", "csv"
        )
    }

    fun mimeForFileName(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "apk", "apks", "xapk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "rar" -> "application/vnd.rar"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"
            "iso" -> "application/octet-stream"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pdf" -> "application/pdf"
            "txt", "md", "csv" -> "text/plain"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "epub" -> "application/epub+zip"
            else -> "*/*"
        }
    }

    fun getDeviceFreeBytes(): Long = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        stat.availableBlocksLong * stat.blockSizeLong
    }.getOrDefault(0L)

    fun formatCompactBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.2f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytesPerSec >= mb -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / mb)
            bytesPerSec >= kb -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / kb)
            else -> "$bytesPerSec B/s"
        }
    }

    fun formatClock(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatDateTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date(timestampMs))
    }

    fun extractDomain(url: String): String {
        return runCatching {
            android.net.Uri.parse(url).host?.removePrefix("www.").orEmpty().lowercase(Locale.US)
        }.getOrDefault("")
    }

    fun parseHourMinute(hhmm: String): Pair<Int, Int>? {
        val match = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$").matchEntire(hhmm.trim()) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        return h to m
    }
}
