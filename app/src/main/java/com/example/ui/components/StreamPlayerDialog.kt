package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import android.webkit.CookieManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import com.example.R
import com.example.browser.StreamPreviewRequest
import com.example.browser.UrlNormalizer
import com.example.media.MediaCategory
import com.example.media.StreamHeaderMode
import com.example.media.StreamPreviewHelper
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LocalGlassPalette

private enum class LinkCheckStatus {
    CONNECTING,
    STREAMING,
    ERROR,
}

@OptIn(UnstableApi::class)
@Composable
fun StreamPlayerDialog(
    request: StreamPreviewRequest,
    isPrivate: Boolean,
    onDownload: (url: String, title: String, category: MediaCategory, formatLabel: String, pageUrl: String) -> Unit,
    onSendToTelegram: (url: String, title: String, formatLabel: String, pageUrl: String) -> Unit = { _, _, _, _ -> },
    onCopyUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    var headerMode by remember(request.url) { mutableStateOf(StreamHeaderMode.FULL_BROWSER) }
    var useRemoteLink by remember(request.url, request.isLocalFile) { mutableStateOf(!request.isLocalFile) }
    var isMuted by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var preferSoftwareDecoder by remember(request.url) { mutableStateOf(false) }
    var autoFallbackUsed by remember(request.url) { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }

    val activeUrl = if (!useRemoteLink && request.isLocalFile) {
        request.url
    } else if (request.remoteUrl.isNotBlank()) {
        request.remoteUrl
    } else {
        request.url
    }
    val playingLocal = !useRemoteLink && request.isLocalFile

    var linkStatus by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableStateOf(LinkCheckStatus.CONNECTING) }
    var errorMessage by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableStateOf<String?>(null) }
    var videoResolution by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableStateOf("") }
    var durationMs by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableLongStateOf(0L) }
    var isBuffering by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableStateOf(true) }
    var httpCodeSeen by remember(activeUrl, headerMode, preferSoftwareDecoder, retryNonce) { mutableStateOf<Int?>(null) }

    val exoPlayer = remember(context, activeUrl, headerMode, preferSoftwareDecoder, retryNonce, playingLocal) {
        buildCompatExoPlayer(
            context = context,
            url = activeUrl,
            pageUrl = request.pageUrl,
            formatLabel = request.formatLabel,
            headerMode = headerMode,
            playingLocal = playingLocal,
            isMuted = isMuted,
            preferSoftwareDecoder = preferSoftwareDecoder
        )
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                        if (linkStatus != LinkCheckStatus.STREAMING) {
                            linkStatus = LinkCheckStatus.CONNECTING
                        }
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        linkStatus = LinkCheckStatus.STREAMING
                        errorMessage = null
                        if (exoPlayer.duration > 0L) {
                            durationMs = exoPlayer.duration
                        }
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        if (linkStatus != LinkCheckStatus.ERROR) {
                            linkStatus = LinkCheckStatus.STREAMING
                        }
                    }
                    Player.STATE_IDLE -> {
                        isBuffering = false
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoResolution = "${videoSize.width}×${videoSize.height}"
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
                linkStatus = LinkCheckStatus.ERROR
                val statusCode = findHttpStatusCode(error)
                httpCodeSeen = statusCode
                errorMessage = StreamPreviewHelper.classifyPlaybackError(
                    httpStatusCode = statusCode,
                    errorCodeName = error.errorCodeName,
                    rawMessage = rawMsg,
                    url = activeUrl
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

    val statusColor = when (linkStatus) {
        LinkCheckStatus.STREAMING -> palette.success
        LinkCheckStatus.ERROR -> palette.error
        LinkCheckStatus.CONNECTING -> accent
    }
    val statusText = when (linkStatus) {
        LinkCheckStatus.CONNECTING -> if (preferSoftwareDecoder) "CONNECTING (SW DECODER)…" else "CONNECTING STREAM…"
        LinkCheckStatus.STREAMING -> buildString {
            append(if (playingLocal) "LOCAL FILE OK" else "STREAMING • NO DOWNLOAD")
            if (preferSoftwareDecoder) append(" • SW")
            if (videoResolution.isNotBlank()) append(" • $videoResolution")
        }
        LinkCheckStatus.ERROR -> if (httpCodeSeen != null) "FAILED • HTTP $httpCodeSeen" else "STREAM FAILED"
    }

    // Full screen is its own window: only the video, turned to suit it, without system bars.
    if (isExpanded && linkStatus != LinkCheckStatus.ERROR) {
        val activity = remember(context) {
            generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>()
                .firstOrNull()
        }
        val portraitVideo = videoResolution.split('×').mapNotNull { it.toIntOrNull() }
            .let { it.size == 2 && it[1] > it[0] }
        DisposableEffect(portraitVideo) {
            activity?.requestedOrientation = if (portraitVideo) {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            onDispose {
                activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        Dialog(
            onDismissRequest = { isExpanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            val view = LocalView.current
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    window.setLayout(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    WindowCompat.getInsetsController(window, view).apply {
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black).testTag("stream_player_fullscreen"),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        inflateTexturePlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                        }
                    },
                    update = { playerView ->
                        if (playerView.player !== exoPlayer) playerView.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
                GlassPlayerControls(
                    player = exoPlayer,
                    isPrivate = isPrivate,
                    isBuffering = isBuffering,
                    bottomActions = {
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.FullscreenExit,
                            contentDescription = "Exit full screen",
                            onClick = { isExpanded = false },
                            iconSize = 20.dp
                        )
                    }
                )
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isExpanded) 0.96f else 0.74f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = if (isExpanded) 6.dp else 14.dp, vertical = if (isExpanded) 8.dp else 16.dp)
            .testTag("stream_player_dialog"),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isExpanded) 900.dp else 560.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            cornerRadius = if (isExpanded) GlassShapes.CardMedium else GlassShapes.SheetTop,
            elevated = true,
            isPrivate = isPrivate,
            contentPadding = PaddingValues(if (isExpanded) 10.dp else 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (isExpanded) 8.dp else 12.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stream,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = request.title.ifBlank { "Stream Player" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (playingLocal) "Saved on device" else UrlNormalizer.extractHost(activeUrl),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiquidGlassIconButton(
                            icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute stream" else "Mute stream",
                            onClick = {
                                val next = !isMuted
                                isMuted = next
                                exoPlayer.volume = if (next) 0f else 1f
                            },
                            showSurface = true,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("stream_player_mute_button")
                        )
                        LiquidGlassIconButton(
                            icon = if (isExpanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (isExpanded) "Exit expanded view" else "Expand video player",
                            onClick = { isExpanded = !isExpanded },
                            showSurface = true,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("stream_player_expand_button")
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            onClick = onDismiss,
                            showSurface = true,
                            modifier = Modifier.testTag("stream_player_close_button")
                        )
                    }
                }

                // Live Link Status Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(0.8.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("stream_player_status_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (linkStatus) {
                        LinkCheckStatus.CONNECTING -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = statusColor
                        )
                        LinkCheckStatus.STREAMING -> Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                        LinkCheckStatus.ERROR -> Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (durationMs > 0L) {
                        Text(
                            text = StreamPreviewHelper.formatDurationMs(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }

                // Video / Audio Surface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (isExpanded) 16f / 10f else 16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            inflateTexturePlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                            view.useController = false
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isBuffering && linkStatus != LinkCheckStatus.ERROR) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    if (linkStatus != LinkCheckStatus.ERROR) {
                        GlassPlayerControls(player = exoPlayer, isPrivate = isPrivate, isBuffering = isBuffering)
                    }

                    if (linkStatus == LinkCheckStatus.ERROR && errorMessage != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.84f))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(palette.error.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = palette.error,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Format / Source Badges
                if (!isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassBadge(text = request.formatLabel.ifBlank { "MEDIA" }, isPrivate = isPrivate)
                        if (playingLocal) {
                            LiquidGlassBadge(text = "LOCAL", accented = true, isPrivate = isPrivate)
                        } else {
                            LiquidGlassBadge(text = "STREAM", accented = true, isPrivate = isPrivate)
                            LiquidGlassBadge(text = headerMode.label, accented = false)
                        }
                        if (request.category == MediaCategory.AUDIO) {
                            LiquidGlassBadge(text = "AUDIO", accented = false)
                        }
                        if (videoResolution.isNotBlank()) {
                            LiquidGlassBadge(text = videoResolution, accented = false)
                        }
                    }

                    // Header Mode & Decoder Selector (for hotlink / emulator codec quirks)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!playingLocal && StreamPreviewHelper.isHttpUrl(activeUrl)) {
                            StreamHeaderMode.entries.forEach { mode ->
                                LiquidGlassChip(
                                    label = mode.label,
                                    selected = headerMode == mode,
                                    onClick = {
                                        headerMode = mode
                                        retryNonce += 1
                                    },
                                    isPrivate = isPrivate
                                )
                            }
                        }
                        LiquidGlassChip(
                            label = if (preferSoftwareDecoder) "SW Decoder: ON" else "SW Decoder",
                            selected = preferSoftwareDecoder,
                            onClick = {
                                preferSoftwareDecoder = !preferSoftwareDecoder
                                retryNonce += 1
                            },
                            isPrivate = isPrivate,
                            modifier = Modifier.testTag("stream_player_sw_decoder_chip")
                        )
                    }

                    // Switch between local saved file & remote source link test when available
                    if (request.isLocalFile && request.remoteUrl.isNotBlank() && StreamPreviewHelper.isHttpUrl(request.remoteUrl)) {
                        OutlinedButton(
                            onClick = {
                                useRemoteLink = !useRemoteLink
                                retryNonce += 1
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (useRemoteLink) "Play Saved Local File" else "Stream Original URL Online")
                        }
                    }
                }

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { retryNonce += 1 },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentContainer,
                            contentColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stream_player_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }

                    val downloadTargetUrl = request.remoteUrl.ifBlank { activeUrl }
                    if (request.showDownloadAction && StreamPreviewHelper.isHttpUrl(downloadTargetUrl)) {
                        Button(
                            onClick = {
                                onDownload(
                                    downloadTargetUrl,
                                    request.title,
                                    request.category,
                                    request.formatLabel,
                                    request.pageUrl
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stream_player_download_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }

                    if (StreamPreviewHelper.isHttpUrl(downloadTargetUrl)) {
                        LiquidGlassIconButton(
                            icon = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send link to @ReelRelay_yt_bot",
                            onClick = {
                                onSendToTelegram(
                                    downloadTargetUrl,
                                    request.title,
                                    request.formatLabel,
                                    request.pageUrl
                                )
                            },
                            showSurface = true,
                            iconSize = 16.dp,
                            modifier = Modifier.testTag("stream_player_telegram_button")
                        )
                    }

                    LiquidGlassIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy_url),
                        onClick = { onCopyUrl(downloadTargetUrl) },
                        showSurface = true,
                        iconSize = 16.dp
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal fun buildCompatExoPlayer(
    context: Context,
    url: String,
    pageUrl: String,
    formatLabel: String,
    headerMode: StreamHeaderMode,
    playingLocal: Boolean,
    isMuted: Boolean,
    preferSoftwareDecoder: Boolean,
): ExoPlayer {
    val mediaSourceFactory = if (!playingLocal && StreamPreviewHelper.isHttpUrl(url)) {
        val cookieHeader = runCatching { CookieManager.getInstance()?.getCookie(url) }.getOrNull()
        val headers = StreamPreviewHelper.buildRequestHeaders(
            url = url,
            pageUrl = pageUrl,
            mode = headerMode,
            cookieHeader = cookieHeader
        )
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(StreamPreviewHelper.BROWSER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(18_000)
            .setReadTimeoutMs(25_000)
            .setDefaultRequestProperties(headers)
        DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
    } else {
        DefaultMediaSourceFactory(context)
    }

    val renderersFactory = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)
        .apply {
            if (preferSoftwareDecoder) {
                setMediaCodecSelector(
                    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                        val defaults = MediaCodecSelector.DEFAULT.getDecoderInfos(
                            mimeType,
                            requiresSecureDecoder,
                            requiresTunnelingDecoder
                        )
                        val software = defaults.filter { info ->
                            info.softwareOnly ||
                                info.name.startsWith("c2.android.", ignoreCase = true) ||
                                info.name.startsWith("OMX.google.", ignoreCase = true)
                        }
                        val nonGoldfish = defaults.filterNot { info ->
                            info.name.contains("goldfish", ignoreCase = true)
                        }
                        when {
                            software.isNotEmpty() -> software + nonGoldfish.filterNot { it in software }
                            nonGoldfish.isNotEmpty() -> nonGoldfish
                            else -> defaults
                        }
                    }
                )
            }
        }

    return ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .build()
        .apply {
            val uri = Uri.parse(url)
            val mimeType = StreamPreviewHelper.detectMimeType(url, formatLabel)
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .apply {
                    if (mimeType != null) setMimeType(mimeType)
                }
                .build()
            setMediaItem(mediaItem)
            volume = if (isMuted) 0f else 1f
            playWhenReady = true
            prepare()
        }
}

@OptIn(UnstableApi::class)
internal fun inflateTexturePlayerView(context: Context): PlayerView {
    val inflated = LayoutInflater.from(context).inflate(R.layout.view_compat_player, null, false)
    return (inflated as PlayerView).apply {
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
    }
}

@OptIn(UnstableApi::class)
internal fun findHttpStatusCode(error: Throwable?): Int? {
    var current = error
    var depth = 0
    while (current != null && depth < 5) {
        if (current is HttpDataSource.InvalidResponseCodeException) {
            return current.responseCode
        }
        current = current.cause
        depth += 1
    }
    return null
}
