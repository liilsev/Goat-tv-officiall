package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import androidx.core.content.FileProvider
import com.example.data.BrowserRepository
import com.example.data.DownloadEntity
import com.yausername.youtubedl_android.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    ACTIVE("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

/**
 * Persistent background downloader powered by OkHttp with:
 * - Browser-compatible headers (User-Agent, Referer, Origin, Cookies) & smart 403/416 retries
 * - Real byte-range pause/resume for direct HTTP/HTTPS downloads
 * - Real HLS (.m3u8) detection (URL + Content-Type), playlist parsing, #EXT-X-MAP fMP4 init
 *   segments, and sequential segment downloading (never fakes MP4 for MPEG-TS!)
 * - Real subtitle download + optional VTT <-> SRT conversion
 * - Compliant Android MediaStore export (with MIME_TYPE + Downloads fallback) & FileProvider sharing
 */
class DownloadManagerEngine(
    private val context: Context,
    private val repository: BrowserRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private val youtubeProcessIds = ConcurrentHashMap<Long, String>()
    @Volatile private var youtubeInitialized = false

    private val sessionCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isNotEmpty()) {
                val merged = (cookieStore[url.host].orEmpty() + cookies).associateBy { it.name }.values.toList()
                cookieStore[url.host] = merged
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            return cookieStore[url.host].orEmpty().filter { it.expiresAt >= now }
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .cookieJar(sessionCookieJar)
        .build()

    val downloadsDir: File by lazy {
        val ext = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val base = if (ext != null && (ext.exists() || ext.mkdirs())) ext else context.filesDir
        File(base, "GoatBrowser").apply { mkdirs() }
    }

    init {
        BrowserNotifications.ensureChannels(context)
    }

    private fun buildRequest(
        url: String,
        pageUrl: String = "",
        rangeStart: Long = 0L,
        includeOrigin: Boolean = true,
        includeReferer: Boolean = true,
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")

        val validPageUrl = pageUrl.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        val refUrl = validPageUrl ?: url
        if (includeReferer) {
            builder.header("Referer", refUrl)
        }
        if (includeOrigin && validPageUrl != null) {
            extractOrigin(validPageUrl)?.let { builder.header("Origin", it) }
        }

        // Attach any cookies available via Android CookieManager for this URL
        val cookieHeader = runCatching { CookieManager.getInstance()?.getCookie(url) }.getOrNull()
        if (!cookieHeader.isNullOrBlank()) {
            builder.header("Cookie", cookieHeader)
        }

        if (rangeStart > 0L) {
            builder.header("Range", "bytes=$rangeStart-")
        }
        return builder.build()
    }

    /**
     * Executes a request with automatic CDN-compatibility fallbacks if the server rejects
     * Origin/Referer headers (common HTTP 403 hotlink rules) or an invalid byte range (HTTP 416).
     */
    private fun executeWithFallback(
        url: String,
        pageUrl: String,
        rangeStart: Long = 0L,
    ): Response {
        var response = client.newCall(buildRequest(url, pageUrl, rangeStart, includeOrigin = true, includeReferer = true)).execute()

        if (response.code == 416 && rangeStart > 0L) {
            response.close()
            response = client.newCall(buildRequest(url, pageUrl, rangeStart = 0L, includeOrigin = true, includeReferer = true)).execute()
        }

        if (response.code == 403 || response.code == 401) {
            response.close()
            response = client.newCall(buildRequest(url, pageUrl, rangeStart = 0L, includeOrigin = false, includeReferer = true)).execute()
        }

        if (response.code == 403 || response.code == 401) {
            response.close()
            response = client.newCall(buildRequest(url, pageUrl, rangeStart = 0L, includeOrigin = false, includeReferer = false)).execute()
        }

        return response
    }

    private fun extractOrigin(rawUrl: String): String? {
        return try {
            val uri = URI(rawUrl)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            null
        }
    }

    suspend fun probeHlsPlaylist(url: String, pageUrl: String = ""): HlsPlaylistInfo? = withContext(Dispatchers.IO) {
        try {
            executeWithFallback(url, pageUrl).use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val finalUrl = resp.request.url.toString()
                HlsParser.parse(body, finalUrl)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun enqueueDownload(
        url: String,
        title: String,
        category: MediaCategory,
        formatLabel: String,
        pageUrl: String = "",
        convertSubtitleTo: String? = null,
    ) {
        scope.launch {
            val cleanUrl = url.trim()
            val inferredFmt = MediaFormatHelper.inferFormat(cleanUrl)
            val finalExt = when {
                !convertSubtitleTo.isNullOrBlank() -> convertSubtitleTo.uppercase()
                formatLabel.equals("M3U8", true) -> "TS"
                formatLabel.equals("FILE", true) && inferredFmt != "FILE" -> inferredFmt
                formatLabel.isBlank() || formatLabel.contains("/") -> inferredFmt.ifBlank { "BIN" }
                else -> formatLabel.uppercase()
            }
            val fileName = MediaFormatHelper.sanitizeFileName(title, finalExt)
            val entity = DownloadEntity(
                fileName = fileName,
                url = cleanUrl,
                pageUrl = pageUrl,
                category = category.name,
                format = finalExt,
                status = DownloadStatus.QUEUED.name,
                localPath = File(downloadsDir, fileName).absolutePath
            )
            val id = repository.insertDownload(entity)
            startDownloadJob(entity.copy(id = id), convertSubtitleTo)
        }
    }

    /**
     * Queue a YouTube page through yt-dlp, then register the finished file in the normal
     * Goat Browser download history and MediaStore export flow.
     */
    fun enqueueYouTubeDownload(url: String, pageUrl: String = url) {
        if (!YouTubeMediaParser.isYouTubeUrl(url)) return
        scope.launch {
            val cleanUrl = url.trim()
            val entity = DownloadEntity(
                fileName = "YouTube video.mp4",
                url = cleanUrl,
                pageUrl = pageUrl,
                category = MediaCategory.VIDEO.name,
                format = "MP4",
                status = DownloadStatus.QUEUED.name,
                localPath = ""
            )
            val id = repository.insertDownload(entity)
            startYouTubeDownload(entity.copy(id = id))
        }
    }

    private fun ensureYouTubeEngineReady() {
        if (youtubeInitialized) return
        synchronized(this) {
            if (youtubeInitialized) return
            YoutubeDL.getInstance().init(context)
            FFmpeg.getInstance().init(context)
            youtubeInitialized = true
        }
    }

    private fun youtubeTempDir(id: Long) = File(downloadsDir, ".youtube_$id")

    private fun startYouTubeDownload(item: DownloadEntity) {
        activeJobs[item.id]?.cancel()
        val processId = "goat-youtube-${item.id}"
        val job = scope.launch {
            try {
                ensureYouTubeEngineReady()
                val tempDir = youtubeTempDir(item.id).apply { mkdirs() }
                repository.updateDownload(
                    item.copy(
                        status = DownloadStatus.ACTIVE.name,
                        localPath = tempDir.absolutePath,
                        errorMessage = ""
                    )
                )
                BrowserNotifications.notifyDownloadStarted(context, item.id, item.fileName, "YouTube")

                val request = YoutubeDLRequest(item.url).apply {
                    addOption("--no-playlist")
                    addOption("--no-mtime")
                    addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                    addOption("--merge-output-format", "mp4")
                    addOption("-o", File(tempDir, "%(title).160B [%(id)s].%(ext)s").absolutePath)
                }
                youtubeProcessIds[item.id] = processId
                YoutubeDL.getInstance().execute(request, processId) { _, _, _ -> Unit }

                val downloaded = tempDir.listFiles()
                    ?.filter { file ->
                        file.isFile && file.length() > 0L &&
                            MediaFormatHelper.inferCategory(file.name) in setOf(MediaCategory.VIDEO, MediaCategory.AUDIO)
                    }
                    ?.maxByOrNull { it.lastModified() }
                    ?: throw IllegalStateException("yt-dlp finished but no video or audio file was produced")

                val format = MediaFormatHelper.inferFormat(downloaded.name).ifBlank { "MP4" }
                val category = MediaFormatHelper.inferCategory(downloaded.name).let {
                    if (it == MediaCategory.OTHER) MediaCategory.VIDEO else it
                }
                val baseName = downloaded.name.substringBeforeLast('.', downloaded.name)
                var destination = File(downloadsDir, MediaFormatHelper.sanitizeFileName(baseName, format))
                if (destination.exists()) {
                    destination = File(downloadsDir, MediaFormatHelper.sanitizeFileName("${baseName}_${item.id}", format))
                }
                if (!downloaded.renameTo(destination)) {
                    downloaded.inputStream().use { input ->
                        FileOutputStream(destination).use { output -> input.copyTo(output) }
                    }
                    downloaded.delete()
                }

                val completed = item.copy(
                    fileName = destination.name,
                    category = category.name,
                    format = format,
                    status = DownloadStatus.COMPLETED.name,
                    downloadedBytes = destination.length(),
                    totalBytes = destination.length(),
                    supportsResume = false,
                    localPath = destination.absolutePath,
                    errorMessage = ""
                )
                repository.updateDownload(completed)
                exportToMediaStore(destination, category, format)
                BrowserNotifications.notifyDownloadCompleted(context, item.id, destination.name, destination.length())
                tempDir.deleteRecursively()
            } catch (_: CancellationException) {
                // Pause/cancel is handled by the existing download controls.
            } catch (t: Throwable) {
                val latest = repository.getDownloadById(item.id) ?: item
                if (latest.status != DownloadStatus.PAUSED.name && latest.status != DownloadStatus.CANCELLED.name) {
                    val reason = t.message?.takeIf { it.isNotBlank() } ?: "YouTube download failed — tap Retry"
                    repository.updateDownload(latest.copy(status = DownloadStatus.FAILED.name, errorMessage = reason))
                    BrowserNotifications.notifyDownloadFailed(context, item.id, latest.fileName, reason)
                }
            } finally {
                youtubeProcessIds.remove(item.id)
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
    }

    fun pauseDownload(id: Long) {
        youtubeProcessIds[id]?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val item = repository.getDownloadById(id)
            repository.updateDownloadStatus(id, DownloadStatus.PAUSED.name)
            if (item != null) {
                BrowserNotifications.notifyDownloadPaused(context, id, item.fileName)
            }
        }
    }

    fun cancelDownload(id: Long) {
        youtubeProcessIds[id]?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val item = repository.getDownloadById(id)
            if (item != null && item.localPath.isNotBlank()) {
                runCatching { File(item.localPath).delete() }
            }
            repository.updateDownloadStatus(id, DownloadStatus.CANCELLED.name)
            youtubeTempDir(id).deleteRecursively()
            BrowserNotifications.cancelDownloadNotifications(context, id)
        }
    }

    fun resumeOrRetry(id: Long) {
        scope.launch {
            val item = repository.getDownloadById(id) ?: return@launch
            if (YouTubeMediaParser.isYouTubeUrl(item.url)) startYouTubeDownload(item)
            else startDownloadJob(item, convertSubtitleTo = null)
        }
    }

    fun deleteDownload(item: DownloadEntity) {
        youtubeProcessIds[item.id]?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        activeJobs.remove(item.id)?.cancel()
        scope.launch {
            if (item.localPath.isNotBlank()) {
                runCatching { File(item.localPath).delete() }
            }
            repository.deleteDownload(item.id)
            youtubeTempDir(item.id).deleteRecursively()
            BrowserNotifications.cancelDownloadNotifications(context, item.id)
        }
    }

    fun renameDownload(item: DownloadEntity, newNameRaw: String) {
        scope.launch {
            val safeName = MediaFormatHelper.sanitizeFileName(newNameRaw, item.format)
            val oldFile = File(item.localPath)
            val newFile = File(oldFile.parentFile ?: downloadsDir, safeName)
            val renamedPath = if (oldFile.exists() && oldFile.renameTo(newFile)) {
                newFile.absolutePath
            } else {
                item.localPath
            }
            repository.updateDownload(item.copy(fileName = safeName, localPath = renamedPath))
        }
    }

    fun extractAudioFromDownload(item: DownloadEntity, onResult: (String) -> Unit) {
        scope.launch {
            val input = File(item.localPath)
            val outName = MediaFormatHelper.sanitizeFileName(
                item.fileName.substringBeforeLast('.') + "_audio",
                "m4a"
            )
            val outFile = File(downloadsDir, outName)
            when (val res = MediaConverter.extractAudioToM4a(input, outFile)) {
                is ConversionResult.Success -> {
                    exportToMediaStore(outFile, MediaCategory.AUDIO, "M4A")
                    repository.insertDownload(
                        DownloadEntity(
                            fileName = outFile.name,
                            url = item.url,
                            pageUrl = item.pageUrl,
                            category = MediaCategory.AUDIO.name,
                            format = "M4A",
                            status = DownloadStatus.COMPLETED.name,
                            totalBytes = outFile.length(),
                            downloadedBytes = outFile.length(),
                            localPath = outFile.absolutePath
                        )
                    )
                    BrowserNotifications.notifyConversionComplete(context, "Audio extracted (M4A)", outFile.name)
                    withContext(Dispatchers.Main) { onResult("Extracted M4A audio: ${outFile.name}") }
                }
                is ConversionResult.Failure -> {
                    withContext(Dispatchers.Main) { onResult(res.reason) }
                }
            }
        }
    }

    fun convertSubtitleDownload(item: DownloadEntity, targetFormat: String, onResult: (String) -> Unit) {
        scope.launch {
            val input = File(item.localPath)
            val outName = MediaFormatHelper.sanitizeFileName(
                item.fileName.substringBeforeLast('.'),
                targetFormat
            )
            val outFile = File(downloadsDir, outName)
            when (val res = MediaConverter.convertSubtitleFile(input, outFile, targetFormat)) {
                is ConversionResult.Success -> {
                    exportToMediaStore(outFile, MediaCategory.SUBTITLE, targetFormat)
                    repository.insertDownload(
                        DownloadEntity(
                            fileName = outFile.name,
                            url = item.url,
                            pageUrl = item.pageUrl,
                            category = MediaCategory.SUBTITLE.name,
                            format = targetFormat.uppercase(),
                            status = DownloadStatus.COMPLETED.name,
                            totalBytes = outFile.length(),
                            downloadedBytes = outFile.length(),
                            localPath = outFile.absolutePath
                        )
                    )
                    BrowserNotifications.notifyConversionComplete(context, "Subtitle converted (${targetFormat.uppercase()})", outFile.name)
                    withContext(Dispatchers.Main) { onResult("Converted to ${outFile.name}") }
                }
                is ConversionResult.Failure -> {
                    withContext(Dispatchers.Main) { onResult(res.reason) }
                }
            }
        }
    }

    private fun startDownloadJob(item: DownloadEntity, convertSubtitleTo: String?) {
        activeJobs[item.id]?.cancel()
        val job = scope.launch {
            try {
                if (item.url.startsWith("blob:", ignoreCase = true)) {
                    throw IllegalStateException("Blob URLs cannot be downloaded directly. Look in the Streams tab for the .m3u8 or .mp4 link.")
                }
                if (!item.url.startsWith("http://", ignoreCase = true) && !item.url.startsWith("https://", ignoreCase = true)) {
                    throw IllegalStateException("Unsupported link format. Only http/https downloads are supported.")
                }
                repository.updateDownload(item.copy(status = DownloadStatus.ACTIVE.name, errorMessage = ""))
                BrowserNotifications.notifyDownloadStarted(context, item.id, item.fileName, item.format)

                val lowerUrl = item.url.lowercase()
                val looksLikeHls = lowerUrl.substringBefore("?").endsWith(".m3u8") ||
                    lowerUrl.contains(".m3u8?") ||
                    lowerUrl.contains("format=m3u8") ||
                    item.format.equals("M3U8", true)

                if (looksLikeHls) {
                    downloadHlsStream(item)
                } else {
                    downloadDirectFile(item, convertSubtitleTo)
                }
            } catch (_: CancellationException) {
                // Status already updated to PAUSED or CANCELLED
            } catch (t: Throwable) {
                val reason = friendlyErrorMessage(t)
                repository.updateDownload(
                    item.copy(
                        status = DownloadStatus.FAILED.name,
                        errorMessage = reason
                    )
                )
                BrowserNotifications.notifyDownloadFailed(context, item.id, item.fileName, reason)
            } finally {
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
    }

    private fun friendlyErrorMessage(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("403") -> "Server blocked download (HTTP 403). Link may be expired or session-protected."
            msg.contains("401") -> "Authentication required (HTTP 401). Sign in or copy fresh stream link."
            msg.contains("404") -> "Video link not found (HTTP 404). Reload page and rescan Media Radar."
            msg.isNotBlank() -> msg
            else -> "Download failed — tap Retry"
        }
    }

    private fun extractDispositionFilename(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*=(?:UTF-8''|utf-8'')([^;\s]+)""").find(header)
        if (utf8Match != null) {
            return runCatching {
                java.net.URLDecoder.decode(utf8Match.groupValues[1].trim('"'), Charsets.UTF_8.name())
            }.getOrNull()
        }
        val plainMatch = Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private suspend fun downloadDirectFile(item: DownloadEntity, convertSubtitleTo: String?) {
        val initialFile = File(item.localPath.ifBlank { File(downloadsDir, item.fileName).absolutePath })
        initialFile.parentFile?.mkdirs()

        val existingBytes = if (initialFile.exists() && item.supportsResume) initialFile.length() else 0L

        executeWithFallback(item.url, item.pageUrl, rangeStart = existingBytes).use { response ->
            if (!response.isSuccessful && response.code != 206) {
                throw IllegalStateException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: throw IllegalStateException("Empty response body")
            val contentType = response.header("Content-Type").orEmpty()
            val finalUrl = response.request.url.toString()

            // If server actually returned an HLS playlist (even without .m3u8 extension), switch to HLS downloader!
            if (contentType.contains("mpegurl", ignoreCase = true) || contentType.contains("x-mpegurl", ignoreCase = true)) {
                val playlistText = body.string()
                if (playlistText.contains("#EXTM3U")) {
                    val playlist = HlsParser.parse(playlistText, finalUrl)
                    downloadParsedHls(item, playlist)
                    return
                }
            }

            // Refine format/extension if server Content-Type or Content-Disposition is more accurate
            val dispName = extractDispositionFilename(response.header("Content-Disposition"))
            val detectedFmt = MediaFormatHelper.inferFormat(dispName ?: finalUrl, contentType)
            var finalFormat = item.format
            var targetFile = initialFile
            if (convertSubtitleTo.isNullOrBlank() &&
                (finalFormat.equals("FILE", true) || finalFormat.equals("BIN", true) || (finalFormat == "TS" && detectedFmt == "MP4")) &&
                detectedFmt != "FILE"
            ) {
                finalFormat = detectedFmt
                val refinedName = MediaFormatHelper.sanitizeFileName(
                    dispName ?: item.fileName.substringBeforeLast('.'),
                    finalFormat
                )
                targetFile = File(downloadsDir, refinedName)
            }

            // Some servers return an M3U8 text playlist with text/plain content type — peek before saving
            val isResumed = response.code == 206
            val acceptsRanges = response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
            val startOffset = if (isResumed) existingBytes else 0L
            val totalBytes = if (isResumed) {
                response.header("Content-Range")?.substringAfter("/")?.toLongOrNull()
                    ?: (startOffset + body.contentLength())
            } else {
                body.contentLength()
            }

            val firstChunk = ByteArray(1024)
            val input = body.byteStream()
            var firstRead = 0
            if (!isResumed) {
                firstRead = input.read(firstChunk)
                if (firstRead > 0) {
                    val head = String(firstChunk, 0, firstRead, Charsets.UTF_8)
                    if (head.trimStart().startsWith("#EXTM3U")) {
                        val rest = input.bufferedReader(Charsets.UTF_8).readText()
                        val playlist = HlsParser.parse(head + rest, finalUrl)
                        downloadParsedHls(item, playlist)
                        return
                    }
                }
            }

            var downloaded = startOffset
            var lastUpdateMs = System.currentTimeMillis()
            var lastBytes = downloaded
            val buffer = ByteArray(32 * 1024)

            val raf = if (isResumed) RandomAccessFile(targetFile, "rw").apply { seek(startOffset) } else null
            val fos = if (!isResumed) FileOutputStream(targetFile) else null

            try {
                if (!isResumed && firstRead > 0) {
                    fos?.write(firstChunk, 0, firstRead)
                    downloaded += firstRead
                }
                input.use { stream ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        if (raf != null) raf.write(buffer, 0, read) else fos?.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastUpdateMs >= 400L) {
                            val elapsedSec = ((now - lastUpdateMs).coerceAtLeast(1L)) / 1000.0
                            val speed = ((downloaded - lastBytes) / elapsedSec).toLong()
                            lastUpdateMs = now
                            lastBytes = downloaded
                            repository.updateDownload(
                                item.copy(
                                    fileName = targetFile.name,
                                    format = finalFormat,
                                    status = DownloadStatus.ACTIVE.name,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speed,
                                    supportsResume = acceptsRanges || isResumed,
                                    localPath = targetFile.absolutePath
                                )
                            )
                            BrowserNotifications.notifyDownloadProgress(
                                context = context,
                                downloadId = item.id,
                                fileName = targetFile.name,
                                done = downloaded,
                                total = totalBytes,
                                speedBytesPerSec = speed,
                                canPause = acceptsRanges || isResumed
                            )
                        }
                    }
                }
            } finally {
                raf?.close()
                fos?.close()
            }

            if (targetFile.length() == 0L) {
                throw IllegalStateException("Downloaded file is empty (0 bytes)")
            }

            // Optional real subtitle conversion after download finishes
            var finalFile = targetFile
            if (!convertSubtitleTo.isNullOrBlank()) {
                val srcText = targetFile.readText(Charsets.UTF_8)
                val converted = when (convertSubtitleTo.uppercase()) {
                    "SRT" -> SubtitleConverter.vttToSrt(srcText)
                    "VTT" -> SubtitleConverter.srtToVtt(srcText)
                    else -> srcText
                }
                val convFile = File(downloadsDir, MediaFormatHelper.sanitizeFileName(item.fileName.substringBeforeLast('.'), convertSubtitleTo))
                convFile.writeText(converted, Charsets.UTF_8)
                if (convFile != targetFile) targetFile.delete()
                finalFile = convFile
                finalFormat = convertSubtitleTo.uppercase()
            }

            val resolvedCategory = runCatching { MediaCategory.valueOf(item.category) }
                .getOrDefault(MediaFormatHelper.inferCategory(finalFile.name, contentType))
            exportToMediaStore(finalFile, resolvedCategory, finalFormat)
            repository.updateDownload(
                item.copy(
                    fileName = finalFile.name,
                    format = finalFormat,
                    status = DownloadStatus.COMPLETED.name,
                    downloadedBytes = finalFile.length(),
                    totalBytes = finalFile.length(),
                    speedBytesPerSec = 0L,
                    localPath = finalFile.absolutePath
                )
            )
            BrowserNotifications.notifyDownloadCompleted(context, item.id, finalFile.name, finalFile.length())
        }
    }

    private suspend fun downloadHlsStream(item: DownloadEntity) {
        val playlist = probeHlsPlaylist(item.url, item.pageUrl)
            ?: throw IllegalStateException("Could not load HLS playlist (server may require active session or blocked access)")
        downloadParsedHls(item, playlist)
    }

    private suspend fun downloadParsedHls(item: DownloadEntity, playlist: HlsPlaylistInfo) {
        if (playlist.isEncrypted) {
            throw IllegalStateException("Encrypted/DRM HLS stream (#EXT-X-KEY) cannot be downloaded")
        }

        val mediaPlaylist = if (playlist.isMaster && playlist.variants.isNotEmpty()) {
            probeHlsPlaylist(playlist.variants.first().url, item.pageUrl)
                ?: throw IllegalStateException("Could not load selected HLS quality variant")
        } else {
            playlist
        }

        if (mediaPlaylist.isEncrypted) {
            throw IllegalStateException("Encrypted HLS segments (#EXT-X-KEY) cannot be downloaded")
        }
        if (mediaPlaylist.segmentUrls.isEmpty()) {
            throw IllegalStateException("No downloadable video segments found in playlist")
        }

        val isFragmentedMp4 = !mediaPlaylist.initSegmentUrl.isNullOrBlank() ||
            mediaPlaylist.segmentUrls.first().substringBefore("?").lowercase().endsWith(".m4s")
        val ext = if (isFragmentedMp4) "mp4" else "ts"
        val formatLabel = ext.uppercase()
        val outputFile = File(downloadsDir, MediaFormatHelper.sanitizeFileName(item.fileName.substringBeforeLast('.'), ext))
        outputFile.parentFile?.mkdirs()

        var totalWritten = 0L
        var lastTick = System.currentTimeMillis()
        var lastBytes = 0L
        val totalSegments = mediaPlaylist.segmentUrls.size

        FileOutputStream(outputFile).use { out ->
            // Write fMP4 init segment first when #EXT-X-MAP is present so the MP4 plays natively!
            val initUrl = mediaPlaylist.initSegmentUrl
            if (!initUrl.isNullOrBlank()) {
                executeWithFallback(initUrl, item.pageUrl).use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Init segment failed (HTTP ${resp.code})")
                    }
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    out.write(bytes)
                    totalWritten += bytes.size
                }
            }

            mediaPlaylist.segmentUrls.forEachIndexed { idx, segUrl ->
                executeWithFallback(segUrl, item.pageUrl).use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Segment ${idx + 1}/$totalSegments failed (HTTP ${resp.code})")
                    }
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    out.write(bytes)
                    totalWritten += bytes.size
                }
                val now = System.currentTimeMillis()
                if (now - lastTick >= 350L || idx == totalSegments - 1) {
                    val elapsedSec = ((now - lastTick).coerceAtLeast(1L)) / 1000.0
                    val speed = ((totalWritten - lastBytes) / elapsedSec).toLong()
                    lastTick = now
                    lastBytes = totalWritten
                    val estimatedTotal = if (idx > 0) (totalWritten * totalSegments) / (idx + 1) else totalWritten
                    repository.updateDownload(
                        item.copy(
                            fileName = outputFile.name,
                            format = formatLabel,
                            status = DownloadStatus.ACTIVE.name,
                            downloadedBytes = totalWritten,
                            totalBytes = estimatedTotal,
                            speedBytesPerSec = speed,
                            supportsResume = false,
                            localPath = outputFile.absolutePath
                        )
                    )
                    BrowserNotifications.notifyDownloadProgress(
                        context = context,
                        downloadId = item.id,
                        fileName = outputFile.name,
                        done = (idx + 1).toLong(),
                        total = totalSegments.toLong(),
                        speedBytesPerSec = speed,
                        canPause = false
                    )
                }
            }
        }

        if (outputFile.length() == 0L) {
            throw IllegalStateException("Stream download produced an empty file")
        }

        exportToMediaStore(outputFile, MediaCategory.VIDEO, formatLabel)
        repository.updateDownload(
            item.copy(
                fileName = outputFile.name,
                format = formatLabel,
                status = DownloadStatus.COMPLETED.name,
                downloadedBytes = outputFile.length(),
                totalBytes = outputFile.length(),
                speedBytesPerSec = 0L,
                localPath = outputFile.absolutePath
            )
        )
        BrowserNotifications.notifyDownloadCompleted(
            context,
            item.id,
            outputFile.name,
            outputFile.length(),
            subtitleLabel = "${outputFile.name} • $totalSegments segments (${MediaFormatHelper.formatBytes(outputFile.length())})"
        )
    }

    private fun exportToMediaStore(file: File, category: MediaCategory, format: String) {
        if (!file.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val mime = MediaFormatHelper.mimeTypeForFormat(format)

        val primaryCollection = when (category) {
            MediaCategory.VIDEO, MediaCategory.STREAM -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaCategory.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val primaryRelPath = when (category) {
            MediaCategory.VIDEO, MediaCategory.STREAM -> "${Environment.DIRECTORY_MOVIES}/GoatBrowser"
            MediaCategory.AUDIO -> "${Environment.DIRECTORY_MUSIC}/GoatBrowser"
            else -> "${Environment.DIRECTORY_DOWNLOADS}/GoatBrowser"
        }

        val saved = tryInsertMediaStore(file, primaryCollection, primaryRelPath, mime)
        if (!saved && primaryCollection != MediaStore.Downloads.EXTERNAL_CONTENT_URI) {
            // Fall back to Downloads collection (e.g., if MediaStore.Video rejects .ts / video/mp2t)
            tryInsertMediaStore(
                file,
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${Environment.DIRECTORY_DOWNLOADS}/GoatBrowser",
                mime
            )
        }
    }

    private fun tryInsertMediaStore(file: File, collection: Uri, relPath: String, mime: String): Boolean {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(collection, values) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { inp -> inp.copyTo(out) }
            } ?: return false
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun getContentUri(item: DownloadEntity): Uri? {
        val file = File(item.localPath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun openFile(item: DownloadEntity): Boolean {
        val uri = getContentUri(item) ?: return false
        val mime = MediaFormatHelper.mimeTypeForFormat(item.format)
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareFile(item: DownloadEntity): Boolean {
        val uri = getContentUri(item) ?: return false
        val mime = MediaFormatHelper.mimeTypeForFormat(item.format)
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${item.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Android 16; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0"
    }
}
