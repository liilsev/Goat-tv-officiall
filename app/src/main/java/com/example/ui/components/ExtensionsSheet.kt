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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
    isPrivate: Boolean,
    onToggleExtension: (String, Boolean) -> Unit,
    onInstallFromUrl: (String) -> Unit,
    addons: List<MozillaAddon>,
    isSearching: Boolean,
    onSearchAddons: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var xpiUrl by remember { mutableStateOf("") }
    var storeQuery by remember { mutableStateOf("uBlock Origin") }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Extensions",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    showSurface = true
                )
            }

            // Official Mozilla Add-ons catalog
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MOZILLA FIREFOX ADD-ONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentBright
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = storeQuery,
                            onValueChange = { storeQuery = it },
                            placeholder = { Text("Search extensions") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !isSearching,
                            onClick = { onSearchAddons(storeQuery) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text(if (isSearching) "Searching…" else "Search") }
                    }
                    Text(
                        "Only Mozilla-signed XPI packages are installable. Some Firefox extensions or APIs may not work in GeckoView.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    addons.forEach { addon ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(addon.name, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                                Text(addon.summary, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                Text("v${addon.version}", color = palette.textTertiary, style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { onInstallFromUrl(addon.installUrl) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                            ) { Text("Add") }
                        }
                    }
                }
            }

            // Install .xpi URL row
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "INSTALL GECKOVIEW WEBEXTENSION (.XPI)",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentBright
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = xpiUrl,
                            onValueChange = { xpiUrl = it },
                            placeholder = { Text("https://addons.mozilla.org/...xpi") },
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
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) {
                            Text("Install")
                        }
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(extensions, key = { it.id }) { ext ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = GlassShapes.CardMedium,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(palette.accentContainer, CircleShape)
                                    .border(0.8.dp, palette.accentBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(ext.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    if (ext.isBuiltIn) LiquidGlassBadge(text = "BUILT-IN")
                                }
                                Text(ext.description, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                                Text(
                                    text = "v${ext.version} • Perms: ${ext.permissions.joinToString(", ").ifBlank { "standard" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = ext.enabled,
                                onCheckedChange = { onToggleExtension(ext.id, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.accentBright
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
