package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserTabEntity
import com.example.data.model.FormatUtils
import com.example.data.model.LocalAppStrings
import com.example.ui.TabFeedbackEvent
import com.example.ui.TabFeedbackType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Soft Glass Side Drawer for open browser tabs and favorite sites (bookmarks),
 * matching a clean side-panel layout with pinned footer navigation and animated tab feedback.
 */
@Composable
fun TabsSideDrawer(
    visible: Boolean,
    tabs: List<BrowserTabEntity>,
    bookmarks: List<BookmarkEntity>,
    activeTabId: Long?,
    tabFeedback: TabFeedbackEvent?,
    onSelectTab: (BrowserTabEntity) -> Unit,
    onCloseTab: (BrowserTabEntity) -> Unit,
    onCloseAllTabs: () -> Unit,
    onNewTab: () -> Unit,
    onToggleBookmark: (url: String, title: String) -> Unit,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit,
    onClearAllBookmarks: () -> Unit,
    onBrowserBack: () -> Unit,
    onBrowserHome: () -> Unit,
    onBrowserForward: () -> Unit,
    initialShowBookmarks: Boolean = false,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val innerDirection = strings.lang.layoutDirection
    var showBookmarks by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val bookmarkedUrls = remember(bookmarks) { bookmarks.map { it.url }.toSet() }

    LaunchedEffect(visible, initialShowBookmarks) {
        if (!visible) {
            showBookmarks = false
        } else if (initialShowBookmarks) {
            showBookmarks = true
        }
    }

    BackHandler(enabled = visible) {
        if (showBookmarks) {
            showBookmarks = false
        } else {
            onDismiss()
        }
    }

    // Force LTR outer wrapper so the Tabs drawer ALWAYS slides from the physical LEFT edge
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Soft dimmed scrim over remaining screen
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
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

        // Sliding Soft Glass Drawer panel from physical LEFT edge
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f),
                initialOffsetX = { fullWidth -> -fullWidth }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = tween(200),
                targetOffsetX = { fullWidth -> -fullWidth }
            ) + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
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
                        Color(0xF8F9FBFF),
                        Color(0xF5F1F4FA)
                    )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.82f)
                    .width(320.dp)
                    .background(panelFill)
                    .border(
                        width = 0.8.dp,
                        color = style.borderTopColor.copy(alpha = if (style.isDark) 0.22f else 0.85f)
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header: "تب‌ها" + overflow menu (⋮)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showBookmarks) {
                            IconButton(
                                onClick = { showBookmarks = false },
                                modifier = Modifier.testTag("drawer_back_to_tabs")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.backToTabs,
                                    tint = style.textPrimary
                                )
                            }
                        }
                        Text(
                            text = if (showBookmarks) strings.favoriteSites else strings.tabsTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = style.textPrimary
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("drawer_more_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = strings.browserToolsTitle,
                                tint = style.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            if (!showBookmarks) {
                                DropdownMenuItem(
                                    text = { Text(strings.newTab) },
                                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onNewTab()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.closeAllTabs) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                    enabled = tabs.isNotEmpty(),
                                    onClick = {
                                        showMenu = false
                                        onCloseAllTabs()
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(strings.clearBookmarks) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                    enabled = bookmarks.isNotEmpty(),
                                    onClick = {
                                        showMenu = false
                                        onClearAllBookmarks()
                                    }
                                )
                            }
                        }
                    }
                }

                // Inline animated feedback graphic when a tab is added / removed / cleared
                AnimatedVisibility(
                    visible = tabFeedback != null,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.7f)),
                    exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.90f)
                ) {
                    tabFeedback?.let { event ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            TabFeedbackGraphicBanner(event = event)
                        }
                    }
                }

                HorizontalDivider(color = style.dividerColor)

                // Main list body: Open Tabs OR Favorite Sites (Bookmarks)
                AnimatedContent(
                    targetState = showBookmarks,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "drawer_body_switch"
                ) { viewingBookmarks ->
                    if (!viewingBookmarks) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            if (tabs.isEmpty()) {
                                item(key = "empty_tabs") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(style.palette.primary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tab,
                                                contentDescription = null,
                                                tint = style.palette.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Text(
                                            text = strings.noTabsOpen,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = style.textPrimary
                                        )
                                        Text(
                                            text = strings.newTabHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = style.textMuted
                                        )
                                    }
                                }
                            } else {
                                items(tabs, key = { it.id }) { tab ->
                                    val isCurrent = tab.id == activeTabId
                                    val isBookmarked = bookmarkedUrls.contains(tab.url)
                                    DrawerTabRow(
                                        tab = tab,
                                        isCurrent = isCurrent,
                                        isBookmarked = isBookmarked,
                                        onSelect = { onSelectTab(tab) },
                                        onToggleBookmark = { onToggleBookmark(tab.url, tab.title) },
                                        onClose = { onCloseTab(tab) },
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = tween(220),
                                            fadeOutSpec = tween(180),
                                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            if (bookmarks.isEmpty()) {
                                item(key = "empty_bm") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(StatusWarning.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BookmarkBorder,
                                                contentDescription = null,
                                                tint = StatusWarning,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Text(
                                            text = strings.noBookmarksYet,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = style.textPrimary
                                        )
                                        Text(
                                            text = strings.bookmarkHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = style.textMuted
                                        )
                                    }
                                }
                            } else {
                                items(bookmarks, key = { it.id }) { bm ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = tween(200),
                                                fadeOutSpec = tween(160)
                                            )
                                            .clickable { onOpenBookmark(bm) }
                                            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SiteMonogramBadge(host = bm.host, fallbackTitle = bm.title)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bm.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = style.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = bm.host,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    color = style.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeleteBookmark(bm) },
                                            modifier = Modifier.testTag("delete_bookmark_${bm.id}")
                                        ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = strings.deleteBookmark,
                                                    tint = StatusError.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(19.dp)
                                                )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pinned footer: "سایت‌های محبوب" row (matches screenshot)
                HorizontalDivider(color = style.dividerColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .background(
                            if (showBookmarks) style.palette.primary.copy(alpha = if (style.isDark) 0.16f else 0.10f)
                            else Color.Transparent
                        )
                        .clickable { showBookmarks = !showBookmarks }
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .testTag("drawer_favorite_sites_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = if (showBookmarks) Icons.Rounded.Bookmark else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = style.palette.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = strings.favoriteSites,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = style.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (bookmarks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(style.palette.primary.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = bookmarks.size.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = style.palette.primary
                            )
                        }
                    }
                }

                // Pinned 4-icon action bar: Back • Home • Forward • New Tab (+)
                HorizontalDivider(color = style.dividerColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            onDismiss()
                            onBrowserBack()
                        },
                        modifier = Modifier.testTag("drawer_nav_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.pageBack,
                            tint = style.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            onDismiss()
                            onBrowserHome()
                        },
                        modifier = Modifier.testTag("drawer_nav_home")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = strings.home,
                            tint = style.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            onDismiss()
                            onBrowserForward()
                        },
                        modifier = Modifier.testTag("drawer_nav_forward")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = strings.pageForward,
                            tint = style.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onNewTab,
                        modifier = Modifier.testTag("new_browser_tab_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = strings.newTab,
                            tint = style.textPrimary,
                            modifier = Modifier.size(26.dp)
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
private fun DrawerTabRow(
    tab: BrowserTabEntity,
    isCurrent: Boolean,
    isBookmarked: Boolean,
    onSelect: () -> Unit,
    onToggleBookmark: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val host = remember(tab.url) { FormatUtils.extractHost(tab.url) }
    val rowBg = if (isCurrent) {
        style.palette.primary.copy(alpha = if (style.isDark) 0.20f else 0.12f)
    } else {
        Color.Transparent
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 58.dp)
                .background(rowBg)
                .clickable(onClick = onSelect)
                .padding(start = 16.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SiteMonogramBadge(host = host, fallbackTitle = tab.title)

            Text(
                text = tab.title.ifBlank { host },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = style.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onToggleBookmark,
                modifier = Modifier.testTag("bookmark_tab_${tab.id}")
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isBookmarked) strings.removeBookmark else strings.addBookmark,
                    tint = if (isBookmarked) StatusWarning else style.textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_tab_${tab.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.closeTab,
                    tint = style.textPrimary.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(
            color = style.dividerColor,
            modifier = Modifier.padding(start = 58.dp)
        )
    }
}

@Composable
private fun SiteMonogramBadge(
    host: String,
    fallbackTitle: String
) {
    val clean = host.removePrefix("www.").ifBlank { fallbackTitle }.trim()
    val initials = clean.take(2).uppercase()
    val paletteColors = listOf(
        Color(0xFF9C1C1C),
        Color(0xFF2E5D8E),
        Color(0xFF5D468E),
        Color(0xFF1F7A6E),
        Color(0xFFB55D2B),
        Color(0xFF8C3B5E)
    )
    val bgColor = paletteColors[abs(clean.hashCode()) % paletteColors.size]

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials.ifBlank { "W" },
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}

/**
 * Compact animated graphic pill shown inside the drawer AND briefly floating over the app
 * whenever a tab is added, closed, or cleared.
 */
@Composable
fun TabFeedbackGraphicBanner(
    event: TabFeedbackEvent,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    val (accent, icon) = when (event.type) {
        TabFeedbackType.ADDED -> StatusSuccess to Icons.Rounded.AddCircleOutline
        TabFeedbackType.DELETED -> StatusError to Icons.Rounded.RemoveCircleOutline
        TabFeedbackType.CLEARED -> StatusWarning to Icons.Rounded.DeleteSweep
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = if (style.isDark) 0.22f else 0.14f))
            .border(0.8.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = event.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = style.textPrimary
        )
    }
}

@Composable
fun AutoHideTabFeedbackOverlay(
    event: TabFeedbackEvent?,
    onExpire: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(event?.id) {
        if (event != null) {
            delay(1800L)
            onExpire()
        }
    }
    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.82f, animationSpec = spring(dampingRatio = 0.65f)),
        exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.88f),
        modifier = modifier
    ) {
        event?.let {
            Spacer(Modifier.height(0.dp))
            TabFeedbackGraphicBanner(event = it)
        }
    }
}
