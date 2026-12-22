package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.GoatBrowserApp

/**
 * Handles Pause, Resume/Retry, and Cancel action buttons directly from download notifications.
 */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val downloadId = intent?.getLongExtra(BrowserNotifications.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
        if (downloadId <= 0L) return
        val app = context.applicationContext as? GoatBrowserApp ?: return
        val engine = app.downloadEngine

        when (intent?.action) {
            BrowserNotifications.ACTION_PAUSE_DOWNLOAD -> engine.pauseDownload(downloadId)
            BrowserNotifications.ACTION_RESUME_DOWNLOAD -> engine.resumeOrRetry(downloadId)
            BrowserNotifications.ACTION_CANCEL_DOWNLOAD -> engine.cancelDownload(downloadId)
        }
    }
}
