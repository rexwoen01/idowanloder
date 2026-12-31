package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.RecentSiteEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import kotlin.math.abs

enum class PopularBrandLogo {
    FACEBOOK, INSTAGRAM, VIMEO, DAILYMOTION, TIKTOK, YOUTUBE, X
}

data class PopularSiteSpec(
    val name: String,
    val url: String,
    val logo: PopularBrandLogo
)

val defaultPopularSites = listOf(
    PopularSiteSpec("Facebook", "https://m.facebook.com", PopularBrandLogo.FACEBOOK),
    PopularSiteSpec("Instagram", "https://www.instagram.com", PopularBrandLogo.INSTAGRAM),
    PopularSiteSpec("Vimeo", "https://vimeo.com", PopularBrandLogo.VIMEO),
    PopularSiteSpec("Dailymotion", "https://www.dailymotion.com", PopularBrandLogo.DAILYMOTION),
    PopularSiteSpec("TikTok", "https://www.tiktok.com", PopularBrandLogo.TIKTOK),
    PopularSiteSpec("YouTube", "https://m.youtube.com", PopularBrandLogo.YOUTUBE),
    PopularSiteSpec("X", "https://x.com", PopularBrandLogo.X)
)

@Composable
fun PopularSiteShortcut(
    site: PopularSiteSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    Column(
        modifier = modifier
            .width(70.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("popular_site_${site.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when (site.logo) {
                PopularBrandLogo.FACEBOOK -> FacebookLogo()
                PopularBrandLogo.INSTAGRAM -> InstagramLogo()
                PopularBrandLogo.VIMEO -> VimeoLogo()
                PopularBrandLogo.DAILYMOTION -> DailymotionLogo()
                PopularBrandLogo.TIKTOK -> TikTokLogo()
                PopularBrandLogo.YOUTUBE -> YouTubeLogo()
                PopularBrandLogo.X -> XLogo()
            }
        }
        Text(
            text = site.name,
            style = MaterialTheme.typography.labelSmall,
            color = style.textSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FacebookLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1877F2)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.59f, h * 0.98f)
                lineTo(w * 0.59f, h * 0.61f)
                lineTo(w * 0.72f, h * 0.61f)
                lineTo(w * 0.74f, h * 0.46f)
                lineTo(w * 0.59f, h * 0.46f)
                lineTo(w * 0.59f, h * 0.37f)
                quadraticTo(w * 0.59f, h * 0.31f, w * 0.66f, h * 0.31f)
                lineTo(w * 0.75f, h * 0.31f)
                lineTo(w * 0.75f, h * 0.17f)
                lineTo(w * 0.63f, h * 0.17f)
                quadraticTo(w * 0.44f, h * 0.17f, w * 0.44f, h * 0.35f)
                lineTo(w * 0.44f, h * 0.46f)
                lineTo(w * 0.31f, h * 0.46f)
                lineTo(w * 0.31f, h * 0.61f)
                lineTo(w * 0.44f, h * 0.61f)
                lineTo(w * 0.44f, h * 0.98f)
                close()
            }
            drawPath(path = path, color = Color.White)
        }
    }
}

@Composable
private fun InstagramLogo() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFD5949),
                    Color(0xFFD6249F),
                    Color(0xFF285AEB)
                ),
                start = Offset(0f, h),
                end = Offset(w, 0f)
            )
        )
        // Outer rounded camera frame
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.24f, h * 0.24f),
            size = Size(w * 0.52f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = w * 0.068f)
        )
        // Lens circle
        drawCircle(
            color = Color.White,
            radius = w * 0.125f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.068f)
        )
        // Flash dot
        drawCircle(
            color = Color.White,
            radius = w * 0.036f,
            center = Offset(w * 0.64f, h * 0.36f)
        )
    }
}

@Composable
private fun VimeoLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1AB7EA)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.23f, h * 0.38f)
                quadraticTo(w * 0.31f, h * 0.27f, w * 0.41f, h * 0.32f)
                quadraticTo(w * 0.46f, h * 0.35f, w * 0.48f, h * 0.51f)
                quadraticTo(w * 0.50f, h * 0.62f, w * 0.54f, h * 0.61f)
                quadraticTo(w * 0.61f, h * 0.58f, w * 0.66f, h * 0.42f)
                quadraticTo(w * 0.68f, h * 0.34f, w * 0.62f, h * 0.32f)
                quadraticTo(w * 0.58f, h * 0.31f, w * 0.56f, h * 0.34f)
                quadraticTo(w * 0.61f, h * 0.22f, w * 0.72f, h * 0.24f)
                quadraticTo(w * 0.82f, h * 0.26f, w * 0.78f, h * 0.42f)
                quadraticTo(w * 0.72f, h * 0.64f, w * 0.52f, h * 0.76f)
                quadraticTo(w * 0.43f, h * 0.80f, w * 0.38f, h * 0.67f)
                lineTo(w * 0.32f, h * 0.48f)
                quadraticTo(w * 0.30f, h * 0.42f, w * 0.25f, h * 0.45f)
                close()
            }
            drawPath(path = path, color = Color.White)
        }
    }
}

@Composable
private fun DailymotionLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0066DC)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "d",
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}

@Composable
private fun TikTokLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0E12)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun drawNote(color: Color, dx: Float, dy: Float) {
                val strokeW = w * 0.095f
                drawArc(
                    color = color,
                    startAngle = -60f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f + dx, h * 0.49f + dy),
                    size = Size(w * 0.28f, h * 0.28f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.56f + dx, h * 0.63f + dy),
                    end = Offset(w * 0.56f + dx, h * 0.25f + dy),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawArc(
                    color = color,
                    startAngle = 90f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * 0.56f + dx, h * 0.16f + dy),
                    size = Size(w * 0.26f, h * 0.26f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
            drawNote(Color(0xFF25F4EE), dx = -w * 0.032f, dy = -h * 0.022f)
            drawNote(Color(0xFFFE2C55), dx = w * 0.032f, dy = h * 0.022f)
            drawNote(Color.White, dx = 0f, dy = 0f)
        }
    }
}

@Composable
private fun YouTubeLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFF0000)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.19f, h * 0.28f),
                size = Size(w * 0.62f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
            val tri = Path().apply {
                moveTo(w * 0.44f, h * 0.39f)
                lineTo(w * 0.63f, h * 0.50f)
                lineTo(w * 0.44f, h * 0.61f)
                close()
            }
            drawPath(path = tri, color = Color(0xFFFF0000))
        }
    }
}

@Composable
private fun XLogo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14171A)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawLine(
                color = Color.White,
                start = Offset(w * 0.30f, h * 0.30f),
                end = Offset(w * 0.70f, h * 0.70f),
                strokeWidth = stroke.width,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset(w * 0.70f, h * 0.30f),
                end = Offset(w * 0.30f, h * 0.70f),
                strokeWidth = stroke.width,
                cap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentSiteShortcut(
    site: RecentSiteEntity,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val haptics = LocalHapticFeedback.current
    val faviconUrl = "https://www.google.com/s2/favicons?domain=${site.host}&sz=128"
    val cleanLabel = site.title.ifBlank {
        site.host.substringBefore('.').replaceFirstChar { it.uppercase() }
    }

    Column(
        modifier = modifier
            .width(68.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (onLongClick != null) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else null
            )
            .testTag("recent_site_${site.host}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (style.isDark) Color.White.copy(alpha = 0.10f)
                    else Color(0xFFECEFF6)
                )
                .border(
                    width = 0.8.dp,
                    color = style.borderTopColor.copy(alpha = if (style.isDark) 0.24f else 0.78f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            SubcomposeAsyncImage(
                model = faviconUrl,
                contentDescription = cleanLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(30.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(7.dp)),
                loading = {
                    SiteLetterAvatar(label = cleanLabel, seed = site.host)
                },
                error = {
                    SiteLetterAvatar(label = cleanLabel, seed = site.host)
                }
            )
        }
        Text(
            text = cleanLabel,
            style = MaterialTheme.typography.labelSmall,
            color = style.textSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SiteLetterAvatar(label: String, seed: String) {
    val palette = listOf(
        Color(0xFF9C1C1C),
        Color(0xFF2E5D8E),
        Color(0xFF5D468E),
        Color(0xFF1F7A6E),
        Color(0xFFB55D2B),
        Color(0xFF8C3B5E)
    )
    val bg = palette[abs(seed.hashCode()) % palette.size]
    val initials = seed.removePrefix("www.").take(2).uppercase().ifBlank { label.take(1).uppercase() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}
