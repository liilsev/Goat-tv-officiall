package com.example.browser

import android.content.Context
import android.view.View
import com.example.media.DetectedMediaItem

interface SessionEventListener {
    fun onLocationChange(tabId: String, url: String, canGoBack: Boolean? = null, canGoForward: Boolean? = null)
    fun onTitleChange(tabId: String, title: String)
    fun onProgressChange(tabId: String, progress: Int)
    fun onLoadingStateChange(tabId: String, isLoading: Boolean)
    fun onNavigationStateChange(tabId: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onSecurityChange(tabId: String, isSecure: Boolean)
    fun onTrackerBlocked(tabId: String)
    fun onFullScreenChange(tabId: String, fullScreen: Boolean)
    fun onNewTabRequested(url: String, isPrivate: Boolean)
    fun onMediaDetected(items: List<DetectedMediaItem>)
    fun onExternalDownload(pageUrl: String, downloadUrl: String, contentType: String, contentLength: Long)
    fun onExtensionsUpdated(extensions: List<ExtensionEntry>)
    fun onRadarStatusChanged(connected: Boolean) {}
    fun onRadarDiagnostic(status: String) {}
    fun onPageScroll(tabId: String, scrollDeltaY: Int) {}
    fun onPageScrollPosition(tabId: String, scrollY: Int) {}
    fun onPlaybackChange(tabId: String, playing: Boolean?) {}
    fun onOpenInAppRequested(request: AppOpenRequest) {}
    fun onPlaybackInfo(tabId: String, info: MediaInfo) {}
    fun onPlaybackPosition(tabId: String, position: MediaPosition) {}
    fun onContextMenu(target: PageElement) {}
    fun onInlinePlayerSync(state: InlinePlayerState) {}
    fun onInlinePlayerClosed() {}
    fun onSearchEngineRedirected(fromUrl: String, toUrl: String) {}
    fun onAndroidPermissionsRequested(permissions: Array<String>, onResult: (Boolean) -> Unit) {
        onResult(false)
    }
    fun onFileChooserRequested(
        multiple: Boolean,
        mimeTypes: Array<String>,
        onResult: (List<android.net.Uri>?) -> Unit
    ) {
        onResult(null)
    }
}

/** What the page says it is playing. */
data class MediaInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artwork: android.graphics.Bitmap? = null,
)

data class MediaPosition(val durationMs: Long = 0L, val positionMs: Long = 0L, val speed: Float = 1f)

enum class MediaCommand { PLAY, PAUSE, NEXT, PREVIOUS, SEEK, STOP }

/** What the user long-pressed on a page. */
data class PageElement(
    val linkUrl: String?,
    val imageUrl: String?,
    val linkText: String,
    val pageUrl: String,
    val isPrivate: Boolean,
)

interface BrowserEngine {
    val isReady: Boolean
    val engineVersionLabel: String

    fun initialize(context: Context, javaScriptEnabled: Boolean, trackingProtectionEnabled: Boolean)
    fun createSession(tab: BrowserTab, trackingProtectionEnabled: Boolean)
    fun closeSession(tabId: String)
    fun loadUrl(tabId: String, url: String)
    fun goBack(tabId: String)
    fun goForward(tabId: String)
    fun reload(tabId: String)
    fun stop(tabId: String)
    fun setDesktopMode(tabId: String, enabled: Boolean)
    fun setTrackingProtection(tabId: String, enabled: Boolean)
    fun siteBlockingOn(tabId: String): Boolean = true
    fun toggleSiteBlocking(tabId: String): Boolean? = null
    fun setBlockThirdPartyCookies(enabled: Boolean)
    fun setJavaScriptEnabled(enabled: Boolean)
    fun setMediaRadarEnabled(enabled: Boolean)
    fun setUseAppVideoPlayer(enabled: Boolean) {}
    fun skipSiteAd() {}
    fun restoreSiteVideoPlayer() {}
    fun rescanMedia() {}
    fun refreshExtensions() {}
    fun setExtensionEnabled(id: String, enabled: Boolean)
    fun setExtensionPrivateAccess(id: String, allowed: Boolean) {}
    fun updateExtensionPermissions(id: String, permissions: List<String>, origins: List<String>, grant: Boolean, onResult: (String) -> Unit) { onResult("Permission management unavailable") }
    fun installExtensionFromUrl(url: String, onResult: (String) -> Unit)
    fun webAppManifest(tabId: String): org.json.JSONObject? = null
    fun openExtensionPopup(id: String) {}
    fun openExtensionOptions(id: String) {}
    fun uninstallExtension(id: String, onResult: (String) -> Unit) { onResult("Extension removal is unavailable") }
    fun findInPage(tabId: String, query: String, backwards: Boolean = false)
    fun clearFindInPage(tabId: String)
    fun createRenderView(context: Context): View?
    fun attachTabToView(tabId: String, view: View?)
    fun sendMediaCommand(tabId: String, command: MediaCommand, seekMs: Long = 0L) {}
    /** Renders the page as a PDF; [onResult] gets null when that fails. */
    fun pagePdf(tabId: String, onResult: (java.io.InputStream?) -> Unit) { onResult(null) }
    fun toggleReader(tabId: String): Boolean = false
    fun translatePage(tabId: String) {}
    fun clearBrowsingData()
    fun shutdown()
}
