package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.stringsFor
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle

/**
 * First-launch Soft Glass language selection screen for Persian, English, Russian, and Turkish.
 */
@Composable
fun LanguageOnboardingScreen(
    initialLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit
) {
    val style = LocalGlassStyle.current
    var selected by remember { mutableStateOf(initialLanguage) }
    val previewStrings = remember(selected) { stringsFor(selected) }

    CompositionLocalProvider(LocalLayoutDirection provides selected.layoutDirection) {
        LiquidGlassBackground {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Compact 2-step progress indicator (1: Language, 2: Personalization)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 26.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(style.palette.primary)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 10.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(style.textMuted.copy(alpha = 0.4f))
                        )
                    }

                    // Luminous orb icon header
                    Box(
                        modifier = Modifier
                            .size(74.dp)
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
                            imageVector = Icons.Rounded.Language,
                            contentDescription = "Language",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "idowanloder",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = style.palette.primary
                        )
                        Text(
                            text = previewStrings.chooseLanguageTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = style.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = previewStrings.chooseLanguageSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    // 4 Language cards in a crisp Soft Glass stack
                    LiquidGlassCard(
                        cornerRadius = 28.dp,
                        elevated = true,
                        contentPadding = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val isSelected = selected == lang
                                val bgColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        style.palette.primary.copy(alpha = if (style.isDark) 0.24f else 0.16f)
                                    } else {
                                        if (style.isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.45f)
                                    },
                                    animationSpec = spring(),
                                    label = "lang_bg"
                                )
                                val borderColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        style.palette.primary.copy(alpha = 0.65f)
                                    } else {
                                        style.borderTopColor.copy(alpha = 0.22f)
                                    },
                                    label = "lang_border"
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 58.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(bgColor, RoundedCornerShape(18.dp))
                                        .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                                        .clickable { selected = lang }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("onboarding_lang_${lang.code}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) {
                                                    Brush.linearGradient(listOf(style.palette.primary, style.palette.secondary))
                                                } else {
                                                    Brush.linearGradient(
                                                        listOf(
                                                            style.textMuted.copy(alpha = 0.18f),
                                                            style.textMuted.copy(alpha = 0.10f)
                                                        )
                                                    )
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = lang.badge,
                                            color = if (isSelected) Color.White else style.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lang.nativeName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = style.textPrimary
                                        )
                                        Text(
                                            text = lang.englishName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = style.textSecondary
                                        )
                                    }

                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(style.palette.primary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    LiquidGlassPrimaryButton(
                        text = previewStrings.continueBtn,
                        onClick = { onLanguageSelected(selected) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "onboarding_continue_button"
                    )
                }
            }
        }
    }
}
