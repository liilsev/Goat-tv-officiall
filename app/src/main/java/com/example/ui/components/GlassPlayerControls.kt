package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LocalGlassPalette
import kotlinx.coroutines.delay

/**
 * Player controls in the browser's own glass: a top bar, seek buttons and a timeline.
 * A tap on the video shows or hides them, and they hide by themselves during playback.
 */
@Composable
fun GlassPlayerControls(
    player: Player,
    isPrivate: Boolean,
    isBuffering: Boolean,
    modifier: Modifier = Modifier,
    keepVisible: Boolean = false,
    topBar: (@Composable RowScope.() -> Unit)? = null,
    bottomActions: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    var visible by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var playing by remember(player) { mutableStateOf(player.playWhenReady) }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var durationMs by remember(player) { mutableLongStateOf(0L) }
    var dragging by remember(player) { mutableStateOf(false) }
    var dragValue by remember(player) { mutableFloatStateOf(0f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }
        }
        player.addListener(listener)
        playing = player.playWhenReady
        onDispose { player.removeListener(listener) }
    }
    // The clock only runs while somebody can see it.
    LaunchedEffect(player, visible) {
        while (visible) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: 0L
            delay(500L)
        }
    }
    LaunchedEffect(visible, playing, touches, dragging, keepVisible) {
        if (visible && playing && !dragging && !keepVisible) {
            delay(3500L)
            visible = false
        }
    }

    fun seekBy(deltaMs: Long) {
        val end = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, end))
        positionMs = player.currentPosition
        touches++
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { visible = !visible }
    ) {
        AnimatedVisibility(visible = visible || keepVisible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().padding(6.dp)) {
                if (topBar != null) {
                    LiquidGlassCard(
                        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                        cornerRadius = 18.dp,
                        isPrivate = isPrivate,
                        shadowElevation = 0.dp,
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = topBar)
                    }
                }

                if (!isBuffering) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        LiquidGlassCard(cornerRadius = 30.dp, isPrivate = isPrivate, shadowElevation = 0.dp, contentPadding = PaddingValues(0.dp)) {
                            LiquidGlassIconButton(Icons.Rounded.Replay10, "Back 10 seconds", { seekBy(-10_000L) })
                        }
                        LiquidGlassCard(cornerRadius = 36.dp, elevated = true, isPrivate = isPrivate, shadowElevation = 0.dp, contentPadding = PaddingValues(4.dp)) {
                            LiquidGlassIconButton(
                                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                onClick = {
                                    if (player.playbackState == Player.STATE_ENDED) {
                                        player.seekTo(0L)
                                        player.play()
                                    } else if (playing) {
                                        player.pause()
                                    } else {
                                        player.play()
                                    }
                                    touches++
                                },
                                iconSize = 30.dp,
                                tintOverride = accent
                            )
                        }
                        LiquidGlassCard(cornerRadius = 30.dp, isPrivate = isPrivate, shadowElevation = 0.dp, contentPadding = PaddingValues(0.dp)) {
                            LiquidGlassIconButton(Icons.Rounded.Forward10, "Forward 10 seconds", { seekBy(10_000L) })
                        }
                    }
                }

                LiquidGlassCard(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    cornerRadius = 24.dp,
                    isPrivate = isPrivate,
                    shadowElevation = 0.dp,
                    contentPadding = PaddingValues(start = 12.dp, end = 4.dp)
                ) {
                    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        val shown = if (dragging) (dragValue * durationMs).toLong() else positionMs
                        Text(formatPlayerTime(shown), color = palette.textPrimary, style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = if (dragging) dragValue else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                            onValueChange = { dragging = true; dragValue = it },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    positionMs = (dragValue * durationMs).toLong()
                                    player.seekTo(positionMs)
                                }
                                dragging = false
                                touches++
                            },
                            enabled = durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = accent.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text(formatPlayerTime(durationMs), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                        Box(Modifier.size(width = 4.dp, height = 1.dp))
                        bottomActions()
                    }
                }
            }
        }
    }
}

internal fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}
