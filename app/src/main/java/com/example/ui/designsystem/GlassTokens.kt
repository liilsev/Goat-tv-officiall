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
    glassFillPrimary = Color(0xCC120E1E),
    glassFillElevated = Color(0xDF1B142C),
    glassFillSubtle = Color(0x661C1630),
    glassFillPressed = Color(0x99302450),
    glassBarFill = Color(0xD8110C1C),
    specularTopLeft = Color(0x4DFFFFFF),
    specularBottomRight = Color(0x149B5CFF),
    hairlineBorder = Color(0x28FFFFFF),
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
    scrim = Color(0x9E05030A),
    shadowColor = Color(0xCC000000),
    success = SignalSuccess,
    warning = SignalWarning,
    error = SignalError,
    blurRadius = 24.dp,
)

val LightGlassPalette = GlassPalette(
    isDark = false,
    backgroundBase = PorcelainCanvas,
    glassFillPrimary = Color(0xCCFFFFFF),
    glassFillElevated = Color(0xE8FFFFFF),
    glassFillSubtle = Color(0x88F4EEFF),
    glassFillPressed = Color(0xB8E6DAFF),
    glassBarFill = Color(0xDDFBF9FF),
    specularTopLeft = Color(0xEEFFFFFF),
    specularBottomRight = Color(0x389B5CFF),
    hairlineBorder = Color(0x286D28D9),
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
    scrim = Color(0x66160D2A),
    shadowColor = Color(0x2628144D),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    error = Color(0xFFE11D48),
    blurRadius = 20.dp,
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
