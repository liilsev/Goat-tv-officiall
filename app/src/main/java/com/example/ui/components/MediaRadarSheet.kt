package com.example.ui.components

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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stream
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.DetectedMediaItem
import com.example.media.MediaCategory
import com.example.media.MediaFormatHelper
import com.example.media.StreamPreviewHelper
import com.example.media.YouTubeMediaParser
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassSheetContainer
import com.example.ui.designsystem.LocalGlassPalette

@Composable
fun MediaRadarSheet(
    pageItems: List<DetectedMediaItem>,
    allItems: List<DetectedMediaItem>,
    radarConnected: Boolean,
    radarDiagnostic: String,
    probingHlsId: String?,
    defaultSubtitleFormat: String,
    isPrivate: Boolean,
    currentPageUrl: String,
    onDownloadYouTube: (String) -> Unit,
    onRescan: () -> Unit,
    onDownload: (url: String, title: String, category: MediaCategory, formatLabel: String, pageUrl: String, convertSubTo: String?) -> Unit,
    onPreview: (url: String, title: String, formatLabel: String, pageUrl: String, category: MediaCategory) -> Unit,
    onSendToTelegram: (url: String, title: String, formatLabel: String, pageUrl: String) -> Unit,
    onTestManualUrl: (String) -> Unit,
    onDownloadAllSubtitles: (List<DetectedMediaItem>, String?) -> Unit,
    onProbeHls: (DetectedMediaItem) -> Unit,
    onAddManualUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String, String) -> Unit,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var showAll by remember { mutableStateOf(pageItems.isEmpty() && allItems.isNotEmpty()) }
    val items = if (showAll) allItems else pageItems
    var selectedCategory by remember(items) {
        val initial = when {
            items.any { it.category == MediaCategory.VIDEO } -> MediaCategory.VIDEO
            items.any { it.category == MediaCategory.STREAM } -> MediaCategory.STREAM
            items.any { it.category == MediaCategory.AUDIO } -> MediaCategory.AUDIO
            items.any { it.category == MediaCategory.SUBTITLE } -> MediaCategory.SUBTITLE
            else -> MediaCategory.VIDEO
        }
        mutableStateOf(initial)
    }
    var showAddUrl by remember { mutableStateOf(false) }
    var manualUrl by remember { mutableStateOf("") }

    val videos = remember(items) { items.filter { it.category == MediaCategory.VIDEO } }
    val audios = remember(items) { items.filter { it.category == MediaCategory.AUDIO } }
    val streams = remember(items) { items.filter { it.category == MediaCategory.STREAM } }
    val subtitles = remember(items) { items.filter { it.category == MediaCategory.SUBTITLE } }

    val displayed = when (selectedCategory) {
        MediaCategory.VIDEO -> videos
        MediaCategory.AUDIO -> audios
        MediaCategory.STREAM -> streams
        MediaCategory.SUBTITLE -> subtitles
        MediaCategory.OTHER -> items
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = if (isPrivate) palette.privateAccent else palette.accentBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Media Radar",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Rescan page",
                        onClick = onRescan,
                        showSurface = true,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("media_rescan_button")
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.AddLink,
                        contentDescription = "Paste media URL",
                        onClick = { showAddUrl = !showAddUrl },
                        active = showAddUrl,
                        showSurface = true,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("media_add_url_toggle")
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.action_downloads),
                        onClick = onOpenDownloads,
                        showSurface = true,
                        iconSize = 18.dp
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = onDismiss
                    )
                }
            }

            // Scope toggle + WebExtension scanner status
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassChip(
                        label = "This Page (${pageItems.size})",
                        selected = !showAll,
                        onClick = { showAll = false },
                        isPrivate = isPrivate
                    )
                    LiquidGlassChip(
                        label = "All (${allItems.size})",
                        selected = showAll,
                        onClick = { showAll = true },
                        isPrivate = isPrivate
                    )
                }
                LiquidGlassBadge(
                    text = if (radarConnected) "RADAR ON" else "SCANNING",
                    accented = radarConnected,
                    isPrivate = isPrivate
                )
            }

            if (YouTubeMediaParser.isYouTubeUrl(currentPageUrl)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("YouTube video detected", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Use the yt-dlp engine for higher-quality downloads", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = { onDownloadYouTube(currentPageUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Download")
                    }
                }
            }

            if (radarDiagnostic.isNotBlank()) {
                Text(
                    text = radarDiagnostic,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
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
                        placeholder = { Text("https://... (.mp4, .m3u8, .mp3, .vtt)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Test stream URL",
                        onClick = {
                            if (manualUrl.isNotBlank()) {
                                onTestManualUrl(manualUrl)
                            }
                        },
                        showSurface = true,
                        iconSize = 20.dp,
                        modifier = Modifier.testTag("media_test_manual_url_button")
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
                        Text("Grab")
                    }
                }
            }

            // Category chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassChip(
                    label = "Video (${videos.size})",
                    selected = selectedCategory == MediaCategory.VIDEO,
                    onClick = { selectedCategory = MediaCategory.VIDEO },
                    icon = Icons.Rounded.VideoFile,
                    isPrivate = isPrivate
                )
                LiquidGlassChip(
                    label = "Audio (${audios.size})",
                    selected = selectedCategory == MediaCategory.AUDIO,
                    onClick = { selectedCategory = MediaCategory.AUDIO },
                    icon = Icons.Rounded.AudioFile,
                    isPrivate = isPrivate
                )
                LiquidGlassChip(
                    label = "Streams (${streams.size})",
                    selected = selectedCategory == MediaCategory.STREAM,
                    onClick = { selectedCategory = MediaCategory.STREAM },
                    icon = Icons.Rounded.Stream,
                    isPrivate = isPrivate
                )
                LiquidGlassChip(
                    label = "Subtitles (${subtitles.size})",
                    selected = selectedCategory == MediaCategory.SUBTITLE,
                    onClick = { selectedCategory = MediaCategory.SUBTITLE },
                    icon = Icons.Rounded.Subtitles,
                    isPrivate = isPrivate
                )
            }

            if (selectedCategory == MediaCategory.SUBTITLE && subtitles.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Download all as $defaultSubtitleFormat",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accentBright,
                        modifier = Modifier
                            .clip(RoundedCornerShape(GlassShapes.Pill))
                            .background(palette.accentContainer)
                            .clickable { onDownloadAllSubtitles(subtitles, defaultSubtitleFormat) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (displayed.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(palette.accentContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "No ${selectedCategory.name.lowercase()} detected yet",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Play accessible media on any site or tap the link icon above to paste a direct MP4, M3U8, MP3, or VTT URL. DRM-protected services are not downloadable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(displayed, key = { it.id }) { media ->
                        MediaResourceCard(
                            item = media,
                            isProbing = probingHlsId == media.id,
                            isPrivate = isPrivate,
                            onDownload = onDownload,
                            onPreview = onPreview,
                            onSendToTelegram = onSendToTelegram,
                            onProbeHls = onProbeHls,
                            onCopyUrl = onCopyUrl,
                            onShareUrl = onShareUrl
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaResourceCard(
    item: DetectedMediaItem,
    isProbing: Boolean,
    isPrivate: Boolean,
    onDownload: (url: String, title: String, category: MediaCategory, formatLabel: String, pageUrl: String, convertSubTo: String?) -> Unit,
    onPreview: (url: String, title: String, formatLabel: String, pageUrl: String, category: MediaCategory) -> Unit,
    onSendToTelegram: (url: String, title: String, formatLabel: String, pageUrl: String) -> Unit,
    onProbeHls: (DetectedMediaItem) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String, String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    val canStream = !item.isDrmOrEncrypted && StreamPreviewHelper.isStreamable(item.category, item.formatLabel, item.url)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GlassShapes.CardMedium,
        isPrivate = isPrivate,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = if (canStream) {
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onPreview(item.url, item.title, item.formatLabel, item.pageUrl, item.category)
                        }
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (item.category) {
                            MediaCategory.VIDEO -> Icons.Rounded.VideoFile
                            MediaCategory.AUDIO -> Icons.Rounded.AudioFile
                            MediaCategory.STREAM -> Icons.Rounded.Stream
                            MediaCategory.SUBTITLE -> Icons.Rounded.Subtitles
                            MediaCategory.OTHER -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.sourceHost.ifBlank { item.url },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        LiquidGlassBadge(text = item.formatLabel, isPrivate = isPrivate)
                        if (item.resolution.isNotBlank()) {
                            LiquidGlassBadge(text = item.resolution, accented = false)
                        }
                        if (item.durationSec > 0) {
                            LiquidGlassBadge(text = MediaFormatHelper.formatDuration(item.durationSec), accented = false)
                        }
                        if (item.sizeBytes > 0L) {
                            LiquidGlassBadge(text = MediaFormatHelper.formatBytes(item.sizeBytes), accented = false)
                        }
                        if (item.language.isNotBlank()) {
                            LiquidGlassBadge(text = item.language.uppercase(), accented = false)
                        }
                    }
                }
            }

            if (item.isDrmOrEncrypted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.error.copy(alpha = 0.14f))
                        .border(0.8.dp, palette.error.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.error, modifier = Modifier.size(14.dp))
                    Text(
                        text = "DRM / encrypted stream — cannot be downloaded directly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.error
                    )
                }
            } else if (item.isTemporaryUrl) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Signed/temporary link — may require the active browser session.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.warning
                    )
                }
            }

            // HLS Variant Selector when probed
            if (item.variants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Available HLS Qualities (saves as .TS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    item.variants.take(4).forEach { variant ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.glassFillSubtle)
                                .clickable {
                                    onDownload(variant.url, "${item.title}_${variant.resolution.ifBlank { "hls" }}", MediaCategory.STREAM, "TS", item.pageUrl, null)
                                }
                                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = variant.qualityLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            LiquidGlassIconButton(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = "Stream ${variant.qualityLabel}",
                                onClick = {
                                    onPreview(
                                        variant.url,
                                        "${item.title} (${variant.resolution.ifBlank { "HLS" }})",
                                        "M3U8",
                                        item.pageUrl,
                                        MediaCategory.STREAM
                                    )
                                },
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("media_variant_stream_button")
                            )
                            LiquidGlassIconButton(
                                icon = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send ${variant.qualityLabel} to @ReelRelay_yt_bot",
                                onClick = {
                                    onSendToTelegram(
                                        variant.url,
                                        "${item.title} (${variant.resolution.ifBlank { "HLS" }})",
                                        "M3U8",
                                        item.pageUrl
                                    )
                                },
                                iconSize = 16.dp,
                                modifier = Modifier.testTag("media_variant_telegram_button")
                            )
                            LiquidGlassIconButton(
                                icon = Icons.Rounded.Download,
                                contentDescription = "Download variant",
                                onClick = {
                                    onDownload(variant.url, "${item.title}_${variant.resolution.ifBlank { "hls" }}", MediaCategory.STREAM, "TS", item.pageUrl, null)
                                },
                                iconSize = 18.dp
                            )
                        }
                    }
                }
            }

            if (item.hlsSubtitles.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.hlsSubtitles.forEach { track ->
                        Text(
                            text = "Sub: ${track.name} (${track.language})",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accentBright,
                            modifier = Modifier
                                .clip(RoundedCornerShape(GlassShapes.Pill))
                                .background(palette.accentContainer)
                                .clickable {
                                    onDownload(track.url, "${item.title}_${track.language}", MediaCategory.SUBTITLE, "VTT", item.pageUrl, null)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Primary action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.isDrmOrEncrypted) {
                    if (canStream) {
                        Button(
                            onClick = {
                                onPreview(item.url, item.title, item.formatLabel, item.pageUrl, item.category)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentContainer,
                                contentColor = palette.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("media_stream_test_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stream", maxLines = 1)
                        }
                    }

                    if (item.formatLabel == "M3U8" && item.variants.isEmpty()) {
                        Button(
                            onClick = { onProbeHls(item) },
                            enabled = !isProbing,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentContainer, contentColor = palette.textPrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isProbing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                            } else {
                                Text("Inspect", maxLines = 1)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onDownload(item.url, item.title, item.category, item.formatLabel, item.pageUrl, null)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", maxLines = 1)
                    }

                    if (item.category == MediaCategory.SUBTITLE && (item.formatLabel == "VTT" || item.formatLabel == "SRT")) {
                        val target = if (item.formatLabel == "VTT") "SRT" else "VTT"
                        Button(
                            onClick = {
                                onDownload(item.url, item.title, MediaCategory.SUBTITLE, item.formatLabel, item.pageUrl, target)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentContainer, contentColor = palette.textPrimary)
                        ) {
                            Text("→ $target")
                        }
                    }
                }

                if (!item.isDrmOrEncrypted && com.example.telegram.ReelRelayParser.isValidHttpUrl(item.url)) {
                    LiquidGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send link to @ReelRelay_yt_bot",
                        onClick = {
                            onSendToTelegram(item.url, item.title, item.formatLabel, item.pageUrl)
                        },
                        showSurface = true,
                        iconSize = 16.dp,
                        modifier = Modifier.testTag("media_send_telegram_button")
                    )
                }
                LiquidGlassIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy_url),
                    onClick = { onCopyUrl(item.url) },
                    showSurface = true,
                    iconSize = 16.dp
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.action_share),
                    onClick = { onShareUrl(item.title, item.url) },
                    showSurface = true,
                    iconSize = 16.dp
                )
            }
        }
    }
}
