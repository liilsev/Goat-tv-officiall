package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.browser.InlinePlayerState
import com.example.media.MediaCategory
import com.example.media.StreamHeaderMode
import com.example.media.StreamPreviewHelper
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LocalGlassPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Gecko-backed in-page player. The ExoPlayer session is retained across Compose detaches
 * (tab changes / temporary UI removal), so reattaching never starts the media from zero.
 */
private object InlinePlayerSession {
    private var cacheKey: String? = null
    private var cachedPlayer: androidx.media3.exoplayer.ExoPlayer? = null
    var resumeOnAttach: Boolean = false

    fun stop() {
        resumeOnAttach = false
        cachedPlayer?.pause()
    }

    fun obtain(
        context: Context,
        key: String,
        create: () -> androidx.media3.exoplayer.ExoPlayer
    ): androidx.media3.exoplayer.ExoPlayer {
        if (cacheKey != key || cachedPlayer == null) {
            val previous = cachedPlayer
            val position = previous?.currentPosition ?: 0L
            val shouldResume = previous?.playWhenReady ?: true
            previous?.release()
            cachedPlayer = create().also { player ->
                if (position > 0L) player.seekTo(position)
                player.playWhenReady = shouldResume
            }
            cacheKey = key
            resumeOnAttach = shouldResume
        }
        return cachedPlayer!!
    }
}

@OptIn(UnstableApi::class)
@Composable
fun InlineAppVideoPlayer(
    state: InlinePlayerState,
    containerSize: IntSize,
    isPrivate: Boolean,
    onExpand: (InlinePlayerState) -> Unit,
    onDownload: (url: String, title: String, category: MediaCategory, formatLabel: String, pageUrl: String) -> Unit,
    onSendToTelegram: (url: String, title: String, formatLabel: String, pageUrl: String) -> Unit,
    onRestoreSitePlayer: () -> Unit,
) {
    if (containerSize.width <= 0 || containerSize.height <= 0) return

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    val widthPx = (state.widthRatio * containerSize.width).roundToInt().coerceIn(minOf(180, containerSize.width), containerSize.width)
    val heightPx = (state.heightRatio * containerSize.height).roundToInt().coerceIn(minOf(120, containerSize.height), containerSize.height)
    val offsetX = (state.leftRatio * containerSize.width).roundToInt().coerceIn(0, (containerSize.width - widthPx).coerceAtLeast(0))
    val offsetY = (state.topRatio * containerSize.height).roundToInt().coerceIn(0, (containerSize.height - heightPx).coerceAtLeast(0))

    var isMuted by remember { mutableStateOf(false) }
    var preferSoftwareDecoder by remember(state.url) { mutableStateOf(false) }
    var autoFallbackUsed by remember(state.url) { mutableStateOf(false) }
    var isBuffering by remember(state.url, preferSoftwareDecoder) { mutableStateOf(true) }
    var errorText by remember(state.url, preferSoftwareDecoder) { mutableStateOf<String?>(null) }
    var isFullscreen by remember(state.url) { mutableStateOf(false) }
    var aspectMode by remember(state.url) { mutableStateOf("Fit") }
    var orientationMode by remember(state.url) { mutableStateOf("Auto") }
    var showAspectMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showOrientationMenu by remember { mutableStateOf(false) }
    var playbackSpeed by remember(state.url) { mutableStateOf(1f) }
    var durationMs by remember(state.url) { mutableStateOf(0L) }
    var positionMs by remember(state.url) { mutableStateOf(0L) }

    val playerCacheKey = "${state.url}|${if (preferSoftwareDecoder) "software" else "default"}"
    val exoPlayer = remember(context.applicationContext, playerCacheKey) {
        InlinePlayerSession.obtain(context.applicationContext, playerCacheKey) {
            buildCompatExoPlayer(
                context = context.applicationContext,
                url = state.url,
                pageUrl = state.pageUrl,
                formatLabel = state.formatLabel,
                headerMode = StreamHeaderMode.FULL_BROWSER,
                playingLocal = false,
                isMuted = isMuted,
                preferSoftwareDecoder = preferSoftwareDecoder
            )
        }
    }
    if (InlinePlayerSession.resumeOnAttach && !exoPlayer.playWhenReady) {
        exoPlayer.playWhenReady = true
        InlinePlayerSession.resumeOnAttach = false
    }
    exoPlayer.volume = if (isMuted) 0f else 1f
    exoPlayer.setPlaybackSpeed(playbackSpeed)

    fun applyOrientation(mode: String) {
        orientationMode = mode
        if (!isFullscreen) return
        val size = exoPlayer.videoSize
        val landscape = when (mode) {
            "Landscape" -> true
            "Portrait" -> false
            else -> size.width >= size.height && size.height > 0
        }
        activity?.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    fun toggleFullscreen(enabled: Boolean) {
        isFullscreen = enabled
        if (enabled) applyOrientation(orientationMode)
        else activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        var resumeAfterLifecycle = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        errorText = null
                    }
                    Player.STATE_ENDED, Player.STATE_IDLE -> isBuffering = false
                }
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (isFullscreen && orientationMode == "Auto") applyOrientation("Auto")
            }

            override fun onPlayerError(error: PlaybackException) {
                val rawMsg = error.cause?.message ?: error.message
                if (!preferSoftwareDecoder &&
                    !autoFallbackUsed &&
                    StreamPreviewHelper.shouldFallbackToSoftwareDecoder(error.errorCodeName, rawMsg)
                ) {
                    autoFallbackUsed = true
                    preferSoftwareDecoder = true
                    return
                }
                isBuffering = false
                errorText = StreamPreviewHelper.classifyPlaybackError(
                    httpStatusCode = findHttpStatusCode(error),
                    errorCodeName = error.errorCodeName,
                    rawMessage = rawMsg,
                    url = state.url
                )
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (exoPlayer.playWhenReady) {
                        resumeAfterLifecycle = true
                        InlinePlayerSession.resumeOnAttach = true
                    }
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeAfterLifecycle || InlinePlayerSession.resumeOnAttach) {
                        exoPlayer.play()
                        resumeAfterLifecycle = false
                        InlinePlayerSession.resumeOnAttach = false
                    }
                }
                else -> Unit
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            InlinePlayerSession.resumeOnAttach = exoPlayer.playWhenReady
            exoPlayer.pause()
            if (isFullscreen) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            delay(500L)
        }
    }

    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }

    @Composable
    fun PlayerSurface(modifier: Modifier) {
        Box(modifier = modifier.background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    inflateTexturePlayerView(ctx).apply {
                        player = exoPlayer
                        useController = errorText == null
                        resizeMode = when (aspectMode) {
                            "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            "Zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    view.useController = errorText == null
                    view.resizeMode = when (aspectMode) {
                        "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        "Zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering && errorText == null) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp).align(Alignment.Center)
                )
            }
            if (errorText != null) {
                Row(
                    modifier = Modifier.align(Alignment.Center).padding(12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.88f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                    Text(errorText.orEmpty(), color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!isFullscreen) {
                    Text(
                        if (preferSoftwareDecoder) "GOAT PLAYER • SW" else state.title,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 7.dp)
                    )
                }
                Row(
                    modifier = if (isFullscreen) Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()) else Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Box {
                        TextButton(onClick = { showAspectMenu = true }) { Text(aspectMode, color = Color.White, maxLines = 1) }
                        DropdownMenu(expanded = showAspectMenu, onDismissRequest = { showAspectMenu = false }) {
                            listOf("Fit", "Fill", "Zoom").forEach { mode ->
                                DropdownMenuItem(text = { Text(mode) }, onClick = { aspectMode = mode; showAspectMenu = false })
                            }
                        }
                    }
                    Box {
                        TextButton(onClick = { showSpeedMenu = true }) { Text("${playbackSpeed}×", color = Color.White) }
                        DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                                DropdownMenuItem(text = { Text("${speed}×") }, onClick = { playbackSpeed = speed; exoPlayer.setPlaybackSpeed(speed); showSpeedMenu = false })
                            }
                        }
                    }
                    Box {
                        TextButton(onClick = { showOrientationMenu = true }) { Text(if (isFullscreen) orientationMode else "Rotate", color = Color.White) }
                        DropdownMenu(expanded = showOrientationMenu, onDismissRequest = { showOrientationMenu = false }) {
                            listOf("Auto", "Landscape", "Portrait").forEach { mode ->
                                DropdownMenuItem(text = { Text(mode) }, onClick = { applyOrientation(mode); showOrientationMenu = false })
                            }
                        }
                    }
                    LiquidGlassIconButton(
                        icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        onClick = { isMuted = !isMuted; exoPlayer.volume = if (isMuted) 0f else 1f },
                        iconSize = 16.dp,
                        showSurface = false
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Download video",
                        onClick = { onDownload(state.url, state.title, state.category, state.formatLabel, state.pageUrl) },
                        iconSize = 16.dp,
                        showSurface = false
                    )
                    LiquidGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send to Telegram",
                        onClick = { onSendToTelegram(state.url, state.title, state.formatLabel, state.pageUrl) },
                        iconSize = 15.dp,
                        showSurface = false
                    )
                    LiquidGlassIconButton(
                        icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit full screen" else "Enter full screen",
                        onClick = { toggleFullscreen(!isFullscreen) },
                        iconSize = 17.dp,
                        showSurface = false
                    )
                    if (isFullscreen) {
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close player",
                            onClick = { toggleFullscreen(false) },
                            iconSize = 16.dp,
                            showSurface = false
                        )
                    } else {
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Switch back to site player",
                            onClick = { InlinePlayerSession.stop(); onRestoreSitePlayer() },
                            iconSize = 16.dp,
                            showSurface = false
                        )
                    }
                }
            }

            if (durationMs > 0L) {
                Text(
                    text = "${formatPlayerTime(positionMs)} / ${formatPlayerTime(durationMs)}",
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                )
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { toggleFullscreen(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            PlayerSurface(Modifier.fillMaxSize().background(Color.Black).testTag("goat_fullscreen_player"))
        }
    } else {
        Box(
            modifier = Modifier.offset { IntOffset(offsetX, offsetY) }
                .size(width = widthDp, height = heightDp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                .testTag("inline_app_video_player")
        ) {
            PlayerSurface(Modifier.fillMaxSize())
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}
