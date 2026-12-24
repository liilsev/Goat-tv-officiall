package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.URLUtil
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
        Surface(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 28.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Goat Add-ons", style = MaterialTheme.typography.titleLarge)
                    Row {
                        TextButton(onClick = { webView.reload() }) { Text("Reload") }
                        TextButton(onClick = onDismiss) { Text("Close") }
                    }
                }
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}
