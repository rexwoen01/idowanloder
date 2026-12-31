package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.GlassSettings
import com.example.data.model.LocalAppStrings
import com.example.ui.components.GlassChip
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.GlassPalettes
import com.example.ui.theme.LocalGlassStyle

/**
 * Second step of first-launch onboarding shown right after language selection.
 * Lets new users customize appearance (dark/light + color palette) and smart download
 * preferences with a live Soft Glass preview before entering the app.
 */
@Composable
fun OnboardingPersonalizationScreen(
    settings: GlassSettings,
    onDarkModeChange: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onAutoCategorizeChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onClipboardDetectChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onBackToLanguage: () -> Unit,
    onFinish: () -> Unit
) {
    val style = LocalGlassStyle.current
    val strings = LocalAppStrings.current
    val lang = settings.appLanguage

    val titleText = when (lang) {
        AppLanguage.FA -> "شخصی‌سازی برنامه"
        AppLanguage.EN -> "Personalize Your App"
        AppLanguage.RU -> "Настройте приложение"
        AppLanguage.TR -> "Uygulamayı Kişiselleştir"
    }
    val subtitleText = when (lang) {
        AppLanguage.FA -> "ظاهر و تنظیمات اولیه دانلود را مطابق سلیقه خود انتخاب کنید (بعداً از تنظیمات قابل تغییر است)"
        AppLanguage.EN -> "Pick your look and download preferences (you can change these anytime in Settings)"
        AppLanguage.RU -> "Выберите тему и базовые параметры загрузки (их можно изменить позже)"
        AppLanguage.TR -> "Görünüm ve indirme tercihlerinizi seçin (istediğiniz zaman değiştirebilirsiniz)"
    }
    val autoCatTitle = when (lang) {
        AppLanguage.FA -> "دسته‌بندی خودکار فایل‌ها"
        AppLanguage.EN -> "Auto-categorize downloads"
        AppLanguage.RU -> "Автосортировка файлов"
        AppLanguage.TR -> "Dosyaları otomatik sınıflandır"
    }
    val autoCatSub = when (lang) {
        AppLanguage.FA -> "پوشه جداگانه برای ویدیو، موزیک، سند و عکس"
        AppLanguage.EN -> "Separate folders for videos, music, docs & images"
        AppLanguage.RU -> "Отдельные папки по типу файлов"
        AppLanguage.TR -> "Dosya türüne göre ayrı klasörler"
    }
    val finishText = when (lang) {
        AppLanguage.FA -> "شروع استفاده"
        AppLanguage.EN -> "Start Using App"
        AppLanguage.RU -> "Начать"
        AppLanguage.TR -> "Başla"
    }
    val backDesc = when (lang) {
        AppLanguage.FA -> "بازگشت به انتخاب زبان"
        AppLanguage.EN -> "Back to language selection"
        AppLanguage.RU -> "Назад к выбору языка"
        AppLanguage.TR -> "Dil seçimine dön"
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onNotificationsChange(granted)
    }

    BackHandler { onBackToLanguage() }

    CompositionLocalProvider(LocalLayoutDirection provides lang.layoutDirection) {
        LiquidGlassBackground {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Top bar with Back button and 2-step progress indicator
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBackToLanguage,
                            modifier = Modifier.testTag("onboarding_back_to_lang_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = backDesc,
                                tint = style.textPrimary
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 10.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(style.textMuted.copy(alpha = 0.4f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 26.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(style.palette.primary)
                            )
                        }
                        Spacer(Modifier.size(48.dp))
                    }

                    // Header orb + title
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(style.palette.primary, style.palette.secondary)
                                )
                            )
                            .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = titleText,
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = style.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }

                    // Appearance Card (Dark/Light + Palette)
                    LiquidGlassCard(
                        cornerRadius = 26.dp,
                        elevated = true,
                        contentPadding = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = strings.appearanceTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.textPrimary
                            )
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
                                        .testTag("onboarding_dark_chip")
                                )
                                GlassChip(
                                    text = strings.lightGlassChip,
                                    icon = Icons.Rounded.LightMode,
                                    selected = !settings.isDarkMode,
                                    onClick = { onDarkModeChange(false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("onboarding_light_chip")
                                )
                            }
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
                                        label = "onb_swatch_border"
                                    )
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
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onSelectPreset(palette.id) }
                                            .padding(4.dp)
                                            .testTag("onboarding_palette_${palette.id}")
                                    ) {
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
                        }
                    }

                    // Quick Preferences Card
                    LiquidGlassCard(
                        cornerRadius = 26.dp,
                        contentPadding = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = strings.smartDownloadTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.textPrimary
                            )
                            OnboardingSwitchRow(
                                icon = Icons.Rounded.FolderCopy,
                                title = autoCatTitle,
                                subtitle = autoCatSub,
                                checked = settings.autoCategorize,
                                onCheckedChange = onAutoCategorizeChange,
                                testTag = "onboarding_auto_categorize_switch"
                            )
                            HorizontalDivider(color = style.dividerColor)
                            OnboardingSwitchRow(
                                icon = Icons.Rounded.Wifi,
                                title = strings.wifiOnlyLabel,
                                subtitle = strings.wifiOnlySubtitle,
                                checked = settings.wifiOnly,
                                onCheckedChange = onWifiOnlyChange,
                                testTag = "onboarding_wifi_only_switch"
                            )
                            HorizontalDivider(color = style.dividerColor)
                            OnboardingSwitchRow(
                                icon = Icons.Rounded.ContentPaste,
                                title = strings.clipboardLabel,
                                subtitle = strings.clipboardSubtitle,
                                checked = settings.autoDetectClipboard,
                                onCheckedChange = onClipboardDetectChange,
                                testTag = "onboarding_clipboard_switch"
                            )
                            HorizontalDivider(color = style.dividerColor)
                            OnboardingSwitchRow(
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
                                testTag = "onboarding_notifications_switch"
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    LiquidGlassPrimaryButton(
                        text = finishText,
                        icon = Icons.Rounded.Check,
                        onClick = onFinish,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "onboarding_finish_button"
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun OnboardingSwitchRow(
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
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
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
