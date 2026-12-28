package com.example.browser

import com.example.ui.designsystem.CornerStyle
import com.example.ui.designsystem.GlassStyle
import com.example.ui.designsystem.ColorTheme
import com.example.data.BrowserPreferencesState
import com.example.ui.designsystem.Wallpaper
import android.content.Context
import android.net.Uri
import android.view.View
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BookmarkEntity
import com.example.data.BrowserPreferences
import com.example.data.BrowserRepository
import com.example.data.ClosedTabEntity
import com.example.data.DownloadEntity
import com.example.data.HistoryEntity
import com.example.data.ShortcutEntity
import com.example.media.BrowserNotifications
import com.example.media.DetectedMediaItem
import com.example.media.DownloadManagerEngine
import com.example.media.MediaCategory
import com.example.media.MediaFormatHelper
import com.example.media.PageMediaScanner
import com.example.telegram.ReelRelayParser
import com.example.telegram.ReelRelayTelegramClient
import com.example.ui.designsystem.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

data class Playback(
    val tabId: String,
    val playing: Boolean,
    val info: MediaInfo,
    val position: MediaPosition,
)

class BrowserViewModel(
    private val repository: BrowserRepository,
    private val preferences: BrowserPreferences,
    private val downloadEngine: DownloadManagerEngine? = null,
    engineFactory: ((SessionEventListener) -> BrowserEngine)? = null,
) : ViewModel(), SessionEventListener {

    private val engine: BrowserEngine = engineFactory?.invoke(this) ?: GeckoBrowserEngine(this)
    private val telegramClient = ReelRelayTelegramClient()
    private var lastAutoScanUrl: String? = null
    private val tabsRestored = kotlinx.coroutines.CompletableDeferred<Unit>()

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            extensions = listOf(
                ExtensionEntry(
                    id = GeckoBrowserEngine.MEDIA_RADAR_ID,
                    name = "Goat Media Radar",
                    description = "Detects accessible HTML5 video, audio, HLS/DASH streams, and subtitle tracks.",
                    version = "1.2.0",
                    enabled = true,
                    isBuiltIn = true,
                    permissions = listOf("geckoViewAddons", "nativeMessaging", "webRequest")
                )
            )
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val barAtTop: StateFlow<Boolean> = MutableStateFlow(false).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.barAtTop } }
    }
    val fixedAddressBar: StateFlow<Boolean> = MutableStateFlow(true).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.fixedAddressBar } }
    }
    val pipOnLeave: StateFlow<Boolean> = MutableStateFlow(false).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.pipOnLeave } }
    }
    val backgroundPlay: StateFlow<Boolean> = MutableStateFlow(false).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.backgroundPlay } }
    }
    private val _playback = MutableStateFlow<Playback?>(null)
    val playback: StateFlow<Playback?> = _playback.asStateFlow()

    private val mediaInfo = mutableMapOf<String, MediaInfo>()
    private val mediaPositions = mutableMapOf<String, MediaPosition>()

    override fun onPlaybackChange(tabId: String, playing: Boolean?) {
        if (playing == null) {
            mediaInfo.remove(tabId)
            mediaPositions.remove(tabId)
            if (_playback.value?.tabId == tabId) _playback.value = null
            return
        }
        _playback.value = Playback(tabId, playing, shownInfo(tabId), mediaPositions[tabId] ?: MediaPosition())
    }

    override fun onPlaybackInfo(tabId: String, info: MediaInfo) {
        mediaInfo[tabId] = info
        _playback.value?.takeIf { it.tabId == tabId }?.let { _playback.value = it.copy(info = shownInfo(tabId)) }
    }

    override fun onPlaybackPosition(tabId: String, position: MediaPosition) {
        mediaPositions[tabId] = position
        _playback.value?.takeIf { it.tabId == tabId }?.let { _playback.value = it.copy(position = position) }
    }

    /** Private tabs never put titles or thumbnails on the lock screen. */
    private fun shownInfo(tabId: String): MediaInfo {
        val tab = (_uiState.value.normalTabs + _uiState.value.privateTabs).firstOrNull { it.id == tabId }
        if (tab?.isPrivate == true) return MediaInfo(title = "Private media")
        val info = mediaInfo[tabId] ?: MediaInfo()
        return info.copy(title = info.title.ifBlank { tab?.title.orEmpty().ifBlank { "Playing media" } })
    }

    fun sendMediaCommand(command: MediaCommand, seekMs: Long = 0L) {
        _playback.value?.let { engine.sendMediaCommand(it.tabId, command, seekMs) }
    }

    fun setPlaying(playing: Boolean) = sendMediaCommand(if (playing) MediaCommand.PLAY else MediaCommand.PAUSE)

    private val _appOpenRequest = MutableStateFlow<AppOpenRequest?>(null)
    val appOpenRequest: StateFlow<AppOpenRequest?> = _appOpenRequest.asStateFlow()

    override fun onOpenInAppRequested(request: AppOpenRequest) { _appOpenRequest.value = request }
    fun dismissAppOpenRequest() { _appOpenRequest.value = null }

    private val _pageElement = MutableStateFlow<PageElement?>(null)
    val pageElement: StateFlow<PageElement?> = _pageElement.asStateFlow()

    override fun onContextMenu(target: PageElement) { _pageElement.value = target }
    fun dismissContextMenu() { _pageElement.value = null }

    fun downloadPicture(target: PageElement) {
        val url = target.imageUrl ?: return
        val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").uppercase()
            .takeIf { it in setOf("JPG", "JPEG", "PNG", "WEBP", "GIF", "AVIF", "SVG") } ?: "JPG"
        val title = name.substringBeforeLast('.').ifBlank { "picture" }.take(60)
        downloadMedia(url, title, MediaCategory.OTHER, ext, pageUrl = target.pageUrl)
    }

    fun setPipOnLeave(enabled: Boolean) { viewModelScope.launch { preferences.setPipOnLeave(enabled) } }
    fun setBackgroundPlay(enabled: Boolean) { viewModelScope.launch { preferences.setBackgroundPlay(enabled) } }

    private val _bottomBarVisible = MutableStateFlow(true)
    val bottomBarVisible: StateFlow<Boolean> = _bottomBarVisible.asStateFlow()
    private val _pageScrollY = MutableStateFlow(0)
    val pageScrollY: StateFlow<Int> = _pageScrollY.asStateFlow()

    val colorTheme: StateFlow<ColorTheme> = MutableStateFlow(ColorTheme.SYSTEM).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.colorTheme } }
    }
    fun setColorTheme(theme: ColorTheme) { viewModelScope.launch { preferences.setColorTheme(theme) } }

    val wallpaper: StateFlow<Wallpaper> = MutableStateFlow(Wallpaper.CLASSIC).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.wallpaper } }
    }
    val wallpaperOnSites: StateFlow<Boolean> = MutableStateFlow(false).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.wallpaperOnSites } }
    }
    val wallpaperColor: StateFlow<Int> = MutableStateFlow(com.example.ui.designsystem.DEFAULT_WALLPAPER_COLOR).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.wallpaperColor } }
    }
    fun setWallpaperColor(color: Int) { viewModelScope.launch { preferences.setWallpaperColor(color) } }

    val wallpaperVersion: StateFlow<Long> = MutableStateFlow(0L).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.wallpaperVersion } }
    }

    val themeFollowsWallpaper: StateFlow<Boolean> = MutableStateFlow(false).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.themeFollowsWallpaper } }
    }
    fun setThemeFollowsWallpaper(enabled: Boolean) {
        viewModelScope.launch { preferences.setThemeFollowsWallpaper(enabled) }
    }

    /** Set by the activity; reads the user's picture for websites. */
    var customWallpaperData: () -> String = { "" }

    fun setCustomWallpaper(context: android.content.Context, uri: android.net.Uri) {
        val app = context.applicationContext
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { Wallpaper.saveCustom(app, uri) }
            if (saved) preferences.setCustomWallpaper(System.currentTimeMillis()) else showToast("Could not open that picture")
        }
    }

    fun setWallpaper(wallpaper: Wallpaper) {
        viewModelScope.launch {
            preferences.setWallpaper(wallpaper)
            preferences.setUseWallpaper(true)
        }
    }
    fun setWallpaperOnSites(enabled: Boolean) { viewModelScope.launch { preferences.setWallpaperOnSites(enabled) } }

    /** Sends the theme to websites again, after the phone's theme color changed. */
    fun refreshTheme() {
        viewModelScope.launch { sendTheme(preferences.stateFlow.first()) }
    }

    private fun sendTheme(prefs: BrowserPreferencesState) {
        val site = prefs.wallpaper.takeIf { prefs.wallpaperOnSites && (prefs.colorTheme != ColorTheme.AMOLED || it == Wallpaper.COLOR) }
        val background = if (site == Wallpaper.COLOR) {
            String.format("color:#%06x", prefs.wallpaperColor and 0xFFFFFF)
        } else {
            site?.id.orEmpty()
        }
        val picture = if (site == Wallpaper.CUSTOM) customWallpaperData() else ""
        val follows = prefs.themeFollowsWallpaper
        val mode = when (com.example.ui.designsystem.WallpaperTheme.dark.takeIf { follows }) {
            true -> ThemeMode.DARK
            false -> ThemeMode.LIGHT
            null -> prefs.themeMode
        }
        val theme = if (follows) ColorTheme.WALLPAPER else prefs.colorTheme
        GoatRuntime.setTheme(mode, prefs.glassStyle, theme, background, picture)
    }

    val glassStyle: StateFlow<GlassStyle> = MutableStateFlow(GlassStyle.CLEAR).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.glassStyle } }
    }
    val cornerStyle: StateFlow<CornerStyle> = MutableStateFlow(CornerStyle.ROUND).also { out ->
        viewModelScope.launch { preferences.stateFlow.collect { out.value = it.cornerStyle } }
    }
    fun setGlassStyle(style: GlassStyle) { viewModelScope.launch { preferences.setGlassStyle(style) } }
    fun setCornerStyle(style: CornerStyle) { viewModelScope.launch { preferences.setCornerStyle(style) } }

    val themeMode: StateFlow<ThemeMode> = MutableStateFlow(ThemeMode.SYSTEM).also { out ->
        viewModelScope.launch {
            preferences.stateFlow.collect { prefs ->
                out.value = prefs.themeMode
                sendTheme(prefs)
                _uiState.update { state ->
                    state.copy(
                        searchEngine = SearchEngine.GOAT_SEARCH,
                        trackingProtectionEnabled = prefs.trackingProtectionEnabled,
                        javaScriptEnabled = prefs.javaScriptEnabled,
                        blockThirdPartyCookies = prefs.blockThirdPartyCookies,
                        showClockOnHome = prefs.showClockOnHome,
                        showRecentOnHome = prefs.showRecentOnHome,
                        useWallpaperOnHome = prefs.useWallpaperOnHome,
                        showWeatherWidget = prefs.showWeatherWidget,
                        mediaRadarEnabled = prefs.mediaRadarEnabled,
                        mediaAutoBadge = prefs.mediaAutoBadge,
                        useAppVideoPlayer = prefs.useAppVideoPlayer,
                        inlinePlayer = if (prefs.useAppVideoPlayer) state.inlinePlayer else null,
                        defaultVideoQuality = prefs.defaultVideoQuality,
                        defaultAudioFormat = prefs.defaultAudioFormat,
                        defaultSubtitleFormat = prefs.defaultSubtitleFormat,
                        maxConcurrentDownloads = prefs.maxConcurrentDownloads,
                        pageZoomPercent = prefs.pageZoomPercent,
                        telegram = state.telegram.copy(
                            botConfigured = telegramClient.isConfigured,
                            userId = prefs.telegramUserId,
                            username = prefs.telegramUsername,
                            displayName = prefs.telegramDisplayName,
                            adminStatus = prefs.telegramAdminStatus,
                            adminReason = prefs.telegramAdminReason,
                            pairingCode = "",
                        ),
                    )
                }
            }
        }
    }

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<ShortcutEntity>> = repository.shortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val closedTabs: StateFlow<List<ClosedTabEntity>> = repository.closedTabs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val engineVersionLabel: String get() = engine.engineVersionLabel
    private var initialized = false
    private var engineContext: Context? = null
    private var engineInitStarted = false
    private var engineInitComplete = false
    private val probedVideoUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private var permissionRequestHandler: ((Array<String>, (Boolean) -> Unit) -> Unit)? = null
    private var fileChooserHandler: ((Boolean, Array<String>, (List<Uri>?) -> Unit) -> Unit)? = null

    fun setSystemHandlers(
        onPermissions: (Array<String>, (Boolean) -> Unit) -> Unit,
        onFileChooser: (Boolean, Array<String>, (List<Uri>?) -> Unit) -> Unit,
    ) {
        permissionRequestHandler = onPermissions
        fileChooserHandler = onFileChooser
    }

    fun clearSystemHandlers() {
        permissionRequestHandler = null
        fileChooserHandler = null
    }

    fun openOverlayFromNotification(overlayName: String?) {
        when (overlayName) {
            BrowserNotifications.OVERLAY_DOWNLOADS -> setOverlay(BrowserOverlay.DOWNLOADS)
            BrowserNotifications.OVERLAY_MEDIA -> setOverlay(BrowserOverlay.MEDIA)
        }
    }

    fun initialize(context: Context, initialUrl: String? = null) {
        engineContext = context.applicationContext
        if (initialized) {
            if (!initialUrl.isNullOrBlank()) openNewTab(url = initialUrl, isPrivate = false)
            return
        }
        initialized = true

        viewModelScope.launch {
            repository.seedDefaultShortcutsIfEmpty()
            val prefs = preferences.stateFlow.first()
            val savedTabs = repository.loadSavedNormalTabs()

            val tabsToRestore = if (savedTabs.isNotEmpty()) savedTabs
            else listOf(BrowserTab(title = "New Tab", url = BrowserTab.HOME_URL, isPrivate = false))

            val resolvedActiveId = tabsToRestore.firstOrNull { it.id == prefs.activeTabId }?.id
                ?: tabsToRestore.first().id

            // Publish restored tabs immediately so Frame 1 renders without waiting for GeckoRuntime.create().
            _uiState.update {
                it.copy(
                    tabs = tabsToRestore,
                    activeTabId = resolvedActiveId,
                )
            }
            tabsRestored.complete(Unit)

            if (!initialUrl.isNullOrBlank()) {
                openNewTab(url = initialUrl, isPrivate = false)
            }

            // Let Android finish drawing the launch screen before spinning up GeckoView on the main thread.
            yield()
            val activeIsWeb = _uiState.value.activeTab?.let { !it.isHomePage && it.isWebUrl } == true
            if (!activeIsWeb) {
                delay(350L)
            }
            ensureEngineInitialized()
        }
    }

    private fun ensureEngineInitialized() {
        if (engine.isReady || engineInitComplete || engineInitStarted) return
        val ctx = engineContext ?: return
        engineInitStarted = true

        viewModelScope.launch {
            val prefs = preferences.stateFlow.first()
            val engineError = try {
                engine.initialize(
                    context = ctx,
                    javaScriptEnabled = prefs.javaScriptEnabled,
                    trackingProtectionEnabled = prefs.trackingProtectionEnabled
                )
                engine.setBlockThirdPartyCookies(prefs.blockThirdPartyCookies)
                engine.setMediaRadarEnabled(prefs.mediaRadarEnabled)
                engine.setUseAppVideoPlayer(prefs.useAppVideoPlayer)
                null
            } catch (t: Throwable) {
                t.message ?: "GeckoView failed to initialize on this device"
            }
            engineInitComplete = true
            engineInitStarted = false

            val currentState = _uiState.value
            if (engine.isReady) {
                currentState.tabs.forEach { tab ->
                    engine.createSession(tab, prefs.trackingProtectionEnabled)
                }
            }

            _uiState.update {
                it.copy(
                    engineReady = engine.isReady,
                    engineError = engineError,
                )
            }

            val active = _uiState.value.activeTab
            if (engine.isReady && active != null && !active.isHomePage && active.isWebUrl) {
                engine.loadUrl(active.id, active.url)
            }
        }
    }

    fun createRenderView(context: Context): View? = if (engine.isReady) engine.createRenderView(context) else null

    fun attachActiveTabToView(view: View?) {
        val active = _uiState.value.activeTab ?: return
        if (!active.isHomePage && active.isWebUrl && engine.isReady) engine.attachTabToView(active.id, view)
    }

    // ---- Navigation ----

    fun navigateFromInput(rawInput: String) {
        val active = _uiState.value.activeTab ?: return
        val resolvedUrl = UrlNormalizer.resolveInput(rawInput, SearchEngine.GOAT_SEARCH)
        navigateTab(active.id, resolvedUrl)
        _uiState.update { it.copy(isAddressBarEditing = false, addressInput = "") }
    }

    fun navigateTab(tabId: String, url: String) {
        val raw = if (url.isBlank() || url == BrowserTab.HOME_URL || url == "about:blank") {
            BrowserTab.HOME_URL
        } else url
        val redirected = if (raw == BrowserTab.HOME_URL) null else SearchEngineBlocker.redirectIfBlocked(raw)
        val normalized = redirected ?: raw
        val goingHome = normalized == BrowserTab.HOME_URL
        if (redirected != null) {
            showToast("Redirected to Goat Search")
        }
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(
                            url = normalized,
                            title = if (goingHome) "New Tab" else UrlNormalizer.extractHost(normalized),
                            isLoading = !goingHome,
                            progress = if (goingHome) 0f else 0.1f,
                            isSecure = if (goingHome) false else UrlNormalizer.isSecureUrl(normalized),
                            lastAccessedAt = System.currentTimeMillis()
                        )
                    } else tab
                },
                overlay = BrowserOverlay.NONE,
                isAddressBarEditing = false,
                inlinePlayer = null
            )
        }
        if (!goingHome) {
            if (engine.isReady) {
                engine.loadUrl(tabId, normalized)
            } else {
                ensureEngineInitialized()
            }
        }
        persistTabs()
    }

    fun goHome() {
        val active = _uiState.value.activeTab ?: return
        engine.stop(active.id)
        navigateTab(active.id, BrowserTab.HOME_URL)
    }

    fun goBack() {
        val active = _uiState.value.activeTab ?: return
        if (active.canGoBack) engine.goBack(active.id) else if (!active.isHomePage) goHome()
    }

    fun goForward() {
        val active = _uiState.value.activeTab ?: return
        if (active.canGoForward) engine.goForward(active.id)
    }

    fun reloadOrStop() {
        val active = _uiState.value.activeTab ?: return
        if (!active.isWebUrl) return
        if (active.isLoading) {
            engine.stop(active.id)
            updateTab(active.id) { it.copy(isLoading = false, progress = 0f) }
        } else {
            engine.reload(active.id)
            updateTab(active.id) { it.copy(isLoading = true, progress = 0.15f) }
        }
    }

    fun siteBlockingOn(): Boolean = _uiState.value.activeTab?.let { engine.siteBlockingOn(it.id) } ?: true

    fun toggleSiteBlocking() {
        val active = _uiState.value.activeTab ?: return
        showToast(
            when (engine.toggleSiteBlocking(active.id)) {
                true -> "Ad blocking on for this site"
                false -> "Ad blocking off for this site"
                null -> "Reload the page and try again"
            }
        )
    }

    fun toggleDesktopMode() {
        val active = _uiState.value.activeTab ?: return
        val next = !active.desktopMode
        updateTab(active.id) { it.copy(desktopMode = next) }
        if (engine.isReady && active.isWebUrl) engine.setDesktopMode(active.id, next)
        persistTabs()
        showToast(if (next) "Desktop site enabled" else "Mobile site enabled")
    }

    // ---- Tabs & Tab Groups ----

    fun openNewTab(url: String = BrowserTab.HOME_URL, isPrivate: Boolean = false, groupName: String = "") {
        val raw = if (url.isBlank() || url == BrowserTab.HOME_URL || url == "about:blank") {
            BrowserTab.HOME_URL
        } else url
        val redirected = if (raw == BrowserTab.HOME_URL) null else SearchEngineBlocker.redirectIfBlocked(raw)
        val finalUrl = redirected ?: raw
        val isHome = finalUrl == BrowserTab.HOME_URL
        if (redirected != null) showToast("Redirected to Goat Search")
        val newTab = BrowserTab(
            url = finalUrl,
            title = if (isPrivate && isHome) "Private Tab"
            else if (isHome) "New Tab"
            else UrlNormalizer.extractHost(finalUrl),
            isPrivate = isPrivate,
            isLoading = !isHome,
            isSecure = if (isHome) false else UrlNormalizer.isSecureUrl(finalUrl),
            groupName = groupName
        )
        if (engine.isReady) {
            engine.createSession(newTab, _uiState.value.trackingProtectionEnabled)
        } else if (!isHome) {
            ensureEngineInitialized()
        }
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTab.id,
                showPrivateTabsInSwitcher = isPrivate,
                overlay = BrowserOverlay.NONE,
                isAddressBarEditing = false,
                addressInput = ""
            )
        }
        persistTabs()
    }

    fun setTabGroup(tabId: String, groupName: String) {
        updateTab(tabId) { it.copy(groupName = groupName.trim()) }
        persistTabs()
        showToast(if (groupName.isBlank()) "Removed from group" else "Moved to '$groupName'")
    }

    fun selectTab(tabId: String) {
        val target = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        updateTab(tabId) { it.copy(lastAccessedAt = System.currentTimeMillis()) }
        _uiState.update {
            it.copy(
                activeTabId = tabId,
                showPrivateTabsInSwitcher = target.isPrivate,
                overlay = BrowserOverlay.NONE,
                isAddressBarEditing = false
            )
        }
        persistTabs()
    }

    fun closeTab(tabId: String) {
        val closing = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (closing != null && !closing.isPrivate && !closing.isHomePage) {
            viewModelScope.launch { repository.recordClosedTab(closing.title, closing.url) }
        }
        engine.closeSession(tabId)
        _uiState.update { state ->
            val target = state.tabs.firstOrNull { it.id == tabId } ?: return@update state
            val remaining = state.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fallback = BrowserTab(title = "New Tab", url = BrowserTab.HOME_URL, isPrivate = false)
                if (engine.isReady) engine.createSession(fallback, state.trackingProtectionEnabled)
                state.copy(tabs = listOf(fallback), activeTabId = fallback.id, showPrivateTabsInSwitcher = false)
            } else {
                val nextActiveId = if (state.activeTabId == tabId) {
                    remaining.lastOrNull { it.isPrivate == target.isPrivate }?.id ?: remaining.last().id
                } else state.activeTabId
                state.copy(tabs = remaining, activeTabId = nextActiveId)
            }
        }
        persistTabs()
    }

    fun restoreClosedTab(entry: ClosedTabEntity) {
        openNewTab(url = entry.url, isPrivate = false)
        showToast("Restored ${entry.title}")
    }

    fun closeAllPrivateTabs() {
        _uiState.value.privateTabs.map { it.id }.forEach { engine.closeSession(it) }
        _uiState.update { state ->
            val remaining = state.tabs.filterNot { it.isPrivate }
            if (remaining.isEmpty()) {
                val fallback = BrowserTab(title = "New Tab", url = BrowserTab.HOME_URL, isPrivate = false)
                if (engine.isReady) engine.createSession(fallback, state.trackingProtectionEnabled)
                state.copy(tabs = listOf(fallback), activeTabId = fallback.id, showPrivateTabsInSwitcher = false)
            } else {
                val nextActive = if (state.activeTab?.isPrivate == true) remaining.last().id else state.activeTabId
                state.copy(tabs = remaining, activeTabId = nextActive, showPrivateTabsInSwitcher = false)
            }
        }
        showToast("Private tabs closed & cleared")
    }

    fun setSwitcherPrivateMode(showPrivate: Boolean) {
        _uiState.update { it.copy(showPrivateTabsInSwitcher = showPrivate) }
    }

    // ---- Media Radar & Download Manager ----

    fun clearDetectedMedia() {
        lastAutoScanUrl = null
        probedVideoUrls.clear()
        _uiState.update { it.copy(detectedMedia = emptyList()) }
    }

    /** Removes finished and failed entries from the list. Downloaded files stay on the phone. */
    fun clearDownloadHistory() {
        val running = setOf("ACTIVE", "QUEUED", "PAUSED")
        val old = downloads.value.filterNot { it.status in running }
        viewModelScope.launch {
            old.forEach { repository.deleteDownload(it.id) }
            showToast("Download history cleared")
        }
    }

    fun closeAllNormalTabs() {
        _uiState.value.normalTabs.map { it.id }.forEach(::closeTab)
    }

    fun rescanMedia() {
        engine.rescanMedia()
        val currentUrl = _uiState.value.activeTab?.url.orEmpty()
        if (currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) {
            triggerPageMediaScan(currentUrl, manual = true)
            showToast("Deep-scanning page for media…")
        } else {
            showToast("Open a webpage to scan for media")
        }
    }

    private fun triggerPageMediaScan(pageUrl: String, manual: Boolean) {
        if (!_uiState.value.mediaRadarEnabled) return
        if (!pageUrl.startsWith("http://", ignoreCase = true) &&
            !pageUrl.startsWith("https://", ignoreCase = true)
        ) return
        if (!manual && isGoatSearchHost(runCatching { java.net.URI(pageUrl).host }.getOrNull().orEmpty())) return
        if (!manual) {
            // The scan downloads the page again, so it only runs when the extension cannot see
            // the video itself (YouTube, or no extension), and once per page.
            val youtube = com.example.media.YouTubeMediaParser.isYouTubeUrl(pageUrl)
            if (!youtube && _uiState.value.radarConnected) return
            if (pageUrl == lastAutoScanUrl) return
            lastAutoScanUrl = pageUrl
        }

        viewModelScope.launch {
            if (manual) {
                _uiState.update { it.copy(radarDiagnostic = "Deep-scanning ${UrlNormalizer.extractHost(pageUrl)}…") }
            }
            val found = PageMediaScanner.scanUrl(pageUrl)
            // The scan can finish after the user moved to another video.
            if (!manual && _uiState.value.activeTab?.url != pageUrl) return@launch
            if (found.isNotEmpty()) {
                onMediaDetected(found)
                _uiState.update {
                    it.copy(
                        radarDiagnostic = "HTML scanner found ${found.size} item(s) • ${if (it.radarConnected) "Ext ON" else "Ext fallback"}"
                    )
                }
                if (manual) showToast("Found ${found.size} media item(s)")
            } else if (manual) {
                _uiState.update {
                    it.copy(
                        radarDiagnostic = "Scan complete (0 direct HTML links) • ${if (it.radarConnected) "Ext listening" else "Play media to detect"}"
                    )
                }
            }
        }
    }

    fun probeHlsForItem(item: DetectedMediaItem) {
        val mgr = downloadEngine ?: return
        if (!item.url.lowercase().contains(".m3u8")) return
        viewModelScope.launch {
            _uiState.update { it.copy(probingHlsId = item.id) }
            val info = mgr.probeHlsPlaylist(item.url, item.pageUrl.ifBlank { _uiState.value.activeTab?.url.orEmpty() })
            if (info != null) {
                val subTracks = info.mediaTracks.filter { it.isSubtitle }
                val audTracks = info.mediaTracks.filter { !it.isSubtitle }
                _uiState.update { state ->
                    val updatedList = state.detectedMedia.map { existing ->
                        if (existing.id == item.id) {
                            existing.copy(
                                isDrmOrEncrypted = existing.isDrmOrEncrypted || info.isEncrypted,
                                variants = info.variants,
                                hlsSubtitles = subTracks,
                                hlsAudioTracks = audTracks,
                                durationSec = if (existing.durationSec == 0 && info.totalDurationSec > 0) {
                                    info.totalDurationSec.toInt()
                                } else existing.durationSec
                            )
                        } else existing
                    }
                    state.copy(detectedMedia = updatedList, probingHlsId = null)
                }
                showToast(
                    when {
                        info.isEncrypted -> "Stream is encrypted (#EXT-X-KEY)"
                        info.variants.isNotEmpty() -> "Found ${info.variants.size} quality variants"
                        else -> "Found ${info.segmentUrls.size} HLS segments"
                    }
                )
            } else {
                _uiState.update { it.copy(probingHlsId = null) }
                showToast("Could not inspect playlist (session auth may be required)")
            }
        }
    }

    fun downloadMedia(
        url: String,
        title: String,
        category: MediaCategory,
        formatLabel: String,
        pageUrl: String = "",
        convertSubtitleTo: String? = null,
    ) {
        val mgr = downloadEngine ?: return
        val effectivePageUrl = pageUrl.ifBlank {
            _uiState.value.activeTab?.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }.orEmpty()
        }
        mgr.enqueueDownload(url, title, category, formatLabel, effectivePageUrl, convertSubtitleTo)
        showToast("Download started: $title")
    }

    fun downloadAllSubtitles(items: List<DetectedMediaItem>, convertTo: String?) {
        val mgr = downloadEngine ?: return
        items.filter { it.category == MediaCategory.SUBTITLE && !it.isDrmOrEncrypted }.forEach { sub ->
            mgr.enqueueDownload(
                url = sub.url,
                title = "${sub.title}_${sub.language.ifBlank { "sub" }}",
                category = MediaCategory.SUBTITLE,
                formatLabel = sub.formatLabel,
                pageUrl = sub.pageUrl,
                convertSubtitleTo = convertTo
            )
        }
        showToast("Queued ${items.count { it.category == MediaCategory.SUBTITLE }} subtitles")
    }

    fun addManualDownloadUrl(rawUrl: String) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            showToast("Enter a valid http/https URL")
            return
        }
        val cat = MediaFormatHelper.inferCategory(clean)
        val fmt = MediaFormatHelper.inferFormat(clean)
        val title = clean.substringAfterLast('/').substringBefore('?').ifBlank { fmt }
        val activePage = _uiState.value.activeTab?.url
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            .orEmpty()
        downloadMedia(clean, title, cat, fmt, pageUrl = activePage)
    }

    fun pauseDownload(id: Long) { downloadEngine?.pauseDownload(id) }
    fun resumeOrRetryDownload(id: Long) { downloadEngine?.resumeOrRetry(id) }
    fun cancelDownload(id: Long) { downloadEngine?.cancelDownload(id) }
    fun deleteDownload(item: DownloadEntity) { downloadEngine?.deleteDownload(item) }
    fun renameDownload(item: DownloadEntity, newName: String) { downloadEngine?.renameDownload(item, newName) }

    fun openDownload(item: DownloadEntity) {
        if (downloadEngine?.openFile(item) != true) showToast("No app found to open ${item.format}")
    }

    fun shareDownload(item: DownloadEntity) {
        if (downloadEngine?.shareFile(item) != true) showToast("File not available to share")
    }

    fun extractAudio(item: DownloadEntity) {
        downloadEngine?.extractAudioFromDownload(item) { msg -> showToast(msg) }
    }

    fun convertSubtitle(item: DownloadEntity, targetFormat: String) {
        downloadEngine?.convertSubtitleDownload(item, targetFormat) { msg -> showToast(msg) }
    }

    /** A copied media file is used directly; a web page is opened so Media Radar can find its video. */
    fun handleCopiedLink(url: String, stream: Boolean) {
        viewModelScope.launch {
            // On a cold start, wait for the saved tabs or they would replace the new one.
            tabsRestored.await()
            useCopiedLink(url, stream)
        }
    }

    private fun useCopiedLink(url: String, stream: Boolean) {
        val category = MediaFormatHelper.inferCategory(url)
        if (category != MediaCategory.OTHER) {
            if (stream && category != MediaCategory.SUBTITLE) previewManualUrl(url) else addManualDownloadUrl(url)
            return
        }
        openNewTab(url = url, isPrivate = false)
        setOverlay(BrowserOverlay.MEDIA)
        showToast(if (stream) "Play the video, then pick it in Media Radar" else "Pick the video in Media Radar to download it")
    }

    fun openStreamPreview(
        url: String,
        title: String,
        formatLabel: String,
        pageUrl: String = "",
        category: MediaCategory = MediaCategory.VIDEO,
        showDownloadAction: Boolean = true,
    ) {
        val clean = url.trim()
        if (clean.startsWith("blob:", ignoreCase = true)) {
            showToast("Blob links only exist in the webpage and cannot be streamed")
            return
        }
        val effectivePageUrl = pageUrl.ifBlank {
            _uiState.value.activeTab?.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }.orEmpty()
        }
        _uiState.update {
            it.copy(
                streamPreview = StreamPreviewRequest(
                    url = clean,
                    title = title.ifBlank { formatLabel.ifBlank { "Stream Preview" } },
                    formatLabel = formatLabel.ifBlank { MediaFormatHelper.inferFormat(clean) },
                    pageUrl = effectivePageUrl,
                    category = category,
                    isLocalFile = false,
                    remoteUrl = clean,
                    showDownloadAction = showDownloadAction
                )
            )
        }
    }

    fun previewManualUrl(rawUrl: String) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            showToast("Enter a valid http/https URL")
            return
        }
        val cat = MediaFormatHelper.inferCategory(clean)
        val fmt = MediaFormatHelper.inferFormat(clean)
        val title = clean.substringAfterLast('/').substringBefore('?').ifBlank { fmt }
        openStreamPreview(clean, title, fmt, category = cat, showDownloadAction = true)
    }

    fun previewDownload(item: DownloadEntity) {
        val category = runCatching { MediaCategory.valueOf(item.category) }.getOrDefault(MediaCategory.VIDEO)
        if (!com.example.media.StreamPreviewHelper.isStreamable(category, item.format, item.url) &&
            item.localPath.isBlank()
        ) {
            showToast("${item.format} files cannot be streamed in-app")
            return
        }
        val localFile = item.localPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
        val hasLocalFile = item.status == com.example.media.DownloadStatus.COMPLETED.name &&
            localFile != null && localFile.exists() && localFile.length() > 0L

        if (hasLocalFile && localFile != null) {
            _uiState.update {
                it.copy(
                    streamPreview = StreamPreviewRequest(
                        url = android.net.Uri.fromFile(localFile).toString(),
                        title = item.fileName,
                        formatLabel = item.format,
                        pageUrl = item.pageUrl,
                        category = category,
                        isLocalFile = true,
                        remoteUrl = item.url,
                        showDownloadAction = false
                    )
                )
            }
        } else {
            openStreamPreview(
                url = item.url,
                title = item.fileName,
                formatLabel = item.format,
                pageUrl = item.pageUrl,
                category = category,
                showDownloadAction = false
            )
        }
    }

    fun closeStreamPreview() {
        _uiState.update { it.copy(streamPreview = null) }
    }

    // ---- Telegram OIDC integration ----

    fun ensureTelegramPairingDeepLink(onReady: (String) -> Unit) {
        onReady(telegramClient.authStartUrl)
    }

    fun completeTelegramLogin(sessionToken: String) {
        if (sessionToken.isBlank()) return
        _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = true)) }
        viewModelScope.launch {
            val result = telegramClient.getProfile(sessionToken)
            result.onSuccess { user ->
                preferences.saveTelegramSession(sessionToken)
                preferences.saveTelegramLink(
                    userId = user.id.toString(),
                    username = user.username,
                    displayName = user.displayName,
                    adminStatus = com.example.telegram.TelegramAdminStatus.ADMIN.name,
                    adminReason = "Authenticated securely with Telegram OIDC"
                )
                _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = false, pairingCode = "")) }
                showToast("Telegram connected: ${user.displayName}")
            }.onFailure { error ->
                _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = false)) }
                showToast(error.message ?: "Telegram login could not be verified")
            }
        }
    }

    fun handleTelegramAuthError(reason: String) {
        showToast("Telegram login failed: " + reason.replace("_", " ").take(100))
    }

    fun verifyTelegramLink() {
        val token = preferences.getTelegramSession()
        if (token.isNullOrBlank()) {
            showToast("Tap Link Telegram and finish the secure sign-in")
            return
        }
        completeTelegramLogin(token)
    }

    fun refreshTelegramAdminStatus() {
        val token = preferences.getTelegramSession()
        if (token.isNullOrBlank()) {
            showToast("Link Telegram first")
            return
        }
        _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = true)) }
        viewModelScope.launch {
            val check = telegramClient.checkAdminStatus(token)
            val current = _uiState.value.telegram
            preferences.saveTelegramLink(
                userId = current.userId,
                username = current.username,
                displayName = current.displayName,
                adminStatus = check.status.name,
                adminReason = check.reason
            )
            _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = false)) }
            showToast("Admin status: ${check.status.label}")
        }
    }

    fun unlinkTelegram() {
        viewModelScope.launch {
            preferences.clearTelegramLink()
            showToast("Telegram account unlinked")
        }
    }

    fun sendLinkToTelegramBot(
        url: String,
        title: String = "",
        formatLabel: String = "",
        pageUrl: String = "",
        contentType: String = "",
    ) {
        val token = preferences.getTelegramSession()
        if (token.isNullOrBlank()) {
            setOverlay(BrowserOverlay.SETTINGS)
            showToast("Link Telegram in Settings first")
            return
        }
        viewModelScope.launch {
            telegramClient.sendDownloadLink(token, url, title, formatLabel, pageUrl, contentType)
                .onSuccess { showToast(it) }
                .onFailure { showToast(it.message ?: "Failed to send to @${ReelRelayParser.BOT_USERNAME}") }
        }
    }

    fun sendTelegramTestPing() {
        val token = preferences.getTelegramSession()
        if (token.isNullOrBlank()) {
            showToast("Link Telegram first")
            return
        }
        _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = true)) }
        viewModelScope.launch {
            val result = telegramClient.sendTextMessage(token, "Goat Browser connected to @${ReelRelayParser.BOT_USERNAME} ✅")
            _uiState.update { it.copy(telegram = it.telegram.copy(isBusy = false)) }
            result.onSuccess { showToast("Test message sent to Telegram") }
                .onFailure { showToast(it.message ?: "Test message failed") }
        }
    }

    // ---- Extensions ----

    fun toggleExtension(id: String, enabled: Boolean) {
        if (id == GeckoBrowserEngine.MEDIA_RADAR_ID) {
            viewModelScope.launch { preferences.setMediaRadarEnabled(enabled) }
        }
        engine.setExtensionEnabled(id, enabled)
        _uiState.update { state ->
            state.copy(extensions = state.extensions.map { if (it.id == id) it.copy(enabled = enabled) else it })
        }
    }

    fun setExtensionPrivateAccess(id: String, allowed: Boolean) {
        engine.setExtensionPrivateAccess(id, allowed)
        _uiState.update { state -> state.copy(extensions = state.extensions.map { if (it.id == id) it.copy(allowedInPrivateBrowsing = allowed) else it }) }
    }

    fun updateExtensionPermissions(id: String, permissions: List<String>, origins: List<String>, grant: Boolean) {
        engine.updateExtensionPermissions(id, permissions, origins, grant) { showToast(it) }
    }

    /** uBlock Origin from Mozilla's store: installed on first use, then switched on and off. */
    fun toggleAdBlocker() {
        val blocker = _uiState.value.extensions.firstOrNull { it.id == AD_BLOCKER_ID }
        if (blocker == null) {
            showToast("Downloading uBlock Origin…")
            engine.installExtensionFromUrl(AD_BLOCKER_URL) { msg -> showToast(msg) }
        } else {
            toggleExtension(AD_BLOCKER_ID, !blocker.enabled)
            showToast(if (blocker.enabled) "Ad blocker off" else "Ad blocker on. Reload the page")
        }
    }

    fun installExtensionFromUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("https://")) {
            showToast("Use an https:// URL to a Mozilla-signed .xpi extension")
            return
        }
        engine.installExtensionFromUrl(clean) { msg -> showToast(msg) }
    }

    fun searchMozillaAddons(query: String) {
        val clean = query.trim()
        if (clean.length < 2) {
            _uiState.update { it.copy(addonSearchError = "Enter at least 2 characters to search.") }
            return
        }
        _uiState.update { it.copy(addonSearchLoading = true, addonSearchError = null, addonSearchResults = emptyList()) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val endpoint = "https://addons.mozilla.org/api/v5/addons/search/?q=${Uri.encode(clean)}&app=android&lang=en-US&page_size=20"
                    val connection = java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 15000
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", "GoatBrowser/1.0 (Android)")
                    try {
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val results = JSONObject(body).optJSONArray("results") ?: org.json.JSONArray()
                        buildList {
                            for (index in 0 until results.length()) {
                                val addon = results.optJSONObject(index) ?: continue
                                val version = addon.optJSONObject("current_version") ?: continue
                                // AMO v5 search returns current_version.file (singular).
                                // Keep the files[] fallback for older/alternate response shapes.
                                val file = version.optJSONObject("file")
                                    ?: version.optJSONArray("files")?.optJSONObject(0)
                                    ?: continue
                                var downloadUrl = file.optString("url").trim()
                                if (downloadUrl.startsWith("/")) downloadUrl = "https://addons.mozilla.org$downloadUrl"
                                if (!downloadUrl.startsWith("https://")) continue
                                val slug = addon.optString("slug").ifBlank { addon.optString("id") }
                                val listingUrl = addon.optString("url").takeIf { it.startsWith("https://") }
                                    ?: "https://addons.mozilla.org/firefox/addon/$slug/"
                                add(
                                    MozillaAddon(
                                        id = addon.optString("guid").ifBlank { addon.optString("id").ifBlank { slug } },
                                        name = addon.optString("name").ifBlank { slug },
                                        summary = addon.optString("summary"),
                                        version = version.optString("version"),
                                        downloadUrl = downloadUrl,
                                        listingUrl = listingUrl,
                                        isMozillaSigned = file.optBoolean("is_mozilla_signed_extension", true)
                                    )
                                )
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
            }
            _uiState.update {
                it.copy(
                    addonSearchLoading = false,
                    addonSearchResults = result.getOrDefault(emptyList()),
                    addonSearchError = result.exceptionOrNull()?.message
                )
            }
            result.exceptionOrNull()?.let { showToast("Mozilla Add-ons search failed: ${it.message ?: "network error"}") }
        }
    }

    fun installMozillaAddon(addon: MozillaAddon) {
        if (!addon.isMozillaSigned) {
            showToast("This add-on is not marked as Mozilla-signed.")
            return
        }
        installExtensionFromUrl(addon.downloadUrl)
    }


    fun uninstallExtension(id: String) {
        engine.uninstallExtension(id) { message -> showToast(message) }
    }

    fun openExtensionOptions(id: String) {
        engine.openExtensionOptions(id)
    }

    fun openExtensionPopup(id: String) {
        engine.openExtensionPopup(id)
    }

    // ---- UI Overlays & Editing ----

    fun setOverlay(overlay: BrowserOverlay) {
        _uiState.update { state ->
            state.copy(
                overlay = overlay,
                showPrivateTabsInSwitcher = if (overlay == BrowserOverlay.TABS) {
                    state.activeTab?.isPrivate == true
                } else state.showPrivateTabsInSwitcher,
                isAddressBarEditing = false
            )
        }
        if (overlay == BrowserOverlay.EXTENSIONS && engine.isReady) engine.refreshExtensions()
    }

    fun startEditingAddress() {
        val active = _uiState.value.activeTab
        val editableText = when {
            active == null || active.isHomePage -> ""
            active.isGoatSearchUrl -> active.searchQueryFromUrl.orEmpty()
            else -> active.url
        }
        _uiState.update { it.copy(isAddressBarEditing = true, addressInput = editableText, overlay = BrowserOverlay.NONE) }
    }

    fun updateAddressInput(value: String) { _uiState.update { it.copy(addressInput = value) } }
    fun cancelEditingAddress() { _uiState.update { it.copy(isAddressBarEditing = false, addressInput = "") } }

    fun setFindInPageActive(active: Boolean) {
        if (!active && engine.isReady) engine.clearFindInPage(_uiState.value.activeTabId)
        _uiState.update {
            it.copy(
                findInPage = if (active) FindInPageState(active = true) else FindInPageState(),
                overlay = if (active) BrowserOverlay.NONE else it.overlay
            )
        }
    }

    fun updateFindQuery(query: String) {
        _uiState.update { it.copy(findInPage = it.findInPage.copy(query = query)) }
        if (query.isNotEmpty() && engine.isReady) engine.findInPage(_uiState.value.activeTabId, query, false)
        else if (engine.isReady) engine.clearFindInPage(_uiState.value.activeTabId)
    }

    fun findNext(backwards: Boolean) {
        val query = _uiState.value.findInPage.query
        if (query.isNotEmpty() && engine.isReady) engine.findInPage(_uiState.value.activeTabId, query, backwards)
    }

    fun dismissToast() { _uiState.update { it.copy(toastMessage = null) } }
    fun addToHomeScreen(context: android.content.Context, asApp: Boolean) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            if (!HomeShortcuts.add(context, tab.url, tab.title, engine.webAppManifest(tab.id), asApp)) {
                showToast("Your home screen doesn't allow adding shortcuts")
            }
        }
    }

    fun toggleReader() {
        if (!engine.toggleReader(_uiState.value.activeTabId)) showToast("Reader mode is not available here. Reload and try again.")
    }

    fun translatePage() = engine.translatePage(_uiState.value.activeTabId)

    /** Saves the current page as a PDF, or hands it to the print dialog. [activity] must be an activity. */
    fun exportPage(activity: Context, print: Boolean) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == _uiState.value.activeTabId } ?: return
        showToast("Preparing the page…")
        engine.pagePdf(tab.id) { pdf ->
            if (pdf == null) {
                showToast("This page cannot be saved")
                return@pagePdf
            }
            viewModelScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        if (print) PageExport.cacheForPrint(activity.applicationContext, pdf) to ""
                        else null to PageExport.saveToDownloads(activity.applicationContext, tab.title, pdf)
                    }
                }.onSuccess { (file, message) ->
                    if (file != null) runCatching { PageExport.print(activity, tab.title, file) }
                        .onFailure { showToast("Printing is not available") }
                    else showToast(message)
                }.onFailure { showToast("Could not save the page") }
            }
        }
    }

    fun showToast(message: String) { _uiState.update { it.copy(toastMessage = message) } }

    // ---- Bookmarks, History & Shortcuts ----

    fun toggleCurrentBookmark() {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) return
        viewModelScope.launch {
            val saved = repository.toggleBookmark(active.title, active.url)
            showToast(if (saved) "Bookmark saved" else "Bookmark removed")
        }
    }

    fun saveBookmark(title: String, url: String, folder: String, id: Long = 0L) {
        val cleanUrl = UrlNormalizer.resolveInput(url, _uiState.value.searchEngine)
        viewModelScope.launch {
            if (id == 0L) repository.addBookmark(title.ifBlank { cleanUrl }, cleanUrl, folder.ifBlank { "Favorites" })
            else repository.updateBookmark(BookmarkEntity(id = id, title = title.ifBlank { cleanUrl }, url = cleanUrl, folder = folder.ifBlank { "Favorites" }))
            showToast("Bookmark saved")
        }
    }

    fun deleteBookmark(id: Long) { viewModelScope.launch { repository.deleteBookmark(id) } }
    fun deleteHistoryEntry(id: Long) { viewModelScope.launch { repository.deleteHistory(id) } }
    fun clearHistory() { viewModelScope.launch { repository.clearHistory(); showToast("History cleared") } }

    fun saveShortcut(title: String, rawUrl: String, id: Long = 0L) {
        val cleanTitle = title.trim().ifBlank { UrlNormalizer.extractHost(rawUrl) }
        val cleanUrl = UrlNormalizer.resolveInput(rawUrl, _uiState.value.searchEngine)
        val monogram = cleanTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "G"
        viewModelScope.launch {
            val entity = ShortcutEntity(
                id = id,
                title = cleanTitle,
                url = cleanUrl,
                monogram = monogram,
                accentHex = 0xFF9B5CFF,
                sortOrder = shortcuts.value.size
            )
            if (id == 0L) repository.saveShortcut(entity) else repository.updateShortcut(entity)
            showToast("Shortcut saved")
        }
    }

    fun deleteShortcut(id: Long) { viewModelScope.launch { repository.deleteShortcut(id) } }

    // ---- Settings ----

    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { preferences.setThemeMode(mode) } }
    fun setSearchEngine(engineChoice: SearchEngine) { viewModelScope.launch { preferences.setSearchEngine(engineChoice) } }
    fun setTrackingProtection(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setTrackingProtection(enabled)
            _uiState.value.tabs.forEach { engine.setTrackingProtection(it.id, enabled) }
        }
    }
    fun setBlockThirdPartyCookies(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setBlockThirdPartyCookies(enabled)
            engine.setBlockThirdPartyCookies(enabled)
        }
    }
    fun setJavaScriptEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setJavaScriptEnabled(enabled)
            engine.setJavaScriptEnabled(enabled)
        }
    }
    fun setShowClockOnHome(enabled: Boolean) { viewModelScope.launch { preferences.setShowClock(enabled) } }
    fun setShowRecentOnHome(enabled: Boolean) { viewModelScope.launch { preferences.setShowRecent(enabled) } }
    fun setUseWallpaperOnHome(enabled: Boolean) { viewModelScope.launch { preferences.setUseWallpaper(enabled) } }
    fun setShowWeatherWidget(enabled: Boolean) { viewModelScope.launch { preferences.setShowWeather(enabled) } }
    fun setMediaRadarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setMediaRadarEnabled(enabled)
            engine.setMediaRadarEnabled(enabled)
        }
    }
    fun setBarAtTop(enabled: Boolean) { viewModelScope.launch { preferences.setBarAtTop(enabled) } }
    fun setFixedAddressBar(enabled: Boolean) { viewModelScope.launch { preferences.setFixedAddressBar(enabled) } }

    fun setUseAppVideoPlayer(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUseAppVideoPlayer(enabled)
            engine.setUseAppVideoPlayer(enabled)
            if (!enabled) {
                _uiState.update { it.copy(inlinePlayer = null) }
            }
            showToast(if (enabled) "App Video Player enabled for websites" else "Using website video players")
        }
    }
    fun skipSiteAd() {
        engine.skipSiteAd()
    }

    fun restoreSiteVideoPlayer() {
        engine.restoreSiteVideoPlayer()
        _uiState.update { it.copy(inlinePlayer = null) }
    }
    fun expandInlinePlayer(inline: InlinePlayerState) {
        openStreamPreview(
            url = inline.url,
            title = inline.title,
            formatLabel = inline.formatLabel,
            pageUrl = inline.pageUrl,
            category = inline.category,
            showDownloadAction = true
        )
    }
    fun setMediaAutoBadge(enabled: Boolean) { viewModelScope.launch { preferences.setMediaAutoBadge(enabled) } }
    fun setDefaultVideoQuality(q: String) { viewModelScope.launch { preferences.setDefaultVideoQuality(q) } }
    fun setDefaultAudioFormat(f: String) { viewModelScope.launch { preferences.setDefaultAudioFormat(f) } }
    fun setDefaultSubtitleFormat(f: String) { viewModelScope.launch { preferences.setDefaultSubtitleFormat(f) } }
    fun setMaxConcurrentDownloads(n: Int) { viewModelScope.launch { preferences.setMaxConcurrentDownloads(n.coerceIn(1, 5)) } }
    fun setPageZoom(z: Int) { viewModelScope.launch { preferences.setPageZoom(z.coerceIn(50, 200)) } }

    fun clearAllBrowsingData() {
        viewModelScope.launch {
            repository.clearHistory()
            repository.clearClosedTabs()
            if (engine.isReady) engine.clearBrowsingData()
            showToast("Browsing data & cache cleared")
        }
    }

    // ---- SessionEventListener ----

    override fun onPageScrollPosition(tabId: String, scrollY: Int) {
        if (_uiState.value.activeTabId == tabId) _pageScrollY.value = scrollY
    }

    override fun onPageScroll(tabId: String, scrollDeltaY: Int) {
        if (_uiState.value.activeTabId != tabId) return
        // Finger/page scroll up (content moves upward) hides the floating bar; scroll down reveals it.
        _bottomBarVisible.value = scrollDeltaY < 0
    }

    override fun onLocationChange(tabId: String, url: String, canGoBack: Boolean?, canGoForward: Boolean?) {
        if (_uiState.value.activeTabId == tabId) _pageScrollY.value = 0
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val previousUrl = tab?.url.orEmpty()
        updateTab(tabId) { current ->
            current.copy(
                url = url,
                isSecure = UrlNormalizer.isSecureUrl(url),
                canGoBack = canGoBack ?: current.canGoBack,
                canGoForward = canGoForward ?: current.canGoForward,
                lastAccessedAt = System.currentTimeMillis()
            )
        }
        if (_uiState.value.activeTabId == tabId && url.substringBefore('#') != previousUrl.substringBefore('#')) {
            clearDetectedMedia()
        }
        if (tab != null && !tab.isPrivate && url.startsWith("http")) {
            viewModelScope.launch { repository.recordHistory(tab.title.ifBlank { UrlNormalizer.extractHost(url) }, url) }
        }
        if (url != previousUrl &&
            com.example.media.YouTubeMediaParser.isYouTubeUrl(url) &&
            (url.contains("/watch") || url.contains("/shorts/") || url.contains("youtu.be/"))
        ) {
            triggerPageMediaScan(url, manual = false)
        }
        persistTabs()
    }

    override fun onTitleChange(tabId: String, title: String) {
        updateTab(tabId) { it.copy(title = title) }
        persistTabs()
    }

    override fun onProgressChange(tabId: String, progress: Int) {
        updateTab(tabId) { it.copy(progress = (progress / 100f).coerceIn(0f, 1f)) }
    }

    override fun onLoadingStateChange(tabId: String, isLoading: Boolean) {
        // A new load or a refresh starts Media Radar from an empty list.
        if (isLoading && _uiState.value.activeTabId == tabId) clearDetectedMedia()
        updateTab(tabId) { it.copy(isLoading = isLoading, progress = if (isLoading) it.progress.coerceAtLeast(0.1f) else 0f) }
        if (!isLoading) {
            val loadedUrl = _uiState.value.tabs.firstOrNull { it.id == tabId }?.url.orEmpty()
            if (loadedUrl.startsWith("http://") || loadedUrl.startsWith("https://")) {
                triggerPageMediaScan(loadedUrl, manual = false)
            }
        }
    }

    override fun onNavigationStateChange(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateTab(tabId) { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    override fun onSecurityChange(tabId: String, isSecure: Boolean) {
        updateTab(tabId) { it.copy(isSecure = isSecure) }
    }

    override fun onTrackerBlocked(tabId: String) {
        updateTab(tabId) { it.copy(trackersBlocked = it.trackersBlocked + 1) }
    }

    override fun onFullScreenChange(tabId: String, fullScreen: Boolean) {
        if (tabId == _uiState.value.activeTabId) _uiState.update { it.copy(isFullScreen = fullScreen) }
    }

    override fun onNewTabRequested(url: String, isPrivate: Boolean) { openNewTab(url = url, isPrivate = isPrivate) }

    override fun onMediaDetected(items: List<DetectedMediaItem>) {
        val clean = com.example.media.MediaJunkFilter.filterClean(items)
        if (clean.isEmpty()) return

        val ready = mutableListOf<DetectedMediaItem>()
        val needSizeProbe = mutableListOf<DetectedMediaItem>()

        clean.forEach { item ->
            if (item.category == MediaCategory.VIDEO) {
                when {
                    item.sizeBytes >= com.example.media.MediaJunkFilter.MIN_VIDEO_BYTES -> ready += item
                    item.sizeBytes in 1L until com.example.media.MediaJunkFilter.MIN_VIDEO_BYTES -> Unit
                    // Signed links can be single-use: asking for the size would break the player.
                    MediaFormatHelper.isTemporaryOrSignedUrl(item.url) &&
                        !com.example.media.YouTubeMediaParser.isVideoPlaybackUrl(item.url) -> ready += item
                    else -> {
                        if (probedVideoUrls.add(item.url)) {
                            needSizeProbe += item
                        }
                    }
                }
            } else {
                ready += item
            }
        }

        // Players request the same links again and again: only new ones redraw the screen.
        val known = _uiState.value.detectedMedia.associateBy { it.url }
        ready.removeAll { item ->
            val old = known[item.url] ?: return@removeAll false
            // A link seen playing may arrive again with its quality name.
            old.sizeBytes == item.sizeBytes && (item.resolution.isBlank() || old.resolution == item.resolution)
        }

        if (ready.isNotEmpty()) {
            _uiState.update { state ->
                val merged = (ready + state.detectedMedia).distinctBy { it.url }.take(120)
                state.copy(detectedMedia = merged)
            }
        }

        if (needSizeProbe.isNotEmpty()) {
            viewModelScope.launch {
                val verified = needSizeProbe.mapNotNull { candidate ->
                    val len = PageMediaScanner.probeContentLength(candidate.url, candidate.pageUrl)
                    if (len >= com.example.media.MediaJunkFilter.MIN_VIDEO_BYTES) {
                        candidate.copy(sizeBytes = len)
                    } else {
                        null
                    }
                }
                if (verified.isNotEmpty()) {
                    _uiState.update { state ->
                        val merged = (verified + state.detectedMedia).distinctBy { it.url }.take(120)
                        state.copy(detectedMedia = merged)
                    }
                }
            }
        }
    }

    override fun onExternalDownload(pageUrl: String, downloadUrl: String, contentType: String, contentLength: Long) {
        val cat = MediaFormatHelper.inferCategory(downloadUrl, contentType)
        val fmt = MediaFormatHelper.inferFormat(downloadUrl, contentType)
        val title = downloadUrl.substringAfterLast('/').substringBefore('?').ifBlank { fmt }
        val item = DetectedMediaItem(
            url = downloadUrl,
            title = title,
            category = cat,
            formatLabel = fmt,
            pageUrl = pageUrl,
            sourceHost = UrlNormalizer.extractHost(pageUrl),
            sizeBytes = contentLength,
            isTemporaryUrl = MediaFormatHelper.isTemporaryOrSignedUrl(downloadUrl)
        )
        onMediaDetected(listOf(item))
        if (downloadUrl.startsWith("http://", ignoreCase = true) || downloadUrl.startsWith("https://", ignoreCase = true)) {
            downloadMedia(
                url = downloadUrl,
                title = title,
                category = cat,
                formatLabel = fmt,
                pageUrl = pageUrl
            )
        } else {
            showToast("Download detected: $fmt — tap Media Radar")
        }
    }

    override fun onExtensionsUpdated(extensions: List<ExtensionEntry>) {
        _uiState.update { it.copy(extensions = extensions) }
    }

    override fun onRadarStatusChanged(connected: Boolean) {
        _uiState.update { it.copy(radarConnected = connected) }
    }

    override fun onRadarDiagnostic(status: String) {
        _uiState.update { it.copy(radarDiagnostic = status) }
    }

    override fun onInlinePlayerSync(state: InlinePlayerState) {
        if (!_uiState.value.useAppVideoPlayer) return
        _uiState.update { it.copy(inlinePlayer = state) }
    }

    override fun onInlinePlayerClosed() {
        _uiState.update { it.copy(inlinePlayer = null) }
    }

    override fun onSearchEngineRedirected(fromUrl: String, toUrl: String) {
        showToast("Redirected to Goat Search")
    }

    override fun onAndroidPermissionsRequested(permissions: Array<String>, onResult: (Boolean) -> Unit) {
        val handler = permissionRequestHandler
        if (handler != null) {
            handler(permissions, onResult)
        } else {
            onResult(false)
        }
    }

    override fun onFileChooserRequested(
        multiple: Boolean,
        mimeTypes: Array<String>,
        onResult: (List<Uri>?) -> Unit
    ) {
        val handler = fileChooserHandler
        if (handler != null) {
            handler(multiple, mimeTypes, onResult)
        } else {
            onResult(null)
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            state.copy(tabs = state.tabs.map { if (it.id == tabId) transform(it) else it })
        }
    }

    private fun persistTabs() {
        val current = _uiState.value
        viewModelScope.launch {
            repository.persistNormalTabs(current.tabs)
            val activeNormalId = current.tabs.firstOrNull { it.id == current.activeTabId && !it.isPrivate }?.id
                ?: current.normalTabs.firstOrNull()?.id.orEmpty()
            preferences.setActiveTabId(activeNormalId)
        }
    }

    override fun onCleared() {
        engine.shutdown()
        super.onCleared()
    }

    class Factory(
        private val repository: BrowserRepository,
        private val preferences: BrowserPreferences,
        private val downloadEngine: DownloadManagerEngine? = null,
        private val engineFactory: ((SessionEventListener) -> BrowserEngine)? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(repository, preferences, downloadEngine, engineFactory) as T
        }
    }
}

private const val AD_BLOCKER_ID = "uBlock0@raymondhill.net"
private const val AD_BLOCKER_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
