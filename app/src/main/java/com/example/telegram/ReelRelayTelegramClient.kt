package com.example.telegram

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class TelegramBotInfo(
    val id: Long,
    val username: String,
    val firstName: String,
)

data class TelegramUserProfile(
    val id: Long,
    val username: String,
    val firstName: String,
    val lastName: String = "",
) {
    val displayName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
            if (username.isNotBlank()) "@$username" else "User $id"
        }
}

enum class TelegramAdminStatus(val label: String) {
    UNLINKED("UNLINKED"),
    ADMIN("ADMIN"),
    USER("MEMBER"),
    UNCONFIGURED("NOT CHECKED"),
    ERROR("ERROR"),
}

data class TelegramAdminCheck(
    val status: TelegramAdminStatus,
    val reason: String,
)

data class TelegramApiResponse(
    val ok: Boolean,
    val errorCode: Int = 0,
    val description: String = "",
)

/**
 * Pure Kotlin parser & formatter for @ReelRelay_yt_bot Telegram Bot API responses.
 */
object ReelRelayParser {
    const val BOT_USERNAME = "ReelRelay_yt_bot"
    const val BOT_DEEP_LINK = "https://t.me/ReelRelay_yt_bot"
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun generatePairingCode(): String {
        val sb = StringBuilder("GOAT-")
        repeat(6) {
            sb.append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    fun buildPairingDeepLink(pairingCode: String): String {
        val clean = pairingCode.trim().replace(Regex("[^A-Za-z0-9_-]"), "")
        return if (clean.isNotBlank()) "$BOT_DEEP_LINK?start=$clean" else BOT_DEEP_LINK
    }

    fun isValidToken(rawToken: String): Boolean {
        val token = rawToken.trim()
        if (token.isEmpty()) return false
        if (token.contains("YOUR_", ignoreCase = true) || token.contains("PLACEHOLDER", ignoreCase = true)) {
            return false
        }
        return token.contains(':') && token.length >= 20
    }

    fun parseAdminIds(rawCsv: String): Set<Long> {
        if (rawCsv.isBlank()) return emptySet()
        return rawCsv.split(',', ';', ' ', '\n')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it > 0L }
            .toSet()
    }

    fun isConfiguredAdminChatId(rawChatId: String): Boolean {
        val clean = rawChatId.trim()
        if (clean.isEmpty()) return false
        return !clean.contains("YOUR_", ignoreCase = true) &&
            !clean.contains("PLACEHOLDER", ignoreCase = true)
    }

    fun isValidHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    fun formatDownloadMessage(
        url: String,
        title: String = "",
        formatLabel: String = "",
        pageUrl: String = "",
        contentType: String = "",
    ): String {
        val cleanUrl = url.trim()
        val cleanPage = pageUrl.trim()
        val messageUrl = if (isValidHttpUrl(cleanPage)) cleanPage else cleanUrl
        val hashtag = when (contentType.trim().lowercase().removePrefix("#")) {
            "music" -> "#music"
            "vod" -> "#vod"
            "short drama", "shortdrama" -> "#shortdrama"
            "series short drama", "seriesshortdrama" -> "#seriesshortdrama"
            else -> ""
        }
        return if (hashtag.isNotBlank()) "$messageUrl\n$hashtag" else messageUrl
    }

    fun parseBotInfo(jsonBody: String): TelegramBotInfo? = runCatching {
        val root = JSONObject(jsonBody)
        if (!root.optBoolean("ok", false)) return null
        val res = root.optJSONObject("result") ?: return null
        TelegramBotInfo(
            id = res.optLong("id", 0L),
            username = res.optString("username"),
            firstName = res.optString("first_name")
        )
    }.getOrNull()

    fun findUserByPairingCode(jsonBody: String, pairingCode: String): TelegramUserProfile? = runCatching {
        val target = pairingCode.trim().uppercase()
        if (target.isEmpty()) return null
        val root = JSONObject(jsonBody)
        if (!root.optBoolean("ok", false)) return null
        val updates = root.optJSONArray("result") ?: return null
        // Scan newest updates first so the latest /start pairing wins
        for (i in updates.length() - 1 downTo 0) {
            val update = updates.optJSONObject(i) ?: continue
            val msg = update.optJSONObject("message") ?: update.optJSONObject("edited_message") ?: continue
            val text = msg.optString("text").trim().uppercase()
            if (text.contains(target)) {
                val from = msg.optJSONObject("from") ?: continue
                val id = from.optLong("id", 0L)
                if (id <= 0L) continue
                return TelegramUserProfile(
                    id = id,
                    username = from.optString("username"),
                    firstName = from.optString("first_name"),
                    lastName = from.optString("last_name")
                )
            }
        }
        null
    }.getOrNull()

    fun parseChatMemberAdmin(jsonBody: String): TelegramAdminCheck {
        return runCatching {
            val root = JSONObject(jsonBody)
            if (!root.optBoolean("ok", false)) {
                val desc = root.optString("description").ifBlank { "Unable to check admin chat membership" }
                return TelegramAdminCheck(TelegramAdminStatus.ERROR, desc)
            }
            val result = root.optJSONObject("result")
                ?: return TelegramAdminCheck(TelegramAdminStatus.ERROR, "Invalid chat member response")
            val memberStatus = result.optString("status").lowercase()
            when (memberStatus) {
                "creator", "administrator" -> TelegramAdminCheck(
                    TelegramAdminStatus.ADMIN,
                    "Verified $memberStatus in ReelRelay admin chat"
                )
                "member", "restricted", "left", "kicked" -> TelegramAdminCheck(
                    TelegramAdminStatus.USER,
                    "Chat role: $memberStatus"
                )
                else -> TelegramAdminCheck(TelegramAdminStatus.USER, "Not an administrator")
            }
        }.getOrElse {
            TelegramAdminCheck(TelegramAdminStatus.ERROR, "Failed to parse Telegram response")
        }
    }

    fun parseApiResponse(jsonBody: String): TelegramApiResponse = runCatching {
        val root = JSONObject(jsonBody)
        TelegramApiResponse(
            ok = root.optBoolean("ok", false),
            errorCode = root.optInt("error_code", 0),
            description = root.optString("description")
        )
    }.getOrElse {
        TelegramApiResponse(ok = false, description = "Invalid response from Telegram")
    }

    fun sanitizeErrorMessage(raw: String, token: String): String {
        val redacted = if (token.isNotBlank()) raw.replace(token, "[REDACTED]") else raw
        return redacted.replace(Regex("""bot\d+:[A-Za-z0-9_-]+"""), "bot[REDACTED]").take(160)
    }

    fun friendlySendError(errorCode: Int, description: String): String {
        val lower = description.lowercase()
        return when {
            errorCode == 401 -> "Invalid TELEGRAM_BOT_TOKEN — check AI Studio Secrets."
            errorCode == 400 && lower.contains("chat not found") ->
                "Open @ReelRelay_yt_bot once and tap Start so it can receive messages."
            errorCode == 403 && lower.contains("blocked") ->
                "You blocked @ReelRelay_yt_bot in Telegram. Unblock it to send links."
            errorCode == 429 -> "Telegram rate limit reached — try again in a moment."
            description.isNotBlank() -> description.take(140)
            else -> "Could not send link to @ReelRelay_yt_bot."
        }
    }
}

/**
 * Real OkHttp client for @ReelRelay_yt_bot via the official Telegram Bot API.
 * Reads credentials strictly from BuildConfig (populated via .env / AI Studio Secrets).
 * Never hardcodes or logs the bot token.
 */
class ReelRelayTelegramClient(
    private val botTokenProvider: () -> String = { BuildConfig.TELEGRAM_BOT_TOKEN },
    private val adminIdsProvider: () -> String = { BuildConfig.TELEGRAM_ADMIN_IDS },
    private val adminChatIdProvider: () -> String = { BuildConfig.TELEGRAM_ADMIN_CHAT_ID },
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = ReelRelayParser.isValidToken(botTokenProvider())

    suspend fun verifyBotIdentity(): Result<TelegramBotInfo> = withContext(Dispatchers.IO) {
        val token = botTokenProvider().trim()
        if (!ReelRelayParser.isValidToken(token)) {
            return@withContext Result.failure(
                IllegalStateException("TELEGRAM_BOT_TOKEN is not set in AI Studio Secrets.")
            )
        }
        runCatching {
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/getMe")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val info = ReelRelayParser.parseBotInfo(body)
                if (resp.isSuccessful && info != null) {
                    info
                } else {
                    val api = ReelRelayParser.parseApiResponse(body)
                    throw IllegalStateException(ReelRelayParser.friendlySendError(api.errorCode.takeIf { it > 0 } ?: resp.code, api.description))
                }
            }
        }.recoverCatching { err ->
            throw IllegalStateException(ReelRelayParser.sanitizeErrorMessage(err.message ?: "Telegram API error", token))
        }
    }

    suspend fun findLinkedUserByPairingCode(pairingCode: String): Result<TelegramUserProfile?> = withContext(Dispatchers.IO) {
        val token = botTokenProvider().trim()
        if (!ReelRelayParser.isValidToken(token)) {
            return@withContext Result.failure(
                IllegalStateException("TELEGRAM_BOT_TOKEN is not set in AI Studio Secrets.")
            )
        }
        runCatching {
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/getUpdates?limit=100&timeout=0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val api = ReelRelayParser.parseApiResponse(body)
                    throw IllegalStateException(ReelRelayParser.friendlySendError(api.errorCode.takeIf { it > 0 } ?: resp.code, api.description))
                }
                ReelRelayParser.findUserByPairingCode(body, pairingCode)
            }
        }.recoverCatching { err ->
            throw IllegalStateException(ReelRelayParser.sanitizeErrorMessage(err.message ?: "Failed to read Telegram updates", token))
        }
    }

    suspend fun checkAdminStatus(userId: Long): TelegramAdminCheck = withContext(Dispatchers.IO) {
        if (userId <= 0L) {
            return@withContext TelegramAdminCheck(TelegramAdminStatus.UNLINKED, "Link Telegram first")
        }
        val allowlist = ReelRelayParser.parseAdminIds(adminIdsProvider())
        if (userId in allowlist) {
            return@withContext TelegramAdminCheck(
                TelegramAdminStatus.ADMIN,
                "Verified admin ID for @${ReelRelayParser.BOT_USERNAME}"
            )
        }

        val adminChatId = adminChatIdProvider().trim()
        val token = botTokenProvider().trim()
        if (ReelRelayParser.isConfiguredAdminChatId(adminChatId) && ReelRelayParser.isValidToken(token)) {
            return@withContext runCatching {
                val encodedChatId = java.net.URLEncoder.encode(adminChatId, "UTF-8")
                val req = Request.Builder()
                    .url("https://api.telegram.org/bot$token/getChatMember?chat_id=$encodedChatId&user_id=$userId")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    ReelRelayParser.parseChatMemberAdmin(body)
                }
            }.getOrElse { err ->
                TelegramAdminCheck(
                    TelegramAdminStatus.ERROR,
                    ReelRelayParser.sanitizeErrorMessage(err.message ?: "Admin check failed", token)
                )
            }
        }

        if (allowlist.isNotEmpty()) {
            TelegramAdminCheck(
                TelegramAdminStatus.USER,
                "Not in ReelRelay admin ID list"
            )
        } else {
            TelegramAdminCheck(
                TelegramAdminStatus.UNCONFIGURED,
                "Set TELEGRAM_ADMIN_IDS or TELEGRAM_ADMIN_CHAT_ID in Secrets to verify admin role"
            )
        }
    }

    suspend fun sendDownloadLink(
        chatId: Long,
        url: String,
        title: String = "",
        formatLabel: String = "",
        pageUrl: String = "",
        contentType: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = botTokenProvider().trim()
        if (!ReelRelayParser.isValidToken(token)) {
            return@withContext Result.failure(
                IllegalStateException("Set TELEGRAM_BOT_TOKEN in AI Studio Secrets to send links directly.")
            )
        }
        if (chatId <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("Link your Telegram account in Settings first.")
            )
        }
        if (!ReelRelayParser.isValidHttpUrl(url)) {
            return@withContext Result.failure(
                IllegalStateException("Only http/https media links can be sent to @${ReelRelayParser.BOT_USERNAME}.")
            )
        }
        val text = ReelRelayParser.formatDownloadMessage(url, title, formatLabel, pageUrl, contentType)
        sendRawMessage(token, chatId, text)
    }

    suspend fun sendTextMessage(chatId: Long, text: String): Result<String> = withContext(Dispatchers.IO) {
        val token = botTokenProvider().trim()
        if (!ReelRelayParser.isValidToken(token)) {
            return@withContext Result.failure(
                IllegalStateException("Set TELEGRAM_BOT_TOKEN in AI Studio Secrets first.")
            )
        }
        if (chatId <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("Link your Telegram account in Settings first.")
            )
        }
        sendRawMessage(token, chatId, text)
    }

    private fun sendRawMessage(token: String, chatId: Long, text: String): Result<String> {
        return runCatching {
            val payload = JSONObject()
                .put("chat_id", chatId)
                .put("text", text)
                .put("disable_web_page_preview", false)
                .toString()
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val api = ReelRelayParser.parseApiResponse(body)
                if (resp.isSuccessful && api.ok) {
                    "Sent to @${ReelRelayParser.BOT_USERNAME}"
                } else {
                    throw IllegalStateException(
                        ReelRelayParser.friendlySendError(
                            errorCode = if (api.errorCode > 0) api.errorCode else resp.code,
                            description = api.description
                        )
                    )
                }
            }
        }.recoverCatching { err ->
            throw IllegalStateException(ReelRelayParser.sanitizeErrorMessage(err.message ?: "Failed to send message", token))
        }
    }
}
