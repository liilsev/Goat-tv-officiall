package com.example.ui.components

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.GoatBrowserApp
import com.example.data.BookmarkFile
import com.example.data.BrowserPreferencesState
import com.example.data.PasswordStore
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassToggleRow
import com.example.ui.designsystem.LocalGlassPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun isDefaultBrowser(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_BROWSER) == true

/** Lists saved sign-ins; tapping one offers to delete it. Passwords are never shown. */
private fun showSavedLogins(context: Context) {
    val store = PasswordStore(context)
    val logins = store.all().sortedBy { it.origin }
    val theme = android.R.style.Theme_DeviceDefault_Dialog_Alert
    if (logins.isEmpty()) {
        Toast.makeText(context, "No saved passwords", Toast.LENGTH_SHORT).show()
        return
    }
    val names = logins.map { "${it.origin.substringAfter("://")}\n${it.username}" }.toTypedArray()
    AlertDialog.Builder(context, theme)
        .setTitle("Saved passwords")
        .setItems(names) { _, which ->
            AlertDialog.Builder(context, theme)
                .setTitle("Remove this password?")
                .setMessage(names[which])
                .setPositiveButton("Remove") { _, _ -> store.delete(logins[which].guid) }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        .setNegativeButton("Close", null)
        .show()
}

/** Default browser, privacy switches and bookmark files. */
@Composable
fun BrowserExtrasCard() {
    val context = LocalContext.current
    val app = context.applicationContext as? GoatBrowserApp ?: return
    val settings by app.preferences.stateFlow.collectAsState(initial = BrowserPreferencesState())
    val scope = rememberCoroutineScope()
    val palette = LocalGlassPalette.current
    var isDefault by remember { mutableStateOf(isDefaultBrowser(context)) }

    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = isDefaultBrowser(context)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = runCatching {
                withContext(Dispatchers.IO) {
                    val bookmarks = app.database.bookmarkDao().getAll()
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(BookmarkFile.write(bookmarks).toByteArray())
                    }
                    bookmarks.size
                }
            }.getOrNull()
            say(if (count == null) "Export failed" else "Exported $count bookmarks")
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = runCatching {
                withContext(Dispatchers.IO) {
                    val text = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes().decodeToString() }
                    val known = app.database.bookmarkDao().getAll().mapTo(HashSet()) { it.url }
                    val added = BookmarkFile.read(text).filter { known.add(it.url) }
                    added.forEach { app.database.bookmarkDao().insert(it) }
                    added.size
                }
            }.getOrNull()
            say(if (count == null) "Import failed" else "Imported $count bookmarks")
        }
    }

    @Composable
    fun action(title: String, detail: String, onClick: () -> Unit) {
        Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }

    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
        Column {
            action(
                if (isDefault) "Goat is your default browser" else "Set as default browser",
                if (isDefault) "Links from other apps open here" else "Open links from other apps in Goat",
            ) {
                runCatching {
                    val roles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.getSystemService(RoleManager::class.java)
                    } else {
                        null
                    }
                    if (roles != null && !isDefault && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                    } else {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    }
                }.onFailure { say("Open your phone's default apps settings") }
            }
            LiquidGlassToggleRow(Icons.Rounded.Lock, "HTTPS only", "Only open secure sites", settings.httpsOnly, {
                scope.launch { app.preferences.setHttpsOnly(it) }
            })
            LiquidGlassToggleRow(Icons.Rounded.DeleteSweep, "Clear on restart", "Delete history and cookies each time the browser starts fresh", settings.clearOnExit, {
                scope.launch { app.preferences.setClearOnExit(it) }
            })
            LiquidGlassToggleRow(Icons.Rounded.Search, "Search suggestions", "What you type is sent to DuckDuckGo, never from private tabs", settings.searchSuggestions, {
                scope.launch { app.preferences.setSearchSuggestions(it) }
            })
            LiquidGlassToggleRow(Icons.Rounded.Key, "Save passwords", "Offer to remember sign-ins, stored encrypted on this phone", settings.savePasswords, {
                scope.launch { app.preferences.setSavePasswords(it) }
            })
            action("Saved passwords", "See which sites are saved, and remove them") { showSavedLogins(context) }
            action("Export bookmarks", "Save them to a file other browsers can read") { runCatching { export.launch("bookmarks.html") } }
            action("Import bookmarks", "Load a bookmarks file from another browser") { runCatching { import.launch(arrayOf("text/html")) } }
        }
    }
}
