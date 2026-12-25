package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LocalGlassPalette

/** The small bottom pop-up for a link: download, stream or send to the ReelRelay bot. */
@Composable
fun LinkActionsSheet(
    url: String,
    onDownload: () -> Unit,
    onStream: () -> Unit,
    onSendToBot: (hashtag: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var pickingCategory by remember(url) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(10.dp)
                // Taps inside the card must not close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            shape = RoundedCornerShape(GlassShapes.SheetTop),
            color = palette.backgroundBase.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, palette.textPrimary.copy(alpha = 0.18f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    url,
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (pickingCategory) {
                    listOf(
                        "Music" to "#music",
                        "VOD" to "#vod",
                        "Short drama" to "#shortdrama",
                        "Series short drama" to "#seriesshortdrama"
                    ).forEach { (label, hashtag) ->
                        GlassAction(label, Modifier.fillMaxWidth()) { onSendToBot(hashtag) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassAction("Download", Modifier.weight(1f), onDownload)
                        GlassAction("Stream", Modifier.weight(1f), onStream)
                    }
                    GlassAction("Send to ReelRelay bot", Modifier.fillMaxWidth()) { pickingCategory = true }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Not now", color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun GlassAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        border = BorderStroke(1.dp, palette.accentBright.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.accent.copy(alpha = 0.22f),
            contentColor = palette.textPrimary
        )
    ) { Text(label) }
}
