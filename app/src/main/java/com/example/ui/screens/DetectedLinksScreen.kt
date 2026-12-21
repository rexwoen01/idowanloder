package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.DetectedVideo
import com.example.data.model.FormatUtils
import com.example.data.model.VideoCodec
import com.example.data.model.VideoQualityOption
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusWarning

@Composable
fun DetectedLinksScreen(
    detectedVideos: List<DetectedVideo>,
    defaultCodec: VideoCodec,
    onDownloadQuality: (DetectedVideo, VideoQualityOption) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String, String) -> Unit,
    onClearAll: () -> Unit,
    onGoToBrowser: () -> Unit,
    bottomContentPadding: Dp
) {
    val style = LocalGlassStyle.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ویدیوهای شناسایی‌شده",
                    style = MaterialTheme.typography.headlineMedium,
                    color = style.textPrimary
                )
                Text(
                    text = if (detectedVideos.isEmpty()) {
                        "آماده استخراج تمام کیفیت‌ها و حجم تقریبی"
                    } else {
                        "${detectedVideos.size} ویدیو با لینک دانلود آماده"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = style.textSecondary
                )
            }
            if (detectedVideos.isNotEmpty()) {
                IconButton(
                    onClick = onClearAll,
                    modifier = Modifier.testTag("clear_detected_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "پاک‌سازی لیست ویدیوها",
                        tint = style.textSecondary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 4.dp,
                bottom = bottomContentPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (detectedVideos.isEmpty()) {
                item {
                    LiquidGlassCard(cornerRadius = 28.dp, contentPadding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_media),
                                contentDescription = "تصویر خالی بودن لیست ویدیوها",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(144.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .border(1.dp, style.borderTopColor.copy(alpha = 0.5f), RoundedCornerShape(26.dp))
                            )
                            Text(
                                text = "هنوز ویدیویی شناسایی نشده",
                                style = MaterialTheme.typography.titleLarge,
                                color = style.textPrimary
                            )
                            Text(
                                text = "در تب مرورگر وارد سایت مورد نظر شوید و ویدیو را پخش کنید، یا لینک مستقیم MP4 / M3U8 را وارد نمایید تا تمام کیفیت‌ها اینجا ظاهر شوند.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = style.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            LiquidGlassPrimaryButton(
                                text = "باز کردن مرورگر",
                                icon = Icons.Rounded.Language,
                                onClick = onGoToBrowser,
                                testTag = "empty_links_open_browser"
                            )
                        }
                    }
                }
            } else {
                val filteredVideos = detectedVideos.mapNotNull { video ->
                    val bigQualities = video.qualities.filterNot { q ->
                        q.sizeBytes != null && q.sizeBytes in 1L..1_499_999L
                    }
                    if (bigQualities.isEmpty()) null else video.copy(qualities = bigQualities)
                }
                items(filteredVideos, key = { it.id }) { video ->
                    DetectedVideoCard(
                        video = video,
                        defaultCodec = defaultCodec,
                        onDownload = { quality -> onDownloadQuality(video, quality) },
                        onCopyLink = onCopyLink,
                        onShareLink = { url -> onShareLink(url, video.title) }
                    )
                }
            }
        }
    }
}

@Composable
fun DetectedVideoCard(
    video: DetectedVideo,
    defaultCodec: VideoCodec,
    onDownload: (VideoQualityOption) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    var showEstimatedMatrix by remember { mutableStateOf(false) }

    val durationMinutesForVideo = remember(video.durationSeconds) {
        ((video.durationSeconds ?: 0L) / 60L).toInt().coerceAtLeast(10)
    }
    val estimatedRows = remember(durationMinutesForVideo, defaultCodec) {
        FormatUtils.estimateSizesForDuration(
            durationSeconds = video.durationSeconds?.takeIf { it > 0L } ?: (durationMinutesForVideo * 60L),
            codec = defaultCodec
        )
    }

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        elevated = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Video header with poster thumbnail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 66.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    style.palette.primary.copy(alpha = 0.25f),
                                    style.palette.secondary.copy(alpha = 0.25f)
                                )
                            )
                        )
                        .border(1.dp, style.borderTopColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!video.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.posterUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = style.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassChip(
                            text = video.sourceType.labelFa,
                            selected = true,
                            accentColor = style.palette.tertiary
                        )
                        if (video.durationSeconds != null && video.durationSeconds > 0L) {
                            GlassChip(
                                text = FormatUtils.formatDuration(video.durationSeconds),
                                icon = Icons.Rounded.Schedule
                            )
                        }
                    }
                }
            }

            if (video.isDrmHint) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StatusWarning.copy(alpha = 0.16f))
                        .border(1.dp, StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = StatusWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "احتمال وجود رمزگذاری DRM در این استریم وجود دارد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textPrimary
                    )
                }
            }

            // Domain + quick toggle for full quality size estimate comparison
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = video.hostDomain,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = style.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassChip(
                    text = if (showEstimatedMatrix) "بستن برآورد حجم" else "تخمین تمام کیفیت‌ها",
                    icon = Icons.Rounded.Calculate,
                    selected = showEstimatedMatrix,
                    onClick = { showEstimatedMatrix = !showEstimatedMatrix }
                )
            }

            HorizontalDivider(color = style.dividerColor)

            // Real extracted downloadable quality rows
            Text(
                text = "لینک‌های دانلود موجود (${video.qualities.size} کیفیت)",
                style = MaterialTheme.typography.labelLarge,
                color = style.textSecondary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                video.qualities.forEach { quality ->
                    QualityDownloadRow(
                        quality = quality,
                        durationSeconds = video.durationSeconds,
                        onDownload = { onDownload(quality) },
                        onCopy = { onCopyLink(quality.url) },
                        onShare = { onShareLink(quality.url) }
                    )
                }
            }

            // Expandable variable-quality approximate size comparison for this video
            AnimatedVisibility(visible = showEstimatedMatrix) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (style.isDark) Color.Black.copy(alpha = 0.20f)
                            else Color.White.copy(alpha = 0.55f)
                        )
                        .border(1.dp, style.dividerColor, RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "برآورد حجم با کیفیت متغیر (${defaultCodec.labelFa}) • مدت: ${
                            if (video.durationSeconds != null && video.durationSeconds > 0)
                                FormatUtils.formatDuration(video.durationSeconds)
                            else "$durationMinutesForVideo دقیقه فرضی"
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = style.palette.primary
                    )
                    estimatedRows.forEach { est ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "${est.label} (${String.format(java.util.Locale.US, "%.1f Mbps", est.bitrateMbps)})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = style.textSecondary
                                )
                                Text(
                                    text = FormatUtils.formatBytes(est.estimatedBytes, approximate = true),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = style.textPrimary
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
fun QualityDownloadRow(
    quality: VideoQualityOption,
    durationSeconds: Long?,
    onDownload: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val style = LocalGlassStyle.current
    val fallbackEstBytes = if (quality.sizeBytes == null && durationSeconds != null && durationSeconds > 0) {
        FormatUtils.estimateBytesFromBitrate(
            quality.bitrateBps.takeIf { it > 0L } ?: FormatUtils.referenceBitrateForHeight(quality.height),
            durationSeconds
        )
    } else null

    val shownSizeBytes = quality.sizeBytes ?: fallbackEstBytes
    val isApprox = !quality.isExactSize

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (style.isDark) Color.White.copy(alpha = 0.06f)
                else Color.White.copy(alpha = 0.65f)
            )
            .border(1.dp, style.borderTopColor.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.HighQuality,
            contentDescription = null,
            tint = style.palette.primary,
            modifier = Modifier.size(22.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = quality.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = style.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = quality.format.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = style.palette.tertiary
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val metaParts = buildList {
                    if (shownSizeBytes != null && shownSizeBytes > 0L) {
                        add(FormatUtils.formatBytes(shownSizeBytes, approximate = isApprox))
                    } else {
                        add("حجم نامشخص")
                    }
                    if (quality.bitrateBps > 0L) {
                        add(FormatUtils.formatBitrate(quality.bitrateBps))
                    }
                    if (quality.codec.isNotBlank()) {
                        add(quality.codec)
                    }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = style.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Copy link (48dp touch target)
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "کپی لینک ${quality.label}",
                tint = style.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        // Share link (48dp touch target)
        IconButton(onClick = onShare) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "اشتراک‌گذاری لینک ${quality.label}",
                tint = style.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        // Download pill button
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(listOf(style.palette.primary, style.palette.secondary))
                )
        ) {
            IconButton(
                onClick = onDownload,
                modifier = Modifier.testTag("download_quality_${quality.height}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "دانلود کیفیت ${quality.label}",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
