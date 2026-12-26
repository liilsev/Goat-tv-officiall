package com.example.ui.components

import android.app.Activity
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.example.media.DetectedMediaItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
    pageMedia: List<DetectedMediaItem> = emptyList(),
    onSkipAd: () -> Unit = {},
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
    var pickedUrl by remember(state.url) { mutableStateOf<String?>(null) }
    val playUrl = pickedUrl ?: state.url
    var resumeAt by remember(state.url) { mutableStateOf(0L) }
    var preferSoftwareDecoder by remember(state.url) { mutableStateOf(false) }
    var autoFallbackUsed by remember(state.url) { mutableStateOf(false) }
    var isBuffering by remember(playUrl, preferSoftwareDecoder) { mutableStateOf(true) }
    var errorText by remember(playUrl, preferSoftwareDecoder) { mutableStateOf<String?>(null) }
    var isFullscreen by remember(state.url) { mutableStateOf(false) }
    var aspectMode by remember(state.url) { mutableStateOf("Fit") }
    var orientationMode by remember(state.url) { mutableStateOf("Auto") }
    var showSettings by remember(state.url) { mutableStateOf(false) }
    var playbackSpeed by remember(state.url) { mutableStateOf(1f) }

    val playerCacheKey = "$playUrl|${if (preferSoftwareDecoder) "software" else "default"}"
    val exoPlayer = remember(context.applicationContext, playerCacheKey) {
        InlinePlayerSession.obtain(context.applicationContext, playerCacheKey) {
            buildCompatExoPlayer(
                context = context.applicationContext,
                url = playUrl,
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

    // Another quality is another link: carry on from the same moment.
    LaunchedEffect(exoPlayer) {
        if (resumeAt > 0L) {
            exoPlayer.seekTo(resumeAt)
            resumeAt = 0L
        }
    }

    val isAd by rememberUpdatedState(state.isAd)
    val skipAd by rememberUpdatedState(onSkipAd)

    var tracks by remember(exoPlayer) { mutableStateOf(exoPlayer.currentTracks) }
    DisposableEffect(exoPlayer, lifecycleOwner) {
        var resumeAfterLifecycle = false
        tracks = exoPlayer.currentTracks
        val listener = object : Player.Listener {
            override fun onTracksChanged(newTracks: Tracks) {
                tracks = newTracks
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        errorText = null
                    }
                    Player.STATE_ENDED, Player.STATE_IDLE -> {
                        isBuffering = false
                        // The page's copy of the ad is paused, so tell it the ad is over.
                        if (playbackState == Player.STATE_ENDED && isAd) skipAd()
                    }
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
                    url = playUrl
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
            onClick = { onDownload(playUrl, state.title, state.category, state.formatLabel, state.pageUrl) },
            iconSize = 18.dp
        )
        LiquidGlassIconButton(
            icon = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Send to Telegram",
            onClick = { onSendToTelegram(playUrl, state.title, state.formatLabel, state.pageUrl) },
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
                    // Blur the picture behind the settings so their words can be read.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        view.setRenderEffect(
                            if (showSettings) RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP) else null
                        )
                    }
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

            // The settings panel replaces the controls instead of lying on top of them.
            if (errorText == null && !showSettings) {
                GlassPlayerControls(
                    player = exoPlayer,
                    isPrivate = isPrivate,
                    isBuffering = isBuffering,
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
            } else if (errorText != null) {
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

            if (state.isAd && !showSettings) {
                LiquidGlassChip(
                    label = "Skip ad ▶▶",
                    selected = true,
                    onClick = {
                        if (isFullscreen) toggleFullscreen(false)
                        skipAd()
                    },
                    isPrivate = isPrivate,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .then(if (isFullscreen) Modifier.safeDrawingPadding() else Modifier)
                        .padding(end = 8.dp)
                        .testTag("skip_ad_button")
                )
            }

            if (showSettings) {
                val qualities = videoQualities(tracks, playUrl, pageMedia, state.pageUrl)
                val override = exoPlayer.trackSelectionParameters.overrides.values
                    .firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isFullscreen) Modifier.safeDrawingPadding() else Modifier)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.backgroundBase.copy(alpha = 0.9f))
                        .border(1.dp, palette.hairlineBorder, RoundedCornerShape(20.dp))
                        // Taps on the panel must not reach the video underneath.
                        .pointerInput(Unit) { detectTapGestures { } }
                        .verticalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Player settings",
                            color = palette.textPrimary,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close settings",
                            onClick = { showSettings = false },
                            iconSize = 18.dp
                        )
                    }
                    val auto = VideoQuality(0)
                    val current = when {
                        override != null -> qualities.firstOrNull {
                            it.group == override.mediaTrackGroup && it.track in override.trackIndices
                        }
                        qualities.count { it.group != null } > 1 -> auto
                        else -> qualities.firstOrNull { it.height == exoPlayer.videoSize.height }
                            ?: qualities.firstOrNull { it.url == playUrl }
                    }
                    val choices = if (qualities.count { it.group != null } > 1) listOf(auto) + qualities else qualities
                    if (choices.isNotEmpty()) {
                        SettingRow("Quality", choices, current ?: auto, { if (it.height == 0) "Auto" else "${it.height}p" }, isPrivate) { picked ->
                            val parameters = exoPlayer.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                            when {
                                picked.group != null -> exoPlayer.trackSelectionParameters = parameters
                                    .setOverrideForType(TrackSelectionOverride(picked.group, picked.track))
                                    .build()
                                picked.url != null -> {
                                    resumeAt = exoPlayer.currentPosition
                                    pickedUrl = picked.url
                                }
                                else -> exoPlayer.trackSelectionParameters = parameters.build()
                            }
                            showSettings = false
                        }
                    } else {
                        Text(
                            "Quality: only one found for this video",
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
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

/** One picture size: a track inside the playing stream, or another link to the same video. */
private data class VideoQuality(
    val height: Int,
    val group: TrackGroup? = null,
    val track: Int = 0,
    val url: String? = null,
)

private val QUALITY_IN_URL = Regex("(?<![0-9])(2160|1440|1080|720|480|360|240|144)[pP](_[0-9]+[kK])?(?![a-zA-Z0-9])")

private fun qualityInUrl(url: String): Int? =
    QUALITY_IN_URL.find(url.substringBefore('?'))?.groupValues?.get(1)?.toInt()

/** Links that differ only in their quality belong to the same video. */
private fun videoFamily(url: String): String? {
    val path = url.substringBefore('?').substringAfter("://").substringAfter('/')
    return if (QUALITY_IN_URL.containsMatchIn(path)) QUALITY_IN_URL.replace(path, "*") else null
}

@OptIn(UnstableApi::class)
private fun videoQualities(
    tracks: Tracks,
    playUrl: String,
    pageMedia: List<DetectedMediaItem>,
    pageUrl: String,
): List<VideoQuality> {
    // The list the page's own player offers.
    val listed = pageMedia
        .filter { it.pageUrl == pageUrl && it.trackLabel.endsWith(" quality") }
        .mapNotNull { item -> item.resolution.removeSuffix("p").toIntOrNull()?.let { VideoQuality(it, url = item.url) } }
    val inStream = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.mapNotNull { index ->
            val height = group.getTrackFormat(index).height
            if (height > 0) VideoQuality(height, group.mediaTrackGroup, index) else null
        }
    }
    val family = videoFamily(playUrl)
    val otherLinks = if (family == null) emptyList() else pageMedia
        .filter { videoFamily(it.url) == family }
        .mapNotNull { item -> qualityInUrl(item.url)?.let { VideoQuality(it, url = item.url) } }
    // Tracks come first: switching them does not reload the video.
    return (inStream + listed + otherLinks).distinctBy { it.height }.sortedByDescending { it.height }
}
