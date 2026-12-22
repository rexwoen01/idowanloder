package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.material.icons.rounded.Schedule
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
    turboEnabled: Boolean = true,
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
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header + Storage Used badge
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

        // Filter chips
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
                    DownloadItemCard(
                        item = item,
                        onOpenFile = { onOpenFile(item) },
                        onPause = { onPause(item) },
                        onResume = { onResume(item) },
                        onCancel = { onCancel(item) },
                        onRetry = { onRetry(item) },
                        onDelete = { onDelete(item) },
                        onCopyUrl = { onCopyUrl(item.sourceUrl) }
                    )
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
    onCopyUrl: () -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.PENDING)
    val progress = if (item.totalBytes > 0L) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val remainingBytes = (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L)
    val etaSeconds = if (status == DownloadStatus.DOWNLOADING && item.speedBytesPerSec > 0L && item.totalBytes > 0L) {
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
                        .size(width = 72.dp, height = 54.dp)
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
                    verticalArrangement = Arrangement.spacedBy(3.dp)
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

            // Size & Percentage row (full width so nothing gets squeezed or clipped)
            val showProgress = status == DownloadStatus.DOWNLOADING ||
                status == DownloadStatus.PENDING ||
                status == DownloadStatus.PAUSED
            val progressPercent = (progress * 100f).toInt().coerceIn(0, 100)
            val sizeText = if (item.totalBytes > 0L) {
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
                    if (showProgress && item.totalBytes > 0L) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "$progressPercent%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (status == DownloadStatus.PAUSED) StatusWarning else style.palette.primary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (showProgress) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (status == DownloadStatus.PAUSED) StatusWarning else style.palette.primary,
                        trackColor = style.dividerColor
                    )
                }

                // Dedicated live Speed & ETA pills (wraps cleanly via FlowRow on narrow screens)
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

                // Folder path on its own full-width line so it never squeezes size/speed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
                }
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action row with prominent Pause/Resume chips + icon actions (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PENDING) {
                        GlassChip(
                            text = strings.pauseBtn,
                            icon = Icons.Rounded.Pause,
                            selected = true,
                            accentColor = StatusWarning,
                            onClick = onPause,
                            modifier = Modifier.testTag("pause_download_${item.id}")
                        )
                    }
                    if (status == DownloadStatus.PAUSED) {
                        GlassChip(
                            text = strings.resumeBtn,
                            icon = Icons.Rounded.PlayArrow,
                            selected = true,
                            accentColor = StatusSuccess,
                            onClick = onResume,
                            modifier = Modifier.testTag("resume_download_${item.id}")
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCopyUrl) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = strings.copyLinkBtn,
                            tint = style.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (status == DownloadStatus.COMPLETED) {
                        IconButton(onClick = onOpenFile) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = strings.playBtn,
                                tint = StatusSuccess,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PENDING || status == DownloadStatus.PAUSED) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = strings.cancelBtn,
                                tint = StatusError.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED) {
                        IconButton(onClick = onRetry) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = strings.retryBtn,
                                tint = style.palette.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = strings.deleteBtn,
                            tint = StatusError.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
