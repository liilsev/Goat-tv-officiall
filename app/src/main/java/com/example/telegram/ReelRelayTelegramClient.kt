package com.example.telegram

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
    UNLINKED("UNLINKED"), ADMIN("ADMIN"), USER("MEMBER"), UNCONFIGURED("NOT CHECKED"), ERROR("ERROR")
}

data class TelegramAdminCheck(val status: TelegramAdminStatus, val reason: String)
data class TelegramApiResponse(val ok: Boolean, val errorCode: Int = 0, val description: String = "")

object ReelRelayParser {
    const val BOT_USERNAME = "ReelRelay_yt_bot"
    const val BOT_DEEP_LINK = "https://t.me/ReelRelay_yt_bot"
    const val AUTH_START_URL = "https://reelrelay-telegram.liilsev.workers.dev/auth/telegram/start"

    fun isValidHttpUrl(url: String): Boolean {
        val value=url.trim()
        return value.startsWith("https://",true)||value.startsWith("http://",true)
    }

    fun formatDownloadMessage(url:String,title:String="",formatLabel:String="",pageUrl:String="",contentType:String=""):String {
        val cleanUrl=url.trim()
        val cleanPage=pageUrl.trim()
        val messageUrl=if(isValidHttpUrl(cleanPage)) cleanPage else cleanUrl
        val hashtag=when(contentType.trim().lowercase().removePrefix("#")) {
            "music" -> "#music"
            "vod" -> "#vod"
            "short drama","shortdrama" -> "#shortdrama"
            "series short drama","seriesshortdrama" -> "#seriesshortdrama"
            else -> ""
        }
        return if(hashtag.isNotBlank()) "$messageUrl\n$hashtag" else messageUrl
    }
}

class ReelRelayTelegramClient {
    private val jsonType="application/json; charset=utf-8".toMediaType()
    private val baseUrl="https://reelrelay-telegram.liilsev.workers.dev"
    private val client=OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS).build()

    val isConfigured:Boolean get()=true
    val authStartUrl:String get()=ReelRelayParser.AUTH_START_URL

    suspend fun getProfile(sessionToken:String):Result<TelegramUserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val request=Request.Builder().url("$baseUrl/api/auth/me").header("Authorization","Bearer $sessionToken").get().build()
            client.newCall(request).execute().use { response ->
                val raw=response.body?.string().orEmpty()
                if(!response.isSuccessful) throw IllegalStateException(errorMessage(raw,response.code))
                val json=JSONObject(raw)
                val name=json.optString("name","Telegram user")
                val username=json.optString("username")
                val id=json.optLong("id",0L)
                if(id<=0L) throw IllegalStateException("Telegram profile response was invalid")
                val parts=name.split(" ",limit=2)
                TelegramUserProfile(id,username,parts.firstOrNull().orEmpty(),parts.getOrNull(1).orEmpty())
            }
        }
    }

    suspend fun checkAdminStatus(sessionToken:String):TelegramAdminCheck = withContext(Dispatchers.IO) {
        runCatching {
            val request=Request.Builder().url("$baseUrl/api/auth/me").header("Authorization","Bearer $sessionToken").get().build()
            client.newCall(request).execute().use { response ->
                val raw=response.body?.string().orEmpty()
                if(!response.isSuccessful) throw IllegalStateException(errorMessage(raw,response.code))
                val json=JSONObject(raw)
                if(json.optBoolean("admin",false)) TelegramAdminCheck(TelegramAdminStatus.ADMIN,"Verified by ReelRelay server")
                else TelegramAdminCheck(TelegramAdminStatus.USER,"Telegram account is linked")
            }
        }.getOrElse { TelegramAdminCheck(TelegramAdminStatus.ERROR,it.message ?: "Admin check failed") }
    }

    suspend fun sendDownloadLink(sessionToken:String,url:String,title:String="",formatLabel:String="",pageUrl:String="",contentType:String=""):Result<String> {
        if(!ReelRelayParser.isValidHttpUrl(url)) return Result.failure(IllegalArgumentException("Only http/https media links can be sent"))
        return sendTextMessage(sessionToken,ReelRelayParser.formatDownloadMessage(url,title,formatLabel,pageUrl,contentType))
    }

    suspend fun sendTextMessage(sessionToken:String,message:String):Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body=JSONObject().put("text",message).toString().toRequestBody(jsonType)
            val request=Request.Builder().url("$baseUrl/api/telegram/send").header("Authorization","Bearer $sessionToken").post(body).build()
            client.newCall(request).execute().use { response ->
                val raw=response.body?.string().orEmpty()
                if(!response.isSuccessful) throw IllegalStateException(errorMessage(raw,response.code))
                "Sent to @${ReelRelayParser.BOT_USERNAME}"
            }
        }
    }

    private fun errorMessage(raw:String,status:Int):String {
        val description=runCatching { JSONObject(raw).optString("description").ifBlank { JSONObject(raw).optString("error") } }.getOrNull().orEmpty()
        return when {
            status==401 -> "Telegram session expired. Link Telegram again."
            status==403 -> "This Telegram account is not allowed to use ReelRelay."
            description.isNotBlank() -> description.take(180)
            else -> "ReelRelay server error ($status)"
        }
    }
}
