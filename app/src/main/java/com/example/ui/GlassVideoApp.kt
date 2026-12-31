package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.data.model.DownloadStatus
import com.example.data.model.LocalAppStrings
import com.example.data.model.stringsFor
import com.example.data.updater.UpdateCheckResult
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassNavRail
import com.example.ui.components.LiquidGlassPrimaryButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.model.admStringsFor
import com.example.ui.screens.AdmInteractiveDrawersHost
import com.example.ui.screens.BrowserExtractorScreen
import com.example.ui.screens.BrowserToolsSideDrawer
import com.example.ui.screens.LanguageOnboardingScreen
import com.example.ui.screens.LiquidGlassSettingsScreen
import com.example.ui.screens.OnboardingPersonalizationScreen
import com.example.ui.screens.UnifiedDownloadsScreen
import com.example.data.local.DownloadEntity
import com.example.ui.screens.QualityDetailSheet
import com.example.ui.screens.VideoAssistantMedia
import com.example.ui.screens.VideoAssistantMode
import com.example.ui.screens.VideoAssistantPlayerOverlay
import com.example.ui.screens.openCastOrShare
import com.example.ui.screens.toAssistantMedia
import com.example.ui.screens.toggleScreenOrientation
import com.example.ui.screens.videoAssistantStringsFor
import com.example.ui.theme.GlassVideoTheme
import com.example.ui.theme.LocalGlassStyle

@Composable
fun GlassVideoApp(viewModel: MainViewModel, admViewModel: AdmViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val admDownloads by admViewModel.downloads.collectAsStateWithLifecycle()
    val admSettings by admViewModel.admSettings.collectAsStateWithLifecycle()
    val admShowLeftMenu by admViewModel.showLeftMenuDrawer.collectAsStateWithLifecycle()
    val admShowRightFilter by admViewModel.showRightFilterDrawer.collectAsStateWithLifecycle()
    val admCatFilter by admViewModel.categoryFilter.collectAsStateWithLifecycle()
    val admStatusFilter by admViewModel.statusFilter.collectAsStateWithLifecycle()
    val admTimeFilter by admViewModel.timeFilter.collectAsStateWithLifecycle()
    val admSortOrder by admViewModel.sortOrder.collectAsStateWithLifecycle()
    val admSortDir by admViewModel.sortDirection.collectAsStateWithLifecycle()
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
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    val appStrings = remember(settings.appLanguage) { stringsFor(settings.appLanguage) }
    val admStrings = remember(settings.appLanguage) { admStringsFor(settings.appLanguage) }
    val vaStrings = remember(settings.appLanguage) { videoAssistantStringsFor(settings.appLanguage) }
    val context = LocalContext.current
    var assistantMedia by remember { mutableStateOf<VideoAssistantMedia?>(null) }
    var assistantPopupMode by remember { mutableStateOf(false) }
    var isWebFullscreen by remember { mutableStateOf(false) }

    val admImportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) admViewModel.importLinksFromUri(uri) }
    val admExportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) admViewModel.exportBackupToUri(uri) }

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(settings) {
        admViewModel.syncSharedSettings(settings)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            toastMessage = msg
            toastToken++
        }
    }

    LaunchedEffect(toastToken) {
        if (toastToken > 0 && toastMessage != null) {
            delay(1100L)
            toastMessage = null
        }
    }

    LaunchedEffect(admViewModel) {
        admViewModel.deleteFeedback.collect { ev ->
            viewModel.showDeleteGraphicFeedback(
                label = ev.label,
                cleared = ev.type == TabFeedbackType.CLEARED
            )
        }
    }

    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
        }
    }
    val admActiveCount = remember(admDownloads) {
        admDownloads.count {
            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
        }
    }
    var notifPromptedForDownloads by remember { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(activeDownloadCount + admActiveCount) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notifPromptedForDownloads &&
            (activeDownloadCount + admActiveCount) > 0
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPromptedForDownloads = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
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
                onLanguageSelected = { viewModel.selectOnboardingLanguage(it) }
            )
        } else if (!settings.hasCompletedOnboarding) {
            OnboardingPersonalizationScreen(
                settings = settings,
                onDarkModeChange = viewModel::updateDarkMode,
                onSelectPreset = viewModel::updateThemePreset,
                onAutoCategorizeChange = viewModel::updateAutoCategorize,
                onWifiOnlyChange = viewModel::updateWifiOnly,
                onClipboardDetectChange = viewModel::updateAutoDetectClipboard,
                onNotificationsChange = viewModel::updateNotifications,
                onBackToLanguage = viewModel::backToLanguageOnboarding,
                onFinish = viewModel::completeOnboarding
            )
        } else {
        LiquidGlassBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpanded = maxWidth >= 840.dp
                val hideChrome = isWebFullscreen || (assistantMedia != null && !assistantPopupMode)
                val isDockedBrowser = !isExpanded && selectedTab == AppTab.BROWSER && isBrowserActive && !hideChrome
                val bottomNavPadding = if (isExpanded) 18.dp else if (isDockedBrowser || hideChrome) 0.dp else 72.dp

                Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isExpanded && !hideChrome) {
                        LiquidGlassNavRail(
                            selectedTab = selectedTab,
                            onTabSelected = viewModel::selectTab,
                            detectedCount = detectedVideos.size,
                            activeDownloadCount = activeDownloadCount,
                            admActiveCount = admActiveCount,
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
                        val totalQualityCount = remember(detectedVideos) {
                            detectedVideos.sumOf { it.qualities.size.coerceAtLeast(1) }
                        }

                        // GPU-only directional slide transition between all 4 main tabs.
                        // - Secondary tabs stay mounted (pre-warmed one frame at a time after launch) so switching
                        //   tabs never re-inflates screens or drops frames on the first tap.
                        // - tabTransition.value is read strictly inside graphicsLayer { } so ZERO recompositions
                        //   happen during the slide animation.
                        val style = LocalGlassStyle.current
                        val secondaryBgBrush = remember(style.bgTop, style.bgBottom) {
                            Brush.verticalGradient(colors = listOf(style.bgTop, style.bgBottom))
                        }
                        val isRtl = settings.appLanguage.layoutDirection == LayoutDirection.Rtl
                        var prevTab by remember { mutableStateOf(selectedTab) }
                        var lastTargetTab by remember { mutableStateOf(selectedTab) }
                        var slideStepSign by remember { mutableFloatStateOf(1f) }
                        val tabTransition = remember { Animatable(1f) }
                        var mountedTabs by remember { mutableStateOf(setOf(selectedTab)) }

                        LaunchedEffect(Unit) {
                            val prewarmOrder = listOf(AppTab.DOWNLOADS, AppTab.SETTINGS)
                            for (tab in prewarmOrder) {
                                withFrameNanos {}
                                if (tab !in mountedTabs) {
                                    mountedTabs = mountedTabs + tab
                                }
                            }
                        }

                        val isPendingSwitch = selectedTab != lastTargetTab
                        val effectiveDirSign = if (isPendingSwitch) {
                            val dirSign = if (isRtl) -1f else 1f
                            if (selectedTab.ordinal > lastTargetTab.ordinal) dirSign else -dirSign
                        } else {
                            slideStepSign
                        }
                        val effectivePrevTab = if (isPendingSwitch) lastTargetTab else prevTab

                        LaunchedEffect(selectedTab) {
                            if (selectedTab !in mountedTabs) {
                                mountedTabs = mountedTabs + selectedTab
                            }
                            if (selectedTab != lastTargetTab) {
                                prevTab = lastTargetTab
                                val dirSign = if (isRtl) -1f else 1f
                                slideStepSign = if (selectedTab.ordinal > lastTargetTab.ordinal) dirSign else -dirSign
                                lastTargetTab = selectedTab
                                tabTransition.snapTo(0f)
                                tabTransition.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
                                )
                            }
                        }

                        val isTransitioning by remember {
                            derivedStateOf { tabTransition.value < 0.999f }
                        }
                        val isBrowserCurrent = selectedTab == AppTab.BROWSER
                        val isBrowserVisible = isBrowserCurrent || ((isPendingSwitch || isTransitioning) && effectivePrevTab == AppTab.BROWSER)

                        @Composable
                        fun RenderSecondaryTab(tab: AppTab) {
                            val tabContentMod = if (isExpanded && tab != AppTab.DOWNLOADS) {
                                Modifier.widthIn(max = 760.dp)
                            } else {
                                Modifier.fillMaxSize()
                            }
                            val isActiveTab = tab == selectedTab
                            val isExitingTab = (isPendingSwitch || isTransitioning) && tab == effectivePrevTab && tab != selectedTab
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = if (isPendingSwitch) 0f else tabTransition.value
                                        val activeTrans = p < 0.999f && effectivePrevTab != selectedTab
                                        val show = tab == selectedTab || (activeTrans && tab == effectivePrevTab)
                                        alpha = if (show) 1f else 0f
                                        translationX = when {
                                            tab == selectedTab && activeTrans -> (1f - p) * effectiveDirSign * size.width
                                            activeTrans && tab == effectivePrevTab -> -p * effectiveDirSign * size.width
                                            tab == selectedTab -> 0f
                                            else -> size.width * 2f
                                        }
                                    }
                                    .background(secondaryBgBrush)
                                    .then(
                                        if (isExitingTab && !isActiveTab) {
                                            Modifier.pointerInput(tab) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        awaitPointerEvent()
                                                    }
                                                }
                                            }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Box(
                                    modifier = tabContentMod,
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    when (tab) {
                                        AppTab.DOWNLOADS -> UnifiedDownloadsScreen(
                                            isTabVisible = isActiveTab,
                                            videoDownloads = downloads,
                                            onOpenVideo = viewModel::openDownload,
                                            onPauseVideo = viewModel::pauseDownload,
                                            onResumeVideo = viewModel::resumeDownload,
                                            onCancelVideo = viewModel::cancelDownload,
                                            onRetryVideo = viewModel::retryDownload,
                                            onDeleteVideo = viewModel::deleteDownload,
                                            onCopyUrl = viewModel::copyToClipboard,
                                            onPauseAllVideos = viewModel::pauseAllActiveDownloads,
                                            onResumeAllVideos = viewModel::resumeAllPausedDownloads,
                                            onClearFailedVideos = viewModel::clearFailedDownloads,
                                            onClearCompletedVideos = viewModel::clearCompletedDownloads,
                                            onClearAllVideos = viewModel::clearDownloadHistory,
                                            appLanguage = settings.appLanguage,
                                            videoAssistantEnabled = settings.videoAssistantEnabled,
                                            onLaunchVideoAssistant = { entity, mode ->
                                                when (mode) {
                                                    VideoAssistantMode.ROTATE -> toggleScreenOrientation(context)
                                                    VideoAssistantMode.CAST -> openCastOrShare(context, entity)
                                                    VideoAssistantMode.FULLSCREEN -> {
                                                        val media = entity?.toAssistantMedia()
                                                        if (media != null) {
                                                            assistantPopupMode = false
                                                            assistantMedia = media
                                                        } else {
                                                            viewModel.emitMessage(vaStrings.noVideoHint)
                                                        }
                                                    }
                                                    VideoAssistantMode.POPUP -> {
                                                        val media = entity?.toAssistantMedia()
                                                        if (media != null) {
                                                            assistantPopupMode = true
                                                            assistantMedia = media
                                                        } else {
                                                            viewModel.emitMessage(vaStrings.noVideoHint)
                                                        }
                                                    }
                                                }
                                            },
                                            admViewModel = admViewModel,
                                            onOpenBrowser = { viewModel.selectTab(AppTab.BROWSER) },
                                            onOpenUrlInBrowser = { url -> viewModel.openUrlInBrowser(url, forceNewTab = true) },
                                            onOpenGeneralSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                            onShowMessage = { msg -> viewModel.emitMessage(msg) },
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
                                            onAutoCategorizeChange = viewModel::updateAutoCategorize,
                                            onWifiOnlyChange = viewModel::updateWifiOnly,
                                            onClipboardDetectChange = viewModel::updateAutoDetectClipboard,
                                            onNotificationsChange = viewModel::updateNotifications,
                                            onVideoAssistantChange = viewModel::updateVideoAssistant,
                                            onDefaultCodecChange = viewModel::updateDefaultCodec,
                                            onLanguageChange = viewModel::updateAppLanguage,
                                            onClearCache = viewModel::clearBrowserCache,
                                            onClearHistory = viewModel::clearDownloadHistory,
                                            updateCheckResult = updateCheckResult,
                                            onCheckForUpdates = viewModel::checkForUpdates,
                                            onSubmitFeedback = viewModel::submitFeedback,
                                            bottomContentPadding = bottomNavPadding
                                        )

                                        AppTab.BROWSER -> Unit
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                        ) {
                            // Keep BrowserExtractorScreen permanently mounted so WebViews stay alive
                            // with zero reloads when sliding between Browser, Downloads, Advanced, and Settings.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = if (isPendingSwitch) 0f else tabTransition.value
                                        val activeTrans = p < 0.999f && effectivePrevTab != selectedTab
                                        val show = isBrowserCurrent || (activeTrans && effectivePrevTab == AppTab.BROWSER)
                                        alpha = if (show) 1f else 0f
                                        translationX = when {
                                            isBrowserCurrent && activeTrans -> (1f - p) * effectiveDirSign * size.width
                                            activeTrans && effectivePrevTab == AppTab.BROWSER -> -p * effectiveDirSign * size.width
                                            isBrowserCurrent -> 0f
                                            else -> size.width * 2f
                                        }
                                    }
                            ) {
                                BrowserExtractorScreen(
                                    activeTabId = activeBrowserTabId,
                                    isVisible = isBrowserCurrent,
                                    isSurfaceVisible = isBrowserVisible,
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
                                    onPageReloaded = viewModel::onPageReloaded,
                                    onFileDownloadRequested = { url, fileName, totalBytes, mimeType, ua, referer ->
                                        admViewModel.openCapturedDownloadInEditor(
                                            url = url,
                                            suggestedFileName = fileName,
                                            totalBytes = totalBytes,
                                            mimeType = mimeType,
                                            userAgent = ua,
                                            referer = referer
                                        )
                                        viewModel.openFilesQueue()
                                    },
                                    onAcceptClipboard = viewModel::acceptClipboardSuggestion,
                                    onDismissClipboard = viewModel::dismissClipboardSuggestion,
                                    onDownloadQuality = { video, quality -> viewModel.startDownload(video, quality) },
                                    onCopyLink = viewModel::copyToClipboard,
                                    onShareLink = viewModel::shareUrl,
                                    onClearDetected = viewModel::clearDetectedVideos,
                                    onClearRecentSites = viewModel::clearRecentSites,
                                    onDeleteRecentSite = { site -> viewModel.deleteRecentSite(site.host, site.title) },
                                    videoAssistantEnabled = settings.videoAssistantEnabled,
                                    onLaunchVideoAssistant = { media, popupMode ->
                                        assistantPopupMode = popupMode
                                        assistantMedia = media
                                    },
                                    onShowMessage = { msg -> viewModel.emitMessage(msg) },
                                    onFullscreenChanged = { isWebFullscreen = it },
                                    bottomContentPadding = bottomNavPadding
                                )
                            }

                            // Keep secondary tabs mounted once pre-warmed/visited so switching is pure GPU translationX
                            val secondaryTabs = listOf(AppTab.DOWNLOADS, AppTab.SETTINGS)
                            for (tab in secondaryTabs) {
                                if (tab in mountedTabs) {
                                    key(tab) {
                                        RenderSecondaryTab(tab = tab)
                                    }
                                }
                            }
                        }
                    }
                }

                // In active browser mode, dock the bar strictly BELOW the WebView so fixed
                // website bottom tab bars remain completely visible and tappable.
                if (isDockedBrowser && !hideChrome) {
                    LiquidGlassBottomBar(
                        selectedTab = selectedTab,
                        onTabSelected = viewModel::selectTab,
                        detectedCount = detectedVideos.size,
                        activeDownloadCount = activeDownloadCount,
                        admActiveCount = admActiveCount,
                        docked = true
                    )
                }
                }

                // Floating Soft Glass pill bottom bar on Home / Downloads / Advanced / Settings
                if (!isExpanded && !isDockedBrowser && !hideChrome) {
                    LiquidGlassBottomBar(
                        selectedTab = selectedTab,
                        onTabSelected = viewModel::selectTab,
                        detectedCount = detectedVideos.size,
                        activeDownloadCount = activeDownloadCount,
                        admActiveCount = admActiveCount,
                        docked = false,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Soft Glass 1-second fading toast pill positioned cleanly above bottom nav bar
                val toastStyle = LocalGlassStyle.current
                val currentToast = toastMessage
                var lastToastText by remember { mutableStateOf("") }
                if (currentToast != null) {
                    lastToastText = currentToast
                }
                AnimatedVisibility(
                    visible = currentToast != null,
                    enter = fadeIn(tween(180)) +
                        scaleIn(initialScale = 0.88f, animationSpec = tween(200)) +
                        slideInVertically(tween(200)) { it / 2 },
                    exit = fadeOut(tween(340)) +
                        scaleOut(targetScale = 0.90f, animationSpec = tween(300)) +
                        slideOutVertically(tween(300)) { it / 3 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (isExpanded) 20.dp else if (isDockedBrowser) 68.dp else 82.dp,
                            start = 24.dp,
                            end = 24.dp
                        )
                ) {
                    val displayMsg = lastToastText
                    val lower = displayMsg.lowercase()
                    val isErrorMsg = lower.contains("could not") || lower.contains("failed") ||
                        lower.contains("error") || displayMsg.contains("خطا") || displayMsg.contains("نشد")
                    val isSuccessMsg = lower.contains("started") || lower.contains("copied") ||
                        lower.contains("sent") || lower.contains("saved") || lower.contains("complete") ||
                        displayMsg.contains("شروع") || displayMsg.contains("کپی") ||
                        displayMsg.contains("ارسال شد") || displayMsg.contains("ذخیره") || displayMsg.contains("تکمیل")
                    val accentTint = when {
                        isErrorMsg -> com.example.ui.theme.StatusError
                        isSuccessMsg -> com.example.ui.theme.StatusSuccess
                        else -> toastStyle.palette.primary
                    }
                    val toastIcon = when {
                        isErrorMsg -> Icons.Rounded.ErrorOutline
                        isSuccessMsg -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.Info
                    }
                    val pillShape = RoundedCornerShape(22.dp)
                    Row(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .clip(pillShape)
                            .background(
                                if (toastStyle.isDark) androidx.compose.ui.graphics.Color(0xE8121822)
                                else androidx.compose.ui.graphics.Color(0xF5FFFFFF)
                            )
                            .border(
                                1.dp,
                                accentTint.copy(alpha = if (toastStyle.isDark) 0.48f else 0.36f),
                                pillShape
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accentTint.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = toastIcon,
                                contentDescription = null,
                                tint = accentTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = displayMsg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = toastStyle.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Interactive Left (Engine Settings/Tools) & Right (Category/Status/Time/Sort) Drawers for unified Downloads tab
                // Mounted ABOVE LiquidGlassBottomBar so nothing ever overlaps or clips their bottom items!
                AdmInteractiveDrawersHost(
                    admStrings = admStrings,
                    contentLayoutDirection = settings.appLanguage.layoutDirection,
                    enabled = selectedTab == AppTab.DOWNLOADS,
                    showLeftMenu = admShowLeftMenu,
                    showRightFilter = admShowRightFilter,
                    allItems = admDownloads,
                    videoItems = downloads,
                    settings = admSettings,
                    selectedCategory = admCatFilter,
                    selectedStatus = admStatusFilter,
                    selectedTime = admTimeFilter,
                    selectedSort = admSortOrder,
                    selectedSortDir = admSortDir,
                    onSetLeftOpen = admViewModel::setShowLeftMenuDrawer,
                    onSetRightOpen = admViewModel::setShowRightFilterDrawer,
                    onUpdateSettings = admViewModel::updateSettings,
                    onOpenGeneralSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                    onOpenProfiles = { admViewModel.setShowProfilesSheet(true) },
                    onImportTxt = { admImportTxtLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onExportBackup = { admExportBackupLauncher.launch("idowanloder_adm_backup.json") },
                    onClearFailed = {
                        admViewModel.clearFailed()
                        viewModel.clearFailedDownloads()
                    },
                    onClearCompleted = {
                        admViewModel.clearCompleted()
                        viewModel.clearCompletedDownloads()
                    },
                    onCategorySelected = admViewModel::setCategoryFilter,
                    onStatusSelected = admViewModel::setStatusFilter,
                    onTimeSelected = admViewModel::setTimeFilter,
                    onSortSelected = admViewModel::setSort
                )

                // In-browser detected quality selector sheet (prioritize current page's videos)
                val sheetVideos = remember(detectedVideos, browserUrl, isBrowserActive) {
                    if (!isBrowserActive || browserUrl.isBlank()) {
                        detectedVideos
                    } else {
                        val matching = detectedVideos.filter { v ->
                            com.example.data.model.FormatUtils.matchesCurrentPage(v.pageUrl, browserUrl)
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
                    onDeleteRecentSite = { site -> viewModel.deleteRecentSite(site.host, site.title) },
                    onClearRecentSites = viewModel::clearRecentSites,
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

                // Compact Update Available modal dialog
                val availableUpdate = updateCheckResult as? UpdateCheckResult.UpdateAvailable
                if (availableUpdate != null) {
                    val style = LocalGlassStyle.current
                    Dialog(onDismissRequest = viewModel::dismissUpdateDialog) {
                        LiquidGlassCard(
                            cornerRadius = 26.dp,
                            elevated = true,
                            contentPadding = 20.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(style.palette.primary.copy(alpha = 0.20f))
                                            .border(
                                                0.8.dp,
                                                style.palette.primary.copy(alpha = 0.40f),
                                                RoundedCornerShape(14.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = style.palette.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = appStrings.updateDialogTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = style.textPrimary
                                        )
                                        Text(
                                            text = appStrings.updateDialogSubtitle(availableUpdate.latestVersionName),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = style.textSecondary
                                        )
                                    }
                                }

                                if (availableUpdate.changelog.isNotBlank()) {
                                    Text(
                                        text = availableUpdate.changelog,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = style.textSecondary,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassChip(
                                        text = appStrings.updateCancelBtn,
                                        onClick = viewModel::dismissUpdateDialog,
                                        modifier = Modifier.weight(1f)
                                    )
                                    LiquidGlassPrimaryButton(
                                        text = appStrings.updateNowBtn,
                                        onClick = {
                                            viewModel.dismissUpdateDialog()
                                            viewModel.openUpdateUrl(availableUpdate.downloadUrl)
                                        },
                                        modifier = Modifier.weight(1f),
                                        testTag = "update_now_button"
                                    )
                                }
                            }
                        }
                    }
                }
                // In-app Video Assistant Player (Full-screen or draggable pop-up mini-player across tabs)
                VideoAssistantPlayerOverlay(
                    media = assistantMedia,
                    initialPopupMode = assistantPopupMode,
                    strings = vaStrings,
                    onDismiss = { assistantMedia = null }
                )
            }
        }
        }
        }
    }
}
