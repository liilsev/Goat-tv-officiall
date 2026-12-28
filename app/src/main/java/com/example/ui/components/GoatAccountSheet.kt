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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import com.example.GoatBrowserApp
import com.example.data.AccountProfile
import com.example.data.AccountStatus
import com.example.data.AccountSync
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch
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

            if (state.status == AccountStatus.CONNECTED) {
                PasswordBackupCard(sync, state.passwordsOn, state.passwordsLocked)
            }

            profile?.let { person ->
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AccountPicture(person, 96.dp)
                    Text(person.name, style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                    if (person.handle.isNotBlank()) {
                        Text(person.handle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }

                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        accountDetails(person, state.email).forEach { (label, value) ->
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
                        LiquidGlassToggleRow(Icons.Rounded.CloudUpload, "Back up automatically", "History, bookmarks, tabs, shortcuts and settings", enabled, {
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

/** Asks once for the backup password that protects saved passwords in the account. */
@Composable
private fun PasswordBackupCard(sync: AccountSync, on: Boolean, locked: Boolean) {
    val palette = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }

    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Column(modifier = Modifier.fillMaxWidth().clickable(enabled = !on) { asking = true }) {
            Text(
                if (locked) "Restore your saved passwords" else "Back up saved passwords",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
            )
            Text(
                when {
                    on -> "On • encrypted with your backup password"
                    locked -> "Tap and enter your backup password"
                    else -> "Tap to choose a backup password"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
    }

    if (asking && !on) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(if (locked) "Enter backup password" else "Choose a backup password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only you know it. If you forget it, the passwords in your account cannot be opened.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; problem = "" },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (problem.isNotBlank()) Text(problem, color = MaterialTheme.colorScheme.error)
                    if (locked) {
                        TextButton(onClick = { sync.replaceCloudPasswords(); asking = false }) {
                            Text("Forgot it? Delete the old backup")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !working && password.length >= 8,
                    onClick = {
                        working = true
                        scope.launch {
                            if (sync.unlockPasswords(password)) {
                                password = ""
                                asking = false
                            } else {
                                problem = "Wrong backup password"
                            }
                            working = false
                        }
                    },
                ) { Text(if (working) "Please wait…" else "OK (8+ characters)") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

/** The account summary at the top of the browser menu. */
@Composable
fun GoatAccountCard(isPrivate: Boolean, onOpen: () -> Unit) {
    val app = LocalContext.current.applicationContext as? GoatBrowserApp ?: return
    val sync = app.accountSync
    val state by sync.state.collectAsState()
    var profile by remember { mutableStateOf(sync.cachedProfile) }
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { sync.sync() }
    val palette = LocalGlassPalette.current
    val connected = state.status == AccountStatus.CONNECTED || state.status == AccountStatus.OFF
    LaunchedEffect(Unit) { sync.sync() }
    LaunchedEffect(connected, state.email) {
        if (connected) sync.loadProfile()?.let { profile = it }
    }
    val person = profile?.takeIf { connected }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        isPrivate = isPrivate,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccountPicture(person, 64.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(person?.name ?: "Goat Account", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    val line = person?.handle ?: when (state.status) {
                        AccountStatus.NOT_INSTALLED -> "App not installed"
                        AccountStatus.OUTDATED -> "Update the Goat Account app"
                        AccountStatus.SIGNED_OUT -> "Not signed in"
                        AccountStatus.NEEDS_APPROVAL -> "Tap to connect"
                        AccountStatus.REVOKED -> "Access was removed"
                        else -> state.email
                    }
                    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
            person?.let { accountDetails(it, state.email) }?.forEach { (label, value) ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = palette.accentBright)
                    Text(value, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
            if (state.status != AccountStatus.NOT_INSTALLED) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(palette.accentContainer)
                        .clickable { runCatching { approval.launch(sync.manageIntent()) } }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Manage account", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                }
            }
        }
    }
}

private fun accountDetails(person: AccountProfile, email: String): List<Pair<String, String>> = listOf(
    "Goat ID" to if (person.number > 0L) person.number.toString() else "",
    "Email" to email,
    "Phone" to person.phone,
    "Bio" to person.bio,
    "Member since" to if (person.createdAt > 0L) DateFormat.getDateInstance(DateFormat.LONG).format(Date(person.createdAt)) else "",
).filter { it.second.isNotBlank() }

@Composable
private fun AccountPicture(person: AccountProfile?, size: Dp) {
    val palette = LocalGlassPalette.current
    val picture = remember(person) {
        person?.avatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(palette.accentContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (picture != null) {
            Image(picture, "Profile picture", Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.Person, null, tint = palette.accentBright, modifier = Modifier.size(size / 2))
        }
    }
}
