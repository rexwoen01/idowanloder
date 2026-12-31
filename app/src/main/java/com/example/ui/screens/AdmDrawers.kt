package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.DownloadEntity
import com.example.data.model.AdmCategory
import com.example.data.model.AdmSettings
import com.example.data.model.AdmSortDirection
import com.example.data.model.AdmSortOrder
import com.example.data.model.AdmStatusFilter
import com.example.data.model.AdmStrings
import com.example.data.model.AdmTimeFilter
import com.example.data.model.DownloadStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Helper to check whether a download timestamp matches the selected AdmTimeFilter bucket.
 */
internal fun matchesAdmTimeFilter(timestampMs: Long, filter: AdmTimeFilter, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (filter == AdmTimeFilter.ALL) return true
    if (timestampMs <= 0L) return false
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = cal.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L
    val weekAgo = nowMs - 7L * 24L * 60L * 60L * 1000L
    val monthAgo = nowMs - 30L * 24L * 60L * 60L * 1000L
    val yearAgo = nowMs - 365L * 24L * 60L * 60L * 1000L
    return when (filter) {
        AdmTimeFilter.ALL -> true
        AdmTimeFilter.TODAY -> timestampMs >= startOfToday
        AdmTimeFilter.YESTERDAY -> timestampMs in startOfYesterday until startOfToday
        AdmTimeFilter.WEEK -> timestampMs >= weekAgo
        AdmTimeFilter.MONTH -> timestampMs >= monthAgo
        AdmTimeFilter.YEAR -> timestampMs >= yearAgo
    }
}

/**
 * Exact ADM two-side interactive drawer host rendered ABOVE the outer floating bottom nav bar:
 * - Physical LEFT edge  → Settings / Quick Tools Drawer (slides smoothly left ↔ right with finger)
 * - Physical RIGHT edge → Category / Status / Time / Sorting Drawer (slides smoothly right ↔ left with finger)
 * Both drawers track drag gestures 1:1 and settle cleanly at the halfway point without teleporting in RTL.
 */
@Composable
fun AdmInteractiveDrawersHost(
    admStrings: AdmStrings,
    contentLayoutDirection: LayoutDirection,
    enabled: Boolean,
    showLeftMenu: Boolean,
    showRightFilter: Boolean,
    allItems: List<AdmDownloadEntity>,
    videoItems: List<DownloadEntity> = emptyList(),
    settings: AdmSettings,
    selectedCategory: AdmCategory,
    selectedStatus: AdmStatusFilter,
    selectedTime: AdmTimeFilter,
    selectedSort: AdmSortOrder,
    selectedSortDir: AdmSortDirection,
    onSetLeftOpen: (Boolean) -> Unit,
    onSetRightOpen: (Boolean) -> Unit,
    onUpdateSettings: ((AdmSettings) -> AdmSettings) -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onOpenProfiles: () -> Unit,
    onImportTxt: () -> Unit,
    onExportBackup: () -> Unit,
    onClearFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onCategorySelected: (AdmCategory) -> Unit,
    onStatusSelected: (AdmStatusFilter) -> Unit,
    onTimeSelected: (AdmTimeFilter) -> Unit,
    onSortSelected: (AdmSortOrder, AdmSortDirection) -> Unit
) {
    if (!enabled) return

    val style = LocalGlassStyle.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val drawerWidthDp = 304.dp
    val drawerWidthPx = with(density) { drawerWidthDp.toPx() }
    val admTeal = if (style.isDark) Color(0xFF4FB5AC) else style.palette.primary
    val drawerBg = if (style.isDark) Color(0xFA111618) else Color(0xFAF8FAFF)

    val leftProgress = remember { Animatable(if (showLeftMenu) 1f else 0f) }
    val rightProgress = remember { Animatable(if (showRightFilter) 1f else 0f) }

    LaunchedEffect(showLeftMenu) {
        leftProgress.animateTo(
            targetValue = if (showLeftMenu) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f)
        )
    }
    LaunchedEffect(showRightFilter) {
        rightProgress.animateTo(
            targetValue = if (showRightFilter) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f)
        )
    }

    var isDraggingLeftEdge by remember { mutableStateOf(false) }
    var isDraggingRightEdge by remember { mutableStateOf(false) }
    val anyOpenOrDragging = leftProgress.value > 0.005f || rightProgress.value > 0.005f
    val scrimAlpha = maxOf(leftProgress.value, rightProgress.value) * 0.56f

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle physical LEFT edge drag strip stays mounted while actively dragging
            if (!anyOpenOrDragging || isDraggingLeftEdge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(18.dp)
                        .fillMaxHeight()
                        .padding(vertical = 76.dp)
                        .pointerInput(drawerWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDraggingLeftEdge = true },
                                onDragEnd = {
                                    val open = leftProgress.value >= 0.35f
                                    isDraggingLeftEdge = false
                                    scope.launch {
                                        leftProgress.animateTo(
                                            if (open) 1f else 0f,
                                            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f)
                                        )
                                    }
                                    onSetLeftOpen(open)
                                },
                                onDragCancel = {
                                    isDraggingLeftEdge = false
                                    scope.launch { leftProgress.animateTo(0f) }
                                    onSetLeftOpen(false)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (dragAmount > 0f || leftProgress.value > 0f) {
                                        change.consume()
                                        val next = (leftProgress.value + dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { leftProgress.snapTo(next) }
                                    }
                                }
                            )
                        }
                )
            }
            // Subtle physical RIGHT edge drag strip stays mounted while actively dragging
            if (!anyOpenOrDragging || isDraggingRightEdge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(18.dp)
                        .fillMaxHeight()
                        .padding(vertical = 76.dp)
                        .pointerInput(drawerWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDraggingRightEdge = true },
                                onDragEnd = {
                                    val open = rightProgress.value >= 0.35f
                                    isDraggingRightEdge = false
                                    scope.launch {
                                        rightProgress.animateTo(
                                            if (open) 1f else 0f,
                                            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f)
                                        )
                                    }
                                    onSetRightOpen(open)
                                },
                                onDragCancel = {
                                    isDraggingRightEdge = false
                                    scope.launch { rightProgress.animateTo(0f) }
                                    onSetRightOpen(false)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (dragAmount < 0f || rightProgress.value > 0f) {
                                        change.consume()
                                        val next = (rightProgress.value - dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { rightProgress.snapTo(next) }
                                    }
                                }
                            )
                        }
                )
            }

            // Dim scrim covering full screen INCLUDING bottom nav bar when either drawer is visible
            if (anyOpenOrDragging) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onSetLeftOpen(false)
                            onSetRightOpen(false)
                        }
                        .pointerInput(drawerWidthPx) {
                            var isLeftActive = true
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isLeftActive = leftProgress.value >= rightProgress.value
                                },
                                onDragEnd = {
                                    if (isLeftActive) {
                                        val open = leftProgress.value >= 0.5f
                                        scope.launch {
                                            leftProgress.animateTo(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f))
                                        }
                                        onSetLeftOpen(open)
                                    } else {
                                        val open = rightProgress.value >= 0.5f
                                        scope.launch {
                                            rightProgress.animateTo(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f))
                                        }
                                        onSetRightOpen(open)
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    if (isLeftActive) {
                                        val next = (leftProgress.value + dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { leftProgress.snapTo(next) }
                                    } else {
                                        val next = (rightProgress.value - dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { rightProgress.snapTo(next) }
                                    }
                                }
                            )
                        }
                )
            }

            // Physical LEFT Menu Drawer (Downloading, Notifications, Scheduler, Tools)
            if (leftProgress.value > 0.005f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((-(1f - leftProgress.value) * drawerWidthPx).roundToInt(), 0) }
                        .width(drawerWidthDp)
                        .fillMaxHeight()
                        .background(drawerBg)
                        .border(0.8.dp, style.dividerColor)
                        .pointerInput(drawerWidthPx) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val open = leftProgress.value >= 0.55f
                                    scope.launch {
                                        leftProgress.animateTo(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f))
                                    }
                                    onSetLeftOpen(open)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (dragAmount < 0f || leftProgress.value < 1f) {
                                        change.consume()
                                        val next = (leftProgress.value + dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { leftProgress.snapTo(next) }
                                    }
                                }
                            )
                        }
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides contentLayoutDirection) {
                        AdmLeftSettingsMenuContent(
                            admStrings = admStrings,
                            settings = settings,
                            accent = admTeal,
                            onUpdate = onUpdateSettings,
                            onOpenGeneralSettings = {
                                onSetLeftOpen(false)
                                onOpenGeneralSettings()
                            },
                            onOpenProfiles = {
                                onSetLeftOpen(false)
                                onOpenProfiles()
                            },
                            onImportTxt = {
                                onSetLeftOpen(false)
                                onImportTxt()
                            },
                            onExportBackup = {
                                onSetLeftOpen(false)
                                onExportBackup()
                            },
                            onClearFailed = {
                                onSetLeftOpen(false)
                                onClearFailed()
                            },
                            onClearCompleted = {
                                onSetLeftOpen(false)
                                onClearCompleted()
                            },
                            onClose = { onSetLeftOpen(false) }
                        )
                    }
                }
            }

            // Physical RIGHT Filter & Sort Drawer (Category, Status, Time, Sorting ↑/↓)
            if (rightProgress.value > 0.005f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset { IntOffset(((1f - rightProgress.value) * drawerWidthPx).roundToInt(), 0) }
                        .width(drawerWidthDp)
                        .fillMaxHeight()
                        .background(drawerBg)
                        .border(0.8.dp, style.dividerColor)
                        .pointerInput(drawerWidthPx) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val open = rightProgress.value >= 0.55f
                                    scope.launch {
                                        rightProgress.animateTo(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f))
                                    }
                                    onSetRightOpen(open)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (dragAmount > 0f || rightProgress.value < 1f) {
                                        change.consume()
                                        val next = (rightProgress.value - dragAmount / drawerWidthPx).coerceIn(0f, 1f)
                                        scope.launch { rightProgress.snapTo(next) }
                                    }
                                }
                            )
                        }
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides contentLayoutDirection) {
                        AdmRightFilterDrawerContent(
                            admStrings = admStrings,
                            allItems = allItems,
                            videoItems = videoItems,
                            selectedCategory = selectedCategory,
                            selectedStatus = selectedStatus,
                            selectedTime = selectedTime,
                            selectedSort = selectedSort,
                            selectedSortDir = selectedSortDir,
                            accent = admTeal,
                            onCategorySelected = {
                                onCategorySelected(it)
                                onSetRightOpen(false)
                            },
                            onStatusSelected = {
                                onStatusSelected(it)
                                onSetRightOpen(false)
                            },
                            onTimeSelected = {
                                onTimeSelected(it)
                                onSetRightOpen(false)
                            },
                            onSortSelected = { order, dir ->
                                onSortSelected(order, dir)
                                onSetRightOpen(false)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdmLeftSettingsMenuContent(
    admStrings: AdmStrings,
    settings: AdmSettings,
    accent: Color,
    onUpdate: ((AdmSettings) -> AdmSettings) -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onOpenProfiles: () -> Unit,
    onImportTxt: () -> Unit,
    onExportBackup: () -> Unit,
    onClearFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onClose: () -> Unit
) {
    val style = LocalGlassStyle.current
    var secDownloadingOpen by remember { mutableStateOf(true) }
    var secNotifOpen by remember { mutableStateOf(true) }
    var secSchedulerOpen by remember { mutableStateOf(false) }
    var secToolsOpen by remember { mutableStateOf(true) }

    var startTimeDraft by remember(settings.scheduleStartTime) { mutableStateOf(settings.scheduleStartTime) }
    var stopTimeDraft by remember(settings.scheduleStopTime) { mutableStateOf(settings.scheduleStopTime) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Drawer title row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = admStrings.admSettings,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = style.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = style.textSecondary)
            }
        }

        // Section: Downloading
        DrawerAccordionHeader(
            title = admStrings.secDownloading,
            expanded = secDownloadingOpen,
            accent = accent,
            onToggle = { secDownloadingOpen = !secDownloadingOpen }
        )
        AnimatedVisibility(visible = secDownloadingOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Simultaneous downloads slider (1..3)
                DrawerSliderRow(
                    label = admStrings.simultaneousLabel(settings.simultaneousDownloads),
                    value = settings.simultaneousDownloads.toFloat(),
                    range = 1f..3f,
                    steps = 1,
                    accent = accent
                ) { v -> onUpdate { it.copy(simultaneousDownloads = v.toInt().coerceIn(1, 3)) } }

                // Threads per download slider (1..9)
                DrawerSliderRow(
                    label = admStrings.threadsDefaultLabel(settings.threadsPerDownload),
                    value = settings.threadsPerDownload.toFloat(),
                    range = 1f..9f,
                    steps = 7,
                    accent = accent
                ) { v -> onUpdate { it.copy(threadsPerDownload = v.toInt().coerceIn(1, 9)) } }

                // Download speed limit slider
                DrawerSliderRow(
                    label = "${admStrings.editorSpeedLabel}: ${
                        if (settings.speedLimitKbps <= 0) admStrings.editorSpeedMax else "${settings.speedLimitKbps} KB/s"
                    }",
                    value = settings.speedLimitKbps.coerceIn(0, 10240).toFloat(),
                    range = 0f..10240f,
                    steps = 0,
                    accent = accent
                ) { v ->
                    val kbps = (v.toInt() / 128) * 128
                    onUpdate { it.copy(speedLimitKbps = kbps) }
                }

                DrawerSwitchRow(admStrings.preallocateLabel, settings.preallocateFile, accent) { on ->
                    onUpdate { it.copy(preallocateFile = on) }
                }
                DrawerSwitchRow(admStrings.autoResumeLabel, settings.autoResumeOnError, accent) { on ->
                    onUpdate { it.copy(autoResumeOnError = on) }
                }
                DrawerSwitchRow(admStrings.lowBatteryLabel, settings.stopOnLowBattery, accent) { on ->
                    onUpdate { it.copy(stopOnLowBattery = on) }
                }
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Section: Alerts (sound & vibration — global notification toggle lives in Settings)
        DrawerAccordionHeader(
            title = admStrings.secNotifications,
            expanded = secNotifOpen,
            accent = accent,
            onToggle = { secNotifOpen = !secNotifOpen }
        )
        AnimatedVisibility(visible = secNotifOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                DrawerSwitchRow(admStrings.soundLabel, settings.enableSound, accent) { on ->
                    onUpdate { it.copy(enableSound = on) }
                }
                DrawerSwitchRow(admStrings.vibrationLabel, settings.enableVibration, accent) { on ->
                    onUpdate { it.copy(enableVibration = on) }
                }
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Section: Scheduler
        DrawerAccordionHeader(
            title = admStrings.secScheduler,
            expanded = secSchedulerOpen,
            accent = accent,
            onToggle = { secSchedulerOpen = !secSchedulerOpen }
        )
        AnimatedVisibility(visible = secSchedulerOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerSwitchRow(admStrings.schedulerEnabledLabel, settings.schedulerEnabled, accent) { on ->
                    onUpdate { it.copy(schedulerEnabled = on) }
                }
                if (settings.schedulerEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallTimeInput(admStrings.startTimeLabel, startTimeDraft, accent, Modifier.weight(1f)) { txt ->
                            startTimeDraft = txt
                            onUpdate { it.copy(scheduleStartTime = txt) }
                        }
                        SmallTimeInput(admStrings.stopTimeLabel, stopTimeDraft, accent, Modifier.weight(1f)) { txt ->
                            stopTimeDraft = txt
                            onUpdate { it.copy(scheduleStopTime = txt) }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Section: Tools
        DrawerAccordionHeader(
            title = admStrings.secTools,
            expanded = secToolsOpen,
            accent = accent,
            onToggle = { secToolsOpen = !secToolsOpen }
        )
        AnimatedVisibility(visible = secToolsOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                DrawerActionRow(Icons.Rounded.Tune, com.example.data.model.LocalAppStrings.current.navSettings, accent, onOpenGeneralSettings)
                DrawerActionRow(Icons.Rounded.Public, admStrings.siteProfiles, accent, onOpenProfiles)
                DrawerActionRow(Icons.Rounded.FileUpload, admStrings.importTxt, style.textSecondary, onImportTxt)
                DrawerActionRow(Icons.Rounded.Save, admStrings.exportBackup, style.textSecondary, onExportBackup)
                DrawerActionRow(Icons.Outlined.DeleteOutline, admStrings.clearFailed, StatusWarning, onClearFailed)
                DrawerActionRow(Icons.Rounded.DeleteSweep, admStrings.clearSuccessful, style.textSecondary, onClearCompleted)
            }
        }
        Spacer(Modifier.size(12.dp))
    }
}

@Composable
private fun AdmRightFilterDrawerContent(
    admStrings: AdmStrings,
    allItems: List<AdmDownloadEntity>,
    videoItems: List<DownloadEntity>,
    selectedCategory: AdmCategory,
    selectedStatus: AdmStatusFilter,
    selectedTime: AdmTimeFilter,
    selectedSort: AdmSortOrder,
    selectedSortDir: AdmSortDirection,
    accent: Color,
    onCategorySelected: (AdmCategory) -> Unit,
    onStatusSelected: (AdmStatusFilter) -> Unit,
    onTimeSelected: (AdmTimeFilter) -> Unit,
    onSortSelected: (AdmSortOrder, AdmSortDirection) -> Unit
) {
    val style = LocalGlassStyle.current
    var catOpen by remember { mutableStateOf(true) }
    var statusOpen by remember { mutableStateOf(true) }
    var timeOpen by remember { mutableStateOf(true) }
    var sortOpen by remember { mutableStateOf(true) }
    var showCounts by remember { mutableStateOf(true) }

    val totalCount = allItems.size + videoItems.size
    val catCounts = remember(allItems, videoItems) {
        buildMap {
            put(AdmCategory.ALL, totalCount)
            AdmCategory.selectableCategories.forEach { cat ->
                val base = allItems.count { it.category == cat.name }
                put(cat, if (cat == AdmCategory.VIDEO) base + videoItems.size else base)
            }
        }
    }
    val failedCount = remember(allItems, videoItems) {
        allItems.count { it.status == DownloadStatus.FAILED.name } +
            videoItems.count { it.status == DownloadStatus.FAILED.name || it.status == DownloadStatus.CANCELLED.name }
    }
    val successCount = remember(allItems, videoItems) {
        allItems.count { it.status == DownloadStatus.COMPLETED.name } +
            videoItems.count { it.status == DownloadStatus.COMPLETED.name }
    }
    val timeCounts = remember(allItems, videoItems) {
        val now = System.currentTimeMillis()
        buildMap {
            AdmTimeFilter.entries.forEach { tf ->
                val admCount = allItems.count { item ->
                    val ts = item.completedAt.takeIf { it > 0L } ?: item.createdAt
                    matchesAdmTimeFilter(ts, tf, now)
                }
                val vidCount = videoItems.count { v ->
                    matchesAdmTimeFilter(v.createdAt, tf, now)
                }
                put(tf, admCount + vidCount)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Category header with Eye toggle (matches ADM video frame 00:06!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = admStrings.categoryHeader,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = style.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .clickable { catOpen = !catOpen }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showCounts = !showCounts }) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = null,
                        tint = if (showCounts) accent else style.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = { catOpen = !catOpen }) {
                    Icon(
                        imageVector = if (catOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = style.textSecondary
                    )
                }
            }
        }
        AnimatedVisibility(visible = catOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdmCategory.entries.forEach { cat ->
                    FilterDrawerRow(
                        icon = admCategoryIcon(cat),
                        iconTint = if (cat == AdmCategory.ALL) accent else admCategoryTint(cat),
                        label = admStrings.categoryLabel(cat),
                        badge = if (showCounts) (catCounts[cat] ?: 0).takeIf { it > 0 }?.toString() else null,
                        selected = selectedCategory == cat,
                        accent = accent,
                        onClick = { onCategorySelected(cat) }
                    )
                }
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Status section
        DrawerAccordionHeader(
            title = admStrings.statusHeader,
            expanded = statusOpen,
            accent = accent,
            onToggle = { statusOpen = !statusOpen }
        )
        AnimatedVisibility(visible = statusOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FilterDrawerRow(
                    icon = Icons.Rounded.AllInclusive,
                    iconTint = accent,
                    label = admStrings.statusAll,
                    badge = if (showCounts) totalCount.takeIf { it > 0 }?.toString() else null,
                    selected = selectedStatus == AdmStatusFilter.ALL,
                    accent = accent,
                    onClick = { onStatusSelected(AdmStatusFilter.ALL) }
                )
                FilterDrawerRow(
                    icon = Icons.Rounded.Cancel,
                    iconTint = StatusError,
                    label = admStrings.statusFailed,
                    badge = if (showCounts) failedCount.takeIf { it > 0 }?.toString() else null,
                    selected = selectedStatus == AdmStatusFilter.FAILED,
                    accent = accent,
                    onClick = { onStatusSelected(AdmStatusFilter.FAILED) }
                )
                FilterDrawerRow(
                    icon = Icons.Rounded.CheckCircle,
                    iconTint = StatusSuccess,
                    label = admStrings.statusSuccessful,
                    badge = if (showCounts) successCount.takeIf { it > 0 }?.toString() else null,
                    selected = selectedStatus == AdmStatusFilter.SUCCESSFUL,
                    accent = accent,
                    onClick = { onStatusSelected(AdmStatusFilter.SUCCESSFUL) }
                )
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Time section (exact match to ADM video frames 00:01–00:03!)
        DrawerAccordionHeader(
            title = admStrings.timeHeader,
            expanded = timeOpen,
            accent = accent,
            onToggle = { timeOpen = !timeOpen }
        )
        AnimatedVisibility(visible = timeOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdmTimeFilter.entries.forEach { tf ->
                    val icon = when (tf) {
                        AdmTimeFilter.ALL -> Icons.Rounded.AllInclusive
                        AdmTimeFilter.TODAY, AdmTimeFilter.YESTERDAY -> Icons.Outlined.CalendarToday
                        else -> Icons.Outlined.DateRange
                    }
                    FilterDrawerRow(
                        icon = icon,
                        iconTint = if (tf == AdmTimeFilter.ALL) accent else style.textSecondary,
                        label = admStrings.timeFilterLabel(tf),
                        badge = if (showCounts) (timeCounts[tf] ?: 0).takeIf { it > 0 }?.toString() else null,
                        selected = selectedTime == tf,
                        accent = accent,
                        onClick = { onTimeSelected(tf) }
                    )
                }
            }
        }

        HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

        // Sorting section with Ascending / Descending pairs (matches ADM video frame 00:04!)
        DrawerAccordionHeader(
            title = admStrings.sortHeader,
            expanded = sortOpen,
            accent = accent,
            onToggle = { sortOpen = !sortOpen }
        )
        AnimatedVisibility(visible = sortOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdmSortOrder.entries.forEach { order ->
                    listOf(AdmSortDirection.DESC, AdmSortDirection.ASC).forEach { dir ->
                        val isSel = selectedSort == order && selectedSortDir == dir
                        FilterDrawerRow(
                            icon = if (dir == AdmSortDirection.ASC) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            iconTint = if (isSel) accent else style.textSecondary,
                            label = admStrings.sortLabel(order),
                            badge = null,
                            selected = isSel,
                            accent = accent,
                            onClick = { onSortSelected(order, dir) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(12.dp))
    }
}

@Composable
private fun DrawerAccordionHeader(
    title: String,
    expanded: Boolean,
    accent: Color,
    onToggle: () -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (expanded) accent else style.textPrimary
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = style.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun FilterDrawerRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    badge: String?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) style.textPrimary else style.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (selected) accent else style.textMuted
            )
        }
    }
}

@Composable
private fun DrawerSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 3.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = style.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent
            )
        )
    }
}

@Composable
private fun DrawerSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    val style = LocalGlassStyle.current
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = style.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = style.dividerColor
            )
        )
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = style.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmallTimeInput(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    val style = LocalGlassStyle.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = style.textMuted)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = if (style.isDark) 0.06f else 0.7f))
                    .border(0.8.dp, style.dividerColor, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(
                        color = style.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
