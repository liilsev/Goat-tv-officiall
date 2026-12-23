package com.example.browser

import org.mozilla.geckoview.BasicSelectionActionDelegate
import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Environment
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.View
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.media.DetectedMediaItem
import com.example.media.MediaCategory
import com.example.media.MediaFormatHelper
import com.example.media.MediaJunkFilter
import com.example.media.PageMediaScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebResponse
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class GeckoBrowserEngine(
    private val listener: SessionEventListener,
) : BrowserEngine {

    private var runtime: GeckoRuntime? = null
    private var appContext: Context? = null
    private val sessions = ConcurrentHashMap<String, GeckoSession>()
    private val tabUrls = ConcurrentHashMap<String, String>()
    private val lastBackState = ConcurrentHashMap<String, Boolean>()
    private val lastForwardState = ConcurrentHashMap<String, Boolean>()
    private val installedExtensions = ConcurrentHashMap<String, WebExtension>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensionThread = HandlerThread("GoatExtensionManager").apply { start() }
    private val extensionHandler = Handler(extensionThread.looper)
    private var attachedView: GeckoView? = null
    private var attachedTabId: String? = null
    private var mediaRadarEnabled: Boolean = true
    private var useAppVideoPlayer: Boolean = false
    private var mediaRadarPort: WebExtension.Port? = null
    private val extHits = AtomicInteger(0)
    private val extensionDownloadIds = AtomicInteger((System.currentTimeMillis() % 1000000000L).toInt())
    private val mediaScanScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastScrollY = ConcurrentHashMap<String, Int>()

    private val radarMessageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            Log.i(TAG, "Media Radar native port connected: ${port.name}")
            mediaRadarPort = port
            runCatching {
                port.postMessage(JSONObject().put("type", "SET_APP_PLAYER").put("enabled", useAppVideoPlayer))
            }
            postMain {
                listener.onRadarStatusChanged(true)
                listener.onRadarDiagnostic("Ext v1.3 • Port open (${extHits.get()} items)")
            }
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    if (!mediaRadarEnabled) return
                    val json = parseJsonPayload(message) ?: return
                    handleMediaRadarMessage(json, null)
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    if (mediaRadarPort === port) mediaRadarPort = null
                    postMain {
                        listener.onRadarStatusChanged(false)
                        listener.onRadarDiagnostic("Ext port closed • Native & HTML scanners active")
                    }
                }
            })
        }

        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            if (!mediaRadarEnabled) return null
            val json = parseJsonPayload(message) ?: return null
            handleMediaRadarMessage(json, sender.session)
            return null
        }
    }

    @Volatile
    override var isReady: Boolean = false
        private set

    override val engineVersionLabel: String
        get() = "GeckoView 143 • ARM64"

    override fun initialize(
        context: Context,
        javaScriptEnabled: Boolean,
        trackingProtectionEnabled: Boolean,
    ) {
        if (runtime != null) return
        try {
            val contentBlockingSettings = ContentBlocking.Settings.Builder()
                .antiTracking(
                    if (trackingProtectionEnabled) {
                        ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                    } else {
                        ContentBlocking.AntiTracking.NONE
                    }
                )
                .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .build()

            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(javaScriptEnabled)
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .automaticFontSizeAdjustment(true)
                .contentBlocking(contentBlockingSettings)
                .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM)
                .build()

            appContext = context.applicationContext
            runtime = GeckoRuntime.create(context.applicationContext, runtimeSettings)
            runtime?.webExtensionController?.setPromptDelegate(extensionPromptDelegate)
            isReady = true
            postMain { listener.onRadarDiagnostic("Runtime ready • Installing Media Radar ext…") }
            installBuiltInMediaRadar()
            Log.i(TAG, "GeckoRuntime initialized with Media Radar v1.2 + MediaSession")
        } catch (t: Throwable) {
            isReady = false
            postMain { listener.onRadarDiagnostic("Runtime error: ${t.message ?: "init failed"}") }
            Log.e(TAG, "Failed to initialize GeckoRuntime", t)
            throw t
        }
    }

    private fun installBuiltInMediaRadar() {
        val currentRuntime = runtime ?: return
        currentRuntime.webExtensionController
            .ensureBuiltIn("resource://android/assets/media_radar/", MEDIA_RADAR_ID)
            .accept(
                { extension ->
                    if (extension != null) {
                        installedExtensions[extension.id] = extension
                        extension.setMessageDelegate(radarMessageDelegate, NATIVE_APP_ID)
                        sessions.values.forEach { session ->
                            runCatching {
                                session.webExtensionController.setMessageDelegate(
                                    extension,
                                    radarMessageDelegate,
                                    NATIVE_APP_ID
                                )
                            }
                        }
                        refreshInstalledExtensions()
                        postMain {
                            listener.onRadarStatusChanged(true)
                            listener.onRadarDiagnostic("Ext v1.4 installed • Listening")
                        }
                        Log.i(TAG, "Goat Media Radar extension ready: ${extension.id}")
                    } else {
                        postMain { listener.onRadarDiagnostic("Ext returned null • HTML scanner active") }
                    }
                },
                { err ->
                    val reason = err?.message ?: err?.javaClass?.simpleName ?: "unknown error"
                    Log.e(TAG, "Media Radar WebExtension ensureBuiltIn failed", err)
                    postMain {
                        listener.onRadarStatusChanged(false)
                        listener.onRadarDiagnostic("Ext error: $reason • HTML & MediaSession active")
                    }
                }
            )
    }

    private fun parseJsonPayload(message: Any): JSONObject? {
        return when (message) {
            is JSONObject -> message
            is Map<*, *> -> runCatching { JSONObject(message) }.getOrNull()
            is String -> runCatching { JSONObject(message) }.getOrNull()
            else -> {
                Log.w(TAG, "Unexpected Media Radar message type: ${message.javaClass.name}")
                null
            }
        }
    }

    private fun handleMediaRadarMessage(json: JSONObject, sourceSession: GeckoSession? = null) {
        val type = json.optString("type")
        if (type == "RADAR_READY") {
            postMain {
                listener.onRadarStatusChanged(true)
                listener.onRadarDiagnostic("Ext v1.4 ready • ${extHits.get()} items")
            }
            return
        }
        if (type == "RADAR_DIAGNOSTIC") {
            val status = json.optString("status")
            if (status.isNotBlank()) {
                postMain {
                    listener.onRadarStatusChanged(true)
                    listener.onRadarDiagnostic(status)
                }
            }
            return
        }
        if (type == "INLINE_PLAYER_CLOSE") {
            postMain { listener.onInlinePlayerClosed() }
            return
        }
        if (type == "INLINE_PLAYER_SYNC") {
            if (!useAppVideoPlayer) return
            val url = json.optString("url").trim()
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                return
            }
            val rawCat = json.optString("category")
            val category = runCatching { MediaCategory.valueOf(rawCat) }.getOrDefault(MediaCategory.VIDEO)
            val state = InlinePlayerState(
                url = url,
                title = json.optString("title").ifBlank { "Video" },
                formatLabel = json.optString("formatLabel").ifBlank { MediaFormatHelper.inferFormat(url) },
                pageUrl = json.optString("pageUrl"),
                category = category,
                leftRatio = json.optDouble("leftRatio", 0.0).toFloat(),
                topRatio = json.optDouble("topRatio", 0.0).toFloat(),
                widthRatio = json.optDouble("widthRatio", 1.0).toFloat(),
                heightRatio = json.optDouble("heightRatio", 0.35).toFloat(),
            )
            postMain { listener.onInlinePlayerSync(state) }
            return
        }
        if (type != "MEDIA_DETECTED") return

        val rawPageUrl = json.optString("pageUrl")
        val fallbackTabUrl = attachedTabId?.let { tabUrls[it] }.orEmpty()
        val sourceTabUrl = if (sourceSession != null) {
            sessions.entries.firstOrNull { it.value === sourceSession }?.key?.let { tabUrls[it] }.orEmpty()
        } else {
            ""
        }
        val effectivePageUrl = listOf(sourceTabUrl, rawPageUrl, fallbackTabUrl)
            .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            ?: rawPageUrl
        val sourceHost = UrlNormalizer.extractHost(effectivePageUrl)

        val arr = json.optJSONArray("items") ?: return
        val detected = mutableListOf<DetectedMediaItem>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("url")
            if (rawUrl.isBlank()) continue
            val isYtPlayback = com.example.media.YouTubeMediaParser.isVideoPlaybackUrl(rawUrl)
            val url = if (isYtPlayback) {
                com.example.media.YouTubeMediaParser.normalizeVideoPlaybackUrl(rawUrl)
            } else {
                rawUrl
            }
            val contentType = obj.optString("contentType")
            val rawCat = obj.optString("category")
            val category = runCatching { MediaCategory.valueOf(rawCat) }
                .getOrDefault(MediaFormatHelper.inferCategory(url, contentType))
            val format = MediaFormatHelper.inferFormat(url, contentType)
            val rawSizeBytes = obj.optLong("sizeBytes", -1L)
            val sizeBytes = when {
                rawSizeBytes > 0L -> rawSizeBytes
                isYtPlayback -> com.example.media.YouTubeMediaParser.extractContentLength(url)
                else -> rawSizeBytes
            }
            val ytLabel = if (isYtPlayback) {
                obj.optString("label").ifBlank {
                    com.example.media.YouTubeMediaParser.describeVideoPlaybackFormat(url, contentType)
                }
            } else {
                obj.optString("label")
            }
            detected += DetectedMediaItem(
                url = url,
                title = obj.optString("title").ifBlank { if (isYtPlayback) ytLabel else format },
                category = category,
                formatLabel = if (url.startsWith("blob:")) "BLOB/DRM" else format,
                pageUrl = effectivePageUrl,
                sourceHost = sourceHost,
                resolution = obj.optString("resolution"),
                durationSec = obj.optInt("durationSec", 0),
                sizeBytes = sizeBytes,
                thumbnailUrl = obj.optString("thumbnailUrl"),
                language = obj.optString("language"),
                trackLabel = ytLabel,
                isDrmOrEncrypted = obj.optBoolean("isDrm", false) || url.startsWith("blob:"),
                isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(url),
            )
        }
        val cleanDetected = MediaJunkFilter.filterClean(detected)
        if (cleanDetected.isNotEmpty()) {
            val total = extHits.addAndGet(cleanDetected.size)
            postMain {
                listener.onRadarStatusChanged(true)
                listener.onRadarDiagnostic("Ext v1.4 active • $total items detected")
                listener.onMediaDetected(cleanDetected)
            }
        }
    }

    private fun refreshInstalledExtensions() {
        val controller = runtime?.webExtensionController ?: return
        controller.list().accept(
            { extensions ->
                installedExtensions.clear()
                (extensions ?: emptyList()).forEach { extension ->
                    installedExtensions[extension.id] = extension
                    postMain { extension.setDownloadDelegate(extensionDownloadDelegate) }
                    if (extension.id == MEDIA_RADAR_ID) {
                        extension.setMessageDelegate(radarMessageDelegate, NATIVE_APP_ID)
                        sessions.values.forEach { session ->
                            runCatching {
                                session.webExtensionController.setMessageDelegate(
                                    extension,
                                    radarMessageDelegate,
                                    NATIVE_APP_ID
                                )
                            }
                        }
                    }
                }
                postExtensionsList()
            },
            { error ->
                Log.w(TAG, "Could not restore installed extensions: " + error?.message)
                postExtensionsList()
            }
        )
    }

    private val extensionPromptDelegate = object : WebExtensionController.PromptDelegate {
        override fun onInstallPromptRequest(
            extension: WebExtension,
            permissions: Array<out String>,
            origins: Array<out String>,
            dataCollectionPermissions: Array<out String>
        ): GeckoResult<WebExtension.PermissionPromptResponse> {
            val result = GeckoResult<WebExtension.PermissionPromptResponse>()
            postMain {
                val activity = attachedView?.context?.let { findActivity(it) }
                if (activity == null || activity.isFinishing) {
                    result.complete(WebExtension.PermissionPromptResponse(false, false, false))
                } else {
                    val requested = buildList {
                        permissions.forEach { add("Permission: " + it) }
                        origins.forEach { add("Website access: " + it) }
                        dataCollectionPermissions.forEach { add("Data collection: " + it) }
                    }.ifEmpty { listOf("No additional permissions listed by GeckoView") }
                    android.app.AlertDialog.Builder(activity)
                        .setTitle("Install " + (extension.metaData.name ?: extension.id) + "?")
                        .setMessage("Requested access: " + requested.joinToString(" • ") + ". Continue only if you trust this add-on.")
                        .setNegativeButton("Cancel") { _, _ ->
                            result.complete(WebExtension.PermissionPromptResponse(false, false, false))
                        }
                        .setPositiveButton("Install") { _, _ ->
                            result.complete(WebExtension.PermissionPromptResponse(true, false, false))
                        }
                        .setOnCancelListener {
                            result.complete(WebExtension.PermissionPromptResponse(false, false, false))
                        }
                        .show()
                }
            }
            return result
        }
    }

    private val extensionDownloadDelegate = object : WebExtension.DownloadDelegate {
        override fun onDownload(
            source: WebExtension,
            request: WebExtension.DownloadRequest
        ): GeckoResult<WebExtension.DownloadInitData> {
            val result = GeckoResult<WebExtension.DownloadInitData>()
            postMain {
                val currentRuntime = runtime
                val context = appContext
                if (currentRuntime == null || context == null) {
                    result.completeExceptionally(IllegalStateException("Browser runtime is not ready"))
                    return@postMain
                }
                if ((request.downloadFlags and GeckoWebExecutor.FETCH_FLAGS_PRIVATE) != 0) {
                    result.completeExceptionally(IllegalStateException("Downloads are disabled in private tabs"))
                    return@postMain
                }
                val rawName = request.filename
                    ?.replace('\\', '/')
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
                    ?: Uri.parse(request.request.uri).lastPathSegment
                    ?: "download"
                val fileName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(180)
                val download = currentRuntime.webExtensionController.createDownload(
                    extensionDownloadIds.getAndIncrement()
                )
                if (download == null) {
                    result.completeExceptionally(IllegalStateException("Could not create extension download"))
                    return@postMain
                }
                val startedAt = System.currentTimeMillis()
                val initialInfo = ExtensionDownloadInfo(
                    filename = fileName,
                    mimeType = "application/octet-stream",
                    startedAt = startedAt,
                    receivedBytes = 0L,
                    totalBytesValue = -1L,
                    stateValue = WebExtension.Download.STATE_IN_PROGRESS,
                    finishedAt = null,
                    exists = false,
                    referrerUrl = request.request.referrer.orEmpty()
                )
                result.complete(WebExtension.DownloadInitData(download, initialInfo))
                mediaScanScope.launch {
                    try {
                        GeckoWebExecutor(currentRuntime)
                            .fetch(request.request, request.downloadFlags)
                            .accept(
                                { response ->
                                    if (response == null) {
                                        val failed = initialInfo.copy(
                                            stateValue = WebExtension.Download.STATE_INTERRUPTED,
                                            finishedAt = System.currentTimeMillis()
                                        )
                                        postMain { download.update(failed) }
                                    } else {
                                        mediaScanScope.launch {
                                            saveExtensionDownload(download, request, fileName, startedAt, response)
                                        }
                                    }
                                },
                                { error ->
                                    Log.e(TAG, "Extension download request failed", error)
                                    val failed = initialInfo.copy(
                                        stateValue = WebExtension.Download.STATE_INTERRUPTED,
                                        finishedAt = System.currentTimeMillis()
                                    )
                                    postMain { download.update(failed) }
                                }
                            )
                    } catch (error: Throwable) {
                        Log.e(TAG, "Could not start extension download", error)
                        val failed = initialInfo.copy(
                            stateValue = WebExtension.Download.STATE_INTERRUPTED,
                            finishedAt = System.currentTimeMillis()
                        )
                        postMain { download.update(failed) }
                    }
                }
            }
            return result
        }
    }

    private suspend fun saveExtensionDownload(
        download: WebExtension.Download,
        request: WebExtension.DownloadRequest,
        fileName: String,
        startedAt: Long,
        response: WebResponse
    ) {
        val context = appContext ?: return
        var destinationUri: Uri? = null
        var destinationFile: File? = null
        var bytesWritten = 0L
        var totalBytes = response.headers.entries
            .firstOrNull { it.key.equals("Content-Length", true) }
            ?.value?.toLongOrNull() ?: -1L
        val mimeType = response.headers.entries
            .firstOrNull { it.key.equals("Content-Type", true) }
            ?.value?.substringBefore(';')
            ?.takeIf { it.isNotBlank() }
            ?: "application/octet-stream"
        try {
            if (response.statusCode !in 200..299) {
                throw IOException("Download server returned HTTP " + response.statusCode)
            }
            val output = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Goat Browser")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                destinationUri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("Could not create Downloads file")
                context.contentResolver.openOutputStream(destinationUri!!)
                    ?: throw IOException("Could not open Downloads file")
            } else {
                val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                if (!directory.exists()) directory.mkdirs()
                destinationFile = File(directory, fileName)
                FileOutputStream(destinationFile!!)
            }
            (response.body ?: throw IOException("Download response had no body")).use { input ->
                output.use { stream ->
                    val buffer = ByteArray(64 * 1024)
                    var lastPublished = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        stream.write(buffer, 0, count)
                        bytesWritten += count
                        if (bytesWritten - lastPublished >= 512 * 1024) {
                            lastPublished = bytesWritten
                            val progress = ExtensionDownloadInfo(
                                filename = fileName,
                                mimeType = mimeType,
                                startedAt = startedAt,
                                receivedBytes = bytesWritten,
                                totalBytesValue = totalBytes,
                                stateValue = WebExtension.Download.STATE_IN_PROGRESS,
                                finishedAt = null,
                                exists = false,
                                referrerUrl = request.request.referrer.orEmpty()
                            )
                            postMain { download.update(progress) }
                        }
                    }
                }
            }
            totalBytes = if (totalBytes > 0L) totalBytes else bytesWritten
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && destinationUri != null) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(destinationUri!!, values, null, null)
            }
            val completed = ExtensionDownloadInfo(
                filename = fileName,
                mimeType = mimeType,
                startedAt = startedAt,
                receivedBytes = bytesWritten,
                totalBytesValue = totalBytes,
                stateValue = WebExtension.Download.STATE_COMPLETE,
                finishedAt = System.currentTimeMillis(),
                exists = true,
                referrerUrl = request.request.referrer.orEmpty()
            )
            postMain { download.update(completed) }
        } catch (error: Throwable) {
            Log.e(TAG, "Saving extension download failed", error)
            destinationUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
            destinationFile?.let { file -> runCatching { file.delete() } }
            val failed = ExtensionDownloadInfo(
                filename = fileName,
                mimeType = mimeType,
                startedAt = startedAt,
                receivedBytes = bytesWritten,
                totalBytesValue = totalBytes,
                stateValue = WebExtension.Download.STATE_INTERRUPTED,
                finishedAt = System.currentTimeMillis(),
                exists = false,
                referrerUrl = request.request.referrer.orEmpty()
            )
            postMain { download.update(failed) }
        }
    }

    private data class ExtensionDownloadInfo(
        val filename: String,
        val mimeType: String,
        val startedAt: Long,
        val receivedBytes: Long,
        val totalBytesValue: Long,
        val stateValue: Int,
        val finishedAt: Long?,
        val exists: Boolean,
        val referrerUrl: String
    ) : WebExtension.Download.Info {
        override fun bytesReceived(): Long = receivedBytes
        override fun filename(): String = filename
        override fun fileSize(): Long = totalBytesValue
        override fun mime(): String = mimeType
        override fun referrer(): String = referrerUrl
        override fun startTime(): Long = startedAt
        override fun state(): Int = stateValue
        override fun totalBytes(): Long = totalBytesValue
        override fun endTime(): Long? = finishedAt
        override fun fileExists(): Boolean = exists
    }

    private fun postExtensionsList() {
        val entries = installedExtensions.values.map { ext ->
            ExtensionEntry(
                id = ext.id,
                name = ext.metaData.name ?: ext.id,
                description = ext.metaData.description ?: "Installed WebExtension",
                version = ext.metaData.version ?: "1.2.0",
                enabled = ext.metaData.enabled,
                isBuiltIn = ext.id == MEDIA_RADAR_ID,
                permissions = ext.metaData.requiredPermissions.toList()
            )
        }
        postMain { listener.onExtensionsUpdated(entries) }
    }

    override fun createSession(tab: BrowserTab, trackingProtectionEnabled: Boolean) {
        val currentRuntime = runtime ?: return
        if (sessions.containsKey(tab.id)) return

        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.isPrivate)
            .useTrackingProtection(trackingProtectionEnabled)
            .allowJavascript(currentRuntime.settings.javaScriptEnabled)
            .userAgentMode(
                if (tab.desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (tab.desktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .build()

        val session = GeckoSession(sessionSettings)
        attachDelegates(tab.id, tab.isPrivate, session)
        installedExtensions[MEDIA_RADAR_ID]?.let { ext ->
            runCatching {
                session.webExtensionController.setMessageDelegate(ext, radarMessageDelegate, NATIVE_APP_ID)
            }
        }
        session.open(currentRuntime)
        sessions[tab.id] = session

        val initialUrl = when {
            tab.isHomePage -> BrowserTab.HOME_URL
            else -> SearchEngineBlocker.redirectIfBlocked(tab.url) ?: tab.url
        }
        tabUrls[tab.id] = initialUrl
        if (initialUrl.startsWith("http://", ignoreCase = true) || initialUrl.startsWith("https://", ignoreCase = true)) {
            session.loadUri(initialUrl)
        }
    }

    private fun attachDelegates(tabId: String, isPrivate: Boolean, session: GeckoSession) {
        lastScrollY[tabId] = 0
        session.setScrollDelegate(object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                val previousY = lastScrollY.put(tabId, scrollY) ?: scrollY
                val delta = scrollY - previousY
                if (kotlin.math.abs(delta) >= 6) {
                    postMain { listener.onPageScroll(tabId, delta) }
                }
            }
        })
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                val redirected = SearchEngineBlocker.redirectIfBlocked(url)
                if (redirected != null) {
                    tabUrls[tabId] = redirected
                    session.loadUri(redirected)
                    postMain {
                        listener.onSearchEngineRedirected(url, redirected)
                        listener.onLocationChange(tabId, redirected)
                    }
                    return
                }
                tabUrls[tabId] = url
                postMain {
                    listener.onLoadingStateChange(tabId, true)
                    listener.onLocationChange(tabId, url)
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                postMain {
                    listener.onLoadingStateChange(tabId, false)
                    listener.onProgressChange(tabId, 100)
                }
                if (success && mediaRadarEnabled) {
                    rescanMedia()
                    val finishedUrl = tabUrls[tabId].orEmpty()
                    if (com.example.media.YouTubeMediaParser.isYouTubeUrl(finishedUrl)) {
                        mediaScanScope.launch {
                            val extracted = PageMediaScanner.scanUrl(finishedUrl)
                            if (extracted.isNotEmpty()) {
                                postMain { listener.onMediaDetected(extracted) }
                            }
                        }
                    }
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                postMain { listener.onProgressChange(tabId, progress) }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                postMain { listener.onSecurityChange(tabId, securityInfo.isSecure) }
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (url.isNullOrBlank()) return
                val redirected = SearchEngineBlocker.redirectIfBlocked(url)
                if (redirected != null) {
                    tabUrls[tabId] = redirected
                    session.loadUri(redirected)
                    postMain {
                        listener.onSearchEngineRedirected(url, redirected)
                        listener.onLocationChange(tabId, redirected)
                    }
                    return
                }
                tabUrls[tabId] = url
                postMain { listener.onLocationChange(tabId, url) }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                lastBackState[tabId] = canGoBack
                postMain {
                    listener.onNavigationStateChange(tabId, canGoBack, lastForwardState[tabId] ?: false)
                }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                lastForwardState[tabId] = canGoForward
                postMain {
                    listener.onNavigationStateChange(tabId, lastBackState[tabId] ?: false, canGoForward)
                }
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri

                // Restrict external search engines and automatically redirect to Goat Search
                val redirected = SearchEngineBlocker.redirectIfBlocked(uri)
                if (redirected != null) {
                    tabUrls[tabId] = redirected
                    session.loadUri(redirected)
                    postMain {
                        listener.onSearchEngineRedirected(uri, redirected)
                        listener.onLocationChange(tabId, redirected)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                val cat = MediaFormatHelper.inferCategory(uri)
                if (cat != MediaCategory.OTHER && mediaRadarEnabled) {
                    val pageUrl = tabUrls[tabId] ?: uri
                    val candidate = DetectedMediaItem(
                        url = uri,
                        title = uri.substringAfterLast('/').substringBefore('?').ifBlank { cat.name },
                        category = cat,
                        formatLabel = MediaFormatHelper.inferFormat(uri),
                        pageUrl = pageUrl,
                        sourceHost = UrlNormalizer.extractHost(pageUrl),
                        isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(uri)
                    )
                    if (!MediaJunkFilter.isJunkMedia(candidate)) {
                        postMain { listener.onMediaDetected(listOf(candidate)) }
                    }
                }
                // Goat Search marks its results to open a new window: keep them in this tab.
                val currentHost = tabUrls[tabId]?.let { android.net.Uri.parse(it).host }.orEmpty()
                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW &&
                    request.hasUserGesture &&
                    (currentHost == "goat-search.ai.studio" || currentHost.endsWith(".goat-search.ai.studio")) &&
                    (uri.startsWith("https://") || uri.startsWith("http://"))
                ) {
                    postMain { session.loadUri(uri) }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                // Only react to what the user did (typed or tapped), never to silent redirects by ads.
                val userStarted = request.hasUserGesture || request.isDirectNavigation
                val context = appContext
                if (context != null && userStarted) {
                    val external = if (ExternalApps.isExternalScheme(uri)) {
                        ExternalApps.schemeRequest(context, uri) { fallback -> session.loadUri(fallback) }
                    } else {
                        val fromHost = tabUrls[tabId]?.let { android.net.Uri.parse(it).host }
                        val toHost = android.net.Uri.parse(uri).host
                        if (request.isDirectNavigation || fromHost != toHost) {
                            ExternalApps.webLinkRequest(context, uri)
                        } else null
                    }
                    external?.let { postMain { listener.onOpenInAppRequested(it) } }
                }

                return if (uri.startsWith("http://") || uri.startsWith("https://") || uri.startsWith("about:")) {
                    GeckoResult.fromValue(AllowOrDeny.ALLOW)
                } else {
                    GeckoResult.fromValue(AllowOrDeny.DENY)
                }
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                val finalUri = SearchEngineBlocker.redirectIfBlocked(uri) ?: uri
                postMain {
                    if (finalUri != uri) listener.onSearchEngineRedirected(uri, finalUri)
                    listener.onNewTabRequested(finalUri, isPrivate)
                }
                return null
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    postMain { listener.onTitleChange(tabId, title) }
                }
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val image = element.srcUri.takeIf {
                    element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
                }
                val link = element.linkUri
                if (link == null && image == null) return
                val text = element.textContent?.trim().orEmpty().ifBlank { element.title.orEmpty() }
                val target = PageElement(link, image, text, tabUrls[tabId].orEmpty(), isPrivate)
                postMain { listener.onContextMenu(target) }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                postMain { listener.onFullScreenChange(tabId, fullScreen) }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val contentType = response.headers.entries
                    .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
                    ?.value ?: "application/octet-stream"
                val contentLength = response.headers.entries
                    .firstOrNull { it.key.equals("content-length", ignoreCase = true) }
                    ?.value?.toLongOrNull() ?: -1L
                val pageUrl = tabUrls[tabId] ?: response.uri
                postMain {
                    listener.onExternalDownload(pageUrl, response.uri, contentType, contentLength)
                }
            }
        }

        // Native GeckoView MediaSession delegate — detects active playback even without JS/extension
        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                mediaSessions[tabId] = mediaSession
                if (!mediaRadarEnabled) return
                val pageUrl = tabUrls[tabId].orEmpty()
                postMain {
                    listener.onRadarDiagnostic("MediaSession active • ${UrlNormalizer.extractHost(pageUrl)}")
                }
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: MediaSession,
                meta: MediaSession.Metadata
            ) {
                fun publish(artwork: android.graphics.Bitmap?) = postMain {
                    listener.onPlaybackInfo(
                        tabId,
                        MediaInfo(meta.title.orEmpty(), meta.artist.orEmpty(), meta.album.orEmpty(), artwork)
                    )
                }
                publish(null)
                // The thumbnail loads separately and is sent again once it arrives.
                meta.artwork?.getBitmap(512)?.accept({ bitmap -> if (bitmap != null) publish(bitmap) }, { })

                if (!mediaRadarEnabled) return
                val pageUrl = tabUrls[tabId].orEmpty()
                val title = listOfNotNull(meta.title, meta.artist).filter { it.isNotBlank() }.joinToString(" — ")
                    .ifBlank { "Playing media" }
                postMain {
                    listener.onRadarDiagnostic("Now playing: ${title.take(36)}")
                    // Trigger an immediate extension rescan while playback metadata is live
                    rescanMedia()
                }
            }

            override fun onPositionState(
                session: GeckoSession,
                mediaSession: MediaSession,
                state: MediaSession.PositionState
            ) {
                // Live streams report an infinite duration: leave the seek bar out for them.
                val duration = if (state.duration.isFinite()) (state.duration * 1000).toLong() else 0L
                val position = MediaPosition(duration, (state.position * 1000).toLong(), state.playbackRate.toFloat())
                postMain { listener.onPlaybackPosition(tabId, position) }
            }

            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
                mediaSessions[tabId] = mediaSession
                postMain { listener.onPlaybackChange(tabId, true) }
            }

            override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
                postMain { listener.onPlaybackChange(tabId, false) }
            }

            override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
                postMain { listener.onPlaybackChange(tabId, null) }
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                mediaSessions.remove(tabId)
                postMain { listener.onPlaybackChange(tabId, null) }
                // Keep previously detected items visible in Media Radar
            }
        }

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                postMain { listener.onTrackerBlocked(tabId) }
            }
        }

        // Site & hardware permission delegate (Camera, Mic, Location, Notifications, Autoplay, Storage Access)
        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val requested = permissions?.filter { it.isNotBlank() }?.toTypedArray() ?: emptyArray()
                if (requested.isEmpty()) {
                    callback.grant()
                    return
                }
                val ctx = appContext
                if (ctx != null && requested.all { BrowserPermissions.isGranted(ctx, it) }) {
                    callback.grant()
                    return
                }
                postMain {
                    listener.onAndroidPermissionsRequested(requested) { granted ->
                        if (granted) callback.grant() else callback.reject()
                    }
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val chosenVideo = video?.firstOrNull()
                val chosenAudio = audio?.firstOrNull()
                val needed = buildList {
                    if (chosenVideo != null) add(android.Manifest.permission.CAMERA)
                    if (chosenAudio != null) add(android.Manifest.permission.RECORD_AUDIO)
                }.filter { perm ->
                    val ctx = appContext ?: return@filter false
                    !BrowserPermissions.isGranted(ctx, perm)
                }.toTypedArray()

                if (needed.isEmpty()) {
                    callback.grant(chosenVideo, chosenAudio)
                } else {
                    postMain {
                        listener.onAndroidPermissionsRequested(needed) { granted ->
                            if (granted) {
                                callback.grant(chosenVideo, chosenAudio)
                            } else {
                                callback.reject()
                            }
                        }
                    }
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                val ctx = appContext
                return when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                        val hasLoc = ctx != null && (
                            BrowserPermissions.isGranted(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) ||
                                BrowserPermissions.isGranted(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        if (hasLoc) {
                            GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            val result = GeckoResult<Int>()
                            postMain {
                                listener.onAndroidPermissionsRequested(
                                    arrayOf(
                                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                ) { granted ->
                                    result.complete(
                                        if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                    )
                                }
                            }
                            result
                        }
                    }
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            ctx != null &&
                            !BrowserPermissions.isGranted(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
                        ) {
                            val result = GeckoResult<Int>()
                            postMain {
                                listener.onAndroidPermissionsRequested(
                                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS)
                                ) { granted ->
                                    result.complete(
                                        if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                    )
                                }
                            }
                            result
                        } else {
                            GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        }
                    }
                    else -> GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
            }
        }

        // File upload prompt delegate powered by Android system document picker (zero storage permission needed)
        session.promptDelegate = object : GeckoSession.PromptDelegate {
            // navigator.share() from websites
            override fun onSharePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.SharePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val context = appContext
                val shared = context != null && ExternalApps.share(context, prompt.title, prompt.text, prompt.uri)
                return GeckoResult.fromValue(
                    prompt.confirm(
                        if (shared) GeckoSession.PromptDelegate.SharePrompt.Result.SUCCESS
                        else GeckoSession.PromptDelegate.SharePrompt.Result.FAILURE
                    )
                )
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                val mimes = prompt.mimeTypes?.filter { it.isNotBlank() }?.toTypedArray()
                    ?: arrayOf("*/*")
                val ctx = appContext
                postMain {
                    listener.onFileChooserRequested(multiple, mimes) { uris ->
                        if (uris.isNullOrEmpty() || ctx == null) {
                            result.complete(prompt.dismiss())
                        } else {
                            runCatching {
                                if (multiple) {
                                    result.complete(prompt.confirm(ctx, uris.toTypedArray()))
                                } else {
                                    result.complete(prompt.confirm(ctx, uris.first()))
                                }
                            }.onFailure {
                                result.complete(prompt.dismiss())
                            }
                        }
                    }
                }
                return result
            }
        }
    }

    private val mediaSessions = mutableMapOf<String, MediaSession>()

    override fun sendMediaCommand(tabId: String, command: MediaCommand, seekMs: Long) {
        val media = mediaSessions[tabId] ?: return
        when (command) {
            MediaCommand.PLAY -> media.play()
            MediaCommand.PAUSE -> media.pause()
            MediaCommand.NEXT -> media.nextTrack()
            MediaCommand.PREVIOUS -> media.previousTrack()
            MediaCommand.SEEK -> media.seekTo(seekMs / 1000.0, false)
            MediaCommand.STOP -> media.stop()
        }
    }

    override fun closeSession(tabId: String) {
        mediaSessions.remove(tabId)
        postMain { listener.onPlaybackChange(tabId, null) }
        val session = sessions.remove(tabId)
        tabUrls.remove(tabId)
        lastBackState.remove(tabId)
        lastForwardState.remove(tabId)
        if (attachedTabId == tabId) {
            attachedView?.releaseSession()
            attachedTabId = null
        }
        session?.let { if (it.isOpen) it.close() }
    }

    override fun loadUrl(tabId: String, url: String) {
        val session = sessions[tabId] ?: return
        if (url.isBlank() || url == BrowserTab.HOME_URL || url == "about:blank") {
            tabUrls[tabId] = BrowserTab.HOME_URL
            session.stop()
            return
        }
        val target = SearchEngineBlocker.redirectIfBlocked(url) ?: url
        tabUrls[tabId] = target
        session.loadUri(target)
    }

    override fun goBack(tabId: String) { sessions[tabId]?.goBack() }
    override fun goForward(tabId: String) { sessions[tabId]?.goForward() }
    override fun reload(tabId: String) { sessions[tabId]?.reload() }
    override fun stop(tabId: String) { sessions[tabId]?.stop() }

    override fun setDesktopMode(tabId: String, enabled: Boolean) {
        val session = sessions[tabId] ?: return
        session.settings.userAgentMode = if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode = if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        session.reload()
    }

    override fun setTrackingProtection(tabId: String, enabled: Boolean) {
        sessions[tabId]?.settings?.useTrackingProtection = enabled
    }

    override fun setBlockThirdPartyCookies(enabled: Boolean) {
        runtime?.settings?.contentBlocking?.cookieBehavior = if (enabled) {
            ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS
        } else {
            ContentBlocking.CookieBehavior.ACCEPT_ALL
        }
    }

    override fun setJavaScriptEnabled(enabled: Boolean) {
        runtime?.settings?.javaScriptEnabled = enabled
        sessions.values.forEach { it.settings.allowJavascript = enabled }
    }

    override fun setMediaRadarEnabled(enabled: Boolean) {
        mediaRadarEnabled = enabled
        setExtensionEnabled(MEDIA_RADAR_ID, enabled)
    }

    override fun setUseAppVideoPlayer(enabled: Boolean) {
        useAppVideoPlayer = enabled
        runCatching {
            mediaRadarPort?.postMessage(JSONObject().put("type", "SET_APP_PLAYER").put("enabled", enabled))
        }
        if (!enabled) {
            postMain { listener.onInlinePlayerClosed() }
        }
    }

    override fun restoreSiteVideoPlayer() {
        runCatching {
            mediaRadarPort?.postMessage(JSONObject().put("type", "RESTORE_SITE_PLAYER"))
        }
        postMain { listener.onInlinePlayerClosed() }
    }

    override fun rescanMedia() {
        runCatching {
            mediaRadarPort?.postMessage(JSONObject().put("type", "RESCAN_ALL"))
        }
    }

    override fun setExtensionEnabled(id: String, enabled: Boolean) {
        val ext = installedExtensions[id] ?: return
        val controller = runtime?.webExtensionController ?: return
        val task = if (enabled) controller.enable(ext, WebExtensionController.EnableSource.USER)
        else controller.disable(ext, WebExtensionController.EnableSource.USER)
        task.accept(
            { updated ->
                if (updated != null) installedExtensions[updated.id] = updated
                postExtensionsList()
            },
            { err -> Log.w(TAG, "Extension toggle warning: ${err?.message}") }
        )
    }

    override fun installExtensionFromUrl(url: String, onResult: (String) -> Unit) {
        val controller = runtime?.webExtensionController
        if (controller == null) {
            onResult("GeckoView engine is not active on this device")
            return
        }
        extensionHandler.post {
            controller.install(url, WebExtensionController.INSTALLATION_METHOD_MANAGER).accept(
                { ext ->
                    if (ext != null) {
                        installedExtensions[ext.id] = ext
                        postExtensionsList()
                        postMain {
                            ext.setDownloadDelegate(extensionDownloadDelegate)
                            onResult("Installed " + (ext.metaData.name ?: ext.id))
                        }
                    } else {
                        postMain { onResult("Install failed: GeckoView returned no extension") }
                    }
                },
                { err ->
                    Log.e(TAG, "WebExtension install failed for " + url, err)
                    postMain { onResult("Install failed: " + (err?.message ?: err?.javaClass?.simpleName ?: "Unknown GeckoView error")) }
                }
            )
        }
    }

    override fun findInPage(tabId: String, query: String, backwards: Boolean) {
        val flags = if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else 0
        sessions[tabId]?.finder?.find(query, flags)
    }

    override fun clearFindInPage(tabId: String) { sessions[tabId]?.finder?.clear() }

    override fun createRenderView(context: Context): View {
        return GeckoView(context).apply {
            // A SurfaceView cannot be blurred; a TextureView lets the glass UI blur web pages.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
            }
            coverUntilFirstPaint(android.graphics.Color.TRANSPARENT)
        }
    }

    override fun attachTabToView(tabId: String, view: View?) {
        val geckoView = view as? GeckoView ?: return
        val targetSession = sessions[tabId] ?: return
        if (attachedView === geckoView && attachedTabId == tabId && geckoView.session === targetSession) return
        attachedView = geckoView
        attachedTabId = tabId
        geckoView.setSession(targetSession)
        // Long-press on text: selection handles with Copy, Select all and Share.
        findActivity(geckoView.context)?.let {
            targetSession.selectionActionDelegate = BasicSelectionActionDelegate(it)
        }
    }

    private fun findActivity(context: Context): android.app.Activity? {
        var current: Context? = context
        while (current is android.content.ContextWrapper) {
            if (current is android.app.Activity) return current
            current = current.baseContext
        }
        return null
    }

    override fun clearBrowsingData() {
        runtime?.storageController?.clearData(StorageController.ClearFlags.ALL)
    }

    override fun shutdown() {
        attachedView?.releaseSession()
        attachedView = null
        attachedTabId = null
        mediaRadarPort = null
        sessions.values.forEach { if (it.isOpen) it.close() }
        sessions.clear()
        tabUrls.clear()
        lastScrollY.clear()
        lastBackState.clear()
        lastForwardState.clear()
        installedExtensions.clear()
        runtime?.shutdown()
        runtime = null
        isReady = false
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    companion object {
        private const val TAG = "GoatGeckoEngine"
        const val MEDIA_RADAR_ID = "media-radar@goatbrowser.app"
        const val NATIVE_APP_ID = "goat_media_radar"
    }
}
