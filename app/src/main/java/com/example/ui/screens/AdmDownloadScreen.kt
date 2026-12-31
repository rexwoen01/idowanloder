package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.download.VideoThumbnailGenerator
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.DownloadEntity
import com.example.data.model.AdmCategory
import com.example.data.model.AdmFormatters
import com.example.data.model.AdmSortDirection
import com.example.data.model.AdmSortOrder
import com.example.data.model.AdmStatusFilter
import com.example.data.model.AdmTimeFilter
import com.example.data.model.AdmViewTab
import com.example.data.model.AppLanguage
import com.example.data.model.DownloadStatus
import com.example.data.model.LocalAdmStrings
import com.example.data.model.LocalAppStrings
import com.example.data.model.admStringsFor
import com.example.data.model.formatEtaSeconds
import com.example.data.model.formatSpeedBytesPerSec
import com.example.ui.AdmViewModel
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

/**
 * Advanced Download Manager ("دانلود پیشرفته") tab inspired directly by ADM Android:
 * - Left filter drawer (Category counts, Status, Sort)
 * - Queue / Finished / All segmented view
 * - Active & pre-allocating progress bar cards (downloaded / total, speed, elapsed / ETA)
 * - Completed cards (green check, size • avgSpeed • duration, completion timestamp, file-type badge)
 * - Tap to start/pause (or open completed), long-press for Context Menu
 * - Inline ADM toolbar (Start/Pause All, Settings, Queue, Finished, glowing + Add Link)
 */
@Composable
fun AdmDownloadScreen(
    admViewModel: AdmViewModel,
    language: AppLanguage,
    onOpenBrowser: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    videoDownloads: List<DownloadEntity> = emptyList(),
    onOpenVideo: (DownloadEntity) -> Unit = {},
    onPauseVideo: (DownloadEntity) -> Unit = {},
    onResumeVideo: (DownloadEntity) -> Unit = {},
    onCancelVideo: (DownloadEntity) -> Unit = {},
    onRetryVideo: (DownloadEntity) -> Unit = {},
    onDeleteVideo: (DownloadEntity) -> Unit = {},
    onCopyUrl: (String) -> Unit = {},
    onPauseAllVideos: () -> Unit = {},
    onResumeAllVideos: () -> Unit = {},
    onClearFailedVideos: () -> Unit = {},
    onClearCompletedVideos: () -> Unit = {},
    onClearAllVideos: () -> Unit = {},
    videoAssistantEnabled: Boolean = false,
    onLaunchVideoAssistant: (DownloadEntity?, VideoAssistantMode) -> Unit = { _, _ -> },
    isVisible: Boolean = true,
    embeddedInUnifiedHub: Boolean = false,
    bottomContentPadding: Dp
) {
    val style = LocalGlassStyle.current
    val admStrings = remember(language) { admStringsFor(language) }
    val allItems by admViewModel.downloads.collectAsStateWithLifecycle()
    val profiles by admViewModel.siteProfiles.collectAsStateWithLifecycle()
    val admSettings by admViewModel.admSettings.collectAsStateWithLifecycle()
    val viewTab by admViewModel.viewTab.collectAsStateWithLifecycle()
    val catFilter by admViewModel.categoryFilter.collectAsStateWithLifecycle()
    val statusFilter by admViewModel.statusFilter.collectAsStateWithLifecycle()
    val timeFilter by admViewModel.timeFilter.collectAsStateWithLifecycle()
    val sortOrder by admViewModel.sortOrder.collectAsStateWithLifecycle()
    val sortDirection by admViewModel.sortDirection.collectAsStateWithLifecycle()
    val searchQuery by admViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedIds by admViewModel.selectedIds.collectAsStateWithLifecycle()
    val showEditor by admViewModel.showEditor.collectAsStateWithLifecycle()
    val editorDraft by admViewModel.editorDraft.collectAsStateWithLifecycle()
    val isProbing by admViewModel.isProbing.collectAsStateWithLifecycle()
    val freeBytes by admViewModel.deviceFreeBytes.collectAsStateWithLifecycle()
    val showLeftMenuDrawer by admViewModel.showLeftMenuDrawer.collectAsStateWithLifecycle()
    val showRightFilterDrawer by admViewModel.showRightFilterDrawer.collectAsStateWithLifecycle()
    val showSettingsSheet by admViewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val showProfilesSheet by admViewModel.showProfilesSheet.collectAsStateWithLifecycle()
    val contextItem by admViewModel.contextItem.collectAsStateWithLifecycle()
    var videoContextItem by remember { mutableStateOf<DownloadEntity?>(null) }

    var searchExpanded by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showBatchMenu by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = if (viewTab == AdmViewTab.FINISHED) 1 else 0,
        pageCount = { 2 }
    )

    LaunchedEffect(pagerState.settledPage) {
        val pageTab = if (pagerState.settledPage == 1) AdmViewTab.FINISHED else AdmViewTab.QUEUE
        if (viewTab != pageTab) {
            admViewModel.setViewTab(pageTab)
        }
    }

    LaunchedEffect(viewTab) {
        val targetPage = if (viewTab == AdmViewTab.FINISHED) 1 else 0
        if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(Unit) {
        admViewModel.messages.collect { msg -> onShowMessage(msg) }
    }

    // SAF zero-permission launchers for TXT import and JSON backup export
    val importTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) admViewModel.importLinksFromUri(uri) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) admViewModel.exportBackupToUri(uri) }

    BackHandler(enabled = isVisible && (showLeftMenuDrawer || showRightFilterDrawer || selectedIds.isNotEmpty() || searchExpanded)) {
        when {
            showLeftMenuDrawer || showRightFilterDrawer -> admViewModel.closeAllDrawers()
            selectedIds.isNotEmpty() -> admViewModel.clearSelection()
            searchExpanded -> {
                searchExpanded = false
                admViewModel.setSearchQuery("")
            }
        }
    }

    val allUnified = remember(allItems, videoDownloads) {
        buildList {
            videoDownloads.forEach { add(UnifiedDownloadItem.Video(it)) }
            allItems.forEach { add(UnifiedDownloadItem.File(it)) }
        }
    }
    val queueCount = remember(allUnified) {
        allUnified.count { !it.isCompleted }
    }
    val finishedCount = remember(allUnified) {
        allUnified.count { it.isCompleted }
    }
    val hasRunning = remember(allUnified) {
        allUnified.any { it.isRunning }
    }

    val filterAndSort: (List<UnifiedDownloadItem>) -> List<UnifiedDownloadItem> = remember(
        catFilter, statusFilter, timeFilter, sortOrder, sortDirection, searchQuery
    ) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        return@remember { list ->
            val filtered = list.filter { item ->
                val catOk = catFilter == AdmCategory.ALL || item.category == catFilter
                val statusOk = when (statusFilter) {
                    AdmStatusFilter.ALL -> true
                    AdmStatusFilter.FAILED -> item.isFailed
                    AdmStatusFilter.SUCCESSFUL -> item.isCompleted
                }
                val timeOk = matchesAdmTimeFilter(item.timestampMs, timeFilter, now)
                val searchOk = q.isEmpty() || item.title.lowercase().contains(q) || item.url.lowercase().contains(q)
                catOk && statusOk && timeOk && searchOk
            }
            val asc = sortDirection == AdmSortDirection.ASC
            when (sortOrder) {
                AdmSortOrder.ORDER_DATE -> if (asc) filtered.sortedBy { it.sortOrderMs } else filtered.sortedByDescending { it.sortOrderMs }
                AdmSortOrder.NAME -> if (asc) filtered.sortedBy { it.title.lowercase() } else filtered.sortedByDescending { it.title.lowercase() }
                AdmSortOrder.SIZE -> if (asc) filtered.sortedBy { it.totalBytes.coerceAtLeast(it.downloadedBytes) } else filtered.sortedByDescending { it.totalBytes.coerceAtLeast(it.downloadedBytes) }
                AdmSortOrder.TIME -> if (asc) filtered.sortedBy { it.timestampMs } else filtered.sortedByDescending { it.timestampMs }
                AdmSortOrder.TYPE -> if (asc) filtered.sortedBy { it.category.name } else filtered.sortedByDescending { it.category.name }
            }
        }
    }
    val queueItems = remember(allUnified, filterAndSort) {
        filterAndSort(allUnified.filter { !it.isCompleted })
    }
    val finishedItems = remember(allUnified, filterAndSort) {
        filterAndSort(allUnified.filter { it.isCompleted })
    }
    val visibleItems = if (pagerState.currentPage == 1) finishedItems else queueItems
    val visibleAdmIds = remember(visibleItems) {
        visibleItems.mapNotNull { (it as? UnifiedDownloadItem.File)?.entity?.id }
    }

    CompositionLocalProvider(LocalAdmStrings provides admStrings) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = if (embeddedInUnifiedHub) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                }
            ) {
                val inSelectionMode = selectedIds.isNotEmpty()
                // Top ADM header bar strictly anchored LTR:
                // Normal: ≡ | Title | Search, Filter, Overflow
                // Selection Mode (exact match to ADM video): ✕ | "1 / N" | Select All, Invert, Clear
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (inSelectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(style.palette.primary.copy(alpha = if (style.isDark) 0.14f else 0.10f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = admViewModel::clearSelection,
                                modifier = Modifier.testTag("adm_sel_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = admStrings.clearSelection,
                                    tint = style.textPrimary
                                )
                            }
                            Text(
                                text = "${selectedIds.size} / ${visibleAdmIds.size}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = style.textPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = { admViewModel.selectAll(visibleAdmIds) },
                                modifier = Modifier.testTag("adm_sel_all_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SelectAll,
                                    contentDescription = admStrings.selectAll,
                                    tint = style.textPrimary
                                )
                            }
                            IconButton(
                                onClick = { admViewModel.invertSelection(visibleAdmIds) },
                                modifier = Modifier.testTag("adm_sel_invert_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flip,
                                    contentDescription = null,
                                    tint = style.textPrimary
                                )
                            }
                            IconButton(
                                onClick = admViewModel::clearSelection,
                                modifier = Modifier.testTag("adm_sel_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Deselect,
                                    contentDescription = admStrings.clearSelection,
                                    tint = style.textPrimary
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { admViewModel.setShowLeftMenuDrawer(true) },
                                modifier = Modifier.testTag("adm_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = admStrings.admSettings,
                                    tint = style.textPrimary
                                )
                            }

                        if (searchExpanded) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = if (style.isDark) 0.08f else 0.72f))
                                    .border(0.8.dp, style.dividerColor, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = admStrings.searchHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = style.textMuted,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = admViewModel::setSearchQuery,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = style.textPrimary),
                                    cursorBrush = SolidColor(style.palette.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(
                                onClick = {
                                    searchExpanded = false
                                    admViewModel.setSearchQuery("")
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = style.textSecondary)
                            }
                        } else {
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                Text(
                                    text = if (pagerState.currentPage == 1) admStrings.viewFinished else admStrings.viewQueue,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = style.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val activeBadges = buildList {
                                    if (catFilter != AdmCategory.ALL) add(admStrings.categoryLabel(catFilter))
                                    if (statusFilter != AdmStatusFilter.ALL) add(admStrings.statusFilterLabel(statusFilter))
                                    if (timeFilter != AdmTimeFilter.ALL) add(admStrings.timeFilterLabel(timeFilter))
                                }
                                if (activeBadges.isNotEmpty()) {
                                    Text(
                                        text = activeBadges.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = style.palette.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { searchExpanded = true },
                                modifier = Modifier.testTag("adm_search_button")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = admStrings.searchHint, tint = style.textPrimary)
                            }
                            IconButton(
                                onClick = { admViewModel.setShowRightFilterDrawer(true) },
                                modifier = Modifier.testTag("adm_filter_button")
                            ) {
                                val hasFilter = catFilter != AdmCategory.ALL || statusFilter != AdmStatusFilter.ALL || timeFilter != AdmTimeFilter.ALL
                                Icon(
                                    Icons.Rounded.FilterList,
                                    contentDescription = admStrings.sortHeader,
                                    tint = if (hasFilter) style.palette.primary else style.textPrimary
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("adm_overflow_button")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = style.textPrimary)
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                DropdownMenuItem(
                                    text = { Text(admStrings.selectAll) },
                                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                                    enabled = visibleAdmIds.isNotEmpty(),
                                    onClick = {
                                        showOverflowMenu = false
                                        admViewModel.selectAll(visibleAdmIds)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.importTxt) },
                                    leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        importTxtLauncher.launch(arrayOf("text/plain", "*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.exportBackup) },
                                    leadingIcon = { Icon(Icons.Rounded.Save, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        exportBackupLauncher.launch("idowanloder_adm_backup.json")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.siteProfiles) },
                                    leadingIcon = { Icon(Icons.Rounded.Public, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        admViewModel.setShowProfilesSheet(true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.clearFailed) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = StatusWarning) },
                                    onClick = {
                                        showOverflowMenu = false
                                        admViewModel.clearFailed()
                                        onClearFailedVideos()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.clearSuccessful) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        admViewModel.clearCompleted()
                                        onClearCompletedVideos()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.clearAll, color = StatusError) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = StatusError) },
                                    onClick = {
                                        showOverflowMenu = false
                                        admViewModel.clearAll()
                                        onClearAllVideos()
                                    }
                                )
                            }
                        }
                    }
                    }
                }
                }

                // Swipeable HorizontalPager between Queue (page 0) and Finished (page 1)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    val isFinishedPage = page == 1
                    val pageItems = if (isFinishedPage) finishedItems else queueItems
                    if (pageItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LiquidGlassCard(cornerRadius = 26.dp, contentPadding = 24.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(style.palette.primary.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFinishedPage) {
                                                Icons.Rounded.TaskAlt
                                            } else {
                                                Icons.Rounded.Add
                                            },
                                            contentDescription = null,
                                            tint = style.palette.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isFinishedPage) admStrings.emptyFinishedTitle else admStrings.emptyQueueTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = style.textPrimary
                                    )
                                    Text(
                                        text = if (isFinishedPage) admStrings.emptyFinishedBody else admStrings.emptyQueueBody,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = style.textSecondary
                                    )
                                    if (!isFinishedPage) {
                                        Spacer(Modifier.height(4.dp))
                                        LiquidGlassPrimaryButton(
                                            text = admStrings.emptyActionAdd,
                                            icon = Icons.Rounded.Add,
                                            onClick = { admViewModel.openNewEditor() },
                                            testTag = "adm_empty_add_btn"
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(pageItems, key = { it.key }) { item ->
                                Box(modifier = Modifier.animateItem()) {
                                    when (item) {
                                        is UnifiedDownloadItem.File -> {
                                            val file = item.entity
                                            AdmDownloadItemCard(
                                                item = file,
                                                isSelected = file.id in selectedIds,
                                                onLeftTap = { admViewModel.onItemTap(file) },
                                                onRightTap = { admViewModel.toggleSelection(file.id) },
                                                onLongClick = { admViewModel.setContextItem(file) }
                                            )
                                        }
                                        is UnifiedDownloadItem.Video -> {
                                            val video = item.entity
                                            UnifiedVideoItemCard(
                                                item = video,
                                                onLeftTap = {
                                                    when (video.status) {
                                                        DownloadStatus.COMPLETED.name -> onOpenVideo(video)
                                                        DownloadStatus.DOWNLOADING.name,
                                                        DownloadStatus.PENDING.name -> onPauseVideo(video)
                                                        DownloadStatus.PAUSED.name -> onResumeVideo(video)
                                                        else -> onRetryVideo(video)
                                                    }
                                                },
                                                onRightTap = { videoContextItem = video },
                                                onLongClick = { videoContextItem = video }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom ADM Toolbar:
                // Normal: Power | Settings | Browser | Add | Queue+badge | Finished+badge | List menu
                // Selection Mode (matches video frame 00:01): Delete | Restart | Edit | Share | MoveTop | Start/Pause | Close
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (selectedIds.isNotEmpty()) {
                        val selectedEntities = allItems.filter { it.id in selectedIds }
                        val singleSelected = if (selectedEntities.size == 1) selectedEntities.first() else null
                        val anySelRunning = selectedEntities.any {
                            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 6.dp,
                                    bottom = if (bottomContentPadding > 0.dp) bottomContentPadding + 16.dp else 10.dp
                                )
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (style.isDark) Color(0xEC161B24) else Color(0xF5FFFFFF)
                                )
                                .border(0.9.dp, style.palette.primary.copy(alpha = 0.40f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = admViewModel::deleteSelected,
                                modifier = Modifier.weight(1f).testTag("adm_sel_delete_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = admStrings.ctxDelete, tint = StatusError, modifier = Modifier.size(23.dp))
                            }
                            IconButton(
                                onClick = admViewModel::restartSelected,
                                modifier = Modifier.weight(1f).testTag("adm_sel_restart_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = admStrings.ctxRestart, tint = style.textPrimary, modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                onClick = { singleSelected?.let { admViewModel.openEditEditor(it) } },
                                enabled = singleSelected != null,
                                modifier = Modifier.weight(1f).testTag("adm_sel_edit_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = admStrings.ctxEdit,
                                    tint = if (singleSelected != null) style.textPrimary else style.textMuted.copy(alpha = 0.4f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = admViewModel::shareSelected,
                                modifier = Modifier.weight(1f).testTag("adm_sel_share_btn")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = admStrings.ctxShare, tint = style.textPrimary, modifier = Modifier.size(21.dp))
                            }
                            IconButton(
                                onClick = admViewModel::moveSelectedToTop,
                                modifier = Modifier.weight(1f).testTag("adm_sel_top_btn")
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = admStrings.ctxMoveTop, tint = style.textPrimary, modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                onClick = admViewModel::togglePauseSelected,
                                modifier = Modifier.weight(1f).testTag("adm_sel_toggle_btn")
                            ) {
                                Icon(
                                    if (anySelRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (anySelRunning) admStrings.ctxPause else admStrings.ctxStart,
                                    tint = style.palette.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = admViewModel::clearSelection,
                                modifier = Modifier.weight(1f).testTag("adm_sel_done_btn")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = admStrings.clearSelection, tint = style.textSecondary, modifier = Modifier.size(22.dp))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 6.dp,
                                    bottom = if (bottomContentPadding > 0.dp) bottomContentPadding + 16.dp else 10.dp
                                )
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (style.isDark) Color(0xDC12161F) else Color(0xEBFFFFFF)
                                )
                                .border(0.8.dp, style.dividerColor, RoundedCornerShape(22.dp))
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Power / Start-Pause All (both file & video downloads)
                            IconButton(
                                onClick = {
                                    if (hasRunning) {
                                        admViewModel.pauseAll()
                                        onPauseAllVideos()
                                    } else {
                                        admViewModel.startAll()
                                        onResumeAllVideos()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("adm_toolbar_power_btn")
                            ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = if (hasRunning) admStrings.pauseAll else admStrings.startAll,
                                tint = if (hasRunning) StatusSuccess else style.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 2. ADM Settings
                        IconButton(
                            onClick = { admViewModel.setShowSettingsSheet(true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("adm_toolbar_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = admStrings.admSettings,
                                tint = style.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 3. Single Unified Browser
                        IconButton(
                            onClick = onOpenBrowser,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("adm_toolbar_browser_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = admStrings.openInBrowserDesc,
                                tint = style.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 4. Add Link (+)
                        IconButton(
                            onClick = { admViewModel.openNewEditor() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("adm_toolbar_add_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddCircleOutline,
                                contentDescription = admStrings.addLink,
                                tint = style.palette.primary,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        // 5. Queue / Downloading tab with badge
                        ToolbarBadgeButton(
                            icon = Icons.Outlined.PlayCircleOutline,
                            count = queueCount,
                            selected = pagerState.currentPage == 0,
                            badgeColor = style.palette.primary,
                            desc = admStrings.viewQueue,
                            testTag = "adm_toolbar_queue_btn",
                            modifier = Modifier.weight(1f)
                        ) {
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        }

                        // 6. Finished / Completed tab with badge
                        ToolbarBadgeButton(
                            icon = Icons.Outlined.CheckCircleOutline,
                            count = finishedCount,
                            selected = pagerState.currentPage == 1,
                            badgeColor = StatusSuccess,
                            desc = admStrings.viewFinished,
                            testTag = "adm_toolbar_finished_btn",
                            modifier = Modifier.weight(1f)
                        ) {
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        }

                        // 7. Batch List Actions menu (Select all, Start all, Stop all, Clear all)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            IconButton(
                                onClick = { showBatchMenu = true },
                                modifier = Modifier.testTag("adm_toolbar_list_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlaylistAddCheck,
                                    contentDescription = admStrings.selectAll,
                                    tint = style.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showBatchMenu,
                                onDismissRequest = { showBatchMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(admStrings.selectAll) },
                                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                                    enabled = visibleAdmIds.isNotEmpty(),
                                    onClick = {
                                        showBatchMenu = false
                                        admViewModel.selectAll(visibleAdmIds)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.startAll) },
                                    leadingIcon = { Icon(Icons.Outlined.PlayCircleOutline, null) },
                                    onClick = {
                                        showBatchMenu = false
                                        admViewModel.startAll()
                                        onResumeAllVideos()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.pauseAll) },
                                    leadingIcon = { Icon(Icons.Rounded.PauseCircleOutline, null) },
                                    onClick = {
                                        showBatchMenu = false
                                        admViewModel.pauseAll()
                                        onPauseAllVideos()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(admStrings.clearAll, color = StatusError) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = StatusError) },
                                    onClick = {
                                        showBatchMenu = false
                                        admViewModel.clearAll()
                                        onClearAllVideos()
                                    }
                                )
                            }
                        }
                        }
                    }
                }
            }

            // ADM Editor Dialog
            if (showEditor) {
                AdmEditorDialog(
                    draft = editorDraft,
                    freeBytes = freeBytes,
                    isProbing = isProbing,
                    baseSubfolder = admSettings.baseSubfolder,
                    onDraftChange = admViewModel::updateEditorDraft,
                    onPasteClipboard = admViewModel::pasteClipboardIntoEditor,
                    onRefreshProbe = { admViewModel.probeCurrentDraft(showFeedback = true) },
                    onOpenInBrowser = { url ->
                        admViewModel.dismissEditor()
                        onOpenUrlInBrowser(url)
                    },
                    onAddQueue = { admViewModel.submitEditor(startNow = false) },
                    onStartNow = { admViewModel.submitEditor(startNow = true) },
                    onDeleteExisting = admViewModel::deleteFromEditor,
                    onDismiss = admViewModel::dismissEditor
                )
            }

            // Context menu on long-press (file download)
            val ctx = contextItem
            if (ctx != null) {
                AdmContextMenuDialog(
                    item = ctx,
                    onStartOrPause = { admViewModel.onItemTap(ctx) },
                    onRestart = { admViewModel.restartItem(ctx) },
                    onEdit = { admViewModel.openEditEditor(ctx) },
                    onOpen = { admViewModel.openFile(ctx) },
                    onCopyLink = { admViewModel.copyLink(ctx.url) },
                    onShare = { admViewModel.shareLink(ctx.url, ctx.fileName) },
                    onMoveTop = { admViewModel.moveToTop(ctx) },
                    onDelete = { admViewModel.deleteItem(ctx) },
                    onDismiss = { admViewModel.setContextItem(null) }
                )
            }

            // Context menu on right-tap / long-press (video download)
            val vCtx = videoContextItem
            if (vCtx != null) {
                VideoContextMenuDialog(
                    item = vCtx,
                    appLanguage = language,
                    videoAssistantEnabled = videoAssistantEnabled,
                    onOpen = { onOpenVideo(vCtx) },
                    onPause = { onPauseVideo(vCtx) },
                    onResume = { onResumeVideo(vCtx) },
                    onRetry = { onRetryVideo(vCtx) },
                    onCancel = { onCancelVideo(vCtx) },
                    onCopyLink = { onCopyUrl(vCtx.sourceUrl) },
                    onDelete = { onDeleteVideo(vCtx) },
                    onLaunchVideoAssistant = { mode -> onLaunchVideoAssistant(vCtx, mode) },
                    onDismiss = { videoContextItem = null }
                )
            }

            // Advanced Engine Settings Sheet (global settings live in Settings tab)
            if (showSettingsSheet) {
                AdmSettingsDialog(
                    settings = admSettings,
                    onUpdate = admViewModel::updateSettings,
                    onOpenGeneralSettings = onOpenGeneralSettings,
                    onDismiss = { admViewModel.setShowSettingsSheet(false) }
                )
            }

            // Site Profiles Sheet
            if (showProfilesSheet) {
                AdmSiteProfilesDialog(
                    profiles = profiles,
                    onSave = admViewModel::saveSiteProfile,
                    onDelete = admViewModel::deleteSiteProfile,
                    onDismiss = { admViewModel.setShowProfilesSheet(false) }
                )
            }
        }
    }
}

@Composable
private fun ToolbarBadgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    selected: Boolean,
    badgeColor: Color,
    desc: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = if (selected) badgeColor else style.textSecondary,
                modifier = Modifier.size(23.dp)
            )
            if (count > 0) {
                Surface(
                    color = badgeColor,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (count > 99) "99" else count.toString(),
                            color = Color.White,
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Individual ADM download card covering all 3 visual modes shown in the user's videos:
 * 1) Pre-allocating ("creating file...") progress bar
 * 2) Active / Paused / Failed bar with 3-column metrics: size, speed, elapsed/ETA
 * 3) Completed card with green check badge, file-type icon, size • avgSpeed • duration & date
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AdmDownloadItemCard(
    item: AdmDownloadEntity,
    isSelected: Boolean,
    onLeftTap: () -> Unit,
    onRightTap: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    val cat = remember(item.category) {
        runCatching { AdmCategory.valueOf(item.category) }.getOrDefault(AdmCategory.OTHERS)
    }
    val resolvedCat = remember(cat, item.fileName, item.mimeType) {
        if (cat == AdmCategory.OTHERS || cat == AdmCategory.ALL) {
            AdmCategory.detect(item.fileName, item.mimeType)
        } else cat
    }
    val catTint = admCategoryTint(resolvedCat)
    val isCompleted = item.status == DownloadStatus.COMPLETED.name
    val isFailed = item.status == DownloadStatus.FAILED.name
    val isRunning = item.status == DownloadStatus.DOWNLOADING.name
    val isPreallocating = item.isPreallocating && isRunning
    val videoThumbFile = remember(item.id, item.status, resolvedCat) {
        if (isCompleted && resolvedCat == AdmCategory.VIDEO) {
            VideoThumbnailGenerator.admThumbFile(context, item.id).takeIf { it.exists() && it.length() > 0L }
        } else null
    }

    val borderCol = when {
        isSelected -> StatusError.copy(alpha = 0.85f)
        isFailed -> StatusError.copy(alpha = 0.45f)
        isCompleted -> StatusSuccess.copy(alpha = 0.25f)
        else -> style.borderTopColor.copy(alpha = 0.25f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
    ) {
        LiquidGlassCard(
            cornerRadius = 15.dp,
            elevated = isRunning || isSelected,
            tintOverride = if (isSelected) StatusError.copy(alpha = if (style.isDark) 0.16f else 0.10f) else null,
            contentPadding = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(if (isSelected) 1.3.dp else 0.9.dp, borderCol, RoundedCornerShape(15.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
            // Top row: compact status badge + filename + file-type badge / cover thumbnail
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isSelected -> style.palette.primary
                                isCompleted -> StatusSuccess.copy(alpha = 0.22f)
                                isFailed -> StatusError.copy(alpha = 0.22f)
                                isRunning -> StatusSuccess.copy(alpha = 0.22f)
                                else -> style.textMuted.copy(alpha = 0.22f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isSelected -> Icons.Rounded.Check
                            isCompleted -> Icons.Rounded.CheckCircle
                            isFailed -> Icons.Rounded.ErrorOutline
                            isRunning -> Icons.Rounded.PlayArrow
                            else -> Icons.Rounded.Pause
                        },
                        contentDescription = null,
                        tint = when {
                            isSelected -> Color.White
                            isCompleted -> StatusSuccess
                            isFailed -> StatusError
                            isRunning -> StatusSuccess
                            else -> style.textSecondary
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = style.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (videoThumbFile != null) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(catTint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = videoThumbFile,
                            contentDescription = item.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(catTint.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = admCategoryIcon(resolvedCat),
                            contentDescription = s.categoryLabel(resolvedCat),
                            tint = catTint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            if (isCompleted) {
                // Ultra-compact completed metrics row (size • avgSpeed • duration    date)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildString {
                                append(AdmFormatters.formatCompactBytes(item.totalBytes))
                                if (item.avgSpeedBytesPerSec > 0L) {
                                    append(" • ")
                                    append(AdmFormatters.formatSpeed(item.avgSpeedBytesPerSec))
                                }
                                if (item.elapsedSeconds > 0L) {
                                    append(" • ")
                                    append(AdmFormatters.formatClock(item.elapsedSeconds))
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                color = StatusSuccess
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = AdmFormatters.formatDateTime(item.completedAt),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                color = style.textMuted
                            ),
                            maxLines = 1
                        )
                    }
                }
            } else {
                val targetBytes = item.totalBytes.coerceAtLeast(0L)
                val shownBytes = if (isPreallocating) item.preallocateBytes else item.downloadedBytes
                val rawFraction = if (targetBytes > 0L) {
                    (shownBytes.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val animatedFraction by animateFloatAsState(
                    targetValue = rawFraction,
                    animationSpec = tween(durationMillis = 240),
                    label = "adm_bar"
                )
                val barColor = when {
                    isPreallocating -> Color(0xFF3B82F6)
                    isFailed -> StatusError
                    isRunning -> StatusSuccess
                    else -> style.palette.primary.copy(alpha = 0.72f)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isPreallocating) 16.dp else 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (style.isDark) Color.White.copy(alpha = 0.14f) else Color(0x220F172A))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (targetBytes > 0L) animatedFraction.coerceAtLeast(0.02f) else 0.15f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                    if (isPreallocating) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = AdmFormatters.formatCompactBytes(item.preallocateBytes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                            Text(
                                text = s.creatingFile,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = Color.White,
                                maxLines = 1
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = AdmFormatters.formatCompactBytes(targetBytes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.90f)
                                )
                            }
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (targetBytes > 0L) {
                                "${AdmFormatters.formatCompactBytes(item.downloadedBytes)} / ${AdmFormatters.formatCompactBytes(targetBytes)}"
                            } else {
                                AdmFormatters.formatCompactBytes(item.downloadedBytes)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp
                            ),
                            color = style.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.2f)
                        )
                        Text(
                            text = when {
                                isRunning && item.speedBytesPerSec > 0L -> AdmFormatters.formatSpeed(item.speedBytesPerSec)
                                isFailed -> item.errorMessage?.takeIf { it.isNotBlank() } ?: s.failedLabel
                                item.status == DownloadStatus.PENDING.name && !item.errorMessage.isNullOrBlank() ->
                                    item.errorMessage
                                item.status == DownloadStatus.PENDING.name && item.scheduledTime.isNotBlank() ->
                                    s.scheduledLabel(item.scheduledTime)
                                item.status == DownloadStatus.PENDING.name -> s.queuedLabel
                                else -> s.pausedLabel
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = when {
                                isRunning -> style.palette.primary
                                item.status == DownloadStatus.PENDING.name && !item.errorMessage.isNullOrBlank() -> StatusWarning
                                isFailed && item.errorMessage?.contains("انتظار") == true -> StatusWarning
                                isFailed -> StatusError
                                else -> style.textMuted
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.4f, fill = false)
                        )
                        val etaText = if (isRunning && item.speedBytesPerSec > 0L && targetBytes > item.downloadedBytes) {
                            val remSec = (targetBytes - item.downloadedBytes) / item.speedBytesPerSec
                            "${AdmFormatters.formatClock(item.elapsedSeconds)} / ${AdmFormatters.formatClock(remSec)}"
                        } else if (item.elapsedSeconds > 0L) {
                            AdmFormatters.formatClock(item.elapsedSeconds)
                        } else {
                            if (item.threads > 1) "${item.threads}×" else ""
                        }
                        if (etaText.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = etaText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp
                                ),
                                color = style.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        }

        // Physical LTR split-tap overlay:
        // Left side = Pause / Resume (or Open if completed)
        // Right side = Toggle selection mode
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .combinedClickable(
                            onClick = onLeftTap,
                            onLongClick = onLongClick
                        )
                )
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .combinedClickable(
                            onClick = onRightTap,
                            onLongClick = onLongClick
                        )
                )
            }
        }
    }
}

/**
 * Ultra-compact video download card matching the exact dimensions of [AdmDownloadItemCard]
 * while preserving cover thumbnail, quality/format badge, progress, speed/ETA, error message,
 * and quick access to Video Assistant via right-tap / long-press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UnifiedVideoItemCard(
    item: DownloadEntity,
    onLeftTap: () -> Unit,
    onRightTap: () -> Unit,
    onLongClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    val appStrings = LocalAppStrings.current
    val status = remember(item.status) {
        runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.PENDING)
    }
    val isCompleted = status == DownloadStatus.COMPLETED
    val isFailed = status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED
    val isRunning = status == DownloadStatus.DOWNLOADING
    val isPending = status == DownloadStatus.PENDING
    val videoTint = admCategoryTint(AdmCategory.VIDEO)

    val borderCol = when {
        isFailed -> StatusError.copy(alpha = 0.45f)
        isCompleted -> StatusSuccess.copy(alpha = 0.25f)
        else -> style.borderTopColor.copy(alpha = 0.25f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
    ) {
        LiquidGlassCard(
            cornerRadius = 15.dp,
            elevated = isRunning,
            contentPadding = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.9.dp, borderCol, RoundedCornerShape(15.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCompleted -> StatusSuccess.copy(alpha = 0.22f)
                                    isFailed -> StatusError.copy(alpha = 0.22f)
                                    isRunning -> StatusSuccess.copy(alpha = 0.22f)
                                    else -> style.textMuted.copy(alpha = 0.22f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isCompleted -> Icons.Rounded.CheckCircle
                                isFailed -> Icons.Rounded.ErrorOutline
                                isRunning -> Icons.Rounded.PlayArrow
                                else -> Icons.Rounded.Pause
                            },
                            contentDescription = null,
                            tint = when {
                                isCompleted -> StatusSuccess
                                isFailed -> StatusError
                                isRunning -> StatusSuccess
                                else -> style.textSecondary
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = style.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!item.posterUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(videoTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(videoTint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = admCategoryIcon(AdmCategory.VIDEO),
                                contentDescription = item.qualityLabel,
                                tint = videoTint,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                if (isCompleted) {
                    val effectiveBytes = item.totalBytes.coerceAtLeast(item.downloadedBytes)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    if (effectiveBytes > 0L) append(AdmFormatters.formatCompactBytes(effectiveBytes))
                                    if (item.qualityLabel.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(item.qualityLabel)
                                    }
                                    if (item.format.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(item.format.uppercase())
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp,
                                    color = StatusSuccess
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = AdmFormatters.formatDateTime(item.createdAt),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp,
                                    color = style.textMuted
                                ),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    val targetBytes = item.totalBytes.coerceAtLeast(0L)
                    val rawFraction = if (targetBytes > 0L) {
                        (item.downloadedBytes.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val animatedFraction by animateFloatAsState(
                        targetValue = rawFraction,
                        animationSpec = tween(durationMillis = 240),
                        label = "vid_bar"
                    )
                    val barColor = when {
                        isFailed -> StatusError
                        isRunning -> StatusSuccess
                        else -> style.palette.primary.copy(alpha = 0.72f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (style.isDark) Color.White.copy(alpha = 0.14f) else Color(0x220F172A))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(if (targetBytes > 0L) animatedFraction.coerceAtLeast(0.02f) else if (isRunning || isPending) 0.25f else 0.02f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(barColor)
                        )
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (targetBytes > 0L) {
                                    "${AdmFormatters.formatCompactBytes(item.downloadedBytes)} / ${AdmFormatters.formatCompactBytes(targetBytes)}"
                                } else {
                                    AdmFormatters.formatCompactBytes(item.downloadedBytes)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp
                                ),
                                color = style.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.2f)
                            )
                            Text(
                                text = when {
                                    isRunning && item.speedBytesPerSec > 0L -> formatSpeedBytesPerSec(item.speedBytesPerSec)
                                    isFailed -> item.errorMessage?.takeIf { it.isNotBlank() } ?: appStrings.statusLabel(status)
                                    isPending && !item.errorMessage.isNullOrBlank() -> item.errorMessage
                                    else -> appStrings.statusLabel(status)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = when {
                                    isRunning -> style.palette.primary
                                    isPending && !item.errorMessage.isNullOrBlank() -> StatusWarning
                                    isFailed -> StatusError
                                    else -> style.textMuted
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.4f, fill = false)
                            )
                            val rightText = if (isRunning && item.speedBytesPerSec > 0L && targetBytes > item.downloadedBytes) {
                                val remSec = (targetBytes - item.downloadedBytes) / item.speedBytesPerSec
                                formatEtaSeconds(remSec, appStrings)
                            } else {
                                item.qualityLabel
                            }
                            if (rightText.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = rightText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp
                                    ),
                                    color = style.textMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Physical LTR split-tap overlay:
        // Left side = Open / Pause / Resume / Retry
        // Right side = Open Video quick-actions menu (Video Assistant, Copy, Cancel, Delete)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .combinedClickable(
                            onClick = onLeftTap,
                            onLongClick = onLongClick
                        )
                )
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .combinedClickable(
                            onClick = onRightTap,
                            onLongClick = onLongClick
                        )
                )
            }
        }
    }
}
