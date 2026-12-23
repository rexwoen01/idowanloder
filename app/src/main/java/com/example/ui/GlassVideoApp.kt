package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.data.model.DownloadStatus
import com.example.data.model.LocalAppStrings
import com.example.data.model.stringsFor
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.components.LiquidGlassNavRail
import com.example.ui.screens.BrowserExtractorScreen
import com.example.ui.screens.BrowserToolsSideDrawer
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.LanguageOnboardingScreen
import com.example.ui.screens.LiquidGlassSettingsScreen
import com.example.ui.screens.QualityDetailSheet
import com.example.ui.theme.GlassVideoTheme

@Composable
fun GlassVideoApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val browserTabs by viewModel.browserTabs.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val recentSites by viewModel.recentSites.collectAsStateWithLifecycle()
    val activeBrowserTabId by viewModel.activeBrowserTabId.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val browserUrl by viewModel.browserUrl.collectAsStateWithLifecycle()
    val browserPageTitle by viewModel.browserPageTitle.collectAsStateWithLifecycle()
    val isBrowserActive by viewModel.isBrowserActive.collectAsStateWithLifecycle()
    val desktopMode by viewModel.desktopMode.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val isProbingPage by viewModel.isProbingPage.collectAsStateWithLifecycle()
    val detectedVideos by viewModel.detectedVideos.collectAsStateWithLifecycle()
    val showQualitySheet by viewModel.showQualitySheet.collectAsStateWithLifecycle()
    val showTabsSheet by viewModel.showTabsSheet.collectAsStateWithLifecycle()
    val openBookmarksInitially by viewModel.openBookmarksInitially.collectAsStateWithLifecycle()
    val showToolsSheet by viewModel.showToolsSheet.collectAsStateWithLifecycle()
    val tabFeedback by viewModel.tabFeedback.collectAsStateWithLifecycle()
    val clipboardSuggestion by viewModel.clipboardSuggestion.collectAsStateWithLifecycle()
    val downloadFilter by viewModel.downloadFilter.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    val appStrings = remember(settings.appLanguage) { stringsFor(settings.appLanguage) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
        }
    }
    val totalUsedBytes = remember(downloads) {
        viewModel.totalDownloadedBytes(downloads)
    }
    val isCurrentBookmarked = remember(bookmarks, browserUrl) {
        browserUrl.isNotBlank() && bookmarks.any { it.url == browserUrl }
    }

    GlassVideoTheme(settings = settings) {
        CompositionLocalProvider(
            LocalAppStrings provides appStrings,
            LocalLayoutDirection provides settings.appLanguage.layoutDirection
        ) {
        if (!settingsLoaded) {
            LiquidGlassBackground {}
        } else if (!settings.hasSelectedLanguage) {
            LanguageOnboardingScreen(
                initialLanguage = settings.appLanguage,
                onLanguageSelected = { viewModel.updateAppLanguage(it) }
            )
        } else {
        LiquidGlassBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpanded = maxWidth >= 840.dp
                val isDockedBrowser = !isExpanded && selectedTab == AppTab.BROWSER && isBrowserActive
                val bottomNavPadding = if (isExpanded) 18.dp else if (isDockedBrowser) 0.dp else 72.dp

                Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isExpanded) {
                        LiquidGlassNavRail(
                            selectedTab = selectedTab,
                            onTabSelected = viewModel::selectTab,
                            detectedCount = detectedVideos.size,
                            activeDownloadCount = activeDownloadCount,
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(12.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentMod = if (isExpanded && selectedTab != AppTab.BROWSER) {
                            Modifier.widthIn(max = 760.dp)
                        } else {
                            Modifier.fillMaxSize()
                        }

                        val totalQualityCount = remember(detectedVideos) {
                            detectedVideos.sumOf { it.qualities.size.coerceAtLeast(1) }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            // Keep BrowserExtractorScreen permanently mounted so WebViews stay alive
                            // with zero reloads when switching between Browser, Downloads, and Settings.
                            val isBrowserTabVisible = selectedTab == AppTab.BROWSER
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = if (isBrowserTabVisible) 1f else 0f }
                            ) {
                                BrowserExtractorScreen(
                                    activeTabId = activeBrowserTabId,
                                    isVisible = isBrowserTabVisible,
                                    currentUrl = browserUrl,
                                    isBrowserActive = isBrowserActive,
                                    desktopMode = desktopMode,
                                    isAnalyzing = isAnalyzing,
                                    isProbingPage = isProbingPage,
                                    detectedCount = totalQualityCount,
                                    openTabCount = browserTabs.size,
                                    isCurrentBookmarked = isCurrentBookmarked,
                                    clipboardSuggestion = clipboardSuggestion,
                                    browserNavCommands = viewModel.browserNavCommand,
                                    browserLoadEvents = viewModel.browserLoadEvents,
                                    browserTabLifecycleEvents = viewModel.browserTabLifecycle,
                                    detectedVideos = detectedVideos,
                                    recentSites = recentSites,
                                    defaultCodec = settings.defaultCodec,
                                    adBlockerEnabled = settings.adBlockerEnabled,
                                    isDockedBottomBar = isDockedBrowser,
                                    onOpenUrl = viewModel::openUrlInBrowser,
                                    onExtractDirect = { viewModel.extractFromUrl(it, switchToLinksOnSuccess = true) },
                                    onCloseBrowser = viewModel::closeBrowserToHome,
                                    onToggleDesktopMode = viewModel::toggleDesktopMode,
                                    onStreamCaptured = viewModel::onWebStreamCaptured,
                                    onDomScanResult = viewModel::onDomScanResult,
                                    onShowDetectedSheet = { viewModel.setShowQualitySheet(true) },
                                    onOpenTabsSheet = { viewModel.setShowTabsSheet(true) },
                                    onOpenToolsSheet = { viewModel.setShowToolsSheet(true) },
                                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                    onToggleBookmark = viewModel::toggleBookmark,
                                    onPageMetaUpdated = viewModel::updateActiveTabMeta,
                                    onAcceptClipboard = viewModel::acceptClipboardSuggestion,
                                    onDismissClipboard = viewModel::dismissClipboardSuggestion,
                                    onDownloadQuality = { video, quality -> viewModel.startDownload(video, quality) },
                                    onCopyLink = viewModel::copyToClipboard,
                                    onShareLink = viewModel::shareUrl,
                                    onClearDetected = viewModel::clearDetectedVideos,
                                    onClearRecentSites = viewModel::clearRecentSites,
                                    bottomContentPadding = bottomNavPadding
                                )
                            }

                            if (!isBrowserTabVisible) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    awaitPointerEvent()
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    LiquidGlassBackground {
                                        Box(
                                            modifier = contentMod,
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            when (selectedTab) {
                                                AppTab.DOWNLOADS -> DownloadsScreen(
                                                    downloads = downloads,
                                                    filter = downloadFilter,
                                                    totalUsedBytes = totalUsedBytes,
                                                    onFilterChange = viewModel::setDownloadFilter,
                                                    onOpenFile = viewModel::openDownload,
                                                    onPause = viewModel::pauseDownload,
                                                    onResume = viewModel::resumeDownload,
                                                    onCancel = viewModel::cancelDownload,
                                                    onRetry = viewModel::retryDownload,
                                                    onDelete = viewModel::deleteDownload,
                                                    onCopyUrl = viewModel::copyToClipboard,
                                                    turboEnabled = settings.turboDownloadEnabled,
                                                    bottomContentPadding = bottomNavPadding
                                                )

                                                AppTab.SETTINGS -> LiquidGlassSettingsScreen(
                                                    settings = settings,
                                                    onSelectPreset = viewModel::updateThemePreset,
                                                    onCustomHueChange = viewModel::updateCustomHue,
                                                    onDarkModeChange = viewModel::updateDarkMode,
                                                    onGlassOpacityChange = viewModel::updateGlassOpacity,
                                                    onGlowIntensityChange = viewModel::updateGlowIntensity,
                                                    onSaveLocationModeChange = viewModel::updateSaveLocationMode,
                                                    onCustomFolderPicked = viewModel::onCustomFolderPicked,
                                                    onResetFolder = viewModel::resetSaveFolder,
                                                    onSubfolderNameSave = viewModel::updateSubfolderName,
                                                    onWifiOnlyChange = viewModel::updateWifiOnly,
                                                    onClipboardDetectChange = viewModel::updateAutoDetectClipboard,
                                                    onNotificationsChange = viewModel::updateNotifications,
                                                    onDefaultCodecChange = viewModel::updateDefaultCodec,
                                                    onLanguageChange = viewModel::updateAppLanguage,
                                                    onTurboDownloadChange = viewModel::updateTurboDownload,
                                                    onClearCache = viewModel::clearBrowserCache,
                                                    onClearHistory = viewModel::clearDownloadHistory,
                                                    updateCheckResult = updateCheckResult,
                                                    onUpdateFeedUrlSave = { url ->
                                                        viewModel.updateUpdateFeedUrl(url)
                                                        viewModel.emitMessage(appStrings.updateFeedSavedMsg)
                                                    },
                                                    onCheckForUpdates = { url -> viewModel.checkForUpdates(url) },
                                                    onOpenUpdateUrl = viewModel::openUpdateUrl,
                                                    bottomContentPadding = bottomNavPadding
                                                )

                                                AppTab.BROWSER -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // In active browser mode, dock the bar strictly BELOW the WebView so fixed
                // website bottom tab bars remain completely visible and tappable.
                if (isDockedBrowser) {
                    LiquidGlassBottomBar(
                        selectedTab = selectedTab,
                        onTabSelected = viewModel::selectTab,
                        detectedCount = detectedVideos.size,
                        activeDownloadCount = activeDownloadCount,
                        docked = true
                    )
                }
                }

                // Floating Soft Glass pill bottom bar on Home / Downloads / Settings
                if (!isExpanded && !isDockedBrowser) {
                    LiquidGlassBottomBar(
                        selectedTab = selectedTab,
                        onTabSelected = viewModel::selectTab,
                        detectedCount = detectedVideos.size,
                        activeDownloadCount = activeDownloadCount,
                        docked = false,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Snackbar positioned cleanly above bottom navigation bar
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (isExpanded) 18.dp else if (isDockedBrowser) 66.dp else 80.dp,
                            start = 16.dp,
                            end = 16.dp
                        )
                )

                // In-browser detected quality selector sheet (prioritize current page's videos)
                val sheetVideos = remember(detectedVideos, browserUrl, isBrowserActive) {
                    if (!isBrowserActive || browserUrl.isBlank()) {
                        detectedVideos
                    } else {
                        val normCurrent = browserUrl.substringBefore('#').trimEnd('/').lowercase()
                        val matching = detectedVideos.filter { v ->
                            val normPage = v.pageUrl.substringBefore('#').trimEnd('/').lowercase()
                            normPage == normCurrent ||
                                (normPage.substringBefore('?') == normCurrent.substringBefore('?') &&
                                    !normCurrent.contains("viewkey=") &&
                                    !normCurrent.contains("?v="))
                        }
                        if (matching.isNotEmpty()) matching else detectedVideos
                    }
                }
                if (showQualitySheet && sheetVideos.isNotEmpty()) {
                    QualityDetailSheet(
                        detectedVideos = sheetVideos,
                        defaultCodec = settings.defaultCodec,
                        onDismiss = { viewModel.setShowQualitySheet(false) },
                        onDownloadQuality = { video, quality, customTitle ->
                            viewModel.startDownload(video, quality, customTitle)
                        },
                        onCopyLink = viewModel::copyToClipboard,
                        onShareLink = viewModel::shareUrl
                    )
                }

                // Floating micro-animation graphic pill after tab add/remove/clear (when drawer is closed)
                com.example.ui.screens.AutoHideTabFeedbackOverlay(
                    event = if (!showTabsSheet) tabFeedback else null,
                    onExpire = viewModel::clearTabFeedback,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 86.dp)
                )

                // Soft Glass LEFT Side Drawer for open tabs & favorite sites
                com.example.ui.screens.TabsSideDrawer(
                    visible = showTabsSheet,
                    tabs = browserTabs,
                    bookmarks = bookmarks,
                    activeTabId = activeBrowserTabId,
                    tabFeedback = tabFeedback,
                    onSelectTab = viewModel::switchToBrowserTab,
                    onCloseTab = viewModel::closeBrowserTab,
                    onCloseAllTabs = viewModel::closeAllTabs,
                    onNewTab = viewModel::startNewBlankTab,
                    onToggleBookmark = viewModel::toggleBookmark,
                    onOpenBookmark = { bm ->
                        viewModel.setShowTabsSheet(false)
                        viewModel.openUrlInBrowser(bm.url, forceNewTab = true)
                    },
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onClearAllBookmarks = viewModel::clearAllBookmarks,
                    onBrowserBack = { viewModel.emitBrowserNavCommand(BrowserNavCommand.BACK) },
                    onBrowserHome = { viewModel.emitBrowserNavCommand(BrowserNavCommand.HOME) },
                    onBrowserForward = { viewModel.emitBrowserNavCommand(BrowserNavCommand.FORWARD) },
                    initialShowBookmarks = openBookmarksInitially,
                    onDismiss = { viewModel.setShowTabsSheet(false) }
                )

                // Soft Glass RIGHT Side Drawer for Browser Tools / Quick Settings
                BrowserToolsSideDrawer(
                    visible = showToolsSheet,
                    isBrowserActive = isBrowserActive,
                    isCurrentBookmarked = isCurrentBookmarked,
                    desktopMode = desktopMode,
                    adBlockerEnabled = settings.adBlockerEnabled,
                    recentSites = recentSites,
                    onBack = { viewModel.emitBrowserNavCommand(BrowserNavCommand.BACK) },
                    onForward = { viewModel.emitBrowserNavCommand(BrowserNavCommand.FORWARD) },
                    onToggleBookmark = {
                        if (browserUrl.isNotBlank()) {
                            viewModel.toggleBookmark(browserUrl, browserPageTitle)
                        }
                    },
                    onRefresh = { viewModel.emitBrowserNavCommand(BrowserNavCommand.REFRESH) },
                    onNewTab = viewModel::startNewBlankTab,
                    onOpenBookmarks = { viewModel.setShowTabsSheet(true, openBookmarks = true) },
                    onOpenRecentSite = { url -> viewModel.openUrlInBrowser(url, forceNewTab = true) },
                    onToggleDesktopMode = viewModel::toggleDesktopMode,
                    onToggleAdBlocker = viewModel::toggleAdBlocker,
                    onScanVideo = { viewModel.emitBrowserNavCommand(BrowserNavCommand.SCAN_VIDEO) },
                    onCopyPageLink = {
                        if (browserUrl.isNotBlank()) viewModel.copyToClipboard(browserUrl)
                    },
                    onClearCache = viewModel::clearBrowserCache,
                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                    onDismiss = { viewModel.setShowToolsSheet(false) }
                )
            }
        }
        }
        }
    }
}
