package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.data.model.AdmCategory
import com.example.data.model.AppLanguage
import com.example.data.model.FormatUtils
import com.example.data.model.GlassSettings
import com.example.data.model.LocalAppStrings
import com.example.data.model.SaveLocationMode
import com.example.data.model.VideoCodec
import com.example.data.updater.UpdateCheckResult
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.GlassPalettes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun LiquidGlassSettingsScreen(
    settings: GlassSettings,
    onSelectPreset: (String) -> Unit,
    onCustomHueChange: (Float) -> Unit,
    onDarkModeChange: (Boolean) -> Unit,
    onGlassOpacityChange: (Float) -> Unit,
    onGlowIntensityChange: (Float) -> Unit,
    onSaveLocationModeChange: (SaveLocationMode) -> Unit,
    onCustomFolderPicked: (Uri) -> Unit,
    onResetFolder: () -> Unit,
    onSubfolderNameSave: (String) -> Unit,
    onAutoCategorizeChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onClipboardDetectChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onVideoAssistantChange: (Boolean) -> Unit,
    onDefaultCodecChange: (VideoCodec) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    updateCheckResult: UpdateCheckResult,
    onCheckForUpdates: () -> Unit,
    onSubmitFeedback: (message: String, onComplete: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    bottomContentPadding: Dp
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    var subfolderDraft by remember(settings.subfolderName) { mutableStateOf(settings.subfolderName) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var feedbackDraft by remember { mutableStateOf("") }
    var isSendingFeedback by remember { mutableStateOf(false) }

    // Real Android SAF folder picker (Zero dangerous storage permissions!)
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onCustomFolderPicked(uri)
        }
    }

    // Android 13+ notification permission launcher
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onNotificationsChange(granted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = style.textPrimary
            )
            Text(
                text = strings.settingsSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = style.textSecondary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 4.dp,
                bottom = bottomContentPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---- App Language Selector (FA • EN • RU • TR) ----
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(icon = Icons.Rounded.Language, title = strings.languageSectionTitle)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(AppLanguage.entries) { lang ->
                                GlassChip(
                                    text = "${lang.badge}  ${lang.nativeName}",
                                    selected = settings.appLanguage == lang,
                                    accentColor = style.palette.primary,
                                    onClick = { onLanguageChange(lang) },
                                    modifier = Modifier.testTag("settings_lang_${lang.code}")
                                )
                            }
                        }
                    }
                }
            }

            // ---- Appearance & Color Palette Section ----
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(icon = Icons.Rounded.Palette, title = strings.appearanceTitle)

                        // Dark Glass vs Light Frost toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassChip(
                                text = strings.darkGlassChip,
                                icon = Icons.Rounded.DarkMode,
                                selected = settings.isDarkMode,
                                onClick = { onDarkModeChange(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_dark_chip")
                            )
                            GlassChip(
                                text = strings.lightGlassChip,
                                icon = Icons.Rounded.LightMode,
                                selected = !settings.isDarkMode,
                                onClick = { onDarkModeChange(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_light_chip")
                            )
                        }

                        // 6 Curated Color Palette Swatches
                        Text(
                            text = strings.paletteTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = style.textSecondary
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(GlassPalettes.all) { palette ->
                                val isSelected = !settings.useCustomHue && settings.themePresetId == palette.id
                                val borderCol by animateColorAsState(
                                    targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                    label = "swatch_border"
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onSelectPreset(palette.id) }
                                        .padding(4.dp)
                                        .testTag("palette_${palette.id}")
                                ) {
                                    val swatchBrush = when (palette.id) {
                                        GlassPalettes.Black.id -> Brush.linearGradient(
                                            listOf(Color(0xFF000000), Color(0xFF1F232A))
                                        )
                                        GlassPalettes.MaterialYou.id -> Brush.sweepGradient(
                                            listOf(
                                                Color(0xFF7FCFFF),
                                                Color(0xFFA8C7FA),
                                                Color(0xFF6DD58C),
                                                Color(0xFFFFD66E),
                                                Color(0xFF7FCFFF)
                                            )
                                        )
                                        else -> Brush.linearGradient(
                                            listOf(palette.primary, palette.secondary)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(swatchBrush)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = borderCol,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = strings.selectedPaletteDesc,
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.paletteName(palette.id),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) style.palette.primary else style.textSecondary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        // Custom Hue Rainbow Slider
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.customHueLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = style.textSecondary
                                )
                                Text(
                                    text = "${settings.customHue.toInt()}°",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = style.palette.primary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color(0xFFFF3B5C),
                                                Color(0xFFFF9F1C),
                                                Color(0xFFFEE440),
                                                Color(0xFF00F5D4),
                                                Color(0xFF00BBF9),
                                                Color(0xFF9B5DE5),
                                                Color(0xFFFF3B5C)
                                            )
                                        )
                                    )
                            )
                            Slider(
                                value = settings.customHue,
                                onValueChange = onCustomHueChange,
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = style.palette.primary,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("custom_hue_slider")
                            )
                        }

                        HorizontalDivider(color = style.dividerColor)

                        // Glass Opacity Slider
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.glassOpacityLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = style.textSecondary
                                )
                                Text(
                                    text = "${((settings.glassOpacity - 0.08f) / (0.45f - 0.08f) * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = style.palette.primary
                                )
                            }
                            Slider(
                                value = settings.glassOpacity,
                                onValueChange = onGlassOpacityChange,
                                valueRange = 0.08f..0.45f,
                                colors = SliderDefaults.colors(
                                    thumbColor = style.palette.primary,
                                    activeTrackColor = style.palette.primary,
                                    inactiveTrackColor = style.dividerColor
                                ),
                                modifier = Modifier.testTag("glass_opacity_slider")
                            )
                        }

                        // Glow & Specular Intensity Slider
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.glowIntensityLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = style.textSecondary
                                )
                                Text(
                                    text = "${(settings.glowIntensity * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = style.palette.secondary
                                )
                            }
                            Slider(
                                value = settings.glowIntensity,
                                onValueChange = onGlowIntensityChange,
                                valueRange = 0.15f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = style.palette.secondary,
                                    activeTrackColor = style.palette.secondary,
                                    inactiveTrackColor = style.dividerColor
                                ),
                                modifier = Modifier.testTag("glass_glow_slider")
                            )
                        }
                    }
                }
            }

            // ---- Download Save Location Settings ----
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(icon = Icons.Rounded.Folder, title = strings.saveLocationTitle)

                        Text(
                            text = strings.defaultSavePathLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.textSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassChip(
                                text = "Downloads",
                                selected = settings.saveLocationMode == SaveLocationMode.DOWNLOADS,
                                onClick = { onSaveLocationModeChange(SaveLocationMode.DOWNLOADS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_downloads_chip")
                            )
                            GlassChip(
                                text = "Movies",
                                selected = settings.saveLocationMode == SaveLocationMode.MOVIES,
                                onClick = { onSaveLocationModeChange(SaveLocationMode.MOVIES) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_movies_chip")
                            )
                        }

                        // Real SAF custom folder picker button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassPrimaryButton(
                                text = strings.customFolderBtn,
                                icon = Icons.Rounded.CreateNewFolder,
                                onClick = { folderPickerLauncher.launch(null) },
                                modifier = Modifier.weight(1f),
                                testTag = "pick_custom_folder_button"
                            )
                            if (settings.saveLocationMode == SaveLocationMode.CUSTOM_SAF) {
                                GlassChip(
                                    text = strings.defaultResetBtn,
                                    icon = Icons.Rounded.RestartAlt,
                                    onClick = onResetFolder,
                                    modifier = Modifier.testTag("reset_folder_button")
                                )
                            }
                        }

                        // Editable subfolder name
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.subfolderNameLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = style.textSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (style.isDark) Color.White.copy(alpha = 0.06f)
                                        else Color.White.copy(alpha = 0.72f)
                                    )
                                    .border(1.dp, style.borderTopColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    BasicTextField(
                                        value = subfolderDraft,
                                        onValueChange = { subfolderDraft = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = style.textPrimary,
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        cursorBrush = SolidColor(style.palette.primary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(vertical = 8.dp)
                                            .testTag("subfolder_name_input")
                                    )
                                }
                                GlassChip(
                                    text = strings.saveBtn,
                                    selected = subfolderDraft != settings.subfolderName,
                                    onClick = { onSubfolderNameSave(subfolderDraft) },
                                    modifier = Modifier.testTag("save_subfolder_button")
                                )
                            }
                        }

                        HorizontalDivider(color = style.dividerColor)

                        val autoCatTitle = when (settings.appLanguage) {
                            AppLanguage.FA -> "دسته‌بندی خودکار فایل‌ها"
                            AppLanguage.EN -> "Auto-categorize files"
                            AppLanguage.RU -> "Автосортировка файлов"
                            AppLanguage.TR -> "Dosyaları otomatik sınıflandır"
                        }
                        val autoCatSubtitle = when (settings.appLanguage) {
                            AppLanguage.FA -> "ذخیره خودکار در پوشه‌های جداگانه بر اساس نوع و پسوند (ویدیو، موزیک، اسناد، تصاویر…)"
                            AppLanguage.EN -> "Sort downloads into separate folders by type & extension (Video, Music, Documents…)"
                            AppLanguage.RU -> "Сортировка загрузок по отдельным папкам по типу и расширению"
                            AppLanguage.TR -> "İndirmeleri tür ve uzantıya göre ayrı klasörlere kaydeder"
                        }
                        SettingsSwitchRow(
                            icon = Icons.Rounded.FolderCopy,
                            title = autoCatTitle,
                            subtitle = autoCatSubtitle,
                            checked = settings.autoCategorize,
                            onCheckedChange = onAutoCategorizeChange,
                            testTag = "auto_categorize_switch"
                        )
                        if (settings.autoCategorize) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(
                                    listOf(
                                        AdmCategory.VIDEO,
                                        AdmCategory.MUSIC,
                                        AdmCategory.DOCUMENTS,
                                        AdmCategory.IMAGES,
                                        AdmCategory.ARCHIVES,
                                        AdmCategory.PROGRAMS,
                                        AdmCategory.OTHERS
                                    )
                                ) { cat ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(style.palette.primary.copy(alpha = if (style.isDark) 0.14f else 0.10f))
                                            .border(
                                                1.dp,
                                                style.palette.primary.copy(alpha = 0.30f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "${cat.displayName(settings.appLanguage)} / ${cat.folderName}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = style.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---- Smart Download Behavior Section ----
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(icon = Icons.Rounded.Speed, title = strings.smartDownloadTitle)

                        SettingsSwitchRow(
                            icon = Icons.Rounded.Wifi,
                            title = strings.wifiOnlyLabel,
                            subtitle = strings.wifiOnlySubtitle,
                            checked = settings.wifiOnly,
                            onCheckedChange = onWifiOnlyChange,
                            testTag = "wifi_only_switch"
                        )
                        HorizontalDivider(color = style.dividerColor)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.ContentPaste,
                            title = strings.clipboardLabel,
                            subtitle = strings.clipboardSubtitle,
                            checked = settings.autoDetectClipboard,
                            onCheckedChange = onClipboardDetectChange,
                            testTag = "clipboard_detect_switch"
                        )
                        HorizontalDivider(color = style.dividerColor)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Notifications,
                            title = strings.notificationsLabel,
                            subtitle = strings.notificationsSubtitle,
                            checked = settings.enableNotifications,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onNotificationsChange(wantEnable)
                                }
                            },
                            testTag = "notifications_switch"
                        )
                        HorizontalDivider(color = style.dividerColor)

                        Text(
                            text = strings.defaultCodecLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoCodec.entries.forEach { codec ->
                                GlassChip(
                                    text = codec.labelFa,
                                    selected = settings.defaultCodec == codec,
                                    onClick = { onDefaultCodecChange(codec) }
                                )
                            }
                        }
                    }
                }
            }

            // ---- Video Assistant Section (appears in Downloads when enabled) ----
            item {
                val vaStrings = remember(settings.appLanguage) { videoAssistantStringsFor(settings.appLanguage) }
                val vaAccent = Color(0xFF2D88FF)
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(icon = Icons.Rounded.SmartDisplay, title = vaStrings.title)

                        // Pill On/Off toggle bar inspired by Samsung Video assistant
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (style.isDark) Color.White.copy(alpha = 0.08f)
                                    else Color.Black.copy(alpha = 0.05f)
                                )
                                .border(
                                    1.dp,
                                    if (settings.videoAssistantEnabled) vaAccent.copy(alpha = 0.45f)
                                    else style.dividerColor,
                                    RoundedCornerShape(50)
                                )
                                .clickable { onVideoAssistantChange(!settings.videoAssistantEnabled) }
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (settings.videoAssistantEnabled) vaStrings.onLabel else vaStrings.offLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (settings.videoAssistantEnabled) vaAccent else style.textSecondary
                            )
                            Switch(
                                checked = settings.videoAssistantEnabled,
                                onCheckedChange = onVideoAssistantChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = vaAccent,
                                    uncheckedThumbColor = style.textMuted,
                                    uncheckedTrackColor = style.dividerColor
                                ),
                                modifier = Modifier.testTag("video_assistant_switch")
                            )
                        }

                        // Compact visual preview illustration
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (style.isDark) Color(0xFF1A1D24) else Color(0xFFF2F5FA)
                                )
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFDDE3EC))
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Progress bar mock
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.50f)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(vaAccent)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(width = 14.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(Color.White))
                                        Box(Modifier.size(width = 14.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(Color.White))
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Box(Modifier.size(width = 14.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(Color.White))
                                        Box(Modifier.size(width = 14.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(Color.White))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(vaAccent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInFull,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(Modifier.size(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(vaAccent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PictureInPictureAlt,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = vaStrings.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.textSecondary
                        )

                        Text(
                            text = vaStrings.controlsHeader,
                            style = MaterialTheme.typography.labelLarge,
                            color = style.textSecondary
                        )

                        VideoAssistantControlItem(
                            icon = Icons.Rounded.Fullscreen,
                            label = vaStrings.fullScreen,
                            accent = vaAccent
                        )
                        VideoAssistantControlItem(
                            icon = Icons.Rounded.Cast,
                            label = vaStrings.cast,
                            accent = vaAccent
                        )
                        VideoAssistantControlItem(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            label = vaStrings.popupPlayer,
                            accent = vaAccent
                        )
                        VideoAssistantControlItem(
                            icon = Icons.Rounded.ScreenRotation,
                            label = vaStrings.rotateScreen,
                            accent = vaAccent
                        )
                    }
                }
            }

            // ---- Maintenance Section ----
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(icon = Icons.Rounded.CleaningServices, title = strings.storageSectionTitle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassChip(
                                text = strings.clearCacheBtn,
                                icon = Icons.Rounded.CleaningServices,
                                onClick = onClearCache,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_cache_button")
                            )
                            GlassChip(
                                text = strings.clearHistoryBtn,
                                icon = Icons.Rounded.DeleteSweep,
                                accentColor = StatusError,
                                onClick = onClearHistory,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_history_button")
                            )
                        }
                    }
                }
            }

            // ---- Check for Updates Button Only (URL kept hidden internally) ----
            item {
                val isChecking = updateCheckResult is UpdateCheckResult.Checking
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassPrimaryButton(
                        text = if (isChecking) strings.checkingUpdateLabel else strings.checkUpdateBtn,
                        icon = if (isChecking) null else Icons.Rounded.SystemUpdate,
                        enabled = !isChecking,
                        onClick = onCheckForUpdates,
                        modifier = Modifier.weight(1f),
                        testTag = "check_updates_button"
                    )
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = style.palette.primary
                        )
                    }
                }
            }

            // ---- Single Feedback Option at very end (opens box; destination stays completely hidden) ----
            item {
                val feedbackLabel = when (settings.appLanguage) {
                    AppLanguage.FA -> "انتقادات"
                    AppLanguage.EN -> "Feedback"
                    AppLanguage.RU -> "Отзывы"
                    AppLanguage.TR -> "Geri bildirim"
                }
                GlassChip(
                    text = feedbackLabel,
                    icon = Icons.Rounded.Feedback,
                    onClick = { showFeedbackDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_feedback_button")
                )
            }
        }
    }

    if (showFeedbackDialog) {
        val lang = settings.appLanguage
        val dialogTitle = when (lang) {
            AppLanguage.FA -> "انتقادات"
            AppLanguage.EN -> "Feedback"
            AppLanguage.RU -> "Отзывы"
            AppLanguage.TR -> "Geri bildirim"
        }
        val dialogHint = when (lang) {
            AppLanguage.FA -> "نظرات، انتقادات یا ایده‌های خود را بنویسید…"
            AppLanguage.EN -> "Share your thoughts, critiques, or ideas…"
            AppLanguage.RU -> "Напишите ваши отзывы, идеи или замечания…"
            AppLanguage.TR -> "Görüş, eleştiri veya fikirlerinizi yazın…"
        }
        val sendLabel = when (lang) {
            AppLanguage.FA -> "ارسال"
            AppLanguage.EN -> "Send"
            AppLanguage.RU -> "Отправить"
            AppLanguage.TR -> "Gönder"
        }
        val cancelLabel = when (lang) {
            AppLanguage.FA -> "بستن"
            AppLanguage.EN -> "Close"
            AppLanguage.RU -> "Закрыть"
            AppLanguage.TR -> "Kapat"
        }
        val closeDesc = cancelLabel

        Dialog(
            onDismissRequest = {
                if (!isSendingFeedback) showFeedbackDialog = false
            }
        ) {
            LiquidGlassCard(
                cornerRadius = 26.dp,
                elevated = true,
                tintOverride = if (style.isDark) Color(0xF5121722) else Color(0xFAFFFFFF),
                contentPadding = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionHeader(icon = Icons.Rounded.Feedback, title = dialogTitle)
                        IconButton(
                            onClick = { if (!isSendingFeedback) showFeedbackDialog = false },
                            modifier = Modifier.testTag("feedback_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = closeDesc,
                                tint = style.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (style.isDark) Color(0xFF0A0E17).copy(alpha = 0.86f)
                                else Color.White.copy(alpha = 0.94f)
                            )
                            .border(
                                1.dp,
                                style.borderTopColor.copy(alpha = 0.38f),
                                RoundedCornerShape(18.dp)
                            )
                            .padding(14.dp)
                    ) {
                        if (feedbackDraft.isEmpty()) {
                            Text(
                                text = dialogHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = style.textMuted
                            )
                        }
                        BasicTextField(
                            value = feedbackDraft,
                            onValueChange = { if (it.length <= 2000) feedbackDraft = it },
                            enabled = !isSendingFeedback,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = style.textPrimary
                            ),
                            cursorBrush = SolidColor(style.palette.primary),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("feedback_message_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassChip(
                            text = cancelLabel,
                            onClick = if (isSendingFeedback) null else { { showFeedbackDialog = false } },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("feedback_cancel_button")
                        )
                        LiquidGlassPrimaryButton(
                            text = sendLabel,
                            icon = if (isSendingFeedback) null else Icons.Rounded.Send,
                            enabled = feedbackDraft.isNotBlank() && !isSendingFeedback,
                            onClick = {
                                val text = feedbackDraft.trim()
                                if (text.isEmpty() || isSendingFeedback) return@LiquidGlassPrimaryButton
                                isSendingFeedback = true
                                onSubmitFeedback(text) { success ->
                                    isSendingFeedback = false
                                    if (success) {
                                        feedbackDraft = ""
                                        showFeedbackDialog = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "feedback_send_button"
                        )
                    }
                    if (isSendingFeedback) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.2.dp,
                                color = style.palette.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateStatusBanner(
    icon: ImageVector,
    accent: Color,
    text: String
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = if (style.isDark) 0.14f else 0.11f))
            .border(1.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = style.textPrimary
        )
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    val style = LocalGlassStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(style.palette.primary.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = style.palette.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = style.textPrimary
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) style.palette.primary else style.textMuted,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = style.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = style.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = style.palette.primary,
                uncheckedThumbColor = style.textMuted,
                uncheckedTrackColor = style.dividerColor
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun VideoAssistantControlItem(
    icon: ImageVector,
    label: String,
    accent: Color
) {
    val style = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = style.textPrimary
        )
    }
}

