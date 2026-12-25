package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow

/** Links Goat copies itself carry this label and are not asked about. */
private const val OWN_LABEL = "Goat Browser"
private const val RECENT_MS = 10 * 60 * 1000L
private val LINK = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

/**
 * Asks what to do with a newly copied link. Android only lets the app on screen read the
 * clipboard, so links copied elsewhere are noticed when Goat is opened again.
 */
@Composable
fun CopiedLinkPrompt(
    onDownload: (String) -> Unit,
    onStream: (String) -> Unit,
    onSendToBot: (String) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var link by remember { mutableStateOf<String?>(null) }

    DisposableEffect(view) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        fun check() {
            if (view.hasWindowFocus()) newCopiedLink(context, clipboard)?.let { link = it }
        }
        val onFocus = ViewTreeObserver.OnWindowFocusChangeListener { focused -> if (focused) check() }
        val onCopy = ClipboardManager.OnPrimaryClipChangedListener { check() }
        view.viewTreeObserver.addOnWindowFocusChangeListener(onFocus)
        clipboard.addPrimaryClipChangedListener(onCopy)
        check()
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(onFocus)
            clipboard.removePrimaryClipChangedListener(onCopy)
        }
    }

    val current = link ?: return
    fun choose(action: (String) -> Unit) {
        link = null
        action(current)
    }
    AlertDialog(
        onDismissRequest = { link = null },
        title = { Text("Link copied") },
        text = {
            Column {
                Text(current, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Button(onClick = { choose(onDownload) }, modifier = Modifier.fillMaxWidth()) { Text("Download") }
                Button(onClick = { choose(onStream) }, modifier = Modifier.fillMaxWidth()) { Text("Stream") }
                Button(onClick = { choose(onSendToBot) }, modifier = Modifier.fillMaxWidth()) { Text("Send to ReelRelay bot") }
            }
        },
        confirmButton = { TextButton(onClick = { link = null }) { Text("Not now") } }
    )
}

/** The link in the clipboard, once per copy. */
private fun newCopiedLink(context: Context, clipboard: ClipboardManager): String? = runCatching {
    // The description can be read without Android's "pasted from clipboard" notice.
    val description = clipboard.primaryClipDescription ?: return@runCatching null
    if (description.label == OWN_LABEL) return@runCatching null
    val copiedAt = description.timestamp
    val seen = context.getSharedPreferences("copied_link", Context.MODE_PRIVATE)
    if (copiedAt == seen.getLong("seen", -1L)) return@runCatching null
    if (System.currentTimeMillis() - copiedAt > RECENT_MS) return@runCatching null
    if (!description.hasMimeType("text/*")) return@runCatching null
    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: return@runCatching null
    seen.edit().putLong("seen", copiedAt).apply()
    LINK.find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']')
}.getOrNull()
