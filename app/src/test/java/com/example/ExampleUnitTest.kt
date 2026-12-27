package com.example

import com.example.browser.BrowserTab
import com.example.browser.BrowserUiState
import com.example.browser.SearchEngine
import com.example.browser.SearchEngineBlocker
import com.example.browser.UrlNormalizer
import com.example.media.DetectedMediaItem
import com.example.media.HlsParser
import com.example.media.MediaCategory
import com.example.media.MediaFormatHelper
import com.example.media.PageMediaScanner
import com.example.media.SubtitleConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `url normalizer resolves bare domains to https`() {
        assertEquals("https://mozilla.org", UrlNormalizer.resolveInput("mozilla.org", SearchEngine.GOAT_SEARCH))
    }

    @Test
    fun `url normalizer always uses Goat Search for queries`() {
        val url = UrlNormalizer.resolveInput("liquid glass android", SearchEngine.GOAT_SEARCH)
        assertTrue(url.startsWith("https://goat-search-engine.liilsev.workers.dev/search?q="))
        assertTrue(url.contains("liquid+glass+android"))
    }

    @Test
    fun `url normalizer returns native home for blank input`() {
        assertEquals("goat://home", BrowserTab.HOME_URL)
        assertEquals(BrowserTab.HOME_URL, UrlNormalizer.resolveInput("   "))
        assertEquals(BrowserTab.HOME_URL, UrlNormalizer.resolveInput("goat://home"))
    }

    @Test
    fun `search engine blocker redirects external engines and preserves queries`() {
        assertEquals(
            "https://goat-search-engine.liilsev.workers.dev/search?q=android+geckoview",
            SearchEngineBlocker.redirectIfBlocked("https://www.google.com/search?q=android+geckoview")
        )
        assertEquals(
            "https://goat-search-engine.liilsev.workers.dev/search?q=kotlin",
            SearchEngineBlocker.redirectIfBlocked("https://www.bing.com/search?q=kotlin")
        )
        assertEquals(
            "https://goat-search-engine.liilsev.workers.dev/search?q=compose",
            SearchEngineBlocker.redirectIfBlocked("https://duckduckgo.com/?q=compose")
        )
        assertEquals(
            "https://goat-search-engine.liilsev.workers.dev/search?q=music",
            SearchEngineBlocker.redirectIfBlocked("https://search.yahoo.com/search?p=music")
        )
        assertEquals(
            SearchEngine.GOAT_SEARCH.homeUrl,
            SearchEngineBlocker.redirectIfBlocked("https://google.com")
        )
        assertEquals(
            SearchEngine.GOAT_SEARCH.homeUrl,
            SearchEngineBlocker.redirectIfBlocked("https://search.brave.com/")
        )
        assertNull(SearchEngineBlocker.redirectIfBlocked("https://goat-search-engine.liilsev.workers.dev/search?q=test"))
        assertNull(SearchEngineBlocker.redirectIfBlocked("https://news.google.com/rss/articles/CBMi123"))
        assertNull(SearchEngineBlocker.redirectIfBlocked("https://developer.mozilla.org/en-US/"))
        assertNull(SearchEngineBlocker.redirectIfBlocked("https://github.com/mozilla"))
    }

    @Test
    fun `only Goat Search engine is available`() {
        assertEquals(1, SearchEngine.entries.size)
        assertEquals(SearchEngine.GOAT_SEARCH, SearchEngine.fromId("google"))
        assertEquals(SearchEngine.GOAT_SEARCH, SearchEngine.fromId("ddg"))
    }

    @Test
    fun `search bar display never exposes Goat Search link`() {
        val searchTab = BrowserTab(url = "https://goat-search-engine.liilsev.workers.dev/search?q=liquid+glass")
        assertTrue(searchTab.isGoatSearchUrl)
        assertEquals("liquid glass", searchTab.searchQueryFromUrl)
        assertEquals("liquid glass", searchTab.displayAddress)
        assertEquals("", searchTab.displayHost)

        val bareSearchTab = BrowserTab(url = "https://goat-search-engine.liilsev.workers.dev/search")
        assertTrue(bareSearchTab.isGoatSearchUrl)
        assertEquals("", bareSearchTab.displayAddress)
        assertEquals("", bareSearchTab.displayHost)

        val normalTab = BrowserTab(url = "https://www.mozilla.org/en-US/")
        assertFalse(normalTab.isGoatSearchUrl)
        assertEquals("mozilla.org", normalTab.displayAddress)
    }

    @Test
    fun `page media scanner extracts html tags og meta and escaped json streams`() {
        val html = """
            <html>
            <head>
              <title>Demo Clip</title>
              <meta property="og:video" content="https://cdn.example.com/social/preview.mp4" />
            </head>
            <body>
              <video poster="/img/thumb.jpg">
                <source src="/media/movie.webm" type="video/webm" />
                <track src="/subs/en.vtt" srclang="en" label="English" />
              </video>
              <audio src="https://audio.example.com/song.mp3"></audio>
              <script>
                window.__DATA__ = {"hlsUrl": "https:\/\/stream.example.com\/live\/index.m3u8?token=abc"};
              </script>
            </body>
            </html>
        """.trimIndent()
        val items = PageMediaScanner.extractFromHtml(html, "https://watch.example.com/video/1")
        val urls = items.map { it.url }.toSet()
        assertTrue(urls.contains("https://cdn.example.com/social/preview.mp4"))
        assertTrue(urls.contains("https://watch.example.com/media/movie.webm"))
        assertTrue(urls.contains("https://watch.example.com/subs/en.vtt"))
        assertTrue(urls.contains("https://audio.example.com/song.mp3"))
        assertTrue(urls.contains("https://stream.example.com/live/index.m3u8?token=abc"))
        assertTrue(items.any { it.category == MediaCategory.SUBTITLE && it.language == "en" })
        assertTrue(items.any { it.category == MediaCategory.STREAM && it.isTemporaryUrl })
    }

    @Test
    fun `hls parser extracts master variants and subtitle tracks`() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",LANGUAGE="en",URI="subs/en.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720,CODECS="avc1.64001f"
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080,CODECS="avc1.640028"
            1080p/index.m3u8
        """.trimIndent()
        val info = HlsParser.parse(m3u8, "https://cdn.example.com/video/master.m3u8")
        assertTrue(info.isMaster)
        assertFalse(info.isEncrypted)
        assertEquals(2, info.variants.size)
        assertEquals("1920x1080", info.variants.first().resolution)
        assertEquals("https://cdn.example.com/video/1080p/index.m3u8", info.variants.first().url)
        assertEquals(1, info.mediaTracks.size)
        assertTrue(info.mediaTracks.first().isSubtitle)
    }

    @Test
    fun `hls parser detects encrypted playlist`() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://cdn.example.com/key"
            #EXTINF:6.0,
            seg1.ts
        """.trimIndent()
        val info = HlsParser.parse(m3u8, "https://cdn.example.com/index.m3u8")
        assertTrue(info.isEncrypted)
        assertEquals(1, info.segmentUrls.size)
    }

    @Test
    fun `subtitle converter performs real vtt to srt and srt to vtt`() {
        val vtt = """
            WEBVTT

            00:01.500 --> 00:04.200 align:start
            Hello <b>world</b>
        """.trimIndent()
        val srt = SubtitleConverter.vttToSrt(vtt)
        assertTrue(srt.contains("00:00:01,500 --> 00:00:04,200"))
        assertTrue(srt.startsWith("1\n"))

        val backToVtt = SubtitleConverter.srtToVtt(srt)
        assertTrue(backToVtt.startsWith("WEBVTT"))
        assertTrue(backToVtt.contains("00:00:01.500 --> 00:00:04.200"))
    }

    @Test
    fun `media format helper classifies categories accurately`() {
        assertEquals(MediaCategory.VIDEO, MediaFormatHelper.inferCategory("https://site.com/a.mp4?t=1"))
        assertEquals(MediaCategory.AUDIO, MediaFormatHelper.inferCategory("https://site.com/track.mp3"))
        assertEquals(MediaCategory.STREAM, MediaFormatHelper.inferCategory("https://site.com/live.m3u8"))
        assertEquals(MediaCategory.SUBTITLE, MediaFormatHelper.inferCategory("https://site.com/en.vtt"))
    }

    @Test
    fun `activePageMedia matches mobile and cdn subdomains`() {
        val tab = BrowserTab(id = "t1", url = "https://m.example.com/watch/123")
        val item = DetectedMediaItem(
            url = "https://cdn.example.com/video.mp4",
            title = "Sample",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://www.example.com/watch/123",
            sourceHost = "cdn.example.com"
        )
        val uiState = BrowserUiState(
            tabs = listOf(tab),
            activeTabId = "t1",
            detectedMedia = listOf(item)
        )
        assertEquals(1, uiState.activePageMedia.size)
    }

    @Test
    fun `browser permissions include camera microphone and location`() {
        val perms = com.example.browser.BrowserPermissions.allRuntimePermissions().toSet()
        assertTrue(perms.contains(android.Manifest.permission.CAMERA))
        assertTrue(perms.contains(android.Manifest.permission.RECORD_AUDIO))
        assertTrue(perms.contains(android.Manifest.permission.ACCESS_FINE_LOCATION))
        assertTrue(perms.contains(android.Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    @Test
    fun `format helper handles extensionless urls and sanitizes extensions`() {
        assertEquals("FILE", MediaFormatHelper.inferFormat("https://cdn.example.com/watch?id=123"))
        assertEquals("MP4", MediaFormatHelper.inferFormat("https://cdn.example.com/watch?id=123", "video/mp4; codecs=avc1"))
        assertEquals(MediaCategory.VIDEO, MediaFormatHelper.inferCategory("https://cdn.example.com/stream", "video/webm"))
        assertEquals("my_video.mp4", MediaFormatHelper.sanitizeFileName("my/video?test=1", "mp4"))
        assertEquals("clip.bin", MediaFormatHelper.sanitizeFileName("clip", "COM/ST"))
        assertEquals("video/mp4", MediaFormatHelper.mimeTypeForFormat("MP4"))
        assertEquals("video/mp2t", MediaFormatHelper.mimeTypeForFormat("TS"))
    }

    @Test
    fun `hls parser extracts fmp4 init segment from EXT-X-MAP`() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            seg_1.m4s
            #EXTINF:4.0,
            seg_2.m4s
        """.trimIndent()
        val info = HlsParser.parse(m3u8, "https://cdn.example.com/hls/playlist.m3u8")
        assertEquals("https://cdn.example.com/hls/init.mp4", info.initSegmentUrl)
        assertEquals(2, info.segmentUrls.size)
        assertFalse(info.isEncrypted)
    }

    @Test
    fun `media junk filter blocks ads trackers and tiny videos without false positives`() {
        val junkFilter = com.example.media.MediaJunkFilter
        val adNetwork = DetectedMediaItem(
            url = "https://pubads.g.doubleclick.net/video/promo.mp4",
            title = "Promo",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val preroll = DetectedMediaItem(
            url = "https://cdn.example.com/preroll/spot_15s.mp4",
            title = "Clip",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val tinyTracker = DetectedMediaItem(
            url = "https://cdn.example.com/media/clip.mp4",
            title = "Clip",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            resolution = "1x1",
            sizeBytes = 12_000L
        )
        val shortLoop = DetectedMediaItem(
            url = "https://cdn.example.com/media/banner.mp4",
            title = "Banner",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            durationSec = 2
        )
        val tinySfx = DetectedMediaItem(
            url = "https://cdn.example.com/sfx/click.mp3",
            title = "Click",
            category = MediaCategory.AUDIO,
            formatLabel = "MP3",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            sizeBytes = 4_000L
        )
        val adLabeled = DetectedMediaItem(
            url = "https://cdn.example.com/video/12345.mp4",
            title = "Advertisement",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )

        val realVideo = DetectedMediaItem(
            url = "https://cdn.example.com/downloads/shadow_adventure_episode.mp4",
            title = "Shadow Adventure",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            resolution = "1920x1080",
            durationSec = 240,
            sizeBytes = 18_000_000L
        )
        val realHls = DetectedMediaItem(
            url = "https://cdn.example.com/stream/master.m3u8",
            title = "Episode 1",
            category = MediaCategory.STREAM,
            formatLabel = "M3U8",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            sizeBytes = 1_200L
        )
        val realSubtitle = DetectedMediaItem(
            url = "https://cdn.example.com/subs/en.vtt",
            title = "English",
            category = MediaCategory.SUBTITLE,
            formatLabel = "VTT",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            sizeBytes = 2_400L
        )

        assertTrue(junkFilter.isJunkMedia(adNetwork))
        assertTrue(junkFilter.isJunkMedia(preroll))
        assertTrue(junkFilter.isJunkMedia(tinyTracker))
        assertTrue(junkFilter.isJunkMedia(shortLoop))
        assertTrue(junkFilter.isJunkMedia(tinySfx))
        assertTrue(junkFilter.isJunkMedia(adLabeled))

        assertFalse(junkFilter.isJunkMedia(realVideo))
        assertFalse(junkFilter.isJunkMedia(realHls))
        assertFalse(junkFilter.isJunkMedia(realSubtitle))
    }

    @Test
    fun `media junk filter blocks stream segments hover previews and blob urls`() {
        val junkFilter = com.example.media.MediaJunkFilter
        val tsSegment = DetectedMediaItem(
            url = "https://cdn.example.com/hls/seg_001.ts",
            title = "seg_001.ts",
            category = MediaCategory.STREAM,
            formatLabel = "TS",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val m4sChunk = DetectedMediaItem(
            url = "https://cdn.example.com/dash/chunk-04.m4s",
            title = "chunk-04.m4s",
            category = MediaCategory.STREAM,
            formatLabel = "M4S",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val fmp4Init = DetectedMediaItem(
            url = "https://cdn.example.com/dash/init.mp4",
            title = "init.mp4",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val byteRangeChunk = DetectedMediaItem(
            url = "https://cdn.example.com/video/playback?bytestart=0&byteend=65535",
            title = "playback",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val hoverPreview = DetectedMediaItem(
            url = "https://cdn.example.com/previews/12345_thumb.mp4",
            title = "Preview",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )
        val blobUrl = DetectedMediaItem(
            url = "blob:https://watch.example.com/abcd-1234",
            title = "Video",
            category = MediaCategory.VIDEO,
            formatLabel = "BLOB/DRM",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            isDrmOrEncrypted = true
        )
        val verticalRealVideo = DetectedMediaItem(
            url = "https://cdn.example.com/videos/travel_reel.mp4",
            title = "Travel Reel",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com",
            resolution = "360x640",
            durationSec = 45,
            sizeBytes = 4_200_000L
        )
        val realDash = DetectedMediaItem(
            url = "https://cdn.example.com/dash/manifest.mpd",
            title = "Full Episode",
            category = MediaCategory.STREAM,
            formatLabel = "DASH",
            pageUrl = "https://watch.example.com",
            sourceHost = "watch.example.com"
        )

        assertTrue(junkFilter.isJunkMedia(tsSegment))
        assertTrue(junkFilter.isJunkMedia(m4sChunk))
        assertTrue(junkFilter.isJunkMedia(fmp4Init))
        assertTrue(junkFilter.isJunkMedia(byteRangeChunk))
        assertTrue(junkFilter.isJunkMedia(hoverPreview))
        assertTrue(junkFilter.isJunkMedia(blobUrl))

        assertFalse(junkFilter.isJunkMedia(verticalRealVideo))
        assertFalse(junkFilter.isJunkMedia(realDash))
    }

    @Test
    fun `stream preview helper detects mime types headers and errors accurately`() {
        val helper = com.example.media.StreamPreviewHelper
        assertEquals(helper.MIME_HLS, helper.detectMimeType("https://cdn.example.com/live/master.m3u8?token=1"))
        assertEquals(helper.MIME_HLS, helper.detectMimeType("https://cdn.example.com/stream", "M3U8"))
        assertEquals(helper.MIME_DASH, helper.detectMimeType("https://cdn.example.com/manifest.mpd"))
        assertNull(helper.detectMimeType("https://cdn.example.com/video.mp4"))

        assertTrue(helper.isStreamable(MediaCategory.VIDEO, "MP4", "https://cdn.example.com/video.mp4"))
        assertTrue(helper.isStreamable(MediaCategory.STREAM, "M3U8", "https://cdn.example.com/live.m3u8"))
        assertFalse(helper.isStreamable(MediaCategory.VIDEO, "MP4", "blob:https://example.com/123"))
        assertFalse(helper.isStreamable(MediaCategory.SUBTITLE, "VTT", "https://cdn.example.com/en.vtt"))

        val fullHeaders = helper.buildRequestHeaders(
            url = "https://cdn.example.com/video.mp4",
            pageUrl = "https://watch.example.com/clip/1",
            mode = com.example.media.StreamHeaderMode.FULL_BROWSER,
            cookieHeader = "sid=abc"
        )
        assertEquals("https://watch.example.com/clip/1", fullHeaders["Referer"])
        assertEquals("https://watch.example.com", fullHeaders["Origin"])
        assertEquals("sid=abc", fullHeaders["Cookie"])

        val directHeaders = helper.buildRequestHeaders(
            url = "https://cdn.example.com/video.mp4",
            pageUrl = "https://watch.example.com/clip/1",
            mode = com.example.media.StreamHeaderMode.DIRECT,
            cookieHeader = null
        )
        assertNull(directHeaders["Referer"])
        assertNull(directHeaders["Origin"])

        assertTrue(helper.classifyPlaybackError(httpStatusCode = 403).contains("403"))
        assertTrue(helper.classifyPlaybackError(httpStatusCode = 404).contains("404"))
        assertTrue(helper.classifyPlaybackError(url = "blob:https://example.com/x").contains("Blob"))
        assertTrue(
            helper.classifyPlaybackError(errorCodeName = "ERROR_CODE_DECODER_INIT_FAILED")
                .contains("SW Decoder")
        )
        assertTrue(
            helper.shouldFallbackToSoftwareDecoder(
                errorCodeName = "ERROR_CODE_DECODER_INIT_FAILED",
                rawMessage = "Decoder init failed: c2.goldfish.h264.decoder"
            )
        )
        assertTrue(
            helper.shouldFallbackToSoftwareDecoder(
                errorCodeName = null,
                rawMessage = "Decoder init failed: c2.goldfish.h264.decoder, [427, 240]"
            )
        )
        assertTrue(
            helper.shouldFallbackToSoftwareDecoder(
                errorCodeName = "ERROR_CODE_DECODING_FAILED",
                rawMessage = null
            )
        )
        assertFalse(
            helper.shouldFallbackToSoftwareDecoder(
                errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
                rawMessage = "HTTP 404 Not Found"
            )
        )
        assertEquals("1:05", helper.formatDurationMs(65_000L))
        assertEquals("1:01:02", helper.formatDurationMs(3_662_000L))
    }

    @Test
    fun `media junk filter enforces strict 1 mb minimum for video files`() {
        val junkFilter = com.example.media.MediaJunkFilter
        assertEquals(1024L * 1024L, junkFilter.MIN_VIDEO_BYTES)

        val smallVideo = DetectedMediaItem(
            url = "https://cdn.example.com/videos/clip_500kb.mp4",
            title = "Small Clip",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com/clip",
            sourceHost = "cdn.example.com",
            sizeBytes = 512L * 1024L
        )
        val validVideo = DetectedMediaItem(
            url = "https://cdn.example.com/videos/clip_2mb.mp4",
            title = "Full Clip",
            category = MediaCategory.VIDEO,
            formatLabel = "MP4",
            pageUrl = "https://watch.example.com/clip",
            sourceHost = "cdn.example.com",
            sizeBytes = 2L * 1024L * 1024L
        )
        assertTrue(junkFilter.isJunkMedia(smallVideo))
        assertFalse(junkFilter.isJunkMedia(validVideo))
    }

    @Test
    fun `reel relay parser generates pairing codes and deep links`() {
        val parser = com.example.telegram.ReelRelayParser
        val code = parser.generatePairingCode()
        assertTrue(code.startsWith("GOAT-"))
        assertEquals(11, code.length)
        assertEquals(
            "https://t.me/ReelRelay_yt_bot?start=GOAT-ABC234",
            parser.buildPairingDeepLink(" GOAT-ABC234! ")
        )
        assertEquals(parser.BOT_DEEP_LINK, parser.buildPairingDeepLink("   "))
    }

    @Test
    fun `reel relay parser validates tokens urls and admin id allowlists`() {
        val parser = com.example.telegram.ReelRelayParser
        assertFalse(parser.isValidToken(""))
        assertFalse(parser.isValidToken("YOUR_BOT_TOKEN:PLACEHOLDER_VALUE"))
        assertFalse(parser.isValidToken("123456:short"))
        assertTrue(parser.isValidToken("123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"))

        assertTrue(parser.isValidHttpUrl("https://cdn.example.com/video.mp4"))
        assertTrue(parser.isValidHttpUrl("http://example.com/stream.m3u8"))
        assertFalse(parser.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(parser.isValidHttpUrl("blob:https://example.com/123"))

        assertEquals(
            setOf(1001L, 2002L, 3003L),
            parser.parseAdminIds("1001, 2002; invalid -5\n3003 1001")
        )
        assertTrue(parser.parseAdminIds("   ").isEmpty())
        assertTrue(parser.parseAdminIds("YOUR_TELEGRAM_ADMIN_IDS").isEmpty())

        assertFalse(parser.isConfiguredAdminChatId(""))
        assertFalse(parser.isConfiguredAdminChatId("YOUR_TELEGRAM_ADMIN_CHAT_ID"))
        assertTrue(parser.isConfiguredAdminChatId("-1001234567890"))
        assertTrue(parser.isConfiguredAdminChatId("@my_admin_group"))
    }

    @Test
    fun `reel relay parser formats download message cleanly`() {
        val parser = com.example.telegram.ReelRelayParser
        val full = parser.formatDownloadMessage(
            url = "https://cdn.example.com/video.mp4",
            title = "My Demo Clip",
            formatLabel = "mp4",
            pageUrl = "https://watch.example.com/post/42"
        )
        assertTrue(full.contains("My Demo Clip [MP4]"))
        assertTrue(full.contains("https://cdn.example.com/video.mp4"))
        assertTrue(full.contains("Source: https://watch.example.com/post/42"))

        val minimal = parser.formatDownloadMessage(
            url = "https://cdn.example.com/clip.mp4",
            title = "",
            formatLabel = "FILE",
            pageUrl = "https://cdn.example.com/clip.mp4"
        )
        assertEquals("https://cdn.example.com/clip.mp4", minimal)
    }

    @Test
    fun `reel relay parser redacts bot tokens and maps friendly errors`() {
        val parser = com.example.telegram.ReelRelayParser
        val sampleToken = "987654321:AAExampleTokenValueXYZ12345"
        val raw = "Failed calling https://api.telegram.org/bot$sampleToken/sendMessage"
        val sanitized = parser.sanitizeErrorMessage(raw, sampleToken)
        assertFalse(sanitized.contains(sampleToken))
        assertTrue(sanitized.contains("[REDACTED]"))

        val regexRedacted = parser.sanitizeErrorMessage(
            "Timeout on https://api.telegram.org/bot111222333:AAOtherSecret_99/getMe",
            ""
        )
        assertFalse(regexRedacted.contains("AAOtherSecret_99"))
        assertTrue(regexRedacted.contains("bot[REDACTED]"))

        assertTrue(parser.friendlySendError(401, "Unauthorized").contains("TELEGRAM_BOT_TOKEN"))
        assertTrue(parser.friendlySendError(400, "Bad Request: chat not found").contains("Start"))
        assertTrue(parser.friendlySendError(403, "Forbidden: bot was blocked by the user").contains("blocked"))
        assertTrue(parser.friendlySendError(429, "Too Many Requests").contains("rate limit"))
    }

    @Test
    fun `youtube parser normalizes videoplayback urls infers format and filters ads`() {
        val yt = com.example.media.YouTubeMediaParser
        assertTrue(yt.isYouTubeUrl("https://m.youtube.com/watch?v=abc123"))
        assertTrue(yt.isYouTubeUrl("https://youtu.be/abc123"))
        assertFalse(yt.isYouTubeUrl("https://example.com/youtube"))

        val chunkedUrl =
            "https://rr1---sn-a5mlrn7z.googlevideo.com/videoplayback?expire=1900000000&itag=18&mime=video%2Fmp4&clen=14234567&range=0-65535&rn=2&rbuf=0&sig=abc"
        assertTrue(yt.isVideoPlaybackUrl(chunkedUrl))
        assertEquals(14234567L, yt.extractContentLength(chunkedUrl))
        assertEquals("video/mp4", yt.extractMimeFromUrl(chunkedUrl))
        assertEquals("360p MP4", yt.describeVideoPlaybackFormat(chunkedUrl))

        val normalized = yt.normalizeVideoPlaybackUrl(chunkedUrl)
        assertFalse(normalized.contains("range="))
        assertFalse(normalized.contains("&rn="))
        assertFalse(normalized.contains("rbuf="))
        assertTrue(normalized.contains("sig=abc"))
        assertTrue(normalized.contains("clen=14234567"))

        assertEquals("MP4", MediaFormatHelper.inferFormat(normalized))
        assertEquals(MediaCategory.VIDEO, MediaFormatHelper.inferCategory(normalized))

        val adPlayback =
            "https://rr1---sn-a5mlrn7z.googlevideo.com/videoplayback?source=yt_ad&mime=video%2Fmp4&clen=2500000"
        assertTrue(yt.isYouTubeAdPlaybackUrl(adPlayback))
        assertTrue(com.example.media.MediaJunkFilter.isAdUrl(adPlayback))
        assertFalse(com.example.media.MediaJunkFilter.isAdUrl(normalized))
    }
}

