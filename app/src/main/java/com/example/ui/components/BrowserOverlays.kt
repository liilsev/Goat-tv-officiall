package com.example.ui.components

import com.example.ui.designsystem.Wallpaper
import com.example.ui.designsystem.LocalWallpaper
import com.example.ui.designsystem.rememberWallpaper
import com.example.ui.designsystem.LocalWallpaperColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.verticalScroll
import com.example.ui.designsystem.CornerStyle
import com.example.ui.designsystem.GlassStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import com.example.ui.designsystem.ColorTheme
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ChromeReaderMode
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PictureInPicture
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
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.PermissionStatusItem
import com.example.browser.SearchEngine
import com.example.browser.TelegramLinkState
import com.example.data.BookmarkEntity
import com.example.data.ClosedTabEntity
import com.example.data.HistoryEntity
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassChip
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassSheetContainer
import com.example.ui.designsystem.LiquidGlassToggleRow
import com.example.ui.designsystem.LocalGlassPalette
import com.example.ui.designsystem.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BrowserMenuSheet(
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    mediaCount: Int,
    downloadsCount: Int,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onFindInPage: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onOpenMediaRadar: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onSavePdf: () -> Unit = {},
    onPrint: () -> Unit = {},
    onReaderMode: () -> Unit = {},
    onTranslate: () -> Unit = {},
    onAddShortcut: () -> Unit = {},
    onInstallApp: () -> Unit = {},
    siteBlocking: Boolean? = null,
    onToggleSiteBlocking: () -> Unit = {},
    adBlockerOn: Boolean = false,
    onToggleAdBlocker: () -> Unit = {},
) {
    LiquidGlassSheetContainer(isPrivate = activeTab.isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GoatAccountCard(isPrivate = activeTab.isPrivate, onOpen = onOpenAccount)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuActionTile(Icons.Rounded.Add, "New Tab", onNewTab, false, modifier = Modifier.weight(1f))
                MenuActionTile(Icons.Rounded.VisibilityOff, "Private", onNewPrivateTab, true, modifier = Modifier.weight(1f))
                if (activeTab.isWebUrl) {
                    MenuActionTile(
                        if (isBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        if (isBookmarked) "Saved" else "Bookmark",
                        onToggleBookmark,
                        activeTab.isPrivate,
                        active = isBookmarked,
                        modifier = Modifier.weight(1f)
                    )
                    MenuActionTile(Icons.Rounded.Share, "Share", onShareUrl, activeTab.isPrivate, modifier = Modifier.weight(1f))
                }
            }

            val entries = buildList {
                add(MenuEntry(Icons.Rounded.Radar, "Media Radar", onOpenMediaRadar, if (mediaCount > 0) "$mediaCount" else null, "menu_media_item"))
                add(MenuEntry(Icons.Rounded.Download, stringResource(R.string.action_downloads), onOpenDownloads, if (downloadsCount > 0) "$downloadsCount" else null, "menu_downloads_item"))
                add(MenuEntry(Icons.Rounded.Bookmarks, stringResource(R.string.action_bookmarks), onOpenBookmarks))
                add(MenuEntry(Icons.Rounded.History, stringResource(R.string.action_history), onOpenHistory))
                add(MenuEntry(Icons.Rounded.Extension, "Extensions", onOpenExtensions))
                add(MenuEntry(Icons.Rounded.Block, "Ad blocker", onToggleAdBlocker, if (adBlockerOn) "ON" else "OFF"))
                if (activeTab.isWebUrl) {
                    add(MenuEntry(Icons.Rounded.DesktopWindows, stringResource(R.string.action_desktop_mode), onToggleDesktopMode, if (activeTab.desktopMode) "ON" else "OFF"))
                    if (siteBlocking != null) {
                        add(MenuEntry(Icons.Rounded.Shield, "Block ads here", onToggleSiteBlocking, if (siteBlocking) "ON" else "OFF"))
                    }
                    add(MenuEntry(Icons.Rounded.FindInPage, stringResource(R.string.action_find_in_page), onFindInPage))
                    add(MenuEntry(Icons.Rounded.ContentCopy, stringResource(R.string.action_copy_url), onCopyUrl))
                    add(MenuEntry(Icons.Rounded.AddToHomeScreen, "Add to home screen", onAddShortcut))
                    add(MenuEntry(Icons.Rounded.InstallMobile, "Install app", onInstallApp))
                    add(MenuEntry(Icons.Rounded.ChromeReaderMode, "Reader mode", onReaderMode))
                    add(MenuEntry(Icons.Rounded.Translate, "Translate", onTranslate))
                    add(MenuEntry(Icons.Rounded.PictureAsPdf, "Save as PDF", onSavePdf))
                    add(MenuEntry(Icons.Rounded.Print, "Print", onPrint))
                }
                add(MenuEntry(Icons.Rounded.Settings, stringResource(R.string.action_settings), onOpenSettings, tag = "menu_settings_item"))
            }
            entries.chunked(3).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { MenuGridCard(it, activeTab.isPrivate, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private class MenuEntry(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val badge: String? = null,
    val tag: String = "",
)

@Composable
private fun MenuGridCard(entry: MenuEntry, isPrivate: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright
    LiquidGlassCard(
        modifier = modifier.height(104.dp).clickable(onClick = entry.onClick).testTag(entry.tag),
        cornerRadius = GlassShapes.CardSmall,
        isPrivate = isPrivate,
        contentPadding = PaddingValues(6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(entry.icon, null, tint = accent, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(6.dp))
            Text(entry.label, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, textAlign = TextAlign.Center, maxLines = 2)
            entry.badge?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = accent) }
        }
    }
}

@Composable
private fun MenuActionTile(icon: ImageVector, label: String, onClick: () -> Unit, isPrivate: Boolean, active: Boolean = false, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(GlassShapes.CardSmall))
            .background(if (active || isPrivate) (if (isPrivate) palette.privateContainer else palette.accentContainer) else palette.glassFillSubtle)
            .border(0.8.dp, if (active || isPrivate) accent.copy(alpha = 0.55f) else palette.hairlineBorder, RoundedCornerShape(GlassShapes.CardSmall))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active || isPrivate) accent else palette.textPrimary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MenuRowItem(icon: ImageVector, label: String, onClick: () -> Unit, isPrivate: Boolean, trailingBadge: String? = null, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (isPrivate) palette.privateAccent else palette.accentBright, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = palette.textPrimary, modifier = Modifier.weight(1f))
        if (trailingBadge != null) {
            LiquidGlassBadge(text = trailingBadge, accented = trailingBadge != "OFF", isPrivate = isPrivate)
        }
    }
}

@Composable
fun BookmarksSheet(
    bookmarks: List<BookmarkEntity>,
    isPrivate: Boolean,
    onOpenUrl: (String) -> Unit,
    onSaveBookmark: (title: String, url: String, folder: String, id: Long) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }
    var editing by remember { mutableStateOf<BookmarkEntity?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    val folders = remember(bookmarks) { listOf("All") + bookmarks.map { it.folder }.distinct().sorted() }
    val filtered = remember(bookmarks, query, selectedFolder) {
        bookmarks.filter { bm ->
            val matchFolder = selectedFolder == "All" || bm.folder == selectedFolder
            val matchQuery = query.isBlank() || bm.title.contains(query, true) || bm.url.contains(query, true)
            matchFolder && matchQuery
        }
    }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.action_bookmarks), style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                Row {
                    LiquidGlassIconButton(Icons.Rounded.Add, "Add bookmark", { showAdd = true }, showSurface = true, iconSize = 18.dp)
                    LiquidGlassIconButton(Icons.Rounded.Close, stringResource(R.string.action_close), onDismiss)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search bookmarks") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            )

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                folders.forEach { folder ->
                    LiquidGlassChip(label = folder, selected = selectedFolder == folder, onClick = { selectedFolder = folder }, isPrivate = isPrivate)
                }
            }

            if (filtered.isEmpty()) {
                EmptySheetPlaceholder(Icons.Rounded.Bookmarks, stringResource(R.string.label_no_bookmarks), "Save and organize pages into custom folders.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(filtered, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(GlassShapes.CardSmall))
                                .background(palette.glassFillSubtle)
                                .border(0.8.dp, palette.hairlineBorder, RoundedCornerShape(GlassShapes.CardSmall))
                                .clickable { onOpenUrl(item.url) }
                                .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Bookmarks, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.folder} • ${item.url}", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            LiquidGlassIconButton(Icons.Rounded.Edit, "Edit", { editing = item }, iconSize = 16.dp)
                            LiquidGlassIconButton(Icons.Rounded.DeleteOutline, stringResource(R.string.action_delete), { onDelete(item.id) }, iconSize = 18.dp)
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editing != null) {
        val target = editing
        var title by remember(target?.id) { mutableStateOf(target?.title.orEmpty()) }
        var url by remember(target?.id) { mutableStateOf(target?.url.orEmpty()) }
        var folder by remember(target?.id) { mutableStateOf(target?.folder ?: "Favorites") }

        AlertDialog(
            onDismissRequest = { showAdd = false; editing = null },
            containerColor = palette.glassFillElevated,
            title = { Text(if (target == null) "New Bookmark" else "Edit Bookmark", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (url.isNotBlank()) onSaveBookmark(title, url, folder, target?.id ?: 0L)
                        showAdd = false; editing = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false; editing = null }) { Text(stringResource(R.string.action_cancel), color = palette.textSecondary) }
            }
        )
    }
}

@Composable
fun HistorySheet(
    history: List<HistoryEntity>,
    closedTabs: List<ClosedTabEntity>,
    isPrivate: Boolean,
    onOpenUrl: (String) -> Unit,
    onRestoreClosedTab: (ClosedTabEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(history, query) {
        if (query.isBlank()) history else history.filter { it.title.contains(query, true) || it.url.contains(query, true) }
    }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.action_history), style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (history.isNotEmpty()) {
                        LiquidGlassIconButton(Icons.Rounded.DeleteSweep, "Clear history", onClearAll, tintOverride = palette.error, iconSize = 20.dp)
                    }
                    LiquidGlassIconButton(Icons.Rounded.Close, stringResource(R.string.action_close), onDismiss)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search history") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            )

            if (closedTabs.isNotEmpty() && query.isBlank()) {
                Text("RECENTLY CLOSED", style = MaterialTheme.typography.labelSmall, color = palette.accentBright, modifier = Modifier.padding(vertical = 4.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    closedTabs.take(6).forEach { tab ->
                        LiquidGlassChip(label = tab.title.take(18), selected = false, onClick = { onRestoreClosedTab(tab) }, icon = Icons.Rounded.Restore, isPrivate = isPrivate)
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptySheetPlaceholder(Icons.Rounded.History, stringResource(R.string.label_no_history), "Normal tabs log here. Private tabs are never recorded.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(filtered, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(GlassShapes.CardSmall))
                                .background(palette.glassFillSubtle)
                                .border(0.8.dp, palette.hairlineBorder, RoundedCornerShape(GlassShapes.CardSmall))
                                .clickable { onOpenUrl(item.url) }
                                .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(timeFormat.format(Date(item.visitedAt)), style = MaterialTheme.typography.labelSmall, color = palette.accentBright)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.url, style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            LiquidGlassIconButton(Icons.Rounded.DeleteOutline, stringResource(R.string.action_delete), { onDelete(item.id) }, iconSize = 18.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSheet(
    themeMode: ThemeMode,
    searchEngine: SearchEngine,
    trackingProtectionEnabled: Boolean,
    blockThirdPartyCookies: Boolean,
    javaScriptEnabled: Boolean,
    showClockOnHome: Boolean,
    showRecentOnHome: Boolean,
    useWallpaperOnHome: Boolean,
    mediaRadarEnabled: Boolean,
    mediaAutoBadge: Boolean,
    useAppVideoPlayer: Boolean = false,
    barAtTop: Boolean = false,
    fixedAddressBar: Boolean = true,
    defaultVideoQuality: String,
    defaultSubtitleFormat: String,
    engineVersionLabel: String,
    engineReady: Boolean,
    isPrivate: Boolean,
    permissionStatuses: List<PermissionStatusItem> = emptyList(),
    telegramState: TelegramLinkState = TelegramLinkState(),
    onLinkTelegram: () -> Unit = {},
    onVerifyTelegram: () -> Unit = {},
    onRefreshTelegramAdmin: () -> Unit = {},
    onSendTelegramTest: () -> Unit = {},
    onUnlinkTelegram: () -> Unit = {},
    onRequestPermissionGroup: (List<String>) -> Unit = {},
    onGrantAllPermissions: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onSetThemeMode: (ThemeMode) -> Unit,
    colorTheme: ColorTheme = ColorTheme.PURPLE,
    onSetColorTheme: (ColorTheme) -> Unit = {},
    onSetGlassStyle: (GlassStyle) -> Unit = {},
    onSetCornerStyle: (CornerStyle) -> Unit = {},
    onSetWallpaper: (Wallpaper) -> Unit = {},
    themeFollowsWallpaper: Boolean = false,
    onSetThemeFollowsWallpaper: (Boolean) -> Unit = {},
    onSetWallpaperColor: (Int) -> Unit = {},
    onPickWallpaper: (android.net.Uri) -> Unit = {},
    wallpaperOnSites: Boolean = false,
    onSetWallpaperOnSites: (Boolean) -> Unit = {},
    onSetSearchEngine: (SearchEngine) -> Unit,
    onSetTrackingProtection: (Boolean) -> Unit,
    onSetBlockThirdPartyCookies: (Boolean) -> Unit,
    onSetJavaScriptEnabled: (Boolean) -> Unit,
    onSetShowClock: (Boolean) -> Unit,
    onSetShowRecent: (Boolean) -> Unit,
    onSetUseWallpaper: (Boolean) -> Unit,
    onSetMediaRadarEnabled: (Boolean) -> Unit,
    onSetMediaAutoBadge: (Boolean) -> Unit,
    onSetUseAppVideoPlayer: (Boolean) -> Unit = {},
    onSetBarAtTop: (Boolean) -> Unit = {},
    onSetFixedAddressBar: (Boolean) -> Unit = {},
    pipOnLeave: Boolean = false,
    backgroundPlay: Boolean = false,
    onSetPipOnLeave: (Boolean) -> Unit = {},
    onSetBackgroundPlay: (Boolean) -> Unit = {},
    onSetDefaultVideoQuality: (String) -> Unit,
    onSetDefaultSubtitleFormat: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SheetHeader(stringResource(R.string.action_settings), onDismiss) }

            // GENERAL: Appearance
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        var showAppearance by rememberSaveable { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAppearance = !showAppearance }
                                .testTag("appearance_toggle"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("GENERAL • APPEARANCE", style = MaterialTheme.typography.labelMedium, color = palette.accentBright, modifier = Modifier.weight(1f))
                            Text(if (showAppearance) "▲" else "▼", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        }
                        AnimatedVisibility(visible = showAppearance) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                LiquidGlassChip(
                                    label = mode.label,
                                    selected = themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    icon = when (mode) {
                                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                        ThemeMode.SYSTEM -> Icons.Rounded.Settings
                                    },
                                    modifier = Modifier.weight(1f).testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }
                        ThemePicker(if (themeFollowsWallpaper) ColorTheme.WALLPAPER else colorTheme, onSetColorTheme)
                        LiquidGlassToggleRow(Icons.Rounded.Palette, "Theme follows wallpaper", "Colors, dark and light come from your wallpaper", themeFollowsWallpaper, onSetThemeFollowsWallpaper)
                        WallpaperPicker(LocalWallpaper.current, onSetWallpaper, onSetWallpaperColor, onPickWallpaper)
                        LiquidGlassToggleRow(Icons.Rounded.Wallpaper, "Wallpaper on websites", "Show it behind pages with a plain background", wallpaperOnSites, onSetWallpaperOnSites)
                        Text("Glass style", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        GlassStyle.entries.chunked(3).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { style ->
                                    LiquidGlassChip(style.label, palette.glassStyle == style, { onSetGlassStyle(style) }, modifier = Modifier.weight(1f))
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Text("Corners", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CornerStyle.entries.forEach { style ->
                                LiquidGlassChip(style.label, palette.cornerStyle == style, { onSetCornerStyle(style) }, modifier = Modifier.weight(1f))
                            }
                        }
                        }
                        }
                    }
                }
            }

            item { BrowserExtrasCard() }

            // PLAYBACK
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
                    Column {
                        LiquidGlassToggleRow(Icons.Rounded.PictureInPicture, "Picture-in-Picture", "Keep a full-screen video floating when you leave", pipOnLeave, onSetPipOnLeave)
                        LiquidGlassToggleRow(Icons.Rounded.Headphones, "Background Playback & Player", "Screen-off audio with thumbnail player controls", backgroundPlay, onSetBackgroundPlay)
                    }
                }
            }

            // BAR POSITION
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("TOOLBAR POSITION", style = MaterialTheme.typography.labelMedium, color = palette.accentBright)
                        Text("Show the toolbar at the bottom, or at the top under the status bar.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        LiquidGlassToggleRow(Icons.Rounded.Shield, "Keep Toolbar Fixed", "Keep the entire browser toolbar visible while scrolling pages", fixedAddressBar, onSetFixedAddressBar)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidGlassChip("Bottom", !barAtTop, { onSetBarAtTop(false) }, modifier = Modifier.weight(1f))
                            LiquidGlassChip("Top", barAtTop, { onSetBarAtTop(true) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // DOWNLOADS & MEDIA
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("DOWNLOADS & MEDIA RADAR", style = MaterialTheme.typography.labelMedium, color = palette.accentBright, modifier = Modifier.padding(horizontal = 4.dp))
                        LiquidGlassToggleRow(Icons.Rounded.Radar, "Auto Media Detection", "Detect videos over 1 MB, streams, audio & subtitles", mediaRadarEnabled, onSetMediaRadarEnabled)
                        LiquidGlassToggleRow(Icons.Rounded.SmartDisplay, "Play Videos in App Player", "Replace site video players in place with Goat player", useAppVideoPlayer, onSetUseAppVideoPlayer)
                        LiquidGlassToggleRow(Icons.Rounded.NotificationsActive, "Bottom Bar Detector Badge", "Show detected media count silently inside the bottom bar", mediaAutoBadge, onSetMediaAutoBadge)
                        Text("Default video quality", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Highest", "1080p", "720p").forEach { q ->
                                LiquidGlassChip(q, defaultVideoQuality == q, { onSetDefaultVideoQuality(q) }, modifier = Modifier.weight(1f))
                            }
                        }
                        Text("Default subtitle export", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SRT", "VTT", "Original").forEach { fmt ->
                                LiquidGlassChip(fmt, defaultSubtitleFormat == fmt, { onSetDefaultSubtitleFormat(fmt) }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // TELEGRAM BOT (@ReelRelay_yt_bot)
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "TELEGRAM • @ReelRelay_yt_bot",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentBright
                                )
                            }
                            LiquidGlassBadge(
                                text = when {
                                    telegramState.isAdmin -> "ADMIN"
                                    telegramState.isLinked -> telegramState.adminStatus.replace("_", " ")
                                    telegramState.botConfigured -> "BOT READY"
                                    else -> "TOKEN NEEDED"
                                },
                                accented = telegramState.isAdmin || (telegramState.botConfigured && telegramState.isLinked),
                                isPrivate = isPrivate
                            )
                        }

                        if (!telegramState.botConfigured) {
                            Text(
                                text = "Connect your Telegram account securely to send links directly to @ReelRelay_yt_bot without switching apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }

                        if (telegramState.isLinked) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = buildString {
                                        append(telegramState.displayName.ifBlank { "Telegram User" })
                                        if (telegramState.username.isNotBlank()) append(" (@${telegramState.username})")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "ID: ${telegramState.userId} • ${telegramState.adminReason.ifBlank { telegramState.adminStatus }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (telegramState.isAdmin) palette.success else palette.textSecondary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassChip(
                                    label = "Check Admin",
                                    selected = false,
                                    onClick = onRefreshTelegramAdmin,
                                    modifier = Modifier.weight(1f).testTag("telegram_refresh_admin_button"),
                                    isPrivate = isPrivate
                                )
                                LiquidGlassChip(
                                    label = "Test Send",
                                    selected = true,
                                    onClick = onSendTelegramTest,
                                    modifier = Modifier.weight(1f).testTag("telegram_test_send_button"),
                                    isPrivate = isPrivate
                                )
                            }
                            LiquidGlassChip(
                                label = "Unlink Telegram",
                                selected = false,
                                onClick = onUnlinkTelegram,
                                modifier = Modifier.fillMaxWidth().testTag("telegram_unlink_button"),
                                isPrivate = isPrivate
                            )
                        } else {
                            if (telegramState.pairingCode.isNotBlank()) {
                                Text(
                                    text = "Finish the secure Telegram sign-in in your browser, then return to Goat Browser.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            } else {
                                Text(
                                    text = "Sign in once with Telegram. Goat Browser will send download links to your connected ReelRelay chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassChip(
                                    label = "Link Telegram",
                                    selected = true,
                                    onClick = onLinkTelegram,
                                    modifier = Modifier.weight(1f).testTag("telegram_link_button"),
                                    isPrivate = isPrivate
                                )
                                LiquidGlassChip(
                                    label = if (telegramState.isBusy) "Checking…" else "Verify Link",
                                    selected = false,
                                    onClick = onVerifyTelegram,
                                    modifier = Modifier.weight(1f).testTag("telegram_verify_button"),
                                    isPrivate = isPrivate
                                )
                            }
                        }
                    }
                }
            }

            // PERMISSIONS (Combined Single Toggle)
            item {
                val grantedCount = permissionStatuses.count { it.granted }
                val totalCount = permissionStatuses.size
                val allGranted = totalCount > 0 && grantedCount == totalCount
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
                    Column {
                        LiquidGlassToggleRow(
                            icon = Icons.Rounded.Shield,
                            title = "All App Permissions",
                            subtitle = if (allGranted) {
                                "Notifications, Camera, Mic, Location, Bluetooth & Storage ($grantedCount/$totalCount)"
                            } else {
                                "Enable Notifications, Camera, Mic, Location & Bluetooth ($grantedCount/$totalCount enabled)"
                            },
                            checked = allGranted,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    onGrantAllPermissions()
                                } else {
                                    onOpenAppSettings()
                                }
                            },
                            modifier = Modifier.testTag("all_permissions_toggle")
                        )
                    }
                }
            }

            // PRIVACY & BROWSER
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
                    Column {
                        LiquidGlassToggleRow(Icons.Rounded.Shield, stringResource(R.string.label_tracking_protection), "Block trackers via GeckoView", trackingProtectionEnabled, onSetTrackingProtection)
                        LiquidGlassToggleRow(Icons.Rounded.Cookie, "Block 3rd-Party Cookies", "Restrict cross-site tracking cookies", blockThirdPartyCookies, onSetBlockThirdPartyCookies)
                        LiquidGlassToggleRow(Icons.Rounded.Code, "JavaScript Engine", "Enable dynamic scripts on websites", javaScriptEnabled, onSetJavaScriptEnabled)
                        LiquidGlassToggleRow(Icons.Rounded.Wallpaper, "Homepage Glass Art", "Show liquid refraction wallpaper", useWallpaperOnHome, onSetUseWallpaper)
                        LiquidGlassToggleRow(Icons.Rounded.Schedule, "Homepage Clock", "Show live clock and date", showClockOnHome, onSetShowClock)
                        LiquidGlassToggleRow(Icons.Rounded.History, "Recently Visited", "Show history strip on homepage", showRecentOnHome, onSetShowRecent)
                    }
                }
            }

            // Clear Data
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), onClick = onClearBrowsingData, contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = palette.error, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Clear Browsing Data", style = MaterialTheme.typography.titleMedium, color = palette.error)
                            Text("Erase history, closed tabs, cookies & GeckoView cache", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                }
            }

            // About
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Goat Browser v1.0", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("$engineVersionLabel • MediaStore + MediaMuxer", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                        LiquidGlassBadge(text = if (engineReady) "ACTIVE" else "FALLBACK", accented = engineReady)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetHeader(title: String, onClose: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
        LiquidGlassIconButton(Icons.Rounded.Close, stringResource(R.string.action_close), onClose, showSurface = true)
    }
}

@Composable
private fun EmptySheetPlaceholder(icon: ImageVector, title: String, subtitle: String) {
    val palette = LocalGlassPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(56.dp).background(palette.accentContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(26.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
    }
}

/** All color and white glass themes behind one expandable row. */
@Composable
private fun ThemePicker(selected: ColorTheme, onSelect: (ColorTheme) -> Unit) {
    val palette = LocalGlassPalette.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 8.dp)
            .testTag("theme_picker_toggle"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Themes", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
        Text(selected.label, style = MaterialTheme.typography.labelLarge, color = palette.accentBright)
        Text(if (expanded) "  ▲" else "  ▼", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
    }
    AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Colors" to false, "White glass (always light)" to true).forEach { (title, white) ->
                Text(title, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                ColorTheme.entries.filter { it.whiteGlass == white && it != ColorTheme.WALLPAPER }.chunked(4).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { theme ->
                            Column(
                                modifier = Modifier.weight(1f).clickable { onSelect(theme) }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val colors = when {
                                    theme.whiteGlass -> listOf(Color.White, Color.White, theme.bright)
                                    theme == ColorTheme.AMOLED -> listOf(theme.bright, Color.Black)
                                    else -> listOf(theme.bright, theme.accent)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(Brush.linearGradient(colors), CircleShape)
                                        .border(
                                            width = if (theme == selected) 3.dp else 1.dp,
                                            color = if (theme == selected) palette.textPrimary else palette.hairlineBorder,
                                            shape = CircleShape
                                        )
                                )
                                Text(theme.label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 1)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperPicker(
    selected: Wallpaper,
    onSelect: (Wallpaper) -> Unit,
    onColor: (Int) -> Unit,
    onPick: (android.net.Uri) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val choosePicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPick(uri)
    }
    listOf("Goats" to true, "Wallpaper" to false).forEach { (title, goats) ->
    Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Wallpaper.entries.filter { it.isGoat == goats }.forEach { wallpaper ->
            Column(
                modifier = Modifier
                    .clickable {
                        // "My photo" always opens the gallery, so the picture can be changed.
                        if (wallpaper == Wallpaper.CUSTOM) {
                            choosePicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else {
                            onSelect(wallpaper)
                        }
                    }
                    .testTag("wallpaper_${wallpaper.id}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val picture = rememberWallpaper(wallpaper, palette.isDark, sample = 4)
                val shape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 96.dp)
                        .clip(shape)
                        .border(
                            width = if (wallpaper == selected) 3.dp else 1.dp,
                            color = if (wallpaper == selected) palette.textPrimary else palette.hairlineBorder,
                            shape = shape
                        )
                ) {
                    if (wallpaper == Wallpaper.COLOR) {
                        Box(Modifier.fillMaxSize().background(LocalWallpaperColor.current))
                    }
                    if (picture != null) {
                        Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else if (wallpaper == Wallpaper.CUSTOM) {
                        Text("+", style = MaterialTheme.typography.headlineMedium, color = palette.textSecondary, modifier = Modifier.align(Alignment.Center))
                    }
                }
                Text(wallpaper.label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 1)
            }
        }
    }
    }
    if (selected == Wallpaper.COLOR) ColorChooser(LocalWallpaperColor.current.toArgb(), onColor)
}

private val WALLPAPER_SWATCHES = listOf(
    0xFF000000, 0xFF111827, 0xFF1E3A5F, 0xFF134E4A, 0xFF14532D, 0xFF3B0764, 0xFF500724, 0xFF431407,
    0xFFFFFFFF, 0xFFF5F0E6, 0xFFE0F2FE, 0xFFDCFCE7, 0xFFF3E8FF, 0xFFFCE7F3, 0xFFFFEDD5, 0xFFE5E7EB,
).map { it.toInt() }

/** Ready-made colors, plus sliders for any other color. */
@Composable
private fun ColorChooser(color: Int, onColor: (Int) -> Unit) {
    val palette = LocalGlassPalette.current
    val start = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    var hue by remember(color) { mutableStateOf(start[0]) }
    var saturation by remember(color) { mutableStateOf(start[1]) }
    var brightness by remember(color) { mutableStateOf(start[2]) }
    fun mixed() = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))

    WALLPAPER_SWATCHES.chunked(8).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            row.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(swatch), CircleShape)
                        .border(
                            width = if (swatch == color) 3.dp else 1.dp,
                            color = if (swatch == color) palette.accentBright else palette.hairlineBorder,
                            shape = CircleShape
                        )
                        .clickable { onColor(swatch) }
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(32.dp).background(Color(mixed()), CircleShape).border(1.dp, palette.hairlineBorder, CircleShape))
        Text("Your own color", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
    }
    listOf(
        Triple("Color", hue / 360f) { value: Float -> hue = value * 360f },
        Triple("Strength", saturation) { value: Float -> saturation = value },
        Triple("Light", brightness) { value: Float -> brightness = value },
    ).forEach { (label, value, change) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, modifier = Modifier.width(64.dp))
            Slider(
                value = value,
                onValueChange = change,
                onValueChangeFinished = { onColor(mixed()) },
                modifier = Modifier.weight(1f).testTag("wallpaper_slider_${label.lowercase()}")
            )
        }
    }
}
