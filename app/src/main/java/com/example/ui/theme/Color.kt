package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * Curated Soft Glass Liquid Glass palettes: muted, airy, velvety hues with gentle
 * refraction contrast designed for long comfortable viewing.
 */
data class GlassPalette(
    val id: String,
    val nameFa: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val darkBgTop: Color,
    val darkBgBottom: Color,
    val lightBgTop: Color,
    val lightBgBottom: Color
)

object GlassPalettes {
    val Sapphire = GlassPalette(
        id = "sapphire",
        nameFa = "آبی ابری",
        primary = Color(0xFF60A5FA),
        secondary = Color(0xFF818CF8),
        tertiary = Color(0xFF5EEAD4),
        darkBgTop = Color(0xFF0E1424),
        darkBgBottom = Color(0xFF161F35),
        lightBgTop = Color(0xFFF0F5FC),
        lightBgBottom = Color(0xFFF5F1FA)
    )

    val Aurora = GlassPalette(
        id = "aurora",
        nameFa = "اسطوخودوس",
        primary = Color(0xFFB794F6),
        secondary = Color(0xFFF0A6CA),
        tertiary = Color(0xFF8B9CF6),
        darkBgTop = Color(0xFF151126),
        darkBgBottom = Color(0xFF1F1634),
        lightBgTop = Color(0xFFF6F2FC),
        lightBgBottom = Color(0xFFFBF2F7)
    )

    val Emerald = GlassPalette(
        id = "emerald",
        nameFa = "نعنایی نرم",
        primary = Color(0xFF5ED4B0),
        secondary = Color(0xFF6CC4E0),
        tertiary = Color(0xFF86EFAC),
        darkBgTop = Color(0xFF0D1B1E),
        darkBgBottom = Color(0xFF12272A),
        lightBgTop = Color(0xFFEEF9F5),
        lightBgBottom = Color(0xFFEFF7FC)
    )

    val Amber = GlassPalette(
        id = "amber",
        nameFa = "هلویی گرم",
        primary = Color(0xFFF4B183),
        secondary = Color(0xFFF28B9E),
        tertiary = Color(0xFFFCD39D),
        darkBgTop = Color(0xFF1D1615),
        darkBgBottom = Color(0xFF281B22),
        lightBgTop = Color(0xFFFDF6F0),
        lightBgBottom = Color(0xFFFDF2F4)
    )

    val Rose = GlassPalette(
        id = "rose",
        nameFa = "رز مخملی",
        primary = Color(0xFFF29BC3),
        secondary = Color(0xFFC4A7F2),
        tertiary = Color(0xFFF6A6B2),
        darkBgTop = Color(0xFF1E1320),
        darkBgBottom = Color(0xFF21172D),
        lightBgTop = Color(0xFFFDF3F8),
        lightBgBottom = Color(0xFFF6F2FC)
    )

    val Silver = GlassPalette(
        id = "silver",
        nameFa = "مرواریدی",
        primary = Color(0xFF94B8D8),
        secondary = Color(0xFFA7B4C4),
        tertiary = Color(0xFFD5DCE4),
        darkBgTop = Color(0xFF131720),
        darkBgBottom = Color(0xFF1C2230),
        lightBgTop = Color(0xFFF4F6F9),
        lightBgBottom = Color(0xFFECF0F5)
    )

    val Black = GlassPalette(
        id = "black",
        nameFa = "مشکی",
        primary = Color(0xFFE2E8F0),
        secondary = Color(0xFF94A3B8),
        tertiary = Color(0xFF64748B),
        darkBgTop = Color(0xFF000000),
        darkBgBottom = Color(0xFF000000),
        lightBgTop = Color(0xFF000000),
        lightBgBottom = Color(0xFF000000)
    )

    val MaterialYou = GlassPalette(
        id = "material_you",
        nameFa = "متریال یو",
        primary = Color(0xFF7FCFFF),
        secondary = Color(0xFFA8C7FA),
        tertiary = Color(0xFF6DD58C),
        darkBgTop = Color(0xFF0F1419),
        darkBgBottom = Color(0xFF161C24),
        lightBgTop = Color(0xFFF3F6FC),
        lightBgBottom = Color(0xFFEBF1FA)
    )

    val all: List<GlassPalette> = listOf(Sapphire, Aurora, Emerald, Amber, Rose, Silver, Black, MaterialYou)

    fun byId(id: String): GlassPalette = all.firstOrNull { it.id == id } ?: Sapphire

    fun fromHue(hue: Float, darkFallback: GlassPalette = Sapphire): GlassPalette {
        val h = ((hue % 360f) + 360f) % 360f
        val primary = hslToColor(h, 0.62f, 0.70f)
        val secondary = hslToColor((h + 40f) % 360f, 0.56f, 0.72f)
        val tertiary = hslToColor((h + 320f) % 360f, 0.54f, 0.74f)
        return darkFallback.copy(
            id = "custom",
            nameFa = "سفارشی",
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            darkBgTop = hslToColor(h, 0.30f, 0.10f),
            darkBgBottom = hslToColor((h + 32f) % 360f, 0.28f, 0.15f),
            lightBgTop = hslToColor(h, 0.48f, 0.96f),
            lightBgBottom = hslToColor((h + 32f) % 360f, 0.44f, 0.97f)
        )
    }

    private fun hslToColor(h: Float, s: Float, l: Float): Color {
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f
        )
    }
}

val StatusSuccess = Color(0xFF4ADE80)
val StatusWarning = Color(0xFFFBBF24)
val StatusError = Color(0xFFF87171)
val StatusInfo = Color(0xFF60A5FA)
