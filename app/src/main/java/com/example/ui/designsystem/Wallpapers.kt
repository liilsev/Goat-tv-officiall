package com.example.ui.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.File

/**
 * Backgrounds for the home page and, when asked, websites. Drawn art has a dark and a light
 * picture; photos have one (see walls/CREDITS.txt).
 */
enum class Wallpaper(val label: String, val isPhoto: Boolean = false) {
    CLASSIC("Classic"),
    /** The user's own picture, copied into the app. */
    CUSTOM("My photo"),
    /** One plain color chosen by the user; it has no picture files. */
    COLOR("Color"),
    GOAT_DUSK("Dusk", true),
    GOAT_GALAXY("Galaxy", true),
    GOAT_MOON("Moon", true),
    GOAT_NEON("Neon", true),
    GOAT_DAWN("Dawn", true),
    GOAT_IBEX("Ibex", true),
    GOAT_BEARD("Beard", true),
    GOAT_PIXEL("Pixel", true),
    GOAT_LOGO("Logo", true),
    PHOTO_PEAKS("Peaks", true),
    PHOTO_VALLEY("Valley", true),
    PHOTO_SUMMIT("Summit", true),
    PHOTO_DOLOMITES("Dolomites", true),
    PHOTO_CANYON("Canyon", true),
    PHOTO_PIER("Pier", true),
    PHOTO_SHORE("Shore", true),
    PHOTO_DUNES("Dunes", true),
    PHOTO_FERN("Fern", true),
    PHOTO_BLOOM("Bloom", true),
    PHOTO_PETALS("Petals", true),
    PHOTO_TOWER("Tower", true),
    AURORA("Aurora"),
    NEBULA("Nebula"),
    OCEAN("Ocean"),
    SUNSET("Sunset"),
    FOREST("Forest"),
    ROSE("Rose"),
    SAND("Sand"),
    MONO("Mono");

    /** Name used by the files, shared with the website glass extension. */
    val id: String get() = name.lowercase()

    val isGoat: Boolean get() = name.startsWith("GOAT_")

    fun load(context: Context, dark: Boolean, sample: Int = 1): ImageBitmap? = runCatching {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        if (this == CUSTOM) {
            BitmapFactory.decodeFile(customFile(context).path, options)?.asImageBitmap()
        } else {
            val suffix = if (isPhoto) "" else if (dark) "_dark" else "_light"
            context.assets.open("site_glass/walls/$id$suffix.jpg").use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }?.asImageBitmap()
        }
    }.getOrNull()

    companion object {
        fun customFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

        /** Copies the picked picture, shrunk to screen size. Returns false if it cannot be read. */
        fun saveCustom(context: Context, uri: Uri): Boolean = runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // Also turns camera pictures the right way up.
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val scale = 1920f / maxOf(info.size.width, info.size.height)
                    if (scale < 1f) {
                        decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1920) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }!!
            }
            customFile(context).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        }.getOrDefault(false)

        /** Websites cannot read the app's files, so the picture travels to them as text. */
        fun customDataUrl(context: Context): String = runCatching {
            "data:image/jpeg;base64," + Base64.encodeToString(customFile(context).readBytes(), Base64.NO_WRAP)
        }.getOrDefault("")
    }
}

@Composable
fun rememberWallpaper(wallpaper: Wallpaper, dark: Boolean, sample: Int = 1): ImageBitmap? {
    val context = LocalContext.current
    val version = LocalWallpaperVersion.current
    return remember(wallpaper, dark, sample, version) { wallpaper.load(context, dark, sample) }
}

val LocalWallpaper = staticCompositionLocalOf { Wallpaper.CLASSIC }

/** Changes when the user picks another picture of their own. */
val LocalWallpaperVersion = staticCompositionLocalOf { 0L }

/** The color used when the wallpaper is [Wallpaper.COLOR]. */
val LocalWallpaperColor = staticCompositionLocalOf { Color(DEFAULT_WALLPAPER_COLOR) }

const val DEFAULT_WALLPAPER_COLOR = 0xFF1E3A5F.toInt()
