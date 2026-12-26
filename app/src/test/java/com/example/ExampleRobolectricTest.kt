package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Goat Browser`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Goat Browser", appName)
    }

    @Test
    fun `admob ids match configured strings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ca-app-pub-3940256099942544~3347511713", context.getString(R.string.admob_app_id))
        assertEquals("ca-app-pub-3940256099942544/2247696110", context.getString(R.string.admob_home_ad_unit_id))
    }

    @Test
    fun `reel relay parser parses bot info pairing updates and admin roles`() {
        val parser = com.example.telegram.ReelRelayParser
        val botJson = """
            {"ok":true,"result":{"id":999001,"username":"ReelRelay_yt_bot","first_name":"ReelRelay"}}
        """.trimIndent()
        val botInfo = parser.parseBotInfo(botJson)
        assertEquals(999001L, botInfo?.id)
        assertEquals("ReelRelay_yt_bot", botInfo?.username)
        org.junit.Assert.assertNull(parser.parseBotInfo("""{"ok":false,"description":"Unauthorized"}"""))

        val updatesJson = """
            {
              "ok": true,
              "result": [
                {
                  "update_id": 1,
                  "message": {
                    "text": "/start GOAT-OLD111",
                    "from": {"id": 11, "username": "old_user", "first_name": "Old"}
                  }
                },
                {
                  "update_id": 2,
                  "message": {
                    "text": "/start GOAT-NEW222",
                    "from": {"id": 42, "username": "alex", "first_name": "Alex", "last_name": "Kim"}
                  }
                }
              ]
            }
        """.trimIndent()
        val paired = parser.findUserByPairingCode(updatesJson, "goat-new222")
        assertEquals(42L, paired?.id)
        assertEquals("alex", paired?.username)
        assertEquals("Alex Kim", paired?.displayName)
        org.junit.Assert.assertNull(parser.findUserByPairingCode(updatesJson, "GOAT-MISSING"))

        assertEquals(
            com.example.telegram.TelegramAdminStatus.ADMIN,
            parser.parseChatMemberAdmin("""{"ok":true,"result":{"status":"creator"}}""").status
        )
        assertEquals(
            com.example.telegram.TelegramAdminStatus.ADMIN,
            parser.parseChatMemberAdmin("""{"ok":true,"result":{"status":"administrator"}}""").status
        )
        assertEquals(
            com.example.telegram.TelegramAdminStatus.USER,
            parser.parseChatMemberAdmin("""{"ok":true,"result":{"status":"member"}}""").status
        )
        assertEquals(
            com.example.telegram.TelegramAdminStatus.ERROR,
            parser.parseChatMemberAdmin("""{"ok":false,"description":"chat not found"}""").status
        )
    }

    @Test
    fun `youtube parser extracts direct formats hls manifest and captions from player response`() {
        val sampleHtml = """
            <html>
            <head><title>Sample Video - YouTube</title></head>
            <body>
            <script>
              var ytInitialPlayerResponse = {
                "videoDetails": {
                  "videoId": "dQw4w9WgXcQ",
                  "title": "Sample Demo Video",
                  "lengthSeconds": "120",
                  "thumbnail": {
                    "thumbnails": [
                      {"url": "https://i.ytimg.com/vi/abc/hq.jpg", "width": 480}
                    ]
                  }
                },
                "streamingData": {
                  "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/index.m3u8",
                  "formats": [
                    {
                      "itag": 18,
                      "url": "https://rr2---sn.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4&clen=5242880&range=0-1000",
                      "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                      "qualityLabel": "360p",
                      "width": 640,
                      "height": 360,
                      "contentLength": "5242880",
                      "approxDurationMs": "120000"
                    }
                  ],
                  "adaptiveFormats": [
                    {
                      "itag": 134,
                      "url": "https://rr2---sn.googlevideo.com/videoplayback?itag=134&mime=video%2Fmp4&clen=400000",
                      "mimeType": "video/mp4",
                      "qualityLabel": "360p",
                      "contentLength": "400000"
                    },
                    {
                      "itag": 140,
                      "url": "https://rr2---sn.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4&clen=1950000",
                      "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                      "contentLength": "1950000"
                    },
                    {
                      "itag": 137,
                      "signatureCipher": "s=abc&url=https%3A%2F%2Fexample.com"
                    }
                  ]
                },
                "captions": {
                  "playerCaptionsTracklistRenderer": {
                    "captionTracks": [
                      {
                        "baseUrl": "https://www.youtube.com/api/timedtext?v=dQw4w9WgXcQ&lang=en",
                        "languageCode": "en",
                        "name": {"simpleText": "English"}
                      }
                    ]
                  }
                }
              };
            </script>
            </body>
            </html>
        """.trimIndent()

        val items = com.example.media.YouTubeMediaParser.extractFromHtml(
            sampleHtml,
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        // Expected: progressive 360p MP4 (5MB), HLS manifest, adaptive M4A audio (1.95MB), English VTT caption
        // Excluded: 400KB video (< 1MB) and ciphered entry without direct url
        assertEquals(4, items.size)
        assertEquals(com.example.media.MediaCategory.VIDEO, items[0].category)
        assertEquals(5242880L, items[0].sizeBytes)
        org.junit.Assert.assertFalse(items[0].url.contains("range="))
        org.junit.Assert.assertTrue(items.any { it.category == com.example.media.MediaCategory.STREAM && it.formatLabel == "M3U8" })
        org.junit.Assert.assertTrue(items.any { it.category == com.example.media.MediaCategory.AUDIO && it.formatLabel == "M4A" })
        org.junit.Assert.assertTrue(items.any { it.category == com.example.media.MediaCategory.SUBTITLE && it.url.contains("fmt=vtt") })
    }
}
