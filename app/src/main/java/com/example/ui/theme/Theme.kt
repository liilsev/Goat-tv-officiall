package com.example.ui.theme

import com.example.ui.designsystem.styled
import com.example.ui.designsystem.CornerStyle
import com.example.ui.designsystem.GlassStyle
import com.example.ui.designsystem.themed
import com.example.ui.designsystem.LocalColorTheme
import com.example.ui.designsystem.ColorTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.example.ui.designsystem.DarkGlassPalette
import com.example.ui.designsystem.LightGlassPalette
import com.example.ui.designsystem.LocalGlassPalette
import com.example.ui.designsystem.ThemeMode

private val GoatDarkColorScheme = darkColorScheme(
    primary = ElectricPurple,
    onPrimary = Color.White,
    primaryContainer = ElectricPurpleDeep,
    onPrimaryContainer = AmethystMist,
    secondary = ElectricPurpleBright,
    onSecondary = ObsidianVoid,
    secondaryContainer = ObsidianSurface,
    onSecondaryContainer = ObsidianTextPrimary,
    background = ObsidianVoid,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianBase,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    error = SignalError,
    onError = Color.Black,
    outline = Color(0x3DFFFFFF)
)

private val GoatLightColorScheme = lightColorScheme(
    primary = ElectricPurpleDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = PorcelainTextPrimary,
    secondary = ElectricPurple,
    onSecondary = Color.White,
    secondaryContainer = PorcelainBase,
    onSecondaryContainer = PorcelainTextPrimary,
    background = PorcelainCanvas,
    onBackground = PorcelainTextPrimary,
    surface = PorcelainElevated,
    onSurface = PorcelainTextPrimary,
    surfaceVariant = PorcelainBase,
    onSurfaceVariant = PorcelainTextSecondary,
    error = Color(0xFFE11D48),
    onError = Color.White,
    outline = Color(0x336D28D9)
)

@Composable
fun GoatBrowserTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorTheme: ColorTheme = ColorTheme.SYSTEM,
    glassStyle: GlassStyle = GlassStyle.CLEAR,
    cornerStyle: CornerStyle = CornerStyle.ROUND,
    backgroundColor: Color? = null,
    @Suppress("UNUSED_PARAMETER") wallpaperAccent: Color? = null,
    content: @Composable () -> Unit
) {
    com.example.ui.designsystem.SystemColors.load(androidx.compose.ui.platform.LocalContext.current)
    // White glass themes are always light.
    val useDark = if (backgroundColor != null) {
        backgroundColor.luminance() < 0.4f
    } else !colorTheme.whiteGlass && when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val glassPalette = (if (useDark) DarkGlassPalette else LightGlassPalette).themed(colorTheme)
        .styled(glassStyle, cornerStyle)
    val colorScheme = (if (useDark) GoatDarkColorScheme else GoatLightColorScheme).copy(
        primary = glassPalette.accent,
        secondary = glassPalette.accentBright,
        background = glassPalette.backgroundBase,
    )

    CompositionLocalProvider(
        LocalGlassPalette provides glassPalette,
        LocalColorTheme provides colorTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GoatTypography,
            content = content
        )
    }
}
