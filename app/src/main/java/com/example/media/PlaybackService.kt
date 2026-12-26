package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.browser.MediaCommand
import com.example.browser.Playback

/**
 * Media player notification and lock screen controls. Android draws it in the system media
 * style, using the video thumbnail as its artwork, and keeps the app playing in the background.
 */
class PlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var session: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Music player", NotificationManager.IMPORTANCE_LOW)
        )
        session = MediaSession(this, "GoatPlayer").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = send(MediaCommand.PLAY)
                override fun onPause() = send(MediaCommand.PAUSE)
                override fun onSkipToNext() = send(MediaCommand.NEXT)
                override fun onSkipToPrevious() = send(MediaCommand.PREVIOUS)
                override fun onSeekTo(pos: Long) = send(MediaCommand.SEEK, pos)
                override fun onStop() = send(MediaCommand.STOP)
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A foreground service must post its notification even when it is about to stop.
        render()
        intent?.action?.let { name ->
            runCatching { MediaCommand.valueOf(name) }.getOrNull()?.let { send(it) }
        }
        if (current == null) stopSelf()
        return START_NOT_STICKY
    }

    private fun send(command: MediaCommand, seekMs: Long = 0L) {
        onCommand?.invoke(command, seekMs)
    }

    private fun render() {
        val media = current
        val info = media?.info
        val playing = media?.playing == true
        val duration = media?.position?.durationMs ?: 0L

        session?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, info?.title.orEmpty())
                .putString(MediaMetadata.METADATA_KEY_ARTIST, info?.artist.orEmpty())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, info?.album.orEmpty())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, if (duration > 0) duration else -1L)
                .apply { info?.artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .build()
        )
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
                )
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    media?.position?.positionMs ?: 0L,
                    if (playing) media?.position?.speed ?: 1f else 0f
                )
                .build()
        )

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_goat)
            .setContentTitle(info?.title.orEmpty())
            .setContentText(info?.artist.orEmpty())
            .setSubText(info?.album?.ifBlank { null })
            .setLargeIcon(info?.artwork)
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, "Previous", MediaCommand.PREVIOUS))
            .addAction(
                if (playing) action(android.R.drawable.ic_media_pause, "Pause", MediaCommand.PAUSE)
                else action(android.R.drawable.ic_media_play, "Play", MediaCommand.PLAY)
            )
            .addAction(action(android.R.drawable.ic_media_next, "Next", MediaCommand.NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)

        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "goat:playback")
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        if (playing) lock.acquire(6 * 60 * 60 * 1000L) else if (lock.isHeld) lock.release()
    }

    private fun action(icon: Int, label: String, command: MediaCommand): Notification.Action {
        val intent = PendingIntent.getService(
            this, command.ordinal + 1,
            Intent(this, PlaybackService::class.java).setAction(command.name),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(Icon.createWithResource(this, icon), label, intent).build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()

    override fun onDestroy() {
        instance = null
        session?.release()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "goat_music_player"
        private const val NOTIFICATION_ID = 72001

        private var instance: PlaybackService? = null
        private var current: Playback? = null
        var onCommand: ((MediaCommand, Long) -> Unit)? = null

        private var shownAt = 0L

        /** True when the notification, which moves its own seek bar, already shows this. */
        private fun alreadyShown(old: Playback, new: Playback): Boolean {
            if (old.tabId != new.tabId || old.playing != new.playing || old.info != new.info) return false
            if (old.position.durationMs != new.position.durationMs || old.position.speed != new.position.speed) return false
            val elapsed = android.os.SystemClock.elapsedRealtime() - shownAt
            val expected = old.position.positionMs + if (old.playing) (elapsed * old.position.speed).toLong() else 0L
            return kotlin.math.abs(new.position.positionMs - expected) < 2_000L
        }

        fun show(context: Context, playback: Playback) {
            val running = instance
            // Players report their position several times a second.
            val previous = current
            if (running != null && previous != null && alreadyShown(previous, playback)) return
            shownAt = android.os.SystemClock.elapsedRealtime()
            current = playback
            if (running != null) {
                running.render()
            } else {
                // Android refuses a new foreground service from the background; ignore that case.
                runCatching {
                    ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
                }
            }
        }

        fun stop(context: Context) {
            current = null
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }
}
