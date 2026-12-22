package com.example.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Centralized notification channels and popup (heads-up) alert builder for Goat Browser.
 *
 * Uses separate channels so progress ticks stay silent while download events, media radar
 * discoveries, conversions, and website notifications pop up visibly with sound & vibration.
 */
object BrowserNotifications {

    const val CHANNEL_DOWNLOAD_PROGRESS = "goat_downloads_progress_v2"
    const val CHANNEL_DOWNLOAD_ALERTS = "goat_downloads_alerts_v2"
    const val CHANNEL_MEDIA_ALERTS = "goat_media_alerts_v2"
    const val CHANNEL_SITE_ALERTS = "goat_site_alerts_v2"

    const val EXTRA_OPEN_OVERLAY = "extra_open_overlay"
    const val OVERLAY_DOWNLOADS = "DOWNLOADS"
    const val OVERLAY_MEDIA = "MEDIA"

    const val ACTION_PAUSE_DOWNLOAD = "com.example.goatbrowser.ACTION_PAUSE_DOWNLOAD"
    const val ACTION_RESUME_DOWNLOAD = "com.example.goatbrowser.ACTION_RESUME_DOWNLOAD"
    const val ACTION_CANCEL_DOWNLOAD = "com.example.goatbrowser.ACTION_CANCEL_DOWNLOAD"
    const val EXTRA_DOWNLOAD_ID = "extra_download_id"

    private const val MEDIA_SUMMARY_NOTIF_ID = 71001
    private const val TEST_NOTIF_ID = 79001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val progressChannel = NotificationChannel(
            CHANNEL_DOWNLOAD_PROGRESS,
            "Download Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live progress bar, speed, and controls for active downloads"
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_DOWNLOAD_ALERTS,
            "Download Alerts (Pop-up)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pop-up alerts when downloads start, complete, fail, or finish converting"
            enableVibration(true)
            setShowBadge(true)
        }

        val mediaChannel = NotificationChannel(
            CHANNEL_MEDIA_ALERTS,
            "Media Radar Alerts (Pop-up)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pop-up alerts when videos, audio, streams, or subtitles are detected"
            enableVibration(true)
            setShowBadge(true)
        }

        val siteChannel = NotificationChannel(
            CHANNEL_SITE_ALERTS,
            "Website Notifications (Pop-up)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pop-up notifications sent by websites you allow"
            enableVibration(true)
            setShowBadge(true)
        }

        manager.createNotificationChannels(
            listOf(progressChannel, alertsChannel, mediaChannel, siteChannel)
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun openOverlayPendingIntent(context: Context, overlay: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_OVERLAY, overlay)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun downloadActionPendingIntent(context: Context, action: String, downloadId: Long, requestCode: Int): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyDownloadStarted(context: Context, downloadId: Long, fileName: String, format: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notifId = alertIdFor(downloadId)
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)
        val cancelPi = downloadActionPendingIntent(context, ACTION_CANCEL_DOWNLOAD, downloadId, notifId + 1)

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle("Download started • $format")
            .setContentText(fileName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openDownloads)
            .setAutoCancel(true)
            .addAction(0, "View", openDownloads)
            .addAction(0, "Cancel", cancelPi)
            .build()

        runCatching { manager.notify(notifId, notif) }
    }

    fun notifyDownloadProgress(
        context: Context,
        downloadId: Long,
        fileName: String,
        done: Long,
        total: Long,
        speedBytesPerSec: Long = 0L,
        canPause: Boolean = true,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notifId = progressIdFor(downloadId)
        val progress = if (total > 0L) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
        val sizePart = if (total > 0L) {
            "$progress% • ${MediaFormatHelper.formatBytes(done)} / ${MediaFormatHelper.formatBytes(total)}"
        } else {
            MediaFormatHelper.formatBytes(done)
        }
        val speedPart = if (speedBytesPerSec > 0L) " • ${MediaFormatHelper.formatBytes(speedBytesPerSec)}/s" else ""

        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)
        val pausePi = downloadActionPendingIntent(context, ACTION_PAUSE_DOWNLOAD, downloadId, notifId + 1)
        val cancelPi = downloadActionPendingIntent(context, ACTION_CANCEL_DOWNLOAD, downloadId, notifId + 2)

        val builder = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle(fileName)
            .setContentText("$sizePart$speedPart")
            .setProgress(100, progress, total <= 0L)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openDownloads)

        if (canPause) {
            builder.addAction(0, "Pause", pausePi)
        }
        builder.addAction(0, "Cancel", cancelPi)

        runCatching { manager.notify(notifId, builder.build()) }
    }

    fun notifyDownloadPaused(context: Context, downloadId: Long, fileName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notifId = progressIdFor(downloadId)
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)
        val resumePi = downloadActionPendingIntent(context, ACTION_RESUME_DOWNLOAD, downloadId, notifId + 3)
        val cancelPi = downloadActionPendingIntent(context, ACTION_CANCEL_DOWNLOAD, downloadId, notifId + 2)

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle("Paused • $fileName")
            .setContentText("Tap Resume to continue downloading")
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads)
            .addAction(0, "Resume", resumePi)
            .addAction(0, "Cancel", cancelPi)
            .build()

        runCatching { manager.notify(notifId, notif) }
    }

    fun notifyDownloadCompleted(
        context: Context,
        downloadId: Long,
        fileName: String,
        sizeBytes: Long,
        subtitleLabel: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // Remove ongoing progress notification
        manager.cancel(progressIdFor(downloadId))

        val notifId = alertIdFor(downloadId)
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)
        val detail = subtitleLabel ?: "$fileName • ${MediaFormatHelper.formatBytes(sizeBytes)}"

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle("Download complete")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openDownloads)
            .setAutoCancel(true)
            .addAction(0, "Open Downloads", openDownloads)
            .build()

        runCatching { manager.notify(notifId, notif) }
    }

    fun notifyDownloadFailed(context: Context, downloadId: Long, fileName: String, reason: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(progressIdFor(downloadId))

        val notifId = alertIdFor(downloadId)
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)
        val retryPi = downloadActionPendingIntent(context, ACTION_RESUME_DOWNLOAD, downloadId, notifId + 4)

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle("Download failed • $fileName")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openDownloads)
            .setAutoCancel(true)
            .addAction(0, "Retry", retryPi)
            .addAction(0, "Downloads", openDownloads)
            .build()

        runCatching { manager.notify(notifId, notif) }
    }

    fun cancelDownloadNotifications(context: Context, downloadId: Long) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(progressIdFor(downloadId))
        manager.cancel(alertIdFor(downloadId))
    }

    fun notifyMediaDetected(context: Context, count: Int, summaryLabel: String, host: String) {
        if (!hasNotificationPermission(context) || count <= 0) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openMedia = openOverlayPendingIntent(context, OVERLAY_MEDIA, MEDIA_SUMMARY_NOTIF_ID)
        val title = if (count == 1) "Media detected" else "$count media items detected"
        val body = if (host.isNotBlank()) "$summaryLabel on $host" else summaryLabel

        val notif = NotificationCompat.Builder(context, CHANNEL_MEDIA_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openMedia)
            .setAutoCancel(true)
            .addAction(0, "Open Media Radar", openMedia)
            .build()

        runCatching { manager.notify(MEDIA_SUMMARY_NOTIF_ID, notif) }
    }

    fun notifyConversionComplete(context: Context, title: String, fileName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notifId = (System.currentTimeMillis() and 0x7FFF).toInt() + 50000
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, notifId)

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle(title)
            .setContentText(fileName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openDownloads)
            .setAutoCancel(true)
            .addAction(0, "Open Downloads", openDownloads)
            .build()

        runCatching { manager.notify(notifId, notif) }
    }

    fun sendTestPopupNotification(context: Context) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openDownloads = openOverlayPendingIntent(context, OVERLAY_DOWNLOADS, TEST_NOTIF_ID)
        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_ALERTS)
            .setSmallIcon(R.drawable.goat_emblem_icon)
            .setContentTitle("Goat Browser notifications active")
            .setContentText("Pop-up alerts for downloads & websites are ready.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openDownloads)
            .setAutoCancel(true)
            .addAction(0, "View Downloads", openDownloads)
            .build()
        runCatching { manager.notify(TEST_NOTIF_ID, notif) }
    }

    private fun progressIdFor(downloadId: Long): Int = 20000 + (downloadId.toInt() and 0x1FFF)
    private fun alertIdFor(downloadId: Long): Int = 30000 + (downloadId.toInt() and 0x1FFF)
}
