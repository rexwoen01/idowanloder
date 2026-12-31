package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VideoFile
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.AdmSiteProfileEntity
import com.example.data.model.AdmCategory
import com.example.data.model.AdmSettings
import com.example.data.model.AdmSortOrder
import com.example.data.model.AdmStatusFilter
import com.example.data.model.DownloadStatus
import com.example.data.model.LocalAdmStrings
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

internal fun admCategoryIcon(cat: AdmCategory): ImageVector = when (cat) {
    AdmCategory.ALL -> Icons.Rounded.AllInclusive
    AdmCategory.ARCHIVES -> Icons.Rounded.FolderZip
    AdmCategory.PROGRAMS -> Icons.Rounded.Android
    AdmCategory.VIDEO -> Icons.Rounded.VideoFile
    AdmCategory.MUSIC -> Icons.Rounded.AudioFile
    AdmCategory.IMAGES -> Icons.Rounded.Image
    AdmCategory.DOCUMENTS -> Icons.Rounded.Description
    AdmCategory.OTHERS -> Icons.Rounded.InsertDriveFile
}

internal fun admCategoryTint(cat: AdmCategory): Color = when (cat) {
    AdmCategory.ARCHIVES -> Color(0xFFF59E0B)
    AdmCategory.PROGRAMS -> Color(0xFF34D399)
    AdmCategory.VIDEO -> Color(0xFF60A5FA)
    AdmCategory.MUSIC -> Color(0xFFA78BFA)
    AdmCategory.IMAGES -> Color(0xFFF472B6)
    AdmCategory.DOCUMENTS -> Color(0xFF38BDF8)
    else -> Color(0xFF94A3B8)
}

/**
 * ADM-style left navigation drawer with Category counts, Status filter, and Sort order.
 */
@Composable
fun AdmLeftFilterDrawer(
    visible: Boolean,
    allItems: List<AdmDownloadEntity>,
    selectedCategory: AdmCategory,
    selectedStatus: AdmStatusFilter,
    selectedSort: AdmSortOrder,
    onCategorySelected: (AdmCategory) -> Unit,
    onStatusSelected: (AdmStatusFilter) -> Unit,
    onSortSelected: (AdmSortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    val counts = remember(allItems) {
        val map = mutableMapOf<AdmCategory, Int>()
        map[AdmCategory.ALL] = allItems.size
        AdmCategory.selectableCategories.forEach { cat ->
            map[cat] = allItems.count { it.category == cat.name }
        }
        map
    }
    val failedCount = remember(allItems) { allItems.count { it.status == DownloadStatus.FAILED.name } }
    val successCount = remember(allItems) { allItems.count { it.status == DownloadStatus.COMPLETED.name } }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { -it }),
            exit = slideOutHorizontally(targetOffsetX = { -it }),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Column(
                modifier = Modifier
                    .width(292.dp)
                    .fillMaxHeight()
                    .background(
                        if (style.isDark) Color(0xF511151C) else Color(0xF7F8FAFF)
                    )
                    .border(0.8.dp, style.dividerColor)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = s.tabTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = style.textSecondary)
                    }
                }

                // Category section
                Text(
                    text = s.categoryHeader,
                    style = MaterialTheme.typography.labelLarge,
                    color = style.textSecondary,
                    modifier = Modifier.padding(top = 4.dp, start = 6.dp)
                )
                AdmCategory.entries.forEach { cat ->
                    val isSel = selectedCategory == cat
                    val count = counts[cat] ?: 0
                    DrawerRow(
                        icon = admCategoryIcon(cat),
                        iconTint = if (cat == AdmCategory.ALL) style.palette.primary else admCategoryTint(cat),
                        label = s.categoryLabel(cat),
                        badge = count.takeIf { it > 0 }?.toString(),
                        selected = isSel,
                        onClick = {
                            onCategorySelected(cat)
                            onDismiss()
                        }
                    )
                }

                HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

                // Status section
                Text(
                    text = s.statusHeader,
                    style = MaterialTheme.typography.labelLarge,
                    color = style.textSecondary,
                    modifier = Modifier.padding(start = 6.dp)
                )
                DrawerRow(
                    icon = Icons.Rounded.AllInclusive,
                    iconTint = style.palette.primary,
                    label = s.statusAll,
                    badge = allItems.size.takeIf { it > 0 }?.toString(),
                    selected = selectedStatus == AdmStatusFilter.ALL,
                    onClick = {
                        onStatusSelected(AdmStatusFilter.ALL)
                        onDismiss()
                    }
                )
                DrawerRow(
                    icon = Icons.Rounded.Cancel,
                    iconTint = StatusError,
                    label = s.statusFailed,
                    badge = failedCount.takeIf { it > 0 }?.toString(),
                    selected = selectedStatus == AdmStatusFilter.FAILED,
                    onClick = {
                        onStatusSelected(AdmStatusFilter.FAILED)
                        onDismiss()
                    }
                )
                DrawerRow(
                    icon = Icons.Rounded.CheckCircle,
                    iconTint = StatusSuccess,
                    label = s.statusSuccessful,
                    badge = successCount.takeIf { it > 0 }?.toString(),
                    selected = selectedStatus == AdmStatusFilter.SUCCESSFUL,
                    onClick = {
                        onStatusSelected(AdmStatusFilter.SUCCESSFUL)
                        onDismiss()
                    }
                )

                HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 4.dp))

                // Sort section
                Text(
                    text = s.sortHeader,
                    style = MaterialTheme.typography.labelLarge,
                    color = style.textSecondary,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdmSortOrder.entries.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { order ->
                                GlassChip(
                                    text = s.sortLabel(order),
                                    selected = selectedSort == order,
                                    onClick = {
                                        onSortSelected(order)
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(if (selected) style.palette.primary.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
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
                color = if (selected) style.palette.primary else style.textMuted
            )
        }
    }
}

/**
 * Long-press context menu dialog matching ADM quick item management.
 */
@Composable
fun AdmContextMenuDialog(
    item: AdmDownloadEntity,
    onStartOrPause: () -> Unit,
    onRestart: () -> Unit,
    onEdit: () -> Unit,
    onOpen: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onMoveTop: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    val isCompleted = item.status == DownloadStatus.COMPLETED.name
    val isRunning = item.status == DownloadStatus.DOWNLOADING.name || item.status == DownloadStatus.PENDING.name

    Dialog(onDismissRequest = onDismiss) {
        LiquidGlassCard(
            cornerRadius = 24.dp,
            elevated = true,
            tintOverride = if (style.isDark) Color(0xF5151921) else style.cardElevatedFill,
            contentPadding = 16.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                HorizontalDivider(color = style.dividerColor)

                if (isCompleted) {
                    ContextRow(Icons.Rounded.OpenInNew, s.ctxOpen, style.palette.primary) {
                        onOpen(); onDismiss()
                    }
                } else {
                    ContextRow(
                        if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (isRunning) s.ctxPause else s.ctxStart,
                        style.palette.primary
                    ) {
                        onStartOrPause(); onDismiss()
                    }
                }
                ContextRow(Icons.Rounded.Refresh, s.ctxRestart, style.textPrimary) {
                    onRestart(); onDismiss()
                }
                ContextRow(Icons.Rounded.Edit, s.ctxEdit, style.textPrimary) {
                    onEdit(); onDismiss()
                }
                ContextRow(Icons.Rounded.VerticalAlignTop, s.ctxMoveTop, style.textPrimary) {
                    onMoveTop(); onDismiss()
                }
                ContextRow(Icons.Rounded.ContentCopy, s.ctxCopyLink, style.textPrimary) {
                    onCopyLink(); onDismiss()
                }
                ContextRow(Icons.Rounded.Share, s.ctxShare, style.textPrimary) {
                    onShare(); onDismiss()
                }
                HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 2.dp))
                ContextRow(Icons.Rounded.DeleteOutline, s.ctxDelete, StatusError) {
                    onDelete(); onDismiss()
                }
            }
        }
    }
}

/**
 * Quick action dialog for video downloads in the unified Downloads list, preserving every video
 * and Video Assistant feature (Play, Fullscreen, Popup, Cast, Rotate, Pause/Resume/Retry/Cancel,
 * Copy Link, Delete).
 */
@Composable
fun VideoContextMenuDialog(
    item: com.example.data.local.DownloadEntity,
    appLanguage: com.example.data.model.AppLanguage,
    videoAssistantEnabled: Boolean,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onCopyLink: () -> Unit,
    onDelete: () -> Unit,
    onLaunchVideoAssistant: (VideoAssistantMode) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val appStrings = com.example.data.model.LocalAppStrings.current
    val vaStrings = remember(appLanguage) { videoAssistantStringsFor(appLanguage) }
    val status = remember(item.status) {
        runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.PENDING)
    }

    Dialog(onDismissRequest = onDismiss) {
        LiquidGlassCard(
            cornerRadius = 22.dp,
            elevated = true,
            tintOverride = if (style.isDark) Color(0xF5151921) else style.cardElevatedFill,
            contentPadding = 14.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
                HorizontalDivider(color = style.dividerColor)

                when (status) {
                    DownloadStatus.COMPLETED -> {
                        ContextRow(Icons.Rounded.PlayArrow, appStrings.playBtn, style.palette.primary) {
                            onOpen(); onDismiss()
                        }
                        if (videoAssistantEnabled) {
                            ContextRow(Icons.Rounded.Fullscreen, vaStrings.fullScreen, style.textPrimary) {
                                onLaunchVideoAssistant(VideoAssistantMode.FULLSCREEN); onDismiss()
                            }
                            ContextRow(Icons.Rounded.PictureInPictureAlt, vaStrings.popupPlayer, style.textPrimary) {
                                onLaunchVideoAssistant(VideoAssistantMode.POPUP); onDismiss()
                            }
                            ContextRow(Icons.Rounded.Cast, vaStrings.cast, style.textPrimary) {
                                onLaunchVideoAssistant(VideoAssistantMode.CAST); onDismiss()
                            }
                            ContextRow(Icons.Rounded.ScreenRotation, vaStrings.rotateScreen, style.textPrimary) {
                                onLaunchVideoAssistant(VideoAssistantMode.ROTATE); onDismiss()
                            }
                        }
                    }
                    DownloadStatus.DOWNLOADING, DownloadStatus.PENDING -> {
                        ContextRow(Icons.Rounded.Pause, appStrings.pauseBtn, style.palette.primary) {
                            onPause(); onDismiss()
                        }
                        ContextRow(Icons.Rounded.Cancel, appStrings.cancelBtn, StatusWarning) {
                            onCancel(); onDismiss()
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        ContextRow(Icons.Rounded.PlayArrow, appStrings.resumeBtn, style.palette.primary) {
                            onResume(); onDismiss()
                        }
                        ContextRow(Icons.Rounded.Cancel, appStrings.cancelBtn, StatusWarning) {
                            onCancel(); onDismiss()
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        ContextRow(Icons.Rounded.Refresh, appStrings.retryBtn, style.palette.primary) {
                            onRetry(); onDismiss()
                        }
                    }
                }
                ContextRow(Icons.Rounded.ContentCopy, appStrings.copyLinkBtn, style.textPrimary) {
                    onCopyLink(); onDismiss()
                }
                HorizontalDivider(color = style.dividerColor, modifier = Modifier.padding(vertical = 2.dp))
                ContextRow(Icons.Rounded.DeleteOutline, appStrings.deleteBtn, StatusError) {
                    onDelete(); onDismiss()
                }
            }
        }
    }
}

@Composable
private fun ContextRow(icon: ImageVector, text: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}

/**
 * ADM Advanced Settings Modal (simultaneous 1..3, threads 1..9, pre-allocate, auto-resume,
 * Wi-Fi only, low battery, auto-categorize, sound/vibration, scheduler, SAF folder).
 */
@Composable
fun AdmSettingsDialog(
    settings: AdmSettings,
    onUpdate: ((AdmSettings) -> AdmSettings) -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    var speedDraft by remember(settings.speedLimitKbps) {
        mutableStateOf(if (settings.speedLimitKbps > 0) settings.speedLimitKbps.toString() else "")
    }
    var startDraft by remember(settings.scheduleStartTime) { mutableStateOf(settings.scheduleStartTime) }
    var stopDraft by remember(settings.scheduleStopTime) { mutableStateOf(settings.scheduleStopTime) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 680.dp),
            cornerRadius = 26.dp,
            elevated = true,
            tintOverride = if (style.isDark) Color(0xF511151C) else style.cardElevatedFill,
            contentPadding = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = s.settingsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = style.textSecondary)
                    }
                }

                SectionTitle(s.secDownloading)

                // Simultaneous downloads slider (1..3)
                LabeledSlider(
                    label = s.simultaneousLabel(settings.simultaneousDownloads),
                    value = settings.simultaneousDownloads.toFloat(),
                    range = 1f..3f,
                    steps = 1
                ) { v -> onUpdate { it.copy(simultaneousDownloads = v.toInt().coerceIn(1, 3)) } }

                // Default threads slider (1..9)
                LabeledSlider(
                    label = s.threadsDefaultLabel(settings.threadsPerDownload),
                    value = settings.threadsPerDownload.toFloat(),
                    range = 1f..9f,
                    steps = 7
                ) { v -> onUpdate { it.copy(threadsPerDownload = v.toInt().coerceIn(1, 9)) } }

                // Speed limit input
                InlineMonoField(
                    label = s.speedLimitDefaultLabel,
                    value = speedDraft,
                    placeholder = s.speedUnlimited,
                    keyboardType = KeyboardType.Number
                ) { txt ->
                    speedDraft = txt.filter { it.isDigit() }
                    onUpdate { it.copy(speedLimitKbps = speedDraft.toIntOrNull() ?: 0) }
                }

                AdmSwitchRow(s.preallocateLabel, s.preallocateSub, settings.preallocateFile) { on ->
                    onUpdate { it.copy(preallocateFile = on) }
                }
                AdmSwitchRow(s.autoResumeLabel, s.autoResumeSub, settings.autoResumeOnError) { on ->
                    onUpdate { it.copy(autoResumeOnError = on) }
                }
                AdmSwitchRow(
                    s.lowBatteryLabel,
                    s.lowBatterySub(settings.lowBatteryPercent),
                    settings.stopOnLowBattery
                ) { on ->
                    onUpdate { it.copy(stopOnLowBattery = on) }
                }

                HorizontalDivider(color = style.dividerColor)
                SectionTitle(s.secNotifications)
                AdmSwitchRow(s.soundLabel, null, settings.enableSound) { on ->
                    onUpdate { it.copy(enableSound = on) }
                }
                AdmSwitchRow(s.vibrationLabel, null, settings.enableVibration) { on ->
                    onUpdate { it.copy(enableVibration = on) }
                }

                HorizontalDivider(color = style.dividerColor)
                SectionTitle(s.secScheduler)
                AdmSwitchRow(s.schedulerEnabledLabel, null, settings.schedulerEnabled) { on ->
                    onUpdate { it.copy(schedulerEnabled = on) }
                }
                if (settings.schedulerEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InlineMonoField(s.startTimeLabel, startDraft, "02:00", modifier = Modifier.weight(1f)) { t ->
                            startDraft = t
                            onUpdate { it.copy(scheduleStartTime = t) }
                        }
                        InlineMonoField(s.stopTimeLabel, stopDraft, "07:00", modifier = Modifier.weight(1f)) { t ->
                            stopDraft = t
                            onUpdate { it.copy(scheduleStopTime = t) }
                        }
                    }
                }

                HorizontalDivider(color = style.dividerColor)
                GlassChip(
                    text = com.example.data.model.LocalAppStrings.current.navSettings,
                    onClick = {
                        onDismiss()
                        onOpenGeneralSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(4.dp))
                LiquidGlassPrimaryButton(
                    text = s.doneBtn,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Site Profiles Manager Dialog (per-domain User-Agent, Referer, Threads, Speed Limit).
 */
@Composable
fun AdmSiteProfilesDialog(
    profiles: List<AdmSiteProfileEntity>,
    onSave: (String, String, String, Int, Int, AdmCategory) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    var domain by remember { mutableStateOf("") }
    var ua by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var threads by remember { mutableStateOf(9) }
    var category by remember { mutableStateOf(AdmCategory.OTHERS) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 600.dp),
            cornerRadius = 26.dp,
            elevated = true,
            tintOverride = if (style.isDark) Color(0xF511151C) else style.cardElevatedFill,
            contentPadding = 18.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.profilesTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, null, tint = style.textSecondary)
                    }
                }

                InlineMonoField(s.domainLabel, domain, "example.com") { domain = it }
                InlineMonoField(s.userAgentField, ua, s.userAgentHint) { ua = it }
                InlineMonoField(s.refererField, referer, "https://") { referer = it }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AdmCategory.selectableCategories) { cat ->
                        GlassChip(
                            text = s.categoryLabel(cat),
                            selected = category == cat,
                            onClick = { category = cat }
                        )
                    }
                }
                LiquidGlassPrimaryButton(
                    text = s.saveBtn,
                    enabled = domain.isNotBlank(),
                    onClick = {
                        onSave(domain, ua, referer, threads, 0, category)
                        domain = ""
                        ua = ""
                        referer = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = style.dividerColor)

                if (profiles.isEmpty()) {
                    Text(
                        text = s.profilesEmpty,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textMuted,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(profiles, key = { it.domain }) { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.domain,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = style.palette.primary
                                    )
                                    Text(
                                        text = "${p.threads}× • ${p.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = style.textMuted
                                    )
                                }
                                IconButton(onClick = { onDelete(p.domain) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = StatusError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    val style = LocalGlassStyle.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = style.palette.primary
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit
) {
    val style = LocalGlassStyle.current
    Column {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = style.textPrimary)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = style.palette.primary,
                activeTrackColor = style.palette.primary,
                inactiveTrackColor = style.dividerColor
            )
        )
    }
}

@Composable
private fun AdmSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = style.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = style.textMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = style.palette.primary
            )
        )
    }
}

@Composable
private fun InlineMonoField(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    val style = LocalGlassStyle.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = style.textSecondary)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = if (style.isDark) 0.06f else 0.72f))
                    .border(0.8.dp, style.dividerColor, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodySmall, color = style.textMuted)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = style.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    cursorBrush = SolidColor(style.palette.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
