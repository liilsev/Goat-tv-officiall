package com.example.ui.components

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.GoatBrowserApp
import com.example.data.AccountStatus
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassToggleRow
import com.example.ui.designsystem.LocalGlassPalette

/** Settings card showing the Goat account connection and backup. */
@Composable
fun GoatAccountSection() {
    val app = LocalContext.current.applicationContext as? GoatBrowserApp ?: return
    val sync = app.accountSync
    val state by sync.state.collectAsState()
    var enabled by remember { mutableStateOf(sync.enabled) }
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { sync.sync() }
    val palette = LocalGlassPalette.current
    LaunchedEffect(Unit) { sync.sync() }

    val (title, detail) = when (state.status) {
        AccountStatus.NOT_INSTALLED -> "Goat Account not installed" to "Install the Goat Account app to back up your data"
        AccountStatus.OUTDATED -> "Update Goat Account" to "This version cannot store backups yet"
        AccountStatus.SIGNED_OUT -> "Sign in to Goat Account" to "Tap to open it, then come back here"
        AccountStatus.NEEDS_APPROVAL -> "Connect to Goat Account" to "Tap to allow backups"
        AccountStatus.REVOKED -> "Access was removed" to "Tap to allow backups again"
        AccountStatus.OFF -> state.email to "Automatic backup is off"
        AccountStatus.CONNECTED -> state.email to when {
            state.busy -> "Backing up…"
            state.error.isNotBlank() -> "Backup failed: ${state.error}"
            state.lastBackupAt == 0L -> "Connected"
            else -> "Backed up ${DateUtils.getRelativeTimeSpanString(state.lastBackupAt)} • tap to back up now"
        }
    }
    val connected = state.status == AccountStatus.CONNECTED || state.status == AccountStatus.OFF

    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GOAT ACCOUNT", style = MaterialTheme.typography.labelMedium, color = palette.accentBright)
            Column(
                modifier = Modifier.fillMaxWidth().clickable {
                    when (state.status) {
                        AccountStatus.SIGNED_OUT, AccountStatus.NEEDS_APPROVAL, AccountStatus.REVOKED ->
                            runCatching { approval.launch(sync.approvalIntent()) }
                        else -> sync.sync()
                    }
                }.padding(vertical = 4.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
            if (state.status != AccountStatus.NOT_INSTALLED) {
                Text(
                    "Open Goat Account",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentBright,
                    modifier = Modifier.fillMaxWidth().clickable {
                        runCatching { approval.launch(sync.manageIntent()) }
                    }.padding(vertical = 8.dp),
                )
            }
            if (connected) {
                LiquidGlassToggleRow(Icons.Rounded.CloudUpload, "Back up automatically", "History, bookmarks, shortcuts and settings", enabled, {
                    enabled = it
                    sync.enabled = it
                })
            }
        }
    }
}
