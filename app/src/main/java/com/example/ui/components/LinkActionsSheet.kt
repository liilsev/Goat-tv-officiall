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
import androidx.compose.material3.Button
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
            color = palette.backgroundBase,
            border = BorderStroke(0.8.dp, palette.hairlineBorder),
            shadowElevation = 16.dp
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
                        Button(onClick = { onSendToBot(hashtag) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDownload, modifier = Modifier.weight(1f)) { Text("Download") }
                        Button(onClick = onStream, modifier = Modifier.weight(1f)) { Text("Stream") }
                    }
                    Button(onClick = { pickingCategory = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Send to ReelRelay bot")
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Not now", color = palette.textPrimary)
                }
            }
        }
    }
}
