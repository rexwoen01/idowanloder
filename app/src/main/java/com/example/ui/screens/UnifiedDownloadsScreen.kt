package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.DownloadEntity
import com.example.data.model.AdmCategory
import com.example.data.model.AppLanguage
import com.example.data.model.DownloadStatus
import com.example.ui.AdmViewModel

/**
 * Lightweight UI wrapper unifying Video downloads ([DownloadEntity]) and multi-threaded
 * File downloads ([AdmDownloadEntity]) into ONE single queue/finished list with zero DB changes.
 */
internal sealed interface UnifiedDownloadItem {
    val key: String
    val title: String
    val url: String
    val status: String
    val isCompleted: Boolean
    val isFailed: Boolean
    val isRunning: Boolean
    val totalBytes: Long
    val downloadedBytes: Long
    val timestampMs: Long
    val sortOrderMs: Long
    val category: AdmCategory

    data class Video(val entity: DownloadEntity) : UnifiedDownloadItem {
        override val key: String get() = "v_${entity.id}"
        override val title: String get() = entity.title
        override val url: String get() = entity.sourceUrl
        override val status: String get() = entity.status
        override val isCompleted: Boolean get() = entity.status == DownloadStatus.COMPLETED.name
        override val isFailed: Boolean
            get() = entity.status == DownloadStatus.FAILED.name || entity.status == DownloadStatus.CANCELLED.name
        override val isRunning: Boolean
            get() = entity.status == DownloadStatus.DOWNLOADING.name || entity.status == DownloadStatus.PENDING.name
        override val totalBytes: Long get() = entity.totalBytes
        override val downloadedBytes: Long get() = entity.downloadedBytes
        override val timestampMs: Long get() = entity.createdAt
        override val sortOrderMs: Long get() = entity.createdAt
        override val category: AdmCategory get() = AdmCategory.VIDEO
    }

    data class File(val entity: AdmDownloadEntity) : UnifiedDownloadItem {
        override val key: String get() = "f_${entity.id}"
        override val title: String get() = entity.fileName
        override val url: String get() = entity.url
        override val status: String get() = entity.status
        override val isCompleted: Boolean get() = entity.status == DownloadStatus.COMPLETED.name
        override val isFailed: Boolean get() = entity.status == DownloadStatus.FAILED.name
        override val isRunning: Boolean
            get() = entity.status == DownloadStatus.DOWNLOADING.name || entity.status == DownloadStatus.PENDING.name
        override val totalBytes: Long get() = entity.totalBytes
        override val downloadedBytes: Long get() = entity.downloadedBytes
        override val timestampMs: Long get() = entity.completedAt.takeIf { it > 0L } ?: entity.createdAt
        override val sortOrderMs: Long get() = entity.queueOrder
        override val category: AdmCategory
            get() {
                val parsed = runCatching { AdmCategory.valueOf(entity.category) }.getOrDefault(AdmCategory.OTHERS)
                return if (parsed == AdmCategory.ALL || parsed == AdmCategory.OTHERS) {
                    AdmCategory.detect(entity.fileName, entity.mimeType)
                } else {
                    parsed
                }
            }
    }
}

/**
 * Single unified Downloads screen combining ALL Video downloads and ALL multi-threaded File
 * downloads into one seamless Queue / Finished list with ultra-compact cards.
 */
@Composable
fun UnifiedDownloadsScreen(
    isTabVisible: Boolean,
    videoDownloads: List<DownloadEntity>,
    onOpenVideo: (DownloadEntity) -> Unit,
    onPauseVideo: (DownloadEntity) -> Unit,
    onResumeVideo: (DownloadEntity) -> Unit,
    onCancelVideo: (DownloadEntity) -> Unit,
    onRetryVideo: (DownloadEntity) -> Unit,
    onDeleteVideo: (DownloadEntity) -> Unit,
    onCopyUrl: (String) -> Unit,
    onPauseAllVideos: () -> Unit,
    onResumeAllVideos: () -> Unit,
    onClearFailedVideos: () -> Unit,
    onClearCompletedVideos: () -> Unit,
    onClearAllVideos: () -> Unit,
    appLanguage: AppLanguage,
    videoAssistantEnabled: Boolean,
    onLaunchVideoAssistant: (DownloadEntity?, VideoAssistantMode) -> Unit,
    admViewModel: AdmViewModel,
    onOpenBrowser: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    bottomContentPadding: Dp
) {
    AdmDownloadScreen(
        admViewModel = admViewModel,
        videoDownloads = videoDownloads,
        onOpenVideo = onOpenVideo,
        onPauseVideo = onPauseVideo,
        onResumeVideo = onResumeVideo,
        onCancelVideo = onCancelVideo,
        onRetryVideo = onRetryVideo,
        onDeleteVideo = onDeleteVideo,
        onCopyUrl = onCopyUrl,
        onPauseAllVideos = onPauseAllVideos,
        onResumeAllVideos = onResumeAllVideos,
        onClearFailedVideos = onClearFailedVideos,
        onClearCompletedVideos = onClearCompletedVideos,
        onClearAllVideos = onClearAllVideos,
        videoAssistantEnabled = videoAssistantEnabled,
        onLaunchVideoAssistant = onLaunchVideoAssistant,
        language = appLanguage,
        onOpenBrowser = onOpenBrowser,
        onOpenUrlInBrowser = onOpenUrlInBrowser,
        onOpenGeneralSettings = onOpenGeneralSettings,
        onShowMessage = onShowMessage,
        isVisible = isTabVisible,
        embeddedInUnifiedHub = false,
        bottomContentPadding = bottomContentPadding
    )
}
