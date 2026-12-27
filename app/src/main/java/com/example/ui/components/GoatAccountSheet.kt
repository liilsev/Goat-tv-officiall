package com.example.ui.components

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.GoatBrowserApp
import com.example.data.AccountProfile
import com.example.data.AccountStatus
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LiquidGlassSheetContainer
import com.example.ui.designsystem.LiquidGlassToggleRow
import com.example.ui.designsystem.LocalGlassPalette
import java.text.DateFormat
import java.util.Date

/** The Goat account page: who is signed in, and the backup. */
@Composable
fun GoatAccountSheet(isPrivate: Boolean, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as? GoatBrowserApp ?: return
    val sync = app.accountSync
    val state by sync.state.collectAsState()
    var enabled by remember { mutableStateOf(sync.enabled) }
    var profile by remember { mutableStateOf<AccountProfile?>(null) }
    var refresh by remember { mutableStateOf(0) }
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        sync.sync { refresh++ }
    }
    val palette = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val connected = state.status == AccountStatus.CONNECTED || state.status == AccountStatus.OFF
    LaunchedEffect(Unit) { sync.sync() }
    LaunchedEffect(connected, state.email, refresh) {
        profile = if (connected) sync.loadProfile() else null
    }

    val (title, detail) = when (state.status) {
        AccountStatus.NOT_INSTALLED -> "Goat Account not installed" to "Install the Goat Account app to back up your data"
        AccountStatus.OUTDATED -> "Update Goat Account" to "This version cannot store backups yet"
        AccountStatus.SIGNED_OUT -> "Sign in to Goat Account" to "Tap to open it, then come back here"
        AccountStatus.NEEDS_APPROVAL -> "Connect to Goat Account" to "Tap to allow backups"
        AccountStatus.REVOKED -> "Access was removed" to "Tap to allow backups again"
        AccountStatus.OFF -> "Backup" to "Automatic backup is off"
        AccountStatus.CONNECTED -> "Backup" to when {
            state.busy -> "Backing up…"
            state.error.isNotBlank() -> "Backup failed: ${state.error}"
            state.lastBackupAt == 0L -> "Connected"
            else -> "Backed up ${DateUtils.getRelativeTimeSpanString(state.lastBackupAt)} • tap to back up now"
        }
    }

    LiquidGlassSheetContainer(isPrivate = isPrivate) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader("Goat Account", onDismiss)

            profile?.let { person ->
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val picture = remember(person) {
                        person.avatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                    }
                    Box(
                        modifier = Modifier.size(96.dp).clip(CircleShape).background(palette.accentContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (picture != null) {
                            Image(picture, "Profile picture", Modifier.size(96.dp), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Rounded.Person, null, tint = palette.accentBright, modifier = Modifier.size(48.dp))
                        }
                    }
                    Text(person.name, style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                    if (person.handle.isNotBlank()) {
                        Text(person.handle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }

                val joined = if (person.createdAt > 0L) {
                    DateFormat.getDateInstance(DateFormat.LONG).format(Date(person.createdAt))
                } else {
                    ""
                }
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            "Goat ID" to if (person.number > 0L) person.number.toString() else "",
                            "Email" to state.email,
                            "Phone" to person.phone,
                            "Bio" to person.bio,
                            "Member since" to joined,
                        ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                            Column(
                                modifier = Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(value)) },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium, color = palette.accentBright)
                                Text(value, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable {
                            when (state.status) {
                                AccountStatus.SIGNED_OUT, AccountStatus.NEEDS_APPROVAL, AccountStatus.REVOKED ->
                                    runCatching { approval.launch(sync.approvalIntent()) }
                                else -> sync.sync()
                            }
                        }.padding(vertical = 4.dp),
                    ) {
                        Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    if (connected) {
                        LiquidGlassToggleRow(Icons.Rounded.CloudUpload, "Back up automatically", "History, bookmarks, shortcuts and settings", enabled, {
                            enabled = it
                            sync.enabled = it
                        })
                    }
                    if (state.status != AccountStatus.NOT_INSTALLED) {
                        Text(
                            "Manage account",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accentBright,
                            modifier = Modifier.fillMaxWidth().clickable {
                                runCatching { approval.launch(sync.manageIntent()) }
                            }.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
