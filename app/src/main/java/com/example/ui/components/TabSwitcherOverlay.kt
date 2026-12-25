package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BrowserTab
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBackdrop
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassPill
import com.example.ui.designsystem.LocalGlassPalette

@Composable
fun TabSwitcherOverlay(
    normalTabs: List<BrowserTab>,
    privateTabs: List<BrowserTab>,
    activeTabId: String,
    showingPrivate: Boolean,
    onToggleMode: (Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAllPrivate: () -> Unit,
    onNewTab: (isPrivate: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onCloseAllTabs: () -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    val visibleTabs = if (showingPrivate) privateTabs else normalTabs
    val accent = if (showingPrivate) palette.privateAccent else palette.accentBright

    LiquidGlassBackdrop(
        modifier = modifier.fillMaxSize(),
        isPrivate = showingPrivate,
        blurStrength = 18.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top segmented mode selector + close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassChip(
                        label = "Tabs (${normalTabs.size})",
                        selected = !showingPrivate,
                        onClick = { onToggleMode(false) },
                        icon = Icons.Rounded.Tab,
                        modifier = Modifier.testTag("switcher_normal_chip")
                    )
                    LiquidGlassChip(
                        label = "Private (${privateTabs.size})",
                        selected = showingPrivate,
                        onClick = { onToggleMode(true) },
                        icon = Icons.Rounded.VisibilityOff,
                        isPrivate = true,
                        modifier = Modifier.testTag("switcher_private_chip")
                    )
                }

                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    showSurface = true,
                    isPrivate = showingPrivate,
                    modifier = Modifier.testTag("close_switcher_button")
                )
            }

            if (showingPrivate && privateTabs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sessions clear automatically when closed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(GlassShapes.Pill))
                            .clickable { onCloseAllPrivate() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Close all private tabs",
                            tint = palette.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Clear all",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.error
                        )
                    }
                }
            }

            if (!showingPrivate && normalTabs.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(GlassShapes.Pill))
                            .clickable { onCloseAllTabs() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp))
                        Text("Close all tabs", style = MaterialTheme.typography.labelLarge, color = palette.error)
                    }
                }
            }

            if (visibleTabs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .background(
                                    if (showingPrivate) palette.privateContainer else palette.accentContainer,
                                    CircleShape
                                )
                                .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (showingPrivate) Icons.Rounded.VisibilityOff else Icons.Rounded.Tab,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = if (showingPrivate) "No private tabs open" else stringResource(R.string.label_no_tabs),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (showingPrivate) {
                                "Open a private tab to browse without saving history or cookies."
                            } else {
                                "Tap New tab to start browsing."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visibleTabs, key = { it.id }) { tab ->
                        TabGlassCard(
                            tab = tab,
                            isActive = tab.id == activeTabId,
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) }
                        )
                    }
                }
            }

            // Bottom floating New Tab pill bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPill(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("new_tab_button"),
                    elevated = true,
                    accented = !showingPrivate,
                    isPrivate = false,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    onClick = { onNewTab(false) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_new_tab),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                    }
                }

                LiquidGlassPill(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("new_private_tab_button"),
                    elevated = true,
                    accented = showingPrivate,
                    isPrivate = true,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    onClick = { onNewTab(true) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = palette.privateAccent,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_new_private_tab),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabGlassCard(
    tab: BrowserTab,
    isActive: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (tab.isPrivate) palette.privateAccent else palette.accentBright

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .testTag("tab_card_${tab.id}"),
        cornerRadius = GlassShapes.CardMedium,
        elevated = isActive,
        accented = isActive || tab.isPrivate,
        isPrivate = tab.isPrivate,
        shadowElevation = if (isActive) 18.dp else 8.dp,
        contentPadding = PaddingValues(0.dp),
        onClick = onSelect
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card Header with title & close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (tab.isPrivate) palette.privateContainer.copy(alpha = 0.6f)
                        else palette.glassFillSubtle
                    )
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when {
                        tab.isPrivate -> Icons.Rounded.VisibilityOff
                        tab.isSecure -> Icons.Rounded.Lock
                        else -> Icons.Rounded.Language
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tab.title.ifBlank { "New Tab" },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close_tab),
                    onClick = onClose,
                    iconSize = 16.dp
                )
            }

            // Styled glass page preview body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = if (tab.isPrivate) {
                                listOf(
                                    palette.privateGlow.copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    palette.accentGlow.copy(alpha = if (isActive) 0.34f else 0.16f),
                                    Color.Transparent
                                )
                            }
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (tab.isHomePage) "GOAT HOME" else tab.displayHost,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isActive) {
                            LiquidGlassBadge(
                                text = "ACTIVE",
                                isPrivate = tab.isPrivate
                            )
                        }
                        if (tab.desktopMode) {
                            LiquidGlassBadge(
                                text = "DESKTOP",
                                accented = false,
                                icon = Icons.Rounded.DesktopWindows
                            )
                        }
                    }
                }
            }
        }
    }
}
