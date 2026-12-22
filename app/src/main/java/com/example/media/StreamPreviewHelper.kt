package com.example.media

import java.net.URI

enum class StreamHeaderMode(val label: String) {
    FULL_BROWSER("Browser headers"),
    NO_ORIGIN("No Origin"),
    DIRECT("No Referer"),
}

object StreamPreviewHelper {
    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Android 16; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0"

    const val MIME_HLS = "application/x-mpegURL"
    const val MIME_DASH = "application/dash+xml"

    private val streamableExtensions = setOf(
        "mp4", "m4v", "webm", "mkv", "mov", "ts", "m4s", "3gp", "flv", "avi",
        "m3u8", "mpd",
        "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac"
    )

    fun isStreamable(
        category: MediaCategory,
        formatLabel: String,
        url: String,
    ): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("blob:", ignoreCase = true) || trimmed.startsWith("data:", ignoreCase = true)) {
            return false
        }
        if (category == MediaCategory.SUBTITLE) return false
        if (category == MediaCategory.VIDEO || category == MediaCategory.AUDIO || category == MediaCategory.STREAM) {
            return true
        }
        val fmt = formatLabel.lowercase().trim()
        if (fmt in streamableExtensions || fmt == "hls" || fmt == "dash") return true
        val ext = trimmed.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        return ext in streamableExtensions
    }

    fun isStreamable(categoryName: String, formatLabel: String, url: String): Boolean {
        val category = runCatching { MediaCategory.valueOf(categoryName) }.getOrDefault(MediaCategory.OTHER)
        return isStreamable(category, formatLabel, url)
    }

    fun detectMimeType(url: String, formatLabel: String = ""): String? {
        val cleanUrl = url.lowercase().substringBefore('?').substringBefore('#')
        val fmt = formatLabel.uppercase().trim()
        return when {
            fmt == "M3U8" || fmt == "HLS" || cleanUrl.endsWith(".m3u8") || cleanUrl.contains(".m3u8/") -> MIME_HLS
            fmt == "MPD" || fmt == "DASH" || cleanUrl.endsWith(".mpd") || cleanUrl.contains(".mpd/") -> MIME_DASH
            else -> null
        }
    }

    fun isHttpUrl(url: String): Boolean {
        return url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
    }

    fun buildRequestHeaders(
        url: String,
        pageUrl: String,
        mode: StreamHeaderMode,
        cookieHeader: String? = null,
    ): Map<String, String> {
        val headers = linkedMapOf(
            "Accept" to "*/*",
            "Accept-Language" to "en-US,en;q=0.9",
        )
        val validPage = pageUrl.takeIf { isHttpUrl(it) }
        val refererTarget = validPage ?: url.takeIf { isHttpUrl(it) }
        when (mode) {
            StreamHeaderMode.FULL_BROWSER -> {
                if (refererTarget != null) headers["Referer"] = refererTarget
                if (validPage != null) extractOrigin(validPage)?.let { headers["Origin"] = it }
            }
            StreamHeaderMode.NO_ORIGIN -> {
                if (refererTarget != null) headers["Referer"] = refererTarget
            }
            StreamHeaderMode.DIRECT -> Unit
        }
        if (!cookieHeader.isNullOrBlank()) {
            headers["Cookie"] = cookieHeader
        }
        return headers
    }

    fun extractOrigin(rawUrl: String): String? {
        return runCatching {
            val uri = URI(rawUrl)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$port"
        }.getOrNull()
    }

    fun classifyPlaybackError(
        httpStatusCode: Int? = null,
        errorCodeName: String? = null,
        rawMessage: String? = null,
        url: String = "",
    ): String {
        if (url.startsWith("blob:", ignoreCase = true)) {
            return "Blob URLs only exist inside the webpage and cannot be streamed directly."
        }
        when (httpStatusCode) {
            401 -> return "HTTP 401 Unauthorized — login or active session cookie required."
            403 -> return "HTTP 403 Forbidden — link expired, hotlink-protected, or blocked headers. Try No Referer."
            404 -> return "HTTP 404 Not Found — this media link is dead or removed."
            410 -> return "HTTP 410 Gone — signed temporary link has expired."
            416 -> return "HTTP 416 Range Not Satisfiable — server rejected byte-range seek."
            429 -> return "HTTP 429 Rate Limited — server temporarily throttled requests."
            in 500..599 -> return "HTTP $httpStatusCode Server Error — remote server failed to respond."
        }
        val code = errorCodeName.orEmpty().uppercase()
        val msg = rawMessage.orEmpty()
        return when {
            code.contains("DRM") || msg.contains("drm", ignoreCase = true) || msg.contains("encrypted", ignoreCase = true) ->
                "Protected / DRM stream — cannot be streamed directly."
            code.contains("TIMEOUT") || msg.contains("timed out", ignoreCase = true) ->
                "Connection timed out — server took too long to respond."
            code.contains("NETWORK_CONNECTION_FAILED") || msg.contains("Unable to resolve host", ignoreCase = true) ->
                "Network error — could not reach media server."
            code.contains("CLEARTEXT") ->
                "Blocked cleartext HTTP connection."
            code.contains("DECODER_INIT_FAILED") || code.contains("DECODER_QUERY_FAILED") ->
                "Hardware video decoder failed — tap Retry with SW Decoder."
            code.contains("PARSING_CONTAINER_UNSUPPORTED") || code.contains("DECODING_FORMAT_UNSUPPORTED") ->
                "Unsupported video/audio format or codec on this device."
            code.contains("BAD_HTTP_STATUS") ->
                if (msg.isNotBlank()) "Stream rejected: $msg" else "Server rejected the stream request."
            msg.isNotBlank() -> msg.take(140)
            else -> "Could not play this link."
        }
    }

    fun shouldFallbackToSoftwareDecoder(errorCodeName: String?, rawMessage: String?): Boolean {
        val code = errorCodeName.orEmpty().uppercase()
        val msg = rawMessage.orEmpty().lowercase()
        return code.contains("DECODER_INIT_FAILED") ||
            code.contains("DECODER_QUERY_FAILED") ||
            code.contains("DECODING_FAILED") ||
            msg.contains("c2.goldfish") ||
            msg.contains("decoder init failed") ||
            msg.contains("mediacodecvideodecoderexception")
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = (durationMs / 1000L).toInt()
        val hrs = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val secs = totalSec % 60
        return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs)
        else "%d:%02d".format(mins, secs)
    }
}
