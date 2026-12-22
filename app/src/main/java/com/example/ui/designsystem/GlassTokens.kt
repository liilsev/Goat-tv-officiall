package com.example.ui.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
