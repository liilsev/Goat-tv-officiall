package com.example

import com.example.ui.components.blurBehind
import com.example.data.BrowserPreferencesState
import androidx.compose.runtime.collectAsState
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.telegram.ReelRelayTelegramClient
import com.example.ui.components.LinkActionsSheet
import com.example.ui.components.findLink
import com.example.ui.components.markClipboardSeen
import com.example.ui.theme.GoatBrowserTheme
import kotlinx.coroutines.launch

/**
 * The bottom pop-up shown over other apps, opened from their Share button or from the
 * "Copied link" quick settings tile.
 */
class QuickLinkActivity : ComponentActivity() {

    private var link by mutableStateOf<String?>(null)
    private var clipboardRead = false
    private var sending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        blurBehind(window)
        val preferences = (application as GoatBrowserApp).preferences
        setContent {
            val prefs by preferences.stateFlow.collectAsState(initial = BrowserPreferencesState())
            GoatBrowserTheme(
                themeMode = prefs.themeMode,
                colorTheme = prefs.colorTheme,
                glassStyle = prefs.glassStyle,
                cornerStyle = prefs.cornerStyle
            ) {
                link?.let { url ->
                    LinkActionsSheet(
                        url = url,
                        onDownload = { openInGoat(url, ACTION_DOWNLOAD) },
                        onStream = { openInGoat(url, ACTION_STREAM) },
                        onSendToBot = { send(url, it) },
                        onDismiss = ::finish
                    )
                }
            }
        }
        if (intent?.action == Intent.ACTION_SEND) {
            show(findLink(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()))
        }
    }

    /** Android only allows reading the clipboard once this window has focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || clipboardRead || intent?.action != ACTION_CLIPBOARD) return
        clipboardRead = true
        val clipboard = getSystemService(ClipboardManager::class.java)
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        markClipboardSeen(this, clipboard)
        show(findLink(text))
    }

    private fun show(found: String?) {
        if (found == null) {
            Toast.makeText(this, "No link found", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            link = found
        }
    }

    private fun openInGoat(url: String, action: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(EXTRA_LINK, url)
                .putExtra(EXTRA_LINK_ACTION, action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    private fun send(url: String, hashtag: String) {
        if (sending) return
        val token = (application as GoatBrowserApp).preferences.getTelegramSession()
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Link Telegram in Goat Browser's Settings first", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        sending = true
        Toast.makeText(this, "Sending…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val message = ReelRelayTelegramClient()
                .sendDownloadLink(token, url, pageUrl = url, contentType = hashtag)
                .fold({ it }, { it.message ?: "Failed to send" })
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    companion object {
        const val ACTION_CLIPBOARD = "com.example.action.COPIED_LINK"
        const val EXTRA_LINK = "goat_link"
        const val EXTRA_LINK_ACTION = "goat_link_action"
        const val ACTION_DOWNLOAD = "download"
        const val ACTION_STREAM = "stream"
    }
}
