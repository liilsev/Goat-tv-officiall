package com.example.media

import java.net.URI
import java.util.UUID

enum class MediaCategory {
    VIDEO,
    AUDIO,
    STREAM,
    SUBTITLE,
    OTHER
}

data class DetectedMediaItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val title: String,
    val category: MediaCategory,
    val formatLabel: String,
    val pageUrl: String,
    val sourceHost: String,
    val resolution: String = "",
    val durationSec: Int = 0,
    val sizeBytes: Long = -1L,
    val thumbnailUrl: String = "",
    val language: String = "",
    val trackLabel: String = "",
    val isDrmOrEncrypted: Boolean = false,
    val isTemporaryUrl: Boolean = false,
    val variants: List<HlsVariant> = emptyList(),
    val hlsSubtitles: List<HlsTrack> = emptyList(),
    val hlsAudioTracks: List<HlsTrack> = emptyList(),
)

data class HlsVariant(
    val url: String,
    val resolution: String,
    val bandwidthBps: Long,
    val codecs: String = "",
) {
    val qualityLabel: String
        get() = when {
            resolution.isNotBlank() -> "$resolution (${bandwidthBps / 1000} kbps)"
            bandwidthBps > 0 -> "${bandwidthBps / 1000} kbps"
            else -> "Stream"
        }
}

data class HlsTrack(
    val url: String,
    val name: String,
    val language: String,
    val isSubtitle: Boolean,
)

data class HlsPlaylistInfo(
    val isMaster: Boolean,
    val isEncrypted: Boolean,
    val variants: List<HlsVariant> = emptyList(),
    val mediaTracks: List<HlsTrack> = emptyList(),
    val segmentUrls: List<String> = emptyList(),
    val totalDurationSec: Double = 0.0,
    val initSegmentUrl: String? = null,
)

/**
 * Pure Kotlin HLS (.m3u8) playlist parser handling master variants, audio/subtitle tracks,
 * media segment lists, and honest detection of `#EXT-X-KEY` encrypted/DRM playlists.
 */
object HlsParser {

    private val attrRegex = Regex("""([A-Z0-9-]+)=("([^"]*)"|[^,]*)""")

    fun parse(content: String, baseUrl: String): HlsPlaylistInfo {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.none { it.startsWith("#EXTM3U") }) {
            return HlsPlaylistInfo(isMaster = false, isEncrypted = false)
        }

        val isMaster = lines.any { it.startsWith("#EXT-X-STREAM-INF") }
        val isEncrypted = lines.any { line ->
            line.startsWith("#EXT-X-KEY") && !line.contains("METHOD=NONE", ignoreCase = true)
        }

        val variants = mutableListOf<HlsVariant>()
        val tracks = mutableListOf<HlsTrack>()
        val segments = mutableListOf<String>()
        var totalDuration = 0.0
        var initSegmentUrl: String? = null

        var pendingBandwidth = 0L
        var pendingResolution = ""
        var pendingCodecs = ""
        var expectingVariantUrl = false
        var expectingSegmentUrl = false

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = parseAttributes(line.removePrefix("#EXT-X-MAP:"))
                    val uri = attrs["URI"].orEmpty()
                    if (uri.isNotBlank()) {
                        initSegmentUrl = resolveUrl(baseUrl, uri)
                    }
                }

                line.startsWith("#EXT-X-MEDIA:") -> {
                    val attrs = parseAttributes(line.removePrefix("#EXT-X-MEDIA:"))
                    val type = attrs["TYPE"].orEmpty().uppercase()
                    val uri = attrs["URI"].orEmpty()
                    if (uri.isNotBlank() && (type == "SUBTITLES" || type == "AUDIO")) {
                        tracks += HlsTrack(
                            url = resolveUrl(baseUrl, uri),
                            name = attrs["NAME"] ?: type,
                            language = attrs["LANGUAGE"] ?: "und",
                            isSubtitle = type == "SUBTITLES"
                        )
                    }
                }

                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    val attrs = parseAttributes(line.removePrefix("#EXT-X-STREAM-INF:"))
                    pendingBandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
                    pendingResolution = attrs["RESOLUTION"].orEmpty()
                    pendingCodecs = attrs["CODECS"].orEmpty()
                    expectingVariantUrl = true
                }

                line.startsWith("#EXTINF:") -> {
                    val durStr = line.removePrefix("#EXTINF:").substringBefore(",").trim()
                    totalDuration += durStr.toDoubleOrNull() ?: 0.0
                    expectingSegmentUrl = true
                }

                !line.startsWith("#") -> {
                    val absUrl = resolveUrl(baseUrl, line)
                    if (expectingVariantUrl) {
                        variants += HlsVariant(
                            url = absUrl,
                            resolution = pendingResolution,
                            bandwidthBps = pendingBandwidth,
                            codecs = pendingCodecs
                        )
                        expectingVariantUrl = false
                        pendingBandwidth = 0L
                        pendingResolution = ""
                        pendingCodecs = ""
                    } else if (expectingSegmentUrl) {
                        segments += absUrl
                        expectingSegmentUrl = false
                    }
                }
            }
        }

        return HlsPlaylistInfo(
            isMaster = isMaster,
            isEncrypted = isEncrypted,
            variants = variants.sortedByDescending { it.bandwidthBps },
            mediaTracks = tracks,
            segmentUrls = segments,
            totalDurationSec = totalDuration,
            initSegmentUrl = initSegmentUrl
        )
    }

    private fun parseAttributes(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        attrRegex.findAll(raw).forEach { match ->
            val key = match.groupValues[1].uppercase()
            val quoted = match.groupValues[3]
            val value = if (match.groupValues[2].startsWith("\"")) quoted else match.groupValues[2]
            result[key] = value
        }
        return result
    }

    fun resolveUrl(baseUrl: String, relativeOrAbs: String): String {
        return try {
            URI(baseUrl).resolve(relativeOrAbs).toString()
        } catch (_: Exception) {
            relativeOrAbs
        }
    }
}

/**
 * Pure Kotlin subtitle format detector and real bidirectional VTT <-> SRT converter.
 */
object SubtitleConverter {

    private val vttTimestamp = Regex("""(\d{2}:)?\d{2}:\d{2}\.\d{3}""")
    private val srtTimestamp = Regex("""\d{2}:\d{2}:\d{2},\d{3}""")

    fun vttToSrt(vttContent: String): String {
        val normalized = vttContent.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("\n{2,}"))
        val out = StringBuilder()
        var index = 1

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val first = lines.first().trim()
            if (first.startsWith("WEBVTT") || first.startsWith("NOTE") || first.startsWith("STYLE") || first.startsWith("REGION")) {
                continue
            }

            val timeLineIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIdx == -1) continue

            val rawTimeLine = lines[timeLineIdx]
            val parts = rawTimeLine.split("-->")
            if (parts.size < 2) continue

            val start = normalizeToSrtTime(parts[0].trim())
            val end = normalizeToSrtTime(parts[1].trim().substringBefore(" "))
            val payload = lines.drop(timeLineIdx + 1)
                .joinToString("\n") { stripVttTags(it) }
                .trim()

            if (payload.isEmpty()) continue
            if (out.isNotEmpty()) out.append("\n\n")
            out.append(index++).append("\n")
            out.append(start).append(" --> ").append(end).append("\n")
            out.append(payload)
        }
        return out.toString()
    }

    fun srtToVtt(srtContent: String): String {
        val normalized = srtContent.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("\n{2,}"))
        val out = StringBuilder("WEBVTT\n")

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val timeLineIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIdx == -1) continue

            val parts = lines[timeLineIdx].split("-->")
            if (parts.size < 2) continue

            val start = normalizeToVttTime(parts[0].trim())
            val end = normalizeToVttTime(parts[1].trim().substringBefore(" "))
            val payload = lines.drop(timeLineIdx + 1).joinToString("\n").trim()
            if (payload.isEmpty()) continue

            out.append("\n")
            out.append(start).append(" --> ").append(end).append("\n")
            out.append(payload).append("\n")
        }
        return out.toString()
    }

    private fun normalizeToSrtTime(token: String): String {
        if (srtTimestamp.matches(token)) return token
        val withHours = if (token.count { it == ':' } == 1) "00:$token" else token
        return if (vttTimestamp.matches(token)) withHours.replace('.', ',') else withHours.replace('.', ',')
    }

    private fun normalizeToVttTime(token: String): String {
        return token.replace(',', '.')
    }

    private fun stripVttTags(line: String): String {
        return line.replace(Regex("</?c[^>]*>"), "")
            .replace(Regex("<\\d{2}:\\d{2}[^>]*>"), "")
    }
}

object MediaFormatHelper {
    private val validExtRegex = Regex("^[a-z0-9]{1,5}$")

    fun inferFormat(url: String, contentType: String = ""): String {
        val cleanNoQuery = url.substringBefore("?").substringBefore("#").lowercase()
        val lastSegment = cleanNoQuery.substringAfterLast('/')
        val pathExt = if (lastSegment.contains('.')) lastSegment.substringAfterLast('.').trim() else ""
        val ct = contentType.substringBefore(';').trim().lowercase()
        val queryMime = if (YouTubeMediaParser.isVideoPlaybackUrl(url)) {
            YouTubeMediaParser.extractMimeFromUrl(url).substringBefore(';').trim().lowercase()
        } else {
            ""
        }
        val effectiveCt = ct.ifBlank { queryMime }
        val youtubeItag = if (YouTubeMediaParser.isVideoPlaybackUrl(url)) {
            YouTubeMediaParser.extractItag(url)
        } else {
            null
        }
        val youtubeAudioItags = setOf(139, 140, 141, 171, 172, 249, 250, 251, 256, 258, 335, 336)
        val youtubeVideoItags = setOf(18, 22, 37, 38, 43, 92, 93, 94, 95, 96, 133, 134, 135, 136, 137, 160, 242, 243, 244, 247, 248, 271, 298, 299, 313, 394, 395, 396, 397, 398, 399, 400, 401)
        val timedTextFmt = if (YouTubeMediaParser.isYouTubeTimedTextUrl(url)) {
            YouTubeMediaParser.extractQueryParam(url, "fmt")?.trim()?.lowercase().orEmpty()
        } else {
            ""
        }

        return when {
            pathExt == "m3u8" || effectiveCt.contains("mpegurl") -> "M3U8"
            pathExt == "mpd" || effectiveCt.contains("dash+xml") -> "DASH"
            pathExt == "ts" || effectiveCt.contains("mp2t") -> "TS"
            pathExt == "mp4" || effectiveCt == "video/mp4" -> "MP4"
            pathExt == "m4s" -> "M4S"
            youtubeItag != null && youtubeItag in youtubeVideoItags && youtubeItag in setOf(43, 242, 243, 244, 247, 248, 271, 313) -> "WEBM"
            youtubeItag != null && youtubeItag in youtubeVideoItags -> "MP4"
            pathExt == "webm" || effectiveCt.contains("webm") -> "WEBM"
            pathExt == "m4v" || effectiveCt == "video/x-m4v" -> "M4V"
            pathExt == "mov" || effectiveCt == "video/quicktime" -> "MOV"
            pathExt == "mkv" || effectiveCt == "video/x-matroska" -> "MKV"
            pathExt == "mp3" || effectiveCt == "audio/mpeg" || effectiveCt == "audio/mp3" -> "MP3"
            youtubeItag != null && youtubeItag in youtubeAudioItags && (youtubeItag == 249 || youtubeItag == 250 || youtubeItag == 251 || youtubeItag == 171 || youtubeItag == 172) -> "WEBM"
            youtubeItag != null && youtubeItag in youtubeAudioItags -> "M4A"
            // Unknown YouTube playback itags are not assumed to be video.
            pathExt == "m4a" || effectiveCt == "audio/mp4" || effectiveCt == "audio/x-m4a" -> "M4A"
            pathExt == "aac" || effectiveCt.contains("aac") -> "AAC"
            pathExt == "ogg" || effectiveCt.contains("ogg") -> "OGG"
            pathExt == "wav" || effectiveCt.contains("wav") -> "WAV"
            pathExt == "flac" || effectiveCt.contains("flac") -> "FLAC"
            pathExt == "vtt" || timedTextFmt == "vtt" || effectiveCt.contains("vtt") -> "VTT"
            pathExt == "srt" || timedTextFmt == "srt" || effectiveCt.contains("subrip") -> "SRT"
            pathExt == "ass" || timedTextFmt == "ass" -> "ASS"
            pathExt == "ssa" || timedTextFmt == "ssa" -> "SSA"
            pathExt == "ttml" || timedTextFmt == "ttml" || effectiveCt.contains("ttml") -> "TTML"
            effectiveCt.startsWith("video/") -> "MP4"
            effectiveCt.startsWith("audio/") -> "M4A"
            pathExt.isNotBlank() && validExtRegex.matches(pathExt) -> pathExt.uppercase()
            else -> "FILE"
        }
    }

    fun inferCategory(url: String, contentType: String = ""): MediaCategory {
        val ct = contentType.lowercase()
        return when (inferFormat(url, contentType)) {
            "MP4", "WEBM", "M4V", "MOV", "MKV" -> MediaCategory.VIDEO
            "MP3", "M4A", "AAC", "OGG", "WAV", "FLAC" -> MediaCategory.AUDIO
            "M3U8", "DASH", "TS", "M4S" -> MediaCategory.STREAM
            "VTT", "SRT", "ASS", "SSA", "TTML" -> MediaCategory.SUBTITLE
            else -> when {
                ct.startsWith("video/") -> MediaCategory.VIDEO
                ct.startsWith("audio/") -> MediaCategory.AUDIO
                ct.contains("mpegurl") || ct.contains("dash+xml") -> MediaCategory.STREAM
                else -> MediaCategory.OTHER
            }
        }
    }

    fun mimeTypeForFormat(format: String): String = when (format.uppercase()) {
        "JPG", "JPEG" -> "image/jpeg"
        "PNG" -> "image/png"
        "WEBP" -> "image/webp"
        "GIF" -> "image/gif"
        "AVIF" -> "image/avif"
        "SVG" -> "image/svg+xml"
        "MP4", "M4V" -> "video/mp4"
        "MOV" -> "video/quicktime"
        "WEBM" -> "video/webm"
        "MKV" -> "video/x-matroska"
        "TS" -> "video/mp2t"
        "M3U8" -> "application/vnd.apple.mpegurl"
        "MP3" -> "audio/mpeg"
        "M4A", "AAC" -> "audio/mp4"
        "WAV" -> "audio/wav"
        "OGG" -> "audio/ogg"
        "FLAC" -> "audio/flac"
        "VTT" -> "text/vtt"
        "SRT" -> "application/x-subrip"
        "ASS", "SSA", "TTML" -> "text/plain"
        "PDF" -> "application/pdf"
        "ZIP" -> "application/zip"
        else -> "application/octet-stream"
    }

    fun isTemporaryOrSignedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("token=") ||
            lower.contains("signature=") ||
            lower.contains("expires=") ||
            lower.contains("policy=") ||
            lower.contains("x-amz-") ||
            lower.contains("sig=")
    }

    fun sanitizeFileName(raw: String, ext: String): String {
        val rawNoQuery = raw.substringBefore("?").substringBefore("#")
        val trimmedExt = ext.lowercase().removePrefix(".").trim()
        val cleanExt = if (validExtRegex.matches(trimmedExt)) trimmedExt else "bin"
        val base = rawNoQuery.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_', '.')
            .take(64)
            .ifBlank { "goat_media_${System.currentTimeMillis()}" }
        return if (base.lowercase().endsWith(".$cleanExt")) base else "$base.$cleanExt"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(java.util.Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(java.util.Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(java.util.Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "—"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%d:%02d", m, s)
    }
}

/**
 * Heuristic filter that blocks junk media (video ads, tracking pixels, pre-roll/mid-roll clips,
 * ad-network domains, tiny decorative loop videos, and UI sound effects) from polluting the
 * Media Detector while keeping genuine videos, audio, streams, and subtitles intact.
 */
object MediaJunkFilter {

    const val MIN_VIDEO_BYTES = 1024L * 1024L                // 1 MB strict minimum for videos
    private const val MIN_SHORT_VIDEO_BYTES = 1024L * 1024L  // 1 MB
    private const val MIN_AUDIO_BYTES = 24L * 1024L          // 24 KB
    private const val MIN_VIDEO_SHORT_SIDE = 120
    private const val MIN_VIDEO_LONG_SIDE = 240

    private val adDomainSuffixes = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "imasdk.googleapis.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "adsrvr.org",
        "adnxs.com",
        "adnxs-simple.com",
        "advertising.com",
        "adform.net",
        "adroll.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "zemanta.com",
        "teads.tv",
        "spotxchange.com",
        "spotx.tv",
        "springserve.com",
        "tremorhub.com",
        "connatix.com",
        "aniview.com",
        "primis.tech",
        "exoclick.com",
        "exosrv.com",
        "trafficjunky.net",
        "trafficfactory.biz",
        "juicyads.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "vungle.com",
        "applovin.com",
        "unityads.unity3d.com",
        "adcolony.com",
        "tapjoy.com",
        "chartboost.com",
        "mopub.com",
        "inmobi.com",
        "ironsrc.com",
        "bidswitch.net",
        "smartadserver.com",
        "amazon-adsystem.com",
        "moatads.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "innovid.com",
        "flashtalking.com",
        "serving-sys.com",
        "eyeblaster.net",
        "freewheel.tv",
        "fwmrm.net",
        "yieldmo.com",
        "33across.com",
        "gumgum.com",
        "kargo.com",
        "medianet.com",
        "media.net",
        "sharethrough.com",
        "vidazoo.com",
        "playwire.com",
        "bidgear.com",
        "clickadu.com",
        "adsterra.com",
        "hilltopads.com",
        "a-ads.com",
        "2mdn.net",
        "adtechus.com",
        "admob.com",
        "realsrv.com",
        "magsrv.com",
        "adsco.re",
        "adspyglass.com",
        "scorecardresearch.com",
        "quantserve.com",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "adobedtm.com",
        "yandexadexchange.net",
        "ads.yahoo.com",
        "ads.twitter.com",
        "ads-api.twitter.com",
        "an.facebook.com",
        "tr.facebook.com",
        "analytics.tiktok.com",
        "hotjar.com",
    )

    private val adSubdomainRegex = Regex("""^(ads|adserver|adservice|pagead|vast|vpaid|pixel|beacon|telemetry|analytics|tracking)\.""")

    private val adPathRegex = Regex(
        """/(?:ads|ad|adserver|adsystem|advert|advertisement|advertisements|preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|ima|instream|outstream|bumper|creative|creatives|doubleclick|pagead|gampad|syndication|ad_break|adbreak|video-ad|videoad|ad-assets|beacon|telemetry|tracking|previews?|hover-previews?|storyboards?|sprites?)(?:/|$|\?)""",
        RegexOption.IGNORE_CASE
    )

    private val junkFilenameRegex = Regex(
        """(?:^|[/_\-.])(?:preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|doubleclick|pagead|adsense|adbreak|ad_break|videoad|video_ad|ad_video|sponsored_ad|adunit|adcreative|bumper|commercial|blank|empty|spacer|pixel|dummy|placeholder|silent|loader|loading|spinner|thumb|thumbnail|hover|sprite|storyboard|scrub|banner|hero|bg|background)(?:\d*)?(?:$|[/_\-.])""",
        RegexOption.IGNORE_CASE
    )

    private val rawSegmentExtRegex = Regex("""\.(?:ts|m4s|m4f|cmfv|cmfa)$""", RegexOption.IGNORE_CASE)

    private val segmentFilenameRegex = Regex(
        """^(?:init|seg|segment|chunk|frag|fragment|media|part|slice)(?:[_-]?\d+)?(?:\.(?:mp4|m4v|m4s|m4a|ts|webm|aac))?$""",
        RegexOption.IGNORE_CASE
    )

    private val segmentPathRegex = Regex(
        """/(?:segments?|chunks?|fragments?|hls-segments?)/(?:[^/]+\.(?:ts|m4s|mp4|webm|aac))$""",
        RegexOption.IGNORE_CASE
    )

    private val adQueryRegex = Regex(
        """[?&](?:ad_type|adunit|ad_id|adid|vast_version|vpaid|preroll|gdfp_req|correlator|bytestart|byteend)=""",
        RegexOption.IGNORE_CASE
    )

    private val adTitleRegex = Regex(
        """^(?:ad|ads|advertisement|sponsored|sponsored content|video ad|pre-?roll|mid-?roll|post-?roll|commercial|hover preview|preview clip|loading|spinner)$""",
        RegexOption.IGNORE_CASE
    )

    private val resolutionRegex = Regex("""(\d+)\s*[xX×]\s*(\d+)""")

    fun filterClean(items: List<DetectedMediaItem>): List<DetectedMediaItem> =
        items.filterNot { isJunkMedia(it) }

    fun isJunkMedia(item: DetectedMediaItem): Boolean = junkReason(item) != null

    fun junkReason(item: DetectedMediaItem): String? {
        val url = item.url.trim()
        if (url.isBlank()) return "Empty URL"
        if (url.startsWith("data:", ignoreCase = true)) return "Inline data URI"
        if (url.startsWith("blob:", ignoreCase = true)) return "Unplayable blob URL"
        if (item.isDrmOrEncrypted && !url.lowercase().contains(".m3u8") && !url.lowercase().contains(".mpd")) {
            return "Unplayable encrypted stream"
        }

        // Always allow subtitles from valid hosts unless served from an ad network
        if (isAdUrl(url, strictPathCheck = item.category != MediaCategory.SUBTITLE)) {
            return "Ad or tracking URL"
        }

        if (item.category != MediaCategory.SUBTITLE && isRawSegmentUrl(url)) {
            return "Raw stream segment chunk"
        }

        val cleanTitle = item.title.trim()
        if (cleanTitle.isNotBlank() && adTitleRegex.matches(cleanTitle)) {
            return "Ad-labeled media"
        }

        if (item.category == MediaCategory.SUBTITLE || item.category == MediaCategory.STREAM) {
            // Never size-filter full playlists (.m3u8/.mpd) or subtitle files (.vtt/.srt)
            return null
        }

        if (item.category == MediaCategory.VIDEO) {
            if (isTinyResolution(item.resolution)) {
                return "Tiny resolution (${item.resolution})"
            }
            if (item.sizeBytes in 1L until MIN_VIDEO_BYTES) {
                return "Tiny video (${item.sizeBytes} bytes)"
            }
            if (item.durationSec in 1..3) {
                return "Micro loop video (${item.durationSec}s)"
            }
            if (item.durationSec in 1..10 && item.sizeBytes in 1L until MIN_SHORT_VIDEO_BYTES) {
                return "Short junk/promo clip (${item.durationSec}s)"
            }
        }

        if (item.category == MediaCategory.AUDIO) {
            if (item.sizeBytes in 1L until MIN_AUDIO_BYTES) {
                return "Tiny audio/UI effect (${item.sizeBytes} bytes)"
            }
            if (item.durationSec in 1..3) {
                return "Micro audio effect (${item.durationSec}s)"
            }
        }

        return null
    }

    fun isRawSegmentUrl(rawUrl: String): Boolean {
        val uri = try {
            java.net.URI(rawUrl)
        } catch (_: Exception) {
            null
        }
        val path = (uri?.path ?: rawUrl.substringBefore('?').substringBefore('#')).lowercase()
        val lastSegment = path.substringAfterLast('/')
        if (rawSegmentExtRegex.containsMatchIn(lastSegment)) return true
        if (lastSegment.isNotBlank() && segmentFilenameRegex.matches(lastSegment)) {
            // Allow generic "media.mp4" only if not inside a chunk directory, wait — avoid blocking plain "video.mp4"
            if (!lastSegment.startsWith("media.") && !lastSegment.startsWith("part.")) {
                return true
            }
            if (segmentPathRegex.containsMatchIn(path)) return true
        }
        if (segmentPathRegex.containsMatchIn(path)) return true
        val query = uri?.rawQuery?.let { "?$it" }.orEmpty()
        if (query.contains("bytestart=", ignoreCase = true) || query.contains("byteend=", ignoreCase = true)) {
            return true
        }
        return false
    }

    fun isAdUrl(rawUrl: String, strictPathCheck: Boolean = true): Boolean {
        val uri = try {
            java.net.URI(rawUrl)
        } catch (_: Exception) {
            null
        }
        val host = uri?.host.orEmpty().lowercase().trimEnd('.')
        if (host.isNotBlank()) {
            if (adDomainSuffixes.any { domain -> host == domain || host.endsWith(".$domain") }) {
                return true
            }
            if (adSubdomainRegex.containsMatchIn(host)) {
                return true
            }
        }

        if (!strictPathCheck) return false

        val path = uri?.path.orEmpty()
        val query = uri?.rawQuery?.let { "?$it" }.orEmpty()
        val fullPath = "$path$query"

        if (adPathRegex.containsMatchIn(path)) return true
        if (adQueryRegex.containsMatchIn(query)) return true
        if (YouTubeMediaParser.isVideoPlaybackUrl(rawUrl) && YouTubeMediaParser.isYouTubeAdPlaybackUrl(rawUrl)) {
            return true
        }

        val lastSegment = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
        if (lastSegment.isNotBlank() && junkFilenameRegex.containsMatchIn(lastSegment)) {
            return true
        }
        if (fullPath.contains("2mdn.net", ignoreCase = true) || fullPath.contains("googlesyndication", ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun isTinyResolution(resolution: String): Boolean {
        if (resolution.isBlank()) return false
        val match = resolutionRegex.find(resolution) ?: return false
        val w = match.groupValues[1].toIntOrNull() ?: return false
        val h = match.groupValues[2].toIntOrNull() ?: return false
        if (w <= 0 || h <= 0) return false
        val shortSide = minOf(w, h)
        val longSide = maxOf(w, h)
        return shortSide < MIN_VIDEO_SHORT_SIDE || longSide < MIN_VIDEO_LONG_SIDE
    }
}

