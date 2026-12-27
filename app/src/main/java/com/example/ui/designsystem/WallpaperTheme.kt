package com.example.ui.designsystem

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb

/** Theme colors, and dark or light, read from the chosen wallpaper. */
object WallpaperTheme {
    var accent = Color(0xFF64748B)
        private set
    var bright = Color(0xFF94A3B8)
        private set
    var darkBase = Color(0xFF0B0E13)
        private set
    var lightBase = Color(0xFFF5F7FA)
        private set

    /** Null when the wallpaper has both a dark and a light picture, so the user's choice stays. */
    var dark: Boolean? = null
        private set

    fun update(context: Context, wallpaper: Wallpaper, color: Color) {
        val hsv = FloatArray(3)
        if (wallpaper == Wallpaper.COLOR) {
            android.graphics.Color.colorToHSV(color.toArgb(), hsv)
            apply(hsv[0], if (hsv[1] < 0.12f) 0f else 1f)
            dark = luminance(color.toArgb()) < 0.45f
            return
        }
        val fixed = wallpaper.isPhoto || wallpaper == Wallpaper.CUSTOM
        val picture: Bitmap = wallpaper.load(context, dark = true, sample = 8)?.asAndroidBitmap() ?: return
        // The most common strong color wins; grey pictures give a grey theme.
        val weights = FloatArray(36)
        var light = 0f
        var count = 0
        for (y in 0 until picture.height step 3) {
            for (x in 0 until picture.width step 3) {
                val pixel = picture.getPixel(x, y)
                light += luminance(pixel)
                count++
                android.graphics.Color.colorToHSV(pixel, hsv)
                if (hsv[1] > 0.25f && hsv[2] > 0.2f) weights[(hsv[0] / 10f).toInt() % 36] += hsv[1] * hsv[2]
            }
        }
        if (count == 0) return
        val best = weights.indices.maxByOrNull { weights[it] } ?: 0
        apply(best * 10f + 5f, if (weights[best] > count * 0.01f) 1f else 0f)
        dark = if (fixed) light / count < 0.45f else null
    }

    private fun luminance(pixel: Int): Float =
        (0.2126f * android.graphics.Color.red(pixel) +
            0.7152f * android.graphics.Color.green(pixel) +
            0.0722f * android.graphics.Color.blue(pixel)) / 255f

    private fun apply(hue: Float, strength: Float) {
        accent = Color.hsl(hue, 0.12f + 0.6f * strength, 0.45f)
        bright = Color.hsl(hue, 0.15f + 0.65f * strength, 0.70f)
        darkBase = Color.hsl(hue, 0.35f * strength, 0.05f)
        lightBase = Color.hsl(hue, 0.55f * strength, 0.97f)
    }
}
