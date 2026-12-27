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
    private val fixedAccent: Color,
    private val fixedBright: Color,
    private val fixedDarkBase: Color,
    private val fixedLightBase: Color,
    private val fixedHue: Float,
    /** Pure white, strongly blurred glass; always light. */
    val whiteGlass: Boolean = false,
) {
    /** The phone's own theme color (Android 12 and up). */
    /** Colors taken from the wallpaper; switched on by its own option, not picked from the list. */
    WALLPAPER("Wallpaper", Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFF0B0E13), Color(0xFFF5F7FA), 0f),
    SYSTEM("System", Color(0xFF8B5CF6), Color(0xFFB98CFF), Color(0xFF0A0812), Color(0xFFF7F4FC), 0f),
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
    COBALT("Cobalt", Color(0xFF103EC6), Color(0xFF426EF0), Color(0xFF060911), Color(0xFFF2F5FD), -37f),
    AZURE("Azure", Color(0xFF067EE0), Color(0xFF47AAFA), Color(0xFF060C11), Color(0xFFF2F8FD), -55f),
    TURQUOISE("Turquoise", Color(0xFF18AA9B), Color(0xFF3BE3D2), Color(0xFF061110), Color(0xFFF2FDFC), -88f),
    AQUA("Aqua", Color(0xFF0AA9C2), Color(0xFF34DBF4), Color(0xFF060F11), Color(0xFFF2FBFD), -74f),
    JADE("Jade", Color(0xFF209766), Color(0xFF3DD696), Color(0xFF06110C), Color(0xFFF2FCF8), -107f),
    FOREST("Forest", Color(0xFF227733), Color(0xFF37BE52), Color(0xFF061108), Color(0xFFF3FCF5), -130f),
    OLIVE("Olive", Color(0xFF6F8321), Color(0xFFADCC33), Color(0xFF0F1106), Color(0xFFFAFCF3), 170f),
    CHARTREUSE("Chartreuse", Color(0xFF66AE13), Color(0xFF95E935), Color(0xFF0C1106), Color(0xFFF8FDF2), -174f),
    AMBER("Amber", Color(0xFFDB8D06), Color(0xFFFAB742), Color(0xFF110D06), Color(0xFFFDF9F2), 136f),
    HONEY("Honey", Color(0xFFC19915), Color(0xFFEBC547), Color(0xFF110E06), Color(0xFFFDFAF2), 144f),
    TANGERINE("Tangerine", Color(0xFFF97306), Color(0xFFFBA660), Color(0xFF110B06), Color(0xFFFDF7F2), 125f),
    COPPER("Copper", Color(0xFFB95827), Color(0xFFDD895F), Color(0xFF110A06), Color(0xFFFCF6F2), 118f),
    RUST("Rust", Color(0xFFAA3518), Color(0xFFE35C3B), Color(0xFF110806), Color(0xFFFDF4F2), 110f),
    RUBY("Ruby", Color(0xFFC11532), Color(0xFFEB4763), Color(0xFF110608), Color(0xFFFDF2F4), 88f),
    CHERRY("Cherry", Color(0xFFF20D1C), Color(0xFFF7646E), Color(0xFF110607), Color(0xFFFDF2F3), 94f),
    WINE("Wine", Color(0xFF93254D), Color(0xFFD04377), Color(0xFF11060A), Color(0xFFFCF3F6), 76f),
    RASPBERRY("Raspberry", Color(0xFFC91D78), Color(0xFFE75AA5), Color(0xFF11060C), Color(0xFFFDF2F8), 66f),
    FUCHSIA("Fuchsia", Color(0xFFE212C7), Color(0xFFF25FDE), Color(0xFF11060F), Color(0xFFFDF2FB), 46f),
    ORCHID("Orchid", Color(0xFFBA3BCE), Color(0xFFD485E0), Color(0xFF0F0611), Color(0xFFFBF3FC), 30f),
    GRAPE("Grape", Color(0xFF8529C2), Color(0xFFAF68DF), Color(0xFF0D0611), Color(0xFFF8F2FC), 14f),
    VIOLET("Violet", Color(0xFF743DF5), Color(0xFFB394F9), Color(0xFF090611), Color(0xFFF5F2FD), -4f),
    LAVENDER("Lavender", Color(0xFF6954D4), Color(0xFFA99DE7), Color(0xFF080611), Color(0xFFF4F3FC), -12f),
    MIDNIGHT("Midnight", Color(0xFF2E3D9E), Color(0xFF5969CF), Color(0xFF060811), Color(0xFFF3F4FC), -30f),
    GRAPHITE("Graphite", Color(0xFF596169), Color(0xFF868F98), Color(0xFF0B0B0C), Color(0xFFF7F7F8), -52f),
    IVORY("Ivory", Color(0xFFAD871F), Color(0xFFDFB749), Color(0xFF110E06), Color(0xFFFEFDFB), 142f, true),
    COTTON("Cotton", Color(0xFF466CB9), Color(0xFF89A1D2), Color(0xFF060A11), Color(0xFFFBFCFE), -42f, true),
    OPAL("Opal", Color(0xFF279B97), Color(0xFF4BD2CE), Color(0xFF061110), Color(0xFFFBFEFE), -84f, true),
    CLOUD("Cloud", Color(0xFF2280BF), Color(0xFF5AACE2), Color(0xFF060D11), Color(0xFFFBFDFE), -58f, true),
    BLUSH("Blush", Color(0xFFDD3C67), Color(0xFFEA8AA4), Color(0xFF110609), Color(0xFFFEFBFC), 82f, true),
    HONEYDEW("Honeydew", Color(0xFF3D962C), Color(0xFF66CD51), Color(0xFF081106), Color(0xFFFCFEFB), -152f, true),;

    val accent: Color get() = when (this) {
        SYSTEM -> SystemColors.accent ?: fixedAccent
        WALLPAPER -> WallpaperTheme.accent
        else -> fixedAccent
    }
    val bright: Color get() = when (this) {
        SYSTEM -> SystemColors.bright ?: fixedBright
        WALLPAPER -> WallpaperTheme.bright
        else -> fixedBright
    }
    val darkBase: Color get() = when (this) {
        SYSTEM -> SystemColors.darkBase ?: fixedDarkBase
        WALLPAPER -> WallpaperTheme.darkBase
        else -> fixedDarkBase
    }
    val lightBase: Color get() = when (this) {
        SYSTEM -> SystemColors.lightBase ?: fixedLightBase
        WALLPAPER -> WallpaperTheme.lightBase
        else -> fixedLightBase
    }
    val wallpaperHue: Float get() = if (this == SYSTEM) SystemColors.hue else fixedHue
}

/** The colors Android derived from the phone's wallpaper or chosen theme. */
object SystemColors {
    var accent: Color? = null
        private set
    var bright: Color? = null
        private set
    var darkBase: Color? = null
        private set
    var lightBase: Color? = null
        private set
    var hue: Float = 0f
        private set

    fun load(context: android.content.Context) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        val main = context.getColor(android.R.color.system_accent1_600)
        accent = Color(main)
        bright = Color(context.getColor(android.R.color.system_accent1_300))
        darkBase = Color(context.getColor(android.R.color.system_neutral1_900))
        lightBase = Color(context.getColor(android.R.color.system_neutral1_10))
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(main, hsv)
        // The classic wallpaper is purple (262 degrees).
        hue = (hsv[0] - 262f + 540f) % 360f - 180f
    }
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
enum class GlassStyle(
    val label: String,
    /** Blur radius in dp; 0 keeps the theme's own. */
    val blur: Int,
    val fillScale: Float,
    val fillAdd: Float,
    val whiteDark: Float,
    val whiteLight: Float,
    val blackDark: Float,
    val blackLight: Float,
    val accentMix: Float,
    val sheenDark: Float,
    val sheenLight: Float,
    val borderScale: Float,
    /** The same style on web pages. */
    val siteFill: Float,
    val siteBlur: Int,
) {
    CLEAR("Clear", 0, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0.08f, 0.22f, 1f, 0.42f, 22),
    FROSTED("Frosted", 48, 1f, 0.12f, 0.14f, 0.3f, 0f, 0f, 0f, 0.08f, 0.22f, 1f, 0.62f, 40),
    TINTED("Tinted", 0, 1f, 0.1f, 0f, 0f, 0f, 0f, 0.45f, 0.08f, 0.22f, 1f, 0.5f, 24),
    LIQUID("Liquid", 14, 0.6f, 0f, 0f, 0f, 0f, 0f, 0f, 0.22f, 0.5f, 1.8f, 0.28f, 14),
    SOLID("Solid", 0, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 0),
    CRYSTAL("Crystal", 8, 0.4f, 0f, 0f, 0f, 0f, 0f, 0f, 0.18f, 0.45f, 1.4f, 0.2f, 8),
    MIST("Mist", 64, 1f, 0.08f, 0.08f, 0.2f, 0f, 0f, 0f, 0.08f, 0.2f, 1f, 0.56f, 52),
    ICE("Ice", 36, 1f, 0.06f, 0.22f, 0.45f, 0f, 0f, 0f, 0.16f, 0.35f, 1.4f, 0.52f, 30),
    MILK("Milk", 56, 1f, 0.22f, 0.35f, 0.6f, 0f, 0f, 0f, 0.08f, 0.2f, 1f, 0.76f, 44),
    SMOKE("Smoke", 30, 1f, 0.12f, 0f, 0f, 0.4f, 0.08f, 0f, 0.05f, 0.12f, 1f, 0.6f, 28),
    CANDY("Candy", 24, 1f, 0.08f, 0f, 0f, 0f, 0f, 0.28f, 0.2f, 0.45f, 1.6f, 0.46f, 22),
    NEON("Neon", 20, 0.8f, 0f, 0f, 0f, 0f, 0f, 0.12f, 0.08f, 0.2f, 2.4f, 0.34f, 18),
    AURORA("Aurora", 40, 1f, 0.06f, 0f, 0f, 0f, 0f, 0.22f, 0.18f, 0.35f, 1.2f, 0.4f, 36),
    VELVET("Velvet", 30, 1f, 0.2f, 0f, 0f, 0.2f, 0f, 0f, 0.03f, 0.1f, 1f, 0.7f, 26),
    OUTLINE("Outline", 10, 0.15f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 2.2f, 0.14f, 10),
    DEEP("Deep", 60, 1f, 0.1f, 0f, 0f, 0.3f, 0.05f, 0f, 0.1f, 0.2f, 1f, 0.66f, 48),
    PRISM("Prism", 20, 0.7f, 0f, 0f, 0f, 0f, 0f, 0.08f, 0.3f, 0.6f, 2f, 0.32f, 20),
}

/** Corner roundness, as a fraction of the designed radius. */
enum class CornerStyle(val label: String, val scale: Float) {
    ROUND("Round", 1f),
    SOFT("Soft", 0.55f),
    SHARP("Sharp", 0.15f),
}

fun GlassPalette.styled(glass: GlassStyle, corners: CornerStyle): GlassPalette {
    var styled = if (glass.blur > 0) copy(blurRadius = glass.blur.dp) else this
    if (glass == GlassStyle.LIQUID || glass == GlassStyle.CRYSTAL || glass == GlassStyle.PRISM) {
        styled = styled.copy(
            specularTopLeft = Color.White,
            specularBottomRight = Color.White.copy(alpha = if (isDark) 0.6f else 1f),
        )
    }
    if (glass == GlassStyle.NEON) {
        styled = styled.copy(specularTopLeft = accentBright, specularBottomRight = accentBright)
    }
    if (glass == GlassStyle.SOLID) {
        styled = styled.copy(
            glassFillPrimary = lerp(backgroundBase, textPrimary, 0.07f),
            glassFillElevated = lerp(backgroundBase, textPrimary, 0.11f),
        )
    }
    return styled.copy(glassStyle = glass, cornerStyle = corners)
}
