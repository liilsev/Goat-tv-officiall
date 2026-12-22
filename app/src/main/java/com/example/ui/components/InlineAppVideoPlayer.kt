package com.example.ui.components

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.example.browser.InlinePlayerState
import com.example.media.MediaCategory
import com.example.media.StreamHeaderMode
import com.example.media.StreamPreviewHelper
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LocalGlassPalette
import kotlin.math.roundToInt

/**
 * In-place App Video Player overlay that replaces a webpage's `<video>` player directly at its
 * bounding box when "Play Videos in App Player" is enabled in Settings. Uses TextureView and
 * automatic software decoder fallback to avoid emulator/hardware codec failures.
 */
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    val widthPx = (state.widthRatio * containerSize.width).roundToInt().coerceIn(180, containerSize.width)
    val heightPx = (state.heightRatio * containerSize.height).roundToInt().coerceIn(120, containerSize.height)
    val offsetX = (state.leftRatio * containerSize.width).roundToInt()
    val offsetY = (state.topRatio * containerSize.height).roundToInt()

    // Skip rendering if scrolled completely outside the viewport
    if (offsetY + heightPx < 0 || offsetY > containerSize.height || offsetX + widthPx < 0 || offsetX > containerSize.width) {
        return
    }

    var isMuted by remember { mutableStateOf(false) }
    var preferSoftwareDecoder by remember(state.url) { mutableStateOf(false) }
    var autoFallbackUsed by remember(state.url) { mutableStateOf(false) }
    var isBuffering by remember(state.url, preferSoftwareDecoder) { mutableStateOf(true) }
    var errorText by remember(state.url, preferSoftwareDecoder) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(context, state.url, preferSoftwareDecoder) {
        buildCompatExoPlayer(
            context = context,
            url = state.url,
            pageUrl = state.pageUrl,
            formatLabel = state.formatLabel,
            headerMode = StreamHeaderMode.FULL_BROWSER,
            playingLocal = false,
            isMuted = isMuted,
            preferSoftwareDecoder = preferSoftwareDecoder
        )
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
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
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(width = widthDp, height = heightDp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black)
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .testTag("inline_app_video_player")
    ) {
        AndroidView(
            factory = { ctx ->
                inflateTexturePlayerView(ctx).apply {
                    player = exoPlayer
                    useController = errorText == null
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.useController = errorText == null
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorText == null) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.Center)
            )
        }

        if (errorText != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = palette.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Top compact Liquid Glass control bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (preferSoftwareDecoder) "APP PLAYER • SW" else "APP PLAYER",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassIconButton(
                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    onClick = {
                        val next = !isMuted
                        isMuted = next
                        exoPlayer.volume = if (next) 0f else 1f
                    },
                    iconSize = 15.dp,
                    showSurface = false
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Download,
                    contentDescription = "Download video",
                    onClick = {
                        onDownload(state.url, state.title, state.category, state.formatLabel, state.pageUrl)
                    },
                    iconSize = 15.dp,
                    showSurface = false
                )
                LiquidGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send to @ReelRelay_yt_bot",
                    onClick = {
                        onSendToTelegram(state.url, state.title, state.formatLabel, state.pageUrl)
                    },
                    iconSize = 14.dp,
                    showSurface = false
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Fullscreen,
                    contentDescription = "Expand App Player",
                    onClick = {
                        exoPlayer.pause()
                        onExpand(state)
                    },
                    iconSize = 16.dp,
                    showSurface = false
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Switch back to site player",
                    onClick = onRestoreSitePlayer,
                    iconSize = 15.dp,
                    showSurface = false
                )
            }
        }
    }
}
