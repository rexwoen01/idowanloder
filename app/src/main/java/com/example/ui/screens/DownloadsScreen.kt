package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.model.AppLanguage
import com.example.data.model.DownloadFilter
import com.example.data.model.DownloadStatus
import com.example.data.model.FormatUtils
import com.example.data.model.LocalAppStrings
import com.example.data.model.formatSpeedBytesPerSec
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    filter: DownloadFilter,
    totalUsedBytes: Long,
    onFilterChange: (DownloadFilter) -> Unit,
    onOpenFile: (DownloadEntity) -> Unit,
    onPause: (DownloadEntity) -> Unit,
    onResume: (DownloadEntity) -> Unit,
    onCancel: (DownloadEntity) -> Unit,
    onRetry: (DownloadEntity) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onCopyUrl: (String) -> Unit,
    appLanguage: AppLanguage = AppLanguage.FA,
    videoAssistantEnabled: Boolean = false,
    onLaunchVideoAssistant: (DownloadEntity?, VideoAssistantMode) -> Unit = { _, _ -> },
    embeddedInUnifiedHub: Boolean = false,
    bottomContentPadding: Dp
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current

    val filteredList = remember(downloads, filter) {
        when (filter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter {
                it.status == DownloadStatus.DOWNLOADING.name ||
                    it.status == DownloadStatus.PENDING.name ||
                    it.status == DownloadStatus.PAUSED.name
            }
            DownloadFilter.COMPLETED -> downloads.filter {
                it.status == DownloadStatus.COMPLETED.name
            }
            DownloadFilter.FAILED -> downloads.filter {
                it.status == DownloadStatus.FAILED.name || it.status == DownloadStatus.CANCELLED.name
            }
        }
    }

    Column(
        modifier = if (embeddedInUnifiedHub) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        }
    ) {
        if (!embeddedInUnifiedHub) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.downloadsTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = style.textPrimary
                    )
                    Text(
                        text = strings.downloadsSubtitle(downloads.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textSecondary
                    )
                }
                if (totalUsedBytes > 0L) {
                    GlassChip(
                        text = FormatUtils.formatBytes(totalUsedBytes),
                        icon = Icons.Rounded.Storage,
                        selected = true,
                        accentColor = style.palette.tertiary
                    )
                }
            }
        } else if (totalUsedBytes > 0L) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.downloadsSubtitle(downloads.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = style.textSecondary
                )
                GlassChip(
                    text = FormatUtils.formatBytes(totalUsedBytes),
                    icon = Icons.Rounded.Storage,
                    selected = true,
                    accentColor = style.palette.tertiary
                )
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DownloadFilter.entries) { f ->
                GlassChip(
                    text = strings.filterLabel(f),
                    selected = filter == f,
                    onClick = { onFilterChange(f) },
                    modifier = Modifier.testTag("download_filter_${f.name.lowercase()}")
                )
            }
        }

        val vaStrings = remember(appLanguage) { videoAssistantStringsFor(appLanguage) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 10.dp,
                bottom = bottomContentPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filteredList.isEmpty()) {
                item {
                    LiquidGlassCard(cornerRadius = 28.dp, contentPadding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_media),
                                contentDescription = strings.emptyDownloadsTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(136.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(1.dp, style.borderTopColor.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                            )
                            Text(
                                text = strings.emptyDownloadsTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = style.textPrimary
                            )
                            Text(
                                text = strings.emptyDownloadsBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = style.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredList, key = { it.id }) { item ->
                    Box(modifier = Modifier.animateItem()) {
                        DownloadItemCard(
                            item = item,
                            onOpenFile = { onOpenFile(item) },
                            onPause = { onPause(item) },
                            onResume = { onResume(item) },
                            onCancel = { onCancel(item) },
                            onRetry = { onRetry(item) },
                            onDelete = { onDelete(item) },
                            onCopyUrl = { onCopyUrl(item.sourceUrl) },
                            videoAssistantEnabled = videoAssistantEnabled,
                            popupContentDescription = vaStrings.popupPlayer,
                            onOpenPopupPlayer = { onLaunchVideoAssistant(item, VideoAssistantMode.POPUP) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadItemCard(
    item: DownloadEntity,
    onOpenFile: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onCopyUrl: () -> Unit,
    videoAssistantEnabled: Boolean = false,
    popupContentDescription: String = "",
    onOpenPopupPlayer: () -> Unit = {}
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.PENDING)
    val hasKnownTotal = item.totalBytes > 0L
    val progress = if (hasKnownTotal) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "download_progress"
    )
    val remainingBytes = (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L)
    val etaSeconds = if (status == DownloadStatus.DOWNLOADING && item.speedBytesPerSec > 0L && hasKnownTotal) {
        (remainingBytes / item.speedBytesPerSec).coerceAtLeast(1L)
    } else null

    val statusColor = when (status) {
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.DOWNLOADING -> style.palette.primary
        DownloadStatus.PAUSED -> StatusWarning
        DownloadStatus.PENDING -> StatusWarning
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> StatusError
    }

    LiquidGlassCard(cornerRadius = 24.dp, elevated = status == DownloadStatus.DOWNLOADING) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 74.dp, height = 54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    style.palette.primary.copy(alpha = 0.25f),
                                    style.palette.secondary.copy(alpha = 0.25f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassChip(
                            text = strings.statusLabel(status),
                            selected = true,
                            accentColor = statusColor,
                            icon = when (status) {
                                DownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
                                DownloadStatus.PAUSED -> Icons.Rounded.Pause
                                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> Icons.Rounded.ErrorOutline
                                else -> null
                            }
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = item.qualityLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = style.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Size & Live Percentage row (always visible during active/paused/pending downloads)
            val showProgress = status == DownloadStatus.DOWNLOADING ||
                status == DownloadStatus.PENDING ||
                status == DownloadStatus.PAUSED ||
                (status == DownloadStatus.FAILED && item.downloadedBytes > 0L)
            val progressPercent = if (hasKnownTotal) {
                val rawPct = (progress * 100f).toInt()
                if (status != DownloadStatus.COMPLETED && rawPct >= 100) 99 else rawPct.coerceIn(0, 99)
            } else 0
            val sizeText = if (hasKnownTotal) {
                "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
            } else {
                FormatUtils.formatBytes(item.downloadedBytes)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = style.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (showProgress) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(statusColor.copy(alpha = if (style.isDark) 0.18f else 0.12f))
                                .border(0.7.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = if (hasKnownTotal) "$progressPercent%" else strings.downloadingProgressUnknown,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = statusColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (showProgress) {
                    if (hasKnownTotal) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = statusColor,
                            trackColor = style.dividerColor
                        )
                    } else if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PENDING) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = statusColor,
                            trackColor = style.dividerColor
                        )
                    }
                }

                if (status == DownloadStatus.DOWNLOADING) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (item.speedBytesPerSec > 0L) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(style.palette.primary.copy(alpha = if (style.isDark) 0.18f else 0.12f))
                                    .border(1.dp, style.palette.primary.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = style.palette.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = formatSpeedBytesPerSec(item.speedBytesPerSec),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = style.palette.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (style.isDark) Color.White.copy(alpha = 0.08f)
                                    else Color.Black.copy(alpha = 0.05f)
                                )
                                .border(1.dp, style.borderTopColor.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = strings.etaLabel,
                                tint = style.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (etaSeconds != null) {
                                    "${strings.etaLabel}: ${strings.formatEta(etaSeconds)}"
                                } else {
                                    strings.calculatingEta
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = style.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val fileCategory = remember(item.fileName) {
                        com.example.data.model.AdmCategory.detect(item.fileName)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = style.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = item.savePathLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = style.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(style.palette.primary.copy(alpha = if (style.isDark) 0.16f else 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = fileCategory.displayName(strings.lang),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = style.palette.primary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!item.errorMessage.isNullOrBlank()) {
                val isRetryingOrWaiting = item.errorMessage.contains("تلاش مجدد") ||
                    item.errorMessage.contains("انتظار") ||
                    item.errorMessage.contains("تازه‌سازی")
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isRetryingOrWaiting) StatusWarning else StatusError,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Sleek graphical action controls with spring-press animation & 48dp touch targets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = status,
                    transitionSpec = {
                        (fadeIn() + scaleIn(initialScale = 0.90f)) togetherWith
                            (fadeOut() + scaleOut(targetScale = 0.90f))
                    },
                    label = "primary_download_action"
                ) { targetStatus ->
                    when (targetStatus) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.PENDING -> {
                            GraphicActionPill(
                                text = strings.pauseBtn,
                                icon = Icons.Rounded.Pause,
                                accentColor = StatusWarning,
                                onClick = onPause,
                                testTag = "pause_download_${item.id}"
                            )
                        }
                        DownloadStatus.PAUSED -> {
                            GraphicActionPill(
                                text = strings.resumeBtn,
                                icon = Icons.Rounded.PlayArrow,
                                accentColor = StatusSuccess,
                                onClick = onResume,
                                testTag = "resume_download_${item.id}"
                            )
                        }
                        DownloadStatus.COMPLETED -> {
                            GraphicActionPill(
                                text = strings.playBtn,
                                icon = Icons.Rounded.PlayArrow,
                                accentColor = StatusSuccess,
                                onClick = onOpenFile,
                                testTag = "play_download_${item.id}"
                            )
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                            GraphicActionPill(
                                text = strings.retryBtn,
                                icon = Icons.Rounded.Refresh,
                                accentColor = style.palette.primary,
                                onClick = onRetry,
                                testTag = "retry_download_${item.id}"
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (videoAssistantEnabled &&
                        status == DownloadStatus.COMPLETED &&
                        !item.localUri.isNullOrBlank()
                    ) {
                        GraphicIconActionButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = popupContentDescription,
                            tint = Color(0xFF2D88FF),
                            onClick = onOpenPopupPlayer,
                            testTag = "popup_download_${item.id}"
                        )
                    }
                    GraphicIconActionButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = strings.copyLinkBtn,
                        tint = style.textSecondary,
                        onClick = onCopyUrl,
                        testTag = "copy_download_${item.id}"
                    )
                    if (status == DownloadStatus.DOWNLOADING ||
                        status == DownloadStatus.PENDING ||
                        status == DownloadStatus.PAUSED
                    ) {
                        GraphicIconActionButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = strings.cancelBtn,
                            tint = StatusWarning,
                            onClick = onCancel,
                            testTag = "cancel_download_${item.id}"
                        )
                    }
                    GraphicIconActionButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = strings.deleteBtn,
                        tint = StatusError,
                        onClick = onDelete,
                        testTag = "delete_download_${item.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphicActionPill(
    text: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
        label = "pill_press_scale"
    )
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        accentColor.copy(alpha = if (style.isDark) 0.30f else 0.18f),
                        accentColor.copy(alpha = if (style.isDark) 0.18f else 0.11f)
                    )
                ),
                shape
            )
            .border(1.dp, accentColor.copy(alpha = 0.55f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = accentColor),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(accentColor.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (style.isDark) Color.White else accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (style.isDark) Color.White else accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GraphicIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
        label = "icon_btn_scale"
    )
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = tint, bounded = true, radius = 24.dp),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(shape)
                .background(tint.copy(alpha = if (style.isDark) 0.14f else 0.10f))
                .border(0.8.dp, tint.copy(alpha = 0.28f), shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
