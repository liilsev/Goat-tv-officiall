package com.example.ui.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

/**
 * Semantic design tokens for Goat Browser's custom Liquid Glass rendering system.
 * Supplies layered frosted surface fills, specular edge refractions, soft depth shadows,
 * and electric purple accent lighting across both Obsidian Dark and Porcelain Light themes.
 */
@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val backgroundBase: Color,
    val glassFillPrimary: Color,
    val glassFillElevated: Color,
    val glassFillSubtle: Color,
    val glassFillPressed: Color,
    val glassBarFill: Color,
    val specularTopLeft: Color,
    val specularBottomRight: Color,
    val hairlineBorder: Color,
    val accentBorder: Color,
    val accent: Color,
    val accentBright: Color,
    val accentGlow: Color,
    val accentContainer: Color,
    val privateAccent: Color,
    val privateGlow: Color,
    val privateContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val iconActive: Color,
    val iconInactive: Color,
    val scrim: Color,
    val shadowColor: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val blurRadius: Dp,
    /** Degrees to rotate the wallpaper colors so it matches the accent. */
    val wallpaperHue: Float = 0f,
    val allowWallpaper: Boolean = true,
    val glassStyle: GlassStyle = GlassStyle.CLEAR,
    val cornerStyle: CornerStyle = CornerStyle.ROUND,
)

val DarkGlassPalette = GlassPalette(
    isDark = true,
    backgroundBase = ObsidianVoid,
    glassFillPrimary = Color(0xB8121216),
    glassFillElevated = Color(0xDB121216),
    glassFillSubtle = Color(0x1AFFFFFF),
    glassFillPressed = Color(0x33FFFFFF),
    glassBarFill = Color(0xB8121216),
    specularTopLeft = Color(0x80FFFFFF),
    specularBottomRight = Color(0x38FFFFFF),
    hairlineBorder = Color(0x2EFFFFFF),
    accentBorder = Color(0x709B5CFF),
    accent = ElectricPurple,
    accentBright = ElectricPurpleBright,
    accentGlow = ElectricVioletGlow.copy(alpha = 0.42f),
    accentContainer = ElectricPurple.copy(alpha = 0.22f),
    privateAccent = PrivateCyanAccent,
    privateGlow = PrivateIndigoGlow.copy(alpha = 0.45f),
    privateContainer = PrivateIndigoGlow.copy(alpha = 0.26f),
    textPrimary = ObsidianTextPrimary,
    textSecondary = ObsidianTextSecondary,
    textTertiary = ObsidianTextTertiary,
    iconActive = Color(0xFFF9F6FF),
    iconInactive = Color(0xFFB3AAC9),
    scrim = Color(0x52000000),
    shadowColor = Color(0xCC000000),
    success = SignalSuccess,
    warning = SignalWarning,
    error = SignalError,
    blurRadius = 28.dp,
)

val LightGlassPalette = GlassPalette(
    isDark = false,
    backgroundBase = PorcelainCanvas,
    glassFillPrimary = Color(0xBFFFFFFF),
    glassFillElevated = Color(0xE0FFFFFF),
    glassFillSubtle = Color(0x66FFFFFF),
    glassFillPressed = Color(0x99FFFFFF),
    glassBarFill = Color(0xBFFFFFFF),
    specularTopLeft = Color(0xF2FFFFFF),
    specularBottomRight = Color(0x99FFFFFF),
    hairlineBorder = Color(0x1F000000),
    accentBorder = Color(0x667C3AED),
    accent = ElectricPurpleDeep,
    accentBright = ElectricPurple,
    accentGlow = ElectricPurple.copy(alpha = 0.26f),
    accentContainer = ElectricPurple.copy(alpha = 0.14f),
    privateAccent = Color(0xFF0284C7),
    privateGlow = PrivateIndigoGlow.copy(alpha = 0.28f),
    privateContainer = PrivateIndigoGlow.copy(alpha = 0.14f),
    textPrimary = PorcelainTextPrimary,
    textSecondary = PorcelainTextSecondary,
    textTertiary = PorcelainTextTertiary,
    iconActive = PorcelainTextPrimary,
    iconInactive = PorcelainTextSecondary,
    scrim = Color(0x33000000),
    shadowColor = Color(0x2628144D),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    error = Color(0xFFE11D48),
    blurRadius = 28.dp,
)

val LocalGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

object GlassShapes {
    val Pill = 999.dp
    val CardLarge = 28.dp
    val CardMedium = 22.dp
    val CardSmall = 16.dp
    val SheetTop = 32.dp
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

/** Color styles; each works in both dark and light mode. */
enum class ColorTheme(
    val label: String,
    val accent: Color,
    val bright: Color,
    val darkBase: Color,
    val lightBase: Color,
    val wallpaperHue: Float,
    /** Pure white, strongly blurred glass; always light. */
    val whiteGlass: Boolean = false,
) {
    PURPLE("Purple", Color(0xFF8B5CF6), Color(0xFFB98CFF), Color(0xFF0A0812), Color(0xFFF7F4FC), 0f),
    OCEAN("Ocean", Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF060B16), Color(0xFFF2F6FD), -55f),
    EMERALD("Emerald", Color(0xFF059669), Color(0xFF34D399), Color(0xFF05110D), Color(0xFFF1FAF6), -115f),
    GOLD("Gold", Color(0xFFB45309), Color(0xFFFBBF24), Color(0xFF120D05), Color(0xFFFCF8EF), 135f),
    CRIMSON("Crimson", Color(0xFFDC2626), Color(0xFFF87171), Color(0xFF130608), Color(0xFFFDF3F3), 95f),
    ROSE("Rose", Color(0xFFDB2777), Color(0xFFF472B6), Color(0xFF12060D), Color(0xFFFDF2F8), 60f),
    AMOLED("AMOLED", Color(0xFF8B5CF6), Color(0xFFB98CFF), Color.Black, Color.White, 0f),
    TEAL("Teal", Color(0xFF0D9488), Color(0xFF2DD4BF), Color(0xFF041110), Color(0xFFF0FBFA), -90f),
    SKY("Sky", Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFF050E15), Color(0xFFF0F9FF), -70f),
    INDIGO("Indigo", Color(0xFF4F46E5), Color(0xFF818CF8), Color(0xFF080819), Color(0xFFF3F3FE), -25f),
    LIME("Lime", Color(0xFF65A30D), Color(0xFFA3E635), Color(0xFF0B1004), Color(0xFFF7FCEB), 175f),
    SUNSET("Sunset", Color(0xFFEA580C), Color(0xFFFB923C), Color(0xFF140A04), Color(0xFFFFF6EF), 115f),
    CORAL("Coral", Color(0xFFE11D48), Color(0xFFFB7185), Color(0xFF140609), Color(0xFFFFF1F3), 80f),
    MAGENTA("Magenta", Color(0xFFC026D3), Color(0xFFE879F9), Color(0xFF110516), Color(0xFFFDF4FF), 30f),
    SLATE("Slate", Color(0xFF475569), Color(0xFF94A3B8), Color(0xFF0B0E13), Color(0xFFF5F7FA), -45f),
    PEARL("Pearl", Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFF0B0E13), Color(0xFFFFFFFF), -45f, true),
    SNOW("Snow", Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF060B16), Color(0xFFFCFDFF), -55f, true),
    FROST("Frost", Color(0xFF0891B2), Color(0xFF22D3EE), Color(0xFF041114), Color(0xFFFAFEFF), -80f, true),
    MINT("Mint", Color(0xFF059669), Color(0xFF34D399), Color(0xFF05110D), Color(0xFFFBFFFD), -115f, true),
    LILAC("Lilac", Color(0xFF7C3AED), Color(0xFFA78BFA), Color(0xFF0A0812), Color(0xFFFDFCFF), 0f, true),
    SAKURA("Sakura", Color(0xFFDB2777), Color(0xFFF472B6), Color(0xFF12060D), Color(0xFFFFFBFD), 60f, true),
    PEACH("Peach", Color(0xFFEA580C), Color(0xFFFDBA74), Color(0xFF140A04), Color(0xFFFFFDFB), 115f, true),
    CHAMPAGNE("Champagne", Color(0xFFA16207), Color(0xFFEAB308), Color(0xFF120D05), Color(0xFFFFFEF9), 135f, true),
}

fun GlassPalette.themed(theme: ColorTheme): GlassPalette {
    if (theme == ColorTheme.PURPLE) return this
    if (theme.whiteGlass) {
        // Very little tint and a wide blur, so the glass reads as white.
        return copy(
            backgroundBase = theme.lightBase,
            glassFillPrimary = Color.White.copy(alpha = 0.55f),
            glassFillElevated = Color.White.copy(alpha = 0.72f),
            glassBarFill = Color.White.copy(alpha = 0.55f),
            specularTopLeft = Color.White,
            specularBottomRight = Color.White,
            accent = theme.accent,
            accentBright = theme.accent,
            accentBorder = theme.bright.copy(alpha = 0.44f),
            accentGlow = theme.bright.copy(alpha = 0.22f),
            accentContainer = theme.accent.copy(alpha = 0.12f),
            wallpaperHue = theme.wallpaperHue,
            blurRadius = 56.dp,
        )
    }
    val main = if (isDark) theme.accent else lerp(theme.accent, Color.Black, 0.15f)
    val highlight = if (isDark) theme.bright else theme.accent
    return copy(
        backgroundBase = if (isDark) theme.darkBase else theme.lightBase,
        accent = main,
        accentBright = highlight,
        accentBorder = highlight.copy(alpha = 0.44f),
        accentGlow = highlight.copy(alpha = if (isDark) 0.36f else 0.24f),
        accentContainer = main.copy(alpha = if (isDark) 0.22f else 0.14f),
        wallpaperHue = theme.wallpaperHue,
        // AMOLED keeps pure black (or white) behind the glass.
        allowWallpaper = theme != ColorTheme.AMOLED,
    )
}

val LocalColorTheme = staticCompositionLocalOf { ColorTheme.PURPLE }

/** How the glass itself looks: blur, tint and highlights. */
enum class GlassStyle(val label: String) {
    CLEAR("Clear"),
    FROSTED("Frosted"),
    TINTED("Tinted"),
    LIQUID("Liquid"),
    SOLID("Solid"),
}

/** Corner roundness, as a fraction of the designed radius. */
enum class CornerStyle(val label: String, val scale: Float) {
    ROUND("Round", 1f),
    SOFT("Soft", 0.55f),
    SHARP("Sharp", 0.15f),
}

fun GlassPalette.styled(glass: GlassStyle, corners: CornerStyle): GlassPalette {
    val styled = when (glass) {
        GlassStyle.FROSTED -> copy(blurRadius = 48.dp)
        GlassStyle.LIQUID -> copy(
            blurRadius = 14.dp,
            specularTopLeft = Color.White,
            specularBottomRight = Color.White.copy(alpha = if (isDark) 0.6f else 1f),
        )
        GlassStyle.SOLID -> copy(
            glassFillPrimary = lerp(backgroundBase, textPrimary, 0.07f),
            glassFillElevated = lerp(backgroundBase, textPrimary, 0.11f),
        )
        else -> this
    }
    return styled.copy(glassStyle = glass, cornerStyle = corners)
}
