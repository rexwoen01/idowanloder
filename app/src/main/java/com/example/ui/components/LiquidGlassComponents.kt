package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppTab
import com.example.data.model.FormatUtils
import com.example.data.model.LocalAppStrings
import com.example.data.model.VideoCodec
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen ambient Soft Glass canvas with velvety diffused pastel orbs.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalGlassStyle.current
    val bgBrush = remember(style.bgTop, style.bgBottom) {
        Brush.verticalGradient(colors = listOf(style.bgTop, style.bgBottom))
    }

    Box(modifier = modifier.fillMaxSize().background(bgBrush)) {
        if (animated && !style.isPureBlack) {
            AmbientGlassOrbsCanvas()
        }
        content()
    }
}

@Composable
private fun AmbientGlassOrbsCanvas() {
    val style = LocalGlassStyle.current
    val transition = rememberInfiniteTransition(label = "soft_glass_orbs")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val pulseState = transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val phase = phaseState.value
        val pulse = pulseState.value
        val w = size.width
        val h = size.height
        val baseAlpha = (if (style.isDark) 0.19f else 0.25f) * (0.55f + style.glowIntensity * 0.55f)

        // Soft diffused orb 1 — primary misty pastel glow
        val c1 = Offset(
            x = w * (0.18f + 0.12f * cos(phase)),
            y = h * (0.14f + 0.06f * sin(phase))
        )
        val r1 = (minOf(w, h) * 0.72f) * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    style.palette.primary.copy(alpha = baseAlpha.coerceIn(0f, 0.36f)),
                    style.palette.primary.copy(alpha = (baseAlpha * 0.35f).coerceIn(0f, 0.14f)),
                    Color.Transparent
                ),
                center = c1,
                radius = r1
            ),
            radius = r1,
            center = c1
        )

        // Soft diffused orb 2 — secondary velvety aurora
        val c2 = Offset(
            x = w * (0.86f + 0.10f * sin(phase * 0.8f)),
            y = h * (0.46f + 0.10f * cos(phase * 0.7f))
        )
        val r2 = minOf(w, h) * 0.78f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    style.palette.secondary.copy(alpha = (baseAlpha * 0.82f).coerceIn(0f, 0.30f)),
                    style.palette.secondary.copy(alpha = (baseAlpha * 0.28f).coerceIn(0f, 0.10f)),
                    Color.Transparent
                ),
                center = c2,
                radius = r2
            ),
            radius = r2,
            center = c2
        )

        // Soft diffused orb 3 — tertiary bottom veil
        val c3 = Offset(
            x = w * (0.34f + 0.14f * cos(phase + 2.0f)),
            y = h * (0.88f + 0.05f * sin(phase + 1.3f))
        )
        val r3 = minOf(w, h) * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    style.palette.tertiary.copy(alpha = (baseAlpha * 0.68f).coerceIn(0f, 0.26f)),
                    Color.Transparent
                ),
                center = c3,
                radius = r3
            ),
            radius = r3,
            center = c3
        )
    }
}

/**
 * Pillowy Soft Glass container with milky translucent fill, gentle inner sheen, and hairline rim.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    elevated: Boolean = false,
    tintOverride: Color? = null,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalGlassStyle.current
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val fill = tintOverride ?: if (elevated) style.cardElevatedFill else style.cardFillColor
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            style.borderTopColor.copy(alpha = if (style.isDark) 0.22f else 0.85f),
            Color.White.copy(alpha = if (style.isDark) 0.05f else 0.42f),
            style.borderBottomColor.copy(alpha = if (style.isDark) 0.16f else 0.20f)
        )
    )
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (style.isDark) 0.065f * style.glowIntensity else 0.36f),
            Color.White.copy(alpha = if (style.isDark) 0.01f else 0.08f),
            Color.Transparent
        )
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = style.palette.primary.copy(alpha = 0.35f)),
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(fill, shape)
            .drawBehind {
                drawRect(brush = sheenBrush)
            }
            .border(width = 0.8.dp, brush = borderBrush, shape = shape)
            .then(clickModifier)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Luminous gradient primary action button matching the active Liquid Glass theme.
 */
@Composable
fun LiquidGlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val style = LocalGlassStyle.current
    val shape = RoundedCornerShape(50)
    val luminance = (0.299f * style.palette.primary.red + 0.587f * style.palette.primary.green + 0.114f * style.palette.primary.blue)
    val onBtnColor = if (enabled) {
        if (luminance > 0.68f) Color(0xFF0A0F1A) else Color.White
    } else {
        style.textMuted
    }
    val gradient = if (enabled) {
        Brush.horizontalGradient(
            colors = listOf(
                style.palette.primary.copy(alpha = 0.94f),
                style.palette.secondary.copy(alpha = 0.92f)
            )
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                style.textMuted.copy(alpha = 0.22f),
                style.textMuted.copy(alpha = 0.22f)
            )
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(gradient, shape)
            .border(
                width = 0.8.dp,
                color = Color.White.copy(alpha = if (enabled) 0.30f else 0.10f),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = onBtnColor),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = onBtnColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = onBtnColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Small non-interactive or clickable translucent status badge/chip.
 */
@Composable
fun GlassChip(
    text: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    selected: Boolean = false,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val style = LocalGlassStyle.current
    val accent = accentColor ?: style.palette.primary
    val bg by animateColorAsState(
        targetValue = if (selected) {
            accent.copy(alpha = if (style.isDark) 0.20f else 0.14f)
        } else {
            style.cardFillColor
        },
        label = "chip_bg"
    )
    val borderCol by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.45f) else style.borderTopColor.copy(alpha = 0.28f),
        label = "chip_border"
    )
    val textCol = if (selected) {
        if (style.isDark) Color.White else accent
    } else style.textSecondary

    val baseMod = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accent),
                onClick = onClick
            )
    } else {
        modifier.clip(RoundedCornerShape(50))
    }

    Row(
        modifier = baseMod
            .background(bg, RoundedCornerShape(50))
            .border(0.8.dp, borderCol, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textCol,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textCol,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class NavItemSpec(
    val tab: AppTab,
    val labelFa: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItemSpec(AppTab.BROWSER, "مرورگر", Icons.Rounded.Language, Icons.Outlined.Language, "nav_browser"),
    NavItemSpec(AppTab.DOWNLOADS, "دانلودها", Icons.Rounded.Download, Icons.Outlined.Download, "nav_downloads"),
    NavItemSpec(AppTab.SETTINGS, "تنظیمات", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
)

/**
 * Compact Soft Glass / Liquid Glass floating bottom navigation bar respecting system
 * navigation insets on every screen — including over active webpages in the browser.
 * Includes a sliding glass capsule indicator and subtle icon bounce on tab switches.
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    detectedCount: Int,
    activeDownloadCount: Int,
    admActiveCount: Int = 0,
    docked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val selectedIndex = remember(selectedTab) {
        navItems.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
    }

    val barShape = RoundedCornerShape(26.dp)
    val glassTint = if (style.isDark) {
        style.bgTop.copy(alpha = 0.66f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    if (docked) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    if (style.isDark) style.bgTop.copy(alpha = 0.96f)
                    else Color(0xF8F8FAFF)
                )
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.7.dp)
                    .background(style.dividerColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    LiquidGlassBottomBarContent(
                        selectedTab = selectedTab,
                        selectedIndex = selectedIndex,
                        tabWidth = maxWidth / navItems.size,
                        detectedCount = detectedCount,
                        activeDownloadCount = activeDownloadCount,
                        admActiveCount = admActiveCount,
                        onTabSelected = onTabSelected
                    )
                }
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 12.dp,
                end = 12.dp,
                bottom = 8.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 430.dp)
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (style.isDark) 0.14f else 0.60f),
                            if (style.isDark) Color.Black.copy(alpha = 0.24f) else style.palette.primary.copy(alpha = 0.14f)
                        )
                    ),
                    shape = barShape
                )
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                elevated = true,
                tintOverride = glassTint,
                contentPadding = 3.dp
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                val tabWidth = maxWidth / navItems.size
                LiquidGlassBottomBarContent(
                    selectedTab = selectedTab,
                    selectedIndex = selectedIndex,
                    tabWidth = tabWidth,
                    detectedCount = detectedCount,
                    activeDownloadCount = activeDownloadCount,
                    admActiveCount = admActiveCount,
                    onTabSelected = onTabSelected
                )
            }
        }
    }
    }
}

@Composable
private fun LiquidGlassBottomBarContent(
    selectedTab: AppTab,
    selectedIndex: Int,
    tabWidth: Dp,
    detectedCount: Int,
    activeDownloadCount: Int,
    admActiveCount: Int,
    onTabSelected: (AppTab) -> Unit
) {
                val style = LocalGlassStyle.current
                val strings = LocalAppStrings.current
                val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
                val indicatorOffsetState = animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nav_slide_x"
                )
                val indicatorGlowColor by animateColorAsState(
                    targetValue = when (selectedTab) {
                        AppTab.BROWSER -> style.palette.primary
                        AppTab.DOWNLOADS -> style.palette.secondary
                        AppTab.SETTINGS -> style.palette.tertiary
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "nav_indicator_color"
                )

                // Sliding translucent Liquid Glass active capsule (GPU translationX — zero re-layout!)
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = indicatorOffsetState.value.toPx() * dirSign
                        }
                        .width(tabWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    indicatorGlowColor.copy(alpha = if (style.isDark) 0.26f else 0.18f),
                                    style.palette.secondary.copy(alpha = if (style.isDark) 0.18f else 0.12f)
                                )
                            ),
                            shape = RoundedCornerShape(23.dp)
                        )
                        .border(
                            width = 0.8.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (style.isDark) 0.28f else 0.82f),
                                    indicatorGlowColor.copy(alpha = if (style.isDark) 0.34f else 0.22f)
                                )
                            ),
                            shape = RoundedCornerShape(23.dp)
                        )
                ) {
                    // Subtle luminous top sheen inside the active pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.72f)
                            .height(14.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (style.isDark) 0.16f else 0.45f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    // Small glowing indicator bar at bottom center
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 3.dp)
                            .width(18.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        indicatorGlowColor.copy(alpha = 0.72f),
                                        indicatorGlowColor,
                                        indicatorGlowColor.copy(alpha = 0.72f)
                                    )
                                )
                            )
                    )
                }

                // Interactive tab items row
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    navItems.forEach { item ->
                        val isSelected = selectedTab == item.tab
                        val badgeCount = when (item.tab) {
                            AppTab.BROWSER -> detectedCount
                            AppTab.DOWNLOADS -> activeDownloadCount + admActiveCount
                            AppTab.SETTINGS -> 0
                        }
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) indicatorGlowColor else style.textSecondary.copy(alpha = 0.88f),
                            animationSpec = tween(durationMillis = 200),
                            label = "nav_tint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.12f else 0.94f,
                            animationSpec = spring(
                                dampingRatio = 0.52f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_icon_scale"
                        )
                        val iconLiftY by animateDpAsState(
                            targetValue = if (isSelected) (-1).dp else 0.dp,
                            animationSpec = spring(
                                dampingRatio = 0.65f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_icon_lift"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = indicatorGlowColor.copy(alpha = 0.35f)),
                                    onClick = { onTabSelected(item.tab) }
                                )
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.padding(bottom = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                        translationY = iconLiftY.toPx()
                                    }
                                ) {
                                    Crossfade(
                                        targetState = isSelected,
                                        animationSpec = tween(durationMillis = 180),
                                        label = "nav_icon_fade"
                                    ) { selected ->
                                        val label = when (item.tab) {
                                            AppTab.BROWSER -> strings.navBrowser
                                            AppTab.DOWNLOADS -> strings.navDownloads
                                            AppTab.SETTINGS -> strings.navSettings
                                        }
                                        Icon(
                                            imageVector = if (selected) item.iconSelected else item.iconUnselected,
                                            contentDescription = label,
                                            tint = contentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (badgeCount > 0) {
                                        Surface(
                                            color = style.palette.secondary,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 5.dp, y = (-3).dp)
                                                .size(14.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                                    color = Color.White,
                                                    fontSize = 8.sp,
                                                    lineHeight = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                val tabLabel = when (item.tab) {
                                    AppTab.BROWSER -> strings.navBrowser
                                    AppTab.DOWNLOADS -> strings.navDownloads
                                    AppTab.SETTINGS -> strings.navSettings
                                }
                                Text(
                                    text = tabLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp
                                    ),
                                    color = contentColor,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
}

/**
 * Adaptive side NavigationRail for tablet / foldable Expanded windows.
 */
@Composable
fun LiquidGlassNavRail(
    selectedTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    detectedCount: Int,
    activeDownloadCount: Int,
    admActiveCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    LiquidGlassCard(
        modifier = modifier.width(104.dp),
        cornerRadius = 28.dp,
        elevated = true,
        contentPadding = 8.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            navItems.forEach { item ->
                val isSelected = selectedTab == item.tab
                val railLabel = when (item.tab) {
                    AppTab.BROWSER -> strings.navBrowser
                    AppTab.DOWNLOADS -> strings.navDownloads
                    AppTab.SETTINGS -> strings.navSettings
                }
                val badgeCount = when (item.tab) {
                    AppTab.BROWSER -> detectedCount
                    AppTab.DOWNLOADS -> activeDownloadCount + admActiveCount
                    AppTab.SETTINGS -> 0
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 60.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) style.palette.primary.copy(alpha = 0.22f) else Color.Transparent,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onTabSelected(item.tab) }
                        .padding(vertical = 8.dp)
                        .testTag(item.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(
                                imageVector = if (isSelected) item.iconSelected else item.iconUnselected,
                                contentDescription = railLabel,
                                tint = if (isSelected) style.palette.primary else style.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            if (badgeCount > 0) {
                                Surface(
                                    color = style.palette.secondary,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = railLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) style.palette.primary else style.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive variable-quality & duration approximate file size calculator card.
 */
@Composable
fun SizeCalculatorCard(
    durationMinutes: Int,
    onDurationChange: (Int) -> Unit,
    codec: VideoCodec,
    onCodecChange: (VideoCodec) -> Unit,
    bitrateScale: Float,
    onBitrateScaleChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val estimates = remember(durationMinutes, codec, bitrateScale) {
        FormatUtils.estimateSizesForDuration(
            durationSeconds = durationMinutes.toLong() * 60L,
            codec = codec,
            customMultiplier = bitrateScale.toDouble()
        )
    }
    val maxBytes = estimates.maxOfOrNull { it.estimatedBytes }?.coerceAtLeast(1L) ?: 1L

    LiquidGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "محاسبه‌گر حجم با کیفیت متغیر",
                    style = MaterialTheme.typography.titleMedium,
                    color = style.textPrimary
                )
                GlassChip(
                    text = "$durationMinutes دقیقه",
                    selected = true,
                    accentColor = style.palette.tertiary
                )
            }

            // Duration Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "مدت تقریبی ویدیو",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textSecondary
                    )
                    Text(
                        text = FormatUtils.formatDuration(durationMinutes * 60L),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = style.palette.primary
                    )
                }
                Slider(
                    value = durationMinutes.toFloat(),
                    onValueChange = { onDurationChange(it.toInt().coerceIn(1, 180)) },
                    valueRange = 1f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = style.palette.primary,
                        activeTrackColor = style.palette.primary,
                        inactiveTrackColor = style.dividerColor
                    ),
                    modifier = Modifier.testTag("size_duration_slider")
                )
            }

            // Bitrate Multiplier Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "ضریب بیت‌ریت متغیر (تراکم تصویر)",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textSecondary
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f×", bitrateScale),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = style.palette.secondary
                    )
                }
                Slider(
                    value = bitrateScale,
                    onValueChange = onBitrateScaleChange,
                    valueRange = 0.5f..2.2f,
                    colors = SliderDefaults.colors(
                        thumbColor = style.palette.secondary,
                        activeTrackColor = style.palette.secondary,
                        inactiveTrackColor = style.dividerColor
                    ),
                    modifier = Modifier.testTag("size_bitrate_slider")
                )
            }

            // Codec toggle
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "کدک:",
                    style = MaterialTheme.typography.bodySmall,
                    color = style.textSecondary
                )
                VideoCodec.entries.forEach { c ->
                    GlassChip(
                        text = c.labelFa,
                        selected = codec == c,
                        accentColor = style.palette.primary,
                        onClick = { onCodecChange(c) }
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // Quality size rows with proportional glass bars
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                estimates.forEach { row ->
                    val fraction = (row.estimatedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.06f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = style.textPrimary
                                    )
                                    Text(
                                        text = String.format(java.util.Locale.US, "%.1f Mbps", row.bitrateMbps),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = style.textMuted
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = FormatUtils.formatBytes(row.estimatedBytes, approximate = true),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = style.palette.primary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(style.dividerColor)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(style.palette.primary, style.palette.secondary)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
