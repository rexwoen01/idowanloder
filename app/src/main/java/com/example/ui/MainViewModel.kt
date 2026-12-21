package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.download.VideoDownloadEngine
import com.example.data.extractor.MediaSniffer
import com.example.data.extractor.VideoAnalyzer
import com.example.data.updater.AppUpdateChecker
import com.example.data.updater.UpdateCheckResult
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserRepository
import com.example.data.local.BrowserTabEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadRepository
import com.example.data.local.RecentSiteEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppTab
import com.example.data.model.DetectedVideo
import com.example.data.model.DownloadFilter
import com.example.data.model.DownloadStatus
import com.example.data.model.FormatUtils
import com.example.data.model.GlassSettings
import com.example.data.model.SaveLocationMode
import com.example.data.model.VideoCodec
import com.example.data.model.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class TabFeedbackType { ADDED, DELETED, CLEARED }

data class TabFeedbackEvent(
    val type: TabFeedbackType,
    val label: String,
    val id: Long = System.nanoTime()
)

enum class BrowserNavCommand { BACK, FORWARD, HOME, REFRESH, SCAN_VIDEO }

data class BrowserLoadEvent(
    val tabId: Long,
    val url: String,
    val seq: Long = System.nanoTime()
)

sealed interface BrowserTabLifecycleEvent {
    data class Closed(val tabId: Long) : BrowserTabLifecycleEvent
    data object AllClosed : BrowserTabLifecycleEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsDataStore = SettingsDataStore(application)
    private val database = AppDatabase.getInstance(application)
    private val downloadRepository = DownloadRepository(database.downloadDao())
    private val browserRepository = BrowserRepository(
        database.browserTabDao(),
        database.bookmarkDao(),
        database.recentSiteDao()
    )
    val videoAnalyzer = VideoAnalyzer()
    val downloadEngine = VideoDownloadEngine(application, downloadRepository, videoAnalyzer)
    private val appUpdateChecker = AppUpdateChecker(videoAnalyzer.httpClient)

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    val settings: StateFlow<GlassSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GlassSettings())

    init {
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collect {
                _settingsLoaded.value = true
            }
        }
    }

    val downloads: StateFlow<List<DownloadEntity>> = downloadRepository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val browserTabs: StateFlow<List<BrowserTabEntity>> = browserRepository.allTabs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = browserRepository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSites: StateFlow<List<RecentSiteEntity>> = browserRepository.recentSites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTab = MutableStateFlow(AppTab.BROWSER)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow<Long?>(null)
    val activeBrowserTabId: StateFlow<Long?> = _activeBrowserTabId.asStateFlow()

    private val _browserUrl = MutableStateFlow("")
    val browserUrl: StateFlow<String> = _browserUrl.asStateFlow()

    private val _browserPageTitle = MutableStateFlow("")
    val browserPageTitle: StateFlow<String> = _browserPageTitle.asStateFlow()

    private val _isBrowserActive = MutableStateFlow(false)
    val isBrowserActive: StateFlow<Boolean> = _isBrowserActive.asStateFlow()

    private val _desktopMode = MutableStateFlow(false)
    val desktopMode: StateFlow<Boolean> = _desktopMode.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _isProbingPage = MutableStateFlow(false)
    val isProbingPage: StateFlow<Boolean> = _isProbingPage.asStateFlow()

    private val activeProbeCounter = java.util.concurrent.atomic.AtomicInteger(0)

    private fun beginProbe() {
        activeProbeCounter.incrementAndGet()
        _isProbingPage.value = true
    }

    private fun endProbe() {
        if (activeProbeCounter.decrementAndGet() <= 0) {
            activeProbeCounter.set(0)
            _isProbingPage.value = false
        }
    }

    private val _detectedVideos = MutableStateFlow<List<DetectedVideo>>(emptyList())
    val detectedVideos: StateFlow<List<DetectedVideo>> = _detectedVideos.asStateFlow()

    private val _showQualitySheet = MutableStateFlow(false)
    val showQualitySheet: StateFlow<Boolean> = _showQualitySheet.asStateFlow()

    private val _showTabsSheet = MutableStateFlow(false)
    val showTabsSheet: StateFlow<Boolean> = _showTabsSheet.asStateFlow()

    private val _openBookmarksInitially = MutableStateFlow(false)
    val openBookmarksInitially: StateFlow<Boolean> = _openBookmarksInitially.asStateFlow()

    private val _showToolsSheet = MutableStateFlow(false)
    val showToolsSheet: StateFlow<Boolean> = _showToolsSheet.asStateFlow()

    private val _clipboardSuggestion = MutableStateFlow<String?>(null)
    val clipboardSuggestion: StateFlow<String?> = _clipboardSuggestion.asStateFlow()

    private val _downloadFilter = MutableStateFlow(DownloadFilter.ALL)
    val downloadFilter: StateFlow<DownloadFilter> = _downloadFilter.asStateFlow()

    private val _calcDurationMinutes = MutableStateFlow(45)
    val calcDurationMinutes: StateFlow<Int> = _calcDurationMinutes.asStateFlow()

    private val _calcBitrateScale = MutableStateFlow(1.0f)
    val calcBitrateScale: StateFlow<Float> = _calcBitrateScale.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _tabFeedback = MutableStateFlow<TabFeedbackEvent?>(null)
    val tabFeedback: StateFlow<TabFeedbackEvent?> = _tabFeedback.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateCheckResult: StateFlow<UpdateCheckResult> = _updateCheckResult.asStateFlow()

    private val _browserNavCommand = MutableSharedFlow<BrowserNavCommand>(extraBufferCapacity = 4)
    val browserNavCommand: SharedFlow<BrowserNavCommand> = _browserNavCommand.asSharedFlow()

    private val _browserLoadEvents = MutableSharedFlow<BrowserLoadEvent>(extraBufferCapacity = 8)
    val browserLoadEvents: SharedFlow<BrowserLoadEvent> = _browserLoadEvents.asSharedFlow()

    private val _browserTabLifecycle = MutableSharedFlow<BrowserTabLifecycleEvent>(extraBufferCapacity = 8)
    val browserTabLifecycle: SharedFlow<BrowserTabLifecycleEvent> = _browserTabLifecycle.asSharedFlow()

    private val seenCapturedUrls = ConcurrentHashMap.newKeySet<String>()
    private var lastIgnoredClipboardUrl: String? = null

    private companion object {
        const val MIN_VIDEO_SIZE_BYTES = 1_500_000L // Strictly reject KB-sized / tiny clips (< 1.5 MB)
        const val MIN_VIDEO_DURATION_SEC = 25L      // Strictly reject short clips (< 25s)
    }

    fun emitBrowserNavCommand(command: BrowserNavCommand) {
        if (command == BrowserNavCommand.HOME) {
            closeBrowserToHome()
        }
        _browserNavCommand.tryEmit(command)
    }

    fun clearTabFeedback() {
        _tabFeedback.value = null
    }

    private fun triggerTabFeedback(type: TabFeedbackType, label: String) {
        _tabFeedback.value = TabFeedbackEvent(type = type, label = label)
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun setDownloadFilter(filter: DownloadFilter) {
        _downloadFilter.value = filter
    }

    fun setShowQualitySheet(show: Boolean) {
        _showQualitySheet.value = show
    }

    fun setShowTabsSheet(show: Boolean, openBookmarks: Boolean = false) {
        if (show) _showToolsSheet.value = false
        _openBookmarksInitially.value = show && openBookmarks
        _showTabsSheet.value = show
    }

    fun setShowToolsSheet(show: Boolean) {
        if (show) _showTabsSheet.value = false
        _showToolsSheet.value = show
    }

    fun toggleDesktopMode() {
        _desktopMode.update { !it }
    }

    fun setCalcDurationMinutes(minutes: Int) {
        _calcDurationMinutes.value = minutes.coerceIn(1, 180)
    }

    fun setCalcBitrateScale(scale: Float) {
        _calcBitrateScale.value = scale.coerceIn(0.5f, 2.2f)
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun closeBrowserToHome() {
        _isBrowserActive.value = false
    }

    /** Opens a URL or search query inside a dedicated browser tab so past searches stay accessible. */
    fun openUrlInBrowser(rawUrl: String, forceNewTab: Boolean = false) {
        val normalized = FormatUtils.normalizeUrlOrSearch(rawUrl)
        if (normalized == null) {
            emitMessage("لطفاً یک آدرس سایت یا عبارت جستجو وارد کنید")
            return
        }
        val isSearch = FormatUtils.normalizeUserUrl(rawUrl) == null
        val displayTitle = if (isSearch) rawUrl.trim() else FormatUtils.extractHost(normalized)

        val isDirectMedia = !isSearch && (MediaSniffer.isHlsUrl(normalized) || MediaSniffer.isLikelyVideoUrl(normalized))
        if (isDirectMedia) {
            extractFromUrl(normalized, switchToLinksOnSuccess = true)
            return
        }

        _browserUrl.value = normalized
        _browserPageTitle.value = displayTitle
        _isBrowserActive.value = true
        _selectedTab.value = AppTab.BROWSER

        viewModelScope.launch {
            val currentTabId = _activeBrowserTabId.value
            val targetTabId = if (forceNewTab || currentTabId == null) {
                val newId = browserRepository.createAndActivateTab(normalized, displayTitle)
                _activeBrowserTabId.value = newId
                triggerTabFeedback(TabFeedbackType.ADDED, "تب جدید اضافه شد")
                newId
            } else {
                browserRepository.updateTab(currentTabId, normalized, displayTitle)
                currentTabId
            }
            _browserLoadEvents.tryEmit(BrowserLoadEvent(tabId = targetTabId, url = normalized))
            if (!isSearch) {
                val host = FormatUtils.extractHost(normalized)
                browserRepository.recordRecentSite(normalized, displayTitle, host)
            }
        }

        if (!isSearch) {
            extractFromUrl(normalized, switchToLinksOnSuccess = false)
        }
    }

    fun startNewBlankTab() {
        _activeBrowserTabId.value = null
        _browserUrl.value = ""
        _browserPageTitle.value = ""
        _isBrowserActive.value = false
        _showTabsSheet.value = false
        _selectedTab.value = AppTab.BROWSER
        triggerTabFeedback(TabFeedbackType.ADDED, "تب جدید آماده است")
    }

    fun switchToBrowserTab(tab: BrowserTabEntity) {
        _activeBrowserTabId.value = tab.id
        _browserUrl.value = tab.url
        _browserPageTitle.value = tab.title
        _isBrowserActive.value = true
        _showTabsSheet.value = false
        _selectedTab.value = AppTab.BROWSER
        viewModelScope.launch {
            browserRepository.activateTab(tab.id)
        }
    }

    fun closeBrowserTab(tab: BrowserTabEntity) {
        viewModelScope.launch {
            browserRepository.closeTab(tab.id)
            _browserTabLifecycle.tryEmit(BrowserTabLifecycleEvent.Closed(tab.id))
            triggerTabFeedback(TabFeedbackType.DELETED, "تب بسته شد")
            if (_activeBrowserTabId.value == tab.id) {
                val remaining = browserTabs.value.firstOrNull { it.id != tab.id }
                if (remaining != null) {
                    _activeBrowserTabId.value = remaining.id
                    _browserUrl.value = remaining.url
                    _browserPageTitle.value = remaining.title
                    browserRepository.activateTab(remaining.id)
                } else {
                    _activeBrowserTabId.value = null
                    _isBrowserActive.value = false
                    _browserUrl.value = ""
                }
            }
        }
    }

    fun closeAllTabs() {
        viewModelScope.launch {
            browserRepository.closeAllTabs()
            _browserTabLifecycle.tryEmit(BrowserTabLifecycleEvent.AllClosed)
            _activeBrowserTabId.value = null
            _isBrowserActive.value = false
            _browserUrl.value = ""
            _browserPageTitle.value = ""
            triggerTabFeedback(TabFeedbackType.CLEARED, "همه تب‌ها بسته شدند")
        }
    }

    fun clearAllBookmarks() {
        viewModelScope.launch {
            browserRepository.clearBookmarks()
            emitMessage("همه بوکمارک‌ها پاک شدند")
        }
    }

    fun clearRecentSites() {
        viewModelScope.launch {
            browserRepository.clearRecentSites()
            emitMessage("سایت‌های اخیر پاک شدند")
        }
    }

    fun updateActiveTabMeta(url: String, title: String) {
        if (url.isBlank() || url == "about:blank") return
        val tabId = _activeBrowserTabId.value ?: return
        val cleanTitle = title.ifBlank { FormatUtils.extractHost(url) }
        _browserUrl.value = url
        _browserPageTitle.value = cleanTitle
        viewModelScope.launch {
            browserRepository.updateTab(tabId, url, cleanTitle)
            val host = FormatUtils.extractHost(url)
            if (host.isNotBlank()) {
                browserRepository.recordRecentSite(url, cleanTitle, host)
            }
        }
    }

    fun toggleBookmark(url: String, title: String) {
        if (url.isBlank()) return
        val host = FormatUtils.extractHost(url)
        viewModelScope.launch {
            val added = browserRepository.toggleBookmark(url, title.ifBlank { host }, host)
            emitMessage(if (added) "در بوکمارک ذخیره شد" else "از بوکمارک حذف شد")
        }
    }

    fun deleteBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            browserRepository.deleteBookmark(bookmark.id)
            emitMessage("بوکمارک حذف شد")
        }
    }

    fun handleIncomingSharedText(sharedText: String?) {
        if (sharedText.isNullOrBlank()) return
        val regex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        val url = regex.find(sharedText)?.value ?: FormatUtils.normalizeUserUrl(sharedText) ?: return
        openUrlInBrowser(url, forceNewTab = true)
    }

    fun checkClipboard() {
        if (!settings.value.autoDetectClipboard) return
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(getApplication())?.toString() ?: return
        val normalized = FormatUtils.normalizeUserUrl(text) ?: return
        if (normalized != lastIgnoredClipboardUrl && normalized != _browserUrl.value) {
            _clipboardSuggestion.value = normalized
        }
    }

    fun dismissClipboardSuggestion() {
        lastIgnoredClipboardUrl = _clipboardSuggestion.value
        _clipboardSuggestion.value = null
    }

    fun acceptClipboardSuggestion() {
        val url = _clipboardSuggestion.value ?: return
        lastIgnoredClipboardUrl = url
        _clipboardSuggestion.value = null
        openUrlInBrowser(url, forceNewTab = true)
    }

    fun extractFromUrl(rawUrl: String, switchToLinksOnSuccess: Boolean = true) {
        val normalized = FormatUtils.normalizeUserUrl(rawUrl)
        if (normalized == null) {
            if (switchToLinksOnSuccess) {
                emitMessage("لطفاً یک آدرس اینترنتی معتبر وارد کنید")
            }
            return
        }
        val isDirectMedia = MediaSniffer.isHlsUrl(normalized) || MediaSniffer.isLikelyVideoUrl(normalized)
        viewModelScope.launch {
            _isAnalyzing.value = true
            beginProbe()
            try {
                val result = runCatching { videoAnalyzer.analyzeUrl(normalized) }.getOrElse { Result.failure(it) }
                result.onSuccess { videos ->
                    if (videos.isNotEmpty()) {
                        mergeDetectedVideos(videos, bypassAdFilter = switchToLinksOnSuccess || isDirectMedia)
                        if (switchToLinksOnSuccess || isDirectMedia) {
                            _selectedTab.value = AppTab.BROWSER
                            _showQualitySheet.value = true
                        }
                    } else if (switchToLinksOnSuccess) {
                        emitMessage("ویدیویی در این آدرس پیدا نشد؛ صفحه را در مرورگر باز کنید و ویدیو را پخش نمایید.")
                    }
                }.onFailure { err ->
                    if (switchToLinksOnSuccess) {
                        emitMessage("خطا در ارتباط با سرور: ${err.localizedMessage ?: "آدرس یا اینترنت را بررسی کنید"}")
                    }
                }
            } finally {
                _isAnalyzing.value = false
                endProbe()
            }
        }
    }

    fun onWebStreamCaptured(streamUrl: String, pageUrl: String, pageTitle: String) {
        if (streamUrl.isBlank() || MediaSniffer.isAdOrPreviewUrl(streamUrl)) return
        if (!seenCapturedUrls.add(streamUrl)) return
        viewModelScope.launch {
            beginProbe()
            try {
                runCatching {
                    videoAnalyzer.enrichCapturedStream(
                        streamUrl = streamUrl,
                        pageUrl = pageUrl,
                        pageTitle = pageTitle
                    )
                }.onSuccess { enriched ->
                    // Hard KB & short-video guard: reject anything under 1.5 MB or shorter than 25s
                    val dur = enriched.durationSeconds
                    if (dur != null && dur in 1L until MIN_VIDEO_DURATION_SEC) return@onSuccess
                    val validQualities = enriched.qualities.filter { q ->
                        val sz = q.sizeBytes
                        if (sz != null && sz in 1L until MIN_VIDEO_SIZE_BYTES) return@filter false
                        !MediaSniffer.isAdOrPreviewUrl(q.url)
                    }
                    if (validQualities.isEmpty()) return@onSuccess
                    val cleaned = enriched.copy(qualities = validQualities)
                    mergeDetectedVideos(listOf(cleaned))
                }
            } finally {
                endProbe()
            }
        }
    }

    fun onDomScanResult(jsonRaw: String, pageUrl: String, showFeedback: Boolean = false) {
        viewModelScope.launch {
            beginProbe()
            if (showFeedback) _isAnalyzing.value = true
            try {
                val extracted = runCatching {
                    videoAnalyzer.enrichFromDomJson(jsonRaw, pageUrl)
                }.getOrDefault(emptyList())
                if (extracted.isNotEmpty()) {
                    mergeDetectedVideos(extracted)
                    if (showFeedback) {
                        emitMessage("تمام کیفیت‌های ویدیو استخراج شد")
                    }
                } else if (showFeedback) {
                    emitMessage("ویدیویی در صفحه فعلی یافت نشد. ابتدا دکمه پخش ویدیو را بزنید.")
                }
            } finally {
                if (showFeedback) _isAnalyzing.value = false
                endProbe()
            }
        }
    }

    /**
     * Groups multi-quality streams from the same page and filters out unrelated
     * low-size ad/preview videos so only the MAIN video's qualities remain.
     */
    private fun mergeDetectedVideos(incoming: List<DetectedVideo>, bypassAdFilter: Boolean = false) {
        _detectedVideos.update { current ->
            val byGroupKey = linkedMapOf<String, DetectedVideo>()
            fun groupKey(v: DetectedVideo): String {
                return v.pageUrl.trim().trimEnd('/').ifBlank { v.primaryUrl }
            }

            current.forEach { v -> byGroupKey[groupKey(v)] = v }

            incoming.forEach { newVideo ->
                seenCapturedUrls.add(newVideo.primaryUrl)
                newVideo.qualities.forEach { seenCapturedUrls.add(it.url) }
                val key = groupKey(newVideo)
                val existing = byGroupKey[key]
                val combinedRaw = if (existing == null) {
                    newVideo.qualities
                } else {
                    existing.qualities + newVideo.qualities
                }

                // Deduplicate by URL preferring entries with exact/known size & height
                val deduped = combinedRaw
                    .filterNot { !bypassAdFilter && MediaSniffer.isAdOrPreviewUrl(it.url) }
                    // Strictly remove KB-sized and tiny (< 1.5 MB) auto-sniffed ad streams
                    .filterNot { !bypassAdFilter && it.sizeBytes != null && it.sizeBytes in 1L until MIN_VIDEO_SIZE_BYTES }
                    .groupBy { it.url }
                    .values
                    .map { dupes ->
                        dupes.maxByOrNull { q ->
                            (if (q.isExactSize) 10 else 0) +
                                (if ((q.sizeBytes ?: 0L) > 0L) 5 else 0) +
                                (if (q.height > 0) 3 else 0)
                        } ?: dupes.first()
                    }

                // Skip auto-sniffed video group if it has short duration or no valid qualities left
                val bestDur = maxOf(existing?.durationSeconds ?: 0L, newVideo.durationSeconds ?: 0L)
                if (!bypassAdFilter && bestDur in 1L until MIN_VIDEO_DURATION_SEC) {
                    byGroupKey.remove(key)
                    return@forEach
                }
                if (deduped.isEmpty()) {
                    return@forEach
                }

                // Smart main-video pruning: drop unrelated low-size streams (< 4% of max size & < 4 MB)
                val maxKnownSize = deduped.mapNotNull { it.sizeBytes }.maxOrNull() ?: 0L
                val maxHost = deduped
                    .maxByOrNull { it.sizeBytes ?: it.bitrateBps }
                    ?.let { FormatUtils.extractHost(it.url) }
                val filteredMain = if (bypassAdFilter) deduped else deduped.filter { q ->
                    val sz = q.sizeBytes ?: return@filter true
                    if (maxKnownSize >= 15_000_000L && sz < 2_500_000L) return@filter false
                    val sameHost = maxHost == null || FormatUtils.extractHost(q.url) == maxHost
                    if (!sameHost && maxKnownSize >= 10_000_000L && sz < (maxKnownSize / 25L)) return@filter false
                    true
                }.ifEmpty { deduped }

                val sortedQualities = filteredMain.sortedByDescending { q ->
                    q.height.toLong() * 100_000_000L + (q.sizeBytes ?: q.bitrateBps)
                }

                if (existing == null) {
                    byGroupKey[key] = newVideo.copy(qualities = sortedQualities)
                } else {
                    val bestTitle = when {
                        existing.title.length > newVideo.title.length &&
                            !existing.title.contains("http") -> existing.title
                        newVideo.title.isNotBlank() -> newVideo.title
                        else -> existing.title
                    }
                    byGroupKey[key] = existing.copy(
                        title = bestTitle,
                        posterUrl = existing.posterUrl ?: newVideo.posterUrl,
                        durationSeconds = bestDur.takeIf { it > 0L },
                        isDrmHint = existing.isDrmHint || newVideo.isDrmHint,
                        sourceType = if (newVideo.qualities.any { it.isHlsPlaylist }) newVideo.sourceType else existing.sourceType,
                        qualities = sortedQualities,
                        detectedAt = maxOf(existing.detectedAt, newVideo.detectedAt)
                    )
                }
            }
            byGroupKey.values.sortedByDescending { it.detectedAt }
        }
    }

    fun clearDetectedVideos() {
        seenCapturedUrls.clear()
        _detectedVideos.value = emptyList()
        _showQualitySheet.value = false
    }

    fun startDownload(
        video: DetectedVideo,
        quality: VideoQualityOption,
        customTitle: String? = null
    ) {
        val isDirectStream = video.primaryUrl == quality.url || quality.isHlsPlaylist
        if (!isDirectStream && quality.sizeBytes != null && quality.sizeBytes in 1L until MIN_VIDEO_SIZE_BYTES) {
            emitMessage("این فایل بسیار کوچک است (احتمالاً تبلیغ یا پیش‌نمایش) و دانلود نشد.")
            return
        }
        val currentSettings = settings.value
        val finalVideo = if (!customTitle.isNullOrBlank()) {
            video.copy(title = customTitle.trim())
        } else {
            video
        }
        val result = downloadEngine.enqueueDownload(finalVideo, quality, currentSettings)
        if (result == null) {
            emitMessage("دانلود فقط روی وای‌فای فعال است؛ لطفاً به وای‌فای متصل شوید.")
        } else {
            emitMessage("دانلود ${quality.label} آغاز شد")
        }
    }

    fun pauseDownload(entity: DownloadEntity) {
        downloadEngine.pauseDownload(entity)
        emitMessage("دانلود متوقف شد")
    }

    fun resumeDownload(entity: DownloadEntity) {
        val ok = downloadEngine.resumeDownload(entity, settings.value)
        if (ok) {
            emitMessage("ادامه دانلود آغاز شد")
        } else {
            emitMessage("دانلود فقط روی وای‌فای فعال است؛ لطفاً به وای‌فای متصل شوید.")
        }
    }

    fun cancelDownload(entity: DownloadEntity) {
        downloadEngine.cancelDownload(entity)
        emitMessage("دانلود لغو شد")
    }

    fun retryDownload(entity: DownloadEntity) {
        downloadEngine.retryDownload(entity, settings.value)
        emitMessage("تلاش مجدد آغاز شد")
    }

    fun deleteDownload(entity: DownloadEntity) {
        viewModelScope.launch {
            downloadRepository.deleteById(entity.id)
        }
    }

    fun openDownload(entity: DownloadEntity) {
        val opened = downloadEngine.openDownloadedFile(entity)
        if (!opened) {
            emitMessage("برنامه‌ای برای پخش این فایل پیدا نشد")
        }
    }

    fun copyToClipboard(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        cm.setPrimaryClip(ClipData.newPlainText("video_url", text))
        emitMessage("لینک دانلود در کلیپ‌بورد کپی شد")
    }

    fun shareUrl(url: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "اشتراک‌گذاری لینک ویدیو").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { getApplication<Application>().startActivity(chooser) }
    }

    // ---- Liquid Glass Settings mutations ----

    fun updateThemePreset(id: String) {
        viewModelScope.launch { settingsDataStore.updateThemePreset(id) }
    }

    fun updateCustomHue(hue: Float) {
        viewModelScope.launch { settingsDataStore.updateCustomHue(hue) }
    }

    fun updateDarkMode(isDark: Boolean) {
        viewModelScope.launch { settingsDataStore.updateDarkMode(isDark) }
    }

    fun updateGlassOpacity(opacity: Float) {
        viewModelScope.launch { settingsDataStore.updateGlassOpacity(opacity) }
    }

    fun updateGlowIntensity(intensity: Float) {
        viewModelScope.launch { settingsDataStore.updateGlowIntensity(intensity) }
    }

    fun updateSaveLocationMode(mode: SaveLocationMode) {
        viewModelScope.launch { settingsDataStore.updateSaveLocationMode(mode) }
    }

    fun onCustomFolderPicked(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            app.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val folderName = runCatching {
            DocumentFile.fromTreeUri(app, uri)?.name
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast(':') ?: "پوشه سفارشی"

        viewModelScope.launch {
            settingsDataStore.updateCustomFolder(uri.toString(), folderName)
            emitMessage("پوشه ذخیره با موفقیت ثبت شد: $folderName")
        }
    }

    fun resetSaveFolder() {
        viewModelScope.launch {
            settingsDataStore.updateCustomFolder(null, null)
            emitMessage("مسیر ذخیره به پیش‌فرض بازگشت")
        }
    }

    fun updateSubfolderName(name: String) {
        viewModelScope.launch { settingsDataStore.updateSubfolderName(name) }
    }

    fun updateWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateWifiOnly(enabled) }
    }

    fun updateAutoDetectClipboard(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateAutoDetectClipboard(enabled) }
    }

    fun updateNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateNotifications(enabled) }
    }

    fun updateDefaultCodec(codec: VideoCodec) {
        viewModelScope.launch { settingsDataStore.updateDefaultCodec(codec) }
    }

    fun updateAppLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsDataStore.updateAppLanguage(language, markSelected = true) }
    }

    fun toggleAdBlocker() {
        val next = !settings.value.adBlockerEnabled
        viewModelScope.launch { settingsDataStore.updateAdBlocker(next) }
    }

    fun updateTurboDownload(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateTurboDownload(enabled) }
    }

    fun updateUpdateFeedUrl(url: String) {
        val clean = url.trim()
        viewModelScope.launch {
            settingsDataStore.updateUpdateFeedUrl(clean)
            if (clean.isEmpty()) {
                _updateCheckResult.value = UpdateCheckResult.Idle
            }
        }
    }

    fun checkForUpdates(overrideFeedUrl: String? = null) {
        val feedToCheck = (overrideFeedUrl ?: settings.value.updateFeedUrl).trim()
        if (overrideFeedUrl != null && feedToCheck != settings.value.updateFeedUrl) {
            viewModelScope.launch { settingsDataStore.updateUpdateFeedUrl(feedToCheck) }
        }
        viewModelScope.launch {
            _updateCheckResult.value = UpdateCheckResult.Checking
            _updateCheckResult.value = appUpdateChecker.check(
                rawFeedUrl = feedToCheck,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE
            )
        }
    }

    fun openUpdateUrl(url: String) {
        val safe = url.trim()
        if (!safe.startsWith("https://", ignoreCase = true) &&
            !safe.startsWith("http://", ignoreCase = true)
        ) {
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { getApplication<Application>().startActivity(intent) }
    }

    fun clearBrowserCache() {
        viewModelScope.launch {
            withContext(Dispatchers.Main) {
                runCatching {
                    WebStorage.getInstance().deleteAllData()
                    WebView(getApplication()).apply {
                        clearCache(true)
                        clearHistory()
                        destroy()
                    }
                }
            }
            emitMessage("کش مرورگر پاک شد")
        }
    }

    fun clearDownloadHistory() {
        viewModelScope.launch {
            downloadRepository.clearAll()
            emitMessage("تاریخچه دانلود پاک شد")
        }
    }

    fun totalDownloadedBytes(list: List<DownloadEntity>): Long =
        list.filter { it.status == DownloadStatus.COMPLETED.name }
            .sumOf { it.totalBytes.coerceAtLeast(it.downloadedBytes) }
}
