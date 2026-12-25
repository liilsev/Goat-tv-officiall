package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.Alignment
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LocalGlassPalette
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.URLUtil
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoatAddonStoreDialog(onDismiss: () -> Unit, onXpiDownload: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            val radius = 20 * resources.displayMetrics.density
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
            clipToOutline = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = WebChromeClient()
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                val sourceHost = Uri.parse(this.url ?: "").host?.lowercase()
                val downloadUri = runCatching { Uri.parse(url) }.getOrNull()
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val isXpi = fileName.endsWith(".xpi", ignoreCase = true) ||
                    downloadUri?.lastPathSegment?.endsWith(".xpi", ignoreCase = true) == true ||
                    mimeType?.contains("x-xpinstall", ignoreCase = true) == true
                if (sourceHost == "goat-add-on.ai.studio" &&
                    downloadUri?.scheme.equals("https", ignoreCase = true) && isXpi
                ) {
                    onXpiDownload(url)
                } else {
                    android.util.Log.w("GoatAddonStore", "Ignored non-XPI or untrusted-origin download")
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false
            }
            loadUrl("https://goat-add-on.ai.studio")
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        val palette = LocalGlassPalette.current
        val shape = RoundedCornerShape(GlassShapes.SheetTop)
        Surface(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 28.dp),
            shape = shape,
            color = palette.backgroundBase,
            border = BorderStroke(0.8.dp, palette.hairlineBorder)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Goat Add-ons",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassIconButton(Icons.Rounded.Refresh, "Reload", { webView.reload() }, showSurface = true, iconSize = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    LiquidGlassIconButton(Icons.Rounded.Close, "Close", onDismiss, showSurface = true, iconSize = 18.dp)
                }
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                )
            }
        }
    }
}
