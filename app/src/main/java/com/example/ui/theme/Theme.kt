package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
    val glassOpacity: Float = 0.24f, // 0.08 .. 0.45
    val glowIntensity: Float = 0.50f, // 0.15 .. 1.0
) {
    val cardFillColor: Color
        get() = if (isDark) {
            Color.White.copy(alpha = (glassOpacity * 0.46f).coerceIn(0.06f, 0.24f))
        } else {
            Color.White.copy(alpha = (0.58f + glassOpacity * 0.65f).coerceIn(0.62f, 0.92f))
        }

    val cardElevatedFill: Color
        get() = if (isDark) {
            Color.White.copy(alpha = (glassOpacity * 0.66f).coerceIn(0.10f, 0.30f))
        } else {
            Color.White.copy(alpha = (0.72f + glassOpacity * 0.55f).coerceIn(0.75f, 0.96f))
        }

    val borderTopColor: Color
        get() = if (isDark) {
            Color.White.copy(alpha = (0.16f + glowIntensity * 0.16f).coerceIn(0.12f, 0.36f))
        } else {
            Color.White.copy(alpha = 0.90f)
        }

    val borderBottomColor: Color
        get() = if (isDark) {
            palette.primary.copy(alpha = (0.08f + glowIntensity * 0.12f).coerceIn(0.06f, 0.24f))
        } else {
            palette.primary.copy(alpha = (0.12f + glowIntensity * 0.12f).coerceIn(0.10f, 0.28f))
        }

    val bgTop: Color get() = if (isDark) palette.darkBgTop else palette.lightBgTop
    val bgBottom: Color get() = if (isDark) palette.darkBgBottom else palette.lightBgBottom
    val textPrimary: Color get() = if (isDark) Color(0xFFF3F6FB) else Color(0xFF1E293B)
    val textSecondary: Color get() = if (isDark) Color(0xFFC5CEE0) else Color(0xFF475569)
    val textMuted: Color get() = if (isDark) Color(0xFF8C9AB2) else Color(0xFF64748B)
    val dividerColor: Color
        get() = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E293B).copy(alpha = 0.06f)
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
    val palette = if (settings.useCustomHue) {
        GlassPalettes.fromHue(settings.customHue, GlassPalettes.byId(settings.themePresetId))
    } else {
        GlassPalettes.byId(settings.themePresetId)
    }
    val style = GlassStyle(
        palette = palette,
        isDark = settings.isDarkMode,
        glassOpacity = settings.glassOpacity,
        glowIntensity = settings.glowIntensity
    )

    val colorScheme = if (style.isDark) {
        darkColorScheme(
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
    } else {
        lightColorScheme(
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
