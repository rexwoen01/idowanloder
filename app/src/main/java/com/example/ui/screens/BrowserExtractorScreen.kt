package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.extractor.AdBlocker
import com.example.data.extractor.MediaSniffer
import com.example.data.local.RecentSiteEntity
import com.example.data.model.DetectedVideo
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
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.flow.SharedFlow
import java.util.concurrent.atomic.AtomicReference

private const val MAX_LIVE_WEBVIEW_TABS = 6

private class PooledTabWebView(
    val tabId: Long,
    val container: PullToRefreshWebViewContainer,
    val pageUrlRef: AtomicReference<String>,
    val pageTitleRef: AtomicReference<String>
) {
    val webView: WebView get() = container.webView
}

private fun destroyPooledTab(entry: PooledTabWebView) {
    runCatching {
        (entry.container.parent as? FrameLayout)?.removeView(entry.container)
        entry.webView.stopLoading()
        entry.webView.loadUrl("about:blank")
        entry.webView.destroy()
    }
}

private fun normalizePageKey(url: String): String =
    url.substringBefore('#').trimEnd('/').lowercase()

private fun matchesCurrentPage(videoPageUrl: String, activePageUrl: String): Boolean {
    if (activePageUrl.isBlank()) return false
    if (videoPageUrl.isBlank()) return true
    val normActive = normalizePageKey(activePageUrl)
    val normVideo = normalizePageKey(videoPageUrl)
    if (normActive == normVideo) return true
    val hasSpecificQuery = normActive.contains("viewkey=") || normActive.contains("?v=") || normActive.contains("&v=")
    if (!hasSpecificQuery && normActive.substringBefore('?') == normVideo.substringBefore('?')) {
        return true
    }
    return false
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserExtractorScreen(
    activeTabId: Long?,
    isVisible: Boolean = true,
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
    onAcceptClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    onDownloadQuality: (DetectedVideo, VideoQualityOption) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String, String) -> Unit,
    onClearDetected: () -> Unit,
    onClearRecentSites: () -> Unit,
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
    var lastAppliedDesktopMode by remember { mutableStateOf(desktopMode) }

    val refreshTriggerPx = remember(density) { with(density) { 75.dp.toPx() } }

    // Thread-safe page metadata mirrored from main thread for shouldInterceptRequest (runs on Chromium IO thread!)
    val safePageUrlRef = remember { AtomicReference(currentUrl) }
    val safePageTitleRef = remember { AtomicReference("") }
    LaunchedEffect(currentUrl) {
        if (currentUrl.isNotBlank()) safePageUrlRef.set(currentUrl)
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
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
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
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    if (activeTabIdRef.get() != tabId) return@setOnScrollChangeListener
                    val dy = scrollY - oldScrollY
                    if (scrollY <= 40 || dy < -14) {
                        if (!showTopBar) showTopBar = true
                    } else if (dy > 26 && scrollY > 120 && !isUrlFocused) {
                        if (showTopBar) showTopBar = false
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        if (activeTabIdRef.get() != tabId) return
                        pageProgress = newProgress
                        if (newProgress >= 92 && isPullRefreshing) {
                            isPullRefreshing = false
                            pullOffsetPx = 0f
                        }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) {
                            tabPageTitleRef.set(title)
                            if (activeTabIdRef.get() == tabId) {
                                pageTitle = title
                                safePageTitleRef.set(title)
                                val activeUrl = tabPageUrlRef.get().orEmpty()
                                if (activeUrl.isNotBlank()) {
                                    onPageMetaUpdated(activeUrl, title)
                                }
                            }
                        }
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
                            if (activeTabIdRef.get() == tabId) {
                                addressText = url
                                safePageUrlRef.set(url)
                                showTopBar = true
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
                            if (activeTabIdRef.get() == tabId) {
                                addressText = url
                                safePageUrlRef.set(url)
                                onPageMetaUpdated(url, tabPageTitleRef.get().orEmpty())
                            }
                            runCatching {
                                view?.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                                    if (!raw.isNullOrBlank() && raw.contains("\"url\"")) {
                                        onDomScanResult(raw, url, false)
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
                            // 1) Block known ad/tracker hosts when Ad Blocker is enabled (never blocks video CDNs)
                            if (adBlockerEnabledRef.get() && AdBlocker.isAdRequest(reqUrl)) {
                                return AdBlocker.emptyResponse()
                            }
                            // 2) Capture video streams and playlists
                            runCatching {
                                val accept = request?.requestHeaders?.get("Accept").orEmpty()
                                if (MediaSniffer.isLikelyVideoUrl(reqUrl) ||
                                    MediaSniffer.isLikelyVideoMime(accept) ||
                                    MediaSniffer.isLikelyMediaConfigUrl(reqUrl)
                                ) {
                                    val activePage = tabPageUrlRef.get().orEmpty()
                                    val activeTitle = tabPageTitleRef.get().orEmpty()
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
    val currentPageQualityCount = remember(detectedVideos, activePageUrlForFab) {
        detectedVideos
            .filter { matchesCurrentPage(it.pageUrl, activePageUrlForFab) }
            .sumOf { it.qualities.size.coerceAtLeast(1) }
    }

    LaunchedEffect(activeTabId, isBrowserActive, isVisible, hostFrameRef) {
        val host = hostFrameRef ?: return@LaunchedEffect
        val tid = activeTabId
        host.visibility = if (isVisible && isBrowserActive && tid != null) {
            android.view.View.VISIBLE
        } else {
            android.view.View.GONE
        }
        if (!isBrowserActive || tid == null) {
            webViewRef?.onPause()
            return@LaunchedEffect
        }
        val pooled = getOrCreatePooledTab(tid, currentUrl)
        val prevView = if (host.childCount > 0) host.getChildAt(0) else null
        if (prevView !== pooled.container) {
            // Pause previous tab without destroying or reloading it
            (prevView as? PullToRefreshWebViewContainer)?.webView?.onPause()
            host.removeAllViews()
            (pooled.container.parent as? FrameLayout)?.removeView(pooled.container)
            host.addView(
                pooled.container,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
        }
        webViewRef = pooled.webView
        ptrContainerRef = pooled.container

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
        showTopBar = true
        isPullRefreshing = false
        pullOffsetPx = 0f

        if (isVisible) {
            pooled.webView.onResume()
        } else {
            pooled.webView.onPause()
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
                pooled.webView.loadUrl(event.url)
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
                    isPullRefreshing = true
                    runCatching { wv.reload() }
                }
                BrowserNavCommand.SCAN_VIDEO -> triggerDomScan(true)
                BrowserNavCommand.HOME -> Unit
            }
        }
    }

    // Intercept system back button only when the browser tab and webpage are actually visible
    BackHandler(enabled = isVisible && isBrowserActive) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onCloseBrowser()
        }
    }

    // Periodically scan for dynamically injected <video> players while actively viewing a webpage
    LaunchedEffect(isVisible, isBrowserActive, webViewRef) {
        if (!isVisible || !isBrowserActive) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(4500L)
            val wv = webViewRef ?: break
            val url = runCatching { wv.url }.getOrNull().orEmpty()
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                runCatching {
                    wv.evaluateJavascript(MediaSniffer.domExtractorScript) { raw ->
                        if (!raw.isNullOrBlank() && raw.contains("\"url\"")) {
                            onDomScanResult(raw, url, false)
                        }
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
                if (isBrowserActive && !wv.url.isNullOrBlank() && wv.url != "about:blank") {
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

            Box(modifier = webBoxModifier) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).also {
                            it.visibility = if (isVisible && isBrowserActive) android.view.View.VISIBLE else android.view.View.GONE
                            hostFrameRef = it
                        }
                    },
                    update = { host ->
                        hostFrameRef = host
                        host.visibility = if (isVisible && isBrowserActive) android.view.View.VISIBLE else android.view.View.GONE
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

                // ---- 3-State Circular Download FAB (Idle gray • Probing spinning ring • Ready bright red) ----
                if (isBrowserActive) {
                    Box(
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
                            onClick = {
                                if (currentPageQualityCount > 0) {
                                    onShowDetectedSheet()
                                } else {
                                    triggerDomScan(true)
                                }
                            }
                        )
                    }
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
                            Text(
                                text = strings.recentSitesTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = style.textSecondary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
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
                                            onClick = { onOpenUrl(site.url, true) }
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
