package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Tune
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
    var showSettings by remember(state.url) { mutableStateOf(false) }
    var playbackSpeed by remember(state.url) { mutableStateOf(1f) }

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

    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }

    @Composable
    fun RowScope.PlayerTopBar() {
        LiquidGlassIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = if (isFullscreen) "Close full screen" else "Switch back to site player",
            onClick = {
                if (isFullscreen) toggleFullscreen(false)
                else { InlinePlayerSession.stop(); onRestoreSitePlayer() }
            },
            iconSize = 18.dp
        )
        Text(
            state.title,
            color = palette.textPrimary,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        LiquidGlassIconButton(
            icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (isMuted) "Unmute" else "Mute",
            onClick = { isMuted = !isMuted; exoPlayer.volume = if (isMuted) 0f else 1f },
            iconSize = 18.dp
        )
        LiquidGlassIconButton(
            icon = Icons.Rounded.Download,
            contentDescription = "Download video",
            onClick = { onDownload(state.url, state.title, state.category, state.formatLabel, state.pageUrl) },
            iconSize = 18.dp
        )
        LiquidGlassIconButton(
            icon = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Send to Telegram",
            onClick = { onSendToTelegram(state.url, state.title, state.formatLabel, state.pageUrl) },
            iconSize = 17.dp
        )
        LiquidGlassIconButton(
            icon = Icons.Rounded.Tune,
            contentDescription = "Player settings",
            onClick = { showSettings = !showSettings },
            active = showSettings,
            isPrivate = isPrivate,
            iconSize = 18.dp
        )
    }

    @Composable
    fun PlayerSurface(modifier: Modifier) {
        Box(modifier = modifier.background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    inflateTexturePlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = when (aspectMode) {
                            "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            "Zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    view.useController = false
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

            if (errorText == null) {
                GlassPlayerControls(
                    player = exoPlayer,
                    isPrivate = isPrivate,
                    isBuffering = isBuffering,
                    keepVisible = showSettings,
                    modifier = if (isFullscreen) Modifier.safeDrawingPadding() else Modifier,
                    topBar = { PlayerTopBar() },
                    bottomActions = {
                        LiquidGlassIconButton(
                            icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit full screen" else "Enter full screen",
                            onClick = { toggleFullscreen(!isFullscreen) },
                            iconSize = 20.dp
                        )
                    }
                )
            } else {
                // Without controls there must still be a way back to the page's own player.
                LiquidGlassCard(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(6.dp),
                    cornerRadius = 18.dp,
                    isPrivate = isPrivate,
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { PlayerTopBar() }
                }
            }

            if (showSettings) {
                LiquidGlassCard(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp),
                    cornerRadius = 20.dp,
                    elevated = true,
                    isPrivate = isPrivate,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingRow("Speed", listOf(0.5f, 1f, 1.25f, 1.5f, 2f), playbackSpeed, { "${it}×" }, isPrivate) {
                            playbackSpeed = it; exoPlayer.setPlaybackSpeed(it); showSettings = false
                        }
                        SettingRow("Picture", listOf("Fit", "Fill", "Zoom"), aspectMode, { it }, isPrivate) {
                            aspectMode = it; showSettings = false
                        }
                        SettingRow("Rotate", listOf("Auto", "Landscape", "Portrait"), orientationMode, { it }, isPrivate) {
                            applyOrientation(it); showSettings = false
                        }
                    }
                }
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

@Composable
private fun <T> SettingRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    isPrivate: Boolean,
    onPick: (T) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, color = LocalGlassPalette.current.textSecondary, style = MaterialTheme.typography.labelSmall)
        options.forEach { option ->
            LiquidGlassChip(label = label(option), selected = option == selected, onClick = { onPick(option) }, isPrivate = isPrivate)
        }
    }
}
