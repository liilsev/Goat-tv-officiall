package com.example.media

import com.example.browser.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import io.github.shalva97.initNewPipe
import org.schabi.newpipe.extractor.ServiceList
import java.util.concurrent.atomic.AtomicBoolean
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Native Kotlin OkHttp media scanner that complements the GeckoView WebExtension and
 * MediaSession APIs. Inspects accessible page HTML, meta tags, `<video>/<audio>/<source>/<track>`,
 * JSON-LD, and inline script blocks (including escaped `\/` URLs) so media is detected even when
 * content scripts are delayed or blocked.
 */
object PageMediaScanner {

    private const val MAX_BODY_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private val newPipeInitialized = AtomicBoolean(false)
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 15; Mobile; rv:162.0) Gecko/162.0 Firefox/162.0"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val titleRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val mediaTagAttrRegex = Regex(
        """<(?:video|audio|source)[^>]*?\b(?:src|data-src|data-video-src|data-hls)\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val typeAttrRegex = Regex("""\btype\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val posterAttrRegex = Regex("""\bposter\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val trackTagRegex = Regex("""<track\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val srcAttrRegex = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val srclangAttrRegex = Regex("""\bsrclang\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val labelAttrRegex = Regex("""\blabel\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val ogMetaRegex = Regex(
        """<meta[^>]*?(?:property|name)\s*=\s*["'](?:og:video(?::url|:secure_url)?|og:audio(?::url|:secure_url)?|twitter:player:stream)["'][^>]*?content\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val ogMetaReversedRegex = Regex(
        """<meta[^>]*?content\s*=\s*["']([^"']+)["'][^>]*?(?:property|name)\s*=\s*["'](?:og:video(?::url|:secure_url)?|og:audio(?::url|:secure_url)?|twitter:player:stream)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val jsonMediaKeyRegex = Regex(
        """"(?:contentUrl|embedUrl|videoUrl|streamUrl|audioUrl|hlsUrl|dashUrl|file|src)"\s*:\s*"((?:https?:|//)[^"\\\s]{6,}(?:\\/[A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]*)*)"""",
        RegexOption.IGNORE_CASE
    )
    private val directMediaUrlRegex = Regex(
        """(?:https?:)?//[A-Za-z0-9.-]+\.[A-Za-z]{2,}(?::\d+)?/[^\s"'<>\\()]+?\.(?:mp4|webm|m4v|mov|mp3|m4a|aac|ogg|wav|flac|m3u8|mpd|vtt|srt|ass|ssa|ttml)(?:\?[^\s"'<>\\()]*)?""",
        RegexOption.IGNORE_CASE
    )

    suspend fun probeContentLength(url: String, pageUrl: String = ""): Long = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext -1L
        }
        if (YouTubeMediaParser.isVideoPlaybackUrl(url)) {
            val clen = YouTubeMediaParser.extractContentLength(url)
            if (clen > 0L) return@withContext clen
        }
        val ref = pageUrl.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) } ?: url
        // Try HEAD first (fast, zero body bytes)
        val headLength = runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", MOBILE_UA)
                .header("Referer", ref)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) -1L
                else resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)
        if (headLength > 0L) return@withContext headLength

        // Fallback to single-byte Range GET to read Content-Range total size
        runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", MOBILE_UA)
                .header("Referer", ref)
                .header("Range", "bytes=0-0")
                .build()
            client.newCall(req).execute().use { resp ->
                val contentRange = resp.header("Content-Range").orEmpty()
                val totalFromRange = contentRange.substringAfter('/', "").trim().toLongOrNull()
                if (totalFromRange != null && totalFromRange > 0L) {
                    totalFromRange
                } else {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
            }
        }.getOrDefault(-1L)
    }

    suspend fun scanUrl(pageUrl: String): List<DetectedMediaItem> = withContext(Dispatchers.IO) {
        if (!pageUrl.startsWith("http://", ignoreCase = true) &&
            !pageUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext emptyList()
        }

        // Direct media URL opened in browser tab
        val directCat = MediaFormatHelper.inferCategory(pageUrl)
        if (directCat != MediaCategory.OTHER) {
            val fmt = MediaFormatHelper.inferFormat(pageUrl)
            val host = UrlNormalizer.extractHost(pageUrl)
            return@withContext MediaJunkFilter.filterClean(
                listOf(
                    DetectedMediaItem(
                        url = pageUrl,
                        title = filenameFromUrl(pageUrl, fmt),
                        category = directCat,
                        formatLabel = fmt,
                        pageUrl = pageUrl,
                        sourceHost = host,
                        isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(pageUrl),
                    )
                )
            )
        }

        val request = Request.Builder()
            .url(pageUrl)
            .header("User-Agent", MOBILE_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Referer", pageUrl)
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val directMimeCat = MediaFormatHelper.inferCategory(pageUrl, contentType)
                if (directMimeCat != MediaCategory.OTHER) {
                    val fmt = MediaFormatHelper.inferFormat(pageUrl, contentType)
                    val len = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    return@withContext MediaJunkFilter.filterClean(
                        listOf(
                            DetectedMediaItem(
                                url = response.request.url.toString(),
                                title = filenameFromUrl(response.request.url.toString(), fmt),
                                category = directMimeCat,
                                formatLabel = fmt,
                                pageUrl = pageUrl,
                                sourceHost = UrlNormalizer.extractHost(pageUrl),
                                sizeBytes = len,
                                isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(response.request.url.toString()),
                            )
                        )
                    )
                }

                if (contentType.isNotBlank() &&
                    !contentType.contains("html") &&
                    !contentType.contains("xml") &&
                    !contentType.contains("json") &&
                    !contentType.contains("text/")
                ) {
                    return@withContext emptyList()
                }

                val body = response.body ?: return@withContext emptyList()
                val bytes = body.source().use { source ->
                    source.request(MAX_BODY_BYTES.toLong())
                    val available = source.buffer.size.coerceAtMost(MAX_BODY_BYTES.toLong())
                    source.buffer.readByteArray(available)
                }
                val html = bytes.toString(Charsets.UTF_8)
                val finalPageUrl = response.request.url.toString()
                val htmlItems = extractFromHtml(html, finalPageUrl)
                if (YouTubeMediaParser.isYouTubeUrl(finalPageUrl)) {
                    return@withContext MediaJunkFilter.filterClean(extractWithYouTubeExtractor(finalPageUrl, htmlItems)).take(60)
                }
                htmlItems
            }
        }.getOrElse { emptyList() }
    }

    private fun ensureNewPipeInitialized() {
        synchronized(newPipeInitialized) {
            if (!newPipeInitialized.get()) {
                initNewPipe()
                newPipeInitialized.set(true)
            }
        }
    }

    /**
     * Re-extract a YouTube stream immediately before downloading. Media Radar entries can
     * outlive YouTube's signed CDN URLs, which then fail with HTTP 403.
     */
    fun refreshYouTubeStreamUrl(pageUrl: String, category: MediaCategory, preferredFormat: String): String? {
        if (!YouTubeMediaParser.isYouTubeUrl(pageUrl)) return null
        return runCatching {
            ensureNewPipeInitialized()
            val extractor = ServiceList.YouTube.getStreamExtractor(pageUrl)
            extractor.fetchPage()
            when (category) {
                MediaCategory.AUDIO -> {
                    val streams = extractor.audioStreams
                    val preferred = streams.firstOrNull {
                        it.codec.equals(preferredFormat, ignoreCase = true) ||
                            it.codec.contains(preferredFormat, ignoreCase = true)
                    }
                    (preferred ?: streams.maxByOrNull { it.averageBitrate })?.content
                }
                MediaCategory.VIDEO, MediaCategory.STREAM -> {
                    val streams = extractor.videoStreams
                    streams.maxByOrNull { stream ->
                        stream.resolution.filter(Char::isDigit).toIntOrNull() ?: 0
                    }?.content
                }
                else -> null
            }?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }.getOrNull()
    }

    /**
     * Uses NewPipe's maintained player parser to resolve YouTube signatureCipher URLs.
     * This runs on scanUrl's IO dispatcher; the existing HTML parser remains the fallback.
     */
    private fun extractWithYouTubeExtractor(pageUrl: String, fallback: List<DetectedMediaItem>): List<DetectedMediaItem> {
        return runCatching {
            ensureNewPipeInitialized()
            val extractor = ServiceList.YouTube.getStreamExtractor(pageUrl)
            extractor.fetchPage()
            val title = extractor.name.ifBlank { "YouTube Video" }
            val duration = extractor.length.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val results = mutableListOf<DetectedMediaItem>()
            extractor.audioStreams.forEach { stream ->
                val mediaUrl = stream.content
                if (mediaUrl.startsWith("https://") || mediaUrl.startsWith("http://")) {
                    results += DetectedMediaItem(url = mediaUrl, title = title + " [" + stream.codec + " Audio • " + stream.averageBitrate + " kbps]", category = MediaCategory.AUDIO, formatLabel = stream.codec.ifBlank { "YouTube Audio" }, pageUrl = pageUrl, sourceHost = "youtube.com", durationSec = duration, isTemporaryUrl = true)
                }
            }
            extractor.videoStreams.forEach { stream ->
                val mediaUrl = stream.content
                if (mediaUrl.startsWith("https://") || mediaUrl.startsWith("http://")) {
                    results += DetectedMediaItem(url = mediaUrl, title = title + " [" + stream.resolution + " Video]", category = MediaCategory.VIDEO, formatLabel = "YouTube Video", pageUrl = pageUrl, sourceHost = "youtube.com", resolution = stream.resolution, durationSec = duration, isTemporaryUrl = true)
                }
            }
            if (results.isNotEmpty()) results else fallback
        }.getOrElse { fallback }
    }
    /**
     * Pure Kotlin HTML/JSON extractor for unit testing and offline reuse.
     */
    fun extractFromHtml(rawHtml: String, pageUrl: String): List<DetectedMediaItem> {
        if (rawHtml.isBlank()) return emptyList()
        val host = UrlNormalizer.extractHost(pageUrl)
        val pageTitle = titleRegex.find(rawHtml)
            ?.groupValues?.getOrNull(1)
            ?.replace(Regex("<[^>]+>"), "")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(80)
            .orEmpty()

        val found = LinkedHashMap<String, DetectedMediaItem>()

        fun addCandidate(
            rawUrl: String,
            contentType: String = "",
            titleHint: String = "",
            thumbnailUrl: String = "",
            language: String = "",
            trackLabel: String = "",
            forceCategory: MediaCategory? = null,
        ) {
            val cleaned = cleanExtractedUrl(rawUrl)
            if (cleaned.isBlank()) return
            if (cleaned.startsWith("data:") || cleaned.startsWith("blob:") || cleaned.startsWith("javascript:")) return
            val abs = resolveUrl(pageUrl, cleaned)
            if (!abs.startsWith("http://", ignoreCase = true) && !abs.startsWith("https://", ignoreCase = true)) return
            if (found.containsKey(abs)) return

            val inferredCat = MediaFormatHelper.inferCategory(abs, contentType)
            val category = when {
                forceCategory != null && forceCategory != MediaCategory.OTHER -> {
                    if (inferredCat != MediaCategory.OTHER) inferredCat else forceCategory
                }
                else -> inferredCat
            }
            if (category == MediaCategory.OTHER) return

            val format = MediaFormatHelper.inferFormat(abs, contentType)
            val fallbackName = filenameFromUrl(abs, format)
            val finalTitle = when {
                titleHint.isNotBlank() -> titleHint
                fallbackName.lowercase() in setOf("index.m3u8", "master.m3u8", "playlist.m3u8", "video.mp4", "stream.mp4") && pageTitle.isNotBlank() -> pageTitle
                else -> fallbackName
            }

            found[abs] = DetectedMediaItem(
                url = abs,
                title = finalTitle,
                category = category,
                formatLabel = format,
                pageUrl = pageUrl,
                sourceHost = host,
                thumbnailUrl = if (thumbnailUrl.isNotBlank()) resolveUrl(pageUrl, cleanExtractedUrl(thumbnailUrl)) else "",
                language = language,
                trackLabel = trackLabel,
                isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(abs),
            )
        }

        // 1. <video>, <audio>, <source> tags
        mediaTagAttrRegex.findAll(rawHtml).forEach { match ->
            val tag = match.value
            val src = match.groupValues[1]
            val type = typeAttrRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val poster = posterAttrRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val hintCat = if (tag.startsWith("<audio", ignoreCase = true)) MediaCategory.AUDIO else null
            addCandidate(src, contentType = type, thumbnailUrl = poster, forceCategory = hintCat)
        }

        // 2. <track> subtitles
        trackTagRegex.findAll(rawHtml).forEach { match ->
            val tag = match.value
            val src = srcAttrRegex.find(tag)?.groupValues?.getOrNull(1) ?: return@forEach
            val lang = srclangAttrRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val label = labelAttrRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            addCandidate(
                rawUrl = src,
                titleHint = label.ifBlank { lang.ifBlank { "Subtitle" } },
                language = lang,
                trackLabel = label,
                forceCategory = MediaCategory.SUBTITLE,
            )
        }

        // 3. Open Graph / Twitter player meta tags
        ogMetaRegex.findAll(rawHtml).forEach { match ->
            val url = match.groupValues[1]
            val hintCat = if (match.value.contains("og:audio", ignoreCase = true)) MediaCategory.AUDIO else null
            addCandidate(url, titleHint = pageTitle, forceCategory = hintCat)
        }
        ogMetaReversedRegex.findAll(rawHtml).forEach { match ->
            val url = match.groupValues[1]
            val hintCat = if (match.value.contains("og:audio", ignoreCase = true)) MediaCategory.AUDIO else null
            addCandidate(url, titleHint = pageTitle, forceCategory = hintCat)
        }

        // 4. Unescape JSON-encoded URLs (e.g. https:\/\/cdn.site\/v.m3u8) for script & regex scanning
        val unescaped = rawHtml
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("&amp;", "&")

        jsonMediaKeyRegex.findAll(unescaped).forEach { match ->
            val url = match.groupValues[1]
            addCandidate(url, titleHint = pageTitle)
        }

        directMediaUrlRegex.findAll(unescaped).forEach { match ->
            addCandidate(match.value)
        }

        val ytItems = if (YouTubeMediaParser.isYouTubeUrl(pageUrl) || rawHtml.contains("ytInitialPlayerResponse")) {
            YouTubeMediaParser.extractFromHtml(rawHtml, pageUrl)
        } else {
            emptyList()
        }

        val combined = (ytItems + found.values).distinctBy { it.url }
        return MediaJunkFilter.filterClean(combined).take(60)
    }

    private fun cleanExtractedUrl(raw: String): String {
        return raw.trim()
            .replace("&amp;", "&")
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .trimEnd(',', ';', ')', ']', '"', '\'')
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbs: String): String {
        if (relativeOrAbs.startsWith("//")) {
            val scheme = if (baseUrl.startsWith("http://", ignoreCase = true)) "http:" else "https:"
            return "$scheme$relativeOrAbs"
        }
        return try {
            URI(baseUrl).resolve(relativeOrAbs).toString()
        } catch (_: Exception) {
            relativeOrAbs
        }
    }

    private fun filenameFromUrl(url: String, fallback: String): String {
        val last = url.substringBefore("?").substringBefore("#").substringAfterLast('/')
        return if (last.length > 2 && last.contains('.')) last.take(80) else fallback
    }
}
