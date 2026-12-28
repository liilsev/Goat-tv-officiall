package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class AccountStatus { NOT_INSTALLED, OUTDATED, SIGNED_OUT, NEEDS_APPROVAL, REVOKED, CONNECTED, OFF }

class AccountProfile(
    val name: String,
    val handle: String,
    val number: Long,
    val phone: String,
    val bio: String,
    val createdAt: Long,
    val avatar: ByteArray?,
)

data class AccountState(
    val status: AccountStatus = AccountStatus.NOT_INSTALLED,
    val email: String = "",
    val lastBackupAt: Long = 0L,
    val busy: Boolean = false,
    val error: String = "",
    val passwordsOn: Boolean = false,
    val passwordsLocked: Boolean = false,
)

/**
 * Backs browser data up into the user's Goat account through the Goat Account app.
 *
 * The first sync with an account merges what is already stored there into this
 * browser; after that the browser's data replaces the backup.
 */
class AccountSync(
    private val context: Context,
    private val database: BrowserDatabase,
    private val preferences: BrowserPreferences,
) {
    private val store = context.getSharedPreferences("goat_account_sync", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val vault = PasswordVault(context)
    private val _state = MutableStateFlow(AccountState(lastBackupAt = store.getLong(LAST_AT, 0L)))
    val state: StateFlow<AccountState> = _state.asStateFlow()

    var enabled: Boolean
        get() = store.getBoolean(ENABLED, true)
        set(value) {
            store.edit().putBoolean(ENABLED, value).apply()
            sync()
        }

    /** True once, when the account app is signed in and has not been asked yet. */
    fun shouldAskForApproval(): Boolean {
        if (_state.value.status != AccountStatus.NEEDS_APPROVAL || store.getBoolean(ASKED, false)) return false
        store.edit().putBoolean(ASKED, true).apply()
        return true
    }

    fun approvalIntent(): Intent = Intent(ACTION_APPROVE).setPackage(ACCOUNT_PACKAGE)

    /** The account app has no launcher icon, so this is how it is opened. */
    fun manageIntent(): Intent = Intent(ACTION_MANAGE).setPackage(ACCOUNT_PACKAGE)

    /** Last profile seen, so the menu can draw it at once. */
    var cachedProfile: AccountProfile? = null

    /** Null when not connected, offline, or the account app is too old. */
    suspend fun loadProfile(): AccountProfile? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val reply = runCatching { call(METHOD_PROFILE) }.getOrNull()
        if (reply?.getBoolean("ok") != true) return@withContext null
        AccountProfile(
            name = reply.getString("display_name").orEmpty(),
            handle = reply.getString("goat_handle").orEmpty(),
            number = reply.getLong("user_number"),
            phone = reply.getString("phone").orEmpty(),
            bio = reply.getString("bio").orEmpty(),
            createdAt = reply.getLong("created_at"),
            avatar = reply.getByteArray("avatar"),
        ).also { cachedProfile = it }
    }

    /** Turns password backup on. False when the backup password is wrong. */
    suspend fun unlockPasswords(password: String): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val opened = mutex.withLock { vault.unlock(password) }
        if (opened) sync()
        opened
    }

    fun replaceCloudPasswords() {
        vault.forgetCloud()
        sync()
    }

    fun sync(onDone: () -> Unit = {}) {
        scope.launch {
            mutex.withLock {
                runCatching { syncLocked() }.onFailure { error ->
                    _state.value = _state.value.copy(busy = false, error = error.message ?: "Backup failed")
                }
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) { onDone() }
        }
    }

    private suspend fun syncLocked() {
        val last = store.getLong(LAST_AT, 0L)
        if (!isInstalled()) {
            _state.value = AccountState(AccountStatus.NOT_INSTALLED, lastBackupAt = last)
            return
        }
        val reply = call(METHOD_STATUS)
        val status = when (reply?.getString("state")) {
            null -> AccountStatus.OUTDATED
            "signed_out" -> AccountStatus.SIGNED_OUT
            "needs_approval" -> AccountStatus.NEEDS_APPROVAL
            "revoked" -> AccountStatus.REVOKED
            else -> if (enabled) AccountStatus.CONNECTED else AccountStatus.OFF
        }
        val email = reply?.getString("email").orEmpty()
        if (status != AccountStatus.CONNECTED && status != AccountStatus.OFF) cachedProfile = null
        _state.value = AccountState(status, email, last)
        if (status != AccountStatus.CONNECTED) return

        val account = reply?.getString("account").orEmpty()
        vault.use(account)
        _state.value = _state.value.copy(busy = true)
        if (store.getString(MERGED_ACCOUNT, null) != account) {
            val loaded = checked(call(METHOD_LOAD))
            loaded.getByteArray("data")?.let {
                val backup = JSONObject(unzip(it))
                vault.remember(backup.optJSONObject("vault"))
                merge(backup)
            }
            store.edit().putString(MERGED_ACCOUNT, account).remove(LAST_HASH).apply()
        }

        val payload = export()
        val hash = account + sha256(payload.toString() + vault.fingerprint())
        _state.value = _state.value.copy(passwordsOn = vault.isOn, passwordsLocked = vault.isLocked)
        if (hash != store.getString(LAST_HASH, null)) {
            val sealed = vault.export()
            sealed?.let { payload.put("vault", it) }
            var data = zip(payload.toString())
            // Oldest history goes first when the backup would not fit.
            while (data.size > MAX_BYTES) {
                val history = payload.getJSONArray("history")
                check(history.length() > 0) { "Too much data to back up" }
                payload.put("history", JSONArray().apply { for (i in 0 until history.length() * 3 / 4) put(history.get(i)) })
                data = zip(payload.toString())
            }
            checked(call(METHOD_SAVE, Bundle().apply { putByteArray("data", data) }))
            vault.remember(sealed)
            val now = System.currentTimeMillis()
            store.edit().putString(LAST_HASH, hash).putLong(LAST_AT, now).apply()
            _state.value = _state.value.copy(lastBackupAt = now)
        }
        _state.value = _state.value.copy(busy = false)
    }

    private fun isInstalled(): Boolean =
        context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName == ACCOUNT_PACKAGE

    private fun call(method: String, extras: Bundle? = null): Bundle? =
        context.contentResolver.call(Uri.parse("content://$AUTHORITY"), method, null, extras)

    private fun checked(reply: Bundle?): Bundle {
        check(reply?.getBoolean("ok") == true) { reply?.getString("error") ?: "Goat Account did not answer" }
        return reply!!
    }

    private suspend fun export(): JSONObject = JSONObject()
        .put("version", 1)
        .put("bookmarks", JSONArray().apply {
            database.bookmarkDao().getAll().forEach {
                put(JSONObject().put("title", it.title).put("url", it.url).put("folder", it.folder).put("createdAt", it.createdAt))
            }
        })
        .put("history", JSONArray().apply {
            database.historyDao().getAll().forEach {
                put(JSONObject().put("title", it.title).put("url", it.url).put("visitedAt", it.visitedAt))
            }
        })
        .put("shortcuts", JSONArray().apply {
            database.shortcutDao().getAll().forEach {
                put(
                    JSONObject().put("title", it.title).put("url", it.url).put("monogram", it.monogram)
                        .put("accentHex", it.accentHex).put("sortOrder", it.sortOrder),
                )
            }
        })
        .put("tabs", JSONArray().apply {
            database.savedTabDao().getAll().filter { it.url.startsWith("http") }.forEach {
                put(JSONObject().put("title", it.title).put("url", it.url))
            }
        })
        .put("settings", preferences.exportSettings())

    private suspend fun merge(backup: JSONObject) {
        val bookmarkUrls = database.bookmarkDao().getAll().mapTo(HashSet()) { it.url }
        backup.objects("bookmarks").filter { bookmarkUrls.add(it.getString("url")) }.forEach {
            database.bookmarkDao().insert(
                BookmarkEntity(
                    title = it.optString("title"),
                    url = it.getString("url"),
                    folder = it.optString("folder", "Favorites"),
                    createdAt = it.optLong("createdAt"),
                ),
            )
        }
        val visits = database.historyDao().getAll().mapTo(HashSet()) { it.url to it.visitedAt }
        backup.objects("history").filter { visits.add(it.getString("url") to it.optLong("visitedAt")) }.forEach {
            database.historyDao().insert(
                HistoryEntity(title = it.optString("title"), url = it.getString("url"), visitedAt = it.optLong("visitedAt")),
            )
        }
        val shortcutUrls = database.shortcutDao().getAll().mapTo(HashSet()) { it.url }
        backup.objects("shortcuts").filter { shortcutUrls.add(it.getString("url")) }.forEach {
            database.shortcutDao().insert(
                ShortcutEntity(
                    title = it.optString("title"),
                    url = it.getString("url"),
                    monogram = it.optString("monogram"),
                    accentHex = it.optLong("accentHex", 0xFF9B5CFF),
                    sortOrder = it.optInt("sortOrder"),
                ),
            )
        }
        // Tabs from the other phone wait under recently closed instead of all loading at once.
        backup.objects("tabs").takeLast(20).forEach {
            database.closedTabDao().insert(ClosedTabEntity(title = it.optString("title"), url = it.getString("url")))
        }
        backup.optJSONObject("settings")?.let { preferences.importSettings(it) }
    }

    private fun JSONObject.objects(name: String): List<JSONObject> {
        val array = optJSONArray(name) ?: return emptyList()
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    private fun zip(text: String): ByteArray = ByteArrayOutputStream().also { out ->
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
    }.toByteArray()

    private fun unzip(data: ByteArray): String =
        GZIPInputStream(data.inputStream()).use { it.readBytes().decodeToString() }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val ACCOUNT_PACKAGE = "com.goat.account"
        const val AUTHORITY = "$ACCOUNT_PACKAGE.provider"
        const val ACTION_APPROVE = "com.goat.account.action.APPROVE_BACKUP"
        const val ACTION_MANAGE = "com.goat.account.action.MANAGE"
        const val METHOD_STATUS = "backup_status"
        const val METHOD_SAVE = "backup_save"
        const val METHOD_LOAD = "backup_load"
        const val METHOD_PROFILE = "backup_profile"
        const val MAX_BYTES = 700_000
        const val ENABLED = "enabled"
        const val ASKED = "asked"
        const val MERGED_ACCOUNT = "merged_account"
        const val LAST_HASH = "last_hash"
        const val LAST_AT = "last_at"
    }
}
