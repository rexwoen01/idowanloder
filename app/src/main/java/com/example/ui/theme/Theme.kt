package com.example.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.GlassSettings

/**
 * Runtime Liquid Glass styling parameters shared across every screen and component.
 */
data class GlassStyle(
    val palette: GlassPalette = GlassPalettes.Sapphire,
    val isDark: Boolean = true,
    val isPureBlack: Boolean = false,
    val isMaterialYou: Boolean = false,
    val glassOpacity: Float = 0.24f, // 0.08 .. 0.45
    val glowIntensity: Float = 0.50f, // 0.15 .. 1.0
) {
    val cardFillColor: Color
        get() = when {
            isPureBlack -> Color(0xFF0E0E10).copy(alpha = (0.72f + glassOpacity * 0.45f).coerceIn(0.70f, 0.94f))
            isDark -> Color.White.copy(alpha = (glassOpacity * 0.46f).coerceIn(0.06f, 0.24f))
            else -> Color.White.copy(alpha = (0.58f + glassOpacity * 0.65f).coerceIn(0.62f, 0.92f))
        }

    val cardElevatedFill: Color
        get() = when {
            isPureBlack -> Color(0xFF17171A).copy(alpha = (0.82f + glassOpacity * 0.35f).coerceIn(0.80f, 0.98f))
            isDark -> Color.White.copy(alpha = (glassOpacity * 0.66f).coerceIn(0.10f, 0.30f))
            else -> Color.White.copy(alpha = (0.72f + glassOpacity * 0.55f).coerceIn(0.75f, 0.96f))
        }

    val borderTopColor: Color
        get() = when {
            isPureBlack -> Color.White.copy(alpha = (0.14f + glowIntensity * 0.14f).coerceIn(0.10f, 0.28f))
            isDark -> Color.White.copy(alpha = (0.16f + glowIntensity * 0.16f).coerceIn(0.12f, 0.36f))
            else -> Color.White.copy(alpha = 0.90f)
        }

    val borderBottomColor: Color
        get() = when {
            isPureBlack -> Color.White.copy(alpha = (0.06f + glowIntensity * 0.08f).coerceIn(0.05f, 0.16f))
            isDark -> palette.primary.copy(alpha = (0.08f + glowIntensity * 0.12f).coerceIn(0.06f, 0.24f))
            else -> palette.primary.copy(alpha = (0.12f + glowIntensity * 0.12f).coerceIn(0.10f, 0.28f))
        }

    val bgTop: Color get() = if (isPureBlack) Color.Black else if (isDark) palette.darkBgTop else palette.lightBgTop
    val bgBottom: Color get() = if (isPureBlack) Color.Black else if (isDark) palette.darkBgBottom else palette.lightBgBottom
    val textPrimary: Color get() = if (isDark) Color(0xFFF3F6FB) else Color(0xFF1E293B)
    val textSecondary: Color get() = if (isDark) Color(0xFFC5CEE0) else Color(0xFF475569)
    val textMuted: Color get() = if (isDark) Color(0xFF8C9AB2) else Color(0xFF64748B)
    val dividerColor: Color
        get() = if (isPureBlack) Color.White.copy(alpha = 0.10f)
        else if (isDark) Color.White.copy(alpha = 0.08f)
        else Color(0xFF1E293B).copy(alpha = 0.06f)
}

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle() }

private val GlassShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun GlassVideoTheme(
    settings: GlassSettings = GlassSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isPureBlack = !settings.useCustomHue && settings.themePresetId == GlassPalettes.Black.id
    val isMaterialYou = !settings.useCustomHue && settings.themePresetId == GlassPalettes.MaterialYou.id
    val effectiveIsDark = if (isPureBlack) true else settings.isDarkMode

    val dynamicScheme = if (isMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (effectiveIsDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val palette = when {
        settings.useCustomHue -> GlassPalettes.fromHue(settings.customHue, GlassPalettes.byId(settings.themePresetId))
        dynamicScheme != null -> GlassPalettes.MaterialYou.copy(
            primary = dynamicScheme.primary,
            secondary = dynamicScheme.secondary,
            tertiary = dynamicScheme.tertiary,
            darkBgTop = dynamicScheme.background,
            darkBgBottom = dynamicScheme.surfaceContainerLowest,
            lightBgTop = dynamicScheme.background,
            lightBgBottom = dynamicScheme.surfaceContainerLow
        )
        else -> GlassPalettes.byId(settings.themePresetId)
    }

    val style = GlassStyle(
        palette = palette,
        isDark = effectiveIsDark,
        isPureBlack = isPureBlack,
        isMaterialYou = isMaterialYou,
        glassOpacity = settings.glassOpacity,
        glowIntensity = settings.glowIntensity
    )

    val colorScheme = when {
        dynamicScheme != null -> dynamicScheme
        isPureBlack -> darkColorScheme(
            primary = palette.primary,
            onPrimary = Color(0xFF0A0A0C),
            primaryContainer = Color(0xFF202024),
            onPrimaryContainer = Color(0xFFF3F6FB),
            secondary = palette.secondary,
            onSecondary = Color(0xFF0A0A0C),
            tertiary = palette.tertiary,
            background = Color.Black,
            onBackground = Color(0xFFF8FAFC),
            surface = Color(0xFF0A0A0C),
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = Color(0xFF16161A),
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = Color.White.copy(alpha = 0.18f)
        )
        style.isDark -> darkColorScheme(
            primary = palette.primary,
            onPrimary = Color(0xFF04101D),
            primaryContainer = palette.primary.copy(alpha = 0.22f),
            onPrimaryContainer = palette.primary,
            secondary = palette.secondary,
            onSecondary = Color.White,
            tertiary = palette.tertiary,
            background = palette.darkBgTop,
            onBackground = Color(0xFFF8FAFC),
            surface = Color(0xFF0E172A),
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = Color.White.copy(alpha = 0.08f),
            onSurfaceVariant = Color(0xFFCBD5E1),
            outline = Color.White.copy(alpha = 0.20f)
        )
        else -> lightColorScheme(
            primary = palette.primary,
            onPrimary = Color.White,
            primaryContainer = palette.primary.copy(alpha = 0.15f),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = palette.secondary,
            onSecondary = Color.White,
            tertiary = palette.tertiary,
            background = palette.lightBgTop,
            onBackground = Color(0xFF0F172A),
            surface = Color.White,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFF0F172A).copy(alpha = 0.05f),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFF0F172A).copy(alpha = 0.14f)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.setBackgroundDrawable(ColorDrawable(style.bgTop.toArgb()))
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !style.isDark
            insetsController.isAppearanceLightNavigationBars = !style.isDark
        }
    }

    CompositionLocalProvider(
        LocalGlassStyle provides style,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = GlassShapes,
            content = content
        )
    }
}
