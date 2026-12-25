package com.example.ui.components

import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DownloadEntity
import com.example.media.DownloadStatus
import com.example.media.MediaCategory
import com.example.media.MediaFormatHelper
import com.example.media.StreamPreviewHelper
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassProgressBar
import com.example.ui.designsystem.LiquidGlassSheetContainer
import com.example.ui.designsystem.LocalGlassPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio"),
    SUBTITLE("Subtitles"),
    OTHER("Other"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

@Composable
fun DownloadManagerSheet(
    downloads: List<DownloadEntity>,
    isPrivate: Boolean,
    onAddManualUrl: (String) -> Unit,
    onTestManualUrl: (String) -> Unit,
    onStreamPreview: (DownloadEntity) -> Unit,
    onSendToTelegram: (DownloadEntity) -> Unit,
    onPause: (Long) -> Unit,
    onResumeOrRetry: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onRename: (DownloadEntity, String) -> Unit,
    onOpen: (DownloadEntity) -> Unit,
    onShare: (DownloadEntity) -> Unit,
    onCopyUrl: (String) -> Unit,
    onExtractAudio: (DownloadEntity) -> Unit,
    onConvertSubtitle: (DownloadEntity, String) -> Unit,
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit = {},
) {
    var confirmClear by remember { mutableStateOf(false) }
    val palette = LocalGlassPalette.current
    var filter by remember { mutableStateOf(DownloadFilter.ALL) }
    var showAddUrl by remember { mutableStateOf(false) }
    var manualUrl by remember { mutableStateOf("") }
    var renamingItem by remember { mutableStateOf<DownloadEntity?>(null) }

    val filtered = remember(downloads, filter) {
        when (filter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.VIDEO -> downloads.filter { it.category == MediaCategory.VIDEO.name || it.category == MediaCategory.STREAM.name }
            DownloadFilter.AUDIO -> downloads.filter { it.category == MediaCategory.AUDIO.name }
            DownloadFilter.SUBTITLE -> downloads.filter { it.category == MediaCategory.SUBTITLE.name }
            DownloadFilter.OTHER -> downloads.filter { it.category == MediaCategory.OTHER.name }
            DownloadFilter.ACTIVE -> downloads.filter { it.status == DownloadStatus.ACTIVE.name || it.status == DownloadStatus.QUEUED.name || it.status == DownloadStatus.PAUSED.name }
            DownloadFilter.COMPLETED -> downloads.filter { it.status == DownloadStatus.COMPLETED.name }
            DownloadFilter.FAILED -> downloads.filter { it.status == DownloadStatus.FAILED.name || it.status == DownloadStatus.CANCELLED.name }
        }
    }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.action_downloads),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                Row {
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "New download URL",
                        onClick = { showAddUrl = !showAddUrl },
                        showSurface = true,
                        iconSize = 19.dp,
                        modifier = Modifier.testTag("download_add_url_button")
                    )
                    if (downloads.isNotEmpty()) {
                        LiquidGlassIconButton(
                            icon = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear download history",
                            onClick = { confirmClear = true },
                            showSurface = true,
                            iconSize = 19.dp
                        )
                    }
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = onDismiss
                    )
                }
            }

            AnimatedVisibility(visible = showAddUrl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualUrl,
                        onValueChange = { manualUrl = it },
                        placeholder = { Text("Paste direct media or file URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.PlayCircleOutline,
                        contentDescription = "Test stream URL",
                        onClick = {
                            if (manualUrl.isNotBlank()) {
                                onTestManualUrl(manualUrl)
                            }
                        },
                        showSurface = true,
                        iconSize = 20.dp,
                        modifier = Modifier.testTag("download_test_manual_url_button")
                    )
                    Button(
                        onClick = {
                            if (manualUrl.isNotBlank()) {
                                onAddManualUrl(manualUrl)
                                manualUrl = ""
                                showAddUrl = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) {
                        Text("Start")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DownloadFilter.entries.forEach { entry ->
                    LiquidGlassChip(
                        label = entry.label,
                        selected = filter == entry,
                        onClick = { filter = entry },
                        isPrivate = isPrivate
                    )
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(palette.accentContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.label_no_downloads),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Detected videos, audio, HLS .ts streams, and subtitles downloaded from Media Radar appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        DownloadItemCard(
                            item = item,
                            isPrivate = isPrivate,
                            onStreamPreview = { onStreamPreview(item) },
                            onSendToTelegram = { onSendToTelegram(item) },
                            onPause = { onPause(item.id) },
                            onResumeOrRetry = { onResumeOrRetry(item.id) },
                            onCancel = { onCancel(item.id) },
                            onDelete = { onDelete(item) },
                            onRename = { renamingItem = item },
                            onOpen = { onOpen(item) },
                            onShare = { onShare(item) },
                            onCopyUrl = { onCopyUrl(item.url) },
                            onExtractAudio = { onExtractAudio(item) },
                            onConvertSubtitle = { fmt -> onConvertSubtitle(item, fmt) }
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear download history?") },
            text = { Text("Finished and failed entries are removed from this list. Your files stay on the phone.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; onClearHistory() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }

    renamingItem?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.fileName.substringBeforeLast('.')) }
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = palette.glassFillElevated,
            title = { Text("Rename file", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Filename (.${target.format.lowercase()})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) onRename(target, newName)
                        renamingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DownloadItemCard(
    item: DownloadEntity,
    isPrivate: Boolean,
    onStreamPreview: () -> Unit,
    onSendToTelegram: () -> Unit,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onCopyUrl: () -> Unit,
    onExtractAudio: () -> Unit,
    onConvertSubtitle: (String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright
    val dateText = remember(item.createdAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.createdAt))
    }
    val progress = if (item.totalBytes > 0L) (item.downloadedBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.QUEUED)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GlassShapes.CardMedium,
        isPrivate = isPrivate,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (item.category) {
                            MediaCategory.VIDEO.name, MediaCategory.STREAM.name -> Icons.Rounded.VideoFile
                            MediaCategory.AUDIO.name -> Icons.Rounded.AudioFile
                            MediaCategory.SUBTITLE.name -> Icons.Rounded.Subtitles
                            else -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiquidGlassBadge(text = item.format, isPrivate = isPrivate)
                        LiquidGlassBadge(text = status.label, accented = status == DownloadStatus.COMPLETED)
                        Text(text = dateText, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                    }
                }
            }

            if (status == DownloadStatus.ACTIVE || status == DownloadStatus.PAUSED) {
                LiquidGlassProgressBar(progress = progress, isPrivate = isPrivate, modifier = Modifier.clip(RoundedCornerShape(99.dp)))
                val speedText = if (status == DownloadStatus.ACTIVE) MediaFormatHelper.formatSpeed(item.speedBytesPerSec) else "Paused"
                val etaText = if (status == DownloadStatus.ACTIVE && item.speedBytesPerSec > 0L && item.totalBytes > item.downloadedBytes) {
                    " • ${((item.totalBytes - item.downloadedBytes) / item.speedBytesPerSec)}s left"
                } else ""
                Text(
                    text = "${MediaFormatHelper.formatBytes(item.downloadedBytes)} / ${MediaFormatHelper.formatBytes(item.totalBytes)} • $speedText$etaText",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            } else {
                Text(
                    text = if (item.errorMessage.isNotBlank()) item.errorMessage else MediaFormatHelper.formatBytes(item.totalBytes.takeIf { it > 0 } ?: item.downloadedBytes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (status == DownloadStatus.FAILED) palette.error else palette.textSecondary,
                    maxLines = 2
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canStream = StreamPreviewHelper.isStreamable(item.category, item.format, item.url) ||
                    (status == DownloadStatus.COMPLETED && item.localPath.isNotBlank())
                if (canStream) {
                    Text(
                        text = if (status == DownloadStatus.COMPLETED) "Stream / Play" else "Test Link",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(GlassShapes.Pill))
                            .background(palette.accentContainer)
                            .clickable { onStreamPreview() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("download_stream_test_button")
                    )
                }
                when (status) {
                    DownloadStatus.ACTIVE -> {
                        LiquidGlassIconButton(Icons.Rounded.Pause, "Pause", onPause, showSurface = true, iconSize = 18.dp)
                        LiquidGlassIconButton(Icons.Rounded.Close, "Cancel", onCancel, showSurface = true, iconSize = 18.dp)
                    }
                    DownloadStatus.PAUSED, DownloadStatus.QUEUED -> {
                        LiquidGlassIconButton(Icons.Rounded.PlayArrow, "Resume", onResumeOrRetry, showSurface = true, iconSize = 18.dp)
                        LiquidGlassIconButton(Icons.Rounded.Close, "Cancel", onCancel, showSurface = true, iconSize = 18.dp)
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        LiquidGlassIconButton(Icons.Rounded.Refresh, "Retry", onResumeOrRetry, showSurface = true, iconSize = 18.dp)
                    }
                    DownloadStatus.COMPLETED -> {
                        LiquidGlassIconButton(Icons.Rounded.OpenInNew, "Open", onOpen, showSurface = true, iconSize = 18.dp)
                        LiquidGlassIconButton(Icons.Rounded.Share, "Share", onShare, showSurface = true, iconSize = 18.dp)
                        if (item.category == MediaCategory.VIDEO.name && item.format.uppercase() in setOf("MP4", "M4V", "MOV")) {
                            Text(
                                text = "Extract M4A",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(GlassShapes.Pill))
                                    .background(palette.accentContainer)
                                    .clickable { onExtractAudio() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        if (item.category == MediaCategory.SUBTITLE.name && item.format.uppercase() in setOf("VTT", "SRT")) {
                            val target = if (item.format.uppercase() == "VTT") "SRT" else "VTT"
                            Text(
                                text = "→ $target",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(GlassShapes.Pill))
                                    .background(palette.accentContainer)
                                    .clickable { onConvertSubtitle(target) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                if (com.example.telegram.ReelRelayParser.isValidHttpUrl(item.url)) {
                    LiquidGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send link to @ReelRelay_yt_bot",
                        onClick = onSendToTelegram,
                        iconSize = 17.dp,
                        modifier = Modifier.testTag("download_send_telegram_button")
                    )
                }
                LiquidGlassIconButton(Icons.Rounded.Edit, "Rename", onRename, iconSize = 17.dp)
                LiquidGlassIconButton(Icons.Rounded.ContentCopy, "Copy URL", onCopyUrl, iconSize = 17.dp)
                LiquidGlassIconButton(Icons.Rounded.DeleteOutline, "Delete", onDelete, tintOverride = palette.error, iconSize = 18.dp)
            }
        }
    }
}
