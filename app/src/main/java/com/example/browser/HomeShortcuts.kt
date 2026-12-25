package com.example.browser

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.WebAppActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Pins websites to the phone's home screen, as a browser shortcut or as a full-screen web app. */
object HomeShortcuts {

    private const val SIZE = 432
    private const val MAX_ICON_BYTES = 4 * 1024 * 1024

    /** Returns false when the launcher cannot pin shortcuts. Android shows its own confirm dialog. */
    suspend fun add(context: Context, pageUrl: String, title: String, manifest: JSONObject?, asApp: Boolean): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val host = Uri.parse(pageUrl).host?.removePrefix("www.") ?: pageUrl
        val name = listOf(
            manifest?.optString("short_name"),
            manifest?.optString("name"),
            title,
        ).firstOrNull { !it.isNullOrBlank() } ?: host
        val url = if (asApp) {
            manifest?.optString("start_url")?.takeIf { it.startsWith("http") } ?: pageUrl
        } else {
            pageUrl
        }
        val icon = withContext(Dispatchers.IO) { loadIcon(pageUrl, manifest) ?: letterIcon(name) }
        val target = if (asApp) WebAppActivity::class.java else MainActivity::class.java
        val intent = Intent(context, target)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(url))
        if (asApp) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
        val shortcut = ShortcutInfoCompat.Builder(context, (if (asApp) "app:" else "web:") + url)
            .setShortLabel(name.take(40))
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon))
            .setIntent(intent)
            .build()
        return runCatching { ShortcutManagerCompat.requestPinShortcut(context, shortcut, null) }.getOrDefault(false)
    }

    /** The manifest's largest icon, then the usual places sites keep one. */
    private fun loadIcon(pageUrl: String, manifest: JSONObject?): Bitmap? {
        val candidates = mutableListOf<Pair<String, Boolean>>()
        val icons = manifest?.optJSONArray("icons")
        if (icons != null) {
            (0 until icons.length())
                .mapNotNull { icons.optJSONObject(it) }
                .filterNot { it.optString("src").substringBefore('?').endsWith(".svg") }
                .sortedByDescending { largestSize(it.opt("sizes")?.toString().orEmpty()) }
                .forEach { candidates.add(it.optString("src") to it.opt("purpose")?.toString().orEmpty().contains("maskable")) }
        }
        candidates.add("/apple-touch-icon.png" to false)
        candidates.add("/favicon.ico" to false)
        for ((source, maskable) in candidates) {
            val bitmap = runCatching { download(URL(URL(pageUrl), source)) }.getOrNull() ?: continue
            return adaptive(bitmap, maskable)
        }
        return null
    }

    private fun largestSize(sizes: String): Int =
        Regex("(\\d+)[xX]\\d+").findAll(sizes).maxOfOrNull { it.groupValues[1].toInt() } ?: 0

    private fun download(url: URL): Bitmap? {
        if (url.protocol != "http" && url.protocol != "https") return null
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        return try {
            if (connection.responseCode != 200 || connection.contentLength > MAX_ICON_BYTES) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            connection.disconnect()
        }
    }

    /** Android crops the outer part of an adaptive icon, so normal icons get a white margin. */
    private fun adaptive(source: Bitmap, maskable: Boolean): Bitmap {
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        val side = if (maskable) SIZE.toFloat() else SIZE * 0.6f
        val start = (SIZE - side) / 2
        canvas.drawBitmap(source, null, RectF(start, start, start + side, start + side), Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }

    private fun letterIcon(name: String): Bitmap {
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.parseColor("#4C2A9A"))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = SIZE * 0.4f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val letter = name.trim().take(1).uppercase()
        canvas.drawText(letter, SIZE / 2f, SIZE / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        return result
    }
}
