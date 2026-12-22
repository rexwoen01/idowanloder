package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.DetectedVideo
import com.example.data.model.FormatUtils
import com.example.data.model.LocalAppStrings
import com.example.data.model.VideoCodec
import com.example.data.model.VideoQualityOption
import com.example.ui.components.GlassChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle

/**
 * Clean, fast Liquid Glass Quality Picker Sheet inspired by the floating download workflow:
 * Thumbnail + Duration + Selectable Quality Grid (with MB size) + Close / Rename / Download bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityDetailSheet(
    detectedVideos: List<DetectedVideo>,
    defaultCodec: VideoCodec,
    onDismiss: () -> Unit,
    onDownloadQuality: (DetectedVideo, VideoQualityOption, String?) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String, String) -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val cleanedVideos = remember(detectedVideos) {
        detectedVideos.mapNotNull { v ->
            val valid = FormatUtils.cleanDisplayQualities(v.qualities)
            if (valid.isEmpty()) null else v.copy(qualities = valid)
        }
    }
    val activeVideo = cleanedVideos.firstOrNull() ?: return
    var selectedVideoId by remember(cleanedVideos) { mutableStateOf(activeVideo.id) }
    val currentVideo = cleanedVideos.firstOrNull { it.id == selectedVideoId } ?: activeVideo
    val defaultQuality = remember(currentVideo.id, currentVideo.qualities) {
        currentVideo.qualities.firstOrNull { it.height == 720 }
            ?: currentVideo.qualities.firstOrNull()
    }
    var selectedQualityUrl by remember(currentVideo.id, currentVideo.qualities.size) {
        mutableStateOf(defaultQuality?.url)
    }
    val selectedQuality = currentVideo.qualities.firstOrNull { it.url == selectedQualityUrl }
        ?: defaultQuality

    var showRenameInput by remember { mutableStateOf(false) }
    var customTitle by remember(currentVideo.id) { mutableStateOf(currentVideo.title) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (style.isDark) style.bgTop.copy(alpha = 0.96f) else Color(0xF8F7F9FC),
        contentColor = style.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Optional video switcher chips when multiple pages/videos were detected
            if (cleanedVideos.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cleanedVideos.take(4).forEachIndexed { idx, v ->
                        GlassChip(
                            text = strings.videoIndexLabel(idx + 1),
                            selected = v.id == currentVideo.id,
                            onClick = { selectedVideoId = v.id }
                        )
                    }
                }
            }

            // Video Preview Header: Thumbnail with duration badge + Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 112.dp, height = 74.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    style.palette.primary.copy(alpha = 0.30f),
                                    style.palette.secondary.copy(alpha = 0.30f)
                                )
                            )
                        )
                        .border(1.dp, style.borderTopColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!currentVideo.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = currentVideo.posterUrl,
                            contentDescription = currentVideo.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    if (currentVideo.durationSeconds != null && currentVideo.durationSeconds > 0L) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = FormatUtils.formatDuration(currentVideo.durationSeconds),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = customTitle.ifBlank { currentVideo.title },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${strings.sourceTypeLabel(currentVideo.sourceType)} • ${currentVideo.hostDomain}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = style.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Optional inline Rename field
            AnimatedVisibility(visible = showRenameInput) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (style.isDark) Color.White.copy(alpha = 0.08f)
                            else Color.White.copy(alpha = 0.85f)
                        )
                        .border(1.dp, style.palette.primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = style.palette.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = style.textPrimary),
                        cursorBrush = SolidColor(style.palette.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rename_video_input")
                    )
                    IconButton(onClick = { showRenameInput = false }) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = strings.confirmNameDesc,
                            tint = style.palette.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Quality Selection Grid (clean deduplicated resolutions only)
            val gridRows = ((currentVideo.qualities.size + 2) / 3).coerceIn(1, 3)
            val gridHeight = (gridRows * 84 + (gridRows - 1) * 10 + 8).dp
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(gridHeight),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(currentVideo.qualities, key = { it.url }) { quality ->
                    val isSelected = quality.url == selectedQuality?.url
                    val fallbackBytes = if (quality.sizeBytes == null &&
                        currentVideo.durationSeconds != null && currentVideo.durationSeconds > 0L
                    ) {
                        FormatUtils.estimateBytesFromBitrate(
                            quality.bitrateBps.takeIf { it > 0L }
                                ?: FormatUtils.referenceBitrateForHeight(quality.height),
                            currentVideo.durationSeconds
                        )
                    } else null
                    val displayBytes = quality.sizeBytes ?: fallbackBytes

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) {
                                    style.palette.primary.copy(alpha = if (style.isDark) 0.22f else 0.14f)
                                } else {
                                    if (style.isDark) Color.White.copy(alpha = 0.06f)
                                    else Color.White.copy(alpha = 0.78f)
                                }
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) style.palette.primary else style.borderTopColor.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { selectedQualityUrl = quality.url }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("sheet_quality_${quality.height}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(style.palette.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = strings.selectedDesc,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = FormatUtils.displayQualityLabel(quality),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) style.palette.primary else style.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (displayBytes != null && displayBytes > 0L) {
                                        FormatUtils.formatBytes(displayBytes, approximate = !quality.isExactSize)
                                    } else {
                                        if (quality.format.equals("m3u8", true)) "MP4" else quality.format.uppercase()
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = style.textSecondary,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Copy & Share direct link strip for selected quality
            selectedQuality?.let { q ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassChip(
                        text = strings.copyQualityLink(FormatUtils.displayQualityLabel(q)),
                        icon = Icons.Rounded.ContentCopy,
                        onClick = { onCopyLink(q.url) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = strings.shareBtn,
                        icon = Icons.Rounded.Share,
                        onClick = { onShareLink(q.url, customTitle) }
                    )
                }
            }

            HorizontalDivider(color = style.dividerColor)

            // Bottom 3-action bar: Close • Rename • Download
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SheetActionItem(
                    icon = Icons.Rounded.Close,
                    label = strings.closeBtn,
                    tint = style.textSecondary,
                    onClick = onDismiss,
                    testTag = "sheet_close_button"
                )
                SheetActionItem(
                    icon = Icons.Rounded.Edit,
                    label = strings.renameBtn,
                    tint = style.textPrimary,
                    onClick = { showRenameInput = !showRenameInput },
                    testTag = "sheet_rename_button"
                )
                SheetActionItem(
                    icon = Icons.Rounded.Download,
                    label = strings.downloadBtn,
                    tint = style.palette.primary,
                    highlighted = true,
                    onClick = {
                        selectedQuality?.let { q ->
                            onDownloadQuality(currentVideo, q, customTitle)
                            onDismiss()
                        }
                    },
                    testTag = "sheet_download_button"
                )
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .defaultMinSize(minWidth = 84.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) tint.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = tint
        )
    }
}
