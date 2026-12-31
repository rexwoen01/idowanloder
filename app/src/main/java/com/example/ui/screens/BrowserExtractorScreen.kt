package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import kotlin.math.roundToInt
import com.example.data.extractor.AdBlocker
import com.example.data.extractor.CaptchaManualSolveBanner
import com.example.data.extractor.MediaSniffer
import com.example.data.extractor.SessionAndCaptchaGuard
import com.example.data.local.RecentSiteEntity
import com.example.data.model.DetectedVideo
import com.example.data.model.FormatUtils
import com.example.data.model.LocalAppStrings
import com.example.data.model.VideoCodec
import com.example.data.model.VideoQualityOption
import android.widget.FrameLayout
import com.example.ui.BrowserLoadEvent
import com.example.ui.BrowserNavCommand
import com.example.ui.BrowserTabLifecycleEvent
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.PopularSiteShortcut
import com.example.ui.components.PullToRefreshWebViewContainer
import com.example.ui.components.RecentSiteShortcut
import com.example.ui.components.defaultPopularSites
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.flow.SharedFlow
import java.util.concurrent.atomic.AtomicReference

private const val MAX_LIVE_WEBVIEW_TABS = 6

private class PooledTabWebView(
    val tabId: Long,
    val container: PullToRefreshWebViewContainer,
    val pageUrlRef: AtomicReference<String>,
    val pageTitleRef: AtomicReference<String>,
    val explicitReloadRef: java.util.concurrent.atomic.AtomicBoolean = java.util.concurrent.atomic.AtomicBoolean(false),
    val lastStartedPageKeyRef: AtomicReference<String> = AtomicReference(""),
    val lastInvalidatedAtMsRef: java.util.concurrent.atomic.AtomicLong = java.util.concurrent.atomic.AtomicLong(0L)
) {
    val webView: WebView get() = container.webView
}

private fun pauseAllWebVideos(webView: WebView?) {
    if (webView == null) return
    runCatching {
        webView.evaluateJavascript(
            "(function(){try{var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].pause();}catch(e){}}}catch(e){}})();",
            null
        )
    }
}

private fun destroyPooledTab(entry: PooledTabWebView) {
    runCatching {
        pauseAllWebVideos(entry.webView)
        entry.webView.onPause()
        (entry.container.parent as? FrameLayout)?.removeView(entry.container)
        entry.webView.stopLoading()
        entry.webView.loadUrl("about:blank")
        entry.webView.destroy()
    }
}

private fun hasDomScanPayload(raw: String?): Boolean {
    if (raw.isNullOrBlank() || raw == "null") return false
    return raw.contains("http", ignoreCase = true) && raw.contains("url", ignoreCase = true)
}

private fun matchesCurrentPage(videoPageUrl: String, activePageUrl: String): Boolean =
    FormatUtils.matchesCurrentPage(videoPageUrl, activePageUrl)

private data class WebVideoAssistantState(
    val visible: Boolean = false,
    val src: String = "",
    val title: String = "",
    val isLive: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTimeSec: Long = 0L,
    val durationSec: Long = 0L,
    val rectTopRatio: Float = 0.1f,
    val rectBottomRatio: Float = 0.42f,
    val rectRightRatio: Float = 0.96f,
    val hasLargeIframe: Boolean = false,
    val iframeBottomRatio: Float = 0.42f
)

private fun parseWebVideoAssistantState(raw: String): WebVideoAssistantState? = runCatching {
    val obj = JSONObject(raw)
    if (!obj.optBoolean("visible", false)) {
        return@runCatching WebVideoAssistantState(
            visible = false,
            hasLargeIframe = obj.optBoolean("hasLargeIframe", false),
            iframeBottomRatio = obj.optDouble("iframeBottomRatio", 0.42).toFloat().coerceIn(0f, 1f)
        )
    }
    WebVideoAssistantState(
        visible = true,
        src = obj.optString("src", ""),
        title = obj.optString("title", ""),
        isLive = obj.optBoolean("isLive", false),
        isPlaying = obj.optBoolean("isPlaying", false),
        currentTimeSec = obj.optLong("currentTimeSec", 0L).coerceAtLeast(0L),
        durationSec = obj.optLong("durationSec", 0L).coerceAtLeast(0L),
        rectTopRatio = obj.optDouble("rectTopRatio", 0.1).toFloat().coerceIn(0f, 1f),
        rectBottomRatio = obj.optDouble("rectBottomRatio", 0.42).toFloat().coerceIn(0f, 1f),
        rectRightRatio = obj.optDouble("rectRightRatio", 0.96).toFloat().coerceIn(0f, 1f),
        hasLargeIframe = obj.optBoolean("hasLargeIframe", false),
        iframeBottomRatio = obj.optDouble("iframeBottomRatio", 0.42).toFloat().coerceIn(0f, 1f)
    )
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserExtractorScreen(
    activeTabId: Long?,
    isVisible: Boolean = true,
    isSurfaceVisible: Boolean = isVisible,
    currentUrl: String,
    isBrowserActive: Boolean,
    desktopMode: Boolean,
    isAnalyzing: Boolean,
    isProbingPage: Boolean = false,
    detectedCount: Int,
    openTabCount: Int,
    isCurrentBookmarked: Boolean,
    clipboardSuggestion: String?,
    browserNavCommands: SharedFlow<BrowserNavCommand>,
    browserLoadEvents: SharedFlow<BrowserLoadEvent>,
    browserTabLifecycleEvents: SharedFlow<BrowserTabLifecycleEvent>,
    detectedVideos: List<DetectedVideo>,
    recentSites: List<RecentSiteEntity>,
    defaultCodec: VideoCodec,
    adBlockerEnabled: Boolean = true,
    isDockedBottomBar: Boolean = false,
    onOpenUrl: (String, Boolean) -> Unit,
    onExtractDirect: (String) -> Unit,
    onCloseBrowser: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onStreamCaptured: (streamUrl: String, pageUrl: String, pageTitle: String) -> Unit,
    onDomScanResult: (json: String, pageUrl: String, showFeedback: Boolean) -> Unit,
    onShowDetectedSheet: () -> Unit,
    onOpenTabsSheet: () -> Unit,
    onOpenToolsSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleBookmark: (url: String, title: String) -> Unit,
    onPageMetaUpdated: (url: String, title: String) -> Unit,
    onPageReloaded: (url: String) -> Unit = {},
    onFileDownloadRequested: (
        url: String,
        suggestedFileName: String?,
        totalBytes: Long,
        mimeType: String?,
        userAgent: String,
        referer: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onAcceptClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    onDownloadQuality: (DetectedVideo, VideoQualityOption) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String, String) -> Unit,
    onClearDetected: () -> Unit,
    onClearRecentSites: () -> Unit,
    onDeleteRecentSite: (RecentSiteEntity) -> Unit = {},
    videoAssistantEnabled: Boolean = false,
    onLaunchVideoAssistant: (media: VideoAssistantMedia, popupMode: Boolean) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit = {},
    onFullscreenChanged: (Boolean) -> Unit = {},
    bottomContentPadding: androidx.compose.ui.unit.Dp
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current

    var addressText by remember(currentUrl) { mutableStateOf(currentUrl) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var ptrContainerRef by remember { mutableStateOf<PullToRefreshWebViewContainer?>(null) }
    var hostFrameRef by remember { mutableStateOf<FrameLayout?>(null) }
    var showHomeMenu by remember { mutableStateOf(false) }
    var showTopBar by remember { mutableStateOf(true) }
    var isUrlFocused by remember { mutableStateOf(false) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var pullOffsetPx by remember { mutableFloatStateOf(0f) }

    // Access-ordered LRU pool keeping open browser tabs alive without reloading on switch
    val tabPool = remember { LinkedHashMap<Long, PooledTabWebView>(8, 0.75f, true) }
    val activeTabIdRef = remember { AtomicReference<Long?>(activeTabId) }
    activeTabIdRef.set(activeTabId)
    val isDesktopModeRef = remember { AtomicReference(desktopMode) }
    isDesktopModeRef.set(desktopMode)
    val adBlockerEnabledRef = remember { AtomicReference(adBlockerEnabled) }
    adBlockerEnabledRef.set(adBlockerEnabled)
    val isVisibleRef = remember { AtomicReference(isVisible && isBrowserActive) }
    isVisibleRef.set(isVisible && isBrowserActive)
    val videoAssistantEnabledRef = remember { AtomicReference(videoAssistantEnabled) }
    videoAssistantEnabledRef.set(videoAssistantEnabled)
    var lastAppliedDesktopMode by remember { mutableStateOf(desktopMode) }
    var webVideoState by remember { mutableStateOf(WebVideoAssistantState()) }
    var vaDragOffsetX by remember { mutableFloatStateOf(0f) }
    var vaDragOffsetY by remember { mutableFloatStateOf(0f) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var selectedRecentForMenu by remember { mutableStateOf<RecentSiteEntity?>(null) }
    var showClearAllRecentDialog by remember { mutableStateOf(false) }
    var isCaptchaPaused by remember { mutableStateOf(false) }
    val captchaPausedRef = remember { AtomicReference(false) }
    val vaStrings = remember(strings.lang) { videoAssistantStringsFor(strings.lang) }
    LaunchedEffect(customFullscreenView != null) {
        onFullscreenChanged(customFullscreenView != null)
    }

    val refreshTriggerPx = remember(density) { with(density) { 75.dp.toPx() } }

    // Thread-safe page metadata mirrored from main thread for shouldInterceptRequest (runs on Chromium IO thread!)
    val safePageUrlRef = remember { AtomicReference(currentUrl) }
    val safePageTitleRef = remember { AtomicReference("") }
    LaunchedEffect(activeTabId, currentUrl) {
        if (currentUrl.isNotBlank()) safePageUrlRef.set(currentUrl)
        val hostPaused = currentUrl.isNotBlank() &&
            (SessionAndCaptchaGuard.isCaptchaUrl(currentUrl) || SessionAndCaptchaGuard.isHostCaptchaPaused(currentUrl))
        captchaPausedRef.set(hostPaused)
        isCaptchaPaused = hostPaused
    }

    val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    val getOrCreatePooledTab: (Long, String) -> PooledTabWebView = remember {
        { tabId, initialUrl ->
            tabPool[tabId]?.let { existing ->
                // Touch LRU order by re-accessing
                return@remember existing
            }
            val tabPageUrlRef = AtomicReference(initialUrl)
            val tabPageTitleRef = AtomicReference("")
            val webView = WebView(context).apply {
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = if (isDesktopModeRef.get()) desktopUa else WebSettings.getDefaultUserAgent(context)
                }
                SessionAndCaptchaGuard.configurePersistentWebView(context, this)
                setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                    if (!url.isNullOrBlank() && (url.startsWith("http://", true) || url.startsWith("https://", true))) {
                        val guessed = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimetype)
                        onFileDownloadRequested(
                            url,
                            guessed,
                            contentLength.coerceAtLeast(0L),
                            mimetype,
                            userAgent.orEmpty(),
                            this.url.orEmpty()
                        )
                    }
                }
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    if (activeTabIdRef.get() != tabId) return@setOnScrollChangeListener
                    val dy = scrollY - oldScrollY
                    if (scrollY <= 40 || dy < -14) {
                        if (!showTopBar) showTopBar = true
                    } else if (dy > 26 && scrollY > 120 && !isUrlFocused) {
                        if (showTopBar) showTopBar = false
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onState(raw: String) {
                            if (!videoAssistantEnabledRef.get()) return
                            val parsed = parseWebVideoAssistantState(raw) ?: return
                            post {
                                if (activeTabIdRef.get() == tabId) {
                                    webVideoState = parsed
                                }
                            }
                        }
                    },
                    "VideoAssistantBridge"
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        if (activeTabIdRef.get() != tabId) return
                        pageProgress = newProgress
                        if (newProgress >= 35 && videoAssistantEnabledRef.get() && !captchaPausedRef.get()) {
                            runCatching { view?.evaluateJavascript(MediaSniffer.videoAssistantTrackerScript, null) }
                        }
                        if (newProgress >= 92 && isPullRefreshing) {
                            isPullRefreshing = false
                            pullOffsetPx = 0f
                        }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) {
                            tabPageTitleRef.set(title)
                            val activeUrl = tabPageUrlRef.get().orEmpty()
                            if (SessionAndCaptchaGuard.isCaptchaTitle(title)) {
                                captchaPausedRef.set(true)
                                SessionAndCaptchaGuard.setHostCaptchaPaused(activeUrl, true)
                                if (activeTabIdRef.get() == tabId) {
                                    isCaptchaPaused = true
                                    webVideoState = WebVideoAssistantState(visible = false)
                                }
                            }
                            if (activeTabIdRef.get() == tabId) {
                                pageTitle = title
                                safePageTitleRef.set(title)
                                if (activeUrl.isNotBlank()) {
                                    onPageMetaUpdated(activeUrl, title)
                                }
                            }
                        }
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view == null) return
                        if (customFullscreenView === view) return
                        runCatching { customViewCallback?.onCustomViewHidden() }
                        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        view.keepScreenOn = true
                        customFullscreenView = view
                        customViewCallback = callback
                        setLandscapeOrientation(context, true)
                    }

                    override fun onHideCustomView() {
                        customFullscreenView?.keepScreenOn = false
                        customFullscreenView = null
                        customViewCallback = null
                        setLandscapeOrientation(context, false)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return scheme != "http" && scheme != "https" && scheme != "about"
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (!url.isNullOrBlank()) {
                            tabPageUrlRef.set(url)
                            val urlIsCaptcha = SessionAndCaptchaGuard.isCaptchaUrl(url)
                            val entry = tabPool[tabId]
                            if (!urlIsCaptcha && url.startsWith("http", ignoreCase = true)) {
                                val now = System.currentTimeMillis()
                                val key = FormatUtils.normalizePageKey(url).ifBlank { url }
                                val wasExplicit = entry?.explicitReloadRef?.getAndSet(false) == true
                                val lastKey = entry?.lastStartedPageKeyRef?.getAndSet(key).orEmpty()
                                val lastInvalidatedAt = entry?.lastInvalidatedAtMsRef?.get() ?: 0L
                                if (!wasExplicit && lastKey == key && (now - lastInvalidatedAt > 1200L)) {
                                    entry?.lastInvalidatedAtMsRef?.set(now)
                                    onPageReloaded(url)
                                }
                            } else {
                                entry?.explicitReloadRef?.set(false)
                            }
                            if (urlIsCaptcha) {
                                captchaPausedRef.set(true)
                                SessionAndCaptchaGuard.setHostCaptchaPaused(url, true)
                            }
                            if (activeTabIdRef.get() == tabId) {
                                addressText = url
                                safePageUrlRef.set(url)
                                showTopBar = true
                                if (urlIsCaptcha) {
                                    isCaptchaPaused = true
                                    webVideoState = WebVideoAssistantState(visible = false)
                                }
                            }
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (activeTabIdRef.get() == tabId) {
                            isPullRefreshing = false
                            pullOffsetPx = 0f
                        }
                        if (!url.isNullOrBlank()) {
                            tabPageUrlRef.set(url)
                            val ua = runCatching { view?.settings?.userAgentString }.getOrNull()
                            if (activeTabIdRef.get() == tabId) {
                                addressText = url
                                safePageUrlRef.set(url)
                                onPageMetaUpdated(url, tabPageTitleRef.get().orEmpty())
                            }
                            val quickCaptcha = SessionAndCaptchaGuard.isCaptchaUrl(url) ||
                                SessionAndCaptchaGuard.isCaptchaTitle(tabPageTitleRef.get())
                            runCatching {
                                view?.evaluateJavascript(SessionAndCaptchaGuard.captchaDetectorScript) { detectedRaw ->
                                    val isCaptcha = quickCaptcha || detectedRaw?.trim()?.trim('"') == "true"
                                    captchaPausedRef.set(isCaptcha)
                                    SessionAndCaptchaGuard.setHostCaptchaPaused(url, isCaptcha)
                                    if (activeTabIdRef.get() == tabId) {
                                        isCaptchaPaused = isCaptcha
                                    }
                                    if (isCaptcha) {
                                        // Pause automated scanning & keep cookies flushed while user solves manually
                                        SessionAndCaptchaGuard.flushCookies()
                                        if (activeTabIdRef.get() == tabId) {
                                            webVideoState = WebVideoAssistantState(visible = false)
                                        }
                                    } else {
                                        // Persist cookies + matching UA/Referer as soon as normal/post-CAPTCHA page loads
                                        SessionAndCaptchaGuard.saveSessionContext(context, url, ua)
                                        runCatching {
                                            view.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                                                if (hasDomScanPayload(raw)) {
                                                    onDomScanResult(raw!!, url, false)
                                                }
                                            }
                                            if (videoAssistantEnabledRef.get()) {
                                                view.evaluateJavascript(MediaSniffer.videoAssistantTrackerScript, null)
                                            }
                                            // Follow-up scan after JS players hydrate following a load/reload
                                            view.postDelayed({
                                                if (!captchaPausedRef.get()) {
                                                    runCatching {
                                                        val live = view.url.orEmpty()
                                                        if (live.startsWith("http", true)) {
                                                            view.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                                                                if (hasDomScanPayload(raw)) {
                                                                    onDomScanResult(raw!!, live, false)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }, 1600L)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = runCatching { request?.url?.toString().orEmpty() }.getOrDefault("")
                        if (reqUrl.isNotBlank()) {
                            // Never block or hijack challenge resources while user is solving a CAPTCHA
                            if (captchaPausedRef.get() || SessionAndCaptchaGuard.isCaptchaUrl(reqUrl)) {
                                return super.shouldInterceptRequest(view, request)
                            }
                            // 1) Block known ad/tracker hosts when Ad Blocker is enabled (never blocks video CDNs)
                            if (adBlockerEnabledRef.get() && AdBlocker.isAdRequest(reqUrl)) {
                                return AdBlocker.emptyResponse()
                            }
                            // 2) Capture video streams and playlists
                            runCatching {
                                val accept = request?.requestHeaders?.entries
                                    ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
                                    ?.value.orEmpty()
                                if (MediaSniffer.isLikelyVideoUrl(reqUrl) ||
                                    MediaSniffer.isLikelyVideoMime(accept) ||
                                    MediaSniffer.isLikelyMediaConfigUrl(reqUrl)
                                ) {
                                    val activePage = tabPageUrlRef.get().orEmpty().ifBlank { safePageUrlRef.get().orEmpty() }
                                    val activeTitle = tabPageTitleRef.get().orEmpty().ifBlank { safePageTitleRef.get().orEmpty() }
                                    onStreamCaptured(reqUrl, activePage, activeTitle)
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        runCatching {
                            tabPool.remove(tabId)?.let(::destroyPooledTab)
                            if (activeTabIdRef.get() == tabId) {
                                webViewRef = null
                                onCloseBrowser()
                            }
                        }
                        return true
                    }
                }
            }
            val ptr = PullToRefreshWebViewContainer(
                context = context,
                webView = webView,
                triggerThresholdPx = refreshTriggerPx,
                maxPullPx = refreshTriggerPx * 1.45f,
                onPullProgress = { pull ->
                    if (activeTabIdRef.get() == tabId) pullOffsetPx = pull
                },
                onRefresh = {
                    val reloadUrl = webView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                        ?: tabPageUrlRef.get().orEmpty()
                    tabPool[tabId]?.let { entry ->
                        entry.explicitReloadRef.set(true)
                        entry.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                    }
                    if (reloadUrl.isNotBlank()) {
                        onPageReloaded(reloadUrl)
                    }
                    if (activeTabIdRef.get() == tabId) {
                        isPullRefreshing = true
                        showTopBar = true
                    }
                    runCatching { webView.reload() }
                }
            )
            val created = PooledTabWebView(tabId, ptr, tabPageUrlRef, tabPageTitleRef)
            tabPool[tabId] = created
            // Evict least-recently-used tab if over cap (never evict active tab)
            if (tabPool.size > MAX_LIVE_WEBVIEW_TABS) {
                val iter = tabPool.entries.iterator()
                while (iter.hasNext() && tabPool.size > MAX_LIVE_WEBVIEW_TABS) {
                    val candidate = iter.next()
                    if (candidate.key != activeTabIdRef.get()) {
                        iter.remove()
                        destroyPooledTab(candidate.value)
                    }
                }
            }
            created
        }
    }

    // Count detected qualities strictly for the currently open webpage so the circular FAB
    // resets to idle gray on pages without video and lights up red once qualities are ready.
    val activePageUrlForFab = addressText.ifBlank { currentUrl }
    LaunchedEffect(activePageUrlForFab) {
        vaDragOffsetX = 0f
        vaDragOffsetY = 0f
    }
    val currentPageQualityCount = remember(detectedVideos, activePageUrlForFab) {
        detectedVideos
            .filter { matchesCurrentPage(it.pageUrl, activePageUrlForFab) }
            .sumOf { it.qualities.size.coerceAtLeast(1) }
    }

    LaunchedEffect(activeTabId, isBrowserActive, isVisible, isSurfaceVisible, hostFrameRef) {
        val host = hostFrameRef ?: return@LaunchedEffect
        val tid = activeTabId
        if (!isBrowserActive || tid == null) {
            pauseAllWebVideos(webViewRef)
            webViewRef?.onPause()
            host.visibility = android.view.View.GONE
            return@LaunchedEffect
        }
        val pooled = getOrCreatePooledTab(tid, currentUrl)
        val prevView = if (host.childCount > 0) host.getChildAt(0) else null
        if (prevView !== pooled.container) {
            // Pause previous tab's media cleanly before detaching its Surface
            val prevWeb = (prevView as? PullToRefreshWebViewContainer)?.webView
            pauseAllWebVideos(prevWeb)
            prevWeb?.onPause()
            host.removeAllViews()
            (pooled.container.parent as? FrameLayout)?.removeView(pooled.container)
            host.addView(
                pooled.container,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
        }
        webViewRef = pooled.webView
        ptrContainerRef = pooled.container

        if (!isSurfaceVisible) {
            // Pause inline media decoders before marking the host View.GONE so Chromium
            // does not attempt MediaCodec.configure against a torn-down surface.
            pauseAllWebVideos(pooled.webView)
            pooled.webView.onPause()
            host.visibility = android.view.View.GONE
        } else {
            host.visibility = android.view.View.VISIBLE
        }

        // Sync UI metadata straight from the live WebView WITHOUT reloading!
        val liveUrl = pooled.webView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
        if (liveUrl != null) {
            addressText = liveUrl
            pageTitle = pooled.webView.title.orEmpty()
            safePageUrlRef.set(liveUrl)
            safePageTitleRef.set(pageTitle)
            pageProgress = 100
        } else if (currentUrl.isNotBlank()) {
            // Tab was restored from Room after process restart and has never loaded yet
            pooled.pageUrlRef.set(currentUrl)
            safePageUrlRef.set(currentUrl)
            pooled.webView.loadUrl(currentUrl)
        }
        if (isVisible) {
            showTopBar = true
            isPullRefreshing = false
            pullOffsetPx = 0f
            pooled.webView.onResume()
        }
    }

    // Explicit URL navigation events (only triggered by user entering/clicking a URL or site shortcut)
    LaunchedEffect(browserLoadEvents) {
        browserLoadEvents.collect { event ->
            val pooled = getOrCreatePooledTab(event.tabId, event.url)
            pooled.pageUrlRef.set(event.url)
            if (activeTabIdRef.get() == event.tabId) {
                safePageUrlRef.set(event.url)
                addressText = event.url
                showTopBar = true
            }
            if (pooled.webView.url != event.url) {
                pooled.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                pooled.webView.loadUrl(event.url)
            } else {
                pooled.explicitReloadRef.set(true)
                pooled.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                onPageReloaded(event.url)
                pooled.webView.reload()
            }
        }
    }

    // Cleanly destroy WebViews when tabs are explicitly closed by the user
    LaunchedEffect(browserTabLifecycleEvents) {
        browserTabLifecycleEvents.collect { event ->
            when (event) {
                is BrowserTabLifecycleEvent.Closed -> {
                    tabPool.remove(event.tabId)?.let(::destroyPooledTab)
                }
                BrowserTabLifecycleEvent.AllClosed -> {
                    tabPool.values.forEach(::destroyPooledTab)
                    tabPool.clear()
                    webViewRef = null
                    ptrContainerRef = null
                }
            }
        }
    }

    // Safety timeout so the pull-to-refresh spinner never gets stuck on stalled pages
    LaunchedEffect(isPullRefreshing) {
        ptrContainerRef?.isRefreshing = isPullRefreshing
        if (isPullRefreshing) {
            kotlinx.coroutines.delay(6000L)
            isPullRefreshing = false
            pullOffsetPx = 0f
            ptrContainerRef?.isRefreshing = false
        }
    }

    val triggerDomScan: (Boolean) -> Unit = { showFeedback ->
        val wv = webViewRef
        if (wv != null) {
            val activeUrl = wv.url ?: currentUrl
            runCatching {
                wv.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                    if (!raw.isNullOrBlank()) {
                        onDomScanResult(raw, activeUrl, showFeedback)
                    }
                }
            }
        } else if (addressText.isNotBlank() && showFeedback) {
            onExtractDirect(addressText)
        }
    }

    // Execute Back / Forward / Refresh / Scan commands dispatched from the side drawers
    LaunchedEffect(browserNavCommands) {
        browserNavCommands.collect { cmd ->
            val wv = webViewRef ?: return@collect
            when (cmd) {
                BrowserNavCommand.BACK -> if (wv.canGoBack()) wv.goBack()
                BrowserNavCommand.FORWARD -> if (wv.canGoForward()) wv.goForward()
                BrowserNavCommand.REFRESH -> {
                    val reloadUrl = wv.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                        ?: addressText.ifBlank { currentUrl }
                    activeTabIdRef.get()?.let { tid ->
                        tabPool[tid]?.let { entry ->
                            entry.explicitReloadRef.set(true)
                            entry.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                        }
                    }
                    if (reloadUrl.isNotBlank()) {
                        onPageReloaded(reloadUrl)
                    }
                    isPullRefreshing = true
                    runCatching { wv.reload() }
                }
                BrowserNavCommand.SCAN_VIDEO -> triggerDomScan(true)
                BrowserNavCommand.HOME -> Unit
            }
        }
    }

    // Intercept system back button for fullscreen custom video or browser history
    BackHandler(enabled = customFullscreenView != null) {
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
        setLandscapeOrientation(context, false)
    }

    // Intercept system back button only when the browser tab and webpage are actually visible
    BackHandler(enabled = isVisible && isBrowserActive && customFullscreenView == null) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onCloseBrowser()
        }
    }

    // Inject / clear Video Assistant tracker immediately when toggled or switching active tab
    LaunchedEffect(videoAssistantEnabled, webViewRef, isVisible, isBrowserActive, addressText) {
        if (!videoAssistantEnabled || !isVisible || !isBrowserActive) {
            webVideoState = WebVideoAssistantState(visible = false)
            return@LaunchedEffect
        }
        val wv = webViewRef ?: return@LaunchedEffect
        val url = runCatching { wv.url }.getOrNull().orEmpty()
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            runCatching { wv.evaluateJavascript(MediaSniffer.videoAssistantTrackerScript, null) }
        } else {
            webVideoState = WebVideoAssistantState(visible = false)
        }
    }

    // Periodically scan for dynamically injected <video> players while actively viewing a webpage
    // Automatically paused while a CAPTCHA challenge is active so the user can solve it cleanly.
    LaunchedEffect(isVisible, isBrowserActive, webViewRef, videoAssistantEnabled, isCaptchaPaused) {
        if (!isVisible || !isBrowserActive || isCaptchaPaused) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(3000L)
            if (captchaPausedRef.get()) break
            val wv = webViewRef ?: break
            val url = runCatching { wv.url }.getOrNull().orEmpty()
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                runCatching {
                    wv.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                        if (hasDomScanPayload(raw)) {
                            onDomScanResult(raw!!, url, false)
                        }
                    }
                    if (videoAssistantEnabled) {
                        wv.evaluateJavascript(MediaSniffer.videoAssistantTrackerScript, null)
                    }
                }
            }
        }
    }

    // Update desktop user-agent & reload ONLY when the user actually toggles desktopMode
    LaunchedEffect(desktopMode) {
        if (desktopMode == lastAppliedDesktopMode) return@LaunchedEffect
        lastAppliedDesktopMode = desktopMode
        val newUa = if (desktopMode) desktopUa else WebSettings.getDefaultUserAgent(context)
        tabPool.values.forEach { entry ->
            runCatching { entry.webView.settings.userAgentString = newUa }
        }
        webViewRef?.let { wv ->
            runCatching {
                val reloadUrl = wv.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                if (isBrowserActive && reloadUrl != null) {
                    activeTabIdRef.get()?.let { tid ->
                        tabPool[tid]?.let { entry ->
                            entry.explicitReloadRef.set(true)
                            entry.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                        }
                    }
                    onPageReloaded(reloadUrl)
                    wv.reload()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            tabPool.values.forEach(::destroyPooledTab)
            tabPool.clear()
            webViewRef = null
            ptrContainerRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        if (!isBrowserActive) {
            // ---- Minimal Start Page Header (physical LEFT = Tabs drawer, physical RIGHT = Tools drawer) ----
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onOpenTabsSheet,
                        modifier = Modifier.testTag("open_tabs_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(25.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.8.dp, style.textPrimary.copy(alpha = 0.88f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (openTabCount > 99) "99" else openTabCount.coerceAtLeast(1).toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = style.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = strings.navSettings,
                                tint = style.textPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        IconButton(
                            onClick = onOpenToolsSheet,
                            modifier = Modifier.testTag("home_more_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = strings.browserToolsTitle,
                                tint = style.textPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }
            }

            // ---- Clean Soft Glass Search / URL Pill Bar ----
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                cornerRadius = 18.dp,
                elevated = true,
                contentPadding = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (addressText.isEmpty()) {
                                CompositionLocalProvider(LocalLayoutDirection provides strings.lang.layoutDirection) {
                                    Text(
                                        text = strings.searchOrUrlHint,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = style.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            BasicTextField(
                                value = addressText,
                                onValueChange = { addressText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = style.textPrimary,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                cursorBrush = SolidColor(style.palette.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        focusManager.clearFocus()
                                        if (addressText.isNotBlank()) onOpenUrl(addressText, true)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("url_input_field")
                            )
                        }
                    }

                    if (addressText.isNotEmpty()) {
                        IconButton(
                            onClick = { addressText = "" },
                            modifier = Modifier.testTag("clear_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.clearAddress,
                                tint = style.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            if (addressText.isNotBlank()) {
                                onOpenUrl(addressText, true)
                            } else {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!clip.isNullOrBlank()) {
                                    addressText = clip.trim()
                                    onOpenUrl(addressText, true)
                                }
                            }
                        },
                        modifier = Modifier.testTag("go_extract_button")
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(
                                color = style.palette.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                contentDescription = strings.openOrSearch,
                                tint = style.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // ---- Slim Auto-Hiding Active Browser Top URL Bar (maximizes full-screen viewport) ----
            AnimatedVisibility(
                visible = showTopBar || isUrlFocused || pageProgress in 1..99,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (style.isDark) style.bgTop.copy(alpha = 0.94f)
                            else Color(0xF6F8FAFF)
                        )
                ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Physical LEFT: Open Tabs side drawer trigger
                        IconButton(
                            onClick = onOpenTabsSheet,
                            modifier = Modifier.testTag("open_tabs_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(23.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.6.dp, style.textPrimary.copy(alpha = 0.85f), RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (openTabCount > 99) "99" else openTabCount.coerceAtLeast(1).toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = style.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        IconButton(
                            onClick = onCloseBrowser,
                            modifier = Modifier.testTag("browser_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = strings.backHome,
                                tint = style.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (style.isDark) Color.White.copy(alpha = 0.10f)
                                    else Color(0xFFEBF0F7)
                                )
                                .border(
                                    0.8.dp,
                                    style.borderTopColor.copy(alpha = 0.35f),
                                    RoundedCornerShape(20.dp)
                                )
                                .padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    addressText.startsWith("https://", true) -> Icons.Rounded.Lock
                                    addressText.startsWith("http://", true) -> Icons.Rounded.LockOpen
                                    else -> Icons.Rounded.Search
                                },
                                contentDescription = strings.connectionStatus,
                                tint = when {
                                    addressText.startsWith("https://", true) -> StatusSuccess
                                    addressText.startsWith("http://", true) -> StatusWarning
                                    else -> style.palette.primary
                                },
                                modifier = Modifier.size(15.dp)
                            )

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (addressText.isEmpty()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides strings.lang.layoutDirection) {
                                        Text(
                                            text = strings.searchOrUrlHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = style.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                BasicTextField(
                                    value = addressText,
                                    onValueChange = { addressText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = style.textPrimary,
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    cursorBrush = SolidColor(style.palette.primary),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            focusManager.clearFocus()
                                            if (addressText.isNotBlank()) onOpenUrl(addressText, false)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isUrlFocused = it.isFocused }
                                        .testTag("url_input_field")
                                )
                            }

                            if (isUrlFocused && addressText.isNotEmpty()) {
                                IconButton(
                                    onClick = { addressText = "" },
                                    modifier = Modifier.testTag("clear_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.clearAddress,
                                        tint = style.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        if (isUrlFocused && addressText.isNotBlank()) {
                                            focusManager.clearFocus()
                                            onOpenUrl(addressText, false)
                                        } else {
                                            val reloadUrl = webViewRef?.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                                                ?: addressText.ifBlank { currentUrl }
                                            activeTabIdRef.get()?.let { tid ->
                                                tabPool[tid]?.let { entry ->
                                                    entry.explicitReloadRef.set(true)
                                                    entry.lastInvalidatedAtMsRef.set(System.currentTimeMillis())
                                                }
                                            }
                                            if (reloadUrl.isNotBlank()) {
                                                onPageReloaded(reloadUrl)
                                            }
                                            isPullRefreshing = true
                                            runCatching { webViewRef?.reload() }
                                        }
                                    },
                                    modifier = Modifier.testTag("browser_reload_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = strings.reloadPage,
                                        tint = style.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        // Physical RIGHT: Browser Tools / Settings side drawer trigger
                        IconButton(
                            onClick = onOpenToolsSheet,
                            modifier = Modifier.testTag("browser_more_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = strings.browserToolsTitle,
                                tint = style.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                    if (pageProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { pageProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = style.palette.primary,
                            trackColor = style.dividerColor
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(style.dividerColor)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isCaptchaPaused && isBrowserActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            CaptchaManualSolveBanner(
                isFa = strings.lang.name == "FA",
                onResumeAndSave = {
                    val wv = webViewRef
                    val url = runCatching { wv?.url }.getOrNull().orEmpty().ifBlank { addressText }
                    val ua = runCatching { wv?.settings?.userAgentString }.getOrNull()
                    SessionAndCaptchaGuard.saveSessionContext(context, url, ua)
                    SessionAndCaptchaGuard.setHostCaptchaPaused(url, false)
                    captchaPausedRef.set(false)
                    isCaptchaPaused = false
                    triggerDomScan(false)
                },
                testTagPrefix = "browser_captcha"
            )
        }

        AnimatedVisibility(
            visible = !clipboardSuggestion.isNullOrBlank(),
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            clipboardSuggestion?.let { suggestedUrl ->
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    cornerRadius = 20.dp,
                    tintOverride = style.palette.primary.copy(alpha = if (style.isDark) 0.16f else 0.14f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = style.palette.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.clipboardDetected,
                                style = MaterialTheme.typography.labelLarge,
                                color = style.textPrimary
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = suggestedUrl,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = style.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        GlassChip(
                            text = strings.extractBtn,
                            selected = true,
                            accentColor = style.palette.primary,
                            onClick = onAcceptClipboard,
                            modifier = Modifier.testTag("accept_clipboard_chip")
                        )
                        IconButton(onClick = onDismissClipboard) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.dismissClipboardDesc,
                                tint = style.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Keep the persistent WebView host FrameLayout permanently mounted so switching between
        // browser tabs OR visiting Home never destroys or reloads already-open websites.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val webBoxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isBrowserActive) 1f else 0f }

            BoxWithConstraints(modifier = webBoxModifier) {
                val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).also {
                            it.visibility = if (isSurfaceVisible && isBrowserActive) android.view.View.VISIBLE else android.view.View.GONE
                            hostFrameRef = it
                        }
                    },
                    update = { host ->
                        hostFrameRef = host
                        val shouldBeVisible = isSurfaceVisible && isBrowserActive
                        if (!shouldBeVisible && host.visibility == android.view.View.VISIBLE) {
                            pauseAllWebVideos(webViewRef)
                            webViewRef?.onPause()
                        }
                        host.visibility = if (shouldBeVisible) android.view.View.VISIBLE else android.view.View.GONE
                        ptrContainerRef?.isRefreshing = isPullRefreshing
                    }
                )

                // Soft Glass Pull-to-Refresh Circular Indicator
                val showPtrIndicator = isBrowserActive && (isPullRefreshing || pullOffsetPx > 6f)
                if (showPtrIndicator) {
                    val targetY = if (isPullRefreshing) refreshTriggerPx * 0.72f else (pullOffsetPx * 0.85f)
                    val animatedY by animateFloatAsState(targetValue = targetY, label = "ptr_y")
                    val pullFraction = (pullOffsetPx / refreshTriggerPx).coerceIn(0f, 1f)

                    Surface(
                        shape = CircleShape,
                        color = if (style.isDark) style.bgTop.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.95f),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                translationY = animatedY - with(density) { 28.dp.toPx() }
                                alpha = if (isPullRefreshing) 1f else pullFraction.coerceIn(0.25f, 1f)
                            }
                            .size(44.dp)
                            .border(1.dp, style.borderTopColor.copy(alpha = 0.55f), CircleShape)
                            .testTag("pull_to_refresh_indicator")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isPullRefreshing) {
                                CircularProgressIndicator(
                                    color = style.palette.primary,
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = strings.reloadPage,
                                    tint = if (pullFraction >= 1f) style.palette.primary else style.textSecondary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer { rotationZ = pullFraction * 260f }
                                )
                            }
                        }
                    }
                }

                // ---- Floating Draggable Video Assistant Buttons near Playing Video / Live Stream / Direct Media ----
                val isDirectMediaPage = remember(activePageUrlForFab) {
                    (activePageUrlForFab.startsWith("http://", true) || activePageUrlForFab.startsWith("https://", true)) &&
                        MediaSniffer.isLikelyVideoUrl(activePageUrlForFab)
                }
                val activeVideoUrlForAssistant = remember(webVideoState.src, detectedVideos, activePageUrlForFab, isDirectMediaPage) {
                    val direct = webVideoState.src.trim()
                    val pageMatches = detectedVideos.filter { matchesCurrentPage(it.pageUrl, activePageUrlForFab) }
                    val masterHls = pageMatches
                        .flatMap { listOf(it.primaryUrl) + it.qualities.filterNot { q -> q.isAudioOnly }.map { q -> q.url } }
                        .firstOrNull { u ->
                            val l = u.lowercase()
                            (l.startsWith("http://") || l.startsWith("https://")) &&
                                MediaSniffer.isHlsUrl(u) &&
                                (l.contains("master") || l.contains("playlist") || l.contains("index") || !Regex("""\d{3,4}x\d{3,4}""").containsMatchIn(l))
                        }
                    when {
                        !masterHls.isNullOrBlank() -> masterHls
                        direct.startsWith("http://", true) || direct.startsWith("https://", true) -> direct
                        isDirectMediaPage -> activePageUrlForFab.trim()
                        else -> {
                            val bestQuality = pageMatches
                                .flatMap { it.qualities }
                                .filter { q ->
                                    !q.isAudioOnly && (q.url.startsWith("http://", true) || q.url.startsWith("https://", true))
                                }
                                .sortedWith(
                                    compareByDescending<VideoQualityOption> { q ->
                                        val lower = q.url.lowercase()
                                        if (lower.contains(".m3u8") || lower.contains(".mp4")) 1 else 0
                                    }.thenByDescending { it.height }
                                )
                                .firstOrNull()
                                ?.url
                            bestQuality?.takeIf { it.isNotBlank() }
                                ?: pageMatches
                                    .firstOrNull { it.primaryUrl.startsWith("http://", true) || it.primaryUrl.startsWith("https://", true) }
                                    ?.primaryUrl
                                    .orEmpty()
                        }
                    }
                }
                val resolveWebAssistantMedia: () -> VideoAssistantMedia? = {
                    val url = activeVideoUrlForAssistant
                    if (url.isBlank()) {
                        null
                    } else {
                        val pageUrl = activePageUrlForFab.ifBlank { url }
                        val cookies = runCatching { CookieManager.getInstance().getCookie(pageUrl) }.getOrNull()
                        val ua = runCatching { webViewRef?.settings?.userAgentString }.getOrNull()
                        val rawHeaders = buildMap {
                            put("Referer", pageUrl)
                            if (!cookies.isNullOrBlank()) put("Cookie", cookies)
                            if (!ua.isNullOrBlank()) put("User-Agent", ua)
                        }
                        val headers = qualityHeadersForUrl(url, rawHeaders)
                        val fallbackTitle = if (isDirectMediaPage) {
                            url.substringBefore('?').substringAfterLast('/').ifBlank { "Video" }
                        } else {
                            "Video"
                        }
                        val pageVariants = buildList {
                            detectedVideos
                                .filter { matchesCurrentPage(it.pageUrl, activePageUrlForFab) }
                                .forEach { video ->
                                    video.qualities.forEach { q ->
                                        q.toAssistantVariant()?.let { add(it) }
                                    }
                                    val pUrl = video.primaryUrl.trim()
                                    if (pUrl.startsWith("http://", true) || pUrl.startsWith("https://", true)) {
                                        val inferred = FormatUtils.guessQualityLabelFromUrl(pUrl)
                                        add(
                                            VideoQualityVariant(
                                                id = pUrl,
                                                label = formatQualityLabel(inferred.second, inferred.first, 0L),
                                                url = pUrl,
                                                height = inferred.second,
                                                bitrateBps = FormatUtils.referenceBitrateForHeight(inferred.second),
                                                isHls = MediaSniffer.isHlsUrl(pUrl)
                                            )
                                        )
                                    }
                                }
                        }.distinctBy { it.url }

                        VideoAssistantMedia(
                            id = "web_${url.hashCode()}",
                            title = webVideoState.title.ifBlank { pageTitle }.ifBlank { fallbackTitle },
                            uriString = url,
                            headers = headers,
                            isLive = webVideoState.isLive,
                            startPositionMs = webVideoState.currentTimeSec * 1000L,
                            sourcePageUrl = pageUrl,
                            qualities = pageVariants
                        )
                    }
                }

                val showIframeFallback = !webVideoState.visible &&
                    webVideoState.hasLargeIframe &&
                    activeVideoUrlForAssistant.isNotBlank()
                val showVaFloating = videoAssistantEnabled &&
                    isBrowserActive &&
                    isVisible &&
                    customFullscreenView == null &&
                    (webVideoState.visible || isDirectMediaPage || showIframeFallback)
                val rawAnchorYPx = when {
                    webVideoState.visible -> webVideoState.rectBottomRatio * viewportHeightPx + with(density) { 8.dp.toPx() }
                    showIframeFallback -> webVideoState.iframeBottomRatio * viewportHeightPx + with(density) { 8.dp.toPx() }
                    else -> viewportHeightPx * 0.42f
                }
                val anchorYPx = rawAnchorYPx
                    .coerceIn(with(density) { 12.dp.toPx() }, (viewportHeightPx - with(density) { 92.dp.toPx() }).coerceAtLeast(12f))

                VideoAssistantFloatingButtons(
                    visible = showVaFloating,
                    isLive = webVideoState.isLive,
                    strings = vaStrings,
                    onFullScreen = {
                        val media = resolveWebAssistantMedia()
                        if (media != null) {
                            runCatching { webViewRef?.evaluateJavascript("window.__vaPauseActiveVideo && window.__vaPauseActiveVideo()", null) }
                            onLaunchVideoAssistant(media, false)
                        } else {
                            runCatching {
                                webViewRef?.evaluateJavascript("window.__vaFullscreenActiveVideo && window.__vaFullscreenActiveVideo()", null)
                            }
                        }
                    },
                    onPopupPlayer = {
                        val media = resolveWebAssistantMedia()
                        if (media != null) {
                            runCatching { webViewRef?.evaluateJavascript("window.__vaPauseActiveVideo && window.__vaPauseActiveVideo()", null) }
                            onLaunchVideoAssistant(media, true)
                        } else {
                            triggerDomScan(false)
                            onShowMessage(vaStrings.streamUnavailableHint)
                            runCatching {
                                webViewRef?.evaluateJavascript("window.__vaFullscreenActiveVideo && window.__vaFullscreenActiveVideo()", null)
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 12.dp)
                        .offset {
                            IntOffset(
                                x = vaDragOffsetX.roundToInt().coerceIn(-(viewportWidthPx * 0.72f).roundToInt(), 0),
                                y = (anchorYPx + vaDragOffsetY).roundToInt()
                                    .coerceIn(0, (viewportHeightPx - with(density) { 64.dp.toPx() }).roundToInt().coerceAtLeast(0))
                            )
                        }
                        .pointerInput(activeTabId) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                vaDragOffsetX += dragAmount.x
                                vaDragOffsetY += dragAmount.y
                            }
                        }
                )

                // ---- Circular Download FAB (hidden until a video is actually detected on the page) ----
                androidx.compose.animation.AnimatedVisibility(
                    visible = isBrowserActive && isVisible && currentPageQualityCount > 0,
                    enter = fadeIn() + scaleIn(initialScale = 0.72f),
                    exit = fadeOut() + scaleOut(targetScale = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 10.dp,
                            bottom = if (isDockedBottomBar) 62.dp else bottomContentPadding + 10.dp
                        )
                ) {
                    FloatingDownloadFab(
                        count = currentPageQualityCount,
                        isProbing = isProbingPage,
                        onClick = { onShowDetectedSheet() }
                    )
                }
            }

            if (!isBrowserActive) {
                val filteredVideos = remember(detectedVideos) {
                    detectedVideos.mapNotNull { video ->
                        val bigQualities = video.qualities.filterNot { q ->
                            q.sizeBytes != null && q.sizeBytes in 1L..1_499_999L
                        }
                        if (bigQualities.isEmpty()) null else video.copy(qualities = bigQualities)
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 8.dp,
                        bottom = bottomContentPadding + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // ---- Popular Sites Row with Brand Logos ----
                    item(key = "popular_sites") {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(defaultPopularSites, key = { it.name }) { site ->
                                PopularSiteShortcut(
                                    site = site,
                                    onClick = { onOpenUrl(site.url, true) }
                                )
                            }
                        }
                    }

                    // ---- Recently Used Websites Row (up to 5 sites) ----
                    item(key = "recent_sites") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.recentSitesTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = style.textSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                                if (recentSites.isNotEmpty()) {
                                    IconButton(
                                        onClick = { showClearAllRecentDialog = true },
                                        modifier = Modifier.testTag("clear_recent_sites_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = strings.clearRecentSites,
                                            tint = style.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            if (recentSites.isEmpty()) {
                                Text(
                                    text = strings.noHistoryYet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = style.textMuted,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                )
                            } else {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(recentSites.take(5), key = { it.host }) { site ->
                                        RecentSiteShortcut(
                                            site = site,
                                            onClick = { onOpenUrl(site.url, true) },
                                            onLongClick = { selectedRecentForMenu = site }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ---- Merged Detected Video Links (only shown when extracted videos exist) ----
                    if (filteredVideos.isNotEmpty()) {
                        item(key = "detected_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.detectedVideosTitle} (${filteredVideos.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = style.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                IconButton(
                                    onClick = onClearDetected,
                                    modifier = Modifier.testTag("clear_detected_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = strings.clearDetectedLinks,
                                        tint = style.textSecondary
                                    )
                                }
                            }
                        }

                        items(filteredVideos, key = { it.id }) { video ->
                            DetectedVideoCard(
                                video = video,
                                defaultCodec = defaultCodec,
                                onDownload = { quality -> onDownloadQuality(video, quality) },
                                onCopyLink = onCopyLink,
                                onShareLink = { url -> onShareLink(url, video.title) },
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Long-press action bar/sheet for a single Recent Site item
    val activeRecent = selectedRecentForMenu
    if (activeRecent != null) {
        val isFa = strings.lang.name == "FA"
        AlertDialog(
            onDismissRequest = { selectedRecentForMenu = null },
            containerColor = if (style.isDark) Color(0xF0161C26) else Color.White,
            titleContentColor = style.textPrimary,
            textContentColor = style.textSecondary,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = activeRecent.title.ifBlank { activeRecent.host },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = activeRecent.host,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = style.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(style.palette.primary.copy(alpha = 0.12f))
                            .clickable {
                                selectedRecentForMenu = null
                                onOpenUrl(activeRecent.url, true)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("recent_site_action_open"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = style.palette.primary, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isFa) "باز کردن سایت" else "Open website",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = style.textPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StatusError.copy(alpha = 0.12f))
                            .clickable {
                                selectedRecentForMenu = null
                                onDeleteRecentSite(activeRecent)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("recent_site_action_delete_one"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = StatusError, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isFa) "حذف این مورد از تاریخچه" else "Remove from history",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = StatusError
                        )
                    }
                    HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 2.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedRecentForMenu = null
                                showClearAllRecentDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("recent_site_action_delete_all"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = style.textSecondary, modifier = Modifier.size(20.dp))
                        Text(
                            text = strings.clearRecentSites,
                            style = MaterialTheme.typography.bodyMedium,
                            color = style.textSecondary
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedRecentForMenu = null }) {
                    Text(if (isFa) "بستن" else "Close", color = style.textSecondary)
                }
            }
        )
    }

    // Confirmation dialog for clearing all recent history via trash icon
    if (showClearAllRecentDialog) {
        val isFa = strings.lang.name == "FA"
        AlertDialog(
            onDismissRequest = { showClearAllRecentDialog = false },
            containerColor = if (style.isDark) Color(0xF0161C26) else Color.White,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = StatusError,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = strings.clearRecentSites,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = style.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isFa) "همه سایت‌های اخیر و تاریخچه نمایش‌داده‌شده پاک شوند؟" else "Delete all recent websites from history?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllRecentDialog = false
                        onClearRecentSites()
                    },
                    modifier = Modifier.testTag("confirm_clear_all_recent_btn")
                ) {
                    Text(if (isFa) "پاک کردن همه" else "Clear all", color = StatusError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllRecentDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel", color = style.textSecondary)
                }
            }
        )
    }

    val fsView = customFullscreenView
    if (fsView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            androidx.compose.runtime.key(fsView) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                            (fsView.parent as? android.view.ViewGroup)?.removeView(fsView)
                            addView(
                                fsView,
                                FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    onRelease = { container ->
                        runCatching {
                            fsView.keepScreenOn = false
                            container.removeView(fsView)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            WebVideoFullscreenControlsOverlay(
                title = webVideoState.title.ifBlank { pageTitle }.ifBlank { "Video" },
                strings = vaStrings,
                onCast = {
                    val pageUrl = activePageUrlForFab.ifBlank { webVideoState.src }
                    openCastOrShare(context, webVideoState.src.ifBlank { pageUrl }, webVideoState.title.ifBlank { pageTitle })
                },
                onRotate = { toggleScreenOrientation(context) },
                onExitFullscreen = {
                    runCatching { customViewCallback?.onCustomViewHidden() }
                    customFullscreenView?.keepScreenOn = false
                    customFullscreenView = null
                    customViewCallback = null
                    setLandscapeOrientation(context, false)
                }
            )
        }
    }
    }
}

@Composable
private fun FloatingDownloadFab(
    count: Int,
    isProbing: Boolean,
    onClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val isReady = count > 0
    val pulseTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "fab_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.22f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1150),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "fab_scale"
    )
    val ringAlpha by pulseTransition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.06f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1150),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "fab_alpha"
    )

    val readyBrush = Brush.linearGradient(
        listOf(Color(0xFFFF3B5C), Color(0xFFE53935))
    )
    val probingBrush = Brush.linearGradient(
        listOf(Color(0xFF2196F3), style.palette.primary)
    )
    val idleBrush = Brush.linearGradient(
        listOf(Color(0xFF8C96A6).copy(alpha = 0.78f), Color(0xFF707A8A).copy(alpha = 0.78f))
    )

    Box(
        modifier = Modifier.size(72.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isReady) {
            Box(
                modifier = Modifier
                    .size((56f * ringScale).dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B5C).copy(alpha = ringAlpha))
            )
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = if (isReady) 10.dp else 6.dp,
            modifier = Modifier
                .size(56.dp)
                .testTag("detected_videos_floating_pill")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        when {
                            isReady -> readyBrush
                            isProbing -> probingBrush
                            else -> idleBrush
                        }
                    )
                    .border(
                        width = 1.4.dp,
                        color = Color.White.copy(alpha = if (isReady || isProbing) 0.75f else 0.35f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isProbing && !isReady) {
                    CircularProgressIndicator(
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = when {
                            isReady -> strings.showDownloadLinksDesc(count)
                            isProbing -> strings.checkingQualitiesDesc
                            else -> strings.scanPageVideoDesc
                        },
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Thin spinning halo when additional qualities are still resolving alongside an already-ready video
        if (isProbing && isReady) {
            CircularProgressIndicator(
                color = Color(0xFF2196F3),
                trackColor = Color.Transparent,
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(63.dp)
            )
        }

        // Quality count badge when ready
        if (isReady) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(21.dp)
                    .clip(CircleShape)
                    .background(style.palette.primary)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (count > 9) "9+" else count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
