package com.example.browser

import android.graphics.Bitmap
import android.view.TextureView
import android.view.View
import android.view.ViewGroup

/** The page colors touching the status bar and the bottom bar (ARGB). */
data class PageColors(val top: Int, val bottom: Int)

/** Reads the page edges from a tiny copy of the web view, so it is cheap to repeat. */
fun samplePageColors(view: View): PageColors? {
    val texture = findTexture(view) ?: return null
    if (!texture.isAvailable || texture.width == 0 || texture.height == 0) return null
    val bitmap: Bitmap = texture.getBitmap(24, 160) ?: return null
    val colors = PageColors(dominant(bitmap, 0), dominant(bitmap, bitmap.height - 1))
    bitmap.recycle()
    // Fully transparent means nothing has been painted yet.
    return colors.takeIf { it.top ushr 24 != 0 && it.bottom ushr 24 != 0 }
}

/** Most common color in one row, so a logo or button does not tint the whole bar. */
private fun dominant(bitmap: Bitmap, y: Int): Int =
    (0 until bitmap.width)
        .map { bitmap.getPixel(it, y) }
        .groupBy { it and 0x00F0F0F0 }
        .maxByOrNull { it.value.size }!!
        .value.first()

private fun findTexture(view: View): TextureView? {
    if (view is TextureView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) findTexture(view.getChildAt(i))?.let { return it }
    }
    return null
}
