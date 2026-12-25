package com.example.media

import com.example.browser.UrlNormalizer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin helper for recognizing YouTube pages, extracting accessible direct/HLS/DASH
 * streams and captions from `ytInitialPlayerResponse`, and normalizing `googlevideo.com/videoplayback`
 * URLs (removing byte-range chunk params while keeping signed query params intact).
 */
object YouTubeMediaParser {

    // Keep SABR mode intact: removing it can invalidate newer YouTube CDN playback URLs.
    // Only strip request/chunk bookkeeping parameters that are not part of stream selection.
    private val chunkOnlyParams = setOf("range", "rn", "rbuf", "ump", "alr")
    private val youtubeAdParams = setOf("adformat", "ad_flags", "adunit", "ad_type", "oad")

    private val knownItagLabels = mapOf(
        18 to "360p MP4",
        22 to "720p MP4",
        37 to "1080p MP4",
        38 to "3072p MP4",
        43 to "360p WEBM",
        92 to "240p HLS",
        93 to "360p HLS",
        94 to "480p HLS",
        95 to "720p HLS",
        96 to "1080p HLS",
        133 to "240p MP4 (Video)",
        134 to "360p MP4 (Video)",
        135 to "480p MP4 (Video)",
        136 to "720p MP4 (Video)",
        137 to "1080p MP4 (Video)",
        139 to "48k M4A Audio",
        140 to "128k M4A Audio",
        141 to "256k M4A Audio",
        160 to "144p MP4 (Video)",
        242 to "240p WEBM (Video)",
        243 to "360p WEBM (Video)",
        244 to "480p WEBM (Video)",
        247 to "720p WEBM (Video)",
        248 to "1080p WEBM (Video)",
        249 to "50k OPUS Audio",
        250 to "70k OPUS Audio",
        251 to "160k OPUS Audio",
        271 to "1440p WEBM (Video)",
        298 to "720p60 MP4 (Video)",
        299 to "1080p60 MP4 (Video)",
        313 to "2160p WEBM (Video)",
        394 to "144p AV1 (Video)",
        395 to "240p AV1 (Video)",
        396 to "360p AV1 (Video)",
        397 to "480p AV1 (Video)",
        398 to "720p AV1 (Video)",
        399 to "1080p AV1 (Video)",
        400 to "1440p AV1 (Video)",
        401 to "2160p AV1 (Video)",
    )

    private val playerResponseMarkers = listOf(
        "var ytInitialPlayerResponse = ",
        "window[\"ytInitialPlayerResponse\"] = ",
        "window['ytInitialPlayerResponse'] = ",
        "ytInitialPlayerResponse = ",
        "\"playerResponse\":",
    )

    fun isYouTubeUrl(rawUrl: String): Boolean {
        val host = parseHost(rawUrl) ?: return false
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com")
    }

    fun isVideoPlaybackUrl(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase()
        if (!lower.contains("googlevideo.com") && !lower.contains("/videoplayback")) return false
        val uri = safeUri(rawUrl) ?: return false
        val host = uri.host.orEmpty().lowercase()
        val path = uri.path.orEmpty().lowercase()
        return (host.contains("googlevideo.com") || host.contains("youtube.com")) &&
            path.contains("/videoplayback")
    }

    fun isYouTubeTimedTextUrl(rawUrl: String): Boolean {
        val uri = safeUri(rawUrl) ?: return false
        val host = uri.host.orEmpty().lowercase()
        val path = uri.path.orEmpty().lowercase()
        return host.contains("youtube.com") && path.contains("/api/timedtext")
    }

    fun isYouTubeAdPlaybackUrl(rawUrl: String): Boolean {
        val params = parseRawQueryParams(rawUrl)
        if (params.isEmpty()) return false
        for (pair in params) {
            val key = pair.first.lowercase()
            val value = pair.second.lowercase()
            if (key in youtubeAdParams && value.isNotBlank()) return true
            if (key == "source" && value.contains("yt_ad")) return true
        }
        return false
    }

    fun extractQueryParam(rawUrl: String, targetKey: String): String? {
        val params = parseRawQueryParams(rawUrl)
        val match = params.firstOrNull { it.first.equals(targetKey, ignoreCase = true) } ?: return null
        return decodeQueryValue(match.second)
    }

    fun extractContentLength(rawUrl: String): Long {
        val clen = extractQueryParam(rawUrl, "clen")?.trim() ?: return -1L
        return clen.toLongOrNull()?.takeIf { it > 0L } ?: -1L
    }

    fun extractMimeFromUrl(rawUrl: String): String {
        return extractQueryParam(rawUrl, "mime")?.trim().orEmpty()
    }

    fun extractItag(rawUrl: String): Int? {
        return extractQueryParam(rawUrl, "itag")?.trim()?.toIntOrNull()
    }

    fun normalizeVideoPlaybackUrl(rawUrl: String): String {
        if (!isVideoPlaybackUrl(rawUrl)) return rawUrl
        val hashIndex = rawUrl.indexOf('#')
        val withoutHash = if (hashIndex >= 0) rawUrl.substring(0, hashIndex) else rawUrl
        val qIndex = withoutHash.indexOf('?')
        if (qIndex < 0) return rawUrl

        val base = withoutHash.substring(0, qIndex)
        val query = withoutHash.substring(qIndex + 1)
        val filtered = query.split('&')
            .filter { part ->
                if (part.isBlank()) return@filter false
                val key = part.substringBefore('=').lowercase()
                key !in chunkOnlyParams
            }
        return if (filtered.isEmpty()) base else "$base?${filtered.joinToString("&")}"
    }

    fun describeVideoPlaybackFormat(rawUrl: String, contentType: String = ""): String {
        val itag = extractItag(rawUrl)
        val itagText = itag?.let { knownItagLabels[it] }
        if (!itagText.isNullOrBlank()) return itagText

        val mime = extractMimeFromUrl(rawUrl).ifBlank { contentType }.lowercase()
        return when {
            mime.contains("video/mp4") -> "MP4"
            mime.contains("video/webm") -> "WEBM"
            mime.contains("audio/mp4") -> "M4A Audio"
            mime.contains("audio/webm") -> "OPUS Audio"
            else -> "Video"
        }
    }

    /**
     * Parses `ytInitialPlayerResponse` from YouTube HTML and returns deduplicated,
     * clean [DetectedMediaItem] entries (direct progressive/adaptive formats, HLS/DASH manifests,
     * and VTT caption tracks). Encrypted/signature-ciphered entries without a direct `url` are
     * intentionally skipped.
     */
    fun extractFromHtml(rawHtml: String, pageUrl: String): List<DetectedMediaItem> {
        if (rawHtml.isBlank()) return emptyList()
        val jsonText = extractPlayerResponseJson(rawHtml) ?: return emptyList()
        return extractFromPlayerResponseJson(jsonText, pageUrl)
    }

    fun extractFromPlayerResponseJson(jsonText: String, pageUrl: String): List<DetectedMediaItem> {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return emptyList()
        val videoDetails = root.optJSONObject("videoDetails")
        val rawTitle = videoDetails?.optString("title").orEmpty().trim().ifBlank { "YouTube Video" }
        val durationSec = videoDetails?.optString("lengthSeconds")?.toIntOrNull() ?: 0
        val thumbnailUrl = extractBestThumbnail(videoDetails)
        val sourceHost = UrlNormalizer.extractHost(pageUrl).ifBlank { "youtube.com" }

        val progressive = mutableListOf<DetectedMediaItem>()
        val streams = mutableListOf<DetectedMediaItem>()
        val adaptive = mutableListOf<DetectedMediaItem>()
        val captions = mutableListOf<DetectedMediaItem>()
        val seen = LinkedHashSet<String>()

        val streamingData = root.optJSONObject("streamingData")
        if (streamingData != null) {
            val hlsUrl = streamingData.optString("hlsManifestUrl").trim()
            if (hlsUrl.startsWith("http", ignoreCase = true) && seen.add(hlsUrl)) {
                streams += DetectedMediaItem(
                    url = hlsUrl,
                    title = "$rawTitle (HLS Live/Stream)",
                    category = MediaCategory.STREAM,
                    formatLabel = "M3U8",
                    pageUrl = pageUrl,
                    sourceHost = sourceHost,
                    durationSec = durationSec,
                    thumbnailUrl = thumbnailUrl,
                    isTemporaryUrl = true,
                )
            }

            val dashUrl = streamingData.optString("dashManifestUrl").trim()
            if (dashUrl.startsWith("http", ignoreCase = true) && seen.add(dashUrl)) {
                streams += DetectedMediaItem(
                    url = dashUrl,
                    title = "$rawTitle (DASH Stream)",
                    category = MediaCategory.STREAM,
                    formatLabel = "DASH",
                    pageUrl = pageUrl,
                    sourceHost = sourceHost,
                    durationSec = durationSec,
                    thumbnailUrl = thumbnailUrl,
                    isTemporaryUrl = true,
                )
            }

            parseFormatsArray(
                arr = streamingData.optJSONArray("formats"),
                pageUrl = pageUrl,
                sourceHost = sourceHost,
                baseTitle = rawTitle,
                defaultDurationSec = durationSec,
                thumbnailUrl = thumbnailUrl,
                isAdaptive = false,
                seen = seen,
                out = progressive,
            )

            parseFormatsArray(
                arr = streamingData.optJSONArray("adaptiveFormats"),
                pageUrl = pageUrl,
                sourceHost = sourceHost,
                baseTitle = rawTitle,
                defaultDurationSec = durationSec,
                thumbnailUrl = thumbnailUrl,
                isAdaptive = true,
                seen = seen,
                out = adaptive,
            )
        }

        val captionTracks = root.optJSONObject("captions")
            ?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks")
        if (captionTracks != null) {
            for (i in 0 until captionTracks.length()) {
                val track = captionTracks.optJSONObject(i) ?: continue
                val baseUrl = track.optString("baseUrl").trim()
                if (!baseUrl.startsWith("http", ignoreCase = true)) continue
                val vttUrl = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=vtt"
                if (!seen.add(vttUrl)) continue
                val lang = track.optString("languageCode").ifBlank { "und" }
                val nameObj = track.optJSONObject("name")
                val label = nameObj?.optString("simpleText")
                    ?.ifBlank {
                        nameObj.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                    }
                    .orEmpty()
                    .ifBlank { lang }
                captions += DetectedMediaItem(
                    url = vttUrl,
                    title = "$rawTitle - $label",
                    category = MediaCategory.SUBTITLE,
                    formatLabel = "VTT",
                    pageUrl = pageUrl,
                    sourceHost = sourceHost,
                    language = lang,
                    trackLabel = label,
                )
            }
        }

        // Progressive (audio+video combined) first, then HLS/DASH, then adaptive formats, then subtitles
        val combined = progressive + streams + adaptive + captions
        return MediaJunkFilter.filterClean(combined)
    }

    private fun parseFormatsArray(
        arr: JSONArray?,
        pageUrl: String,
        sourceHost: String,
        baseTitle: String,
        defaultDurationSec: Int,
        thumbnailUrl: String,
        isAdaptive: Boolean,
        seen: MutableSet<String>,
        out: MutableList<DetectedMediaItem>,
    ) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val fmt = arr.optJSONObject(i) ?: continue
            val directUrl = fmt.optString("url").trim()
            if (!directUrl.startsWith("http", ignoreCase = true)) continue
            val cleanUrl = normalizeVideoPlaybackUrl(directUrl)
            if (isYouTubeAdPlaybackUrl(cleanUrl)) continue
            if (!seen.add(cleanUrl)) continue

            val rawMime = fmt.optString("mimeType").ifBlank { extractMimeFromUrl(cleanUrl) }
            val mimeBase = rawMime.substringBefore(';').trim().lowercase()
            val category = when {
                mimeBase.startsWith("audio/") -> MediaCategory.AUDIO
                mimeBase.startsWith("video/") -> MediaCategory.VIDEO
                else -> MediaFormatHelper.inferCategory(cleanUrl, rawMime)
            }
            if (category == MediaCategory.OTHER) continue

            val formatLabel = when {
                mimeBase.contains("webm") -> "WEBM"
                mimeBase.contains("audio/mp4") -> "M4A"
                mimeBase.contains("video/mp4") -> "MP4"
                else -> MediaFormatHelper.inferFormat(cleanUrl, rawMime)
            }

            val sizeBytes = fmt.optString("contentLength").toLongOrNull()
                ?.takeIf { it > 0L }
                ?: extractContentLength(cleanUrl)
            if (category == MediaCategory.VIDEO && sizeBytes in 1L until MediaJunkFilter.MIN_VIDEO_BYTES) {
                continue
            }

            val width = fmt.optInt("width", 0)
            val height = fmt.optInt("height", 0)
            val resolution = if (width > 0 && height > 0) "${width}x${height}" else ""
            val durationMs = fmt.optString("approxDurationMs").toLongOrNull() ?: 0L
            val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else defaultDurationSec
            val qualityLabel = fmt.optString("qualityLabel").trim()
            val itag = fmt.optInt("itag", -1).takeIf { it > 0 }
            val tagSuffix = when {
                category == MediaCategory.AUDIO -> itag?.let { knownItagLabels[it] } ?: "$formatLabel Audio"
                qualityLabel.isNotBlank() && isAdaptive -> "$qualityLabel $formatLabel (Video)"
                qualityLabel.isNotBlank() -> "$qualityLabel $formatLabel"
                else -> describeVideoPlaybackFormat(cleanUrl, rawMime)
            }

            out += DetectedMediaItem(
                url = cleanUrl,
                title = "$baseTitle [$tagSuffix]",
                category = category,
                formatLabel = formatLabel,
                pageUrl = pageUrl,
                sourceHost = sourceHost,
                resolution = resolution,
                durationSec = durationSec,
                sizeBytes = sizeBytes,
                thumbnailUrl = thumbnailUrl,
                isTemporaryUrl = true,
            )
        }
    }

    private fun extractBestThumbnail(videoDetails: JSONObject?): String {
        val thumbs = videoDetails?.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val u = t.optString("url").trim()
            val w = t.optInt("width", 0)
            if (u.startsWith("http", ignoreCase = true) && w >= bestWidth) {
                bestWidth = w
                bestUrl = u
            }
        }
        return bestUrl
    }

    fun extractPlayerResponseJson(html: String): String? {
        for (marker in playerResponseMarkers) {
            var searchFrom = 0
            while (searchFrom < html.length) {
                val idx = html.indexOf(marker, searchFrom)
                if (idx < 0) break
                val startObj = html.indexOf('{', idx + marker.length)
                if (startObj < 0) break
                val extracted = extractBalancedJsonObject(html, startObj)
                if (extracted != null && extracted.contains("\"streamingData\"")) {
                    return extracted
                }
                searchFrom = startObj + 1
            }
        }
        return null
    }

    private fun extractBalancedJsonObject(source: String, startIndex: Int): String? {
        if (startIndex !in source.indices || source[startIndex] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        val maxEnd = (startIndex + 600_000).coerceAtMost(source.length)
        for (i in startIndex until maxEnd) {
            val c = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (c == '{') depth++
            else if (c == '}') {
                depth--
                if (depth == 0) {
                    return source.substring(startIndex, i + 1)
                }
            }
        }
        return null
    }

    private fun parseHost(rawUrl: String): String? = safeUri(rawUrl)?.host?.lowercase()?.trimEnd('.')

    private fun safeUri(rawUrl: String): URI? = try {
        URI(rawUrl)
    } catch (_: Exception) {
        null
    }

    private fun parseRawQueryParams(rawUrl: String): List<Pair<String, String>> {
        val query = rawUrl.substringBefore('#').substringAfter('?', "")
        if (query.isBlank()) return emptyList()
        return query.split('&').mapNotNull { part ->
            if (part.isBlank()) null
            else {
                val eq = part.indexOf('=')
                if (eq < 0) part to ""
                else part.substring(0, eq) to part.substring(eq + 1)
            }
        }
    }

    private fun decodeQueryValue(raw: String): String {
        return runCatching {
            URLDecoder.decode(raw, StandardCharsets.UTF_8.toString())
        }.getOrDefault(raw)
    }
}
