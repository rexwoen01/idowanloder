package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.RecentSiteEntity
import com.example.data.model.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusWarning

/**
 * Right-side Soft Glass Browser Tools / Quick Settings panel (inspired by modern browser tools menus).
 * Always slides from the physical RIGHT edge of the screen regardless of app RTL/LTR language.
 */
@Composable
fun BrowserToolsSideDrawer(
    visible: Boolean,
    isBrowserActive: Boolean,
    isCurrentBookmarked: Boolean,
    desktopMode: Boolean,
    adBlockerEnabled: Boolean,
    recentSites: List<RecentSiteEntity>,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onRefresh: () -> Unit,
    onNewTab: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenRecentSite: (String) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleAdBlocker: () -> Unit,
    onScanVideo: () -> Unit,
    onCopyPageLink: () -> Unit,
    onClearCache: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val innerDirection = strings.lang.layoutDirection
    var showingHistory by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) showingHistory = false
    }

    BackHandler(enabled = visible) {
        if (showingHistory) showingHistory = false else onDismiss()
    }

    // Force LTR wrapper strictly for physical RIGHT-edge anchoring
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (style.isDark) 0.48f else 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                )
            }

            AnimatedVisibility(
                visible = visible,
                enter = slideInHorizontally(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f),
                    initialOffsetX = { it }
                ) + fadeIn(tween(180)),
                exit = slideOutHorizontally(
                    animationSpec = tween(200),
                    targetOffsetX = { it }
                ) + fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                // Restore app language direction inside the panel content
                CompositionLocalProvider(LocalLayoutDirection provides innerDirection) {
                    val panelFill = if (style.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                style.bgTop.copy(alpha = 0.96f),
                                style.bgBottom.copy(alpha = 0.97f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xF6F8FBFF),
                                Color(0xF4F0F4FA)
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.78f)
                            .widthIn(max = 310.dp)
                            .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                            .background(panelFill)
                            .border(
                                width = 0.9.dp,
                                color = style.borderTopColor.copy(alpha = if (style.isDark) 0.22f else 0.82f),
                                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
                            )
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        // Top bar title + close button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (showingHistory) {
                                    IconButton(onClick = { showingHistory = false }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = strings.backToTabs,
                                            tint = style.textPrimary
                                        )
                                    }
                                }
                                Text(
                                    text = if (showingHistory) strings.historyTitle else strings.browserToolsTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = style.textPrimary
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("close_tools_drawer")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.closeTab,
                                    tint = style.textSecondary
                                )
                            }
                        }

                        // Quick 4-action top row (Back • Forward • Bookmark • Refresh)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuickToolIcon(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                label = strings.pageBack,
                                enabled = isBrowserActive,
                                onClick = {
                                    onDismiss()
                                    onBack()
                                },
                                testTag = "tools_back_button"
                            )
                            QuickToolIcon(
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                label = strings.pageForward,
                                enabled = isBrowserActive,
                                onClick = {
                                    onDismiss()
                                    onForward()
                                },
                                testTag = "tools_forward_button"
                            )
                            QuickToolIcon(
                                icon = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                label = strings.bookmarkAction,
                                tintOverride = if (isCurrentBookmarked) StatusWarning else null,
                                enabled = isBrowserActive,
                                onClick = {
                                    onDismiss()
                                    onToggleBookmark()
                                },
                                testTag = "tools_bookmark_button"
                            )
                            QuickToolIcon(
                                icon = Icons.Rounded.Refresh,
                                label = strings.refreshAction,
                                enabled = isBrowserActive,
                                onClick = {
                                    onDismiss()
                                    onRefresh()
                                },
                                testTag = "tools_refresh_button"
                            )
                        }

                        HorizontalDivider(color = style.dividerColor)

                        AnimatedContent(
                            targetState = showingHistory,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                            modifier = Modifier.weight(1f),
                            label = "tools_body"
                        ) { isHistory ->
                            if (isHistory) {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    if (recentSites.isEmpty()) {
                                        item {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(32.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = strings.noHistoryYet,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = style.textMuted
                                                )
                                            }
                                        }
                                    } else {
                                        items(recentSites, key = { it.url }) { site ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 52.dp)
                                                    .clickable {
                                                        onDismiss()
                                                        onOpenRecentSite(site.url)
                                                    }
                                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.History,
                                                    contentDescription = null,
                                                    tint = style.palette.primary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = site.title.ifBlank { site.host },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = style.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            text = site.host,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily
                                                            ),
                                                            color = style.textMuted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    item {
                                        ToolActionRow(
                                            icon = Icons.Rounded.AddBox,
                                            label = strings.newTab,
                                            onClick = {
                                                onDismiss()
                                                onNewTab()
                                            },
                                            testTag = "tools_new_tab"
                                        )
                                        ToolActionRow(
                                            icon = Icons.Rounded.History,
                                            label = strings.historyAction,
                                            onClick = { showingHistory = true },
                                            testTag = "tools_history"
                                        )
                                        ToolActionRow(
                                            icon = Icons.Rounded.Bookmarks,
                                            label = strings.favoriteSites,
                                            onClick = {
                                                onDismiss()
                                                onOpenBookmarks()
                                            },
                                            testTag = "tools_bookmarks"
                                        )
                                        if (isBrowserActive) {
                                            ToolActionRow(
                                                icon = Icons.Rounded.Radar,
                                                label = strings.scanVideo,
                                                tintOverride = style.palette.primary,
                                                onClick = {
                                                    onDismiss()
                                                    onScanVideo()
                                                },
                                                testTag = "tools_scan_video"
                                            )
                                            ToolActionRow(
                                                icon = Icons.Rounded.ContentCopy,
                                                label = strings.copyPageLink,
                                                onClick = {
                                                    onDismiss()
                                                    onCopyPageLink()
                                                },
                                                testTag = "tools_copy_link"
                                            )
                                        }
                                        HorizontalDivider(
                                            color = style.dividerColor,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                        ToolToggleRow(
                                            icon = Icons.Rounded.DesktopWindows,
                                            label = strings.desktopMode,
                                            checked = desktopMode,
                                            onToggle = onToggleDesktopMode,
                                            testTag = "tools_desktop_mode"
                                        )
                                        ToolToggleRow(
                                            icon = Icons.Rounded.Shield,
                                            label = strings.adBlocker,
                                            checked = adBlockerEnabled,
                                            onToggle = onToggleAdBlocker,
                                            testTag = "tools_ad_blocker"
                                        )
                                        HorizontalDivider(
                                            color = style.dividerColor,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                        ToolActionRow(
                                            icon = Icons.Rounded.CleaningServices,
                                            label = strings.clearCacheAction,
                                            onClick = {
                                                onDismiss()
                                                onClearCache()
                                            },
                                            testTag = "tools_clear_cache"
                                        )
                                        ToolActionRow(
                                            icon = Icons.Rounded.Tune,
                                            label = strings.appSettingsAction,
                                            tintOverride = style.palette.secondary,
                                            onClick = {
                                                onDismiss()
                                                onOpenSettings()
                                            },
                                            testTag = "tools_open_settings"
                                        )
                                    }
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
private fun QuickToolIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tintOverride: Color? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    val tint = when {
        !enabled -> style.textMuted.copy(alpha = 0.45f)
        tintOverride != null -> tintOverride
        else -> style.textPrimary
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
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
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToolActionRow(
    icon: ImageVector,
    label: String,
    tintOverride: Color? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    val iconColor = tintOverride ?: style.textPrimary.copy(alpha = 0.86f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = style.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToolToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clickable(onClick = onToggle)
            .padding(start = 20.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) style.palette.primary else style.textPrimary.copy(alpha = 0.86f),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = style.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = Color(0xFFFF3B5C),
                checkmarkColor = Color.White,
                uncheckedColor = style.textMuted
            )
        )
    }
}
