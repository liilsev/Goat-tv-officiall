package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.PageElement
import com.example.ui.designsystem.LocalGlassPalette

/** Options for a long-pressed link or picture. */
@Composable
fun LinkMenu(
    target: PageElement,
    onDismiss: () -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onDownloadPicture: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    fun copy(text: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Goat Browser", text))
    }

    val options = buildList<Pair<String, () -> Unit>> {
        target.linkUrl?.let { link ->
            add("Open link in new page" to { onOpenInNewTab(link) })
            add("Copy link address" to { copy(link) })
            if (target.linkText.isNotBlank()) add("Copy link text" to { copy(target.linkText) })
        }
        target.imageUrl?.let { image ->
            if (image.startsWith("http://") || image.startsWith("https://")) {
                add("Download picture" to onDownloadPicture)
                add("Open picture in new page" to { onOpenInNewTab(image) })
                add("Copy picture address" to { copy(image) })
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.glassFillElevated,
        title = {
            Text(
                target.linkUrl ?: target.imageUrl.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column {
                options.forEach { (label, action) ->
                    Text(
                        label,
                        color = palette.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                action()
                            }
                            .padding(vertical = 14.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = palette.accentBright) } }
    )
}
