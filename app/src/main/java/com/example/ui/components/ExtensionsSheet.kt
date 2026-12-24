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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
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
    recommendedAddons: List<MozillaAddon>,
    recommendedAddonsLoading: Boolean,
    recommendedAddonsError: String?,
    isPrivate: Boolean,
    onToggleExtension: (String, Boolean) -> Unit,
    onInstallFromUrl: (String) -> Unit,
    onSearchAddons: (String) -> Unit,
    onInstallAddon: (MozillaAddon) -> Unit,
    onUninstallExtension: (String) -> Unit,
    onOpenExtensionOptions: (String) -> Unit,
    onSetPrivateAccess: (String, Boolean) -> Unit,
    onUpdatePermissions: (String, List<String>, List<String>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var searchQuery by remember { mutableStateOf("") }
    var xpiUrl by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var expandedIds by remember { mutableStateOf(setOf<String>()) }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 760.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Add-ons", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    Text("Firefox-compatible extensions", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    showSurface = true
                )
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("DISCOVER", style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery, onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            placeholder = { Text("Search Firefox Add-ons") }
                        )
                        Button(
                            onClick = { onSearchAddons(searchQuery) },
                            enabled = searchQuery.trim().length >= 2 && !addonSearchLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Search") }
                    }
                    if (addonSearchLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Searching Mozilla Add-ons…", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    addonSearchError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (addonResults.isNotEmpty()) {
                        Divider(color = palette.accentBorder)
                        Text("SEARCH RESULTS", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                        addonResults.forEach { addon ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(addon.name, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                                    Text(addon.summary.ifBlank { "Firefox WebExtension" }, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    Text("v${addon.version} · Mozilla signed", color = palette.textTertiary, style = MaterialTheme.typography.labelSmall)
                                }
                                Button(onClick = { onInstallAddon(addon) }, enabled = addon.isMozillaSigned,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)) { Text("Install") }
                            }
                            Divider(color = palette.accentBorder)
                        }
                    }
                    Text("Add-ons are installed by GeckoView. Compatibility depends on the APIs an extension uses; desktop-only Firefox add-ons may not work on Android.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (recommendedAddons.isNotEmpty() || recommendedAddonsLoading || recommendedAddonsError != null) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("RECOMMENDED FOR ANDROID", style = MaterialTheme.typography.labelSmall, color = palette.accentBright, modifier = Modifier.weight(1f))
                            Text("Mozilla Add-ons", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                        }
                        if (recommendedAddonsLoading && recommendedAddons.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Loading recommendations…", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        recommendedAddonsError?.let {
                            Text("Could not load recommendations: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { /* retry is triggered when the sheet is reopened */ }) {
                                Text("Reopen Add-ons to retry")
                            }
                        }
                        recommendedAddons.forEach { addon ->
                            val installed = extensions.firstOrNull {
                                it.id == addon.id || (!it.amoListingUrl.isNullOrBlank() && it.amoListingUrl == addon.listingUrl)
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(38.dp).background(palette.accentContainer, CircleShape)
                                        .border(0.8.dp, palette.accentBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Rounded.Extension, null, tint = palette.accentBright, modifier = Modifier.size(19.dp)) }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(addon.name, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                                    Text(addon.summary.ifBlank { "Android-compatible Firefox extension" }, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    Text(
                                        when {
                                            installed?.enabled == true -> "Installed · Enabled"
                                            installed != null -> "Installed · Disabled"
                                            else -> "Tap switch to install"
                                        },
                                        color = palette.textTertiary, style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Switch(
                                    checked = installed?.enabled == true,
                                    enabled = addon.isMozillaSigned,
                                    onCheckedChange = { enabled ->
                                        if (installed != null) onToggleExtension(installed.id, enabled)
                                        else if (enabled) onInstallAddon(addon)
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.accentBright)
                                )
                            }
                            Divider(color = palette.accentBorder)
                        }
                        if (recommendedAddons.isEmpty() && !recommendedAddonsLoading && recommendedAddonsError == null) {
                            Text("No Android recommendations are available right now. Search Mozilla Add-ons above.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("INSTALLED", style = MaterialTheme.typography.labelSmall, color = palette.accentBright, modifier = Modifier.weight(1f))
                Text("${extensions.size}", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                if (extensions.isEmpty()) {
                    item { Text("No extensions installed. Search Mozilla Add-ons above to get started.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall) }
                }
                items(extensions, key = { it.id }) { ext ->
                    val expanded = ext.id in expandedIds
                    LiquidGlassCard(Modifier.fillMaxWidth(), cornerRadius = GlassShapes.CardMedium, contentPadding = PaddingValues(13.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(42.dp).background(palette.accentContainer, CircleShape)
                                        .border(0.8.dp, palette.accentBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Rounded.Extension, null, tint = palette.accentBright, modifier = Modifier.size(21.dp)) }
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(ext.name, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                                        if (ext.isBuiltIn) LiquidGlassBadge(text = "GOAT")
                                    }
                                    Text("Version ${ext.version}${if (ext.creatorName.isNotBlank()) " · ${ext.creatorName}" else ""}", color = palette.textTertiary, style = MaterialTheme.typography.labelSmall)
                                }
                                Switch(
                                    checked = ext.enabled,
                                    onCheckedChange = { onToggleExtension(ext.id, it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.accentBright)
                                )
                            }
                            Text(ext.description, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { expandedIds = if (expanded) expandedIds - ext.id else expandedIds + ext.id }) {
                                    Text(if (expanded) "Hide details" else "Permissions & details")
                                    Icon(Icons.Rounded.ExpandMore, null, tint = palette.textSecondary)
                                }
                                Spacer(Modifier.weight(1f))
                                if (!ext.optionsUrl.isNullOrBlank()) OutlinedButton(onClick = { onOpenExtensionOptions(ext.id) }) { Text("Options") }
                                if (!ext.isBuiltIn) TextButton(onClick = { onUninstallExtension(ext.id) }) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (expanded) {
                                Divider(color = palette.accentBorder)
                                Text("REQUIRED ACCESS", color = palette.accentBright, style = MaterialTheme.typography.labelSmall)
                                Text((ext.permissions + ext.requiredOrigins).joinToString("\n").ifBlank { "No special permissions declared." },
                                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                                if (ext.optionalPermissions.isNotEmpty() || ext.optionalOrigins.isNotEmpty()) {
                                    Text("OPTIONAL ACCESS", color = palette.accentBright, style = MaterialTheme.typography.labelSmall)
                                    val granted = ext.grantedOptionalPermissions + ext.grantedOptionalOrigins
                                    val available = ext.optionalPermissions + ext.optionalOrigins
                                    available.forEach { permission ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = permission in granted,
                                                onCheckedChange = { checked ->
                                                    val isOrigin = permission in ext.optionalOrigins
                                                    onUpdatePermissions(ext.id,
                                                        if (isOrigin) emptyList() else listOf(permission),
                                                        if (isOrigin) listOf(permission) else emptyList(), checked)
                                                }
                                            )
                                            Text(permission, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Allow in private tabs", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                                        Text("Let this extension run in private browsing", color = palette.textTertiary, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Switch(checked = ext.allowedInPrivateBrowsing, onCheckedChange = { onSetPrivateAccess(ext.id, it) })
                                }
                                Text(
                                    buildString {
                                        append(if (ext.temporary) "Temporary install" else "Persistent install")
                                        if (ext.amoListingUrl != null) append(" · Mozilla Add-ons listing available")
                                    },
                                    color = palette.textTertiary, style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
                item {
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(if (showAdvanced) "Hide advanced install" else "Advanced: install from signed XPI URL")
                    }
                    if (showAdvanced) {
                        OutlinedTextField(value = xpiUrl, onValueChange = { xpiUrl = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            placeholder = { Text("https://…/extension.xpi") })
                        Button(
                            onClick = { onInstallFromUrl(xpiUrl.trim()); xpiUrl = "" },
                            enabled = xpiUrl.trim().startsWith("https://"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Install XPI") }
                    }
                }
            }
        }
    }
}
