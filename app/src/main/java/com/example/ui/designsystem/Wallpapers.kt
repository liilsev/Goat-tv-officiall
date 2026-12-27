package com.example.ui.designsystem

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

/** Backgrounds for the home page and, when asked, websites. Each has a dark and a light picture. */
enum class Wallpaper(val label: String) {
    CLASSIC("Classic"),
    AURORA("Aurora"),
    NEBULA("Nebula"),
    OCEAN("Ocean"),
    SUNSET("Sunset"),
    FOREST("Forest"),
    ROSE("Rose"),
    SAND("Sand"),
    MONO("Mono"),
    /** One plain color chosen by the user; it has no picture files. */
    COLOR("Color");

    /** Name used by the files, shared with the website glass extension. */
    val id: String get() = name.lowercase()

    fun load(context: Context, dark: Boolean, sample: Int = 1): ImageBitmap? = runCatching {
        val file = "site_glass/walls/${id}_${if (dark) "dark" else "light"}.jpg"
        context.assets.open(file).use { stream ->
            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }?.asImageBitmap()
    }.getOrNull()
}

@Composable
fun rememberWallpaper(wallpaper: Wallpaper, dark: Boolean, sample: Int = 1): ImageBitmap? {
    val context = LocalContext.current
    return remember(wallpaper, dark, sample) { wallpaper.load(context, dark, sample) }
}

val LocalWallpaper = staticCompositionLocalOf { Wallpaper.CLASSIC }

/** The color used when the wallpaper is [Wallpaper.COLOR]. */
val LocalWallpaperColor = staticCompositionLocalOf { Color(DEFAULT_WALLPAPER_COLOR) }

const val DEFAULT_WALLPAPER_COLOR = 0xFF1E3A5F.toInt()
