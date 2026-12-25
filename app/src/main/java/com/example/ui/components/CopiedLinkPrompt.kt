package com.example.ui.components

import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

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
    onSendToBot: (url: String, hashtag: String) -> Unit,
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
    Dialog(onDismissRequest = { link = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.let { blurBehind(it) } }
        LinkActionsSheet(
            url = current,
            onDownload = { choose(onDownload) },
            onStream = { choose(onStream) },
            onSendToBot = { hashtag -> choose { onSendToBot(it, hashtag) } },
            onDismiss = { link = null }
        )
    }
}

fun findLink(text: String): String? =
    LINK.find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']')

private fun seenStore(context: Context) = context.getSharedPreferences("copied_link", Context.MODE_PRIVATE)

/** Stops Goat asking again about a copy the quick settings tile already handled. */
fun markClipboardSeen(context: Context, clipboard: ClipboardManager) {
    val copiedAt = clipboard.primaryClipDescription?.timestamp ?: return
    seenStore(context).edit().putLong("seen", copiedAt).apply()
}

/** The link in the clipboard, once per copy. */
private fun newCopiedLink(context: Context, clipboard: ClipboardManager): String? = runCatching {
    // The description can be read without Android's "pasted from clipboard" notice.
    val description = clipboard.primaryClipDescription ?: return@runCatching null
    if (description.label == OWN_LABEL) return@runCatching null
    val copiedAt = description.timestamp
    val seen = seenStore(context)
    if (copiedAt == seen.getLong("seen", -1L)) return@runCatching null
    if (System.currentTimeMillis() - copiedAt > RECENT_MS) return@runCatching null
    if (!description.hasMimeType("text/*")) return@runCatching null
    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: return@runCatching null
    seen.edit().putLong("seen", copiedAt).apply()
    findLink(text)
}.getOrNull()
