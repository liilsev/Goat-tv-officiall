package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.ExtensionEntry
import com.example.browser.MozillaAddon
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassSheetContainer
import com.example.ui.designsystem.LocalGlassPalette

@Composable
fun ExtensionsSheet(
    extensions: List<ExtensionEntry>,
    addonResults: List<MozillaAddon>,
    addonSearchLoading: Boolean,
    addonSearchError: String?,
    isPrivate: Boolean,
    onToggleExtension: (String, Boolean) -> Unit,
    onInstallFromUrl: (String) -> Unit,
    onSearchAddons: (String) -> Unit,
    onInstallAddon: (MozillaAddon) -> Unit,
    onUninstallExtension: (String) -> Unit,
    onOpenExtensionOptions: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var xpiUrl by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Extensions", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    Text("Mozilla Firefox WebExtensions", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    showSurface = true
                )
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("FIND ADD-ONS ON MOZILLA", style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("Search extensions…") }
                        )
                        Button(
                            onClick = { onSearchAddons(searchQuery) },
                            enabled = searchQuery.trim().length >= 2 && !addonSearchLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Search") }
                    }
                    if (addonSearchLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Searching Mozilla Add-ons…", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    addonSearchError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!addonSearchLoading && searchQuery.trim().length >= 2 && addonResults.isEmpty() && addonSearchError == null) {
                        Text("No matching add-ons found.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "Only Mozilla-signed XPI packages can be installed. Android compatibility varies by add-on; GeckoView checks the package and requested permissions before installation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("INSTALL FROM XPI URL", style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = xpiUrl,
                            onValueChange = { xpiUrl = it },
                            placeholder = { Text("https://…/extension.xpi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (xpiUrl.isNotBlank()) {
                                    onInstallFromUrl(xpiUrl)
                                    xpiUrl = ""
                                }
                            },
                            enabled = xpiUrl.trim().startsWith("https://"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Add") }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                if (addonResults.isNotEmpty()) {
                    item {
                        Text("MOZILLA ADD-ONS", style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                    }
                    items(addonResults, key = { "amo-${it.id}" }) { addon ->
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = GlassShapes.CardMedium,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(addon.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    Text(addon.summary.ifBlank { "Firefox WebExtension" }, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 3)
                                    Text("v${addon.version} • ${if (addon.isMozillaSigned) "Mozilla-signed" else "not Mozilla-signed"}", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                                }
                                Button(
                                    onClick = { onInstallAddon(addon) },
                                    enabled = addon.isMozillaSigned,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                                ) { Text("Add") }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("INSTALLED EXTENSIONS", style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                        Text("${extensions.size}", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                    }
                }

                if (extensions.isEmpty()) {
                    item {
                        Text("No extensions installed yet. Search Mozilla Add-ons above or add a signed XPI URL.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }

                items(extensions, key = { it.id }) { ext ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = GlassShapes.CardMedium,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(palette.accentContainer, CircleShape)
                                        .border(0.8.dp, palette.accentBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(ext.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                        if (ext.isBuiltIn) LiquidGlassBadge(text = "BUILT-IN")
                                    }
                                    Text("v${ext.version}", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                                }
                                Switch(
                                    checked = ext.enabled,
                                    onCheckedChange = { onToggleExtension(ext.id, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = palette.accentBright
                                    )
                                )
                            }
                            Text(ext.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            Text(
                                "Permissions: ${ext.permissions.joinToString(", ").ifBlank { "standard" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!ext.optionsUrl.isNullOrBlank()) {
                                    OutlinedButton(onClick = { onOpenExtensionOptions(ext.id) }) { Text("Options") }
                                }
                                if (!ext.isBuiltIn) {
                                    TextButton(onClick = { onUninstallExtension(ext.id) }) {
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
